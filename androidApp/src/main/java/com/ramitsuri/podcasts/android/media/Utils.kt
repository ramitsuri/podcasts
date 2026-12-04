package com.ramitsuri.podcasts.android.media

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import com.ramitsuri.podcasts.model.Episode

private const val MS_PER_SECOND = 1_000L

fun Episode.asMediaItem(artworkUriOverride: Uri? = null): MediaItem {
    val metadata =
        MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(podcastName)
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setArtworkUri(artworkUriOverride ?: podcastImageUrl.toUri())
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
fun Episode.cachedArtworkUri(context: Context): Uri? =
    context.imageLoader.diskCache?.openSnapshot(podcastImageUrl)?.use { snapshot ->
        snapshot.data.toFile().toUri()
    }
