package com.ramitsuri.podcasts.widget

import com.ramitsuri.podcasts.model.DownloadStatus
import com.ramitsuri.podcasts.model.Episode
import com.ramitsuri.podcasts.model.PlaybackState
import com.ramitsuri.podcasts.model.PlayingState
import com.ramitsuri.podcasts.model.ui.SleepTimer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class WidgetSynchronizerTest {
    @Test
    fun `playing and loading map to isPlaying true without flicker`() =
        runTest(UnconfinedTestDispatcher()) {
            val stateFlow =
                MutableStateFlow(
                    PlaybackState(
                        activeEpisode = episode(id = "e1", title = "Ep 1", imageUrl = "https://img/1.png"),
                        playingState = PlayingState.NOT_PLAYING,
                    ),
                )
            val updates = mutableListOf<WidgetSyncState>()
            val synchronizer =
                WidgetSynchronizer(
                    playbackStateFlow = stateFlow,
                    awaitHydratedState = { stateFlow.value },
                    coroutineScope = backgroundScope,
                    updateWidget = { updates.add(it) },
                    clearWidget = {},
                )

            synchronizer.start()
            runCurrent()
            assertEquals(listOf(WidgetSyncState("e1", "Ep 1", 1L, "https://img/1.png", false)), updates)

            stateFlow.value = stateFlow.value.copy(playingState = PlayingState.LOADING)
            runCurrent()
            assertEquals(2, updates.size)
            assertTrue(updates.last().isPlaying)

            stateFlow.value = stateFlow.value.copy(playingState = PlayingState.PLAYING)
            runCurrent()
            // LOADING -> PLAYING keeps isPlaying = true, so no duplicate update
            assertEquals(2, updates.size)

            stateFlow.value = stateFlow.value.copy(playingState = PlayingState.LOADING)
            runCurrent()
            // Rebuffering stays isPlaying = true
            assertEquals(2, updates.size)

            stateFlow.value = stateFlow.value.copy(playingState = PlayingState.NOT_PLAYING)
            runCurrent()
            assertEquals(3, updates.size)
            assertEquals(false, updates.last().isPlaying)
        }

    @Test
    fun `deduplicates on episode id, title, podcastImageUrl, and isPlaying`() =
        runTest(UnconfinedTestDispatcher()) {
            val ep = episode(id = "e1", title = "Ep 1", imageUrl = "https://img/1.png")
            val stateFlow =
                MutableStateFlow(
                    PlaybackState(
                        activeEpisode = ep,
                        playingState = PlayingState.PLAYING,
                    ),
                )
            val updates = mutableListOf<WidgetSyncState>()
            val synchronizer =
                WidgetSynchronizer(
                    playbackStateFlow = stateFlow,
                    awaitHydratedState = { stateFlow.value },
                    coroutineScope = backgroundScope,
                    updateWidget = { updates.add(it) },
                    clearWidget = {},
                )

            synchronizer.start()
            runCurrent()
            assertEquals(1, updates.size)

            // Progress flushes, speed, trimSilence, sleepTimer, and unrelated episode fields don't refresh widget
            stateFlow.value =
                stateFlow.value.copy(
                    activeEpisode =
                        ep.copy(
                            progressInSeconds = 42,
                            isFavorite = true,
                            queuePosition = 3,
                            downloadStatus = DownloadStatus.DOWNLOADED,
                        ),
                    playbackSpeed = 1.5f,
                    trimSilence = true,
                    sleepTimer = SleepTimer.EndOfEpisode,
                )
            runCurrent()
            assertEquals(1, updates.size)

            // Title change triggers refresh
            stateFlow.value = stateFlow.value.copy(activeEpisode = ep.copy(title = "Ep 1 Updated"))
            runCurrent()
            assertEquals(2, updates.size)
            assertEquals("Ep 1 Updated", updates.last().episodeTitle)

            // Image URL change triggers refresh
            stateFlow.value =
                stateFlow.value.copy(
                    activeEpisode = ep.copy(title = "Ep 1 Updated", podcastImageUrl = "https://img/2.png"),
                )
            runCurrent()
            assertEquals(3, updates.size)
            assertEquals("https://img/2.png", updates.last().podcastImageUrl)

            // Episode ID change triggers refresh even if title and image happen to match
            stateFlow.value =
                stateFlow.value.copy(
                    activeEpisode = ep.copy(id = "e2", title = "Ep 1 Updated", podcastImageUrl = "https://img/2.png"),
                )
            runCurrent()
            assertEquals(4, updates.size)
            assertEquals("e2", updates.last().episodeId)
        }

    @Test
    fun `switching tracks cancels stale pending update and emits new metadata and playing state together`() =
        runTest(UnconfinedTestDispatcher()) {
            val ep1 = episode(id = "e1", title = "Ep 1", imageUrl = "https://img/1.png")
            val ep2 = episode(id = "e2", title = "Ep 2", imageUrl = "https://img/2.png")
            val stateFlow = MutableStateFlow(PlaybackState(activeEpisode = ep1, playingState = PlayingState.NOT_PLAYING))
            val applied = mutableListOf<WidgetSyncState>()
            val synchronizer =
                WidgetSynchronizer(
                    playbackStateFlow = stateFlow,
                    awaitHydratedState = { stateFlow.value },
                    coroutineScope = backgroundScope,
                    updateWidget = { syncState ->
                        if (syncState.episodeId == "e2" && !syncState.isPlaying) {
                            // Simulate slow artwork fetch before ep2 flips to LOADING
                            delay(200)
                        }
                        applied.add(syncState)
                    },
                    clearWidget = {},
                )

            synchronizer.start()
            runCurrent()
            assertEquals(listOf(WidgetSyncState("e1", "Ep 1", 1L, "https://img/1.png", false)), applied)

            // Track switch starts before player transitions to LOADING
            stateFlow.value = PlaybackState(activeEpisode = ep2, playingState = PlayingState.NOT_PLAYING)
            advanceTimeBy(50)
            stateFlow.value = PlaybackState(activeEpisode = ep2, playingState = PlayingState.LOADING)
            advanceTimeBy(300)

            assertEquals(
                listOf(
                    WidgetSyncState("e1", "Ep 1", 1L, "https://img/1.png", false),
                    WidgetSyncState("e2", "Ep 2", 1L, "https://img/2.png", true),
                ),
                applied,
            )
        }

    @Test
    fun `syncCurrentState waits for hydration and maps LOADING to isPlaying true`() =
        runTest(UnconfinedTestDispatcher()) {
            val hydrated = CompletableDeferred<PlaybackState>()
            val stateFlow = MutableStateFlow(PlaybackState())
            val updates = mutableListOf<WidgetSyncState>()
            val synchronizer =
                WidgetSynchronizer(
                    playbackStateFlow = stateFlow,
                    awaitHydratedState = { hydrated.await() },
                    coroutineScope = backgroundScope,
                    updateWidget = { updates.add(it) },
                    clearWidget = {},
                )

            val job = launch { synchronizer.syncCurrentState() }
            runCurrent()
            assertTrue(updates.isEmpty())

            val hydratedState =
                PlaybackState(
                    activeEpisode = episode(id = "e9", title = "Hydrated", imageUrl = "https://img/9.png"),
                    playingState = PlayingState.LOADING,
                )
            stateFlow.value = hydratedState
            hydrated.complete(hydratedState)
            job.join()

            assertEquals(listOf(WidgetSyncState("e9", "Hydrated", 1L, "https://img/9.png", true)), updates)
        }

    @Test
    fun `clearing active episode after hydration triggers clearWidget once`() =
        runTest(UnconfinedTestDispatcher()) {
            val ep1 = episode(id = "e1", title = "Ep 1", imageUrl = "https://img/1.png")
            val stateFlow = MutableStateFlow(PlaybackState(activeEpisode = null))
            val updates = mutableListOf<WidgetSyncState>()
            var clearCount = 0
            val synchronizer =
                WidgetSynchronizer(
                    playbackStateFlow = stateFlow,
                    awaitHydratedState = { stateFlow.value },
                    coroutineScope = backgroundScope,
                    updateWidget = { updates.add(it) },
                    clearWidget = { clearCount++ },
                )

            synchronizer.start()
            runCurrent()
            assertTrue(updates.isEmpty())
            assertEquals(0, clearCount)

            stateFlow.value = PlaybackState(activeEpisode = ep1, playingState = PlayingState.PLAYING)
            runCurrent()
            assertEquals(1, updates.size)

            stateFlow.value = PlaybackState(activeEpisode = null, playingState = PlayingState.NOT_PLAYING)
            runCurrent()
            assertEquals(1, clearCount)

            backgroundScope.cancel()
        }

    private fun episode(
        id: String,
        title: String,
        imageUrl: String,
    ) = Episode(
        id = id,
        podcastId = 1L,
        podcastName = "Podcast",
        podcastAuthor = "Author",
        podcastImageUrl = imageUrl,
        podcastLink = "",
        podcastUrl = "",
        title = title,
        description = "",
        link = "",
        enclosureUrl = "",
        datePublished = 0L,
        duration = 120,
        explicit = false,
        episode = null,
        season = null,
        progressInSeconds = 0,
        downloadStatus = DownloadStatus.NOT_DOWNLOADED,
        downloadProgress = 0.0,
        downloadBlocked = false,
        downloadedAt = null,
        queuePosition = Episode.NOT_IN_QUEUE,
        completedAt = null,
        isFavorite = false,
        needsDownload = false,
    )
}
