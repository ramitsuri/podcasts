package com.ramitsuri.podcasts.android.media

import androidx.annotation.OptIn
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaConstants
import com.ramitsuri.podcasts.android.utils.DurationTemplates
import com.ramitsuri.podcasts.android.utils.formatMinutes
import com.ramitsuri.podcasts.model.DownloadStatus
import com.ramitsuri.podcasts.model.Episode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.time.Instant

@OptIn(UnstableApi::class)
class EpisodeBrowseMetadataTest {
    private val templates =
        DurationTemplates(
            minFormat = { minutes -> "$minutes min" },
            hourFormat = { hours -> "$hours hr" },
            hourAndMinFormat = { hours, minutes -> "$hours hr $minutes min" },
        )

    private fun buildMetadata(
        episode: Episode,
        inPodcastFolder: Boolean = false,
        artworkUri: String? = null,
    ): EpisodeBrowseMetadata =
        EpisodeBrowseMetadata.from(
            episode = episode,
            inPodcastFolder = inPodcastFolder,
            artworkUri = artworkUri,
            formatMinutes = { minutes, suffix -> formatMinutes(minutes, suffix, templates) },
            leftSuffix = " left",
            completedLabel = "Completed",
        )

    @Test
    fun `sets content provider artworkUri on browse episode metadata`() {
        val metadata =
            buildMetadata(
                episode = episode(podcastId = 42L),
                artworkUri = AlbumArtContentProvider.artworkUriString("com.ramitsuri.podcasts.android.debug", 42L),
            )

        assertEquals(
            "content://com.ramitsuri.podcasts.android.debug.albumart/podcast/42",
            metadata.artworkUri,
        )
    }

    @Test
    fun `populates title, displayTitle, artist, content style, and mixed-list vs folder subtitles`() {
        val unplayed =
            episode(
                title = "Episode One",
                podcastName = "Tech Podcast",
                duration = 3_900,
                progressInSeconds = 0,
            )
        val mixedUnplayed = buildMetadata(unplayed, inPodcastFolder = false)
        assertEquals("Episode One", mixedUnplayed.title)
        assertEquals("Episode One", mixedUnplayed.displayTitle)
        assertEquals("Tech Podcast", mixedUnplayed.artist)
        assertEquals("Tech Podcast • 1 hr 5 min", mixedUnplayed.subtitle)
        assertEquals(MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM, mixedUnplayed.contentStyleSingleItem)

        val folderUnplayed = buildMetadata(unplayed, inPodcastFolder = true)
        assertEquals("1 hr 5 min", folderUnplayed.subtitle)

        val inProgress =
            episode(
                title = "Episode Two",
                podcastName = "Tech Podcast",
                duration = 1_800,
                progressInSeconds = 600,
            )
        assertEquals("Tech Podcast • 20 min left", buildMetadata(inProgress, inPodcastFolder = false).subtitle)
        assertEquals("20 min left", buildMetadata(inProgress, inPodcastFolder = true).subtitle)

        val completed =
            episode(
                title = "Episode Three",
                podcastName = "Tech Podcast",
                duration = 1_800,
                progressInSeconds = 1_800,
                completedAt = Instant.fromEpochSeconds(1_000L),
            )
        assertEquals("Tech Podcast • Completed", buildMetadata(completed, inPodcastFolder = false).subtitle)
        assertEquals("Completed", buildMetadata(completed, inPodcastFolder = true).subtitle)
    }

    @Test
    fun `handles missing, zero, overshot durations and blank podcast names cleanly`() {
        val nullDuration =
            episode(
                podcastName = "Tech Podcast",
                duration = null,
                progressInSeconds = 120,
            )
        assertEquals("Tech Podcast", buildMetadata(nullDuration, inPodcastFolder = false).subtitle)
        assertNull(buildMetadata(nullDuration, inPodcastFolder = true).subtitle)

        val zeroDuration =
            episode(
                podcastName = "Tech Podcast",
                duration = 0,
                progressInSeconds = 0,
            )
        assertEquals("Tech Podcast", buildMetadata(zeroDuration, inPodcastFolder = false).subtitle)
        assertNull(buildMetadata(zeroDuration, inPodcastFolder = true).subtitle)

        val overshot =
            episode(
                podcastName = "Tech Podcast",
                duration = 300,
                progressInSeconds = 500,
            )
        assertEquals("Tech Podcast • 0 min left", buildMetadata(overshot, inPodcastFolder = false).subtitle)
        assertEquals("0 min left", buildMetadata(overshot, inPodcastFolder = true).subtitle)

        val blankPodcast =
            episode(
                podcastName = "   ",
                duration = 900,
                progressInSeconds = 0,
            )
        assertEquals("15 min", buildMetadata(blankPodcast, inPodcastFolder = false).subtitle)

        val blankPodcastNullDuration =
            episode(
                podcastName = "",
                duration = null,
                progressInSeconds = 0,
            )
        assertNull(buildMetadata(blankPodcastNullDuration, inPodcastFolder = false).subtitle)
    }

