package com.ramitsuri.podcasts.android.media

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EpisodeGuardForwardingPlayerTest {
    @Test
    fun `guards all six setMediaItem overloads when same non-completed episode is ready or buffering`() {
        val item = MediaItem.Builder().setMediaId("ep-1").build()
        for (state in listOf(Player.STATE_READY, Player.STATE_BUFFERING)) {
            val fake = FakeDelegatePlayer(currentMediaId = "ep-1", playbackState = state)
            val forwardingPlayer =
                EpisodeGuardForwardingPlayer(
                    player = fake.proxy,
                    isEpisodeCompleted = { false },
                )

            forwardingPlayer.setMediaItem(item)
            forwardingPlayer.setMediaItem(item, 45_000L)
            forwardingPlayer.setMediaItem(item, false)
            forwardingPlayer.setMediaItems(mutableListOf(item))
            forwardingPlayer.setMediaItems(mutableListOf(item), false)
            forwardingPlayer.setMediaItems(mutableListOf(item), 0, C.TIME_UNSET)
            forwardingPlayer.setMediaItems(mutableListOf(item), 0, 45_000L)

            assertTrue(fake.calls.isEmpty(), "Expected no delegate calls in state=$state, got ${fake.calls}")
        }
    }

    @Test
    fun `explicit 0L seeks resetPosition true idle ended completed and different episodes delegate normally`() {
        val item1 = MediaItem.Builder().setMediaId("ep-1").build()
        val item2 = MediaItem.Builder().setMediaId("ep-2").build()

        // Explicit 0L seeks and resetPosition = true on ready same item
        val readyFake = FakeDelegatePlayer(currentMediaId = "ep-1", playbackState = Player.STATE_READY)
        val readyForwarder = EpisodeGuardForwardingPlayer(readyFake.proxy, isEpisodeCompleted = { false })
        readyForwarder.setMediaItem(item1, 0L)
        readyForwarder.setMediaItem(item1, true)
        readyForwarder.setMediaItems(mutableListOf(item1), true)
        readyForwarder.setMediaItems(mutableListOf(item1), 0, 0L)
        assertEquals(listOf("setMediaItem(2)", "setMediaItem(2)", "setMediaItems(2)", "setMediaItems(3)"), readyFake.calls)

        // Completed same item in STATE_READY
        val completedFake = FakeDelegatePlayer(currentMediaId = "ep-1", playbackState = Player.STATE_READY)
        val completedForwarder = EpisodeGuardForwardingPlayer(completedFake.proxy, isEpisodeCompleted = { it == "ep-1" })
        completedForwarder.setMediaItem(item1)
        completedForwarder.setMediaItems(mutableListOf(item1), 0, 120_000L)
        assertEquals(listOf("setMediaItem(1)", "setMediaItems(3)"), completedFake.calls)

        // STATE_IDLE and STATE_ENDED
        for (state in listOf(Player.STATE_IDLE, Player.STATE_ENDED)) {
            val stateFake = FakeDelegatePlayer(currentMediaId = "ep-1", playbackState = state)
            val stateForwarder = EpisodeGuardForwardingPlayer(stateFake.proxy, isEpisodeCompleted = { false })
            stateForwarder.setMediaItem(item1)
            assertEquals(listOf("setMediaItem(1)"), stateFake.calls)
        }

        // Different episode
        val switchFake = FakeDelegatePlayer(currentMediaId = "ep-1", playbackState = Player.STATE_READY)
        val switchForwarder = EpisodeGuardForwardingPlayer(switchFake.proxy, isEpisodeCompleted = { false })
        switchForwarder.setMediaItems(mutableListOf(item2), 0, 10_000L)
        assertEquals(listOf("setMediaItems(3)"), switchFake.calls)
    }

    private class FakeDelegatePlayer(
        private val currentMediaId: String?,
        private val playbackState: Int,
    ) {
        val calls = mutableListOf<String>()

        val proxy: Player =
            Proxy.newProxyInstance(
                Player::class.java.classLoader,
                arrayOf(Player::class.java),
            ) { _, method, args ->
                when (method.name) {
                    "getCurrentMediaItem" -> currentMediaId?.let { MediaItem.Builder().setMediaId(it).build() }
                    "getPlaybackState" -> playbackState
                    "setMediaItem", "setMediaItems" -> {
                        calls.add("${method.name}(${args?.size ?: 0})")
                        Unit
                    }
                    else -> error("Unexpected call: ${method.name}")
                }
            } as Player
    }
}
