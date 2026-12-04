package com.ramitsuri.podcasts.android.ui.player

import com.ramitsuri.podcasts.model.DownloadStatus
import com.ramitsuri.podcasts.model.Episode
import com.ramitsuri.podcasts.model.PlaybackError
import com.ramitsuri.podcasts.model.PlaybackState
import com.ramitsuri.podcasts.model.PlayingState
import com.ramitsuri.podcasts.model.ui.SleepTimer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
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
            val positionFlow = MutableStateFlow(42_000L)
            val errorsFlow = MutableSharedFlow<PlaybackError>(extraBufferCapacity = 8)
            var playCalls = 0

            val viewModel =
                PlayerViewModel(
                    playbackStateFlow = stateFlow,
                    positionMsFlow = positionFlow,
                    playbackErrorsFlow = errorsFlow,
                    longLivingScope = backgroundScope,
                    clock = FakeClock(),
                    playActiveEpisode = { playCalls++ },
                    pausePlayback = {},
                    skipAction = {},
                    replayAction = {},
                    seekAction = {},
                    setPlaybackSpeedAction = {},
                    setTrimSilenceAction = {},
                    setSleepTimerAction = {},
                    updateFavoriteAction = { _, _ -> },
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
