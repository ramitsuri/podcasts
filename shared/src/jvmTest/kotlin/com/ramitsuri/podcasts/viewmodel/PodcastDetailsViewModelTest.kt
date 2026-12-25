package com.ramitsuri.podcasts.viewmodel

import com.ramitsuri.podcasts.BaseTest
import com.ramitsuri.podcasts.database.dao.interfaces.EpisodesDao
import com.ramitsuri.podcasts.database.dao.interfaces.PodcastsDao
import com.ramitsuri.podcasts.model.Episode
import com.ramitsuri.podcasts.model.PlayingState
import com.ramitsuri.podcasts.model.PodcastResult
import com.ramitsuri.podcasts.model.ui.PodcastDetailsViewState
import com.ramitsuri.podcasts.network.api.interfaces.EpisodesApi
import com.ramitsuri.podcasts.network.model.EpisodeDto
import com.ramitsuri.podcasts.network.model.EpisodeResponseDto
import com.ramitsuri.podcasts.network.model.EpisodesResponseDto
import com.ramitsuri.podcasts.network.model.GetEpisodesRequest
import com.ramitsuri.podcasts.player.PlaybackStateHolder
import com.ramitsuri.podcasts.repositories.EpisodesRepository
import com.ramitsuri.podcasts.repositories.PodcastsAndEpisodesRepository
import com.ramitsuri.podcasts.repositories.PodcastsRepository
import com.ramitsuri.podcasts.utils.EpisodeController
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.koin.test.get
import org.koin.test.mock.declare
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PodcastDetailsViewModelTest : BaseTest() {
    @Test
    fun stateReflectsActiveEpisodeAndPlayingStateAndIgnoresPositionTicks() =
        runBlocking {
            val episodesRepository = get<EpisodesRepository>()
            val podcastsRepository = get<PodcastsRepository>()
            val podcastsAndEpisodesRepository = get<PodcastsAndEpisodesRepository>()
            val holder = get<PlaybackStateHolder>()
            val ep = episode(id = "e1", podcastId = 1)
            get<PodcastsDao>().insert(listOf(podcast(id = 1, subscribed = false)))
            get<EpisodesDao>().insert(listOf(ep))
            episodesRepository.setCurrentlyPlayingEpisodeId("e1")
            delay(SETTLE_DELAY_MS)

            val viewModel =
                PodcastDetailsViewModel(
                    shouldRefreshPodcast = false,
                    podcastId = 1L,
                    podcastsAndEpisodesRepository = podcastsAndEpisodesRepository,
                    episodesRepository = episodesRepository,
                    episodeController = stubEpisodeController(),
                    playbackStateHolder = holder,
                    repository = podcastsRepository,
                    longLivingScope = get<CoroutineScope>(),
                )

            val emissions = mutableListOf<PodcastDetailsViewState>()
            val initialLoaded = CompletableDeferred<Unit>()
            val playingReceived = CompletableDeferred<Unit>()
            val pausedReceived = CompletableDeferred<Unit>()
            val collectorJob =
                launch(Dispatchers.Unconfined) {
                    viewModel.state.collect { state ->
                        emissions.add(state)
                        if (!initialLoaded.isCompleted && state.podcastWithEpisodes != null) {
                            initialLoaded.complete(Unit)
                        } else if (state.currentlyPlayingEpisodeId == "e1" &&
                            state.playingState == PlayingState.PLAYING
                        ) {
                            playingReceived.complete(Unit)
                        } else if (playingReceived.isCompleted &&
                            state.playingState == PlayingState.NOT_PLAYING
                        ) {
                            pausedReceived.complete(Unit)
                        }
                    }
                }

            withTimeout(WAIT_TIMEOUT_MS) { initialLoaded.await() }
            assertEquals("e1", viewModel.state.value.currentlyPlayingEpisodeId)
            assertEquals(PlayingState.NOT_PLAYING, viewModel.state.value.playingState)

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
            assertEquals("e1", viewModel.state.value.currentlyPlayingEpisodeId)
            assertEquals(PlayingState.NOT_PLAYING, viewModel.state.value.playingState)

            collectorJob.cancel()
        }

    @Test
    fun openingPodcastClearsNewEpisodesSinceUnconditionally() =
        runBlocking {
            val podcastsRepository = get<PodcastsRepository>()
            get<PodcastsDao>().insert(
                listOf(podcast(id = 1L, subscribed = true).copy(newEpisodesSince = 1_000L)),
            )
            get<EpisodesDao>().insert(
                listOf(episode(id = "e1", podcastId = 1L).copy(datePublished = 500L)),
            )

            PodcastDetailsViewModel(
                shouldRefreshPodcast = false,
                podcastId = 1L,
                podcastsAndEpisodesRepository = get(),
                episodesRepository = get(),
                episodeController = stubEpisodeController(),
                playbackStateHolder = get(),
                repository = podcastsRepository,
                longLivingScope = get<CoroutineScope>(),
            )

            withTimeout(WAIT_TIMEOUT_MS) {
                while (podcastsRepository.get(1L)?.newEpisodesSince != null) {
                    delay(10L)
                }
            }
            assertNull(podcastsRepository.get(1L)?.newEpisodesSince)
            assertEquals(false, podcastsRepository.get(1L)?.hasNewEpisodes)
        }

    @Test
    fun openingPodcastWithRefreshClearsBeforeRefreshingSoNewEpisodesRemain() =
        runBlocking {
            val podcastsRepository = get<PodcastsRepository>()
            val fetchStarted = CompletableDeferred<Long?>()
            declare<EpisodesApi> {
                object : EpisodesApi {
                    override suspend fun getByPodcastId(
                        request: GetEpisodesRequest,
                    ): PodcastResult<EpisodesResponseDto> {
                        fetchStarted.complete(podcastsRepository.get(1L)?.newEpisodesSince)
                        return PodcastResult.Success(
                            EpisodesResponseDto(
                                items =
                                    listOf(
                                        EpisodeDto(
                                            id = "e2",
                                            podcastId = 1L,
                                            title = "New Episode",
                                            description = "",
                                            link = "",
                                            enclosureUrl = "",
                                            datePublished = 2_000L,
                                            duration = null,
                                            explicit = 0,
                                            episode = null,
                                            season = null,
                                        ),
                                    ),
                            ),
                        )
                    }

                    override suspend fun getById(
                        id: String,
                        podcastId: Long,
                    ): PodcastResult<EpisodeResponseDto> = error("Not used")
                }
            }

            get<PodcastsDao>().insert(
                listOf(podcast(id = 1L, subscribed = true).copy(newEpisodesSince = 1_000L)),
            )
            get<EpisodesDao>().insert(
                listOf(episode(id = "e1", podcastId = 1L).copy(datePublished = 500L)),
            )

            PodcastDetailsViewModel(
                shouldRefreshPodcast = true,
                podcastId = 1L,
                podcastsAndEpisodesRepository = get(),
                episodesRepository = get(),
                episodeController = stubEpisodeController(),
                playbackStateHolder = get(),
                repository = podcastsRepository,
                longLivingScope = get<CoroutineScope>(),
            )

            val valueWhenFetchStarted = withTimeout(WAIT_TIMEOUT_MS) { fetchStarted.await() }
            assertNull(valueWhenFetchStarted)

            withTimeout(WAIT_TIMEOUT_MS) {
                while (podcastsRepository.get(1L)?.newEpisodesSince == null) {
                    delay(10L)
                }
            }
            assertEquals(2_000L, podcastsRepository.get(1L)?.newEpisodesSince)
        }

    @Test
    fun loadOlderEpisodesLeavesNewEpisodesSinceUnchanged() =
        runBlocking {
            val podcastsRepository = get<PodcastsRepository>()
            var nextItems =
                listOf(
                    EpisodeDto(
                        id = "e0",
                        podcastId = 1L,
                        title = "Older Episode",
                        description = "",
                        link = "",
                        enclosureUrl = "",
                        datePublished = 400L,
                        duration = null,
                        explicit = 0,
                        episode = null,
                        season = null,
                    ),
                )
            declare<EpisodesApi> {
                object : EpisodesApi {
                    override suspend fun getByPodcastId(
                        request: GetEpisodesRequest,
                    ): PodcastResult<EpisodesResponseDto> =
                        PodcastResult.Success(EpisodesResponseDto(items = nextItems))

                    override suspend fun getById(
                        id: String,
                        podcastId: Long,
                    ): PodcastResult<EpisodeResponseDto> = error("Not used")
                }
            }
            val episodesRepository = get<EpisodesRepository>()

            get<PodcastsDao>().insert(
                listOf(podcast(id = 1L, subscribed = true).copy(newEpisodesSince = null)),
            )
            get<EpisodesDao>().insert(
                listOf(episode(id = "e1", podcastId = 1L).copy(datePublished = 1_000L)),
            )

            val viewModel =
                PodcastDetailsViewModel(
                    shouldRefreshPodcast = false,
                    podcastId = 1L,
                    podcastsAndEpisodesRepository = get(),
                    episodesRepository = episodesRepository,
                    episodeController = stubEpisodeController(),
                    playbackStateHolder = get(),
                    repository = podcastsRepository,
                    longLivingScope = get<CoroutineScope>(),
                )

            val initialLoaded = CompletableDeferred<Unit>()
            val collectorJob =
                launch(Dispatchers.Unconfined) {
                    viewModel.state.collect { state ->
                        if (!initialLoaded.isCompleted && state.podcastWithEpisodes != null) {
                            initialLoaded.complete(Unit)
                        }
                    }
                }
            withTimeout(WAIT_TIMEOUT_MS) { initialLoaded.await() }

            // When newEpisodesSince is null
            viewModel.onLoadOlderEpisodesRequested(10L)
            withTimeout(WAIT_TIMEOUT_MS) {
                while (episodesRepository.getEpisode("e0") == null) {
                    delay(10L)
                }
            }
            delay(SETTLE_DELAY_MS)
            assertNull(podcastsRepository.get(1L)?.newEpisodesSince)

            // When newEpisodesSince is already set
            podcastsRepository.setNewEpisodesSince(id = 1L, newEpisodesSince = 1_500L)
            nextItems =
                listOf(
                    EpisodeDto(
                        id = "e_older",
                        podcastId = 1L,
                        title = "Even Older Episode",
                        description = "",
                        link = "",
                        enclosureUrl = "",
                        datePublished = 300L,
                        duration = null,
                        explicit = 0,
                        episode = null,
                        season = null,
                    ),
                )
            viewModel.onLoadOlderEpisodesRequested(10L)
            withTimeout(WAIT_TIMEOUT_MS) {
                while (episodesRepository.getEpisode("e_older") == null) {
                    delay(10L)
                }
            }
            delay(SETTLE_DELAY_MS)
            assertEquals(1_500L, podcastsRepository.get(1L)?.newEpisodesSince)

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
