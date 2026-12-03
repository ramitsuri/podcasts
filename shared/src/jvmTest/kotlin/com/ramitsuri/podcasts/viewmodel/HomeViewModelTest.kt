package com.ramitsuri.podcasts.viewmodel

import com.ramitsuri.podcasts.BaseTest
import com.ramitsuri.podcasts.database.dao.interfaces.EpisodesDao
import com.ramitsuri.podcasts.database.dao.interfaces.PodcastsDao
import com.ramitsuri.podcasts.database.dao.interfaces.SessionActionDao
import com.ramitsuri.podcasts.model.Action
import com.ramitsuri.podcasts.model.Episode
import com.ramitsuri.podcasts.model.ForegroundState
import com.ramitsuri.podcasts.model.SessionAction
import com.ramitsuri.podcasts.utils.EpisodeController
import com.ramitsuri.podcasts.utils.ForegroundStateObserver
import com.ramitsuri.podcasts.utils.TestClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.koin.test.get
import org.koin.test.mock.declare
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Clock

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest : BaseTest(timeZone = TimeZone.of("America/New_York")) {
    @Test
    fun `yearEndReviewYear is null outside active window even when sessions exist`() =
        runTest {
            val testDispatcher = UnconfinedTestDispatcher(testScheduler)
            Dispatchers.setMain(testDispatcher)
            val testClock = get<Clock>() as TestClock
            val timeZone = get<TimeZone>()
            testClock.timeZone = timeZone
            testClock.nowLocal = "2026-11-30T23:59:59"
            insertPairedSession(
                start = LocalDateTime.parse("2026-06-15T10:00:00"),
                end = LocalDateTime.parse("2026-06-15T10:30:00"),
            )

            val viewModel = createViewModel()
            val collectorJob = launch { viewModel.state.collect() }

            awaitCondition {
                viewModel.state.value.subscribedPodcasts.isNotEmpty()
            }
            assertNull(viewModel.state.value.yearEndReviewYear)
            collectorJob.cancel()
        }

    @Test
    fun `yearEndReviewYear is null in active window when only prior year sessions exist`() =
        runTest {
            val testDispatcher = UnconfinedTestDispatcher(testScheduler)
            Dispatchers.setMain(testDispatcher)
            val testClock = get<Clock>() as TestClock
            val timeZone = get<TimeZone>()
            testClock.timeZone = timeZone
            testClock.nowLocal = "2026-12-03T10:00:00"
            insertPairedSession(
                start = LocalDateTime.parse("2025-12-15T10:00:00"),
                end = LocalDateTime.parse("2025-12-15T10:30:00"),
            )

            val viewModel = createViewModel()
            val collectorJob = launch { viewModel.state.collect() }

            awaitCondition {
                viewModel.state.value.subscribedPodcasts.isNotEmpty()
            }
            assertNull(viewModel.state.value.yearEndReviewYear)
            collectorJob.cancel()
        }

    @Test
    fun `yearEndReviewYear is review year in December and early January when sessions exist`() =
        runTest {
            val testDispatcher = UnconfinedTestDispatcher(testScheduler)
            Dispatchers.setMain(testDispatcher)
            val testClock = get<Clock>() as TestClock
            val timeZone = get<TimeZone>()
            testClock.timeZone = timeZone
            insertPairedSession(
                start = LocalDateTime.parse("2026-06-15T10:00:00"),
                end = LocalDateTime.parse("2026-06-15T10:30:00"),
            )

            testClock.nowLocal = "2026-12-01T00:00:00"
            val decViewModel = createViewModel()
            val decJob = launch { decViewModel.state.collect() }
            awaitCondition { decViewModel.state.value.yearEndReviewYear == 2026 }
            assertEquals(2026, decViewModel.state.value.yearEndReviewYear)
            decJob.cancel()

            testClock.nowLocal = "2027-01-10T23:59:59"
            val janViewModel = createViewModel()
            val janJob = launch { janViewModel.state.collect() }
            awaitCondition { janViewModel.state.value.yearEndReviewYear == 2026 }
            assertEquals(2026, janViewModel.state.value.yearEndReviewYear)
            janJob.cancel()
        }

    @Test
    fun `yearEndReviewYear re-evaluates date across resubscription after WhileSubscribed timeout`() =
        runTest {
            val testDispatcher = UnconfinedTestDispatcher(testScheduler)
            Dispatchers.setMain(testDispatcher)
            val testClock = get<Clock>() as TestClock
            val timeZone = get<TimeZone>()
            testClock.timeZone = timeZone
            testClock.nowLocal = "2026-11-30T23:59:59"
            insertPairedSession(
                start = LocalDateTime.parse("2026-06-15T10:00:00"),
                end = LocalDateTime.parse("2026-06-15T10:30:00"),
            )

            val viewModel = createViewModel()

            val firstCollector = launch { viewModel.state.collect() }
            awaitCondition { viewModel.state.value.subscribedPodcasts.isNotEmpty() }
            assertNull(viewModel.state.value.yearEndReviewYear)
            firstCollector.cancel()

            advanceTimeBy(RESUBSCRIPTION_TIMEOUT_MS)
            testClock.nowLocal = "2026-12-01T00:00:00"

            val secondCollector = launch { viewModel.state.collect() }
            awaitCondition { viewModel.state.value.yearEndReviewYear == 2026 }
            assertEquals(2026, viewModel.state.value.yearEndReviewYear)
            secondCollector.cancel()

            advanceTimeBy(RESUBSCRIPTION_TIMEOUT_MS)
            testClock.nowLocal = "2027-01-11T00:00:00"

            val thirdCollector = launch { viewModel.state.collect() }
            awaitCondition { viewModel.state.value.yearEndReviewYear == null }
            assertNull(viewModel.state.value.yearEndReviewYear)
            thirdCollector.cancel()
        }

    private fun createViewModel(): HomeViewModel {
        declare<ForegroundStateObserver> {
            object : ForegroundStateObserver {
                override val state: StateFlow<ForegroundState> =
                    MutableStateFlow(ForegroundState(isInForeground = false))
            }
        }
        return HomeViewModel(
            podcastsAndEpisodesRepository = get(),
            episodeController = StubEpisodeController(),
            episodesRepository = get(),
            settings = get(),
            podcastsRepository = get(),
            sessionHistoryRepository = get(),
            clock = get(),
            episodeFetcher = get(),
            timeZone = get(),
        )
    }

    private suspend fun insertPairedSession(
        start: LocalDateTime,
        end: LocalDateTime,
    ) {
        val timeZone = get<TimeZone>()
        get<PodcastsDao>().insert(listOf(podcast(id = 1L, subscribed = true)))
        get<EpisodesDao>().insert(listOf(episode(id = "P1-E1", podcastId = 1L)))
        val dao = get<SessionActionDao>()
        dao.insert(
            SessionAction(
                sessionId = "s1",
                podcastId = 1L,
                episodeId = "P1-E1",
                time = start.toInstant(timeZone),
                action = Action.START,
                playbackSpeed = 1.0f,
            ),
        )
        dao.insert(
            SessionAction(
                sessionId = "s1",
                podcastId = 1L,
                episodeId = "P1-E1",
                time = end.toInstant(timeZone),
                action = Action.STOP,
                playbackSpeed = 1.0f,
            ),
        )
    }

    private suspend fun awaitCondition(condition: () -> Boolean) {
        withTimeout(CONDITION_TIMEOUT_MS) {
            while (!condition()) {
                kotlinx.coroutines.delay(POLL_INTERVAL_MS)
            }
        }
    }

    @Suppress("EmptyFunctionBlock")
    private class StubEpisodeController : EpisodeController {
        override fun onEpisodePlayClicked(episode: Episode) {}

        override fun onEpisodePauseClicked() {}

        override fun onEpisodeAddToQueueClicked(episode: Episode) {}

        override fun onEpisodeRemoveFromQueueClicked(episode: Episode) {}

        override fun onEpisodeDownloadClicked(episode: Episode) {}

        override fun onEpisodeRemoveDownloadClicked(episode: Episode) {}

        override fun onEpisodeCancelDownloadClicked(episode: Episode) {}

        override fun onEpisodePlayedClicked(episodeId: String) {}

        override fun onEpisodeNotPlayedClicked(episodeId: String) {}

        override fun onEpisodeMarkFavorite(episodeId: String) {}

        override fun onEpisodeMarkNotFavorite(episodeId: String) {}
    }

    companion object {
        private const val RESUBSCRIPTION_TIMEOUT_MS = 5_100L
        private const val CONDITION_TIMEOUT_MS = 5_000L
        private const val POLL_INTERVAL_MS = 10L
    }
}
