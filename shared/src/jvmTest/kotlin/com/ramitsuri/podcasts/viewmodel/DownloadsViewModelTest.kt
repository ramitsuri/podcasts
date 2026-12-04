package com.ramitsuri.podcasts.viewmodel

import com.ramitsuri.podcasts.BaseTest
import com.ramitsuri.podcasts.database.dao.interfaces.EpisodesDao
import com.ramitsuri.podcasts.database.dao.interfaces.PodcastsDao
import com.ramitsuri.podcasts.model.DownloadStatus
import com.ramitsuri.podcasts.model.Episode
import com.ramitsuri.podcasts.model.PlayingState
import com.ramitsuri.podcasts.model.ui.DownloadsViewState
import com.ramitsuri.podcasts.player.PlaybackStateHolder
import com.ramitsuri.podcasts.repositories.EpisodesRepository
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

class DownloadsViewModelTest : BaseTest() {
    @Test
    fun stateReflectsPlaybackStateHolderAndIgnoresPositionTicks() =
        runBlocking {
            val repository = get<EpisodesRepository>()
            val holder = get<PlaybackStateHolder>()
            val ep = episode(id = "e1", podcastId = 1, downloadStatus = DownloadStatus.DOWNLOADED)
            get<PodcastsDao>().insert(listOf(podcast(id = 1, subscribed = false)))
            get<EpisodesDao>().insert(listOf(ep))
            repository.setCurrentlyPlayingEpisodeId("e1")
            delay(SETTLE_DELAY_MS)

            val viewModel =
                DownloadsViewModel(
                    episodeController = stubEpisodeController(),
                    playbackStateHolder = holder,
                    episodesRepository = repository,
                )

            val emissions = mutableListOf<DownloadsViewState>()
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
