package com.ramitsuri.podcasts.model

import com.ramitsuri.podcasts.model.ui.SleepTimer

data class PlaybackState(
    val activeEpisode: Episode? = null,
    val playingState: PlayingState = PlayingState.NOT_PLAYING,
    val playbackSpeed: Float = 1f,
    val trimSilence: Boolean = false,
    val sleepTimer: SleepTimer = SleepTimer.None,
)
