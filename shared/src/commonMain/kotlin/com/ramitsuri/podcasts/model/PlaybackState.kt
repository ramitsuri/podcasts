package com.ramitsuri.podcasts.model

import com.ramitsuri.podcasts.model.ui.SleepTimer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged

data class PlaybackState(
    val activeEpisode: Episode? = null,
    val playingState: PlayingState = PlayingState.NOT_PLAYING,
    val playbackSpeed: Float = 1f,
    val trimSilence: Boolean = false,
    val sleepTimer: SleepTimer = SleepTimer.None,
) {
    val playingEpisode: Episode?
        get() = if (playingState.isPlaying) activeEpisode else null
}

internal fun Flow<PlaybackState>.distinctActivePlayback(): Flow<PlaybackState> =
    distinctUntilChanged { old, new ->
        old.activeEpisode?.id == new.activeEpisode?.id &&
            old.activeEpisode?.podcastImageUrl == new.activeEpisode?.podcastImageUrl &&
            old.playingState == new.playingState
    }
