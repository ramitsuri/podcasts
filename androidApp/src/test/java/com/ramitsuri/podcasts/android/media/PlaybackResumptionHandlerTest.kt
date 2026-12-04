package com.ramitsuri.podcasts.android.media

import androidx.media3.common.MediaItem
import com.ramitsuri.podcasts.model.DownloadStatus
import com.ramitsuri.podcasts.model.Episode
import com.ramitsuri.podcasts.player.PlaybackResumption
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class PlaybackResumptionHandlerTest {
    @Test
    fun `returns single item at index 0 with startPositionMs and updates active episode`() =
        runTest {
            val episode = episode(id = "ep-1", progressInSeconds = 95)
            var resolvedEpisode: Episode? = null
            val handler =
                PlaybackResumptionHandler(
                    prepareResumption = {
                        PlaybackResumption(
                            episode = episode,
                            startPositionMs = 95_000L,
                        )
                    },
                    onEpisodeResolved = { resolvedEpisode = it },
                    buildMediaItem = { ep -> MediaItem.Builder().setMediaId(ep.id).build() },
                )

            val result = handler.onPlaybackResumption()

            assertEquals(1, result.mediaItems.size)
            assertEquals("ep-1", result.mediaItems.first().mediaId)
            assertEquals(0, result.startIndex)
            assertEquals(95_000L, result.startPositionMs)
            assertEquals(episode, resolvedEpisode)
        }

    @Test
    fun `throws UnsupportedOperationException when no active episode exists`() =
        runTest {
            var resolvedEpisode: Episode? = null
            val handler =
                PlaybackResumptionHandler(
                    prepareResumption = { null },
                    onEpisodeResolved = { resolvedEpisode = it },
                    buildMediaItem = { ep -> MediaItem.Builder().setMediaId(ep.id).build() },
                )

            assertFailsWith<UnsupportedOperationException> {
                handler.onPlaybackResumption()
            }
            assertNull(resolvedEpisode)
        }

    private fun episode(
        id: String,
        progressInSeconds: Int = 0,
    ) = Episode(
        id = id,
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
        duration = 300,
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
