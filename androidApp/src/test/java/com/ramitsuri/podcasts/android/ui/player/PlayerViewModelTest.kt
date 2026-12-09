package com.ramitsuri.podcasts.android.ui.player

import com.ramitsuri.podcasts.model.DownloadStatus
import com.ramitsuri.podcasts.model.Episode
import com.ramitsuri.podcasts.model.PlaybackError
import com.ramitsuri.podcasts.model.PlaybackState
import com.ramitsuri.podcasts.model.PlayingState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class PlayerViewModelTest {
    private val testDispatcher = UnconfinedTestDispatcher()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `forwards transient playback errors without altering view state and retry invokes play`() =
        runTest(testDispatcher) {
            val episode = episode(id = "ep-1")
            val stateFlow =
                MutableStateFlow(
                    PlaybackState(
                        activeEpisode = episode,
                        playingState = PlayingState.NOT_PLAYING,
                    ),
                )
            val errorsFlow = MutableSharedFlow<PlaybackError>(extraBufferCapacity = 8)
            var playCalls = 0

            val viewModel =
                createViewModel(
                    playbackStateFlow = stateFlow,
                    positionMsFlow = MutableStateFlow(42_000L),
                    playbackErrorsFlow = errorsFlow,
                    longLivingScope = backgroundScope,
                    playActiveEpisode = { playCalls++ },
                )

            val receivedErrors = mutableListOf<PlaybackError>()
            val job =
                launch(testDispatcher) {
                    viewModel.errors.collect { receivedErrors.add(it) }
                }
            runCurrent()

            val initialViewState = viewModel.state.value
            val error = PlaybackError(episodeId = "ep-1", message = "Network error")
            errorsFlow.tryEmit(error)
            runCurrent()

            assertEquals(listOf(error), receivedErrors)
            assertEquals(initialViewState, viewModel.state.value)

            viewModel.onPlayClicked()
            runCurrent()
            assertEquals(1, playCalls)

            job.cancel()
        }

    @Test
    fun `loads allowSharingToNotificationJournal on init and refreshes on active episode change`() =
        runTest(testDispatcher) {
            val stateFlow =
                MutableStateFlow(
                    PlaybackState(
                        activeEpisode = episode(id = "ep-1"),
                        playingState = PlayingState.NOT_PLAYING,
                    ),
                )
            var isPrivileged = false
            var privilegeChecks = 0

            val viewModel =
                createViewModel(
                    playbackStateFlow = stateFlow,
                    longLivingScope = backgroundScope,
                    isDevicePrivilegedAction = {
                        privilegeChecks++
                        isPrivileged
                    },
                )
            runCurrent()

            assertEquals(false, viewModel.state.value.allowSharingToNotificationJournal)
            val checksAfterInit = privilegeChecks

            // Updating playback state for the same active episode should not re-query remote config
            stateFlow.value = stateFlow.value.copy(playingState = PlayingState.PLAYING)
            runCurrent()
            assertEquals(checksAfterInit, privilegeChecks)

            // Switching active episode refreshes allowSharingToNotificationJournal
            isPrivileged = true
            stateFlow.value = stateFlow.value.copy(activeEpisode = episode(id = "ep-2"))
            runCurrent()

            assertEquals(true, viewModel.state.value.allowSharingToNotificationJournal)
            assertEquals(checksAfterInit + 1, privilegeChecks)
        }

    @Test
    fun `onShareClicked refreshes allowSharingToNotificationJournal and emits share action`() =
        runTest(testDispatcher) {
            val stateFlow =
                MutableStateFlow(
                    PlaybackState(
                        activeEpisode = episode(id = "ep-1"),
                        playingState = PlayingState.NOT_PLAYING,
                    ),
                )
            var isPrivileged = false

            val viewModel =
                createViewModel(
                    playbackStateFlow = stateFlow,
                    longLivingScope = backgroundScope,
                    isDevicePrivilegedAction = { isPrivileged },
                )
            val shareActions = mutableListOf<PlayerShareAction>()
            val job =
                launch(testDispatcher) {
                    viewModel.shareActions.collect { shareActions.add(it) }
                }
            runCurrent()
            assertEquals(false, viewModel.state.value.allowSharingToNotificationJournal)

            // When not privileged, tapping Share invokes system share directly
            viewModel.onShareClicked()
            runCurrent()
            assertEquals(listOf<PlayerShareAction>(PlayerShareAction.SystemShare), shareActions)

            // Simulate MainApplication finishing remote config initialization after VM init
            isPrivileged = true
            viewModel.onShareClicked()
            runCurrent()

            assertEquals(true, viewModel.state.value.allowSharingToNotificationJournal)
            assertEquals(
                listOf(PlayerShareAction.SystemShare, PlayerShareAction.ShowChooser),
                shareActions,
            )

            job.cancel()
        }

    @Test
    fun `onShareClicked is not cancelled by concurrent active episode change`() =
        runTest(testDispatcher) {
            val stateFlow =
                MutableStateFlow(
                    PlaybackState(
                        activeEpisode = episode(id = "ep-1"),
                        playingState = PlayingState.NOT_PLAYING,
                    ),
                )
            val shareCheckGate = CompletableDeferred<Boolean>()
            var checkCount = 0

            val viewModel =
                createViewModel(
                    playbackStateFlow = stateFlow,
                    longLivingScope = backgroundScope,
                    isDevicePrivilegedAction = {
                        checkCount++
                        when (checkCount) {
                            1 -> false // init
                            2 -> shareCheckGate.await() // onShareClicked
                            else -> true // active episode change
                        }
                    },
                )
            val shareActions = mutableListOf<PlayerShareAction>()
            val job =
                launch(testDispatcher) {
                    viewModel.shareActions.collect { shareActions.add(it) }
                }
            runCurrent()

            viewModel.onShareClicked()
            // Concurrent active episode change while share check is suspended
            stateFlow.value = stateFlow.value.copy(activeEpisode = episode(id = "ep-2"))
            runCurrent()

            shareCheckGate.complete(true)
            runCurrent()

            assertEquals(listOf<PlayerShareAction>(PlayerShareAction.ShowChooser), shareActions)
            assertEquals(true, viewModel.state.value.allowSharingToNotificationJournal)

            job.cancel()
        }

    private fun createViewModel(
        playbackStateFlow: StateFlow<PlaybackState>,
        positionMsFlow: StateFlow<Long> = MutableStateFlow(0L),
        playbackErrorsFlow: Flow<PlaybackError> = MutableSharedFlow(extraBufferCapacity = 8),
        longLivingScope: CoroutineScope,
        playActiveEpisode: suspend () -> Unit = {},
        isDevicePrivilegedAction: suspend () -> Boolean = { false },
    ): PlayerViewModel =
        PlayerViewModel(
            playbackStateFlow = playbackStateFlow,
            positionMsFlow = positionMsFlow,
            playbackErrorsFlow = playbackErrorsFlow,
            longLivingScope = longLivingScope,
            clock = FakeClock(),
            playActiveEpisode = playActiveEpisode,
            pausePlayback = {},
            skipAction = {},
            replayAction = {},
            seekAction = {},
            setPlaybackSpeedAction = {},
            setTrimSilenceAction = {},
            setSleepTimerAction = {},
            updateFavoriteAction = { _, _ -> },
            isDevicePrivilegedAction = isDevicePrivilegedAction,
        )

    private class FakeClock : Clock {
        override fun now(): Instant = Instant.fromEpochSeconds(1_700_000_000)
    }

    private fun episode(id: String) =
        Episode(
            id = id,
            podcastId = 1L,
            podcastName = "Podcast",
            podcastAuthor = "Author",
            podcastImageUrl = "https://img/1.png",
            podcastLink = "",
            podcastUrl = "",
            title = "Episode $id",
            description = "",
            link = "",
            enclosureUrl = "https://audio/$id.mp3",
            datePublished = 0,
            duration = 300,
            explicit = false,
            episode = null,
            season = null,
            progressInSeconds = 42,
            downloadStatus = DownloadStatus.NOT_DOWNLOADED,
            downloadProgress = 0.0,
            downloadBlocked = false,
            downloadedAt = null,
            queuePosition = 0,
            completedAt = null,
            isFavorite = false,
            needsDownload = false,
        )
}
