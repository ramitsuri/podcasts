package com.ramitsuri.podcasts.player

import com.ramitsuri.podcasts.BaseTest
import com.ramitsuri.podcasts.database.dao.interfaces.EpisodesDao
import com.ramitsuri.podcasts.database.dao.interfaces.PodcastsDao
import com.ramitsuri.podcasts.model.Episode
import com.ramitsuri.podcasts.model.PlayingState
import com.ramitsuri.podcasts.model.ui.SleepTimer
import com.ramitsuri.podcasts.repositories.EpisodesRepository
import com.ramitsuri.podcasts.settings.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import org.koin.test.get
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class PlaybackCoordinatorTest : BaseTest() {
    @Test
    fun playCompletedEpisodeClearsCompletedAndStartsFromBeginning() =
        runBlocking {
            val repository = get<EpisodesRepository>()
            val settings = get<Settings>()
            val target = RecordingPlaybackTarget()
            val completedEpisode =
                episode(id = "e1", podcastId = 1).copy(
                    duration = DURATION_SECONDS,
                    progressInSeconds = DURATION_SECONDS,
                    completedAt = Instant.fromEpochSeconds(COMPLETED_EPOCH_SECONDS),
                )
            insertEpisodes(completedEpisode)

            val coordinator = createCoordinator(target)
            coordinator.play(completedEpisode)

            val activeEpisode = repository.getCurrentEpisode().firstOrNull()
            assertEquals("e1", activeEpisode?.id)
            assertFalse(activeEpisode!!.isCompleted)
            assertEquals(0, activeEpisode.progressInSeconds)
            assertEquals(
                listOf<RecordingPlaybackTarget.Call>(
                    RecordingPlaybackTarget.Call.Play(episodeId = "e1", fromBeginning = true),
                ),
                target.calls,
            )
        }

    @Test
    fun playActiveEpisodeReplaysCompletedActiveEpisodeFromBeginning() =
        runBlocking {
            val repository = get<EpisodesRepository>()
            val settings = get<Settings>()
            val target = RecordingPlaybackTarget()
            val completedEpisode =
                episode(id = "e1", podcastId = 1).copy(
                    duration = DURATION_SECONDS,
                    progressInSeconds = DURATION_SECONDS,
                    completedAt = Instant.fromEpochSeconds(COMPLETED_EPOCH_SECONDS),
                )
            insertEpisodes(completedEpisode)
            repository.setCurrentlyPlayingEpisodeId("e1")

            val coordinator = createCoordinator(target)
            coordinator.playActiveEpisode()

            val activeEpisode = repository.getCurrentEpisode().firstOrNull()
            assertFalse(activeEpisode!!.isCompleted)
            assertEquals(0, activeEpisode.progressInSeconds)
            assertEquals(
                listOf<RecordingPlaybackTarget.Call>(
                    RecordingPlaybackTarget.Call.Play(episodeId = "e1", fromBeginning = true),
                ),
                target.calls,
            )
        }

    @Test
    fun playActiveEpisodeResumesInProgressEpisodeWithoutResettingProgress() =
        runBlocking {
            val repository = get<EpisodesRepository>()
            val settings = get<Settings>()
            val target = RecordingPlaybackTarget()
            val inProgressEpisode =
                episode(id = "e1", podcastId = 1).copy(
                    duration = DURATION_SECONDS,
                    progressInSeconds = IN_PROGRESS_SECONDS,
                    completedAt = null,
                )
            insertEpisodes(inProgressEpisode)
            repository.setCurrentlyPlayingEpisodeId("e1")

            val coordinator = createCoordinator(target)
            coordinator.playActiveEpisode()

            val activeEpisode = repository.getCurrentEpisode().firstOrNull()
            assertEquals(IN_PROGRESS_SECONDS, activeEpisode?.progressInSeconds)
            assertEquals(
                listOf<RecordingPlaybackTarget.Call>(
                    RecordingPlaybackTarget.Call.Play(episodeId = "e1", fromBeginning = false),
                ),
                target.calls,
            )
        }

    @Test
    fun onEpisodeCompletedInQueueAdvancesToNextHigherQueuePosition() =
        runBlocking {
            val repository = get<EpisodesRepository>()
            val settings = get<Settings>()
            val defaultTarget = RecordingPlaybackTarget()
            val serviceTarget = RecordingPlaybackTarget()
            insertEpisodes(
                episode(id = "e1", podcastId = 1, queuePosition = 0),
                episode(id = "e2", podcastId = 1, queuePosition = 1),
                episode(id = "e3", podcastId = 1, queuePosition = 2),
            )
            repository.setCurrentlyPlayingEpisodeId("e2")

            val coordinator = createCoordinator(defaultTarget)
            coordinator.onEpisodeCompleted(completedEpisodeId = "e2", target = serviceTarget)

            assertTrue(repository.getEpisode("e2")!!.isCompleted)
            assertEquals("e3", repository.getCurrentEpisode().firstOrNull()?.id)
            assertEquals(
                listOf<RecordingPlaybackTarget.Call>(
                    RecordingPlaybackTarget.Call.Play(episodeId = "e3", fromBeginning = false),
                ),
                serviceTarget.calls,
            )
            assertEquals(emptyList(), defaultTarget.calls)
        }

    @Test
    fun onEpisodeCompletedOutsideQueueAdvancesToLowestQueuePosition() =
        runBlocking {
            val repository = get<EpisodesRepository>()
            val settings = get<Settings>()
            val target = RecordingPlaybackTarget()
            insertEpisodes(
                episode(id = "e1", podcastId = 1, queuePosition = Episode.NOT_IN_QUEUE),
                episode(id = "e2", podcastId = 1, queuePosition = HIGHER_QUEUE_POSITION),
                episode(id = "e3", podcastId = 1, queuePosition = 1),
            )
            repository.setCurrentlyPlayingEpisodeId("e1")

            val coordinator = createCoordinator(target)
            coordinator.onEpisodeCompleted(completedEpisodeId = "e1", target = target)

            assertTrue(repository.getEpisode("e1")!!.isCompleted)
            assertEquals("e3", repository.getCurrentEpisode().firstOrNull()?.id)
            assertEquals(
                listOf<RecordingPlaybackTarget.Call>(
                    RecordingPlaybackTarget.Call.Play(episodeId = "e3", fromBeginning = false),
                ),
                target.calls,
            )
        }

    @Test
    fun onEpisodeCompletedStopsAndPreservesActiveEpisodeWhenAutoPlayDisabled() =
        runBlocking {
            val repository = get<EpisodesRepository>()
            val settings = get<Settings>()
            settings.setAutoPlayNextInQueue(false)
            val target = RecordingPlaybackTarget()
            insertEpisodes(
                episode(id = "e1", podcastId = 1, queuePosition = 0),
                episode(id = "e2", podcastId = 1, queuePosition = 1),
            )
            repository.setCurrentlyPlayingEpisodeId("e1")

            val coordinator = createCoordinator(target)
            coordinator.onEpisodeCompleted(completedEpisodeId = "e1", target = target)

            assertTrue(repository.getEpisode("e1")!!.isCompleted)
            assertEquals("e1", repository.getCurrentEpisode().firstOrNull()?.id)
            assertEquals(listOf<RecordingPlaybackTarget.Call>(RecordingPlaybackTarget.Call.Stop), target.calls)
        }

    @Test
    fun onEpisodeCompletedWithEndOfEpisodeSleepTimerStopsClearsTimerAndPreservesActiveEpisode() =
        runBlocking {
            val repository = get<EpisodesRepository>()
            val settings = get<Settings>()
            settings.setSleepTimer(SleepTimer.EndOfEpisode)
            val target = RecordingPlaybackTarget()
            insertEpisodes(
                episode(id = "e1", podcastId = 1, queuePosition = 0),
                episode(id = "e2", podcastId = 1, queuePosition = 1),
            )
            repository.setCurrentlyPlayingEpisodeId("e1")

            val coordinator = createCoordinator(target)
            coordinator.onEpisodeCompleted(completedEpisodeId = "e1", target = target)

            assertTrue(repository.getEpisode("e1")!!.isCompleted)
            assertEquals("e1", repository.getCurrentEpisode().firstOrNull()?.id)
            assertEquals(SleepTimer.None, settings.getSleepTimerFlow().first())
            assertEquals(listOf<RecordingPlaybackTarget.Call>(RecordingPlaybackTarget.Call.Stop), target.calls)
        }

    @Test
    fun onEpisodeCompletedAtEndOfQueueStopsAndPreservesActiveEpisode() =
        runBlocking {
            val repository = get<EpisodesRepository>()
            val settings = get<Settings>()
            val target = RecordingPlaybackTarget()
            insertEpisodes(
                episode(id = "e1", podcastId = 1, queuePosition = 0),
                episode(id = "e2", podcastId = 1, queuePosition = 1),
            )
            repository.setCurrentlyPlayingEpisodeId("e2")

            val coordinator = createCoordinator(target)
            coordinator.onEpisodeCompleted(completedEpisodeId = "e2", target = target)

            assertTrue(repository.getEpisode("e2")!!.isCompleted)
            assertEquals("e2", repository.getCurrentEpisode().firstOrNull()?.id)
            assertEquals(listOf<RecordingPlaybackTarget.Call>(RecordingPlaybackTarget.Call.Stop), target.calls)
        }

    @Test
    fun markPlayedWhenActiveAndPlayingAdvancesToNextInQueue() =
        runBlocking {
            val repository = get<EpisodesRepository>()
            get<PlaybackStateHolder>().updatePlayingState(PlayingState.PLAYING)
            val target = RecordingPlaybackTarget()
            insertEpisodes(
                episode(id = "e1", podcastId = 1, queuePosition = 0),
                episode(id = "e2", podcastId = 1, queuePosition = 1),
            )
            repository.setCurrentlyPlayingEpisodeId("e1")

            val coordinator = createCoordinator(target)
            coordinator.markPlayed("e1")

            assertTrue(repository.getEpisode("e1")!!.isCompleted)
            assertEquals("e2", repository.getCurrentEpisode().firstOrNull()?.id)
            assertEquals(
                listOf<RecordingPlaybackTarget.Call>(
                    RecordingPlaybackTarget.Call.Play(episodeId = "e2", fromBeginning = false),
                ),
                target.calls,
            )
        }

    @Test
    fun markPlayedWhenActiveAndLoadingWithEndOfEpisodeSleepTimerStopsAndClearsTimer() =
        runBlocking {
            val repository = get<EpisodesRepository>()
            val settings = get<Settings>()
            get<PlaybackStateHolder>().updatePlayingState(PlayingState.LOADING)
            settings.setSleepTimer(SleepTimer.EndOfEpisode)
            val target = RecordingPlaybackTarget()
            insertEpisodes(
                episode(id = "e1", podcastId = 1, queuePosition = 0),
                episode(id = "e2", podcastId = 1, queuePosition = 1),
            )
            repository.setCurrentlyPlayingEpisodeId("e1")

            val coordinator = createCoordinator(target)
            coordinator.markPlayed("e1")

            assertTrue(repository.getEpisode("e1")!!.isCompleted)
            assertEquals("e1", repository.getCurrentEpisode().firstOrNull()?.id)
            assertEquals(SleepTimer.None, settings.getSleepTimerFlow().first())
            assertEquals(listOf<RecordingPlaybackTarget.Call>(RecordingPlaybackTarget.Call.Stop), target.calls)
        }

    @Test
    fun markPlayedWhenActiveAndPausedMarksCompletedWithoutStartingAudio() =
        runBlocking {
            val repository = get<EpisodesRepository>()
            get<PlaybackStateHolder>().updatePlayingState(PlayingState.NOT_PLAYING)
            val target = RecordingPlaybackTarget()
            insertEpisodes(
                episode(id = "e1", podcastId = 1, queuePosition = 0),
                episode(id = "e2", podcastId = 1, queuePosition = 1),
            )
            repository.setCurrentlyPlayingEpisodeId("e1")

            val coordinator = createCoordinator(target)
            coordinator.markPlayed("e1")

            assertTrue(repository.getEpisode("e1")!!.isCompleted)
            assertEquals("e1", repository.getCurrentEpisode().firstOrNull()?.id)
            assertEquals(emptyList(), target.calls)
        }

    @Test
    fun markPlayedOnNonActiveEpisodeDoesNotInterruptActivePlayback() =
        runBlocking {
            val repository = get<EpisodesRepository>()
            get<PlaybackStateHolder>().updatePlayingState(PlayingState.PLAYING)
            val target = RecordingPlaybackTarget()
            insertEpisodes(
                episode(id = "e1", podcastId = 1, queuePosition = 0),
                episode(id = "e2", podcastId = 1, queuePosition = 1),
            )
            repository.setCurrentlyPlayingEpisodeId("e1")

            val coordinator = createCoordinator(target)
            coordinator.markPlayed("e2")

            assertFalse(repository.getEpisode("e1")!!.isCompleted)
            assertTrue(repository.getEpisode("e2")!!.isCompleted)
            assertEquals("e1", repository.getCurrentEpisode().firstOrNull()?.id)
            assertEquals(emptyList(), target.calls)
        }

    @Test
    fun preparePlaybackResumptionResolvesPersistedActiveEpisodeAtSavedProgressWhenHolderIsCold() =
        runBlocking {
            val repository = get<EpisodesRepository>()
            val settings = get<Settings>()
            val inProgressEpisode =
                episode(id = "e1", podcastId = 1).copy(
                    duration = DURATION_SECONDS,
                    progressInSeconds = IN_PROGRESS_SECONDS,
                    completedAt = null,
                )
            insertEpisodes(inProgressEpisode)
            repository.setCurrentlyPlayingEpisodeId("e1")

            val coldHolder =
                PlaybackStateHolder(
                    episodesRepository = repository,
                    settings = settings,
                    coroutineScope = CoroutineScope(StandardTestDispatcher()),
                )
            assertNull(coldHolder.state.value.activeEpisode)

            val coordinator =
                PlaybackCoordinator(
                    episodesRepository = repository,
                    settings = settings,
                    playbackStateHolder = coldHolder,
                    playProgressTracker = get(),
                    defaultTarget = RecordingPlaybackTarget(),
                )

            val resumption = coordinator.preparePlaybackResumption()

            assertNotNull(resumption)
            assertEquals("e1", resumption.episode.id)
            assertEquals(IN_PROGRESS_SECONDS * 1_000L, resumption.startPositionMs)
            assertFalse(resumption.episode.isCompleted)
        }

    @Test
    fun preparePlaybackResumptionMarksCompletedActiveEpisodeNotPlayedAndStartsFromZero() =
        runBlocking {
            val repository = get<EpisodesRepository>()
            val holder = get<PlaybackStateHolder>()
            val completedEpisode =
                episode(id = "e1", podcastId = 1).copy(
                    duration = DURATION_SECONDS,
                    progressInSeconds = DURATION_SECONDS,
                    completedAt = Instant.fromEpochSeconds(COMPLETED_EPOCH_SECONDS),
                )
            insertEpisodes(completedEpisode)
            repository.setCurrentlyPlayingEpisodeId("e1")
            holder.updatePosition(DURATION_SECONDS * 1_000L)

            val coordinator = createCoordinator(RecordingPlaybackTarget())
            val resumption = coordinator.preparePlaybackResumption()

            assertNotNull(resumption)
            assertEquals("e1", resumption.episode.id)
            assertEquals(0L, resumption.startPositionMs)
            assertFalse(resumption.episode.isCompleted)
            assertEquals(0, resumption.episode.progressInSeconds)
            assertEquals(0L, holder.positionMs.value)

            val persistedEpisode = repository.getCurrentEpisode().firstOrNull()
            assertNotNull(persistedEpisode)
            assertFalse(persistedEpisode.isCompleted)
            assertEquals(0, persistedEpisode.progressInSeconds)
        }

    @Test
    fun preparePlaybackResumptionReturnsNullWhenNoActiveEpisodeExists() =
        runBlocking {
            val repository = get<EpisodesRepository>()
            val coordinator = createCoordinator(RecordingPlaybackTarget())

            assertNull(coordinator.preparePlaybackResumption())

            repository.setCurrentlyPlayingEpisodeId("missing-episode")
            assertNull(coordinator.preparePlaybackResumption())
        }

    @Test
    fun prepareEpisodeForExternalPlayUpdatesActiveEpisodeWithoutCallingTarget() =
        runBlocking {
            val repository = get<EpisodesRepository>()
            val target = RecordingPlaybackTarget()
            val inProgressEpisode =
                episode(id = "e1", podcastId = 1).copy(
                    enclosureUrl = "https://example.com/e1.mp3",
                    duration = DURATION_SECONDS,
                    progressInSeconds = IN_PROGRESS_SECONDS,
                    completedAt = null,
                )
            insertEpisodes(inProgressEpisode)

            val coordinator = createCoordinator(target)
            val prepared = coordinator.prepareEpisodeForExternalPlay("e1")

            assertNotNull(prepared)
            assertEquals("e1", prepared.episode.id)
            assertFalse(prepared.wasCompleted)
            assertEquals(IN_PROGRESS_SECONDS, prepared.episode.progressInSeconds)
            assertEquals("e1", repository.getCurrentEpisode().firstOrNull()?.id)
            assertEquals(emptyList(), target.calls)
        }

    @Test
    fun prepareEpisodeForExternalPlayResetsCompletedEpisodeAndReportsWasCompleted() =
        runBlocking {
            val repository = get<EpisodesRepository>()
            val holder = get<PlaybackStateHolder>()
            val target = RecordingPlaybackTarget()
            val completedEpisode =
                episode(id = "e1", podcastId = 1).copy(
                    enclosureUrl = "https://example.com/e1.mp3",
                    duration = DURATION_SECONDS,
                    progressInSeconds = DURATION_SECONDS,
                    completedAt = Instant.fromEpochSeconds(COMPLETED_EPOCH_SECONDS),
                )
            insertEpisodes(completedEpisode)
            holder.updatePosition(DURATION_SECONDS * 1_000L)

            val coordinator = createCoordinator(target)
            val prepared = coordinator.prepareEpisodeForExternalPlay("e1")

            assertNotNull(prepared)
            assertTrue(prepared.wasCompleted)
            assertFalse(prepared.episode.isCompleted)
            assertEquals(0, prepared.episode.progressInSeconds)
            assertEquals(0L, holder.positionMs.value)
            val persisted = repository.getCurrentEpisode().firstOrNull()
            assertEquals("e1", persisted?.id)
            assertFalse(persisted!!.isCompleted)
            assertEquals(0, persisted.progressInSeconds)
            assertEquals(emptyList(), target.calls)
        }

    @Test
    fun prepareEpisodeForExternalPlayReturnsNullWithoutMutatingActiveIdWhenMissingOrBlankUrl() =
        runBlocking {
            val repository = get<EpisodesRepository>()
            val target = RecordingPlaybackTarget()
            val existing = episode(id = "e1", podcastId = 1).copy(enclosureUrl = "https://example.com/e1.mp3")
            val blankUrlEpisode = episode(id = "e-blank", podcastId = 1).copy(enclosureUrl = "   ")
            insertEpisodes(existing, blankUrlEpisode)
            repository.setCurrentlyPlayingEpisodeId("e1")

            val coordinator = createCoordinator(target)

            assertNull(coordinator.prepareEpisodeForExternalPlay("missing"))
            assertNull(coordinator.prepareEpisodeForExternalPlay("e-blank"))
            assertEquals("e1", repository.getCurrentEpisode().firstOrNull()?.id)
            assertEquals(emptyList(), target.calls)
        }

    private fun createCoordinator(target: PlaybackTarget): PlaybackCoordinator {
        return PlaybackCoordinator(
            episodesRepository = get(),
            settings = get(),
            playbackStateHolder = get(),
            playProgressTracker = get(),
            defaultTarget = target,
        )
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

    private class RecordingPlaybackTarget : PlaybackTarget {
        sealed interface Call {
            data class Play(val episodeId: String, val fromBeginning: Boolean) : Call

            data object Pause : Call

            data object Stop : Call
        }

        val calls = mutableListOf<Call>()

        override fun play(
            episode: Episode,
            fromBeginning: Boolean,
        ) {
            calls.add(Call.Play(episodeId = episode.id, fromBeginning = fromBeginning))
        }

        override fun pause() {
            calls.add(Call.Pause)
        }

        override fun stop() {
            calls.add(Call.Stop)
        }
    }

    companion object {
        private const val DURATION_SECONDS = 300
        private const val IN_PROGRESS_SECONDS = 120
        private const val COMPLETED_EPOCH_SECONDS = 1_000L
        private const val HIGHER_QUEUE_POSITION = 3
    }
}
