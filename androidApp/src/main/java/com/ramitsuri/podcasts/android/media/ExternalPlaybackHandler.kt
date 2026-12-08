package com.ramitsuri.podcasts.android.media

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import com.ramitsuri.podcasts.model.Episode
import com.ramitsuri.podcasts.player.ExternalPlayPreparation

internal data class PlayerSnapshot(
    val currentMediaId: String? = null,
    val playbackState: Int = Player.STATE_IDLE,
    val currentPositionMs: Long = 0L,
    val isPlaying: Boolean = false,
)

/**
 * Resolves external MediaSession item requests while passing already-resolved in-app items through.
 */
@OptIn(UnstableApi::class)
internal class ExternalPlaybackHandler(
    private val getEpisode: suspend (String) -> Episode?,
    private val prepareExternalPlay: suspend (String) -> ExternalPlayPreparation?,
    private val flushOutgoingProgress: suspend (String, Long) -> Unit,
    private val clearPlayedEpisodeId: () -> Unit,
    private val onEpisodePrepared: (Episode) -> Unit,
    private val buildMediaItem: (Episode) -> MediaItem,
    private val getPlayerSnapshot: () -> PlayerSnapshot,
    private val isItemResolved: (MediaItem) -> Boolean = { it.localConfiguration != null },
) {
    suspend fun onSetMediaItems(
        mediaItems: List<MediaItem>,
        startIndex: Int,
        startPositionMs: Long,
    ): MediaSession.MediaItemsWithStartPosition {
        if (mediaItems.all(isItemResolved)) {
            return MediaSession.MediaItemsWithStartPosition(mediaItems, startIndex, startPositionMs)
        }
        val selectedIndex = startIndex.takeIf { it in mediaItems.indices } ?: 0
        val requestedItem = mediaItems.getOrNull(selectedIndex) ?: throw IllegalArgumentException("Missing media item")
        val episodeId = requestedItem.mediaId
        val targetEpisode = requirePlayableEpisode(episodeId)

        val snapshot = getPlayerSnapshot()
        flushOutgoingIfNeeded(snapshot = snapshot, targetEpisodeId = episodeId)

        val isSwitching = snapshot.currentMediaId != episodeId
        if (isSwitching ||
            targetEpisode.isCompleted ||
            snapshot.playbackState == Player.STATE_IDLE ||
            snapshot.playbackState == Player.STATE_ENDED
        ) {
            clearPlayedEpisodeId()
        }

        val preparation =
            prepareExternalPlay(episodeId)
                ?: throw IllegalArgumentException("Unplayable or missing episode: $episodeId")
        val resolvedEpisode = preparation.episode
        onEpisodePrepared(resolvedEpisode)

        val isAlreadyLoaded =
            isEpisodeAlreadyLoaded(
                currentMediaId = snapshot.currentMediaId,
                targetMediaId = episodeId,
                playbackState = snapshot.playbackState,
                isCompleted = preparation.wasCompleted,
            )

        val resolvedStartPositionMs =
            when {
                startPositionMs != C.TIME_UNSET -> startPositionMs
                isAlreadyLoaded -> snapshot.currentPositionMs.coerceAtLeast(0L)
                else -> resolvedEpisode.progressInSeconds.coerceAtLeast(0) * MS_PER_SECOND
            }
        return MediaSession.MediaItemsWithStartPosition(
            listOf(buildMediaItem(resolvedEpisode)),
            0,
            resolvedStartPositionMs,
        )
    }

    suspend fun onAddMediaItems(mediaItems: List<MediaItem>): List<MediaItem> {
        if (mediaItems.all(isItemResolved)) {
            return mediaItems
        }
        return mediaItems.map { item ->
            if (isItemResolved(item)) {
                item
            } else {
                buildMediaItem(requirePlayableEpisode(item.mediaId))
            }
        }
    }

    private suspend fun requirePlayableEpisode(episodeId: String): Episode {
        require(episodeId.isNotBlank()) { "Media ID is blank" }
        return getEpisode(episodeId)?.takeIf { it.enclosureUrl.isNotBlank() }
            ?: throw IllegalArgumentException("Unplayable or missing episode: $episodeId")
    }

    private suspend fun flushOutgoingIfNeeded(
        snapshot: PlayerSnapshot,
        targetEpisodeId: String,
    ) {
        val outgoingId = snapshot.currentMediaId ?: return
        if (outgoingId == targetEpisodeId || !snapshot.isPlaying) {
            return
        }
        if (snapshot.playbackState == Player.STATE_IDLE || snapshot.playbackState == Player.STATE_ENDED) {
            return
        }
        val outgoingEpisode = getEpisode(outgoingId) ?: return
        if (!outgoingEpisode.isCompleted) {
            flushOutgoingProgress(outgoingId, snapshot.currentPositionMs.coerceAtLeast(0L))
        }
    }

    companion object {
        private const val MS_PER_SECOND = 1_000L
    }
}
