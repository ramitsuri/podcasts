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
import com.ramitsuri.podcasts.repositories.PodcastsRepository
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
import kotlin.test.assertNull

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
                    podcastsRepository = get(),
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

    @Test
    fun openingEpisodeAtOrAfterNewEpisodesSinceClearsIndicator() =
        runBlocking {
            val podcastsRepository = get<PodcastsRepository>()
            get<PodcastsDao>().insert(
                listOf(podcast(id = 1L, subscribed = true).copy(newEpisodesSince = 1_000L)),
            )
            get<EpisodesDao>().insert(
                listOf(episode(id = "e1", podcastId = 1L).copy(datePublished = 1_000L)),
            )

            val viewModel =
                EpisodeDetailsViewModel(
                    episodeId = "e1",
                    podcastId = 1L,
                    podcastsAndEpisodesRepository = get(),
                    podcastsRepository = podcastsRepository,
                    episodeController = stubEpisodeController(),
                    playbackStateHolder = get(),
                    remoteConfigHelper = stubRemoteConfigHelper(),
                )

            val loaded = CompletableDeferred<Unit>()
            val collectorJob =
                launch(Dispatchers.Unconfined) {
                    viewModel.state.collect { state ->
                        if (state.episode?.id == "e1") {
                            loaded.complete(Unit)
                        }
                    }
                }

            withTimeout(WAIT_TIMEOUT_MS) { loaded.await() }
            delay(SETTLE_DELAY_MS)
            assertNull(podcastsRepository.get(1L)?.newEpisodesSince)

            collectorJob.cancel()
        }

    @Test
    fun openingEpisodeNewerThanNewEpisodesSinceClearsIndicatorOnceAndIgnoresPlaybackEmissions() =
        runBlocking {
            val podcastsRepository = get<PodcastsRepository>()
            val holder = get<PlaybackStateHolder>()
            val episodesRepository = get<EpisodesRepository>()
            get<PodcastsDao>().insert(
                listOf(podcast(id = 1L, subscribed = true).copy(newEpisodesSince = 1_000L)),
            )
            get<EpisodesDao>().insert(
                listOf(episode(id = "e1", podcastId = 1L).copy(datePublished = 2_000L)),
            )

            val viewModel =
                EpisodeDetailsViewModel(
                    episodeId = "e1",
                    podcastId = 1L,
                    podcastsAndEpisodesRepository = get(),
                    podcastsRepository = podcastsRepository,
                    episodeController = stubEpisodeController(),
                    playbackStateHolder = holder,
                    remoteConfigHelper = stubRemoteConfigHelper(),
                )

            val loaded = CompletableDeferred<Unit>()
            val playingReceived = CompletableDeferred<Unit>()
            val collectorJob =
                launch(Dispatchers.Unconfined) {
                    viewModel.state.collect { state ->
                        if (state.episode?.id == "e1") {
                            loaded.complete(Unit)
                        }
                        if (state.playingState == PlayingState.PLAYING) {
                            playingReceived.complete(Unit)
                        }
                    }
                }

            withTimeout(WAIT_TIMEOUT_MS) { loaded.await() }
            delay(SETTLE_DELAY_MS)
            assertNull(podcastsRepository.get(1L)?.newEpisodesSince)

            podcastsRepository.setNewEpisodesSince(id = 1L, newEpisodesSince = 1_500L)
            episodesRepository.setCurrentlyPlayingEpisodeId("e1")
            holder.updatePlayingState(PlayingState.PLAYING)
            withTimeout(WAIT_TIMEOUT_MS) { playingReceived.await() }
            holder.updatePosition(1_000L)
            holder.updatePlayingState(PlayingState.NOT_PLAYING)
            delay(SETTLE_DELAY_MS)
            assertEquals(1_500L, podcastsRepository.get(1L)?.newEpisodesSince)

            collectorJob.cancel()
        }

    @Test
    fun openingEpisodeOlderThanNewEpisodesSincePreservesIndicator() =
        runBlocking {
            val podcastsRepository = get<PodcastsRepository>()
            get<PodcastsDao>().insert(
                listOf(podcast(id = 1L, subscribed = true).copy(newEpisodesSince = 1_000L)),
            )
            get<EpisodesDao>().insert(
                listOf(episode(id = "e1", podcastId = 1L).copy(datePublished = 999L)),
            )

            val viewModel =
                EpisodeDetailsViewModel(
                    episodeId = "e1",
                    podcastId = 1L,
                    podcastsAndEpisodesRepository = get(),
                    podcastsRepository = podcastsRepository,
                    episodeController = stubEpisodeController(),
                    playbackStateHolder = get(),
                    remoteConfigHelper = stubRemoteConfigHelper(),
                )

            val loaded = CompletableDeferred<Unit>()
            val collectorJob =
                launch(Dispatchers.Unconfined) {
                    viewModel.state.collect { state ->
                        if (state.episode?.id == "e1") {
                            loaded.complete(Unit)
                        }
                    }
                }

            withTimeout(WAIT_TIMEOUT_MS) { loaded.await() }
            delay(SETTLE_DELAY_MS)
            assertEquals(1_000L, podcastsRepository.get(1L)?.newEpisodesSince)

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
