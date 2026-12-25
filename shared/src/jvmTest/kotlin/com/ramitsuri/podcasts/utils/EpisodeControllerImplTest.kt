package com.ramitsuri.podcasts.utils

import com.ramitsuri.podcasts.BaseTest
import com.ramitsuri.podcasts.database.dao.interfaces.EpisodesDao
import com.ramitsuri.podcasts.database.dao.interfaces.PodcastsDao
import com.ramitsuri.podcasts.model.Episode
import com.ramitsuri.podcasts.model.PlayingState
import com.ramitsuri.podcasts.model.ui.SleepTimer
import com.ramitsuri.podcasts.player.PlaybackStateHolder
import com.ramitsuri.podcasts.player.PlayerController
import com.ramitsuri.podcasts.repositories.EpisodesRepository
import com.ramitsuri.podcasts.repositories.PodcastsRepository
import com.ramitsuri.podcasts.settings.Settings
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.runBlocking
import org.koin.test.get
import org.koin.test.mock.declare
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EpisodeControllerImplTest : BaseTest() {
    @Test
    fun onEpisodePlayedClickedWhenActiveAndPausedDoesNotStartNextEpisode() =
        runBlocking {
            val fakePlayer = FakePlayerController()
            declare<PlayerController> { fakePlayer }

            val repository = get<EpisodesRepository>()
            get<PlaybackStateHolder>().updatePlayingState(PlayingState.NOT_PLAYING)
            insertEpisodes(
                episode(id = "e1", podcastId = 1, queuePosition = 0),
                episode(id = "e2", podcastId = 1, queuePosition = 1),
            )
            repository.setCurrentlyPlayingEpisodeId("e1")

            get<EpisodeController>().onEpisodePlayedClicked("e1")
            delay(SETTLE_DELAY_MS)

            assertTrue(repository.getEpisode("e1")!!.isCompleted)
            assertEquals("e1", repository.getCurrentEpisode().firstOrNull()?.id)
            assertEquals(emptyList(), fakePlayer.playedEpisodeIds)
        }

    @Test
    fun onEpisodePlayedClickedWhenActiveAndPlayingWithEndOfEpisodeSleepTimerClearsTimerAndDoesNotAdvance() =
        runBlocking {
            val fakePlayer = FakePlayerController()
            declare<PlayerController> { fakePlayer }

            val repository = get<EpisodesRepository>()
            val settings = get<Settings>()
            get<PlaybackStateHolder>().updatePlayingState(PlayingState.PLAYING)
            settings.setSleepTimer(SleepTimer.EndOfEpisode)
            insertEpisodes(
                episode(id = "e1", podcastId = 1, queuePosition = 0),
                episode(id = "e2", podcastId = 1, queuePosition = 1),
            )
            repository.setCurrentlyPlayingEpisodeId("e1")

            get<EpisodeController>().onEpisodePlayedClicked("e1")
            delay(SETTLE_DELAY_MS)

            assertTrue(repository.getEpisode("e1")!!.isCompleted)
            assertEquals(SleepTimer.None, settings.getSleepTimerFlow().first())
            assertEquals(emptyList(), fakePlayer.playedEpisodeIds)
            assertEquals(1, fakePlayer.stopCalls)
        }

    @Test
    fun onEpisodePlayClickedClearsNewEpisodesSinceWhenDatePublishedIsAfter() =
        runBlocking {
            declare<PlayerController> { FakePlayerController() }
            val ep = insertPodcastWithEpisode(newEpisodesSince = 100L, episodeDatePublished = 150L)

            get<EpisodeController>().onEpisodePlayClicked(ep)
            delay(SETTLE_DELAY_MS)

            assertNull(get<PodcastsRepository>().get(ep.podcastId)?.newEpisodesSince)
        }

    @Test
    fun onEpisodePlayClickedClearsNewEpisodesSinceWhenDatePublishedMatches() =
        runBlocking {
            declare<PlayerController> { FakePlayerController() }
            val ep = insertPodcastWithEpisode(newEpisodesSince = 100L, episodeDatePublished = 100L)

            get<EpisodeController>().onEpisodePlayClicked(ep)
            delay(SETTLE_DELAY_MS)

            assertNull(get<PodcastsRepository>().get(ep.podcastId)?.newEpisodesSince)
        }

    @Test
    fun onEpisodePlayClickedKeepsNewEpisodesSinceWhenDatePublishedIsBefore() =
        runBlocking {
            declare<PlayerController> { FakePlayerController() }
            val ep = insertPodcastWithEpisode(newEpisodesSince = 100L, episodeDatePublished = 99L)

            get<EpisodeController>().onEpisodePlayClicked(ep)
            delay(SETTLE_DELAY_MS)

            assertEquals(100L, get<PodcastsRepository>().get(ep.podcastId)?.newEpisodesSince)
        }

    @Test
    fun onEpisodePlayClickedLeavesNewEpisodesSinceNullWhenAlreadyClear() =
        runBlocking {
            declare<PlayerController> { FakePlayerController() }
            val ep = insertPodcastWithEpisode(newEpisodesSince = null, episodeDatePublished = 150L)

            get<EpisodeController>().onEpisodePlayClicked(ep)
            delay(SETTLE_DELAY_MS)

            assertNull(get<PodcastsRepository>().get(ep.podcastId)?.newEpisodesSince)
        }

    @Test
    fun onEpisodeAddToQueueClickedClearsNewEpisodesSinceWhenDatePublishedIsAfter() =
        runBlocking {
            declare<PlayerController> { FakePlayerController() }
            val ep = insertPodcastWithEpisode(newEpisodesSince = 100L, episodeDatePublished = 150L)

            get<EpisodeController>().onEpisodeAddToQueueClicked(ep)
            delay(SETTLE_DELAY_MS)

            assertNull(get<PodcastsRepository>().get(ep.podcastId)?.newEpisodesSince)
        }

    @Test
    fun onEpisodeAddToQueueClickedClearsNewEpisodesSinceWhenDatePublishedMatches() =
        runBlocking {
            declare<PlayerController> { FakePlayerController() }
            val ep = insertPodcastWithEpisode(newEpisodesSince = 100L, episodeDatePublished = 100L)

            get<EpisodeController>().onEpisodeAddToQueueClicked(ep)
            delay(SETTLE_DELAY_MS)

            assertNull(get<PodcastsRepository>().get(ep.podcastId)?.newEpisodesSince)
        }

    @Test
    fun onEpisodeAddToQueueClickedKeepsNewEpisodesSinceWhenDatePublishedIsBefore() =
        runBlocking {
            declare<PlayerController> { FakePlayerController() }
            val ep = insertPodcastWithEpisode(newEpisodesSince = 100L, episodeDatePublished = 99L)

            get<EpisodeController>().onEpisodeAddToQueueClicked(ep)
            delay(SETTLE_DELAY_MS)

            assertEquals(100L, get<PodcastsRepository>().get(ep.podcastId)?.newEpisodesSince)
        }

    @Test
    fun onEpisodeAddToQueueClickedLeavesNewEpisodesSinceNullWhenAlreadyClear() =
        runBlocking {
            declare<PlayerController> { FakePlayerController() }
            val ep = insertPodcastWithEpisode(newEpisodesSince = null, episodeDatePublished = 150L)

            get<EpisodeController>().onEpisodeAddToQueueClicked(ep)
            delay(SETTLE_DELAY_MS)

            assertNull(get<PodcastsRepository>().get(ep.podcastId)?.newEpisodesSince)
        }

    @Test
    fun onEpisodePlayedClickedClearsNewEpisodesSinceWhenDatePublishedIsAfter() =
        runBlocking {
            declare<PlayerController> { FakePlayerController() }
            val ep = insertPodcastWithEpisode(newEpisodesSince = 100L, episodeDatePublished = 150L)

            get<EpisodeController>().onEpisodePlayedClicked(ep.id)
            delay(SETTLE_DELAY_MS)

            assertNull(get<PodcastsRepository>().get(ep.podcastId)?.newEpisodesSince)
        }

    @Test
    fun onEpisodePlayedClickedClearsNewEpisodesSinceWhenDatePublishedMatches() =
        runBlocking {
            declare<PlayerController> { FakePlayerController() }
            val ep = insertPodcastWithEpisode(newEpisodesSince = 100L, episodeDatePublished = 100L)

            get<EpisodeController>().onEpisodePlayedClicked(ep.id)
            delay(SETTLE_DELAY_MS)

            assertNull(get<PodcastsRepository>().get(ep.podcastId)?.newEpisodesSince)
        }

    @Test
    fun onEpisodePlayedClickedKeepsNewEpisodesSinceWhenDatePublishedIsBefore() =
        runBlocking {
            declare<PlayerController> { FakePlayerController() }
            val ep = insertPodcastWithEpisode(newEpisodesSince = 100L, episodeDatePublished = 99L)

            get<EpisodeController>().onEpisodePlayedClicked(ep.id)
            delay(SETTLE_DELAY_MS)

            assertEquals(100L, get<PodcastsRepository>().get(ep.podcastId)?.newEpisodesSince)
        }

    @Test
    fun onEpisodePlayedClickedLeavesNewEpisodesSinceNullWhenAlreadyClear() =
        runBlocking {
            declare<PlayerController> { FakePlayerController() }
            val ep = insertPodcastWithEpisode(newEpisodesSince = null, episodeDatePublished = 150L)

            get<EpisodeController>().onEpisodePlayedClicked(ep.id)
            delay(SETTLE_DELAY_MS)

            assertNull(get<PodcastsRepository>().get(ep.podcastId)?.newEpisodesSince)
        }

    private suspend fun insertPodcastWithEpisode(
        newEpisodesSince: Long?,
        episodeDatePublished: Long,
    ): Episode {
        val podcastId = 1L
        val ep = episode(id = "e1", podcastId = podcastId).copy(datePublished = episodeDatePublished)
        get<PodcastsDao>().insert(listOf(podcast(id = podcastId, subscribed = true).copy(newEpisodesSince = newEpisodesSince)))
        get<EpisodesDao>().insert(listOf(ep))
        return ep
    }

    private suspend fun insertEpisodes(vararg episodes: Episode) {
        val podcasts =
            episodes
                .distinctBy { it.podcastId }
                .map { podcast(id = it.podcastId, subscribed = false) }
        get<PodcastsDao>().insert(podcasts)
        episodes.forEach { episode ->
            get<EpisodesDao>().insert(listOf(episode))
        }
    }

    private class FakePlayerController : PlayerController {
        val playedEpisodeIds = mutableListOf<String>()
        var stopCalls = 0

        override fun initializePlayer() = Unit

        override fun play(
            episode: Episode,
            fromBeginning: Boolean,
        ) {
            playedEpisodeIds.add(episode.id)
        }

        override fun pause() = Unit

        override fun stop() {
            stopCalls++
        }

        override suspend fun seek(byPercentOfDuration: Float) = Unit

        override suspend fun skip() = Unit

        override suspend fun replay() = Unit
    }

    companion object {
        private const val SETTLE_DELAY_MS = 100L
    }
}
