package com.ramitsuri.podcasts.android.media

import android.content.Context
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaConstants
import com.ramitsuri.podcasts.android.R
import com.ramitsuri.podcasts.android.utils.minutesFormatted
import com.ramitsuri.podcasts.model.DownloadStatus
import com.ramitsuri.podcasts.model.Episode

@OptIn(UnstableApi::class)
internal data class EpisodeBrowseMetadata(
    val title: String,
    val displayTitle: String,
    val subtitle: String?,
    val artist: String,
    val artworkUri: String? = null,
    val contentStyleSingleItem: Int,
    val completionStatus: Int,
    val completionPercentage: Double?,
    val downloadStatus: Long,
) {
    fun toMediaMetadata(extras: Bundle? = toExtrasBundle()): MediaMetadata =
        MediaMetadata.Builder()
            .setTitle(title)
            .setDisplayTitle(displayTitle)
            .setSubtitle(subtitle)
            .setArtist(artist)
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setMediaType(MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE)
            .apply {
                artworkUri?.let { setArtworkUri(it.toUri()) }
            }
            .setExtras(extras)
            .build()

    internal fun writeExtras(
        putInt: (String, Int) -> Unit,
        putDouble: (String, Double) -> Unit,
        putLong: (String, Long) -> Unit,
    ) {
        putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_SINGLE_ITEM, contentStyleSingleItem)
        putInt(MediaConstants.EXTRAS_KEY_COMPLETION_STATUS, completionStatus)
        if (completionPercentage != null) {
            putDouble(MediaConstants.EXTRAS_KEY_COMPLETION_PERCENTAGE, completionPercentage)
        }
        putLong(MediaConstants.EXTRAS_KEY_DOWNLOAD_STATUS, downloadStatus)
    }

    private fun toExtrasBundle(): Bundle =
        Bundle().apply {
            writeExtras(
                putInt = ::putInt,
                putDouble = ::putDouble,
                putLong = ::putLong,
            )
        }

    companion object {
        private const val SUBTITLE_SEPARATOR = " • "
        private const val ZERO_MINUTES = 0L
        private const val MIN_COMPLETION_PERCENTAGE = 0.0
        private const val MAX_COMPLETION_PERCENTAGE = 1.0

        fun from(
            episode: Episode,
            context: Context,
            inPodcastFolder: Boolean,
        ): EpisodeBrowseMetadata =
            from(
                episode = episode,
                inPodcastFolder = inPodcastFolder,
                artworkUri = AlbumArtContentProvider.artworkUriString(context.packageName, episode.podcastId),
                formatMinutes = { minutes, suffix -> minutesFormatted(context, minutes, suffix) },
                leftSuffix = context.getString(R.string.play_state_button_left),
                completedLabel = context.getString(R.string.play_state_button_completed),
            )

        internal fun from(
            episode: Episode,
            inPodcastFolder: Boolean,
            artworkUri: String? = null,
            formatMinutes: (Long, String) -> String,
            leftSuffix: String,
            completedLabel: String,
        ): EpisodeBrowseMetadata {
            val validDuration = episode.duration?.takeIf { it > 0 }
            val timeOrStatusText =
                when {
                    episode.isCompleted -> completedLabel
                    validDuration != null -> {
                        val remainingMinutes =
                            (episode.remainingDuration?.inWholeMinutes ?: ZERO_MINUTES)
                                .coerceAtLeast(ZERO_MINUTES)
                        val suffix = if (episode.progressInSeconds > 0) leftSuffix else ""
                        formatMinutes(remainingMinutes, suffix)
                    }
                    else -> null
                }
            val subtitle =
                if (inPodcastFolder) {
                    timeOrStatusText
                } else {
                    listOfNotNull(
                        episode.podcastName.takeIf { it.isNotBlank() },
                        timeOrStatusText,
                    ).joinToString(SUBTITLE_SEPARATOR).ifEmpty { null }
                }

            val completionStatus =
                when {
                    episode.isCompleted -> MediaConstants.EXTRAS_VALUE_COMPLETION_STATUS_FULLY_PLAYED
                    episode.progressInSeconds > 0 -> MediaConstants.EXTRAS_VALUE_COMPLETION_STATUS_PARTIALLY_PLAYED
                    else -> MediaConstants.EXTRAS_VALUE_COMPLETION_STATUS_NOT_PLAYED
                }
            val completionPercentage =
                validDuration?.let { duration ->
                    when {
                        episode.isCompleted -> MAX_COMPLETION_PERCENTAGE
                        episode.progressInSeconds > 0 ->
                            (episode.progressInSeconds.toDouble() / duration.toDouble())
                                .coerceIn(MIN_COMPLETION_PERCENTAGE, MAX_COMPLETION_PERCENTAGE)
                        else -> null
                    }
                }
            val downloadStatus =
                when (episode.downloadStatus) {
                    DownloadStatus.DOWNLOADED -> MediaConstants.EXTRAS_VALUE_STATUS_DOWNLOADED
                    DownloadStatus.DOWNLOADING -> MediaConstants.EXTRAS_VALUE_STATUS_DOWNLOADING
                    DownloadStatus.NOT_DOWNLOADED,
                    DownloadStatus.QUEUED,
                    DownloadStatus.PAUSED,
                    -> MediaConstants.EXTRAS_VALUE_STATUS_NOT_DOWNLOADED
                }

            return EpisodeBrowseMetadata(
                title = episode.title,
                displayTitle = episode.title,
                subtitle = subtitle,
                artist = episode.podcastName,
                artworkUri = artworkUri,
                contentStyleSingleItem = MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM,
                completionStatus = completionStatus,
                completionPercentage = completionPercentage,
                downloadStatus = downloadStatus,
            )
        }
    }
}