    @Test
    fun `sets completion status and percentage extras safely across edge cases`() {
        val notPlayed = episode(duration = 1_000, progressInSeconds = 0)
        val notPlayedMeta = buildMetadata(notPlayed)
        assertEquals(MediaConstants.EXTRAS_VALUE_COMPLETION_STATUS_NOT_PLAYED, notPlayedMeta.completionStatus)
        assertNull(notPlayedMeta.completionPercentage)

        val partiallyPlayed = episode(duration = 1_000, progressInSeconds = 250)
        val partialMeta = buildMetadata(partiallyPlayed)
        assertEquals(MediaConstants.EXTRAS_VALUE_COMPLETION_STATUS_PARTIALLY_PLAYED, partialMeta.completionStatus)
        assertEquals(0.25, partialMeta.completionPercentage)

        val overshotPartial = episode(duration = 300, progressInSeconds = 500)
        val overshotMeta = buildMetadata(overshotPartial)
        assertEquals(MediaConstants.EXTRAS_VALUE_COMPLETION_STATUS_PARTIALLY_PLAYED, overshotMeta.completionStatus)
        assertEquals(1.0, overshotMeta.completionPercentage)

        val partialNullDuration = episode(duration = null, progressInSeconds = 250)
        val partialNullMeta = buildMetadata(partialNullDuration)
        assertEquals(MediaConstants.EXTRAS_VALUE_COMPLETION_STATUS_PARTIALLY_PLAYED, partialNullMeta.completionStatus)
        assertNull(partialNullMeta.completionPercentage)

        val partialZeroDuration = episode(duration = 0, progressInSeconds = 250)
        val partialZeroMeta = buildMetadata(partialZeroDuration)
        assertEquals(MediaConstants.EXTRAS_VALUE_COMPLETION_STATUS_PARTIALLY_PLAYED, partialZeroMeta.completionStatus)
        assertNull(partialZeroMeta.completionPercentage)

        val completedWithDuration =
            episode(
                duration = 600,
                progressInSeconds = 600,
                completedAt = Instant.fromEpochSeconds(1_000L),
            )
        val completedMeta = buildMetadata(completedWithDuration)
        assertEquals(MediaConstants.EXTRAS_VALUE_COMPLETION_STATUS_FULLY_PLAYED, completedMeta.completionStatus)
        assertEquals(1.0, completedMeta.completionPercentage)

        val markPlayedNoDuration =
            episode(
                duration = null,
                progressInSeconds = Episode.PLAY_PROGRESS_MAX,
                completedAt = Instant.fromEpochSeconds(1_000L),
            )
        val markPlayedNoDurationMeta = buildMetadata(markPlayedNoDuration)
        assertEquals(
            MediaConstants.EXTRAS_VALUE_COMPLETION_STATUS_FULLY_PLAYED,
            markPlayedNoDurationMeta.completionStatus,
        )
        assertNull(markPlayedNoDurationMeta.completionPercentage)
    }

