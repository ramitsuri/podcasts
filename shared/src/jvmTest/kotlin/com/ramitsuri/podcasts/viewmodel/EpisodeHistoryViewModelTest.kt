package com.ramitsuri.podcasts.viewmodel

import com.ramitsuri.podcasts.BaseTest
import com.ramitsuri.podcasts.database.dao.interfaces.EpisodesDao
import com.ramitsuri.podcasts.database.dao.interfaces.PodcastsDao
import com.ramitsuri.podcasts.database.dao.interfaces.SessionActionDao
import com.ramitsuri.podcasts.model.Action
import com.ramitsuri.podcasts.model.Episode
import com.ramitsuri.podcasts.model.PlayingState
import com.ramitsuri.podcasts.model.SessionAction
import com.ramitsuri.podcasts.model.ui.EpisodeHistoryViewState
import com.ramitsuri.podcasts.player.PlaybackStateHolder
import com.ramitsuri.podcasts.repositories.EpisodesRepository
import com.ramitsuri.podcasts.repositories.SessionHistoryRepository
import com.ramitsuri.podcasts.utils.EpisodeController
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.koin.test.get
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class EpisodeHistoryViewModelTest : BaseTest() {
    @Test
    fun stateReflectsPlaybackStateHolderAndIgnoresPositionTicks() =
        runBlocking {
            val episodesRepository = get<EpisodesRepository>()
            val sessionHistoryRepository = get<SessionHistoryRepository>()
            val holder = get<PlaybackStateHolder>()
            val timeZone = get<TimeZone>()

            val ep = episode(id = "e1", podcastId = 1)
            get<PodcastsDao>().insert(listOf(podcast(id = 1, subscribed = false)))
            get<EpisodesDao>().insert(listOf(ep))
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
            episodesRepository.setCurrentlyPlayingEpisodeId("e1")
            delay(SETTLE_DELAY_MS)

            val viewModel =
                EpisodeHistoryViewModel(
                    episodeController = stubEpisodeController(),
                    episodesRepository = episodesRepository,
                    repository = sessionHistoryRepository,
                    playbackStateHolder = holder,
                    timeZone = timeZone,
                )

            val emissions = mutableListOf<EpisodeHistoryViewState>()
            val initialLoaded = CompletableDeferred<Unit>()
            val playingReceived = CompletableDeferred<Unit>()
            val pausedReceived = CompletableDeferred<Unit>()
            val collectorJob =
                launch(Dispatchers.Unconfined) {
                    viewModel.state.collect { state ->
                        emissions.add(state)
                        if (!initialLoaded.isCompleted && state.episodesByDate.isNotEmpty()) {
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
            delay(SETTLE_DELAY_MS)
            assertEquals(emissionsBeforeTicks, emissions.size)

            holder.updatePlayingState(PlayingState.NOT_PLAYING)
            withTimeout(WAIT_TIMEOUT_MS) { pausedReceived.await() }
            assertNull(viewModel.state.value.currentlyPlayingEpisodeId)

            collectorJob.cancel()
        }

    private fun stubEpisodeController(): EpisodeController =
        object : EpisodeController {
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
        private const val WAIT_TIMEOUT_MS = 2_000L
        private const val SETTLE_DELAY_MS = 100L
    }
}
