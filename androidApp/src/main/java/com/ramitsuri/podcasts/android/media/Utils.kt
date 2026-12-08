package com.ramitsuri.podcasts.android.media

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import com.ramitsuri.podcasts.model.Episode
import com.ramitsuri.podcasts.utils.normalizeImageUrlOrNull

private const val MS_PER_SECOND = 1_000L
internal const val SEEK_SKIP_DURATION_MS = 30_000L
internal const val SEEK_REPLAY_DURATION_MS = 10_000L

fun Player.seekRelative(deltaMs: Long) {
    val maxPosition = if (duration != C.TIME_UNSET && duration > 0) duration else Long.MAX_VALUE
    val targetMs = (currentPosition + deltaMs).coerceIn(0L, maxPosition)
    seekTo(targetMs)
}

internal fun isEpisodeAlreadyLoaded(
    currentMediaId: String?,
    targetMediaId: String,
    playbackState: Int,
    isCompleted: Boolean,
): Boolean =
    currentMediaId == targetMediaId &&
        (playbackState == Player.STATE_READY || playbackState == Player.STATE_BUFFERING) &&
        !isCompleted

fun Episode.asMediaItem(artworkUriOverride: Uri? = null): MediaItem {
    val fallbackArtworkUri = normalizeImageUrlOrNull(podcastImageUrl)?.toUri()
    val metadata =
        MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(podcastName)
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setArtworkUri(artworkUriOverride ?: fallbackArtworkUri)
            .setMediaType(MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE)
            .build()
    val uri =
        Uri.Builder()
            .encodedPath(enclosureUrl)
            .build()
    return MediaItem.fromUri(uri)
        .buildUpon()
        .setMediaId(id)
        .setMediaMetadata(metadata)
        .build()
}

fun Player.setMediaItemForEpisode(
    episode: Episode,
    context: Context,
    fromBeginning: Boolean = false,
) {
    val startPositionMs = if (fromBeginning) 0L else episode.progressInSeconds * MS_PER_SECOND
    setMediaItem(
        episode.asMediaItem(artworkUriOverride = episode.cachedArtworkUri(context)),
        startPositionMs,
    )
}

@OptIn(ExperimentalCoilApi::class)
fun Episode.cachedArtworkUri(context: Context): Uri? {
    val cacheKey = normalizeImageUrlOrNull(podcastImageUrl) ?: return null
    return context.imageLoader.diskCache?.openSnapshot(cacheKey)?.use { snapshot ->
        snapshot.data.toFile().toUri()
    }
}
