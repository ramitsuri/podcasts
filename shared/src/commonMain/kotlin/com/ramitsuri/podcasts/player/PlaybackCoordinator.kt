package com.ramitsuri.podcasts.player

import com.ramitsuri.podcasts.model.Episode
import com.ramitsuri.podcasts.model.ui.SleepTimer
import com.ramitsuri.podcasts.repositories.EpisodesRepository
import com.ramitsuri.podcasts.repositories.PodcastsRepository
import com.ramitsuri.podcasts.settings.Settings
import com.ramitsuri.podcasts.utils.LogHelper
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class PlaybackResumption(
    val episode: Episode,
    val startPositionMs: Long,
)

data class ExternalPlayPreparation(
    val episode: Episode,
    val wasCompleted: Boolean,
)

class PlaybackCoordinator internal constructor(
    private val episodesRepository: EpisodesRepository,
    private val podcastsRepository: PodcastsRepository,
    private val settings: Settings,
    private val playbackStateHolder: PlaybackStateHolder,
    private val playProgressTracker: PlayProgressTracker,
    private val defaultTarget: PlaybackTarget,
) {
    private val mutex = Mutex()

    suspend fun play(episode: Episode) {
        mutex.withLock {
            playInternal(episode = episode, target = defaultTarget)
        }
    }

    suspend fun playActiveEpisode() {
        mutex.withLock {
            val episode = episodesRepository.getCurrentEpisode().firstOrNull()
            if (episode != null) {
                playInternal(episode = episode, target = defaultTarget)
            } else {
                LogHelper.v(TAG, "Active episode is null")
            }
        }
    }

    suspend fun preparePlaybackResumption(): PlaybackResumption? =
        mutex.withLock {
            val episode =
                episodesRepository.getCurrentEpisode().firstOrNull()
                    ?: run {
                        val fallback =
                            episodesRepository.getQueue().firstOrNull()
                                ?: podcastsRepository
                                    .getAllSubscribed()
                                    .map { it.id }
                                    .takeIf { it.isNotEmpty() }
                                    ?.let { subscribedIds ->
                                        episodesRepository
                                            .getEpisodesForPodcasts(
                                                podcastIds = subscribedIds,
                                                page = HOME_FALLBACK_PAGE,
                                                showCompleted = false,
                                            )
                                            .firstOrNull()
                                    }
                                ?: return@withLock null
                        episodesRepository.setCurrentlyPlayingEpisodeId(fallback.id)
                        fallback
                    }
            val resolvedEpisode = resetIfCompleted(episode)
            PlaybackResumption(
                episode = resolvedEpisode,
                startPositionMs = resolvedEpisode.progressInSeconds.coerceAtLeast(0) * MS_PER_SECOND,
            )
        }

    suspend fun prepareEpisodeForExternalPlay(episodeId: String): ExternalPlayPreparation? =
        mutex.withLock {
            val episode = episodesRepository.getEpisode(episodeId) ?: return@withLock null
            if (episode.enclosureUrl.isBlank()) {
                return@withLock null
            }
            episodesRepository.setCurrentlyPlayingEpisodeId(episode.id)
            val wasCompleted = episode.isCompleted
            val resolvedEpisode = resetIfCompleted(episode)
            ExternalPlayPreparation(
                episode = resolvedEpisode,
                wasCompleted = wasCompleted,
            )
        }

    fun pause() {
        defaultTarget.pause()
    }

    suspend fun markPlayed(episodeId: String) {
        mutex.withLock {
            val activeEpisode = episodesRepository.getCurrentEpisode().firstOrNull()
            val isPlaying = playbackStateHolder.state.value.playingState.isPlaying
            if (activeEpisode?.id == episodeId && isPlaying) {
                completeAndAdvance(episode = activeEpisode, target = defaultTarget)
            } else {
                episodesRepository.markPlayed(episodeId)
                playProgressTracker.reset(episodeId)
            }
        }
    }

    suspend fun onEpisodeCompleted(
        completedEpisodeId: String? = null,
        target: PlaybackTarget = defaultTarget,
    ) {
        mutex.withLock {
            val activeEpisode =
                completedEpisodeId?.let { episodesRepository.getEpisode(it) }
                    ?: episodesRepository.getCurrentEpisode().firstOrNull()
            if (activeEpisode == null) {
                target.stop()
                return
            }
            completeAndAdvance(episode = activeEpisode, target = target)
        }
    }

    private suspend fun playInternal(
        episode: Episode,
        target: PlaybackTarget,
    ) {
        episodesRepository.setCurrentlyPlayingEpisodeId(episode.id)
        val fromBeginning = episode.isCompleted
        val playableEpisode = resetIfCompleted(episode)
        target.play(playableEpisode, fromBeginning = fromBeginning)
    }

    private suspend fun resetIfCompleted(episode: Episode): Episode {
        if (!episode.isCompleted) {
            return episode
        }
        episodesRepository.markNotPlayed(episode.id)
        playProgressTracker.reset(episode.id)
        playbackStateHolder.updatePosition(0L)
        return episode.copy(
            completedAt = null,
            progressInSeconds = Episode.PLAY_PROGRESS_MIN,
        )
    }

    private suspend fun completeAndAdvance(
        episode: Episode,
        target: PlaybackTarget,
    ) {
        val sleepTimer = settings.getSleepTimerFlow().first()
        val autoPlayEnabled = settings.autoPlayNextInQueue().first()
        val queue = episodesRepository.getQueue()

        episodesRepository.markPlayed(episode.id)
        playProgressTracker.reset(episode.id)

        if (sleepTimer is SleepTimer.EndOfEpisode) {
            playbackStateHolder.setSleepTimer(SleepTimer.None)
            target.stop()
            return
        }

        val nextEpisode =
            if (autoPlayEnabled) {
                nextEpisodeInQueue(activeEpisode = episode, queue = queue)
            } else {
                null
            }

        if (nextEpisode != null) {
            playInternal(episode = nextEpisode, target = target)
        } else {
            target.stop()
        }
    }

    private fun nextEpisodeInQueue(
        activeEpisode: Episode,
        queue: List<Episode>,
    ): Episode? {
        val currentInQueue = queue.firstOrNull { it.id == activeEpisode.id }
        return if (currentInQueue != null) {
            queue
                .filter { it.queuePosition > currentInQueue.queuePosition }
                .minByOrNull { it.queuePosition }
        } else {
            queue
                .filter { it.id != activeEpisode.id }
                .minByOrNull { it.queuePosition }
        }
    }

    companion object {
        private const val TAG = "PlaybackCoordinator"
        private const val MS_PER_SECOND = 1_000L
        private const val HOME_FALLBACK_PAGE = 1L
    }
}
