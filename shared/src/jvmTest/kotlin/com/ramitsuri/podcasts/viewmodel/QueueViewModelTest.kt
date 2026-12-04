package com.ramitsuri.podcasts.viewmodel

import com.ramitsuri.podcasts.BaseTest
import com.ramitsuri.podcasts.database.dao.interfaces.EpisodesDao
import com.ramitsuri.podcasts.database.dao.interfaces.PodcastsDao
import com.ramitsuri.podcasts.model.Episode
import com.ramitsuri.podcasts.model.PlayingState
import com.ramitsuri.podcasts.model.QueueSort
import com.ramitsuri.podcasts.model.ui.QueueViewState
import com.ramitsuri.podcasts.player.PlaybackStateHolder
import com.ramitsuri.podcasts.repositories.EpisodesRepository
import com.ramitsuri.podcasts.settings.Settings
import com.ramitsuri.podcasts.utils.EpisodeController
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.koin.test.get
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class QueueViewModelTest : BaseTest() {
    @Test
    fun testInitRepairsDuplicateQueuePositionsAtomically() =
        runBlocking {
            val repository = get<EpisodesRepository>()
            val settings = get<Settings>()
            insertEpisodes(
                episode(id = "1", podcastId = 1, queuePosition = 5),
                episode(id = "2", podcastId = 1, queuePosition = 5),
                episode(id = "3", podcastId = 1, queuePosition = 6),
            )

            val emissions = mutableListOf<List<Pair<String, Int>>>()
            val initialReceived = CompletableDeferred<Unit>()
            val collectorJob =
                launch(Dispatchers.Unconfined) {
                    repository.getQueueFlow().collect { queue ->
                        emissions.add(queue.map { it.id to it.queuePosition })
                        initialReceived.complete(Unit)
                    }
                }

            withTimeout(WAIT_TIMEOUT_MS) {
                initialReceived.await()
            }

            QueueViewModel(
                episodeController = FakeEpisodeController(),
                settings = settings,
                episodesRepository = repository,
                playbackStateHolder = get<PlaybackStateHolder>(),
            )

            withTimeout(WAIT_TIMEOUT_MS) {
                while (!settings.isDuplicateQueuePositionsIssueFixed()) {
                    delay(POLL_INTERVAL_MS)
                }
            }
            delay(SETTLE_DELAY_MS)
            collectorJob.cancel()

            assertTrue(settings.isDuplicateQueuePositionsIssueFixed())
            assertEquals(
                listOf(
                    listOf("1" to 5, "2" to 5, "3" to 6),
                    listOf("1" to 0, "2" to 1, "3" to 2),
                ),
                emissions,
            )
        }

    @Test
    fun testOnEpisodesSortRequestedShortestSortsAtomically() =
        assertSortOrder(
            queueSort = QueueSort.SHORTEST,
            expectedOrder = listOf("e2", "e3", "e1"),
        )

    @Test
    fun testOnEpisodesSortRequestedLongestSortsAtomically() =
        assertSortOrder(
            queueSort = QueueSort.LONGEST,
            expectedOrder = listOf("e1", "e3", "e2"),
        )

    @Test
    fun testOnEpisodesSortRequestedOldestSortsAtomically() =
        assertSortOrder(
            queueSort = QueueSort.OLDEST,
            expectedOrder = listOf("e3", "e1", "e2"),
        )

    @Test
    fun testOnEpisodesSortRequestedNewestSortsAtomically() =
        assertSortOrder(
            queueSort = QueueSort.NEWEST,
            expectedOrder = listOf("e2", "e1", "e3"),
        )

    @Test
    fun testOnEpisodesSortRequestedPodcastSortsAtomically() =
        assertSortOrder(
            queueSort = QueueSort.PODCAST,
            expectedOrder = listOf("e3", "e2", "e1"),
        )

    @Test
    fun testOnEpisodesSortRequestedAfterRearrangementReflectsSortedOrder() =
        runBlocking {
            val repository = get<EpisodesRepository>()
            val settings = get<Settings>()
            settings.setIsDuplicateQueuePositionsIssueFixed(true)
            seedSortableQueue()

            val viewModel =
                QueueViewModel(
                    episodeController = FakeEpisodeController(),
                    settings = settings,
                    episodesRepository = repository,
                    playbackStateHolder = get<PlaybackStateHolder>(),
                )

            val initialLoaded = CompletableDeferred<Unit>()
            val rearranged = CompletableDeferred<Unit>()
            val sorted = CompletableDeferred<Unit>()
            val collectorJob =
                launch(Dispatchers.Unconfined) {
                    viewModel.state.collect { state ->
                        val ids = state.episodes.map { it.id }
                        when {
                            !initialLoaded.isCompleted && ids == listOf("e1", "e2", "e3") -> {
                                initialLoaded.complete(Unit)
                            }
                            initialLoaded.isCompleted && !rearranged.isCompleted && ids == listOf("e2", "e1", "e3") -> {
                                rearranged.complete(Unit)
                            }
                            rearranged.isCompleted && ids == listOf("e1", "e3", "e2") -> {
                                sorted.complete(Unit)
                            }
                        }
                    }
                }

            withTimeout(WAIT_TIMEOUT_MS) { initialLoaded.await() }
            viewModel.onEpisodeRearrangementRequested(0, 1)
            withTimeout(WAIT_TIMEOUT_MS) { rearranged.await() }
            delay(SETTLE_DELAY_MS)

            viewModel.onEpisodesSortRequested(QueueSort.LONGEST)
            withTimeout(WAIT_TIMEOUT_MS) { sorted.await() }
            collectorJob.cancel()

            assertEquals(
                listOf("e1" to 0, "e3" to 1, "e2" to 2),
                viewModel.state.value.episodes.map { it.id to it.queuePosition },
            )
        }

    @Test
    fun testOnEpisodesSortRequestedWithoutStateCollectorUpdatesRepository() =
        runBlocking {
            val repository = get<EpisodesRepository>()
            val settings = get<Settings>()
            settings.setIsDuplicateQueuePositionsIssueFixed(true)
            seedSortableQueue()

            val viewModel =
                QueueViewModel(
                    episodeController = FakeEpisodeController(),
                    settings = settings,
                    episodesRepository = repository,
                    playbackStateHolder = get<PlaybackStateHolder>(),
                )

            viewModel.onEpisodesSortRequested(QueueSort.SHORTEST)

            withTimeout(WAIT_TIMEOUT_MS) {
                while (repository.getQueue().map { it.id } != listOf("e2", "e3", "e1")) {
                    delay(POLL_INTERVAL_MS)
                }
            }
            assertEquals(
                listOf("e2" to 0, "e3" to 1, "e1" to 2),
                repository.getQueue().map { it.id to it.queuePosition },
            )
        }

    @Test
    fun testStateReflectsPlaybackStateHolderAndIgnoresPositionTicks() =
        runBlocking {
            val repository = get<EpisodesRepository>()
            val settings = get<Settings>()
            val holder = get<PlaybackStateHolder>()
            settings.setIsDuplicateQueuePositionsIssueFixed(true)
            insertEpisodes(episode(id = "e1", podcastId = 1, queuePosition = 0))
            repository.setCurrentlyPlayingEpisodeId("e1")
            delay(SETTLE_DELAY_MS)

            val viewModel =
                QueueViewModel(
                    episodeController = FakeEpisodeController(),
                    settings = settings,
                    episodesRepository = repository,
                    playbackStateHolder = holder,
                )

            val emissions = mutableListOf<QueueViewState>()
            val initialLoaded = CompletableDeferred<Unit>()
            val playingReceived = CompletableDeferred<Unit>()
            val pausedReceived = CompletableDeferred<Unit>()
            val collectorJob =
                launch(Dispatchers.Unconfined) {
                    viewModel.state.collect { state ->
                        emissions.add(state)
                        if (!initialLoaded.isCompleted && state.episodes.isNotEmpty()) {
                            initialLoaded.complete(Unit)
                        } else if (state.currentlyPlayingEpisodeId == "e1" &&
                            state.currentlyPlayingEpisodeState == PlayingState.PLAYING
                        ) {
                            playingReceived.complete(Unit)
                        } else if (playingReceived.isCompleted &&
                            state.currentlyPlayingEpisodeState == PlayingState.NOT_PLAYING
                        ) {
                            pausedReceived.complete(Unit)
                        }
                    }
                }

            withTimeout(WAIT_TIMEOUT_MS) { initialLoaded.await() }
            assertNull(viewModel.state.value.currentlyPlayingEpisodeId)

            holder.updatePlayingState(PlayingState.PLAYING)
            withTimeout(WAIT_TIMEOUT_MS) { playingReceived.await() }
            delay(SETTLE_DELAY_MS)

            val emissionsBeforeTicks = emissions.size
            holder.updatePosition(1_000L)
            holder.updatePosition(2_000L)
            holder.updatePosition(3_000L)
            delay(SETTLE_DELAY_MS)
            assertEquals(emissionsBeforeTicks, emissions.size)

            holder.updatePlayingState(PlayingState.NOT_PLAYING)
            withTimeout(WAIT_TIMEOUT_MS) { pausedReceived.await() }
            assertNull(viewModel.state.value.currentlyPlayingEpisodeId)

            collectorJob.cancel()
        }

    private fun assertSortOrder(
        queueSort: QueueSort,
        expectedOrder: List<String>,
    ) = runBlocking {
        val repository = get<EpisodesRepository>()
        val settings = get<Settings>()
        settings.setIsDuplicateQueuePositionsIssueFixed(true)
        seedSortableQueue()

        val viewModel =
            QueueViewModel(
                episodeController = FakeEpisodeController(),
                settings = settings,
                episodesRepository = repository,
                playbackStateHolder = get<PlaybackStateHolder>(),
            )

        val initialLoaded = CompletableDeferred<Unit>()
        val sortedReceived = CompletableDeferred<Unit>()
        val emissionsAfterInitial = mutableListOf<List<String>>()
        val collectorJob =
            launch(Dispatchers.Unconfined) {
                viewModel.state.collect { state ->
                    if (!initialLoaded.isCompleted) {
                        if (state.episodes.size == SORTABLE_QUEUE_SIZE) {
                            initialLoaded.complete(Unit)
                        }
                    } else {
                        val ids = state.episodes.map { it.id }
                        emissionsAfterInitial.add(ids)
                        if (ids == expectedOrder) {
                            sortedReceived.complete(Unit)
                        }
                    }
                }
            }

        withTimeout(WAIT_TIMEOUT_MS) { initialLoaded.await() }
        viewModel.onEpisodesSortRequested(queueSort)
        withTimeout(WAIT_TIMEOUT_MS) { sortedReceived.await() }
        delay(SETTLE_DELAY_MS)
        collectorJob.cancel()

        assertEquals(listOf(expectedOrder), emissionsAfterInitial)
        assertEquals(
            expectedOrder.mapIndexed { index, id -> id to index },
            repository.getQueue().map { it.id to it.queuePosition },
        )
    }

    private suspend fun seedSortableQueue() {
        insertEpisodes(
            episode(id = "e1", podcastId = 1, queuePosition = 0).copy(
                podcastName = "Zebra",
                datePublished = 200,
                duration = 300,
                progressInSeconds = 0,
            ),
            episode(id = "e2", podcastId = 2, queuePosition = 1).copy(
                podcastName = "Alpha",
                datePublished = 300,
                duration = 200,
                progressInSeconds = 150,
            ),
            episode(id = "e3", podcastId = 2, queuePosition = 2).copy(
                podcastName = "Alpha",
                datePublished = 100,
                duration = 120,
                progressInSeconds = 0,
            ),
        )
    }

    private suspend fun insertEpisodes(vararg episodes: Episode) {
        val podcasts =
            episodes
                .distinctBy { it.podcastId }
                .map { podcast(id = it.podcastId, subscribed = false).copy(title = it.podcastName) }
        get<PodcastsDao>().insert(podcasts)
        episodes.forEach { episode ->
            get<EpisodesDao>().insert(listOf(episode))
        }
    }

    private class FakeEpisodeController : EpisodeController {
        override fun onEpisodePlayClicked(episode: Episode) {
            // No-op
        }

        override fun onEpisodePauseClicked() {
            // No-op
        }

        override fun onEpisodeAddToQueueClicked(episode: Episode) {
            // No-op
        }

        override fun onEpisodeRemoveFromQueueClicked(episode: Episode) {
            // No-op
        }

        override fun onEpisodeDownloadClicked(episode: Episode) {
            // No-op
        }

        override fun onEpisodeRemoveDownloadClicked(episode: Episode) {
            // No-op
        }

        override fun onEpisodeCancelDownloadClicked(episode: Episode) {
            // No-op
        }

        override fun onEpisodePlayedClicked(episodeId: String) {
            // No-op
        }

        override fun onEpisodeNotPlayedClicked(episodeId: String) {
            // No-op
        }

        override fun onEpisodeMarkFavorite(episodeId: String) {
            // No-op
        }

        override fun onEpisodeMarkNotFavorite(episodeId: String) {
            // No-op
        }
    }

    companion object {
        private const val WAIT_TIMEOUT_MS = 2_000L
        private const val POLL_INTERVAL_MS = 10L
        private const val SETTLE_DELAY_MS = 100L
        private const val SORTABLE_QUEUE_SIZE = 3
    }
}
