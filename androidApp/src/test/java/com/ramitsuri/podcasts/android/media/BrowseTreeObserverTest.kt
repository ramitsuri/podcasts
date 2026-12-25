package com.ramitsuri.podcasts.android.media

import com.ramitsuri.podcasts.model.DownloadStatus
import com.ramitsuri.podcasts.model.Episode
import com.ramitsuri.podcasts.model.EpisodeSortOrder
import com.ramitsuri.podcasts.model.Podcast
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class BrowseTreeObserverTest {
    @Test
    fun `queue observer suppresses initial emission and progress ticks and notifies on structural changes`() =
        runTest {
            val ep1 = episode(id = "ep-1", queuePosition = 0, progressInSeconds = 0)
            val ep2 =
                episode(
                    id = "ep-2",
                    queuePosition = 1,
                    downloadStatus = DownloadStatus.DOWNLOADING,
                    downloadProgress = 0.2,
                )
            val source = FakeBrowseTreeFlowSource(initialQueue = listOf(ep1, ep2))
            val notifications = mutableListOf<Pair<String, Int>>()
            val observer = createObserver(source, notifications)

            observer.start()
            runCurrent()
            assertTrue(notifications.isEmpty())

            // 5-second play progress, download progress, and duration sync should be ignored
            source.queue.value =
                listOf(
                    ep1.copy(progressInSeconds = 5, duration = 305),
                    ep2.copy(downloadProgress = 0.5),
                )
            runCurrent()
            assertTrue(notifications.isEmpty())

            // Download status change notifies
            val ep2Downloaded = ep2.copy(downloadStatus = DownloadStatus.DOWNLOADED, downloadProgress = 1.0)
            source.queue.value = listOf(ep1.copy(progressInSeconds = 5, duration = 305), ep2Downloaded)
            runCurrent()

            // Reorder notifies
            source.queue.value = listOf(ep2Downloaded.copy(queuePosition = 0), ep1.copy(queuePosition = 1))
            runCurrent()

            // Completion / removal notifies with updated count
            source.queue.value = listOf(ep2Downloaded.copy(queuePosition = 0))
            runCurrent()

            assertEquals(
                listOf(
                    BrowseIds.TAB_QUEUE to 2,
                    BrowseIds.TAB_QUEUE to 2,
                    BrowseIds.TAB_QUEUE to 1,
                ),
                notifications,
            )
        }

    @Test
    fun `home observer suppresses progress ticks and non-structural podcast changes and notifies on episode or subscription changes`() =
        runTest {
            val p1 = podcast(id = 1L, title = "Podcast 1", newEpisodesSince = null)
            val p2 = podcast(id = 2L, title = "Podcast 2", newEpisodesSince = null)
            val ep1 = episode(id = "h-1", podcastId = 1L, progressInSeconds = 0)
            val ep2 = episode(id = "h-2", podcastId = 1L)
            val ep3 = episode(id = "h-3", podcastId = 2L)
            val source = FakeBrowseTreeFlowSource(initialSubscribedPodcasts = listOf(p1))
            source.homeEpisodesByPodcastIds[listOf(1L)] = MutableStateFlow(listOf(ep1))
            source.homeEpisodesByPodcastIds[listOf(1L, 2L)] = MutableStateFlow(listOf(ep1, ep2, ep3))
            val notifications = mutableListOf<Pair<String, Int>>()
            val observer = createObserver(source, notifications)

            observer.start()
            runCurrent()
            assertTrue(notifications.isEmpty())

            // 5s progress tick and non-structural podcast flag update are ignored
            source.homeEpisodesByPodcastIds.getValue(listOf(1L)).value =
                listOf(ep1.copy(progressInSeconds = 10, downloadProgress = 0.4))
            source.subscribedPodcasts.value = listOf(p1.copy(newEpisodesSince = 100L))
            runCurrent()
            assertTrue(notifications.isEmpty())

            // New episode appears in Home
            source.homeEpisodesByPodcastIds.getValue(listOf(1L)).value = listOf(ep1, ep2)
            runCurrent()

            // Newly subscribed podcast adds episodes to Home (even if unsorted in DB list)
            source.subscribedPodcasts.value = listOf(p2, p1)
            runCurrent()

            // Unsubscribing all podcasts clears Home
            source.subscribedPodcasts.value = emptyList()
            runCurrent()

            assertEquals(
                listOf(
                    BrowseIds.TAB_HOME to 2,
                    BrowseIds.TAB_HOME to 3,
                    BrowseIds.TAB_HOME to 0,
                ),
                notifications.filter { it.first == BrowseIds.TAB_HOME },
            )
            assertEquals(
                listOf(
                    BrowseIds.TAB_SUBSCRIPTIONS to 2,
                    BrowseIds.TAB_SUBSCRIPTIONS to 0,
                ),
                notifications.filter { it.first == BrowseIds.TAB_SUBSCRIPTIONS },
            )
            assertTrue(
                notifications.none {
                    it.first != BrowseIds.TAB_HOME && it.first != BrowseIds.TAB_SUBSCRIPTIONS
                },
            )
        }

    @Test
    fun `subscriptions observer ignores non-structural podcast changes and notifies on subscription or title changes`() =
        runTest {
            val p1 = podcast(id = 1L, title = "Zebra")
            val p2 = podcast(id = 2L, title = "alpha")
            val p3 = podcast(id = 3L, title = "aardvark")
            val source = FakeBrowseTreeFlowSource(initialSubscribedPodcasts = listOf(p1, p2))
            val notifications = mutableListOf<Pair<String, Int>>()
            val observer = createObserver(source, notifications)

            observer.start()
            runCurrent()
            assertTrue(notifications.isEmpty())

            // Order in DB list or non-structural flags shouldn't trigger TAB_SUBSCRIPTIONS reload
            source.subscribedPodcasts.value =
                listOf(
                    p2.copy(
                        newEpisodesSince = 100L,
                        showCompletedEpisodes = true,
                        episodeSortOrder = EpisodeSortOrder.DATE_PUBLISHED_ASC,
                    ),
                    p1.copy(autoDownloadEpisodes = true),
                )
            runCurrent()
            assertTrue(notifications.isEmpty())

            // Title change notifies
            source.subscribedPodcasts.value = listOf(p1, p2.copy(title = "Beta"))
            runCurrent()

            // Adding subscription notifies
            source.subscribedPodcasts.value = listOf(p1, p2.copy(title = "Beta"), p3)
            runCurrent()

            // Removing subscription notifies
            source.subscribedPodcasts.value = listOf(p2.copy(title = "Beta"), p3)
            runCurrent()

            assertEquals(
                listOf(
                    BrowseIds.TAB_SUBSCRIPTIONS to 2,
                    BrowseIds.TAB_SUBSCRIPTIONS to 3,
                    BrowseIds.TAB_SUBSCRIPTIONS to 2,
                ),
                notifications,
            )
        }

    @Test
    fun `downloads observer suppresses progress ticks and notifies on structural download changes`() =
        runTest {
            val ep1 = episode(id = "dl-1", downloadStatus = DownloadStatus.DOWNLOADED, progressInSeconds = 0)
            val ep2 = episode(id = "dl-2", downloadStatus = DownloadStatus.DOWNLOADED)
            val source = FakeBrowseTreeFlowSource(initialDownloadedUncompleted = listOf(ep1))
            val notifications = mutableListOf<Pair<String, Int>>()
            val observer = createObserver(source, notifications)

            observer.start()
            runCurrent()
            assertTrue(notifications.isEmpty())

            // 5s progress tick suppressed
            source.downloadedUncompleted.value = listOf(ep1.copy(progressInSeconds = 15))
            runCurrent()
            assertTrue(notifications.isEmpty())

            // New download added and older download removed
            source.downloadedUncompleted.value = listOf(ep2, ep1.copy(progressInSeconds = 15))
            runCurrent()
            source.downloadedUncompleted.value = listOf(ep2)
            runCurrent()

            assertEquals(
                listOf(
                    BrowseIds.TAB_DOWNLOADS to 2,
                    BrowseIds.TAB_DOWNLOADS to 1,
                ),
                notifications,
            )
        }

    @Test
    fun `subscribed podcast observer drops initial snapshot suppresses progress ticks and notifies on structural or preference changes`() =
        runTest {
            val ep1 = episode(id = "p42-1", podcastId = 42L, progressInSeconds = 0)
            val ep2 = episode(id = "p42-2", podcastId = 42L)
            val ep3Completed =
                episode(
                    id = "p42-3",
                    podcastId = 42L,
                    completedAt = Instant.fromEpochSeconds(500),
                )
            val basePodcast =
                podcast(
                    id = 42L,
                    subscribed = true,
                    showCompletedEpisodes = false,
                    episodeSortOrder = EpisodeSortOrder.DATE_PUBLISHED_DESC,
                )
            val source = FakeBrowseTreeFlowSource()
            source.podcastsById[42L] = MutableStateFlow(basePodcast)
            source.podcastEpisodes[PodcastEpisodesKey(42L, EpisodeSortOrder.DATE_PUBLISHED_DESC, false)] =
                MutableStateFlow(listOf(ep1))
            source.podcastEpisodes[PodcastEpisodesKey(42L, EpisodeSortOrder.DATE_PUBLISHED_ASC, false)] =
                MutableStateFlow(listOf(ep2, ep1))
            source.podcastEpisodes[PodcastEpisodesKey(42L, EpisodeSortOrder.DATE_PUBLISHED_ASC, true)] =
                MutableStateFlow(listOf(ep2, ep1, ep3Completed))

            val notifications = mutableListOf<Pair<String, Int>>()
            val observer = createObserver(source, notifications)

            observer.syncPodcastObserver("podcast:42", hasSubscribers = true)
            runCurrent()
            assertTrue(notifications.isEmpty())

            // Progress ticks and non-structural podcast flags are suppressed
            source.podcastEpisodes.getValue(
                PodcastEpisodesKey(42L, EpisodeSortOrder.DATE_PUBLISHED_DESC, false),
            ).value = listOf(ep1.copy(progressInSeconds = 10, downloadProgress = 0.7))
            source.podcastsById.getValue(42L).value = basePodcast.copy(newEpisodesSince = 100L)
            runCurrent()
            assertTrue(notifications.isEmpty())

            // Sort order change notifies
            val ascPodcast = basePodcast.copy(episodeSortOrder = EpisodeSortOrder.DATE_PUBLISHED_ASC)
            source.podcastsById.getValue(42L).value = ascPodcast
            runCurrent()

            // Show completed episodes change notifies
            val ascShowCompletedPodcast = ascPodcast.copy(showCompletedEpisodes = true)
            source.podcastsById.getValue(42L).value = ascShowCompletedPodcast
            runCurrent()

            // Structural episode change (download status) notifies
            source.podcastEpisodes.getValue(
                PodcastEpisodesKey(42L, EpisodeSortOrder.DATE_PUBLISHED_ASC, true),
            ).value = listOf(ep2.copy(downloadStatus = DownloadStatus.DOWNLOADED), ep1, ep3Completed)
            runCurrent()

            // Unsubscribing podcast notifies with 0 items
            source.podcastsById.getValue(42L).value = ascShowCompletedPodcast.copy(subscribed = false)
            runCurrent()

            assertEquals(
                listOf(
                    "podcast:42" to 2,
                    "podcast:42" to 3,
                    "podcast:42" to 3,
                    "podcast:42" to 0,
                ),
                notifications,
            )
        }

    @Test
    fun `podcast observer cleans up only when last controller unsubscribes or disconnects`() =
        runTest {
            val ep1 = episode(id = "p42-1", podcastId = 42L)
            val ep2 = episode(id = "p42-2", podcastId = 42L)
            val ep99 = episode(id = "p99-1", podcastId = 99L)
            val p42 = podcast(id = 42L)
            val p99 = podcast(id = 99L)
            val source = FakeBrowseTreeFlowSource()
            source.podcastsById[42L] = MutableStateFlow(p42)
            source.podcastsById[99L] = MutableStateFlow(p99)
            val p42Key = PodcastEpisodesKey(42L, EpisodeSortOrder.DATE_PUBLISHED_DESC, false)
            val p99Key = PodcastEpisodesKey(99L, EpisodeSortOrder.DATE_PUBLISHED_DESC, false)
            source.podcastEpisodes[p42Key] = MutableStateFlow(listOf(ep1))
            source.podcastEpisodes[p99Key] = MutableStateFlow(emptyList())

            val notifications = mutableListOf<Pair<String, Int>>()
            val observer = createObserver(source, notifications)

            // Non-podcast ids are ignored
            observer.syncPodcastObserver(BrowseIds.TAB_QUEUE, hasSubscribers = true)
            observer.syncPodcastObserver(BrowseIds.ROOT, hasSubscribers = true)
            observer.syncPodcastObserver("podcast:not-a-number", hasSubscribers = true)

            // First controller subscribes, then second controller subscribes to same podcast:42
            observer.syncPodcastObserver("podcast:42", hasSubscribers = true)
            runCurrent()
            observer.syncPodcastObserver("podcast:42", hasSubscribers = true)
            runCurrent()
            assertTrue(notifications.isEmpty())

            // One controller unsubscribes while another remains subscribed -> observer stays active
            observer.syncPodcastObserver("podcast:42", hasSubscribers = true)
            val p42Episodes = source.podcastEpisodes.getValue(p42Key)
            p42Episodes.value = listOf(ep1, ep2)
            runCurrent()
            assertEquals(listOf("podcast:42" to 2), notifications)

            // Last controller unsubscribes -> observer cancelled, further updates ignored
            observer.syncPodcastObserver("podcast:42", hasSubscribers = false)
            p42Episodes.value = listOf(ep1)
            runCurrent()
            assertEquals(listOf("podcast:42" to 2), notifications)

            // Re-subscribe podcast:42 and podcast:99, then disconnect removes only podcast:42
            observer.syncPodcastObserver("podcast:42", hasSubscribers = true)
            observer.syncPodcastObserver("podcast:99", hasSubscribers = true)
            runCurrent()

            observer.onControllersChanged { parentId -> parentId == "podcast:99" }
            p42Episodes.value = listOf(ep1, ep2)
            val p99Episodes = source.podcastEpisodes.getValue(p99Key)
            p99Episodes.value = listOf(ep99)
            runCurrent()
            assertEquals(listOf("podcast:42" to 2, "podcast:99" to 1), notifications)

            // stop() cancels remaining observers
            observer.stop()
            p99Episodes.value = emptyList()
            runCurrent()
            assertEquals(listOf("podcast:42" to 2, "podcast:99" to 1), notifications)
        }

    private fun TestScope.createObserver(
        source: FakeBrowseTreeFlowSource,
        notifications: MutableList<Pair<String, Int>>,
    ): BrowseTreeObserver =
        BrowseTreeObserver(
            flowSource = source,
            scope = backgroundScope,
            notifyChildrenChanged = { parentId, itemCount ->
                notifications.add(parentId to itemCount)
            },
        )

    private data class PodcastEpisodesKey(
        val podcastId: Long,
        val sortOrder: EpisodeSortOrder,
        val showCompleted: Boolean,
    )

    private class FakeBrowseTreeFlowSource(
        initialQueue: List<Episode> = emptyList(),
        initialSubscribedPodcasts: List<Podcast> = emptyList(),
        initialDownloadedUncompleted: List<Episode> = emptyList(),
    ) : BrowseTreeFlowSource {
        val queue = MutableStateFlow(initialQueue)
        val subscribedPodcasts = MutableStateFlow(initialSubscribedPodcasts)
        val homeEpisodesByPodcastIds = mutableMapOf<List<Long>, MutableStateFlow<List<Episode>>>()
        val downloadedUncompleted = MutableStateFlow(initialDownloadedUncompleted)
        val podcastsById = mutableMapOf<Long, MutableStateFlow<Podcast?>>()
        val podcastEpisodes = mutableMapOf<PodcastEpisodesKey, MutableStateFlow<List<Episode>>>()

        override fun queueFlow(): Flow<List<Episode>> = queue

        override fun subscribedPodcastsFlow(): Flow<List<Podcast>> = subscribedPodcasts

        override fun homeEpisodesFlow(podcastIds: List<Long>): Flow<List<Episode>> =
            homeEpisodesByPodcastIds.getOrPut(podcastIds) { MutableStateFlow(emptyList()) }

        override fun downloadedUncompletedFlow(): Flow<List<Episode>> = downloadedUncompleted

        override fun podcastFlow(podcastId: Long): Flow<Podcast?> =
            podcastsById.getOrPut(podcastId) { MutableStateFlow(null) }

        override fun podcastEpisodesFlow(
            podcastId: Long,
            sortOrder: EpisodeSortOrder,
            showCompleted: Boolean,
        ): Flow<List<Episode>> =
            podcastEpisodes.getOrPut(PodcastEpisodesKey(podcastId, sortOrder, showCompleted)) {
                MutableStateFlow(emptyList())
            }
    }

    private fun episode(
        id: String,
        podcastId: Long = 1L,
        queuePosition: Int = Episode.NOT_IN_QUEUE,
        progressInSeconds: Int = 0,
        duration: Int? = 300,
        downloadStatus: DownloadStatus = DownloadStatus.NOT_DOWNLOADED,
        downloadProgress: Double = 0.0,
        completedAt: Instant? = null,
    ) = Episode(
        id = id,
        podcastId = podcastId,
        podcastName = "Podcast $podcastId",
        podcastAuthor = "Author",
        podcastImageUrl = "https://example.com/art.png",
        podcastLink = "https://example.com",
        podcastUrl = "https://example.com/feed.xml",
        title = "Episode $id",
        description = "",
        link = "https://example.com/$id",
        enclosureUrl = "https://example.com/$id.mp3",
        datePublished = 0L,
        duration = duration,
        explicit = false,
        episode = 1,
        season = 1,
        progressInSeconds = progressInSeconds,
        downloadStatus = downloadStatus,
        downloadProgress = downloadProgress,
        downloadBlocked = false,
        downloadedAt = null,
        queuePosition = queuePosition,
        completedAt = completedAt,
        isFavorite = false,
        needsDownload = false,
    )

    private fun podcast(
        id: Long,
        title: String = "Podcast $id",
        subscribed: Boolean = true,
        newEpisodesSince: Long? = null,
        autoDownloadEpisodes: Boolean = false,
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
        autoDownloadEpisodes = autoDownloadEpisodes,
        newEpisodeNotifications = false,
        subscribedDate = null,
        newEpisodesSince = newEpisodesSince,
        autoAddToQueue = false,
        showCompletedEpisodes = showCompletedEpisodes,
        episodeSortOrder = episodeSortOrder,
    )
}
