package com.ramitsuri.podcasts.android.media

import com.ramitsuri.podcasts.model.PlaybackError
import com.ramitsuri.podcasts.model.PlayingState

class PlayerErrorHandler(
    private val currentHolderPositionMs: () -> Long,
    private val pausePlayer: () -> Unit,
    private val clearTransitionFlag: () -> Unit,
    private val updatePlayingState: (PlayingState) -> Unit,
    private val flushPosition: (episodeId: String, positionMs: Long) -> Unit,
    private val emitError: (PlaybackError) -> Unit,
) {
    fun onPlayerError(
        episodeId: String?,
        hasPlayedActiveEpisode: Boolean,
        playerPositionMs: Long,
        errorMessage: String?,
    ) {
        clearTransitionFlag()
        pausePlayer()
        updatePlayingState(PlayingState.NOT_PLAYING)
        if (episodeId != null && hasPlayedActiveEpisode) {
            val preservedPositionMs = maxOf(playerPositionMs.coerceAtLeast(0L), currentHolderPositionMs())
            flushPosition(episodeId, preservedPositionMs)
        }
        emitError(PlaybackError(episodeId = episodeId, message = errorMessage))
    }
}
