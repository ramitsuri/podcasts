package com.ramitsuri.podcasts.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

class EpisodeTest {
    @Test
    fun remainingDurationClampsNegativeValuesToZeroAndPreservesNullDuration() {
        assertEquals(
            180.seconds,
            episode(duration = 300, progressInSeconds = 120).remainingDuration,
        )
        assertEquals(
            Duration.ZERO,
            episode(duration = 300, progressInSeconds = 400).remainingDuration,
        )
        assertEquals(
            Duration.ZERO,
            episode(duration = 300, progressInSeconds = Episode.PLAY_PROGRESS_MAX).remainingDuration,
        )
        assertEquals(
            Duration.ZERO,
            episode(duration = -1, progressInSeconds = Episode.PLAY_PROGRESS_MAX).remainingDuration,
        )
        assertNull(
            episode(duration = null, progressInSeconds = Episode.PLAY_PROGRESS_MAX).remainingDuration,
        )
    }

    private fun episode(
        duration: Int?,
        progressInSeconds: Int,
    ) = Episode(
        id = "ep-1",
        podcastId = 1L,
        podcastName = "Podcast",
        podcastAuthor = "Author",
        podcastImageUrl = "https://example.com/art.png",
        podcastLink = "https://example.com",
        podcastUrl = "https://example.com/feed.xml",
        title = "Episode",
        description = "",
        link = "https://example.com/ep",
        enclosureUrl = "https://example.com/ep.mp3",
        datePublished = 0L,
        duration = duration,
        explicit = false,
        episode = 1,
        season = 1,
        progressInSeconds = progressInSeconds,
        downloadStatus = DownloadStatus.NOT_DOWNLOADED,
        downloadProgress = 0.0,
        downloadBlocked = false,
        downloadedAt = null,
        queuePosition = Episode.NOT_IN_QUEUE,
        completedAt = null,
        isFavorite = false,
        needsDownload = false,
    )
}
