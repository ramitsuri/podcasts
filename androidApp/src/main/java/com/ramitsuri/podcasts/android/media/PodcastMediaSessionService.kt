package com.ramitsuri.podcasts.android.media

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.annotation.OptIn
import androidx.core.content.IntentCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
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
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSession.ConnectionResult
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.ramitsuri.podcasts.android.BuildConfig
import com.ramitsuri.podcasts.android.R
import com.ramitsuri.podcasts.android.media.MediaSessionConnectionPolicy.toConnectionResult
import com.ramitsuri.podcasts.model.Episode
import com.ramitsuri.podcasts.model.PlayingState
import com.ramitsuri.podcasts.model.ui.SleepTimer
import com.ramitsuri.podcasts.navigation.Route
import com.ramitsuri.podcasts.navigation.deepLinkWithArgValue
import com.ramitsuri.podcasts.player.PlayProgressTracker
import com.ramitsuri.podcasts.player.PlaybackCoordinator
import com.ramitsuri.podcasts.player.PlaybackStateHolder
import com.ramitsuri.podcasts.player.PlaybackTarget
import com.ramitsuri.podcasts.repositories.EpisodesRepository
import com.ramitsuri.podcasts.repositories.PodcastsRepository
import com.ramitsuri.podcasts.repositories.SessionHistoryRepository
import com.ramitsuri.podcasts.utils.LogHelper
import com.ramitsuri.podcasts.utils.getEpisodeDeepLinkIntent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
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
class PodcastMediaSessionService : MediaLibraryService(), KoinComponent {
    private val cache by inject<Cache>()
    private val httpDataSourceFactory by inject<DefaultHttpDataSource.Factory>()
    private val episodesRepository by inject<EpisodesRepository>()
    private val podcastsRepository by inject<PodcastsRepository>()
    private val sessionHistoryRepository by inject<SessionHistoryRepository>()
    private val playbackCoordinator by inject<PlaybackCoordinator>()
    private val playbackStateHolder by inject<PlaybackStateHolder>()
    private val playProgressTracker by inject<PlayProgressTracker>()
    private val longLivingScope by inject<CoroutineScope>()
    private val clock: Clock by inject<Clock>()

    private var exoPlayer: ExoPlayer? = null
    private var mediaSession: MediaLibrarySession? = null
    private lateinit var packageValidator: PackageValidator
    private lateinit var browseHandler: MediaLibraryBrowseHandler
    private lateinit var browseTreeObserver: BrowseTreeObserver
    private val coroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val activeEpisode = MutableStateFlow<Episode?>(null)
    private val onMediaEndedRunning = AtomicBoolean(false)
    private var playedEpisodeId: String? = null

    // Keep foreground alive during next-episode handoff, otherwise Media3 drops it in the brief
    // gap before preparing the next item and crashes on Android 12+ when locked
    private val isTransitioningToNextEpisode = AtomicBoolean(false)

    private var insertStartActionJob: Job? = null
    private var insertStopActionJob: Job? = null
    private var insertSpeedChangeActionJob: Job? = null

    private val playerErrorHandler =
        PlayerErrorHandler(
            currentHolderPositionMs = { playbackStateHolder.positionMs.value },
            pausePlayer = { mediaSession?.player?.pause() },
            clearTransitionFlag = { isTransitioningToNextEpisode.set(false) },
            updatePlayingState = playbackStateHolder::updatePlayingState,
            flushPosition = ::flushPosition,
            emitError = playbackStateHolder::emitError,
        )

    private val playbackResumptionHandler =
        PlaybackResumptionHandler(
            prepareResumption = playbackCoordinator::preparePlaybackResumption,
            onEpisodeResolved = { episode -> activeEpisode.update { episode } },
            buildMediaItem = ::buildEpisodeMediaItem,
        )

