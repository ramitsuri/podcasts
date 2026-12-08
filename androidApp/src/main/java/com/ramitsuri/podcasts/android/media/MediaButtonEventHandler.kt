package com.ramitsuri.podcasts.android.media

import android.view.KeyEvent
import androidx.media3.common.Player

/**
 * Handles media button key events on `ACTION_DOWN` only so hardware next/previous presses
 * do not seek twice across `ACTION_DOWN` and `ACTION_UP`.
 */
internal object MediaButtonEventHandler {
    fun handleKeyEvent(
        action: Int,
        keyCode: Int,
        player: Player,
    ): Boolean {
        if (action != KeyEvent.ACTION_DOWN) {
            return false
        }
        val deltaMs =
            when (keyCode) {
                KeyEvent.KEYCODE_MEDIA_NEXT -> SEEK_SKIP_DURATION_MS
                KeyEvent.KEYCODE_MEDIA_PREVIOUS -> -SEEK_REPLAY_DURATION_MS
                else -> return false
            }
        player.seekRelative(deltaMs)
        return true
    }
}
