package com.ramitsuri.podcasts.android.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.ramitsuri.podcasts.model.ui.PlayerViewState
import com.ramitsuri.podcasts.model.ui.SleepTimer
import com.ramitsuri.podcasts.player.PlaybackCoordinator
import com.ramitsuri.podcasts.player.PlaybackStateHolder
import com.ramitsuri.podcasts.player.PlayerController
import com.ramitsuri.podcasts.repositories.EpisodesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.minutes

class PlayerViewModel(
    private val playerController: PlayerController,
    private val playbackCoordinator: PlaybackCoordinator,
    private val playbackStateHolder: PlaybackStateHolder,
    private val longLivingScope: CoroutineScope,
    private val episodesRepository: EpisodesRepository,
    private val clock: Clock,
) : ViewModel() {
    private val _state = MutableStateFlow(PlayerViewState())
    val state = _state.asStateFlow()

    private var updateSeekJob: Job? = null
    private var customSleepTimerJob: Job? = null

    init {
        viewModelScope.launch {
            playbackStateHolder.state.collect { playbackState ->
                _state.update { current ->
                    current.copy(
                        episode = playbackState.activeEpisode,
                        playingState = playbackState.playingState,
                        playbackSpeed = playbackState.playbackSpeed.times(10).roundToInt(),
                        sleepTimer = playbackState.sleepTimer,
                        isCasting = false,
                        trimSilence = playbackState.trimSilence,
                    )
                }
                updateSleepTimerDuration()
            }
        }

        viewModelScope.launch {
            playbackStateHolder.positionMs.collect { positionMs ->
                _state.update { current ->
                    val updated = current.copy(positionMs = positionMs)
                    if (updated.sleepTimer is SleepTimer.EndOfEpisode) {
                        updated.copy(sleepTimerDuration = updated.remainingDuration)
                    } else {
                        updated
                    }
                }
            }
        }
    }

    fun onPlayClicked() {
        longLivingScope.launch {
            playbackCoordinator.playActiveEpisode()
        }
    }

    fun onPauseClicked() {
        playbackCoordinator.pause()
    }

    fun onSkipRequested() {
        viewModelScope.launch {
            playerController.skip()
            _state.update { it.copy(tempPlayProgress = null) }
        }
    }

    fun onReplayRequested() {
        viewModelScope.launch {
            playerController.replay()
            _state.update { it.copy(tempPlayProgress = null) }
        }
    }

    fun onSeekRequested(toPercentOfDuration: Float) {
        _state.update { it.copy(tempPlayProgress = toPercentOfDuration) }
        updateSeekJob?.cancel()
        updateSeekJob =
            viewModelScope.launch {
                delay(300)
                playerController.seek(toPercentOfDuration)
                _state.update { it.copy(tempPlayProgress = null) }
            }
    }

    // Speed is 10x the actual value so that it can be represented as integer
    fun onSpeedChangeRequested(speed: Int) {
        longLivingScope.launch {
            val rounded =
                speed
                    .div(10f)
                    .coerceIn(0.1f, 3.0f)
            playbackStateHolder.setPlaybackSpeed(rounded)
            _state.update { it.copy(playbackSpeed = speed) }
            // Updated on the player via MediaSessionService
        }
    }

    fun toggleTrimSilence() {
        longLivingScope.launch {
            val newTrimSilence = !_state.value.trimSilence
            playbackStateHolder.setTrimSilence(newTrimSilence)
            _state.update { it.copy(trimSilence = newTrimSilence) }
            // Updated on the player via MediaSessionService
        }
    }

    fun onSleepTimerCancelRequested() {
        viewModelScope.launch {
            playbackStateHolder.setSleepTimer(SleepTimer.None)
        }
    }

    fun onSleepTimerEndOfEpisodeRequested() {
        viewModelScope.launch {
            playbackStateHolder.setSleepTimer(SleepTimer.EndOfEpisode)
        }
    }

    fun onSleepTimerCustomRequested(minutes: Int) {
        viewModelScope.launch {
            playbackStateHolder.setSleepTimer(SleepTimer.Custom(clock.now().plus(minutes.minutes)))
        }
    }

    fun onSleepTimerIncreaseRequested() {
        val currentSleepTimer = _state.value.sleepTimer
        if (currentSleepTimer !is SleepTimer.Custom) {
            return
        }
        val newTime = currentSleepTimer.time.plus(5.minutes)
        viewModelScope.launch {
            playbackStateHolder.setSleepTimer(SleepTimer.Custom(time = newTime))
        }
    }

    fun onSleepTimerDecreaseRequested() {
        val currentSleepTimer = _state.value.sleepTimer
        if (currentSleepTimer !is SleepTimer.Custom) {
            return
        }
        val newTime =
            if (currentSleepTimer.time.minus(5.minutes) < clock.now()) {
                clock.now()
            } else {
                currentSleepTimer.time.minus(5.minutes)
            }
        viewModelScope.launch {
            playbackStateHolder.setSleepTimer(SleepTimer.Custom(time = newTime))
        }
    }

    fun onFavoriteClicked() {
        longLivingScope.launch {
            val episodeId = _state.value.episodeId
            if (episodeId != null) {
                episodesRepository.updateFavorite(episodeId, true)
            }
        }
    }

    fun onNotFavoriteClicked() {
        longLivingScope.launch {
            val episodeId = _state.value.episodeId
            if (episodeId != null) {
                episodesRepository.updateFavorite(episodeId, false)
            }
        }
    }

    private fun updateSleepTimerDuration() {
        when (_state.value.sleepTimer) {
            is SleepTimer.Custom -> {
                startCustomSleepTimerDurationUpdate()
            }

            is SleepTimer.EndOfEpisode -> {
                customSleepTimerJob?.cancel()
                _state.update { it.copy(sleepTimerDuration = it.remainingDuration) }
            }

            is SleepTimer.None -> {
                customSleepTimerJob?.cancel()
                _state.update { it.copy(sleepTimerDuration = null) }
            }
        }
    }

    private fun startCustomSleepTimerDurationUpdate() {
        customSleepTimerJob?.cancel()
        customSleepTimerJob =
            viewModelScope.launch {
                while (true) {
                    val sleepTimer = _state.value.sleepTimer
                    if (sleepTimer is SleepTimer.Custom) {
                        _state.update { it.copy(sleepTimerDuration = sleepTimer.time.minus(clock.now())) }
                        delay(1_000)
                    } else {
                        break
                    }
                }
            }
    }

    companion object {
        fun factory(): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory, KoinComponent {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return PlayerViewModel(
                        playerController = get<PlayerController>(),
                        playbackCoordinator = get<PlaybackCoordinator>(),
                        playbackStateHolder = get<PlaybackStateHolder>(),
                        longLivingScope = get<CoroutineScope>(),
                        episodesRepository = get<EpisodesRepository>(),
                        clock = get<Clock>(),
                    ) as T
                }
            }
    }
}
