package com.ramitsuri.podcasts.android.media

import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaConstants
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.SessionError
import com.ramitsuri.podcasts.android.R
import com.ramitsuri.podcasts.model.DownloadStatus
import com.ramitsuri.podcasts.model.Episode
import com.ramitsuri.podcasts.model.EpisodeSortOrder
import com.ramitsuri.podcasts.model.Podcast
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
    fun `getChildren on root exposes Queue, Home, Subscriptions, and Downloads tabs with icons and grid style`() =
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

            assertEquals(
                listOf(
                    BrowseIds.TAB_QUEUE,
                    BrowseIds.TAB_HOME,
                    BrowseIds.TAB_SUBSCRIPTIONS,
                    BrowseIds.TAB_DOWNLOADS,
                ),
                result.items.map { it.mediaId },
            )
            assertEquals(
                listOf("Queue", "Home", "Subscriptions", "Downloads"),
                result.items.map { it.mediaMetadata.title },
            )
            result.items.forEach { tab ->
                assertEquals(true, tab.mediaMetadata.isBrowsable)
                assertEquals(false, tab.mediaMetadata.isPlayable)
            }
            assertEquals(R.drawable.ic_auto_tab_queue, adapter.iconResIdsByMediaId[BrowseIds.TAB_QUEUE])
            assertEquals(R.drawable.ic_auto_tab_home, adapter.iconResIdsByMediaId[BrowseIds.TAB_HOME])
            assertEquals(
                R.drawable.ic_auto_tab_subscriptions,
                adapter.iconResIdsByMediaId[BrowseIds.TAB_SUBSCRIPTIONS],
            )
            assertEquals(R.drawable.ic_auto_tab_downloads, adapter.iconResIdsByMediaId[BrowseIds.TAB_DOWNLOADS])
            assertEquals(
                MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM,
                adapter.browsableStylesByMediaId[BrowseIds.TAB_SUBSCRIPTIONS],
            )
            val queueIconResId = assertNotNull(adapter.iconResIdsByMediaId[BrowseIds.TAB_QUEUE])
            assertEquals(
                "android.resource://com.ramitsuri.podcasts.android.debug/$queueIconResId",
                AndroidBrowseMediaAdapter.resourceArtworkUriString(
                    packageName = "com.ramitsuri.podcasts.android.debug",
                    resId = queueIconResId,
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

    @Test
    fun `getChildren on home requests page 1 uncompleted episodes for subscribed podcasts only`() =
        runTest {
            val recordedQueries = mutableListOf<Triple<List<Long>, Long, Boolean>>()
            val subscribed1 = podcast(id = 10L, title = "Sub A", subscribed = true)
            val subscribed2 = podcast(id = 20L, title = "Sub B", subscribed = true)
            val homeEp1 = episode(id = "home-1", title = "Newest")
            val homeEp2 = episode(id = "home-2", title = "Older")

            val handler =
                createHandler(
                    subscribedPodcasts = listOf(subscribed1, subscribed2),
                    homeEpisodesProvider = { podcastIds, page, showCompleted ->
                        recordedQueries.add(Triple(podcastIds, page, showCompleted))
                        listOf(homeEp1, homeEp2)
                    },
                )

            val result =
                assertIs<BrowseChildrenResult.Items>(
                    handler.getChildren(BrowseIds.TAB_HOME, page = 0, pageSize = Int.MAX_VALUE, params = null),
                )

            assertEquals(listOf(Triple(listOf(10L, 20L), 1L, false)), recordedQueries)
            assertEquals(listOf("home-1", "home-2"), result.items.map { it.mediaId })
            result.items.forEach { item ->
                assertEquals(false, item.mediaMetadata.isBrowsable)
                assertEquals(true, item.mediaMetadata.isPlayable)
            }

            val homeItem = assertIs<BrowseItemResult.Item>(handler.getItem(BrowseIds.TAB_HOME))
            assertEquals(BrowseIds.TAB_HOME, homeItem.item.mediaId)
            assertEquals(true, homeItem.item.mediaMetadata.isBrowsable)
            assertEquals(false, homeItem.item.mediaMetadata.isPlayable)
        }

    @Test
    fun `getChildren on home returns empty list when no podcasts are subscribed`() =
        runTest {
            var queriedEpisodes = false
            val handler =
                createHandler(
                    subscribedPodcasts = emptyList(),
                    homeEpisodesProvider = { _, _, _ ->
                        queriedEpisodes = true
                        emptyList()
                    },
                )

            val result =
                assertIs<BrowseChildrenResult.Items>(
                    handler.getChildren(BrowseIds.TAB_HOME, page = 0, pageSize = 10, params = null),
                )

            assertTrue(result.items.isEmpty())
            assertEquals(false, queriedEpisodes)
        }

    @Test
    fun `getChildren on subscriptions sorts podcasts case-insensitively and exposes browsable podcast items`() =
        runTest {
            val adapter = RecordingBrowseMediaAdapter()
            val p1 = podcast(id = 1L, title = "zebra")
            val p2 = podcast(id = 2L, title = "Alpha")
            val p3 = podcast(id = 3L, title = "beta")
            val p4 = podcast(id = 4L, title = "aardvark")
            val handler =
                createHandler(
                    subscribedPodcasts = listOf(p1, p2, p3, p4),
                    adapter = adapter,
                )

            val result =
                assertIs<BrowseChildrenResult.Items>(
                    handler.getChildren(BrowseIds.TAB_SUBSCRIPTIONS, page = 0, pageSize = Int.MAX_VALUE, params = null),
                )

            assertEquals(
                listOf("podcast:4", "podcast:2", "podcast:3", "podcast:1"),
                result.items.map { it.mediaId },
            )
            assertEquals(
                listOf("aardvark", "Alpha", "beta", "zebra"),
                result.items.map { it.mediaMetadata.title },
            )
            result.items.forEach { item ->
                assertEquals(true, item.mediaMetadata.isBrowsable)
                assertEquals(false, item.mediaMetadata.isPlayable)
            }

            val subscriptionsItem = assertIs<BrowseItemResult.Item>(handler.getItem(BrowseIds.TAB_SUBSCRIPTIONS))
            assertEquals(BrowseIds.TAB_SUBSCRIPTIONS, subscriptionsItem.item.mediaId)
            assertEquals(true, subscriptionsItem.item.mediaMetadata.isBrowsable)
            assertEquals(false, subscriptionsItem.item.mediaMetadata.isPlayable)
            assertEquals(
                MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM,
                adapter.browsableStylesByMediaId[BrowseIds.TAB_SUBSCRIPTIONS],
            )
            assertEquals(
                "content://com.ramitsuri.podcasts.android.debug.albumart/podcast/4",
                AlbumArtContentProvider.artworkUriString(
                    packageName = "com.ramitsuri.podcasts.android.debug",
                    podcastId = p4.id,
                ),
            )
        }

    @Test
    fun `getChildren on podcast uses saved sort order and showCompleted setting and getItem resolves browsable podcast`() =
        runTest {
            val recordedQueries = mutableListOf<PodcastEpisodeQuery>()
            val ascShowCompletedPodcast =
                podcast(
                    id = 42L,
                    title = "Asc Podcast",
                    subscribed = true,
                    showCompletedEpisodes = true,
                    episodeSortOrder = EpisodeSortOrder.DATE_PUBLISHED_ASC,
                )
            val descHideCompletedPodcast =
                podcast(
                    id = 43L,
                    title = "Desc Podcast",
                    subscribed = true,
                    showCompletedEpisodes = false,
                    episodeSortOrder = EpisodeSortOrder.DATE_PUBLISHED_DESC,
                )
            val ep1 = episode(id = "p42-ep1", title = "Ep 1")
            val ep2 = episode(id = "p43-ep1", title = "Ep 2")

            val handler =
                createHandler(
                    podcastsById =
                        mapOf(
                            42L to ascShowCompletedPodcast,
                            43L to descHideCompletedPodcast,
                        ),
                    podcastEpisodesProvider = { podcastId, sortOrder, page, showCompleted ->
                        recordedQueries.add(PodcastEpisodeQuery(podcastId, sortOrder, page, showCompleted))
                        when (podcastId) {
                            42L -> listOf(ep1)
                            43L -> listOf(ep2)
                            else -> emptyList()
                        }
                    },
                )

            val result42 =
                assertIs<BrowseChildrenResult.Items>(
                    handler.getChildren("podcast:42", page = 0, pageSize = Int.MAX_VALUE, params = null),
                )
            assertEquals(listOf("p42-ep1"), result42.items.map { it.mediaId })

            val result43 =
                assertIs<BrowseChildrenResult.Items>(
                    handler.getChildren("podcast:43", page = 0, pageSize = Int.MAX_VALUE, params = null),
                )
            assertEquals(listOf("p43-ep1"), result43.items.map { it.mediaId })

            assertEquals(
                listOf(
                    PodcastEpisodeQuery(42L, EpisodeSortOrder.DATE_PUBLISHED_ASC, 1L, true),
                    PodcastEpisodeQuery(43L, EpisodeSortOrder.DATE_PUBLISHED_DESC, 1L, false),
                ),
                recordedQueries,
            )

            val podcastItem = assertIs<BrowseItemResult.Item>(handler.getItem("podcast:42"))
            assertEquals("podcast:42", podcastItem.item.mediaId)
            assertEquals("Asc Podcast", podcastItem.item.mediaMetadata.title)
            assertEquals(true, podcastItem.item.mediaMetadata.isBrowsable)
            assertEquals(false, podcastItem.item.mediaMetadata.isPlayable)
        }

    @Test
    fun `getItem and getChildren return ERROR_BAD_VALUE for missing, unsubscribed, or malformed podcast ids`() =
        runTest {
            val unsubscribed = podcast(id = 77L, title = "Unsubscribed", subscribed = false)
            val handler = createHandler(podcastsById = mapOf(77L to unsubscribed))

            listOf("podcast:999", "podcast:77", "podcast:not-a-number", "podcast:").forEach { invalidId ->
                assertEquals(
                    SessionError.ERROR_BAD_VALUE,
                    assertIs<BrowseItemResult.Error>(handler.getItem(invalidId)).errorCode,
                )
                assertEquals(
                    SessionError.ERROR_BAD_VALUE,
                    assertIs<BrowseChildrenResult.Error>(
                        handler.getChildren(invalidId, page = 0, pageSize = 10, params = null),
                    ).errorCode,
                )
            }
        }

    @Test
    fun `getItem resolves downloads tab as browsable and getChildren returns paginated downloaded episodes`() =
        runTest {
            val dl1 = episode(id = "dl-1", title = "Newest Download")
            val dl2 = episode(id = "dl-2", title = "Second Download")
            val dl3 = episode(id = "dl-3", title = "Oldest Download")
            val handler = createHandler(downloadedEpisodes = listOf(dl1, dl2, dl3))

            val downloadsItem = assertIs<BrowseItemResult.Item>(handler.getItem(BrowseIds.TAB_DOWNLOADS))
            assertEquals(BrowseIds.TAB_DOWNLOADS, downloadsItem.item.mediaId)
            assertEquals("Downloads", downloadsItem.item.mediaMetadata.title)
            assertEquals(true, downloadsItem.item.mediaMetadata.isBrowsable)
            assertEquals(false, downloadsItem.item.mediaMetadata.isPlayable)

            val page0 =
                assertIs<BrowseChildrenResult.Items>(
                    handler.getChildren(BrowseIds.TAB_DOWNLOADS, page = 0, pageSize = 2, params = null),
                )
            assertEquals(listOf("dl-1", "dl-2"), page0.items.map { it.mediaId })
            page0.items.forEach { item ->
                assertEquals(false, item.mediaMetadata.isBrowsable)
                assertEquals(true, item.mediaMetadata.isPlayable)
            }

            val page1 =
                assertIs<BrowseChildrenResult.Items>(
                    handler.getChildren(BrowseIds.TAB_DOWNLOADS, page = 1, pageSize = 2, params = null),
                )
            assertEquals(listOf("dl-3"), page1.items.map { it.mediaId })

            val page2 =
                assertIs<BrowseChildrenResult.Items>(
                    handler.getChildren(BrowseIds.TAB_DOWNLOADS, page = 2, pageSize = 2, params = null),
                )
            assertTrue(page2.items.isEmpty())
        }

    @Test
    fun `mixed lists and getItem pass inPodcastFolder false while podcast folder passes inPodcastFolder true`() =
        runTest {
            val adapter = RecordingBrowseMediaAdapter()
            val sub = podcast(id = 5L, title = "Podcast 5", subscribed = true)
            val epQueue = episode(id = "q-1")
            val epHome = episode(id = "h-1")
            val epDownload = episode(id = "d-1")
            val epFolder = episode(id = "f-1")
            val handler =
                createHandler(
                    queue = listOf(epQueue),
                    episodesById = mapOf("q-1" to epQueue),
                    subscribedPodcasts = listOf(sub),
                    homeEpisodesProvider = { _, _, _ -> listOf(epHome) },
                    downloadedEpisodes = listOf(epDownload),
                    podcastEpisodesProvider = { _, _, _, _ -> listOf(epFolder) },
                    adapter = adapter,
                )

            handler.getItem("q-1")
            assertEquals(false, adapter.inPodcastFolderByEpisodeId["q-1"])

            handler.getChildren(BrowseIds.TAB_QUEUE, page = 0, pageSize = 10, params = null)
            assertEquals(false, adapter.inPodcastFolderByEpisodeId["q-1"])

            handler.getChildren(BrowseIds.TAB_HOME, page = 0, pageSize = 10, params = null)
            assertEquals(false, adapter.inPodcastFolderByEpisodeId["h-1"])

            handler.getChildren(BrowseIds.TAB_DOWNLOADS, page = 0, pageSize = 10, params = null)
            assertEquals(false, adapter.inPodcastFolderByEpisodeId["d-1"])

            handler.getChildren("podcast:5", page = 0, pageSize = 10, params = null)
            assertEquals(true, adapter.inPodcastFolderByEpisodeId["f-1"])
        }

    private fun createHandler(
        queue: List<Episode> = emptyList(),
        episodesById: Map<String, Episode> = queue.associateBy { it.id },
        subscribedPodcasts: List<Podcast> = emptyList(),
        podcastsById: Map<Long, Podcast> = subscribedPodcasts.associateBy { it.id },
        homeEpisodesProvider: (List<Long>, Long, Boolean) -> List<Episode> = { _, _, _ -> emptyList() },
        podcastEpisodesProvider: (Long, EpisodeSortOrder, Long, Boolean) -> List<Episode> = { _, _, _, _ -> emptyList() },
        downloadedEpisodes: List<Episode> = emptyList(),
        adapter: BrowseMediaAdapter = RecordingBrowseMediaAdapter(),
    ): MediaLibraryBrowseHandler {
        val dataSource =
            object : BrowseDataSource {
                override suspend fun getQueue(): List<Episode> = queue

                override suspend fun getEpisode(id: String): Episode? = episodesById[id]

                override suspend fun getSubscribedPodcasts(): List<Podcast> = subscribedPodcasts

                override suspend fun getPodcast(id: Long): Podcast? = podcastsById[id]

                override suspend fun getEpisodesForPodcasts(
                    podcastIds: List<Long>,
                    page: Long,
                    showCompleted: Boolean,
                ): List<Episode> = homeEpisodesProvider(podcastIds, page, showCompleted)

                override suspend fun getEpisodesForPodcast(
                    podcastId: Long,
                    sortOrder: EpisodeSortOrder,
                    page: Long,
                    showCompleted: Boolean,
                ): List<Episode> = podcastEpisodesProvider(podcastId, sortOrder, page, showCompleted)

                override suspend fun getDownloadedUncompletedEpisodes(): List<Episode> = downloadedEpisodes
            }
        return MediaLibraryBrowseHandler(
            dataSource = dataSource,
            mediaAdapter = adapter,
            rootTitle = "Podcasts",
            queueTabTitle = "Queue",
            homeTabTitle = "Home",
            subscriptionsTabTitle = "Subscriptions",
            downloadsTabTitle = "Downloads",
        )
    }

    private class RecordingBrowseMediaAdapter : BrowseMediaAdapter {
        val iconResIdsByMediaId = mutableMapOf<String, Int?>()
        val browsableStylesByMediaId = mutableMapOf<String, Int?>()
        val inPodcastFolderByEpisodeId = mutableMapOf<String, Boolean>()

        override fun buildRootParams(
            requestedParams: LibraryParams?,
            styleDefaults: RootStyleDefaults,
        ): LibraryParams? = requestedParams

        override fun buildBrowsableItem(
            mediaId: String,
            title: String,
            iconResId: Int?,
            browsableContentStyle: Int?,
        ): MediaItem {
            iconResIdsByMediaId[mediaId] = iconResId
            browsableStylesByMediaId[mediaId] = browsableContentStyle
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

        override fun buildPodcastItem(podcast: Podcast): MediaItem =
            MediaItem.Builder()
                .setMediaId(BrowseIds.podcast(podcast.id))
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(podcast.title)
                        .setIsBrowsable(true)
                        .setIsPlayable(false)
                        .setMediaType(MediaMetadata.MEDIA_TYPE_PODCAST)
                        .build(),
                )
                .build()

        override fun buildPlayableEpisodeItem(
            episode: Episode,
            inPodcastFolder: Boolean,
        ): MediaItem {
            inPodcastFolderByEpisodeId[episode.id] = inPodcastFolder
            return MediaItem.Builder()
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

    private fun podcast(
        id: Long,
        title: String = "Podcast $id",
        subscribed: Boolean = true,
        showCompletedEpisodes: Boolean = false,
        episodeSortOrder: EpisodeSortOrder = EpisodeSortOrder.DATE_PUBLISHED_DESC,
    ) = Podcast(
        id = id,
        guid = "guid-$id",
        title = title,
        description = "",
        author = "Author",
        owner = "Owner",
        url = "https://example.com/$id/feed.xml",
        link = "https://example.com/$id",
        image = "https://example.com/$id/image.png",
        artwork = "https://example.com/$id/art.png",
        explicit = false,
        episodeCount = 10,
        categories = emptyList(),
        subscribed = subscribed,
        autoDownloadEpisodes = false,
        newEpisodeNotifications = false,
        subscribedDate = null,
        newEpisodesSince = null,
        autoAddToQueue = false,
        showCompletedEpisodes = showCompletedEpisodes,
        episodeSortOrder = episodeSortOrder,
    )

    private data class PodcastEpisodeQuery(
        val podcastId: Long,
        val sortOrder: EpisodeSortOrder,
        val page: Long,
        val showCompleted: Boolean,
    )
}
