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
import kotlinx.coroutines.withTimeout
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
                    podcastsRepository = get(),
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
    fun preparePlaybackResumptionFallsBackToFirstQueueEpisodeAndPersistsActiveId() =
        runBlocking {
            val repository = get<EpisodesRepository>()
            val holder = get<PlaybackStateHolder>()
            val secondInQueue =
                episode(id = "e2", podcastId = 1, queuePosition = 1).copy(
                    duration = DURATION_SECONDS,
                    progressInSeconds = 30,
                )
            val firstInQueue =
                episode(id = "e1", podcastId = 1, queuePosition = 0).copy(
                    duration = DURATION_SECONDS,
                    progressInSeconds = IN_PROGRESS_SECONDS,
                )
            val unqueued = episode(id = "e0", podcastId = 1, queuePosition = Episode.NOT_IN_QUEUE)
            insertEpisodes(secondInQueue, firstInQueue, unqueued)

            val coordinator = createCoordinator(RecordingPlaybackTarget())
            val resumption = coordinator.preparePlaybackResumption()

            assertNotNull(resumption)
            assertEquals("e1", resumption.episode.id)
            assertEquals(IN_PROGRESS_SECONDS * 1_000L, resumption.startPositionMs)
            assertEquals("e1", repository.getCurrentEpisode().firstOrNull()?.id)
            val holderState = withTimeout(1_000L) { holder.state.first { it.activeEpisode?.id == "e1" } }
            assertEquals("e1", holderState.activeEpisode?.id)
            assertEquals(IN_PROGRESS_SECONDS * 1_000L, holder.positionMs.value)
        }

    @Test
    fun preparePlaybackResumptionFallsBackToNewestUncompletedSubscribedEpisodeAndPersistsActiveId() =
        runBlocking {
            val repository = get<EpisodesRepository>()
            val holder = get<PlaybackStateHolder>()
            get<PodcastsDao>().insert(
                listOf(
                    podcast(id = 1, subscribed = true),
                    podcast(id = 2, subscribed = true),
                    podcast(id = 3, subscribed = false),
                ),
            )
            val completedNewer =
                episode(id = "completed-newer", podcastId = 1).copy(
                    datePublished = 5_000L,
                    duration = DURATION_SECONDS,
                    completedAt = Instant.fromEpochSeconds(COMPLETED_EPOCH_SECONDS),
                )
            val unsubscribedNewest =
                episode(id = "unsubscribed-newest", podcastId = 3).copy(
                    datePublished = 6_000L,
                    duration = DURATION_SECONDS,
                )
            val olderSubscribed =
                episode(id = "older-subscribed", podcastId = 1).copy(
                    datePublished = 2_000L,
                    duration = DURATION_SECONDS,
                    progressInSeconds = 15,
                )
            val newestUncompletedSubscribed =
                episode(id = "newest-subscribed", podcastId = 2).copy(
                    datePublished = 4_000L,
                    duration = DURATION_SECONDS,
                    progressInSeconds = IN_PROGRESS_SECONDS,
                )
            get<EpisodesDao>().insert(
                listOf(
                    completedNewer,
                    unsubscribedNewest,
                    olderSubscribed,
                    newestUncompletedSubscribed,
                ),
            )

            val coordinator = createCoordinator(RecordingPlaybackTarget())
            val resumption = coordinator.preparePlaybackResumption()

            assertNotNull(resumption)
            assertEquals("newest-subscribed", resumption.episode.id)
            assertEquals(IN_PROGRESS_SECONDS * 1_000L, resumption.startPositionMs)
            assertFalse(resumption.episode.isCompleted)
            assertEquals("newest-subscribed", repository.getCurrentEpisode().firstOrNull()?.id)
            val holderState = withTimeout(1_000L) { holder.state.first { it.activeEpisode?.id == "newest-subscribed" } }
            assertEquals("newest-subscribed", holderState.activeEpisode?.id)
            assertEquals(IN_PROGRESS_SECONDS * 1_000L, holder.positionMs.value)
        }

    @Test
    fun preparePlaybackResumptionPrefersActiveEpisodeOverQueueAndHome() =
        runBlocking {
            val repository = get<EpisodesRepository>()
            get<PodcastsDao>().insert(listOf(podcast(id = 1, subscribed = true)))
            val active =
                episode(id = "active", podcastId = 1, queuePosition = Episode.NOT_IN_QUEUE).copy(
                    datePublished = 1_000L,
                    duration = DURATION_SECONDS,
                    progressInSeconds = 25,
                )
            val queued =
                episode(id = "queued", podcastId = 1, queuePosition = 0).copy(
                    datePublished = 2_000L,
                    duration = DURATION_SECONDS,
                )
            val home =
                episode(id = "home", podcastId = 1, queuePosition = Episode.NOT_IN_QUEUE).copy(
                    datePublished = 3_000L,
                    duration = DURATION_SECONDS,
                )
            get<EpisodesDao>().insert(listOf(active, queued, home))
            repository.setCurrentlyPlayingEpisodeId("active")

            val coordinator = createCoordinator(RecordingPlaybackTarget())
            val resumption = coordinator.preparePlaybackResumption()

            assertNotNull(resumption)
            assertEquals("active", resumption.episode.id)
            assertEquals(25_000L, resumption.startPositionMs)
            assertEquals("active", repository.getCurrentEpisode().firstOrNull()?.id)
        }

    @Test
    fun preparePlaybackResumptionPrefersQueueOverHomeWhenActiveEpisodeIsMissing() =
        runBlocking {
            val repository = get<EpisodesRepository>()
            get<PodcastsDao>().insert(listOf(podcast(id = 1, subscribed = true)))
            val queued =
                episode(id = "queued", podcastId = 1, queuePosition = 0).copy(
                    datePublished = 1_000L,
                    duration = DURATION_SECONDS,
                    progressInSeconds = 40,
                )
            val newerHome =
                episode(id = "home-newer", podcastId = 1, queuePosition = Episode.NOT_IN_QUEUE).copy(
                    datePublished = 9_000L,
                    duration = DURATION_SECONDS,
                )
            get<EpisodesDao>().insert(listOf(queued, newerHome))
            repository.setCurrentlyPlayingEpisodeId("missing-episode")

            val coordinator = createCoordinator(RecordingPlaybackTarget())
            val resumption = coordinator.preparePlaybackResumption()

            assertNotNull(resumption)
            assertEquals("queued", resumption.episode.id)
            assertEquals(40_000L, resumption.startPositionMs)
            assertEquals("queued", repository.getCurrentEpisode().firstOrNull()?.id)
        }

    @Test
    fun preparePlaybackResumptionReturnsNullWhenOnlyUnsubscribedPodcastsHaveEpisodes() =
        runBlocking {
            val repository = get<EpisodesRepository>()
            get<PodcastsDao>().insert(listOf(podcast(id = 1, subscribed = false)))
            get<EpisodesDao>().insert(
                listOf(
                    episode(id = "unsubscribed-ep", podcastId = 1).copy(
                        datePublished = 5_000L,
                        duration = DURATION_SECONDS,
                    ),
                ),
            )

            val coordinator = createCoordinator(RecordingPlaybackTarget())

            assertNull(coordinator.preparePlaybackResumption())
            assertNull(repository.getCurrentEpisode().firstOrNull())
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
            podcastsRepository = get(),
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
