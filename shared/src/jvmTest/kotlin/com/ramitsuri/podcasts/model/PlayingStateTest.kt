package com.ramitsuri.podcasts.model

import kotlin.test.Test
import kotlin.test.assertEquals

class PlayingStateTest {
    @Test
    fun fromPlayerStateMapsLoadingPlayingAndNotPlayingWithoutFlicker() {
        assertEquals(
            PlayingState.LOADING,
            PlayingState.fromPlayerState(isBuffering = true, playWhenReady = true, isPlaying = false),
        )
        assertEquals(
            PlayingState.NOT_PLAYING,
            PlayingState.fromPlayerState(isBuffering = true, playWhenReady = false, isPlaying = false),
        )
        assertEquals(
            PlayingState.PLAYING,
            PlayingState.fromPlayerState(isBuffering = false, playWhenReady = true, isPlaying = true),
        )
        assertEquals(
            PlayingState.NOT_PLAYING,
            PlayingState.fromPlayerState(isBuffering = false, playWhenReady = false, isPlaying = false),
        )
    }
}
