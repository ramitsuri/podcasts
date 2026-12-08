package com.ramitsuri.podcasts.android.media

import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaConstants
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.SessionError
import com.ramitsuri.podcasts.android.R
import com.ramitsuri.podcasts.model.DownloadStatus
import com.ramitsuri.podcasts.model.Episode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class MediaLibraryBrowseHandlerTest {
    @Test
    fun `getLibraryRoot returns root browsable item with list-style defaults`() =
        runTest {
            val handler = createHandler()

            val result = assertIs<BrowseItemResult.Item>(handler.getLibraryRoot(params = null))

            assertEquals(BrowseIds.ROOT, result.item.mediaId)
            assertEquals(true, result.item.mediaMetadata.isBrowsable)
            assertEquals(false, result.item.mediaMetadata.isPlayable)
            assertEquals("Podcasts", result.item.mediaMetadata.title)
            val styleDefaults = assertNotNull(result.rootStyleDefaults)
            assertEquals(MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM, styleDefaults.playableStyle)
            assertEquals(MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM, styleDefaults.browsableStyle)
        }

    @Test
    fun `getChildren on root exposes Queue tab with monochrome queue icon`() =
        runTest {
            val adapter = RecordingBrowseMediaAdapter()
            val handler = createHandler(adapter = adapter)

            val result =
                assertIs<BrowseChildrenResult.Items>(
                    handler.getChildren(
                        parentId = BrowseIds.ROOT,
                        page = 0,
                        pageSize = 10,
                        params = null,
                    ),
                )

            assertEquals(1, result.items.size)
            val queueTab = result.items.first()
            assertEquals(BrowseIds.TAB_QUEUE, queueTab.mediaId)
            assertEquals("Queue", queueTab.mediaMetadata.title)
            assertEquals(true, queueTab.mediaMetadata.isBrowsable)
            assertEquals(false, queueTab.mediaMetadata.isPlayable)
            val iconResId = assertNotNull(adapter.iconResIdsByMediaId[BrowseIds.TAB_QUEUE])
            assertEquals(R.drawable.ic_auto_tab_queue, iconResId)
            assertEquals(
                "android.resource://com.ramitsuri.podcasts.android.debug/$iconResId",
                AndroidBrowseMediaAdapter.resourceArtworkUriString(
                    packageName = "com.ramitsuri.podcasts.android.debug",
                    resId = iconResId,
                ),
            )
        }

    @Test
    fun `getChildren on queue returns playable episodes in repository order with raw episode ids`() =
        runTest {
            val ep1 = episode(id = "ep-1", title = "First", queuePosition = 0)
            val ep2 = episode(id = "ep-2", title = "Second", queuePosition = 1)
            val handler = createHandler(queue = listOf(ep1, ep2))

            val result =
                assertIs<BrowseChildrenResult.Items>(
                    handler.getChildren(
                        parentId = BrowseIds.TAB_QUEUE,
                        page = 0,
                        pageSize = Int.MAX_VALUE,
                        params = null,
                    ),
                )

            assertEquals(listOf("ep-1", "ep-2"), result.items.map { it.mediaId })
            result.items.forEach { item ->
                assertEquals(false, item.mediaMetadata.isBrowsable)
                assertEquals(true, item.mediaMetadata.isPlayable)
            }
        }

    @Test
    fun `getItem resolves browsable containers and playable episodes and rejects missing ids`() =
        runTest {
            val ep1 = episode(id = "ep-1", title = "Episode One")
            val handler = createHandler(episodesById = mapOf("ep-1" to ep1))

            val rootResult = assertIs<BrowseItemResult.Item>(handler.getItem(BrowseIds.ROOT))
            assertEquals(BrowseIds.ROOT, rootResult.item.mediaId)
            assertEquals(true, rootResult.item.mediaMetadata.isBrowsable)
            assertEquals(false, rootResult.item.mediaMetadata.isPlayable)

            val queueResult = assertIs<BrowseItemResult.Item>(handler.getItem(BrowseIds.TAB_QUEUE))
            assertEquals(BrowseIds.TAB_QUEUE, queueResult.item.mediaId)
            assertEquals(true, queueResult.item.mediaMetadata.isBrowsable)
            assertEquals(false, queueResult.item.mediaMetadata.isPlayable)

            val episodeResult = assertIs<BrowseItemResult.Item>(handler.getItem("ep-1"))
            assertEquals("ep-1", episodeResult.item.mediaId)
            assertEquals(false, episodeResult.item.mediaMetadata.isBrowsable)
            assertEquals(true, episodeResult.item.mediaMetadata.isPlayable)

            val missingResult = assertIs<BrowseItemResult.Error>(handler.getItem("missing-id"))
            assertEquals(SessionError.ERROR_BAD_VALUE, missingResult.errorCode)

            val blankResult = assertIs<BrowseItemResult.Error>(handler.getItem(""))
            assertEquals(SessionError.ERROR_BAD_VALUE, blankResult.errorCode)
        }

    @Test
    fun `getChildren returns ERROR_BAD_VALUE for invalid parentId or pagination arguments`() =
        runTest {
            val handler = createHandler(queue = listOf(episode(id = "ep-1")))

            assertEquals(
                SessionError.ERROR_BAD_VALUE,
                assertIs<BrowseChildrenResult.Error>(
                    handler.getChildren(parentId = "unknown", page = 0, pageSize = 10, params = null),
                ).errorCode,
            )
            assertEquals(
                SessionError.ERROR_BAD_VALUE,
                assertIs<BrowseChildrenResult.Error>(
                    handler.getChildren(parentId = BrowseIds.TAB_QUEUE, page = -1, pageSize = 10, params = null),
                ).errorCode,
            )
            assertEquals(
                SessionError.ERROR_BAD_VALUE,
                assertIs<BrowseChildrenResult.Error>(
                    handler.getChildren(parentId = BrowseIds.TAB_QUEUE, page = 0, pageSize = 0, params = null),
                ).errorCode,
            )
            assertEquals(
                SessionError.ERROR_BAD_VALUE,
                assertIs<BrowseChildrenResult.Error>(
                    handler.getChildren(parentId = BrowseIds.TAB_QUEUE, page = 0, pageSize = -5, params = null),
                ).errorCode,
            )
        }

    @Test
    fun `getChildren paginates safely without overflow and returns empty ImmutableList when out of range`() =
        runTest {
            val episodes = (1..5).map { idx -> episode(id = "ep-$idx", queuePosition = idx - 1) }
            val handler = createHandler(queue = episodes)

            val page0 =
                assertIs<BrowseChildrenResult.Items>(
                    handler.getChildren(BrowseIds.TAB_QUEUE, page = 0, pageSize = 2, params = null),
                )
            assertEquals(listOf("ep-1", "ep-2"), page0.items.map { it.mediaId })

            val page2 =
                assertIs<BrowseChildrenResult.Items>(
                    handler.getChildren(BrowseIds.TAB_QUEUE, page = 2, pageSize = 2, params = null),
                )
            assertEquals(listOf("ep-5"), page2.items.map { it.mediaId })

            val outOfRange =
                assertIs<BrowseChildrenResult.Items>(
                    handler.getChildren(BrowseIds.TAB_QUEUE, page = 3, pageSize = 2, params = null),
                )
            assertTrue(outOfRange.items.isEmpty())

            val overflowPage =
                assertIs<BrowseChildrenResult.Items>(
                    handler.getChildren(BrowseIds.TAB_QUEUE, page = Int.MAX_VALUE, pageSize = 10, params = null),
                )
            assertTrue(overflowPage.items.isEmpty())

            val unpaginated =
                assertIs<BrowseChildrenResult.Items>(
                    handler.getChildren(BrowseIds.TAB_QUEUE, page = 0, pageSize = Int.MAX_VALUE, params = null),
                )
            assertEquals(listOf("ep-1", "ep-2", "ep-3", "ep-4", "ep-5"), unpaginated.items.map { it.mediaId })

            val page1Unpaginated =
                assertIs<BrowseChildrenResult.Items>(
                    handler.getChildren(BrowseIds.TAB_QUEUE, page = 1, pageSize = Int.MAX_VALUE, params = null),
                )
            assertTrue(page1Unpaginated.items.isEmpty())
        }

    private fun createHandler(
        queue: List<Episode> = emptyList(),
        episodesById: Map<String, Episode> = queue.associateBy { it.id },
        adapter: BrowseMediaAdapter = RecordingBrowseMediaAdapter(),
    ): MediaLibraryBrowseHandler {
        val dataSource =
            object : BrowseDataSource {
                override suspend fun getQueue(): List<Episode> = queue

                override suspend fun getEpisode(id: String): Episode? = episodesById[id]
            }
        return MediaLibraryBrowseHandler(
            dataSource = dataSource,
            mediaAdapter = adapter,
            rootTitle = "Podcasts",
            queueTabTitle = "Queue",
        )
    }

    private class RecordingBrowseMediaAdapter : BrowseMediaAdapter {
        val iconResIdsByMediaId = mutableMapOf<String, Int?>()

        override fun buildRootParams(
            requestedParams: LibraryParams?,
            styleDefaults: RootStyleDefaults,
        ): LibraryParams? = requestedParams

        override fun buildBrowsableItem(
            mediaId: String,
            title: String,
            iconResId: Int?,
        ): MediaItem {
            iconResIdsByMediaId[mediaId] = iconResId
            return MediaItem.Builder()
                .setMediaId(mediaId)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(title)
                        .setIsBrowsable(true)
                        .setIsPlayable(false)
                        .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                        .build(),
                )
                .build()
        }

        override fun buildPlayableEpisodeItem(episode: Episode): MediaItem =
            MediaItem.Builder()
                .setMediaId(episode.id)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(episode.title)
                        .setArtist(episode.podcastName)
                        .setIsBrowsable(false)
                        .setIsPlayable(true)
                        .setMediaType(MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE)
                        .build(),
                )
                .build()
    }

    private fun episode(
        id: String,
        title: String = "Episode $id",
        queuePosition: Int = 0,
    ) = Episode(
        id = id,
        podcastId = 1L,
        podcastName = "Podcast",
        podcastAuthor = "Author",
        podcastImageUrl = "https://example.com/art.png",
        podcastLink = "https://example.com",
        podcastUrl = "https://example.com/feed.xml",
        title = title,
        description = "",
        link = "https://example.com/$id",
        enclosureUrl = "https://example.com/$id.mp3",
        datePublished = 0L,
        duration = 300,
        explicit = false,
        episode = 1,
        season = 1,
        progressInSeconds = 0,
        downloadStatus = DownloadStatus.NOT_DOWNLOADED,
        downloadProgress = 0.0,
        downloadBlocked = false,
        downloadedAt = null,
        queuePosition = queuePosition,
        completedAt = null,
        isFavorite = false,
        needsDownload = false,
    )
}
