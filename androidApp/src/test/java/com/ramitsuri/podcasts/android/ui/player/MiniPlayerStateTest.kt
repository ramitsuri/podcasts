package com.ramitsuri.podcasts.android.ui.player

import com.ramitsuri.podcasts.android.R
import com.ramitsuri.podcasts.model.PlayingState
import kotlin.test.Test
import kotlin.test.assertEquals

class MiniPlayerStateTest {
    @Test
    fun `formatMiniPlayerSubtitle joins show and remaining duration without trailing separator`() {
        assertEquals(
            "Decoder with Nilay Patel · 12 min left",
            formatMiniPlayerSubtitle(
                podcastName = "Decoder with Nilay Patel",
                remainingText = "12 min left",
            ),
        )
        assertEquals(
            "Decoder with Nilay Patel",
            formatMiniPlayerSubtitle(
                podcastName = "Decoder with Nilay Patel",
                remainingText = null,
            ),
        )
        assertEquals(
            "Decoder with Nilay Patel",
            formatMiniPlayerSubtitle(
                podcastName = "  Decoder with Nilay Patel  ",
                remainingText = "   ",
            ),
        )
        assertEquals(
            "12 min left",
            formatMiniPlayerSubtitle(
                podcastName = "",
                remainingText = "12 min left",
            ),
        )
        assertEquals(
            "",
            formatMiniPlayerSubtitle(
                podcastName = "  ",
                remainingText = null,
            ),
        )
    }

    @Test
    fun `resolveMiniPlayerPlayActionState maps all PlayingState values`() {
        assertEquals(
            MiniPlayerPlayActionState.Playing(R.string.pause),
            resolveMiniPlayerPlayActionState(PlayingState.PLAYING),
        )
        assertEquals(
            MiniPlayerPlayActionState.Paused(R.string.play),
            resolveMiniPlayerPlayActionState(PlayingState.NOT_PLAYING),
        )
        assertEquals(
            MiniPlayerPlayActionState.Loading(R.string.play_state_button_loading),
            resolveMiniPlayerPlayActionState(PlayingState.LOADING),
        )
    }

    @Test
    fun `clampMiniPlayerProgress clamps out-of-range and NaN values`() {
        assertEquals(0f, clampMiniPlayerProgress(-0.5f))
        assertEquals(0f, clampMiniPlayerProgress(Float.NaN))
        assertEquals(0.42f, clampMiniPlayerProgress(0.42f))
        assertEquals(1f, clampMiniPlayerProgress(1.8f))
    }
}
