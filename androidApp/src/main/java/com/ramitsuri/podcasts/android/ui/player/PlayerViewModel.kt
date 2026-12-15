package com.ramitsuri.podcasts.android.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.ramitsuri.podcasts.model.PlaybackError
import com.ramitsuri.podcasts.model.PlaybackState
import com.ramitsuri.podcasts.model.ui.PlayerViewState
import com.ramitsuri.podcasts.model.ui.SleepTimer
import com.ramitsuri.podcasts.player.PlaybackCoordinator
import com.ramitsuri.podcasts.player.PlaybackStateHolder
import com.ramitsuri.podcasts.player.PlayerController
import com.ramitsuri.podcasts.repositories.EpisodesRepository
import com.ramitsuri.podcasts.utils.RemoteConfigHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

sealed interface PlayerShareAction {
    data object SystemShare : PlayerShareAction

    data object ShowChooser : PlayerShareAction
}

class PlayerViewModel internal constructor(
    private val playbackStateFlow: StateFlow<PlaybackState>,
    private val positionMsFlow: StateFlow<Long>,
    private val playbackErrorsFlow: Flow<PlaybackError>,
    private val longLivingScope: CoroutineScope,
    private val clock: Clock,
    private val playActiveEpisode: suspend () -> Unit,
    private val pausePlayback: () -> Unit,
    private val skipAction: suspend () -> Unit,
    private val replayAction: suspend () -> Unit,
    private val seekAction: suspend (Float) -> Unit,
    private val setPlaybackSpeedAction: suspend (Float) -> Unit,
    private val setTrimSilenceAction: suspend (Boolean) -> Unit,
    private val setSleepTimerAction: suspend (SleepTimer) -> Unit,
    private val updateFavoriteAction: suspend (String, Boolean) -> Unit,
    private val isDevicePrivilegedAction: suspend () -> Boolean = { false },
) : ViewModel() {
    constructor(
        playerController: PlayerController,
        playbackCoordinator: PlaybackCoordinator,
        playbackStateHolder: PlaybackStateHolder,
        longLivingScope: CoroutineScope,
        episodesRepository: EpisodesRepository,
        clock: Clock,
        remoteConfigHelper: RemoteConfigHelper,
    ) : this(
        playbackStateFlow = playbackStateHolder.state,
        positionMsFlow = playbackStateHolder.positionMs,
        playbackErrorsFlow = playbackStateHolder.errors,
        longLivingScope = longLivingScope,
        clock = clock,
        playActiveEpisode = playbackCoordinator::playActiveEpisode,
        pausePlayback = playbackCoordinator::pause,
        skipAction = playerController::skip,
        replayAction = playerController::replay,
        seekAction = playerController::seek,
        setPlaybackSpeedAction = playbackStateHolder::setPlaybackSpeed,
        setTrimSilenceAction = playbackStateHolder::setTrimSilence,
        setSleepTimerAction = playbackStateHolder::setSleepTimer,
        updateFavoriteAction = episodesRepository::updateFavorite,
        isDevicePrivilegedAction = remoteConfigHelper::isDevicePrivileged,
    )

    private val _state = MutableStateFlow(PlayerViewState())
    val state = _state.asStateFlow()

    val errors: Flow<PlaybackError> = playbackErrorsFlow

    private val _shareActions = Channel<PlayerShareAction>(Channel.BUFFERED)
    val shareActions: Flow<PlayerShareAction> = _shareActions.receiveAsFlow()

    private var updateSeekJob: Job? = null
    private var customSleepTimerJob: Job? = null
    private var refreshShareConfigJob: Job? = null
    private var shareClickJob: Job? = null
    private var latestShareConfigRequestId = 0L
    private var lastActiveEpisodeId: String? = playbackStateFlow.value.activeEpisode?.id

    init {
        refreshAllowSharingToNotificationJournal()

        viewModelScope.launch {
            playbackStateFlow.collect { playbackState ->
                val newEpisodeId = playbackState.activeEpisode?.id
                val activeEpisodeChanged = newEpisodeId != lastActiveEpisodeId
                lastActiveEpisodeId = newEpisodeId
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
                if (activeEpisodeChanged) {
                    refreshAllowSharingToNotificationJournal()
                }
            }
        }

        viewModelScope.launch {
            positionMsFlow.collect { positionMs ->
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
            playActiveEpisode()
        }
    }

    fun onPauseClicked() {
        pausePlayback()
    }

    fun onSkipRequested() {
        viewModelScope.launch {
            skipAction()
            _state.update { it.copy(tempPlayProgress = null) }
        }
    }

    fun onReplayRequested() {
        viewModelScope.launch {
            replayAction()
            _state.update { it.copy(tempPlayProgress = null) }
        }
    }

    fun onSeekRequested(toPercentOfDuration: Float) {
        _state.update { it.copy(tempPlayProgress = toPercentOfDuration) }
        updateSeekJob?.cancel()
        updateSeekJob =
            viewModelScope.launch {
                delay(300)
                seekAction(toPercentOfDuration)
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
            setPlaybackSpeedAction(rounded)
            _state.update { it.copy(playbackSpeed = speed) }
            // Updated on the player via MediaSessionService
        }
    }

    fun toggleTrimSilence() {
        longLivingScope.launch {
            val newTrimSilence = !_state.value.trimSilence
            setTrimSilenceAction(newTrimSilence)
            _state.update { it.copy(trimSilence = newTrimSilence) }
            // Updated on the player via MediaSessionService
        }
    }

    fun onSleepTimerCancelRequested() {
        viewModelScope.launch {
            setSleepTimerAction(SleepTimer.None)
        }
    }

    fun onSleepTimerEndOfEpisodeRequested() {
        viewModelScope.launch {
            setSleepTimerAction(SleepTimer.EndOfEpisode)
        }
    }

    fun onSleepTimerCustomRequested(minutes: Int) {
        viewModelScope.launch {
            setSleepTimerAction(SleepTimer.Custom(clock.now().plus(minutes.minutes)))
        }
    }

    fun onSleepTimerIncreaseRequested() {
        val currentSleepTimer = _state.value.sleepTimer
        if (currentSleepTimer !is SleepTimer.Custom) {
            return
        }
        val newTime = currentSleepTimer.time.plus(5.minutes)
        viewModelScope.launch {
            setSleepTimerAction(SleepTimer.Custom(time = newTime))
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
            setSleepTimerAction(SleepTimer.Custom(time = newTime))
        }
    }

    fun onFavoriteClicked() {
        longLivingScope.launch {
            val episodeId = _state.value.episodeId
            if (episodeId != null) {
                updateFavoriteAction(episodeId, true)
            }
        }
    }

    fun onNotFavoriteClicked() {
        longLivingScope.launch {
            val episodeId = _state.value.episodeId
            if (episodeId != null) {
                updateFavoriteAction(episodeId, false)
            }
        }
    }

    fun onShareClicked() {
        refreshShareConfigJob?.cancel()
        shareClickJob?.cancel()
        shareClickJob =
            viewModelScope.launch {
                val isPrivileged = fetchAllowSharingToNotificationJournal()
                _shareActions.send(
                    if (isPrivileged) {
                        PlayerShareAction.ShowChooser
                    } else {
                        PlayerShareAction.SystemShare
                    },
                )
            }
    }

    private fun refreshAllowSharingToNotificationJournal() {
        refreshShareConfigJob?.cancel()
        refreshShareConfigJob =
            viewModelScope.launch {
                fetchAllowSharingToNotificationJournal()
            }
    }

    private suspend fun fetchAllowSharingToNotificationJournal(): Boolean {
        val requestId = ++latestShareConfigRequestId
        val isPrivileged = isDevicePrivilegedAction()
        if (requestId == latestShareConfigRequestId) {
            _state.update { it.copy(allowSharingToNotificationJournal = isPrivileged) }
        }
        return isPrivileged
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
                        val duration = sleepTimer.time.minus(clock.now()).coerceAtLeast(Duration.ZERO)
                        _state.update { it.copy(sleepTimerDuration = duration) }
                        delay(1.seconds)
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
                        remoteConfigHelper = get<RemoteConfigHelper>(),
                    ) as T
                }
            }
    }
}