    @Test
    fun `maps download status to MediaConstants extras`() {
        assertEquals(
            MediaConstants.EXTRAS_VALUE_STATUS_DOWNLOADED,
            buildMetadata(episode(downloadStatus = DownloadStatus.DOWNLOADED)).downloadStatus,
        )
        assertEquals(
            MediaConstants.EXTRAS_VALUE_STATUS_DOWNLOADING,
            buildMetadata(episode(downloadStatus = DownloadStatus.DOWNLOADING)).downloadStatus,
        )
        assertEquals(
            MediaConstants.EXTRAS_VALUE_STATUS_NOT_DOWNLOADED,
            buildMetadata(episode(downloadStatus = DownloadStatus.NOT_DOWNLOADED)).downloadStatus,
        )
        assertEquals(
            MediaConstants.EXTRAS_VALUE_STATUS_NOT_DOWNLOADED,
            buildMetadata(episode(downloadStatus = DownloadStatus.QUEUED)).downloadStatus,
        )
        assertEquals(
            MediaConstants.EXTRAS_VALUE_STATUS_NOT_DOWNLOADED,
            buildMetadata(episode(downloadStatus = DownloadStatus.PAUSED)).downloadStatus,
        )
    }

    @Test
    fun `toMediaMetadata and writeExtras emit MediaMetadata fields and MediaConstants keys`() {
        val partiallyPlayed =
            buildMetadata(
                episode(
                    title = "Ep Title",
                    podcastName = "Pod Name",
                    duration = 1_000,
                    progressInSeconds = 250,
                    downloadStatus = DownloadStatus.DOWNLOADED,
                ),
            )
        val mediaMetadata = partiallyPlayed.toMediaMetadata(extras = null)
        assertEquals("Ep Title", mediaMetadata.title)
        assertEquals("Ep Title", mediaMetadata.displayTitle)
        assertEquals("Pod Name • 12 min left", mediaMetadata.subtitle)
        assertEquals("Pod Name", mediaMetadata.artist)
        assertEquals(false, mediaMetadata.isBrowsable)
        assertEquals(true, mediaMetadata.isPlayable)
        assertEquals(MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE, mediaMetadata.mediaType)

        val partialExtras = mutableMapOf<String, Any>()
        partiallyPlayed.writeExtras(
            putInt = { key, value -> partialExtras[key] = value },
            putDouble = { key, value -> partialExtras[key] = value },
            putLong = { key, value -> partialExtras[key] = value },
        )
        assertEquals(
            mapOf<String, Any>(
                MediaConstants.EXTRAS_KEY_CONTENT_STYLE_SINGLE_ITEM to MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM,
                MediaConstants.EXTRAS_KEY_COMPLETION_STATUS to MediaConstants.EXTRAS_VALUE_COMPLETION_STATUS_PARTIALLY_PLAYED,
                MediaConstants.EXTRAS_KEY_COMPLETION_PERCENTAGE to 0.25,
                MediaConstants.EXTRAS_KEY_DOWNLOAD_STATUS to MediaConstants.EXTRAS_VALUE_STATUS_DOWNLOADED,
            ),
            partialExtras,
        )

        val notPlayedExtras = mutableMapOf<String, Any>()
        buildMetadata(episode(duration = 1_000, progressInSeconds = 0)).writeExtras(
            putInt = { key, value -> notPlayedExtras[key] = value },
            putDouble = { key, value -> notPlayedExtras[key] = value },
            putLong = { key, value -> notPlayedExtras[key] = value },
        )
        assertFalse(notPlayedExtras.containsKey(MediaConstants.EXTRAS_KEY_COMPLETION_PERCENTAGE))
    }

    private fun episode(
        title: String = "Episode",
        podcastId: Long = 1L,
        podcastName: String = "Podcast",
        duration: Int? = 300,
        progressInSeconds: Int = 0,
        completedAt: Instant? = null,
        downloadStatus: DownloadStatus = DownloadStatus.NOT_DOWNLOADED,
    ) = Episode(
        id = "ep-1",
        podcastId = podcastId,
        podcastName = podcastName,
        podcastAuthor = "Author",
        podcastImageUrl = "https://example.com/art.png",
        podcastLink = "https://example.com",
        podcastUrl = "https://example.com/feed.xml",
        title = title,
        description = "",
        link = "https://example.com/ep-1",
        enclosureUrl = "https://example.com/ep-1.mp3",
        datePublished = 0L,
        duration = duration,
        explicit = false,
        episode = 1,
        season = 1,
        progressInSeconds = progressInSeconds,
        downloadStatus = downloadStatus,
        downloadProgress = 0.0,
        downloadBlocked = false,
        downloadedAt = null,
        queuePosition = Episode.NOT_IN_QUEUE,
        completedAt = completedAt,
        isFavorite = false,
        needsDownload = false,
    )
}
