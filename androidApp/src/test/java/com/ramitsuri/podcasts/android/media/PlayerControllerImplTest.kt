package com.ramitsuri.podcasts.android.media

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlayerControllerImplTest {
    @Test
    fun `idle same item seeks to resumePositionMs even when player position is past zero`() {
        val fake = FakePlayer(mediaId = "ep-1", playbackState = Player.STATE_IDLE, currentPosition = 300_000L)
        var setMediaItemCalled = false

        playOnPlayer(
            player = fake.proxy,
            episodeId = "ep-1",
            fromBeginning = false,
            resumePositionMs = 120_000L,
            setMediaItem = { setMediaItemCalled = true },
        )

        assertFalse(setMediaItemCalled)
        assertEquals(listOf(120_000L), fake.seekTargets)
        assertTrue(fake.prepareCalled)
        assertTrue(fake.playCalled)
    }

    @Test
    fun `idle same item scrubbed to zero seeks to zero when player position is at end`() {
        val fake = FakePlayer(mediaId = "ep-1", playbackState = Player.STATE_IDLE, currentPosition = 300_000L)

        playOnPlayer(
            player = fake.proxy,
            episodeId = "ep-1",
            fromBeginning = false,
            resumePositionMs = 0L,
            setMediaItem = {},
        )

        assertEquals(listOf(0L), fake.seekTargets)
        assertTrue(fake.prepareCalled)
        assertTrue(fake.playCalled)
    }

    @Test
    fun `fromBeginning seeks to zero and prepares when idle`() {
        val fake = FakePlayer(mediaId = "ep-1", playbackState = Player.STATE_IDLE, currentPosition = 300_000L)

        playOnPlayer(
            player = fake.proxy,
            episodeId = "ep-1",
            fromBeginning = true,
            resumePositionMs = 120_000L,
            setMediaItem = {},
        )

        assertEquals(listOf(0L), fake.seekTargets)
        assertTrue(fake.prepareCalled)
        assertTrue(fake.playCalled)
    }

    @Test
    fun `ready same item resumes without seeking or preparing`() {
        val fake = FakePlayer(mediaId = "ep-1", playbackState = Player.STATE_READY, currentPosition = 45_000L)

        playOnPlayer(
            player = fake.proxy,
            episodeId = "ep-1",
            fromBeginning = false,
            resumePositionMs = 120_000L,
            setMediaItem = {},
        )

        assertTrue(fake.seekTargets.isEmpty())
        assertFalse(fake.prepareCalled)
        assertTrue(fake.playCalled)
    }

    @Test
    fun `different item sets media item and prepares before playing`() {
        val fake = FakePlayer(mediaId = "ep-1", playbackState = Player.STATE_IDLE, currentPosition = 300_000L)
        var setMediaItemCalled = false

        playOnPlayer(
            player = fake.proxy,
            episodeId = "ep-2",
            fromBeginning = false,
            resumePositionMs = 60_000L,
            setMediaItem = { setMediaItemCalled = true },
        )

        assertTrue(setMediaItemCalled)
        assertTrue(fake.seekTargets.isEmpty())
        assertTrue(fake.prepareCalled)
        assertTrue(fake.playCalled)
    }

    private class FakePlayer(
        private val mediaId: String?,
        private val playbackState: Int,
        private val currentPosition: Long,
    ) {
        val seekTargets = mutableListOf<Long>()
        var prepareCalled = false
        var playCalled = false

        val proxy: Player =
            Proxy.newProxyInstance(
                Player::class.java.classLoader,
                arrayOf(Player::class.java),
            ) { _, method, args ->
                when (method.name) {
                    "getCurrentMediaItem" -> mediaId?.let { MediaItem.Builder().setMediaId(it).build() }
                    "getPlaybackState" -> playbackState
                    "getCurrentPosition" -> currentPosition
                    "seekTo" -> {
                        if (args != null && args.size == 1 && args[0] is Long) {
                            seekTargets.add(args[0] as Long)
                        }
                        Unit
                    }
                    "prepare" -> {
                        prepareCalled = true
                        Unit
                    }
                    "play" -> {
                        playCalled = true
                        Unit
                    }
                    else -> error("Unexpected call: ${method.name}")
                }
            } as Player
    }
}
