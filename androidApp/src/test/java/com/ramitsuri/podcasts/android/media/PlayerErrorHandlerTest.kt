package com.ramitsuri.podcasts.android.media

import com.ramitsuri.podcasts.model.PlaybackError
import com.ramitsuri.podcasts.model.PlayingState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PlayerErrorHandlerTest {
    @Test
    fun `mid-stream error stops cleanly without skipping queue and preserves position`() {
        var paused = false
        var transitionCleared = false
        var playingState = PlayingState.PLAYING
        val flushedPositions = mutableListOf<Pair<String, Long>>()
        val emittedErrors = mutableListOf<PlaybackError>()

        val handler =
            PlayerErrorHandler(
                currentHolderPositionMs = { 47_500L },
                pausePlayer = { paused = true },
                clearTransitionFlag = { transitionCleared = true },
                updatePlayingState = { playingState = it },
                flushPosition = { id, posMs -> flushedPositions.add(id to posMs) },
                emitError = { emittedErrors.add(it) },
            )

        handler.onPlayerError(
            episodeId = "ep-1",
            hasPlayedActiveEpisode = true,
            playerPositionMs = 45_000L,
            errorMessage = "Connection reset",
        )

        assertTrue(paused)
        assertTrue(transitionCleared)
        assertEquals(PlayingState.NOT_PLAYING, playingState)
        assertEquals(listOf("ep-1" to 47_500L), flushedPositions)
        assertEquals(listOf(PlaybackError(episodeId = "ep-1", message = "Connection reset")), emittedErrors)
    }

    @Test
    fun `initial load error transitions out of loading without overwriting saved position`() {
        var paused = false
        var playingState = PlayingState.LOADING
        val flushedPositions = mutableListOf<Pair<String, Long>>()
        val emittedErrors = mutableListOf<PlaybackError>()

        val handler =
            PlayerErrorHandler(
                currentHolderPositionMs = { 120_000L },
                pausePlayer = { paused = true },
                clearTransitionFlag = {},
                updatePlayingState = { playingState = it },
                flushPosition = { id, posMs -> flushedPositions.add(id to posMs) },
                emitError = { emittedErrors.add(it) },
            )

        handler.onPlayerError(
            episodeId = "ep-1",
            hasPlayedActiveEpisode = false,
            playerPositionMs = 0L,
            errorMessage = "Unable to connect",
        )

        assertTrue(paused)
        assertEquals(PlayingState.NOT_PLAYING, playingState)
        assertTrue(flushedPositions.isEmpty())
        assertEquals(listOf(PlaybackError(episodeId = "ep-1", message = "Unable to connect")), emittedErrors)
    }
}
