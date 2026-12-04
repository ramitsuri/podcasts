package com.ramitsuri.podcasts.viewmodel

import com.ramitsuri.podcasts.BaseTest
import com.ramitsuri.podcasts.database.dao.interfaces.EpisodesDao
import com.ramitsuri.podcasts.database.dao.interfaces.PodcastsDao
import com.ramitsuri.podcasts.model.PlayingState
import com.ramitsuri.podcasts.model.ui.LibraryViewState
import com.ramitsuri.podcasts.player.PlaybackStateHolder
import com.ramitsuri.podcasts.repositories.EpisodesRepository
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

class LibraryViewModelTest : BaseTest() {
    @Test
    fun stateReflectsPlayingArtworkAndIgnoresPositionTicks() =
        runBlocking {
            val repository = get<EpisodesRepository>()
            val holder = get<PlaybackStateHolder>()
            val ep = episode(id = "e1", podcastId = 1)
            val ep2 = episode(id = "e2", podcastId = 2)
            get<PodcastsDao>().insert(
                listOf(
                    podcast(id = 1, subscribed = false).copy(artwork = "https://example.com/art.png"),
                    podcast(id = 2, subscribed = false).copy(artwork = "https://example.com/art2.png"),
                ),
            )
            get<EpisodesDao>().insert(listOf(ep, ep2))
            repository.setCurrentlyPlayingEpisodeId("e1")
            delay(SETTLE_DELAY_MS)

            val viewModel = LibraryViewModel(playbackStateHolder = holder)
            val emissions = mutableListOf<LibraryViewState>()
            val playingReceived = CompletableDeferred<Unit>()
            val switchedReceived = CompletableDeferred<Unit>()
            val pausedReceived = CompletableDeferred<Unit>()
            val collectorJob =
                launch(Dispatchers.Unconfined) {
                    viewModel.state.collect { state ->
                        emissions.add(state)
                        when (state.currentlyPlayingEpisodeArtworkUrl) {
                            "https://example.com/art.png" -> playingReceived.complete(Unit)
                            "https://example.com/art2.png" -> switchedReceived.complete(Unit)
                            null -> if (switchedReceived.isCompleted) pausedReceived.complete(Unit)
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
            holder.updatePosition(3_000L)
            holder.setTrimSilence(true)
            holder.setPlaybackSpeed(1.5f)
            delay(SETTLE_DELAY_MS)
            assertEquals(emissionsBeforeTicks, emissions.size)

            repository.setCurrentlyPlayingEpisodeId("e2")
            withTimeout(WAIT_TIMEOUT_MS) { switchedReceived.await() }
            assertEquals(
                "https://example.com/art2.png",
                viewModel.state.value.currentlyPlayingEpisodeArtworkUrl,
            )

            holder.updatePlayingState(PlayingState.LOADING)
            delay(SETTLE_DELAY_MS)
            assertEquals(
                "https://example.com/art2.png",
                viewModel.state.value.currentlyPlayingEpisodeArtworkUrl,
            )

            holder.updatePlayingState(PlayingState.NOT_PLAYING)
            withTimeout(WAIT_TIMEOUT_MS) { pausedReceived.await() }
            assertNull(viewModel.state.value.currentlyPlayingEpisodeArtworkUrl)

            collectorJob.cancel()
        }

    companion object {
        private const val WAIT_TIMEOUT_MS = 2_000L
        private const val SETTLE_DELAY_MS = 100L
    }
}
