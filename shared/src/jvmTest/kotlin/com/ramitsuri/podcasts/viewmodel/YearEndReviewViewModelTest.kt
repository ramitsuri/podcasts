package com.ramitsuri.podcasts.viewmodel

import com.ramitsuri.podcasts.BaseTest
import com.ramitsuri.podcasts.database.dao.interfaces.EpisodesDao
import com.ramitsuri.podcasts.database.dao.interfaces.PodcastsDao
import com.ramitsuri.podcasts.database.dao.interfaces.SessionActionDao
import com.ramitsuri.podcasts.model.Action
import com.ramitsuri.podcasts.model.SessionAction
import com.ramitsuri.podcasts.model.ui.YearEndReviewViewState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.koin.test.get
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class YearEndReviewViewModelTest : BaseTest(timeZone = TimeZone.of("America/New_York")) {
    @Test
    fun `emits Data scoped to passed year when sessions exist for that year`() =
        runBlocking {
            insertPairedSession(
                episodeId = "P1-E1",
                sessionId = "s-2025",
                start = LocalDateTime.parse("2025-06-15T10:00:00"),
                end = LocalDateTime.parse("2025-06-15T10:30:00"),
            )
            insertPairedSession(
                episodeId = "P1-E2",
                sessionId = "s-2026-1",
                start = LocalDateTime.parse("2026-06-15T10:00:00"),
                end = LocalDateTime.parse("2026-06-15T10:30:00"),
            )
            insertPairedSession(
                episodeId = "P1-E3",
                sessionId = "s-2026-2",
                start = LocalDateTime.parse("2026-07-15T10:00:00"),
                end = LocalDateTime.parse("2026-07-15T10:30:00"),
            )

            val viewModel =
                YearEndReviewViewModel(
                    year = 2026,
                    podcastsRepository = get(),
                    sessionHistoryRepository = get(),
                    timeZone = get(),
                )

            val state = viewModel.state.first { it !is YearEndReviewViewState.Loading }
            val data = assertIs<YearEndReviewViewState.Data>(state)
            viewModel.onNextPage()
            val updatedData = assertIs<YearEndReviewViewState.Data>(viewModel.state.value)
            val totalEpisodesPage =
                assertIs<YearEndReviewViewState.Data.PageInfo.TotalEpisodesListened>(
                    updatedData.getPageInfo(),
                )

            assertEquals(2026, totalEpisodesPage.year)
            assertEquals(2, totalEpisodesPage.episodes)
            assertEquals(data.totalPages, updatedData.totalPages)
        }

    @Test
    fun `emits Error when passed year has no sessions`(): Unit =
        runBlocking {
            insertPairedSession(
                episodeId = "P1-E1",
                sessionId = "s-2025",
                start = LocalDateTime.parse("2025-06-15T10:00:00"),
                end = LocalDateTime.parse("2025-06-15T10:30:00"),
            )

            val viewModel =
                YearEndReviewViewModel(
                    year = 2026,
                    podcastsRepository = get(),
                    sessionHistoryRepository = get(),
                    timeZone = get(),
                )

            val state = viewModel.state.first { it !is YearEndReviewViewState.Loading }
            assertIs<YearEndReviewViewState.Error>(state)
        }

    @Test
    fun `emits Data for passed 2025 year when both 2025 and 2026 sessions exist`(): Unit =
        runBlocking {
            insertPairedSession(
                episodeId = "P1-E1",
                sessionId = "s-2025",
                start = LocalDateTime.parse("2025-06-15T10:00:00"),
                end = LocalDateTime.parse("2025-06-15T10:30:00"),
            )
            insertPairedSession(
                episodeId = "P1-E2",
                sessionId = "s-2026",
                start = LocalDateTime.parse("2026-06-15T10:00:00"),
                end = LocalDateTime.parse("2026-06-15T10:30:00"),
            )

            val viewModel =
                YearEndReviewViewModel(
                    year = 2025,
                    podcastsRepository = get(),
                    sessionHistoryRepository = get(),
                    timeZone = get(),
                )

            viewModel.state.first { it !is YearEndReviewViewState.Loading }
            viewModel.onNextPage()
            val updatedData = assertIs<YearEndReviewViewState.Data>(viewModel.state.value)
            val totalEpisodesPage =
                assertIs<YearEndReviewViewState.Data.PageInfo.TotalEpisodesListened>(
                    updatedData.getPageInfo(),
                )

            assertEquals(2025, totalEpisodesPage.year)
            assertEquals(1, totalEpisodesPage.episodes)
        }

    private suspend fun insertPairedSession(
        episodeId: String,
        sessionId: String,
        start: LocalDateTime,
        end: LocalDateTime,
    ) {
        val timeZone = get<TimeZone>()
        get<PodcastsDao>().insert(listOf(podcast(id = 1L, subscribed = true)))
        get<EpisodesDao>().insert(listOf(episode(id = episodeId, podcastId = 1L)))
        val dao = get<SessionActionDao>()
        dao.insert(
            SessionAction(
                sessionId = sessionId,
                podcastId = 1L,
                episodeId = episodeId,
                time = start.toInstant(timeZone),
                action = Action.START,
                playbackSpeed = 1.0f,
            ),
        )
        dao.insert(
            SessionAction(
                sessionId = sessionId,
                podcastId = 1L,
                episodeId = episodeId,
                time = end.toInstant(timeZone),
                action = Action.STOP,
                playbackSpeed = 1.0f,
            ),
        )
    }
}
