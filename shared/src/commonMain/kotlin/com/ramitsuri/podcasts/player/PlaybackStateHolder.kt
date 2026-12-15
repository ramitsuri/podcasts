package com.ramitsuri.podcasts.player

import com.ramitsuri.podcasts.model.Episode
import com.ramitsuri.podcasts.model.PlaybackError
import com.ramitsuri.podcasts.model.PlaybackState
import com.ramitsuri.podcasts.model.PlayingState
import com.ramitsuri.podcasts.model.ui.SleepTimer
import com.ramitsuri.podcasts.repositories.EpisodesRepository
import com.ramitsuri.podcasts.settings.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoroutinesApi::class)
class PlaybackStateHolder internal constructor(
    private val episodesRepository: EpisodesRepository,
    private val settings: Settings,
    coroutineScope: CoroutineScope,
) {
    private val refreshTrigger = MutableStateFlow(0)
    private val hydrated = MutableStateFlow(false)
    private var hydrationSnapshot = HydrationSnapshot()
    private var hasExplicitPosition = false

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _errors =
        MutableSharedFlow<PlaybackError>(
            extraBufferCapacity = ERROR_BUFFER_CAPACITY,
            onBufferOverflow = BufferOverflow.DROP_OLDEST,
        )
    val errors: SharedFlow<PlaybackError> = _errors.asSharedFlow()

    init {
        coroutineScope.launch {
            val activeEpisodeFlow =
                combine(
                    settings.getCurrentEpisodeId(),
                    refreshTrigger,
                ) { episodeId, _ -> episodeId }
                    .flatMapLatest { episodeId ->
                        if (episodeId == null) {
                            flowOf(null)
                        } else {
                            episodesRepository.getEpisodeFlow(episodeId)
                        }
                    }

            combine(
                activeEpisodeFlow,
                settings.getPlaybackSpeedFlow(),
                settings.getTrimSilenceFlow(),
                settings.getSleepTimerFlow(),
            ) { episode, speed, trimSilence, sleepTimer ->
                PersistedPlaybackState(
                    activeEpisode = episode,
                    playbackSpeed = speed,
                    trimSilence = trimSilence,
                    sleepTimer = sleepTimer,
                )
            }.collect { persisted ->
                syncPositionFromEpisode(persisted.activeEpisode)
                _state.update { current ->
                    current.copy(
                        activeEpisode = persisted.activeEpisode,
                        playbackSpeed = persisted.playbackSpeed,
                        trimSilence = persisted.trimSilence,
                        sleepTimer = persisted.sleepTimer,
                    )
                }
                hydrated.value = true
            }
        }
    }

    fun updatePlayingState(playingState: PlayingState) {
        _state.update { it.copy(playingState = playingState) }
    }

    fun updatePosition(positionMs: Long) {
        hasExplicitPosition = true
        _positionMs.value = positionMs.coerceAtLeast(0L)
    }

    fun emitError(error: PlaybackError) {
        _errors.tryEmit(error)
    }

    suspend fun setPlaybackSpeed(speed: Float) {
        withContext(NonCancellable) {
            settings.setPlaybackSpeed(speed)
            _state.update { it.copy(playbackSpeed = speed) }
        }
    }

    suspend fun setTrimSilence(trimSilence: Boolean) {
        withContext(NonCancellable) {
            settings.setTrimSilence(trimSilence)
            _state.update { it.copy(trimSilence = trimSilence) }
        }
    }

    suspend fun setSleepTimer(sleepTimer: SleepTimer) {
        withContext(NonCancellable) {
            settings.setSleepTimer(sleepTimer)
            _state.update { it.copy(sleepTimer = sleepTimer) }
        }
    }

    suspend fun refresh() {
        val episode = episodesRepository.getCurrentEpisode().firstOrNull()
        val speed = settings.getPlaybackSpeedFlow().first()
        val trimSilence = settings.getTrimSilenceFlow().first()
        val sleepTimer = settings.getSleepTimerFlow().first()

        hydrationSnapshot =
            HydrationSnapshot(
                hasHydrated = true,
                episodeId = episode?.id,
                wasCompleted = episode?.isCompleted ?: false,
            )
        hasExplicitPosition = false
        _positionMs.value = episode.initialPositionMs()
        _state.update { current ->
            current.copy(
                activeEpisode = episode,
                playbackSpeed = speed,
                trimSilence = trimSilence,
                sleepTimer = sleepTimer,
            )
        }
        hydrated.value = true
        refreshTrigger.update { it + 1 }
    }

    suspend fun awaitHydratedState(): PlaybackState {
        hydrated.first { it }
        return state.value
    }

    private fun syncPositionFromEpisode(episode: Episode?) {
        val isInitialHydration = !hydrationSnapshot.hasHydrated && !hasExplicitPosition
        val episodeChanged = hydrationSnapshot.hasHydrated && episode?.id != hydrationSnapshot.episodeId
        val completedStatusChanged =
            hydrationSnapshot.hasHydrated &&
                episode != null &&
                episode.id == hydrationSnapshot.episodeId &&
                hydrationSnapshot.wasCompleted != episode.isCompleted

        if (isInitialHydration || episodeChanged || completedStatusChanged) {
            _positionMs.value = episode.initialPositionMs()
            hasExplicitPosition = false
        }
        hydrationSnapshot =
            HydrationSnapshot(
                hasHydrated = true,
                episodeId = episode?.id,
                wasCompleted = episode?.isCompleted ?: false,
            )
    }

    private fun Episode?.initialPositionMs(): Long {
        if (this == null || isCompleted) {
            return 0L
        }
        return progressInSeconds.coerceAtLeast(0) * MS_PER_SECOND
    }

    private data class HydrationSnapshot(
        val hasHydrated: Boolean = false,
        val episodeId: String? = null,
        val wasCompleted: Boolean = false,
    )

    private data class PersistedPlaybackState(
        val activeEpisode: Episode?,
        val playbackSpeed: Float,
        val trimSilence: Boolean,
        val sleepTimer: SleepTimer,
    )

    companion object {
        private const val MS_PER_SECOND = 1_000L
        private const val ERROR_BUFFER_CAPACITY = 8
    }
}
