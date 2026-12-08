package com.ramitsuri.podcasts.android.media

import androidx.annotation.OptIn
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi

/**
 * Guards all `setMediaItem` / `setMediaItems` overloads so re-selecting an already-loaded
 * non-completed episode does not re-prepare or rebuffer the active player.
 */
@OptIn(UnstableApi::class)
internal class EpisodeGuardForwardingPlayer(
    player: Player,
    private val isEpisodeCompleted: (String) -> Boolean,
) : ForwardingPlayer(player) {
    override fun setMediaItem(mediaItem: MediaItem) {
        if (shouldKeepLoadedEpisode(listOf(mediaItem))) return
        super.setMediaItem(mediaItem)
    }

    override fun setMediaItem(
        mediaItem: MediaItem,
        startPositionMs: Long,
    ) {
        if (shouldKeepLoadedEpisode(listOf(mediaItem), startPositionMs)) return
        super.setMediaItem(mediaItem, startPositionMs)
    }

    override fun setMediaItem(
        mediaItem: MediaItem,
        resetPosition: Boolean,
    ) {
        if (shouldKeepLoadedEpisode(listOf(mediaItem), resetPosition = resetPosition)) return
        super.setMediaItem(mediaItem, resetPosition)
    }

    override fun setMediaItems(mediaItems: MutableList<MediaItem>) {
        if (shouldKeepLoadedEpisode(mediaItems)) return
        super.setMediaItems(mediaItems)
    }

    override fun setMediaItems(
        mediaItems: MutableList<MediaItem>,
        resetPosition: Boolean,
    ) {
        if (shouldKeepLoadedEpisode(mediaItems, resetPosition = resetPosition)) return
        super.setMediaItems(mediaItems, resetPosition)
    }

    override fun setMediaItems(
        mediaItems: MutableList<MediaItem>,
        startIndex: Int,
        startPositionMs: Long,
    ) {
        if (shouldKeepLoadedEpisode(mediaItems, startPositionMs)) return
        super.setMediaItems(mediaItems, startIndex, startPositionMs)
    }

    private fun shouldKeepLoadedEpisode(
        mediaItems: List<MediaItem>,
        startPositionMs: Long? = null,
        resetPosition: Boolean = false,
    ): Boolean {
        if (resetPosition || startPositionMs == 0L) return false
        val incomingId = mediaItems.singleOrNull()?.mediaId?.takeIf { it.isNotBlank() } ?: return false
        return isEpisodeAlreadyLoaded(
            currentMediaId = wrappedPlayer.currentMediaItem?.mediaId,
            targetMediaId = incomingId,
            playbackState = wrappedPlayer.playbackState,
            isCompleted = isEpisodeCompleted(incomingId),
        )
    }
}