    private val externalPlaybackHandler =
        ExternalPlaybackHandler(
            getEpisode = episodesRepository::getEpisode,
            prepareExternalPlay = playbackCoordinator::prepareEpisodeForExternalPlay,
            flushOutgoingProgress = playProgressTracker::flush,
            clearPlayedEpisodeId = { playedEpisodeId = null },
            onEpisodePrepared = { episode -> activeEpisode.update { episode } },
            buildMediaItem = ::buildEpisodeMediaItem,
            getPlayerSnapshot = {
                val player = exoPlayer
                val currentMediaId = player?.currentMediaItem?.mediaId
                val isPlaying =
                    player != null &&
                        (player.isPlaying || playbackStateHolder.state.value.playingState.isPlaying)
                PlayerSnapshot(
                    currentMediaId = currentMediaId,
                    playbackState = player?.playbackState ?: Player.STATE_IDLE,
                    currentPositionMs = player?.currentPosition ?: 0L,
                    isPlaying = isPlaying,
                )
            },
        )

    private val servicePlaybackTarget =
        object : PlaybackTarget {
            override fun play(
                episode: Episode,
                fromBeginning: Boolean,
            ) {
                val player = mediaSession?.player ?: return
                playedEpisodeId = null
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
                .setUpstreamDataSourceFactory(httpDataSourceFactory)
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
        exoPlayer = player
        packageValidator = PackageValidator(this, isDebug = BuildConfig.DEBUG)
        browseHandler = MediaLibraryBrowseHandler(this, episodesRepository, podcastsRepository)
        browseTreeObserver =
            BrowseTreeObserver(
                flowSource = RepositoryBrowseTreeFlowSource(episodesRepository, podcastsRepository),
                scope = coroutineScope,
                notifyChildrenChanged = { parentId, itemCount ->
                    mediaSession?.notifyChildrenChanged(parentId, itemCount, null)
                },
            )
        val forwardingPlayer =
            EpisodeGuardForwardingPlayer(
                player = player,
                isEpisodeCompleted = { mediaId ->
                    activeEpisode.value?.takeIf { it.id == mediaId }?.isCompleted == true
                },
            )

        mediaSession =
            MediaLibrarySession.Builder(this, forwardingPlayer, MediaLibrarySessionCallback())
                .setId(UUID.randomUUID().toString())
                .setBitmapLoader(CoilMediaBitmapLoader(this, coroutineScope))
                .setCustomLayout(customLayout)
                .build()

        playbackStateHolder.updatePlayingState(PlayingState.NOT_PLAYING)

        // Setting activeEpisode sooner so that it's available for session tracking later
        launchSuspend {
            playbackStateHolder.state
                .map { it.activeEpisode }
                .distinctUntilChanged()
                .collectLatest { currentEpisode ->
                    activeEpisode.update { currentEpisode }
                }
        }

        launchSuspend {
            playbackStateHolder.state
                .map { it.activeEpisode }
                .filterNotNull()
                .distinctUntilChangedBy { it.id to it.podcastId }
                .collect { episode ->
                    LogHelper.d(TAG, "Updating session activity - episode: ${episode.title}")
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
        browseTreeObserver.start()
        launchSuspend {
            playbackStateHolder.state
                .map { it.activeEpisode }
                .distinctUntilChangedBy { it?.id to it?.duration }
                .collectLatest { currentEpisode ->
                    val player = mediaSession?.player ?: return@collectLatest
                    if (currentEpisode != null) {
                        syncEpisodeDuration(currentEpisode, player)
                    }
                }
        }
        launchSuspend {
            playbackStateHolder.state
                .map { state ->
                    val episode = state.activeEpisode
                    val isOutputtingAudio =
                        state.playingState == PlayingState.PLAYING &&
                            episode != null &&
                            !episode.isCompleted
                    if (isOutputtingAudio) episode.id else null
                }
                .distinctUntilChanged()
                .collectLatest { activeEpisodeId ->
                    if (activeEpisodeId == null) return@collectLatest
                    val player = mediaSession?.player ?: return@collectLatest
                    if (player.currentMediaItem?.mediaId == activeEpisodeId) {
                        playProgressTracker.onPlaybackStarted(
                            episodeId = activeEpisodeId,
                            positionMs = player.currentPosition,
                        )
                    }
                    while (true) {
                        delay(1.seconds)
                        val currentPlayer = mediaSession?.player
                        if (currentPlayer != null &&
                            currentPlayer.isPlaying &&
                            currentPlayer.currentMediaItem?.mediaId == activeEpisodeId
                        ) {
                            playProgressTracker.onProgressTick(
                                episodeId = activeEpisodeId,
                                positionMs = currentPlayer.currentPosition,
                            )
                        }
                    }
                }
        }
        launchSuspend {
            playbackStateHolder.state
                .map { it.trimSilence }
                .distinctUntilChanged()
                .collectLatest { trimSilence ->
                    exoPlayer?.skipSilenceEnabled = trimSilence
                }
        }
        launchSuspend {
            playbackStateHolder.state
                .map { it.playbackSpeed }
                .distinctUntilChanged()
                .collectLatest { speed ->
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
            playbackStateHolder.state
                .map { it.sleepTimer }
                .distinctUntilChanged()
                .collectLatest { sleepTimer ->
                    job?.cancel()
                    job =
                        coroutineScope {
                            launch {
                                if (sleepTimer is SleepTimer.Custom) {
                                    delay(sleepTimer.time.minus(clock.now()))
                                    mediaSession?.player?.pause()
                                    playbackStateHolder.setSleepTimer(SleepTimer.None)
                                }
                            }
                        }
                }
        }
    }

    private suspend fun syncEpisodeDuration(
        episode: Episode,
        player: Player,
    ) {
        if (player.currentMediaItem?.mediaId != episode.id) {
            return
        }
        val duration = player.duration
        if (duration != C.TIME_UNSET && episode.duration?.toLong() != (duration / MS_PER_SECOND)) {
            episodesRepository.updateDuration(episode.id, (duration / MS_PER_SECOND).toInt())
        }
    }

    private fun attachPlayerListener() {
        exoPlayer?.addListener(PlayerListener())
    }

    private fun stopPlaybackAndService() {
        isTransitioningToNextEpisode.set(false)
        insertStartActionJob?.cancel()
        insertStopActionJob?.cancel()
        mediaSession?.player?.let { player ->
            val mediaId = player.currentMediaItem?.mediaId
            val positionMs = player.currentPosition.coerceAtLeast(0L)
            val shouldFlush =
                mediaId != null &&
                    player.playbackState != Player.STATE_IDLE &&
                    player.playbackState != Player.STATE_ENDED
            playedEpisodeId = null
            player.pause()
            player.stop()
            if (shouldFlush && mediaId != null) {
                flushPosition(mediaId, positionMs)
            }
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
        if (::browseTreeObserver.isInitialized) {
            browseTreeObserver.stop()
        }
        mediaSession?.run {
            release()
            mediaSession = null
        }
        exoPlayer?.release()
        exoPlayer = null
        coroutineScope.cancel()
        super.onDestroy()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = mediaSession

    private inner class MediaLibrarySessionCallback : MediaLibrarySession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): ConnectionResult {
            val isTrusted =
                MediaSessionConnectionPolicy.isTrustedCaller(
                    isMediaNotificationController = session.isMediaNotificationController(controller),
                    packageName = controller.packageName,
                    uid = controller.uid,
                    packageValidator = packageValidator,
                )
            return MediaSessionConnectionPolicy.resolve(isTrusted).toConnectionResult(session)
        }

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> =
            Futures.immediateFuture(
                browseHandler.toLibraryItemResult(browseHandler.getLibraryRoot(params)),
            )

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String,
        ): ListenableFuture<LibraryResult<MediaItem>> =
            coroutineScope.future {
                browseHandler.toLibraryItemResult(browseHandler.getItem(mediaId))
            }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> =
            coroutineScope.future {
                browseHandler.toLibraryItemListResult(
                    browseHandler.getChildren(
                        parentId = parentId,
                        page = page,
                        pageSize = pageSize,
                        params = params,
                    ),
                )
            }

        override fun onSubscribe(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<Void>> =
            coroutineScope.future {
                val result = super.onSubscribe(session, browser, parentId, params).await()
                val hasSubscribers =
                    if (result.resultCode == LibraryResult.RESULT_SUCCESS) {
                        session.getSubscribedControllers(parentId).isNotEmpty()
                    } else {
                        session.getSubscribedControllers(parentId).any { it != browser }
                    }
                browseTreeObserver.syncPodcastObserver(
                    parentId = parentId,
                    hasSubscribers = hasSubscribers,
                )
                result
            }

        override fun onUnsubscribe(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
        ): ListenableFuture<LibraryResult<Void>> {
            browseTreeObserver.syncPodcastObserver(
                parentId = parentId,
                hasSubscribers = session.getSubscribedControllers(parentId).any { it != browser },
            )
            return super.onUnsubscribe(session, browser, parentId)
        }

        override fun onDisconnected(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ) {
            super.onDisconnected(session, controller)
            val librarySession = session as? MediaLibrarySession ?: return
            browseTreeObserver.onControllersChanged { parentId ->
                librarySession.getSubscribedControllers(parentId).isNotEmpty()
            }
        }

        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> =
            coroutineScope.future {
                externalPlaybackHandler.onSetMediaItems(
                    mediaItems = mediaItems,
                    startIndex = startIndex,
                    startPositionMs = startPositionMs,
                )
            }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> =
            coroutineScope.future {
                externalPlaybackHandler.onAddMediaItems(mediaItems).toMutableList()
            }

        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            return coroutineScope.future {
                playbackResumptionHandler.onPlaybackResumption()
            }
        }

        override fun onMediaButtonEvent(
            session: MediaSession,
            controllerInfo: MediaSession.ControllerInfo,
            intent: Intent,
        ): Boolean {
            val keyEvent = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
            val handled =
                keyEvent != null &&
                    MediaButtonEventHandler.handleKeyEvent(
                        action = keyEvent.action,
                        keyCode = keyEvent.keyCode,
                        player = session.player,
                    )
            return handled || super.onMediaButtonEvent(session, controllerInfo, intent)
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            if (customCommand.customAction == ACTION_SKIP_30) {
                session.player.seekRelative(SEEK_SKIP_DURATION_MS)
            }
            if (customCommand.customAction == ACTION_REPLAY_10) {
                session.player.seekRelative(-SEEK_REPLAY_DURATION_MS)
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

    private fun buildEpisodeMediaItem(episode: Episode): MediaItem =
        episode.asMediaItem(
            artworkUriOverride = episode.cachedArtworkUri(this@PodcastMediaSessionService),
        )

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
                    activeEpisode.value?.takeIf { it.id == mediaId }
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
                val previousState = playbackStateHolder.state.value.playingState
                val state =
                    PlayingState.fromPlayerState(
                        isBuffering = player.playbackState == STATE_BUFFERING,
                        playWhenReady = player.playWhenReady,
                        isPlaying = player.isPlaying,
                    )
                val mediaId = player.currentMediaItem?.mediaId
                if (state == PlayingState.PLAYING && mediaId != null) {
                    playedEpisodeId = mediaId
                }
                playbackStateHolder.updatePlayingState(state)
                if (previousState.isPlaying &&
                    state == PlayingState.NOT_PLAYING &&
                    mediaId != null &&
                    playedEpisodeId == mediaId &&
                    player.playbackState != Player.STATE_ENDED &&
                    player.playbackState != Player.STATE_IDLE
                ) {
                    flushPosition(mediaId, player.currentPosition.coerceAtLeast(0L))
                }
                when {
                    player.playbackState == Player.STATE_ENDED -> Unit
                    state == PlayingState.PLAYING -> scheduleSessionHistoryAction(mediaSession, isStart = true)
                    state == PlayingState.NOT_PLAYING -> scheduleSessionHistoryAction(mediaSession, isStart = false)
                    state == PlayingState.LOADING -> insertStopActionJob?.cancel()
                }
            }
            if (events.contains(Player.EVENT_PLAYBACK_STATE_CHANGED) &&
                player.playbackState == Player.STATE_READY
            ) {
                val currentEpisode = activeEpisode.value
                if (currentEpisode != null) {
                    launchSuspend {
                        syncEpisodeDuration(currentEpisode, player)
                    }
                }
            }
            if (events.contains(Player.EVENT_PLAYBACK_STATE_CHANGED) &&
                player.playbackState == Player.STATE_ENDED
            ) {
                onMediaEnded()
            }
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            if (reason != Player.DISCONTINUITY_REASON_SEEK) {
                return
            }
            val mediaId = mediaSession?.player?.currentMediaItem?.mediaId ?: return
            val positionMs = newPosition.positionMs.coerceAtLeast(0L)
            playbackStateHolder.updatePosition(positionMs)
            longLivingScope.launch {
                val episode =
                    activeEpisode.value?.takeIf { it.id == mediaId }
                        ?: episodesRepository.getEpisode(mediaId)
                if (episode?.isCompleted == true) {
                    episodesRepository.markNotPlayed(mediaId, (positionMs / MS_PER_SECOND).toInt())
                    playProgressTracker.recordPersisted(mediaId, positionMs)
                } else {
                    playProgressTracker.flush(mediaId, positionMs)
                }
            }
        }

        override fun onPlayWhenReadyChanged(
            playWhenReady: Boolean,
            reason: Int,
        ) {
            if (!playWhenReady) return
            val episode = activeEpisode.value ?: return
            if (episode.isCompleted || mediaSession?.player?.playbackState == Player.STATE_ENDED) {
                mediaSession?.player?.seekTo(0L)
                launchSuspend {
                    episodesRepository.markNotPlayed(episode.id)
                    playProgressTracker.reset(episode.id)
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            LogHelper.v(TAG, "ExoPlayer error: ${error.errorCodeName} - ${error.message}")
            val player = mediaSession?.player
            val mediaId = player?.currentMediaItem?.mediaId ?: activeEpisode.value?.id
            val hasPlayedActiveEpisode = mediaId != null && playedEpisodeId == mediaId
            val playerPositionMs = player?.currentPosition ?: 0L
            playedEpisodeId = null
            playerErrorHandler.onPlayerError(
                episodeId = mediaId,
                hasPlayedActiveEpisode = hasPlayedActiveEpisode,
                playerPositionMs = playerPositionMs,
                errorMessage = error.localizedMessage ?: error.message,
            )
        }
    }

    private fun flushPosition(
        mediaId: String,
        positionMs: Long,
    ) {
        longLivingScope.launch {
            val episode =
                activeEpisode.value?.takeIf { it.id == mediaId }
                    ?: episodesRepository.getEpisode(mediaId)
            if (episode != null && !episode.isCompleted) {
                playProgressTracker.flush(mediaId, positionMs)
            }
        }
    }

    private fun onMediaEnded() {
        if (onMediaEndedRunning.getAndSet(true)) {
            LogHelper.d(TAG, "onMediaEnded already running")
            return
        }
        playedEpisodeId = null
        isTransitioningToNextEpisode.set(true)
        launchSuspend {
            try {
                val session = mediaSession
                val player = session?.player
                val mediaId = player?.currentMediaItem?.mediaId
                val currentEpisode =
                    activeEpisode.value?.takeIf { mediaId == null || it.id == mediaId }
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
        const val ACTION_REPLAY_10 = "com.ramitsuri.podcasts.session_command.replay_10"
        const val ACTION_SKIP_30 = "com.ramitsuri.podcasts.session_command.skip_30"
        const val ACTION_STOP_PLAYBACK = "com.ramitsuri.podcasts.session_command.stop_playback"
        private const val ACTION_SAVE_TO_FAVORITES = "com.ramitsuri.podcasts.session_command.save_to_favorites"
        private const val SESSION_HISTORY_DEBOUNCE_MS = 500L
        private const val MS_PER_SECOND = 1_000L
    }
}
