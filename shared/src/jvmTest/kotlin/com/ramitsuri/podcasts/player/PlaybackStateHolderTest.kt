package com.ramitsuri.podcasts.player

import com.ramitsuri.podcasts.BaseTest
import com.ramitsuri.podcasts.database.dao.interfaces.EpisodesDao
import com.ramitsuri.podcasts.database.dao.interfaces.PodcastsDao
import com.ramitsuri.podcasts.model.Episode
import com.ramitsuri.podcasts.model.PlaybackError
import com.ramitsuri.podcasts.model.PlaybackState
import com.ramitsuri.podcasts.model.PlayingState
import com.ramitsuri.podcasts.model.ui.SleepTimer
import com.ramitsuri.podcasts.repositories.BackupRestoreRepository
import com.ramitsuri.podcasts.repositories.EpisodesRepository
import com.ramitsuri.podcasts.settings.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.koin.test.get
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes

class PlaybackStateHolderTest : BaseTest() {
    @Test
    fun hydratesFromPersistedActiveEpisodeAndSettingsOnStartup() =
        runBlocking {
            val repository = get<EpisodesRepository>()
            val settings = get<Settings>()
            val ep =
                episode(id = "e1", podcastId = 1).copy(
                    duration = DURATION_SECONDS,
                    progressInSeconds = SAVED_PROGRESS_SECONDS,
                )
            insertEpisodes(ep)
            repository.setCurrentlyPlayingEpisodeId("e1")
            settings.setPlaybackSpeed(PLAYBACK_SPEED)
            settings.setTrimSilence(true)
            settings.setSleepTimer(SleepTimer.EndOfEpisode)

            val holder =
                PlaybackStateHolder(
                    episodesRepository = repository,
                    settings = settings,
                    coroutineScope = get<CoroutineScope>(),
                )
            delay(SETTLE_DELAY_MS)

            val state = holder.state.value
            assertEquals("e1", state.activeEpisode?.id)
            assertEquals(PlayingState.NOT_PLAYING, state.playingState)
            assertEquals(PLAYBACK_SPEED, state.playbackSpeed)
            assertEquals(true, state.trimSilence)
            assertEquals(SleepTimer.EndOfEpisode, state.sleepTimer)
            assertEquals(SAVED_PROGRESS_SECONDS * 1_000L, holder.positionMs.value)
        }

    @Test
    fun positionMsUpdatesDoNotReEmitLowFrequencyState() =
        runBlocking {
            val repository = get<EpisodesRepository>()
            val settings = get<Settings>()
            insertEpisodes(episode(id = "e1", podcastId = 1).copy(duration = DURATION_SECONDS))
            repository.setCurrentlyPlayingEpisodeId("e1")

            val holder = get<PlaybackStateHolder>()
            delay(SETTLE_DELAY_MS)

            val emissions = mutableListOf<PlaybackState>()
            val job =
                launch(Dispatchers.Unconfined) {
                    holder.state.collect { emissions.add(it) }
                }

            val initialEmissionCount = emissions.size
            holder.updatePosition(1_000L)
            holder.updatePosition(2_000L)
            holder.updatePosition(3_000L)
            delay(SETTLE_DELAY_MS)
            job.cancel()

            assertEquals(initialEmissionCount, emissions.size)
            assertEquals(3_000L, holder.positionMs.value)
        }

    @Test
    fun refreshesOnBackupRestoreChanges() =
        runBlocking {
            val repository = get<EpisodesRepository>()
            val settings = get<Settings>()
            val backupRestoreRepository = get<BackupRestoreRepository>()
            val holder = get<PlaybackStateHolder>()

            insertEpisodes(
                episode(id = "e1", podcastId = 1).copy(
                    duration = DURATION_SECONDS,
                    progressInSeconds = SAVED_PROGRESS_SECONDS,
                ),
            )
            repository.setCurrentlyPlayingEpisodeId("e1")
            settings.setTrimSilence(true)
            settings.setPlaybackSpeed(PLAYBACK_SPEED)
            delay(SETTLE_DELAY_MS)

            val backupBytes = backupRestoreRepository.getBackupData()

            // Mutate current state away from backup
            repository.updatePlayProgress("e1", 100)
            holder.updatePosition(100_000L)
            holder.setTrimSilence(false)
            holder.setPlaybackSpeed(1f)
            delay(SETTLE_DELAY_MS)
            assertEquals(false, holder.state.value.trimSilence)
            assertEquals(100_000L, holder.positionMs.value)

            // Restore backup
            backupRestoreRepository.restoreBackupData(backupBytes)
            delay(SETTLE_DELAY_MS)

            val restoredState = holder.state.value
            assertEquals("e1", restoredState.activeEpisode?.id)
            assertEquals(SAVED_PROGRESS_SECONDS, restoredState.activeEpisode?.progressInSeconds)
            assertEquals(SAVED_PROGRESS_SECONDS * 1_000L, holder.positionMs.value)
            assertEquals(true, restoredState.trimSilence)
            assertEquals(PLAYBACK_SPEED, restoredState.playbackSpeed)
        }

