package com.ramitsuri.podcasts.android.media

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.ramitsuri.podcasts.model.Episode
import com.ramitsuri.podcasts.player.ControllerCommandQueue
import com.ramitsuri.podcasts.player.PlayerController
import com.ramitsuri.podcasts.repositories.EpisodesRepository
import com.ramitsuri.podcasts.utils.LogHelper
import kotlinx.coroutines.flow.first
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

class PlayerControllerImpl(
    context: Context,
    private val episodesRepository: EpisodesRepository,
) : PlayerController {
    private val appContext = context.applicationContext
    private val commandQueue = ControllerCommandQueue<MediaController>()
    private var controllerFuture: ListenableFuture<MediaController>? = null

    override fun initializePlayer() {
        LogHelper.d(TAG, "Initialize player")
        val sessionToken = SessionToken(appContext, ComponentName(appContext, PodcastMediaSessionService::class.java))
        val future = MediaController.Builder(appContext, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                val controller = runCatching { future.get() }.getOrNull()
                if (controller != null) {
                    commandQueue.onConnected(controller)
                } else {
                    LogHelper.v(TAG, "Failed to connect MediaController")
                    commandQueue.onConnectionFailed()
                }
            },
            MoreExecutors.directExecutor(),
        )
    }

    override fun play(
        episode: Episode,
        fromBeginning: Boolean,
    ) {
        commandQueue.enqueueOrExecute { controller ->
            val isSameItem = controller.currentMediaItem?.mediaId == episode.id
            if (!isSameItem) {
                controller.setMediaItemForEpisode(episode, context = appContext, fromBeginning = fromBeginning)
                controller.prepare()
            } else {
                if (fromBeginning) {
                    controller.seekTo(0L)
                }
                if (controller.playbackState == Player.STATE_IDLE ||
                    controller.playbackState == Player.STATE_ENDED
                ) {
                    controller.prepare()
                }
            }
            controller.play()
        }
    }

    override fun pause() {
        commandQueue.enqueueOrExecute { controller ->
            controller.pause()
        }
    }

    override fun stop() {
        commandQueue.enqueueOrExecute { controller ->
            controller.sendCustomCommand(
                SessionCommand(PodcastMediaSessionService.ACTION_STOP_PLAYBACK, Bundle.EMPTY),
                Bundle.EMPTY,
            )
        }
    }

    override suspend fun seek(byPercentOfDuration: Float) {
        seek(SeekType.Percent(byPercentOfDuration))
    }

    override suspend fun skip() {
        val by = SKIP_SECONDS.seconds
        seek(SeekType.Absolute(by))
    }

    override suspend fun replay() {
        val by = (-REPLAY_SECONDS).seconds
        seek(SeekType.Absolute(by))
    }

    private suspend fun seek(type: SeekType) {
        val controller = commandQueue.awaitTargetOrNull()
        if (controller == null) {
            LogHelper.v(TAG, "Seek requested but MediaController failed to connect")
            return
        }
        if (!controller.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)) {
            LogHelper.d(TAG, "Seek requested but not allowed")
            return
        }
        val episode = getCurrentEpisode()
        if (episode == null) {
            LogHelper.v(TAG, "Seek requested but episode is null")
            return
        }
        if (episode.isCompleted) {
            episodesRepository.markNotPlayed(episode.id)
        }

        val newPlayProgress =
            when (type) {
                is SeekType.Absolute -> {
                    episode.progressInSeconds.seconds + type.to
                }

                is SeekType.Percent -> {
                    val duration = episode.duration?.seconds
                    if (duration == null) {
                        LogHelper.v(TAG, "Seek requested but no duration")
                        return
                    }
                    duration.times(type.percent.toDouble())
                }
            }
                .inWholeSeconds
                .coerceIn(0, maxSeekSeconds(controller, episode))
        episodesRepository.updatePlayProgress(episode.id, newPlayProgress.toInt())
        controller.seekTo(newPlayProgress * MS_PER_SECOND)
    }

    private fun maxSeekSeconds(
        controller: MediaController,
        episode: Episode,
    ): Long {
        val controllerDurationSeconds =
            controller.duration
                .takeIf { it != C.TIME_UNSET && it > 0 }
                ?.div(MS_PER_SECOND)
        val episodeDurationSeconds = episode.duration?.toLong()?.takeIf { it > 0 }
        return controllerDurationSeconds ?: episodeDurationSeconds ?: Long.MAX_VALUE
    }

    private suspend fun getCurrentEpisode() = episodesRepository.getCurrentEpisode().first()

    private sealed interface SeekType {
        data class Absolute(val to: Duration) : SeekType

        data class Percent(val percent: Float) : SeekType
    }

    companion object {
        private const val TAG = "PlayerController"
        private const val MS_PER_SECOND = 1_000L
        private const val SKIP_SECONDS = 30
        private const val REPLAY_SECONDS = 10
    }
}
