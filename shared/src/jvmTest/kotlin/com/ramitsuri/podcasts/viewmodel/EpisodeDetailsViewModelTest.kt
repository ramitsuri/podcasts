package com.ramitsuri.podcasts.viewmodel

import com.ramitsuri.podcasts.BaseTest
import com.ramitsuri.podcasts.database.dao.interfaces.EpisodesDao
import com.ramitsuri.podcasts.database.dao.interfaces.PodcastsDao
import com.ramitsuri.podcasts.model.Episode
import com.ramitsuri.podcasts.model.PlayingState
import com.ramitsuri.podcasts.model.ui.EpisodeDetailsViewState
import com.ramitsuri.podcasts.player.PlaybackStateHolder
import com.ramitsuri.podcasts.repositories.EpisodesRepository
import com.ramitsuri.podcasts.repositories.PodcastsAndEpisodesRepository
import com.ramitsuri.podcasts.utils.EpisodeController
import com.ramitsuri.podcasts.utils.RemoteConfigHelper
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.koin.test.get
import kotlin.test.Test
import kotlin.test.assertEquals

class EpisodeDetailsViewModelTest : BaseTest() {
    @Test
    fun stateTracksOnlyMatchingActiveEpisodeAndIgnoresPositionTicks() =
        runBlocking {
            val episodesRepository = get<EpisodesRepository>()
            val podcastsAndEpisodesRepository = get<PodcastsAndEpisodesRepository>()
            val holder = get<PlaybackStateHolder>()
            val ep1 = episode(id = "e1", podcastId = 1)
            val ep2 = episode(id = "e2", podcastId = 1)
            get<PodcastsDao>().insert(listOf(podcast(id = 1, subscribed = false)))
            get<EpisodesDao>().insert(listOf(ep1, ep2))
            episodesRepository.setCurrentlyPlayingEpisodeId("e2")
            holder.updatePlayingState(PlayingState.PLAYING)
            delay(SETTLE_DELAY_MS)

            val viewModel =
                EpisodeDetailsViewModel(
                    episodeId = "e1",
                    podcastId = 1L,
                    podcastsAndEpisodesRepository = podcastsAndEpisodesRepository,
                    episodeController = stubEpisodeController(),
                    playbackStateHolder = holder,
                    remoteConfigHelper = stubRemoteConfigHelper(),
                )

            val emissions = mutableListOf<EpisodeDetailsViewState>()
            val initialLoaded = CompletableDeferred<Unit>()
            val matchingPlayingReceived = CompletableDeferred<Unit>()
            val pausedReceived = CompletableDeferred<Unit>()
            val collectorJob =
                launch(Dispatchers.Unconfined) {
                    viewModel.state.collect { state ->
                        emissions.add(state)
                        if (!initialLoaded.isCompleted && state.episode?.id == "e1") {
                            initialLoaded.complete(Unit)
                        } else if (state.playingState == PlayingState.PLAYING) {
                            matchingPlayingReceived.complete(Unit)
                        } else if (matchingPlayingReceived.isCompleted &&
                            state.playingState == PlayingState.NOT_PLAYING
                        ) {
                            pausedReceived.complete(Unit)
                        }
                    }
                }

            withTimeout(WAIT_TIMEOUT_MS) { initialLoaded.await() }
            assertEquals(PlayingState.NOT_PLAYING, viewModel.state.value.playingState)

            episodesRepository.setCurrentlyPlayingEpisodeId("e1")
            withTimeout(WAIT_TIMEOUT_MS) { matchingPlayingReceived.await() }
            delay(SETTLE_DELAY_MS)

            val emissionsBeforeTicks = emissions.size
            holder.updatePosition(1_000L)
            holder.updatePosition(2_000L)
            delay(SETTLE_DELAY_MS)
            assertEquals(emissionsBeforeTicks, emissions.size)

            holder.updatePlayingState(PlayingState.NOT_PLAYING)
            withTimeout(WAIT_TIMEOUT_MS) { pausedReceived.await() }
            assertEquals(PlayingState.NOT_PLAYING, viewModel.state.value.playingState)

            collectorJob.cancel()
        }

    private fun stubRemoteConfigHelper(): RemoteConfigHelper =
        object : RemoteConfigHelper {
            override suspend fun initialize() {}

            override suspend fun isDevicePrivileged(): Boolean = false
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
