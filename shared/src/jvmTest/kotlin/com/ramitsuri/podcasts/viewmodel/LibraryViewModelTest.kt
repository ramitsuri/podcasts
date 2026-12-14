package com.ramitsuri.podcasts.viewmodel

import com.ramitsuri.podcasts.BaseTest
import com.ramitsuri.podcasts.database.dao.interfaces.EpisodesDao
import com.ramitsuri.podcasts.database.dao.interfaces.PodcastsDao
import com.ramitsuri.podcasts.database.dao.interfaces.SessionActionDao
import com.ramitsuri.podcasts.model.Action
import com.ramitsuri.podcasts.model.DownloadStatus
import com.ramitsuri.podcasts.model.Episode
import com.ramitsuri.podcasts.model.PlayingState
import com.ramitsuri.podcasts.model.QueueSort
import com.ramitsuri.podcasts.model.SessionAction
import com.ramitsuri.podcasts.model.ui.LibraryTabState
import com.ramitsuri.podcasts.model.ui.LibraryViewState
import com.ramitsuri.podcasts.navigation.LibraryTab
import com.ramitsuri.podcasts.player.PlaybackStateHolder
import com.ramitsuri.podcasts.repositories.EpisodesRepository
import com.ramitsuri.podcasts.repositories.PodcastsAndEpisodesRepository
import com.ramitsuri.podcasts.repositories.SessionHistoryRepository
import com.ramitsuri.podcasts.settings.Settings
import com.ramitsuri.podcasts.utils.EpisodeController
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.koin.test.get
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LibraryViewModelTest : BaseTest() {
    @Test
    fun testInitialTabStartsWithLoadingAndLoadsSortedQueue() =
        runBlocking {
            get<Settings>().setIsDuplicateQueuePositionsIssueFixed(true)
            val viewModel = createViewModel()

            val initialState = viewModel.state.value
            assertEquals(LibraryTab.QUEUE, initialState.selectedTab)
            val tabState = assertIs<LibraryTabState.Queue>(initialState.tabState)
            assertTrue(tabState.isLoading)
        }

    @Test
    fun testSubscriptionsTabLoadsSortedSubscriptions() =
        runBlocking {
            get<Settings>().setIsDuplicateQueuePositionsIssueFixed(true)
            get<PodcastsDao>().insert(
                listOf(
                    podcast(id = 1, subscribed = true).copy(title = "Zebra Show"),
                    podcast(id = 2, subscribed = true).copy(title = "Alpha Show"),
                    podcast(id = 3, subscribed = false).copy(title = "Unsubscribed Show"),
                ),
            )
            val viewModel = createViewModel(initialTab = LibraryTab.SUBSCRIPTIONS)

            val initialState = viewModel.state.value
            assertEquals(LibraryTab.SUBSCRIPTIONS, initialState.selectedTab)
            assertTrue(assertIs<LibraryTabState.Subscriptions>(initialState.tabState).isLoading)

            val loaded = CompletableDeferred<Unit>()
            val collectorJob =
                launch(Dispatchers.Unconfined) {
                    viewModel.state.collect { state ->
                        val tabState = state.tabState
                        if (tabState is LibraryTabState.Subscriptions && !tabState.isLoading) {
                            loaded.complete(Unit)
                        }
                    }
                }

            withTimeout(WAIT_TIMEOUT_MS) { loaded.await() }
            collectorJob.cancel()

            val finalTabState = assertIs<LibraryTabState.Subscriptions>(viewModel.state.value.tabState)
            assertFalse(finalTabState.isLoading)
            assertEquals(listOf("Alpha Show", "Zebra Show"), finalTabState.subscribedPodcasts.map { it.title })
        }

    @Test
    fun testCustomInitialTabStartsInLoadingStateForThatTab() =
        runBlocking {
            get<Settings>().setIsDuplicateQueuePositionsIssueFixed(true)
            val viewModel = createViewModel(initialTab = LibraryTab.SUBSCRIPTIONS)

            val initialState = viewModel.state.value
            assertEquals(LibraryTab.SUBSCRIPTIONS, initialState.selectedTab)
            val tabState = assertIs<LibraryTabState.Subscriptions>(initialState.tabState)
            assertTrue(tabState.isLoading)
        }

    @Test
    fun testOnTabSelectedKeepsTabsWarmWithoutReflashingLoading() =
        runBlocking {
            get<Settings>().setIsDuplicateQueuePositionsIssueFixed(true)
            get<PodcastsDao>().insert(
                listOf(
                    podcast(id = 1, subscribed = true).copy(title = "Pod One"),
                ),
            )
            get<EpisodesDao>().insert(
                listOf(
                    episode(id = "q1", podcastId = 1, queuePosition = 0),
                ),
            )
            val viewModel = createViewModel(initialTab = LibraryTab.SUBSCRIPTIONS)

            val emissions = mutableListOf<LibraryViewState>()
            val subsLoaded = CompletableDeferred<Unit>()
            val queueLoaded = CompletableDeferred<Unit>()
            val subsRevisited = CompletableDeferred<Unit>()
            val collectorJob =
                launch(Dispatchers.Unconfined) {
                    viewModel.state.collect { state ->
                        emissions.add(state)
                        when (val tabState = state.tabState) {
                            is LibraryTabState.Subscriptions -> {
                                if (!tabState.isLoading && !subsLoaded.isCompleted) {
                                    subsLoaded.complete(Unit)
                                } else if (queueLoaded.isCompleted) {
                                    subsRevisited.complete(Unit)
                                }
                            }

                            is LibraryTabState.Queue -> {
                                if (!tabState.isLoading && !queueLoaded.isCompleted) {
                                    queueLoaded.complete(Unit)
                                }
                            }

                            else -> Unit
                        }
                    }
                }

            withTimeout(WAIT_TIMEOUT_MS) { subsLoaded.await() }
            viewModel.onTabSelected(LibraryTab.QUEUE)
            withTimeout(WAIT_TIMEOUT_MS) { queueLoaded.await() }

            val indexBeforeReturn = emissions.size
            viewModel.onTabSelected(LibraryTab.SUBSCRIPTIONS)
            withTimeout(WAIT_TIMEOUT_MS) { subsRevisited.await() }
            delay(SETTLE_DELAY_MS)
            collectorJob.cancel()

            val returnEmissions =
                emissions
                    .drop(indexBeforeReturn)
                    .filter { it.selectedTab == LibraryTab.SUBSCRIPTIONS }
                    .map { assertIs<LibraryTabState.Subscriptions>(it.tabState) }
            assertTrue(returnEmissions.isNotEmpty())
            assertTrue(returnEmissions.none { it.isLoading })
            assertEquals(listOf("Pod One"), returnEmissions.last().subscribedPodcasts.map { it.title })
        }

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

            createViewModel(initialTab = LibraryTab.QUEUE)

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
            val settings = get<Settings>()
            settings.setIsDuplicateQueuePositionsIssueFixed(true)
            seedSortableQueue()

            val viewModel = createViewModel(initialTab = LibraryTab.QUEUE)

            val initialLoaded = CompletableDeferred<Unit>()
            val rearranged = CompletableDeferred<Unit>()
            val sorted = CompletableDeferred<Unit>()
            val collectorJob =
                launch(Dispatchers.Unconfined) {
                    viewModel.state.collect { state ->
                        val tabState = state.tabState as? LibraryTabState.Queue ?: return@collect
                        val ids = tabState.episodes.map { it.id }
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

            val queueState = assertIs<LibraryTabState.Queue>(viewModel.state.value.tabState)
            assertEquals(
                listOf("e1" to 0, "e3" to 1, "e2" to 2),
                queueState.episodes.map { it.id to it.queuePosition },
            )
        }

    @Test
    fun testOnEpisodesSortRequestedWithoutStateCollectorUpdatesRepository() =
        runBlocking {
            val repository = get<EpisodesRepository>()
            val settings = get<Settings>()
            settings.setIsDuplicateQueuePositionsIssueFixed(true)
            seedSortableQueue()

            val viewModel = createViewModel(initialTab = LibraryTab.QUEUE)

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
    fun testQueueStateReflectsPlaybackStateHolderAndIgnoresPositionTicks() =
        assertTabPlaybackStateAndIgnoresPositionTicks(
            tab = LibraryTab.QUEUE,
            playingState = PlayingState.PLAYING,
            seedData = {
                insertEpisodes(episode(id = "e1", podcastId = 1, queuePosition = 0))
            },
            extractPlayback = { tabState ->
                val state = tabState as? LibraryTabState.Queue ?: return@assertTabPlaybackStateAndIgnoresPositionTicks null
                if (state.isLoading || state.episodes.isEmpty()) {
                    null
                } else {
                    state.currentlyPlayingEpisodeId to state.currentlyPlayingEpisodeState
                }
            },
        )

    @Test
    fun testDownloadsStateIncludesDownloadedAndDownloadingAndIgnoresPositionTicks() =
        assertTabPlaybackStateAndIgnoresPositionTicks(
            tab = LibraryTab.DOWNLOADS,
            playingState = PlayingState.PLAYING,
            seedData = {
                insertEpisodes(
                    episode(id = "e1", podcastId = 1, downloadStatus = DownloadStatus.DOWNLOADED),
                    episode(id = "e2", podcastId = 1, downloadStatus = DownloadStatus.DOWNLOADING),
                )
            },
            extractPlayback = { tabState ->
                val state = tabState as? LibraryTabState.Downloads ?: return@assertTabPlaybackStateAndIgnoresPositionTicks null
                if (state.isLoading || state.episodes.isEmpty()) {
                    null
                } else {
                    state.currentlyPlayingEpisodeId to state.currentlyPlayingEpisodeState
                }
            },
            verifyInitialTabState = { tabState ->
                val state = assertIs<LibraryTabState.Downloads>(tabState)
                assertEquals(setOf("e1", "e2"), state.episodes.map { it.id }.toSet())
            },
        )

    @Test
    fun testFavoritesStateReflectsPlaybackStateHolderAndIgnoresPositionTicks() =
        assertTabPlaybackStateAndIgnoresPositionTicks(
            tab = LibraryTab.FAVORITES,
            playingState = PlayingState.LOADING,
            seedData = {
                insertEpisodes(episode(id = "e1", podcastId = 1, isFavorite = true))
            },
            extractPlayback = { tabState ->
                val state = tabState as? LibraryTabState.Favorites ?: return@assertTabPlaybackStateAndIgnoresPositionTicks null
                if (state.isLoading || state.episodes.isEmpty()) {
                    null
                } else {
                    state.currentlyPlayingEpisodeId to state.currentlyPlayingEpisodeState
                }
            },
        )

    @Test
    fun testHistoryStateGroupsByDateReflectsPlaybackStateHolderAndIgnoresPositionTicks() =
        assertTabPlaybackStateAndIgnoresPositionTicks(
            tab = LibraryTab.HISTORY,
            playingState = PlayingState.PLAYING,
            seedData = {
                val timeZone = get<TimeZone>()
                insertEpisodes(episode(id = "e1", podcastId = 1))
                get<SessionActionDao>().insert(
                    SessionAction(
                        sessionId = "s1",
                        episodeId = "e1",
                        podcastId = 1,
                        time = LocalDateTime.parse("2024-01-01T12:00:00").toInstant(timeZone),
                        action = Action.START,
                        playbackSpeed = 1f,
                    ),
                )
            },
            extractPlayback = { tabState ->
                val state = tabState as? LibraryTabState.History ?: return@assertTabPlaybackStateAndIgnoresPositionTicks null
                if (state.isLoading || state.episodesByDate.isEmpty()) {
                    null
                } else {
                    state.currentlyPlayingEpisodeId to state.currentlyPlayingEpisodeState
                }
            },
            verifyInitialTabState = { tabState ->
                val state = assertIs<LibraryTabState.History>(tabState)
                assertEquals(setOf(LocalDate(2024, 1, 1)), state.episodesByDate.keys)
            },
        )

    private fun assertTabPlaybackStateAndIgnoresPositionTicks(
        tab: LibraryTab,
        playingState: PlayingState,
        seedData: suspend () -> Unit,
        extractPlayback: (LibraryTabState) -> Pair<String?, PlayingState>?,
        verifyInitialTabState: (LibraryTabState) -> Unit = {},
    ) = runBlocking {
        val repository = get<EpisodesRepository>()
        val holder = get<PlaybackStateHolder>()
        get<Settings>().setIsDuplicateQueuePositionsIssueFixed(true)
        seedData()
        repository.setCurrentlyPlayingEpisodeId("e1")
        delay(SETTLE_DELAY_MS)

        val viewModel = createViewModel(initialTab = tab)

        val emissions = mutableListOf<LibraryTabState>()
        val initialLoaded = CompletableDeferred<Unit>()
        val playingReceived = CompletableDeferred<Unit>()
        val pausedReceived = CompletableDeferred<Unit>()
        val collectorJob =
            launch(Dispatchers.Unconfined) {
                viewModel.state.collect { state ->
                    val playback = extractPlayback(state.tabState) ?: return@collect
                    emissions.add(state.tabState)
                    if (!initialLoaded.isCompleted) {
                        initialLoaded.complete(Unit)
                    } else if (playback == ("e1" to playingState)) {
                        playingReceived.complete(Unit)
                    } else if (playingReceived.isCompleted && playback.second == PlayingState.NOT_PLAYING) {
                        pausedReceived.complete(Unit)
                    }
                }
            }

        withTimeout(WAIT_TIMEOUT_MS) { initialLoaded.await() }
        val loadedTabState = viewModel.state.value.tabState
        assertNull(extractPlayback(loadedTabState)?.first)
        verifyInitialTabState(loadedTabState)

        holder.updatePlayingState(playingState)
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
        assertNull(extractPlayback(viewModel.state.value.tabState)?.first)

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

        val viewModel = createViewModel(initialTab = LibraryTab.QUEUE)

        val initialLoaded = CompletableDeferred<Unit>()
        val sortedReceived = CompletableDeferred<Unit>()
        val emissionsAfterInitial = mutableListOf<List<String>>()
        val collectorJob =
            launch(Dispatchers.Unconfined) {
                viewModel.state.collect { state ->
                    val tabState = state.tabState as? LibraryTabState.Queue ?: return@collect
                    if (!initialLoaded.isCompleted) {
                        if (tabState.episodes.size == SORTABLE_QUEUE_SIZE) {
                            initialLoaded.complete(Unit)
                        }
                    } else {
                        val ids = tabState.episodes.map { it.id }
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

    private fun createViewModel(
        initialTab: LibraryTab = LibraryTab.QUEUE,
        episodeController: EpisodeController = FakeEpisodeController(),
    ): LibraryViewModel =
        LibraryViewModel(
            initialTab = initialTab,
            episodeController = episodeController,
            settings = get<Settings>(),
            episodesRepository = get<EpisodesRepository>(),
            podcastsAndEpisodesRepository = get<PodcastsAndEpisodesRepository>(),
            sessionHistoryRepository = get<SessionHistoryRepository>(),
            playbackStateHolder = get<PlaybackStateHolder>(),
            timeZone = get<TimeZone>(),
        )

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