    @Test
    fun updatePlayingStateUpdatesStateAndSurvivesRefresh() =
        runBlocking {
            val holder = get<PlaybackStateHolder>()
            delay(SETTLE_DELAY_MS)

            holder.updatePlayingState(PlayingState.PLAYING)
            assertEquals(PlayingState.PLAYING, holder.state.value.playingState)

            holder.updatePlayingState(PlayingState.LOADING)
            holder.refresh()
            assertEquals(PlayingState.LOADING, holder.state.value.playingState)
        }

    @Test
    fun setTrimSilenceAndPlaybackSpeedPersistToSettings() =
        runBlocking {
            val settings = get<Settings>()
            val holder = get<PlaybackStateHolder>()
            delay(SETTLE_DELAY_MS)

            holder.setTrimSilence(true)
            holder.setPlaybackSpeed(1.8f)

            assertEquals(true, holder.state.value.trimSilence)
            assertEquals(1.8f, holder.state.value.playbackSpeed)
            assertEquals(true, settings.getTrimSilenceFlow().first())
            assertEquals(1.8f, settings.getPlaybackSpeedFlow().first())
        }

    @Test
    fun updatePositionBeforeInitialHydrationIsNotOverwritten() =
        runBlocking {
            val repository = get<EpisodesRepository>()
            val settings = get<Settings>()
            insertEpisodes(
                episode(id = "e1", podcastId = 1).copy(
                    duration = DURATION_SECONDS,
                    progressInSeconds = SAVED_PROGRESS_SECONDS,
                ),
            )
            repository.setCurrentlyPlayingEpisodeId("e1")

            val holder =
                PlaybackStateHolder(
                    episodesRepository = repository,
                    settings = settings,
                    coroutineScope = get<CoroutineScope>(),
                )
            holder.updatePosition(99_000L)
            delay(SETTLE_DELAY_MS)

            assertEquals("e1", holder.state.value.activeEpisode?.id)
            assertEquals(99_000L, holder.positionMs.value)
        }

    @Test
    fun completionResetsPositionMsAndAtomicSeekOnCompletedPreservesTarget() =
        runBlocking {
            val repository = get<EpisodesRepository>()
            val holder = get<PlaybackStateHolder>()
            insertEpisodes(
                episode(id = "e1", podcastId = 1).copy(
                    duration = DURATION_SECONDS,
                    progressInSeconds = 120,
                ),
            )
            repository.setCurrentlyPlayingEpisodeId("e1")
            delay(SETTLE_DELAY_MS)

            holder.updatePosition(125_000L)
            repository.markPlayed("e1")
            delay(SETTLE_DELAY_MS)
            assertEquals(0L, holder.positionMs.value)

            // Seeking a completed episode writes target progress atomically with clearing completedAt
            repository.markNotPlayed("e1", playProgressInSeconds = 75)
            delay(SETTLE_DELAY_MS)
            assertEquals(75_000L, holder.positionMs.value)
            assertEquals(75, holder.state.value.activeEpisode?.progressInSeconds)
            assertEquals(false, holder.state.value.activeEpisode?.isCompleted)
        }

