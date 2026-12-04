package com.ramitsuri.podcasts.player

import com.ramitsuri.podcasts.repositories.EpisodesRepository
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class PlayProgressTracker internal constructor(
    private val episodesRepository: EpisodesRepository,
    private val playbackStateHolder: PlaybackStateHolder,
    private val clock: Clock,
) {
    private val mutex = Mutex()
    private var activeEpisodeId: String? = null
    private var lastPersisted = PersistedProgress(persistedAt = clock.now())

    suspend fun onPlaybackStarted(
        episodeId: String,
        positionMs: Long,
    ) {
        updateHolderPosition(positionMs)
        mutex.withLock {
            if (activeEpisodeId != episodeId) {
                activeEpisodeId = episodeId
                lastPersisted = PersistedProgress(persistedAt = clock.now())
            } else {
                lastPersisted = lastPersisted.copy(persistedAt = clock.now())
            }
        }
    }

    suspend fun onProgressTick(
        episodeId: String,
        positionMs: Long,
    ) {
        val clampedMs = updateHolderPosition(positionMs)
        val positionSeconds = (clampedMs / MS_PER_SECOND).toInt()
        mutex.withLock {
            val now = clock.now()
            if (activeEpisodeId != episodeId) {
                activeEpisodeId = episodeId
                lastPersisted = PersistedProgress(persistedAt = now)
                return
            }
            if (now - lastPersisted.persistedAt >= THROTTLE_INTERVAL &&
                positionSeconds > 0 &&
                (lastPersisted.episodeId != episodeId || lastPersisted.seconds != positionSeconds)
            ) {
                episodesRepository.updatePlayProgress(episodeId, positionSeconds)
                lastPersisted =
                    PersistedProgress(
                        persistedAt = now,
                        episodeId = episodeId,
                        seconds = positionSeconds,
                    )
            }
        }
    }

    suspend fun flush(
        episodeId: String,
        positionMs: Long,
    ) {
        val clampedMs = updateHolderPosition(positionMs)
        val positionSeconds = (clampedMs / MS_PER_SECOND).toInt()
        mutex.withLock {
            val now = clock.now()
            if (lastPersisted.episodeId != episodeId || lastPersisted.seconds != positionSeconds) {
                episodesRepository.updatePlayProgress(episodeId, positionSeconds)
            }
            activeEpisodeId = episodeId
            lastPersisted =
                PersistedProgress(
                    persistedAt = now,
                    episodeId = episodeId,
                    seconds = positionSeconds,
                )
        }
    }

    suspend fun recordPersisted(
        episodeId: String,
        positionMs: Long,
    ) {
        val clampedMs = updateHolderPosition(positionMs)
        val positionSeconds = (clampedMs / MS_PER_SECOND).toInt()
        mutex.withLock {
            activeEpisodeId = episodeId
            lastPersisted =
                PersistedProgress(
                    persistedAt = clock.now(),
                    episodeId = episodeId,
                    seconds = positionSeconds,
                )
        }
    }

    suspend fun reset(episodeId: String) {
        mutex.withLock {
            if (activeEpisodeId == episodeId || lastPersisted.episodeId == episodeId) {
                activeEpisodeId = null
                lastPersisted = PersistedProgress(persistedAt = clock.now())
            }
        }
    }

    private fun updateHolderPosition(positionMs: Long): Long {
        val clampedMs = positionMs.coerceAtLeast(0L)
        playbackStateHolder.updatePosition(clampedMs)
        return clampedMs
    }

    private data class PersistedProgress(
        val persistedAt: Instant,
        val episodeId: String? = null,
        val seconds: Int? = null,
    )

    companion object {
        private val THROTTLE_INTERVAL = 5.seconds
        private const val MS_PER_SECOND = 1_000L
    }
}
