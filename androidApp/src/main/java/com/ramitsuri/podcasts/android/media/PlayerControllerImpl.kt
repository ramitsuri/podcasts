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
import com.ramitsuri.podcasts.player.PlayProgressTracker
import com.ramitsuri.podcasts.player.PlaybackStateHolder
import com.ramitsuri.podcasts.player.PlayerController
import com.ramitsuri.podcasts.repositories.EpisodesRepository
import com.ramitsuri.podcasts.utils.LogHelper
import kotlinx.coroutines.flow.firstOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

class PlayerControllerImpl(
    context: Context,
    private val episodesRepository: EpisodesRepository,
    private val playbackStateHolder: PlaybackStateHolder,
    private val playProgressTracker: PlayProgressTracker,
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
            playOnPlayer(
                player = controller,
                episodeId = episode.id,
                fromBeginning = fromBeginning,
                resumePositionMs = playbackStateHolder.positionMs.value,
                setMediaItem = {
                    controller.setMediaItemForEpisode(episode, context = appContext, fromBeginning = fromBeginning)
                },
            )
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
        val episode = playbackStateHolder.state.value.activeEpisode ?: getCurrentEpisode()
        if (episode == null) {
            LogHelper.v(TAG, "Seek requested but episode is null")
            return
        }
        val controller = commandQueue.awaitTargetOrNull()
        val loadedController =
            controller?.takeIf {
                it.currentMediaItem?.mediaId == episode.id &&
                    it.playbackState != Player.STATE_IDLE
            }

        if (loadedController != null && !loadedController.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)) {
            LogHelper.d(TAG, "Seek requested but not allowed")
            return
        }

        val maxMs = durationMs(loadedController, episode) ?: Long.MAX_VALUE
        val targetMs =
            when (type) {
                is SeekType.Absolute -> {
                    val basePositionMs =
                        loadedController?.currentPosition?.coerceAtLeast(0L)
                            ?: playbackStateHolder.positionMs.value
                    (basePositionMs + type.to.inWholeMilliseconds).coerceIn(0L, maxMs)
                }

                is SeekType.Percent -> {
                    val totalDurationMs = durationMs(loadedController, episode)
                    if (totalDurationMs == null) {
                        LogHelper.v(TAG, "Seek requested but no duration")
                        return
                    }
                    (totalDurationMs * type.percent.toDouble()).toLong().coerceIn(0L, maxMs)
                }
            }

        if (episode.isCompleted) {
            episodesRepository.markNotPlayed(episode.id, (targetMs / MS_PER_SECOND).toInt())
            playProgressTracker.recordPersisted(episode.id, targetMs)
        } else {
            playProgressTracker.flush(episode.id, targetMs)
        }
        loadedController?.seekTo(targetMs)
    }

    private fun durationMs(
        loadedController: MediaController?,
        episode: Episode,
    ): Long? {
        val controllerDurationMs = loadedController?.duration?.takeIf { it != C.TIME_UNSET && it > 0 }
        val episodeDurationMs = episode.duration?.toLong()?.takeIf { it > 0 }?.times(MS_PER_SECOND)
        return controllerDurationMs ?: episodeDurationMs
    }

    private suspend fun getCurrentEpisode() = episodesRepository.getCurrentEpisode().firstOrNull()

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

internal fun playOnPlayer(
    player: Player,
    episodeId: String,
    fromBeginning: Boolean,
    resumePositionMs: Long,
    setMediaItem: () -> Unit,
) {
    val isSameItem = player.currentMediaItem?.mediaId == episodeId
    if (!isSameItem) {
        setMediaItem()
        player.prepare()
    } else {
        if (fromBeginning) {
            player.seekTo(0L)
        } else if (player.playbackState == Player.STATE_IDLE) {
            // Reconcile idle player position with holder because stop() leaves ExoPlayer at EOF
            player.seekTo(resumePositionMs)
        }
        if (player.playbackState == Player.STATE_IDLE ||
            player.playbackState == Player.STATE_ENDED
        ) {
            player.prepare()
        }
    }
    player.play()
}
