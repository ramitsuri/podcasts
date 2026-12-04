package com.ramitsuri.podcasts.android.media

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.Player.STATE_BUFFERING
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.RenderersFactory
import androidx.media3.exoplayer.audio.MediaCodecAudioRenderer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSession.ConnectionResult
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionCommands
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.ramitsuri.podcasts.android.R
import com.ramitsuri.podcasts.model.Episode
import com.ramitsuri.podcasts.model.PlayingState
import com.ramitsuri.podcasts.model.ui.SleepTimer
import com.ramitsuri.podcasts.navigation.Route
import com.ramitsuri.podcasts.navigation.deepLinkWithArgValue
import com.ramitsuri.podcasts.player.PlaybackCoordinator
import com.ramitsuri.podcasts.player.PlaybackTarget
import com.ramitsuri.podcasts.repositories.EpisodesRepository
import com.ramitsuri.podcasts.repositories.SessionHistoryRepository
import com.ramitsuri.podcasts.settings.Settings
import com.ramitsuri.podcasts.utils.LogHelper
import com.ramitsuri.podcasts.utils.getEpisodeDeepLinkIntent
import com.ramitsuri.podcasts.widget.AppWidget.Companion.updateWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.Clock
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.time.Duration.Companion.seconds

@OptIn(UnstableApi::class)
class PodcastMediaSessionService : MediaSessionService(), KoinComponent {
    private val cache by inject<Cache>()
    private val episodesRepository by inject<EpisodesRepository>()
    private val sessionHistoryRepository by inject<SessionHistoryRepository>()
    private val settings by inject<Settings>()
    private val playbackCoordinator by inject<PlaybackCoordinator>()
    private val clock: Clock by inject<Clock>()

    private var mediaSession: MediaSession? = null
    private val coroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val currentlyPlayingEpisode = MutableStateFlow<Episode?>(null)
    private val onMediaEndedRunning = AtomicBoolean(false)

    // Keep foreground alive during next-episode handoff, otherwise Media3 drops it in the brief
    // gap before preparing the next item and crashes on Android 12+ when locked
    private val isTransitioningToNextEpisode = AtomicBoolean(false)

    private var insertStartActionJob: Job? = null
    private var insertStopActionJob: Job? = null
    private var insertSpeedChangeActionJob: Job? = null

    private val servicePlaybackTarget =
        object : PlaybackTarget {
            override fun play(
                episode: Episode,
                fromBeginning: Boolean,
            ) {
                val player = mediaSession?.player ?: return
                player.setMediaItemForEpisode(
                    episode = episode,
                    context = this@PodcastMediaSessionService,
                    fromBeginning = fromBeginning,
                )
                player.prepare()
                player.play()
            }

            override fun pause() {
                mediaSession?.player?.pause()
            }

            override fun stop() {
                stopPlaybackAndService()
            }
        }

