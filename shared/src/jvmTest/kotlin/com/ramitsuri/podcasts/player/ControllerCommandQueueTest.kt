package com.ramitsuri.podcasts.player

import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ControllerCommandQueueTest {
    @Test
    fun commandsIssuedBeforeConnectRunInFifoOrderOnceConnected() {
        val queue = ControllerCommandQueue<MutableList<String>>()
        val target = mutableListOf<String>()

        queue.enqueueOrExecute { it.add("play") }
        queue.enqueueOrExecute { it.add("pause") }
        queue.enqueueOrExecute { it.add("stop") }

        assertEquals(emptyList(), target)

        queue.onConnected(target)

        assertEquals(listOf("play", "pause", "stop"), target)
    }

    @Test
    fun awaitTargetSuspendsUntilConnectedAndCanBeCancelled() =
        runBlocking {
            val queue = ControllerCommandQueue<MutableList<String>>()
            val target = mutableListOf<String>()

            val cancelledJob =
                async {
                    queue.awaitTargetOrNull()?.add("cancelled")
                }
            val activeJob =
                async {
                    queue.awaitTargetOrNull()?.add("awaited")
                }
            yield()
            assertFalse(activeJob.isCompleted)
            cancelledJob.cancel()

            queue.onConnected(target)
            activeJob.await()

            assertTrue(activeJob.isCompleted)
            assertEquals(listOf("awaited"), target)
        }

    @Test
    fun onConnectionFailedUnblocksAwaitersWithNull() =
        runBlocking {
            val queue = ControllerCommandQueue<MutableList<String>>()
            val deferred = async { queue.awaitTargetOrNull() }
            yield()

            queue.onConnectionFailed()

            assertNull(deferred.await())
            assertNull(queue.awaitTargetOrNull())
        }

    @Test
    fun commandsIssuedAfterConnectExecuteImmediately() {
        val queue = ControllerCommandQueue<MutableList<String>>()
        val target = mutableListOf<String>()
        queue.onConnected(target)

        queue.enqueueOrExecute { it.add("play") }

        assertEquals(listOf("play"), target)
    }
}