    @Test
    fun awaitHydratedStateWaitsForInitialEpisodeAndPlayingState() =
        runBlocking {
            val repository = get<EpisodesRepository>()
            val settings = get<Settings>()
            insertEpisodes(episode(id = "e1", podcastId = 1).copy(title = "Hydrated"))
            repository.setCurrentlyPlayingEpisodeId("e1")

            val holder =
                PlaybackStateHolder(
                    episodesRepository = repository,
                    settings = settings,
                    coroutineScope = get<CoroutineScope>(),
                )
            holder.updatePlayingState(PlayingState.LOADING)

            val hydrated = holder.awaitHydratedState()
            assertEquals("e1", hydrated.activeEpisode?.id)
            assertEquals("Hydrated", hydrated.activeEpisode?.title)
            assertEquals(PlayingState.LOADING, hydrated.playingState)
        }

    @Test
    fun emitErrorDeliversTransientErrorsWithoutMutatingStateOrPosition() =
        runBlocking {
            val repository = get<EpisodesRepository>()
            val holder = get<PlaybackStateHolder>()
            insertEpisodes(
                episode(id = "e1", podcastId = 1).copy(
                    duration = DURATION_SECONDS,
                    progressInSeconds = SAVED_PROGRESS_SECONDS,
                ),
            )
            repository.setCurrentlyPlayingEpisodeId("e1")
            delay(SETTLE_DELAY_MS)
            holder.updatePosition(42_000L)

            val stateEmissions = mutableListOf<PlaybackState>()
            val stateJob =
                launch(Dispatchers.Unconfined) {
                    holder.state.collect { stateEmissions.add(it) }
                }
            val errors = mutableListOf<PlaybackError>()
            val errorJob =
                launch(Dispatchers.Unconfined) {
                    holder.errors.collect { errors.add(it) }
                }
            val initialStateCount = stateEmissions.size

            val firstError = PlaybackError(episodeId = "e1", message = "Network dropped")
            val secondError = PlaybackError(episodeId = "e1", message = "Timeout")
            holder.emitError(firstError)
            holder.emitError(secondError)
            delay(SETTLE_DELAY_MS)
            stateJob.cancel()
            errorJob.cancel()

            assertEquals(listOf(firstError, secondError), errors)
            assertEquals(initialStateCount, stateEmissions.size)
            assertEquals("e1", holder.state.value.activeEpisode?.id)
            assertEquals(42_000L, holder.positionMs.value)
        }

    @Test
    fun expiredSleepTimerInSettingsIsHydratedAsNone() =
        runBlocking {
            val repository = get<EpisodesRepository>()
            val clock = get<Clock>()
            val settings = get<Settings>()
            val pastTime = clock.now().minus(5.minutes)
            settings.setSleepTimer(SleepTimer.Custom(pastTime))

            val holder =
                PlaybackStateHolder(
                    episodesRepository = repository,
                    settings = settings,
                    coroutineScope = get<CoroutineScope>(),
                )
            delay(SETTLE_DELAY_MS)

            assertEquals(SleepTimer.None, holder.state.value.sleepTimer)
            assertEquals(SleepTimer.None, settings.getSleepTimerFlow().first())
        }

    @Test
    fun setSleepTimerNonePersistsToSettingsWhenCancelledImmediately() =
        runBlocking {
            val settings = get<Settings>()
            val holder = get<PlaybackStateHolder>()
            val futureTime = get<Clock>().now().plus(10.minutes)
            holder.setSleepTimer(SleepTimer.Custom(futureTime))
            delay(SETTLE_DELAY_MS)
            assertEquals(SleepTimer.Custom(futureTime), settings.getSleepTimerFlow().first())

            val collectorJob =
                launch {
                    holder.state.collect { state ->
                        if (state.sleepTimer == SleepTimer.None) {
                            throw kotlinx.coroutines.CancellationException("Cancelled by test collector")
                        }
                    }
                }

            holder.setSleepTimer(SleepTimer.None)
            delay(SETTLE_DELAY_MS)
            collectorJob.cancel()

            assertEquals(SleepTimer.None, settings.getSleepTimerFlow().first())
            assertEquals(SleepTimer.None, holder.state.value.sleepTimer)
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

    companion object {
        private const val DURATION_SECONDS = 300
        private const val SAVED_PROGRESS_SECONDS = 42
        private const val PLAYBACK_SPEED = 1.5f
        private const val SETTLE_DELAY_MS = 100L
    }
}
