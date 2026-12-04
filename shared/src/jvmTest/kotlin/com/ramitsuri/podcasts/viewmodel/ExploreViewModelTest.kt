package com.ramitsuri.podcasts.viewmodel

import com.ramitsuri.podcasts.BaseTest
import com.ramitsuri.podcasts.database.dao.interfaces.EpisodesDao
import com.ramitsuri.podcasts.database.dao.interfaces.PodcastsDao
import com.ramitsuri.podcasts.model.PlayingState
import com.ramitsuri.podcasts.model.ui.ExploreViewState
import com.ramitsuri.podcasts.player.PlaybackStateHolder
import com.ramitsuri.podcasts.repositories.EpisodesRepository
import com.ramitsuri.podcasts.repositories.TrendingPodcastsRepository
import com.ramitsuri.podcasts.settings.Settings
import com.ramitsuri.podcasts.utils.CategoryHelper
import com.ramitsuri.podcasts.utils.LanguageHelper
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
import kotlin.time.Clock

class ExploreViewModelTest : BaseTest() {
    @Test
    fun stateReflectsPlayingArtworkAndIgnoresPositionTicks() =
        runBlocking {
            val episodesRepository = get<EpisodesRepository>()
            val trendingPodcastsRepository = get<TrendingPodcastsRepository>()
            val holder = get<PlaybackStateHolder>()
            val settings = get<Settings>()
            val clock = get<Clock>()

            settings.setLastTrendingPodcastsFetchTime(clock.now())
            get<PodcastsDao>().insert(
                listOf(podcast(id = 1, subscribed = false).copy(artwork = "https://example.com/explore-art.png")),
            )
            get<EpisodesDao>().insert(listOf(episode(id = "e1", podcastId = 1)))
            episodesRepository.setCurrentlyPlayingEpisodeId("e1")
            delay(SETTLE_DELAY_MS)

            val viewModel =
                ExploreViewModel(
                    trendingPodcastsRepository = trendingPodcastsRepository,
                    playbackStateHolder = holder,
                    settings = settings,
                    clock = clock,
                    languageHelper = stubLanguageHelper(),
                    categoryHelper = get<CategoryHelper>(),
                )

            val emissions = mutableListOf<ExploreViewState>()
            val playingReceived = CompletableDeferred<Unit>()
            val pausedReceived = CompletableDeferred<Unit>()
            val collectorJob =
                launch(Dispatchers.Unconfined) {
                    viewModel.state.collect { state ->
                        emissions.add(state)
                        if (state.currentlyPlayingEpisodeArtworkUrl == "https://example.com/explore-art.png") {
                            playingReceived.complete(Unit)
                        } else if (playingReceived.isCompleted && state.currentlyPlayingEpisodeArtworkUrl == null) {
                            pausedReceived.complete(Unit)
                        }
                    }
                }

            assertNull(viewModel.state.value.currentlyPlayingEpisodeArtworkUrl)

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
            assertNull(viewModel.state.value.currentlyPlayingEpisodeArtworkUrl)

            collectorJob.cancel()
        }

    private fun stubLanguageHelper(): LanguageHelper =
        object : LanguageHelper {
            override fun getAvailableLanguages(): List<String> = listOf("English")

            override fun getLanguageCodesForLanguages(languages: List<String>): List<String> = listOf("en")

            override fun getDefaultLanguages(): List<String> = listOf("English")
        }

    companion object {
        private const val WAIT_TIMEOUT_MS = 2_000L
        private const val SETTLE_DELAY_MS = 100L
    }
}
