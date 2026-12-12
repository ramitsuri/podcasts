package com.ramitsuri.podcasts.android.ui.components

import com.ramitsuri.podcasts.android.R
import com.ramitsuri.podcasts.model.PlayingState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

class PlayStateButtonStateTest {
    @Test
    fun `resolvePlayPillState returns Playing and Loading ahead of completion or progress`() {
        val playing =
            resolvePlayPillState(
                playingState = PlayingState.PLAYING,
                isCompleted = true,
                hasBeenPlayed = true,
                remainingDuration = 12.minutes,
                progress = 0.5f,
            )
        assertEquals(
            PlayPillState.Playing(
                labelRes = R.string.play_state_button_playing,
                contentDescriptionRes = R.string.pause,
            ),
            playing,
        )
        assertTrue(playing.hasLabel)

        val loading =
            resolvePlayPillState(
                playingState = PlayingState.LOADING,
                isCompleted = false,
                hasBeenPlayed = true,
                remainingDuration = 12.minutes,
                progress = 0.5f,
            )
        assertEquals(
            PlayPillState.Loading(
                labelRes = R.string.play_state_button_loading,
                contentDescriptionRes = R.string.play_state_button_loading,
            ),
            loading,
        )
        assertTrue(loading.hasLabel)
    }

    @Test
    fun `resolvePlayPillState returns Completed when not playing and completed`() {
        val completed =
            resolvePlayPillState(
                playingState = PlayingState.NOT_PLAYING,
                isCompleted = true,
                hasBeenPlayed = true,
                remainingDuration = 0.minutes,
                progress = 1f,
            )
        assertEquals(
            PlayPillState.Completed(
                labelRes = R.string.play_state_button_completed,
                contentDescriptionRes = R.string.play,
            ),
            completed,
        )
        assertTrue(completed.hasLabel)
    }

    @Test
    fun `resolvePlayPillState returns InProgress with clamped progress and nullable duration`() {
        val withDuration =
            resolvePlayPillState(
                playingState = PlayingState.NOT_PLAYING,
                isCompleted = false,
                hasBeenPlayed = true,
                remainingDuration = 12.minutes,
                progress = 0.75f,
            )
        assertEquals(
            PlayPillState.InProgress(
                remainingMinutes = 12L,
                progress = 0.75f,
                contentDescriptionRes = R.string.play,
            ),
            withDuration,
        )
        assertTrue(withDuration.hasLabel)

        val iconOnly =
            resolvePlayPillState(
                playingState = PlayingState.NOT_PLAYING,
                isCompleted = false,
                hasBeenPlayed = true,
                remainingDuration = null,
                progress = 1.4f,
            )
        assertEquals(
            PlayPillState.InProgress(
                remainingMinutes = null,
                progress = 1f,
                contentDescriptionRes = R.string.play,
            ),
            iconOnly,
        )
        assertFalse(iconOnly.hasLabel)
    }

    @Test
    fun `resolvePlayPillState returns Unplayed with total duration or null for icon-only`() {
        val withDuration =
            resolvePlayPillState(
                playingState = PlayingState.NOT_PLAYING,
                isCompleted = false,
                hasBeenPlayed = false,
                remainingDuration = 36.minutes,
                progress = 0f,
            )
        assertEquals(
            PlayPillState.Unplayed(
                totalMinutes = 36L,
                contentDescriptionRes = R.string.play,
            ),
            withDuration,
        )
        assertTrue(withDuration.hasLabel)

        val iconOnly =
            resolvePlayPillState(
                playingState = PlayingState.NOT_PLAYING,
                isCompleted = false,
                hasBeenPlayed = false,
                remainingDuration = null,
                progress = 0f,
            )
        assertEquals(
            PlayPillState.Unplayed(
                totalMinutes = null,
                contentDescriptionRes = R.string.play,
            ),
            iconOnly,
        )
        assertFalse(iconOnly.hasLabel)
    }

    @Test
    fun `episodePlayProgress handles null, zero, normal, and overshot durations`() {
        assertEquals(0f, episodePlayProgress(durationSeconds = null, progressInSeconds = 120))
        assertEquals(0f, episodePlayProgress(durationSeconds = 0, progressInSeconds = 120))
        assertEquals(0f, episodePlayProgress(durationSeconds = 600, progressInSeconds = 0))
        assertEquals(0f, episodePlayProgress(durationSeconds = 600, progressInSeconds = -10))
        assertEquals(0.25f, episodePlayProgress(durationSeconds = 600, progressInSeconds = 150))
        assertEquals(1f, episodePlayProgress(durationSeconds = 600, progressInSeconds = 900))
    }
}