    override fun onCreate() {
        LogHelper.d(TAG, "onCreate")
        super.onCreate()

        val replay10Button =
            CommandButton.Builder()
                .setDisplayName(getString(R.string.replay_10))
                .setIconResId(R.drawable.ic_replay_10)
                .setSessionCommand(SessionCommand(ACTION_REPLAY_10, Bundle.EMPTY))
                .build()
        val skip30Button =
            CommandButton.Builder()
                .setDisplayName(getString(R.string.skip_30))
                .setIconResId(R.drawable.ic_skip_30)
                .setSessionCommand(SessionCommand(ACTION_SKIP_30, Bundle.EMPTY))
                .build()
        // TODO make available
        val saveToFavoritesButton =
            CommandButton.Builder()
                .setDisplayName(getString(R.string.save_to_favorites))
                .setIconResId(R.drawable.ic_favorite)
                .setSessionCommand(SessionCommand(ACTION_SAVE_TO_FAVORITES, Bundle.EMPTY))
                .build()
        val customLayout = listOf(replay10Button, skip30Button)

        val audioAttributes =
            AudioAttributes.Builder()
                .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                .setUsage(C.USAGE_MEDIA)
                .build()
        val cacheFactory =
            CacheDataSource.Factory()
                .setCache(cache)
                .setUpstreamDataSourceFactory(DefaultHttpDataSource.Factory())
                .setCacheWriteDataSinkFactory(null)
        val mediaSourceFactory = ProgressiveMediaSource.Factory(cacheFactory)
        val audioOnlyRenderersFactory =
            RenderersFactory { handler, _, audioListener, _, _ ->
                arrayOf(MediaCodecAudioRenderer(this, MediaCodecSelector.DEFAULT, handler, audioListener))
            }
        // ExoPlayer only holds the active episode. Queue stays in SQLite and PlaybackCoordinator
        // advances it to avoid playlist-diffing rebuffers and index drift.
        val player =
            ExoPlayer.Builder(this, audioOnlyRenderersFactory, mediaSourceFactory)
                .setAudioAttributes(audioAttributes, true)
                .setHandleAudioBecomingNoisy(true)
                .build()

        mediaSession =
            MediaSession.Builder(this, player)
                .setId(UUID.randomUUID().toString())
                .setCallback(MediaSessionCallback())
                .setBitmapLoader(CoilMediaBitmapLoader(this, coroutineScope))
                .setCustomLayout(customLayout)
                .build()

        launchSuspend {
            settings.setPlayingState(PlayingState.NOT_PLAYING)
        }
        // Setting currentlyPlayingEpisode sooner so that it's available for session tracking later
        launchSuspend {
            episodesRepository.getCurrentEpisode().collectLatest { currentEpisode ->
                currentlyPlayingEpisode.update { currentEpisode }
            }
        }

        launchSuspend {
            combine(
                episodesRepository.getCurrentEpisode(),
                settings.getPlayingStateFlow(),
            ) { episode, playingState ->
                if (episode == null) {
                    return@combine null
                }
                val playing = playingState == PlayingState.PLAYING
                episode to playing
            }
                .filterNotNull()
                .collect { (episode, playing) ->
                    LogHelper.d(TAG, "Updating session activity - episode: ${episode.title}, playing: $playing")
                    updateWidget(episode, playing)
                    getEpisodeDeepLinkIntent(episode)?.let { pendingIntent ->
                        mediaSession?.setSessionActivity(pendingIntent)
                    }
                }
        }

        attachPlayerListener()
        startListeningForUpdates()

        LogHelper.d(TAG, "Create with media session id: ${mediaSession?.id}")
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        LogHelper.d(TAG, "onStartCommand")
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onUpdateNotification(
        session: MediaSession,
        startInForegroundRequired: Boolean,
    ) {
        val requireForeground = startInForegroundRequired || isTransitioningToNextEpisode.get()
        super.onUpdateNotification(session, requireForeground)
    }

    private fun startListeningForUpdates() {
        launchSuspend {
            currentlyPlayingEpisode.collectLatest { currentEpisode ->
                val player = mediaSession?.player
                if (currentEpisode != null &&
                    player?.duration != null &&
                    player.currentMediaItem?.mediaId == currentEpisode.id
                ) {
                    val duration = player.duration
                    // Set episode's duration to what the player is reporting
                    if (duration != C.TIME_UNSET && currentEpisode.duration?.toLong() != (duration / 1000)) {
                        episodesRepository.updateDuration(currentEpisode.id, (duration / 1000).toInt())
                    }
                }
                while (true) {
                    if (player != null && player.isPlaying &&
                        currentEpisode != null && !currentEpisode.isCompleted &&
                        player.currentMediaItem?.mediaId == currentEpisode.id
                    ) {
                        val progressInSeconds = player.currentPosition.div(1000)
                        if (progressInSeconds != 0L) {
                            episodesRepository.updatePlayProgress(currentEpisode.id, progressInSeconds.toInt())
                        }
                    }
                    delay(1.seconds)
                }
            }
        }
        launchSuspend {
            settings.getTrimSilenceFlow().collectLatest { trimSilence ->
                val player = mediaSession?.player as? ExoPlayer
                player?.skipSilenceEnabled = trimSilence
            }
        }
        launchSuspend {
            settings.getPlaybackSpeedFlow().collectLatest { speed ->
                val session = mediaSession
                if (session != null) {
                    val player = session.player
                    player.setPlaybackSpeed(speed)
                    insertSpeedChangeActionJob?.cancel()
                    insertSpeedChangeActionJob =
                        coroutineScope.launch {
                            val playerSpeed = player.playbackParameters.speed
                            val isPlaying = player.isPlaying
                            withContext(Dispatchers.IO) {
                                delay(500)
                                sessionHistoryRepository.speedChange(
                                    isPlaying,
                                    session.id,
                                    playerSpeed,
                                )
                            }
                        }
                }
            }
        }
        launchSuspend {
            var job: Job? = null
            settings.getSleepTimerFlow().collectLatest { sleepTimer ->
                job?.cancel()
                job =
                    coroutineScope {
                        launch {
                            if (sleepTimer is SleepTimer.Custom) {
                                delay(sleepTimer.time.minus(clock.now()))
                                mediaSession?.player?.pause()
                                settings.setSleepTimer(SleepTimer.None)
                            }
                        }
                    }
            }
        }
    }

    private fun attachPlayerListener() {
        val player = mediaSession?.player as? ExoPlayer
        player?.addListener(PlayerListener())
    }

    private fun stopPlaybackAndService() {
        isTransitioningToNextEpisode.set(false)
        insertStartActionJob?.cancel()
        insertStopActionJob?.cancel()
        mediaSession?.player?.let { player ->
            player.pause()
            player.stop()
        }
        stopSelf()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        LogHelper.d(TAG, "onTaskRemoved")
        val player = mediaSession?.player ?: return
        if (!player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        LogHelper.d(TAG, "onDestroy")
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        coroutineScope.cancel()
        super.onDestroy()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    private inner class MediaSessionCallback : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): ConnectionResult {
            val sessionCommands =
                SessionCommands.Builder()
                    .add(SessionCommand(ACTION_REPLAY_10, Bundle.EMPTY))
                    .add(SessionCommand(ACTION_SKIP_30, Bundle.EMPTY))
                    .add(SessionCommand(ACTION_STOP_PLAYBACK, Bundle.EMPTY))
                    // .add(SessionCommand(ACTION_SAVE_TO_FAVORITES, Bundle.EMPTY))
                    .build()
            val playerCommands =
                ConnectionResult.DEFAULT_PLAYER_COMMANDS.buildUpon()
                    .remove(Player.COMMAND_SEEK_TO_PREVIOUS)
                    .remove(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                    .remove(Player.COMMAND_SEEK_TO_NEXT)
                    .remove(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                    .build()

            return ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(sessionCommands)
                .setAvailablePlayerCommands(playerCommands)
                .build()
        }

        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            return coroutineScope.future {
                val currentEpisode = currentlyPlayingEpisode.value
                if (currentEpisode != null) {
                    val startingPosition = currentEpisode.progressInSeconds.times(1000).toLong()
                    MediaSession.MediaItemsWithStartPosition(
                        listOf(
                            currentEpisode.asMediaItem(artworkUriOverride = currentEpisode.cachedArtworkUri(this@PodcastMediaSessionService)),
                        ),
                        C.INDEX_UNSET,
                        startingPosition,
                    )
                } else {
                    throw UnsupportedOperationException()
                }
            }
        }

        override fun onMediaButtonEvent(
            session: MediaSession,
            controllerInfo: MediaSession.ControllerInfo,
            intent: Intent,
        ): Boolean {
            val keyEvent = intent.extras?.getParcelable<KeyEvent>(Intent.EXTRA_KEY_EVENT)
            if (keyEvent?.keyCode == KeyEvent.KEYCODE_MEDIA_NEXT) {
                val currentPosition = session.player.currentPosition
                session.player.seekTo(currentPosition + 30_000)
                return true
            }
            if (keyEvent?.keyCode == KeyEvent.KEYCODE_MEDIA_PREVIOUS) {
                val currentPosition = session.player.currentPosition
                session.player.seekTo(currentPosition - 10_000)
                return true
            }
            return super.onMediaButtonEvent(session, controllerInfo, intent)
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            if (customCommand.customAction == ACTION_SKIP_30) {
                val currentPosition = session.player.currentPosition
                session.player.seekTo(currentPosition + 30_000)
            }
            if (customCommand.customAction == ACTION_REPLAY_10) {
                val currentPosition = session.player.currentPosition
                session.player.seekTo(currentPosition - 10_000)
            }
            if (customCommand.customAction == ACTION_STOP_PLAYBACK) {
                stopPlaybackAndService()
            }
            if (customCommand.customAction == ACTION_SAVE_TO_FAVORITES) {
                // TODO handle
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
    }

    private fun scheduleSessionHistoryAction(
        session: MediaSession?,
        isStart: Boolean,
    ) {
        val currentSession = session ?: return
        val mediaId = currentSession.player.currentMediaItem?.mediaId ?: return
        insertStartActionJob?.cancel()
        insertStopActionJob?.cancel()
        val speed = currentSession.player.playbackParameters.speed
        val job =
            coroutineScope.launch(Dispatchers.IO) {
                delay(SESSION_HISTORY_DEBOUNCE_MS)
                val episode =
                    currentlyPlayingEpisode.value?.takeIf { it.id == mediaId }
                        ?: episodesRepository.getEpisode(mediaId)
                if (episode == null) {
                    LogHelper.v(TAG, "Session history action skipped, episode is null")
                    return@launch
                }
                if (isStart) {
                    sessionHistoryRepository.episodeStart(
                        episode = episode,
                        sessionId = currentSession.id,
                        speed = speed,
                    )
                } else {
                    sessionHistoryRepository.episodeStop(
                        episode = episode,
                        sessionId = currentSession.id,
                        speed = speed,
                    )
                }
            }
        if (isStart) {
            insertStartActionJob = job
        } else {
            insertStopActionJob = job
        }
    }

    private inner class PlayerListener : Player.Listener {
        override fun onEvents(
            player: Player,
            events: Player.Events,
        ) {
            if (events.containsAny(
                    Player.EVENT_PLAYBACK_STATE_CHANGED,
                    Player.EVENT_PLAY_WHEN_READY_CHANGED,
                    Player.EVENT_IS_PLAYING_CHANGED,
                )
            ) {
                val state =
                    PlayingState.fromPlayerState(
                        isBuffering = player.playbackState == STATE_BUFFERING,
                        playWhenReady = player.playWhenReady,
                        isPlaying = player.isPlaying,
                    )
                settings.setPlayingState(state)
                when {
                    player.playbackState == Player.STATE_ENDED -> Unit
                    state == PlayingState.PLAYING -> scheduleSessionHistoryAction(mediaSession, isStart = true)
                    state == PlayingState.NOT_PLAYING -> scheduleSessionHistoryAction(mediaSession, isStart = false)
                    state == PlayingState.LOADING -> insertStopActionJob?.cancel()
                }
            }
            if (events.contains(Player.EVENT_PLAYBACK_STATE_CHANGED) &&
                player.playbackState == Player.STATE_ENDED
            ) {
                onMediaEnded()
            }
        }

        override fun onPlayWhenReadyChanged(
            playWhenReady: Boolean,
            reason: Int,
        ) {
            if (!playWhenReady) return
            val episode = currentlyPlayingEpisode.value ?: return
            if (episode.isCompleted || mediaSession?.player?.playbackState == Player.STATE_ENDED) {
                mediaSession?.player?.seekTo(0L)
                launchSuspend {
                    episodesRepository.markNotPlayed(episode.id)
                }
            }
        }
    }

    private fun onMediaEnded() {
        if (onMediaEndedRunning.getAndSet(true)) {
            LogHelper.d(TAG, "onMediaEnded already running")
            return
        }
        isTransitioningToNextEpisode.set(true)
        launchSuspend {
            try {
                val session = mediaSession
                val player = session?.player
                val mediaId = player?.currentMediaItem?.mediaId
                val currentEpisode =
                    currentlyPlayingEpisode.value?.takeIf { mediaId == null || it.id == mediaId }
                        ?: mediaId?.let { episodesRepository.getEpisode(it) }

                if (session != null && player != null && currentEpisode != null) {
                    insertStartActionJob?.cancel()
                    insertStopActionJob?.cancel()
                    sessionHistoryRepository.episodeStop(
                        episode = currentEpisode,
                        sessionId = session.id,
                        speed = player.playbackParameters.speed,
                    )
                    playbackCoordinator.onEpisodeCompleted(
                        completedEpisodeId = currentEpisode.id,
                        target = servicePlaybackTarget,
                    )
                }
            } finally {
                isTransitioningToNextEpisode.set(false)
                onMediaEndedRunning.set(false)
            }
        }
    }

    private fun launchSuspend(block: suspend () -> Unit): Job {
        return coroutineScope.launch {
            block()
        }
    }

    private fun getEpisodeDeepLinkIntent(episode: Episode): PendingIntent? {
        val navDeepLink =
            Route.EpisodeDetails(
                episodeId = episode.id,
                podcastId = episode.podcastId,
            ).deepLinkWithArgValue ?: return null
        return getEpisodeDeepLinkIntent(navDeepLink)
    }

    companion object {
        private const val TAG = "MediaSessionService"
        private const val ACTION_REPLAY_10 = "com.ramitsuri.podcasts.session_command.replay_10"
        private const val ACTION_SKIP_30 = "com.ramitsuri.podcasts.session_command.skip_30"
        const val ACTION_STOP_PLAYBACK = "com.ramitsuri.podcasts.session_command.stop_playback"
        private const val ACTION_SAVE_TO_FAVORITES = "com.ramitsuri.podcasts.session_command.save_to_favorites"
        private const val SESSION_HISTORY_DEBOUNCE_MS = 500L
    }
}
