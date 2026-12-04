package com.ramitsuri.podcasts.widget

import android.content.Context
import com.ramitsuri.podcasts.model.PlaybackState
import com.ramitsuri.podcasts.player.PlaybackStateHolder
import com.ramitsuri.podcasts.widget.AppWidget.Companion.clearWidget
import com.ramitsuri.podcasts.widget.AppWidget.Companion.updateWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

data class WidgetSyncState(
    val episodeId: String,
    val episodeTitle: String,
    val podcastId: Long,
    val podcastImageUrl: String,
    val isPlaying: Boolean,
)

internal fun PlaybackState.toWidgetSyncState(): WidgetSyncState? {
    val episode = activeEpisode ?: return null
    return WidgetSyncState(
        episodeId = episode.id,
        episodeTitle = episode.title,
        podcastId = episode.podcastId,
        podcastImageUrl = episode.podcastImageUrl,
        isPlaying = playingState.isPlaying,
    )
}

internal fun Flow<PlaybackState>.distinctWidgetUpdates(): Flow<WidgetSyncState?> =
    map { it.toWidgetSyncState() }
        .distinctUntilChanged { old, new ->
            old?.episodeId == new?.episodeId &&
                old?.episodeTitle == new?.episodeTitle &&
                old?.podcastImageUrl == new?.podcastImageUrl &&
                old?.isPlaying == new?.isPlaying
        }

class WidgetSynchronizer internal constructor(
    private val playbackStateFlow: StateFlow<PlaybackState>,
    private val awaitHydratedState: suspend () -> PlaybackState,
    private val coroutineScope: CoroutineScope,
    private val updateWidget: suspend (WidgetSyncState) -> Unit,
    private val clearWidget: suspend () -> Unit,
) {
    constructor(
        context: Context,
        playbackStateHolder: PlaybackStateHolder,
        coroutineScope: CoroutineScope,
    ) : this(
        playbackStateFlow = playbackStateHolder.state,
        awaitHydratedState = playbackStateHolder::awaitHydratedState,
        coroutineScope = coroutineScope,
        updateWidget = { syncState ->
            context.applicationContext.updateWidget(syncState)
        },
        clearWidget = {
            context.applicationContext.clearWidget()
        },
    )

    private var observeJob: Job? = null

    fun start() {
        if (observeJob?.isActive == true) return
        observeJob =
            coroutineScope.launch {
                awaitHydratedState()
                var hadActiveEpisode = false
                playbackStateFlow
                    .distinctWidgetUpdates()
                    .collectLatest { syncState ->
                        if (syncState != null) {
                            hadActiveEpisode = true
                            updateWidget(syncState)
                        } else if (hadActiveEpisode) {
                            hadActiveEpisode = false
                            clearWidget()
                        }
                    }
            }
    }

    suspend fun syncCurrentState() {
        val syncState = awaitHydratedState().toWidgetSyncState() ?: return
        updateWidget(syncState)
    }
}
