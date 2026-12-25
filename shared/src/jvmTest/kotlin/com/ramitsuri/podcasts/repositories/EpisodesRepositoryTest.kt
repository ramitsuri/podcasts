package com.ramitsuri.podcasts.repositories

import com.ramitsuri.podcasts.BaseTest
import com.ramitsuri.podcasts.database.dao.interfaces.EpisodesDao
import com.ramitsuri.podcasts.database.dao.interfaces.PodcastsDao
import com.ramitsuri.podcasts.model.DownloadStatus
import com.ramitsuri.podcasts.model.Episode
import com.ramitsuri.podcasts.model.EpisodeSortOrder
import com.ramitsuri.podcasts.model.Podcast
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.koin.test.get
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class EpisodesRepositoryTest : BaseTest() {
    @Test
    fun getPodcastsThatHaveEpisodes_returnsPodcastsForWhichEpisodesExist() =
        runBlocking {
            // Arrange
            insert(id = "P1-E1", podcastId = 1)
            insert(id = "P1-E2", podcastId = 1)
            insert(id = "P2-E1", podcastId = 2)
            insert(id = "P2-E2", podcastId = 2)

            // Act
            val result = get<EpisodesRepository>().getPodcastsThatHaveEpisodes(listOf(1, 3))

            // Assert
            assertEquals(listOf(1L), result)
        }

    @Test
    fun testSwapQueuePositions() =
        runBlocking {
            // Arrange
            insert(id = "1", queuePosition = 1)
            insert(id = "2", queuePosition = 2)
            insert(id = "3", queuePosition = 3)
            insert(id = "4", queuePosition = 4)
            insert(id = "5", queuePosition = 5)

            // Act
            // Assert
            assertQueueOrder("1", "2", "3", "4", "5")

            swapQueuePositions("1", "2")
            assertQueueOrder("2", "1", "3", "4", "5")

            swapQueuePositions("3", "4")
            assertQueueOrder("2", "1", "4", "3", "5")

            swapQueuePositions("1", "5")
            assertQueueOrder("2", "5", "4", "3", "1")

            swapQueuePositions("2", "1")
            assertQueueOrder("1", "5", "4", "3", "2")

            swapQueuePositions("1", "2")
            assertQueueOrder("2", "5", "4", "3", "1")

            swapQueuePositions("5", "4")
            assertQueueOrder("2", "4", "5", "3", "1")
        }

    @Test
    fun testSimultaneousAddToQueue(): Unit =
        runBlocking {
            // Arrange
            val repository = get<EpisodesRepository>()
            insert(id = "1", queuePosition = Episode.NOT_IN_QUEUE)
            insert(id = "2", queuePosition = Episode.NOT_IN_QUEUE)

            // Act
            val job1 =
                launch {
                    repository.addToQueue(id = "1")
                }
            val job2 =
                launch {
                    repository.addToQueue(id = "2")
                }
            joinAll(job1, job2)

            // Assert
            val queuePositions = repository.getQueue().map { it.queuePosition }
            assertEquals(2, queuePositions.size)
            assert(queuePositions[0] != queuePositions[1])
        }

    @Test
    fun testUpdateQueueOrderUpdatesPositionsAtomicallyInSingleEmission(): Unit =
        runBlocking {
            val repository = get<EpisodesRepository>()
            insert(id = "1", queuePosition = 0)
            insert(id = "2", queuePosition = 1)
            insert(id = "3", queuePosition = 2)

            val emissions = mutableListOf<List<String>>()
            val initialReceived = CompletableDeferred<Unit>()
            val collectorJob =
                launch(Dispatchers.Unconfined) {
                    repository.getQueueFlow().collect { queue ->
                        emissions.add(queue.map { it.id })
                        initialReceived.complete(Unit)
                    }
                }

            withTimeout(2_000) {
                initialReceived.await()
            }

            repository.updateQueueOrder(listOf("3", "1", "2"))
            delay(100)
            collectorJob.cancel()

            assertEquals(
                listOf(
                    listOf("1", "2", "3"),
                    listOf("3", "1", "2"),
                ),
                emissions,
            )
            assertEquals(
                listOf("3" to 0, "1" to 1, "2" to 2),
                repository.getQueue().map { it.id to it.queuePosition },
            )
        }

    @Test
    fun testUpdateQueueOrderRepairsDuplicatePositions(): Unit =
        runBlocking {
            val repository = get<EpisodesRepository>()
            insert(id = "1", queuePosition = 3)
            insert(id = "2", queuePosition = 3)
            insert(id = "3", queuePosition = 3)

            repository.updateQueueOrder(listOf("2", "3", "1"))

            assertEquals(
                listOf("2" to 0, "3" to 1, "1" to 2),
                repository.getQueue().map { it.id to it.queuePosition },
            )
        }

    @Test
    fun testUpdateQueueOrderWithEmptyListIsNoOp(): Unit =
        runBlocking {
            val repository = get<EpisodesRepository>()
            insert(id = "1", queuePosition = 4)

            repository.updateQueueOrder(emptyList())

            assertEquals(
                listOf("1" to 4),
                repository.getQueue().map { it.id to it.queuePosition },
            )
        }

    @Test
    fun testGetEpisodesForPodcastsOrdersUncompletedByDateDescAndCapsAt100(): Unit =
        runBlocking {
            val repository = get<EpisodesRepository>()
            assertEquals(emptyList(), repository.getEpisodesForPodcasts(emptyList(), page = 1, showCompleted = false))

            // Completed episode should be excluded when showCompleted = false
            insert(id = "completed", podcastId = 1, datePublished = 9_999L, completedAt = Instant.fromEpochSeconds(100))
            // Unsubscribed / non-requested podcast episode should be excluded
            insert(id = "other-podcast", podcastId = 99, datePublished = 9_998L)

            // Insert 105 uncompleted episodes across podcasts 1 and 2
            for (i in 1..105) {
                val podcastId = if (i % 2 == 0) 1L else 2L
                insert(id = "ep-$i", podcastId = podcastId, datePublished = i.toLong())
            }

            val result = repository.getEpisodesForPodcasts(listOf(1L, 2L), page = 1, showCompleted = false)

            assertEquals(100, result.size)
            assertEquals((105 downTo 6).map { "ep-$it" }, result.map { it.id })
        }

    @Test
    fun testGetEpisodesForPodcastRespectsSortOrderShowCompletedAnd100Cap(): Unit =
        runBlocking {
            val repository = get<EpisodesRepository>()
            insert(id = "other-podcast", podcastId = 2, datePublished = 500L)
            insert(
                id = "ep-completed",
                podcastId = 1,
                datePublished = 50L,
                completedAt = Instant.fromEpochSeconds(100),
            )
            for (i in 1..105) {
                insert(id = "ep-$i", podcastId = 1, datePublished = i.toLong())
            }

            val descUncompleted =
                repository.getEpisodesForPodcast(
                    podcastId = 1L,
                    sortOrder = EpisodeSortOrder.DATE_PUBLISHED_DESC,
                    page = 1L,
                    showCompleted = false,
                    searchTerm = "",
                )
            assertEquals(100, descUncompleted.size)
            assertEquals((105 downTo 6).map { "ep-$it" }, descUncompleted.map { it.id })

            val ascWithCompleted =
                repository.getEpisodesForPodcast(
                    podcastId = 1L,
                    sortOrder = EpisodeSortOrder.DATE_PUBLISHED_ASC,
                    page = 1L,
                    showCompleted = true,
                    searchTerm = "",
                )
            assertEquals(100, ascWithCompleted.size)
            assertEquals("ep-1", ascWithCompleted.first().id)
            assertEquals(listOf("ep-50", "ep-completed"), ascWithCompleted.filter { it.datePublished == 50L }.map { it.id }.sorted())
        }

    @Test
    fun testGetDownloadedUncompletedFiltersCompletedAndInProgressAndOrdersByDownloadedAtDesc(): Unit =
        runBlocking {
            val repository = get<EpisodesRepository>()
            insert(
                id = "downloaded-older",
                downloadStatus = DownloadStatus.DOWNLOADED,
                downloadedAt = Instant.fromEpochSeconds(100),
            )
            insert(
                id = "downloaded-newest",
                downloadStatus = DownloadStatus.DOWNLOADED,
                downloadedAt = Instant.fromEpochSeconds(300),
            )
            insert(
                id = "downloaded-middle",
                downloadStatus = DownloadStatus.DOWNLOADED,
                downloadedAt = Instant.fromEpochSeconds(200),
            )
            insert(
                id = "downloaded-completed",
                downloadStatus = DownloadStatus.DOWNLOADED,
                downloadedAt = Instant.fromEpochSeconds(400),
                completedAt = Instant.fromEpochSeconds(500),
            )
            insert(
                id = "downloading",
                downloadStatus = DownloadStatus.DOWNLOADING,
                downloadedAt = Instant.fromEpochSeconds(450),
            )
            insert(
                id = "queued",
                downloadStatus = DownloadStatus.QUEUED,
                downloadedAt = Instant.fromEpochSeconds(460),
            )
            insert(
                id = "paused",
                downloadStatus = DownloadStatus.PAUSED,
                downloadedAt = Instant.fromEpochSeconds(470),
            )
            insert(
                id = "not-downloaded",
                downloadStatus = DownloadStatus.NOT_DOWNLOADED,
                downloadedAt = Instant.fromEpochSeconds(480),
            )

            val result = repository.getDownloadedUncompleted()

            assertEquals(
                listOf("downloaded-newest", "downloaded-middle", "downloaded-older"),
                result.map { it.id },
            )
        }

    @Test
    fun testGetDownloadedUncompletedFlowEmitsOnDownloadAndCompletionChanges(): Unit =
        runBlocking {
            val repository = get<EpisodesRepository>()
            insert(
                id = "ep-1",
                downloadStatus = DownloadStatus.DOWNLOADED,
                downloadedAt = Instant.fromEpochSeconds(100),
            )
            insert(
                id = "ep-2",
                downloadStatus = DownloadStatus.DOWNLOADING,
            )

            val initialReceived = CompletableDeferred<Unit>()
            val downloadedReceived = CompletableDeferred<Unit>()
            val completedFiltered = CompletableDeferred<Unit>()
            val observedIds = mutableListOf<List<String>>()
            val collectorJob =
                launch(Dispatchers.Unconfined) {
                    repository
                        .getDownloadedUncompletedFlow()
                        .map { list -> list.map { it.id } }
                        .distinctUntilChanged()
                        .collect { ids ->
                            observedIds.add(ids)
                            when (ids) {
                                listOf("ep-1") -> if (!initialReceived.isCompleted) initialReceived.complete(Unit)
                                listOf("ep-2", "ep-1") -> if (!downloadedReceived.isCompleted) downloadedReceived.complete(Unit)
                                listOf("ep-2") -> if (!completedFiltered.isCompleted) completedFiltered.complete(Unit)
                            }
                        }
                }

            try {
                withTimeout(5_000L) { initialReceived.await() }

                repository.updateDownloadedAt("ep-2", Instant.fromEpochSeconds(200))
                repository.updateDownloadStatus("ep-2", DownloadStatus.DOWNLOADED)
                withTimeout(5_000L) { downloadedReceived.await() }

                repository.markPlayed("ep-1")
                withTimeout(5_000L) { completedFiltered.await() }

                assertEquals(
                    listOf(
                        listOf("ep-1"),
                        listOf("ep-2", "ep-1"),
                        listOf("ep-2"),
                    ),
                    observedIds,
                )
            } finally {
                collectorJob.cancel()
            }
        }

    private suspend fun swapQueuePositions(
        id1: String,
        id2: String,
    ) {
        val repo = get<EpisodesRepository>()
        val episodes = repo.getQueue()
        val pos1 = episodes.indexOfFirst { it.id == id1 }
        val pos2 = episodes.indexOfFirst { it.id == id2 }
        val currentlyAtPosition1 = episodes[pos1]
        val currentlyAtPosition2 = episodes[pos2]
        repo.updateQueuePositions(
            currentlyAtPosition1.id,
            currentlyAtPosition2.queuePosition,
            currentlyAtPosition2.id,
            currentlyAtPosition1.queuePosition,
        )
    }

    private suspend fun assertQueueOrder(vararg ids: String) {
        val repo = get<EpisodesRepository>()
        assertEquals(ids.toList(), repo.getQueue().map { it.id })
    }

    private suspend fun insert(
        id: String,
        podcastId: Long = 1,
        queuePosition: Int = 0,
        datePublished: Long = 0,
        completedAt: Instant? = null,
        downloadStatus: DownloadStatus = DownloadStatus.PAUSED,
        downloadedAt: Instant? = null,
    ) {
        get<PodcastsDao>().insert(
            listOf(
                Podcast(
                    id = podcastId,
                    guid = "",
                    title = "",
                    description = "",
                    author = "",
                    owner = "",
                    url = "",
                    link = "",
                    image = "",
                    artwork = "",
                    explicit = false,
                    episodeCount = 0,
                    categories = listOf(),
                    subscribed = false,
                    autoDownloadEpisodes = false,
                    newEpisodeNotifications = false,
                    subscribedDate = null,
                    newEpisodesSince = null,
                    autoAddToQueue = false,
                    showCompletedEpisodes = false,
                    episodeSortOrder = EpisodeSortOrder.DATE_PUBLISHED_DESC,
                ),
            ),
        )
        get<EpisodesDao>().insert(
            listOf(
                Episode(
                    id = id,
                    podcastId = podcastId,
                    podcastName = "",
                    podcastAuthor = "",
                    podcastImageUrl = "",
                    podcastLink = "",
                    podcastUrl = "",
                    title = "",
                    description = "",
                    link = "",
                    enclosureUrl = "",
                    datePublished = datePublished,
                    duration = null,
                    explicit = false,
                    episode = null,
                    season = null,
                    progressInSeconds = 0,
                    downloadStatus = downloadStatus,
                    downloadProgress = 0.0,
                    downloadBlocked = false,
                    downloadedAt = downloadedAt,
                    queuePosition = queuePosition,
                    completedAt = completedAt,
                    isFavorite = false,
                    needsDownload = false,
                ),
            ),
        )
    }
}
