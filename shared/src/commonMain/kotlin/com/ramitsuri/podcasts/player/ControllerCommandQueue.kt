package com.ramitsuri.podcasts.player

import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlin.coroutines.resume

class ControllerCommandQueue<T : Any> {
    private val lock = ReentrantLock()
    private var target: T? = null
    private var failed = false
    private val pending = mutableListOf<(T?) -> Unit>()

    fun enqueueOrExecute(command: (T) -> Unit) {
        var shouldRunNow: T? = null
        lock.withLock {
            val resolved = target
            if (resolved != null) {
                shouldRunNow = resolved
            } else if (!failed) {
                pending.add { value ->
                    if (value != null) {
                        command(value)
                    }
                }
            }
        }
        shouldRunNow?.let(command)
    }

    suspend fun awaitTargetOrNull(): T? {
        lock.withLock {
            if (target != null) return target
            if (failed) return null
        }
        return suspendCancellableCoroutine { continuation ->
            var waiter: ((T?) -> Unit)? = null
            var immediate: Pair<Boolean, T?>? = null
            lock.withLock {
                when {
                    target != null -> immediate = true to target
                    failed -> immediate = true to null
                    else -> {
                        val callback: (T?) -> Unit = { resolvedTarget ->
                            if (continuation.isActive) {
                                continuation.resume(resolvedTarget)
                            }
                        }
                        waiter = callback
                        pending.add(callback)
                    }
                }
            }
            val result = immediate
            if (result != null) {
                if (continuation.isActive) {
                    continuation.resume(result.second)
                }
            } else {
                continuation.invokeOnCancellation {
                    lock.withLock {
                        waiter?.let { pending.remove(it) }
                    }
                }
            }
        }
    }

    fun onConnected(resolvedTarget: T) {
        val toExecute =
            lock.withLock {
                target = resolvedTarget
                failed = false
                val copy = pending.toList()
                pending.clear()
                copy
            }
        toExecute.forEach { it(resolvedTarget) }
    }

    fun onConnectionFailed() {
        val toNotify =
            lock.withLock {
                failed = true
                val copy = pending.toList()
                pending.clear()
                copy
            }
        toNotify.forEach { it(null) }
    }
}
