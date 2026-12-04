package com.ramitsuri.podcasts.android.media

import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import com.ramitsuri.podcasts.model.Episode
import com.ramitsuri.podcasts.player.PlaybackResumption

@OptIn(UnstableApi::class)
class PlaybackResumptionHandler(
    private val prepareResumption: suspend () -> PlaybackResumption?,
    private val onEpisodeResolved: (Episode) -> Unit,
    private val buildMediaItem: (Episode) -> MediaItem,
) {
    suspend fun onPlaybackResumption(): MediaSession.MediaItemsWithStartPosition {
        val resumption = prepareResumption() ?: throw UnsupportedOperationException()
        onEpisodeResolved(resumption.episode)
        return MediaSession.MediaItemsWithStartPosition(
            listOf(buildMediaItem(resumption.episode)),
            STARTING_MEDIA_ITEM_INDEX,
            resumption.startPositionMs,
        )
    }

    companion object {
        private const val STARTING_MEDIA_ITEM_INDEX = 0
    }
}
