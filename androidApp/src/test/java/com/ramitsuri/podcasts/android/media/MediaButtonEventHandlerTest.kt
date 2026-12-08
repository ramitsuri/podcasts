package com.ramitsuri.podcasts.android.media

import android.view.KeyEvent
import androidx.media3.common.C
import androidx.media3.common.Player
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MediaButtonEventHandlerTest {
    @Test
    fun `action down next and previous seek once and clamp to bounds`() {
        val player = FakeSeekPlayer(currentPosition = 20_000L, duration = 45_000L)

        assertTrue(
            MediaButtonEventHandler.handleKeyEvent(
                action = KeyEvent.ACTION_DOWN,
                keyCode = KeyEvent.KEYCODE_MEDIA_NEXT,
                player = player.proxy,
            ),
        )
        assertTrue(
            MediaButtonEventHandler.handleKeyEvent(
                action = KeyEvent.ACTION_DOWN,
                keyCode = KeyEvent.KEYCODE_MEDIA_PREVIOUS,
                player = player.proxy,
            ),
        )

        assertEquals(listOf(45_000L, 10_000L), player.seekTargets)
    }

    @Test
    fun `action up and non-navigation keys are ignored without seeking`() {
        val player = FakeSeekPlayer(currentPosition = 20_000L, duration = C.TIME_UNSET)

        assertFalse(
            MediaButtonEventHandler.handleKeyEvent(
                action = KeyEvent.ACTION_UP,
                keyCode = KeyEvent.KEYCODE_MEDIA_NEXT,
                player = player.proxy,
            ),
        )
        assertFalse(
            MediaButtonEventHandler.handleKeyEvent(
                action = KeyEvent.ACTION_UP,
                keyCode = KeyEvent.KEYCODE_MEDIA_PREVIOUS,
                player = player.proxy,
            ),
        )
        assertFalse(
            MediaButtonEventHandler.handleKeyEvent(
                action = KeyEvent.ACTION_DOWN,
                keyCode = KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                player = player.proxy,
            ),
        )

        assertTrue(player.seekTargets.isEmpty())
    }

    private class FakeSeekPlayer(
        private val currentPosition: Long,
        private val duration: Long,
    ) {
        val seekTargets = mutableListOf<Long>()

        val proxy: Player =
            Proxy.newProxyInstance(
                Player::class.java.classLoader,
                arrayOf(Player::class.java),
            ) { _, method, args ->
                when (method.name) {
                    "getCurrentPosition" -> currentPosition
                    "getDuration" -> duration
                    "seekTo" -> {
                        if (args != null && args.size == 1 && args[0] is Long) {
                            seekTargets.add(args[0] as Long)
                        }
                        Unit
                    }
                    else -> error("Unexpected call: ${method.name}")
                }
            } as Player
    }
}
