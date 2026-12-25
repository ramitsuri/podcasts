package com.ramitsuri.podcasts.repositories

import com.ramitsuri.podcasts.BaseTest
import com.ramitsuri.podcasts.database.dao.interfaces.EpisodesDao
import com.ramitsuri.podcasts.database.dao.interfaces.PodcastsDao
import com.ramitsuri.podcasts.database.dao.interfaces.SessionActionDao
import com.ramitsuri.podcasts.model.Action
import com.ramitsuri.podcasts.model.DownloadStatus
import com.ramitsuri.podcasts.model.Episode
import com.ramitsuri.podcasts.model.PodcastError
import com.ramitsuri.podcasts.model.PodcastResult
import com.ramitsuri.podcasts.model.SessionAction
import com.ramitsuri.podcasts.network.api.interfaces.EpisodesApi
import com.ramitsuri.podcasts.network.model.EpisodeDto
import com.ramitsuri.podcasts.network.model.EpisodeResponseDto
import com.ramitsuri.podcasts.network.model.EpisodesResponseDto
import com.ramitsuri.podcasts.network.model.GetEpisodesRequest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.koin.test.get
import org.koin.test.mock.declare
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Clock

class PodcastsAndEpisodesRepositoryTest : BaseTest() {
    @Test
    fun `should remove if podcast notSubscribed, 1 removable episode`() =
        runBlocking {
            // Arrange
            insertEpisode(
                episodeId = "P1-E1",
                podcastSubscribed = false,
                downloaded = false,
                inQueue = false,
                isFavorite = false,
                previouslyListenedTo = false,
            )

            // Act
            removeIrrelevant()

            // Assert
            assertEquals(listOf(), getEpisodes(podcastIds = listOf(1)))
            assertEquals(listOf(), getPodcasts())
        }

    @Test
    fun `should NOT remove if podcast notSubscribed, 1 downloaded episode`() =
        runBlocking {
            // Arrange
            insertEpisode(
                episodeId = "P1-E1",
                podcastSubscribed = false,
                downloaded = true,
                inQueue = false,
                isFavorite = false,
                previouslyListenedTo = false,
            )

            // Act
            removeIrrelevant()

            // Assert
            assertEquals(listOf("P1-E1"), getEpisodes(podcastIds = listOf(1)).map { it.id })
            assertEquals(listOf(1L), getPodcasts().map { it.id })
        }

    @Test
    fun `should NOT remove if podcast notSubscribed, 1 inQueue episode`() =
        runBlocking {
            // Arrange
            insertEpisode(
                episodeId = "P1-E1",
                podcastSubscribed = false,
                downloaded = false,
                inQueue = true,
                isFavorite = false,
                previouslyListenedTo = false,
            )

            // Act
            removeIrrelevant()

            // Assert
            assertEquals(listOf("P1-E1"), getEpisodes(podcastIds = listOf(1)).map { it.id })
            assertEquals(listOf(1L), getPodcasts().map { it.id })
        }

    @Test
    fun `should NOT remove if podcast notSubscribed, 1 favorite episode`() =
        runBlocking {
            // Arrange
            insertEpisode(
                episodeId = "P1-E1",
                podcastSubscribed = false,
                downloaded = false,
                inQueue = false,
                isFavorite = true,
                previouslyListenedTo = false,
            )

            // Act
            removeIrrelevant()

            // Assert
            assertEquals(listOf("P1-E1"), getEpisodes(podcastIds = listOf(1)).map { it.id })
            assertEquals(listOf(1L), getPodcasts().map { it.id })
        }

    @Test
    fun `should NOT remove if podcast notSubscribed, 1 listenedTo episode`() =
        runBlocking {
            // Arrange
            insertEpisode(
                episodeId = "P1-E1",
                podcastSubscribed = false,
                downloaded = false,
                inQueue = false,
                isFavorite = false,
                previouslyListenedTo = true,
            )

            // Act
            removeIrrelevant()

            // Assert
            assertEquals(listOf("P1-E1"), getEpisodes(podcastIds = listOf(1)).map { it.id })
            assertEquals(listOf(1L), getPodcasts().map { it.id })
        }

    @Test
    fun `should NOT remove if podcast subscribed, 1 removable episode`() =
        runBlocking {
            // Arrange
            insertEpisode(
                episodeId = "P1-E1",
                podcastSubscribed = true,
                downloaded = false,
                inQueue = false,
                isFavorite = false,
                previouslyListenedTo = false,
            )

            // Act
            removeIrrelevant()

            // Assert
            assertEquals(listOf("P1-E1"), getEpisodes(podcastIds = listOf(1)).map { it.id })
            assertEquals(listOf(1L), getPodcasts().map { it.id })
        }

    @Test
    fun `should remove partially if podcast not subscribed, 1 removable episode, 1 not removable`() =
        runBlocking {
            // Arrange
            insertEpisode(
                episodeId = "P1-E1",
                podcastSubscribed = false,
                downloaded = false,
                inQueue = false,
                isFavorite = false,
                previouslyListenedTo = false,
            )
            insertEpisode(
                episodeId = "P1-E2",
                podcastSubscribed = false,
                downloaded = true,
                inQueue = false,
                isFavorite = false,
                previouslyListenedTo = false,
            )

            // Act
            removeIrrelevant()

            // Assert
            assertEquals(listOf("P1-E2"), getEpisodes(podcastIds = listOf(1)).map { it.id })
            assertEquals(listOf(1L), getPodcasts().map { it.id })
        }

    @Test
    fun `should remove entirely if podcast not subscribed, 2 removable episodes`() =
        runBlocking {
            // Arrange
            insertEpisode(
                episodeId = "P1-E1",
                podcastSubscribed = false,
                downloaded = false,
                inQueue = false,
                isFavorite = false,
                previouslyListenedTo = false,
            )
            insertEpisode(
                episodeId = "P1-E2",
                podcastSubscribed = false,
                downloaded = false,
                inQueue = false,
                isFavorite = false,
                previouslyListenedTo = false,
            )

            // Act
            removeIrrelevant()

            // Assert
            assertEquals(listOf(), getEpisodes(podcastIds = listOf(1)).map { it.id })
            assertEquals(listOf(), getPodcasts().map { it.id })
        }

    @Test
    fun `should remove podcast if not subscribed, has no episodes`() =
        runBlocking {
            // Arrange
            get<PodcastsDao>().insert(
                listOf(
                    podcast(id = 1, subscribed = false),
                ),
            )

            // Act
            removeIrrelevant()

            // Assert
            assertEquals(listOf(), getEpisodes(podcastIds = listOf(1)).map { it.id })
            assertEquals(listOf(), getPodcasts().map { it.id })
        }

    @Test
    fun `refreshPodcast sets newEpisodesSince to earliest newly inserted episode`() =
        runBlocking {
            // Arrange
            val existingEpisode = episode(id = "P1-E0", podcastId = 1L).copy(datePublished = 50L)
            get<PodcastsDao>().insert(listOf(podcast(id = 1L, subscribed = true)))
            get<EpisodesDao>().insert(listOf(existingEpisode))
            declareEpisodesApi(
                PodcastResult.Success(
                    EpisodesResponseDto(
                        items =
                            listOf(
                                episodeDto(id = "P1-E0", podcastId = 1L, datePublished = 50L),
                                episodeDto(id = "P1-E3", podcastId = 1L, datePublished = 300L),
                                episodeDto(id = "P1-E1", podcastId = 1L, datePublished = 100L),
                                episodeDto(id = "P1-E2", podcastId = 1L, datePublished = 200L),
                            ),
                    ),
                ),
            )

            // Act
            get<PodcastsAndEpisodesRepository>().refreshPodcast(podcastId = 1L)

            // Assert
            assertEquals(100L, getPodcast(1L)?.newEpisodesSince)
        }

    @Test
    fun `refreshPodcast preserves earlier newEpisodesSince when subsequent refresh has newer episodes`() =
        runBlocking {
            // Arrange
            get<PodcastsDao>().insert(listOf(podcast(id = 1L, subscribed = true)))
            val fakeApi =
                FakeEpisodesApi(
                    PodcastResult.Success(
                        EpisodesResponseDto(
                            items =
                                listOf(
                                    episodeDto(id = "P1-E1", podcastId = 1L, datePublished = 100L),
                                    episodeDto(id = "P1-E2", podcastId = 1L, datePublished = 200L),
                                ),
                        ),
                    ),
                )
            declare<EpisodesApi> { fakeApi }
            val repository = get<PodcastsAndEpisodesRepository>()
            repository.refreshPodcast(podcastId = 1L)

            fakeApi.nextResult =
                PodcastResult.Success(
                    EpisodesResponseDto(
                        items =
                            listOf(
                                episodeDto(id = "P1-E3", podcastId = 1L, datePublished = 300L),
                                episodeDto(id = "P1-E4", podcastId = 1L, datePublished = 400L),
                            ),
                    ),
                )

            // Act
            repository.refreshPodcast(podcastId = 1L)

            // Assert
            assertEquals(100L, getPodcast(1L)?.newEpisodesSince)
        }

    @Test
    fun `refreshPodcast updates newEpisodesSince when subsequent refresh has older new episode`() =
        runBlocking {
            // Arrange
            get<PodcastsDao>().insert(listOf(podcast(id = 1L, subscribed = true)))
            val fakeApi =
                FakeEpisodesApi(
                    PodcastResult.Success(
                        EpisodesResponseDto(
                            items =
                                listOf(
                                    episodeDto(id = "P1-E2", podcastId = 1L, datePublished = 200L),
                                ),
                        ),
                    ),
                )
            declare<EpisodesApi> { fakeApi }
            val repository = get<PodcastsAndEpisodesRepository>()
            repository.refreshPodcast(podcastId = 1L)

            fakeApi.nextResult =
                PodcastResult.Success(
                    EpisodesResponseDto(
                        items =
                            listOf(
                                episodeDto(id = "P1-E1", podcastId = 1L, datePublished = 150L),
                                episodeDto(id = "P1-E3", podcastId = 1L, datePublished = 300L),
                            ),
                    ),
                )

            // Act
            repository.refreshPodcast(podcastId = 1L)

            // Assert
            assertEquals(150L, getPodcast(1L)?.newEpisodesSince)
        }

    @Test
    fun `refreshPodcast leaves newEpisodesSince null when no new episodes are inserted`() =
        runBlocking {
            // Arrange
            get<PodcastsDao>().insert(listOf(podcast(id = 1L, subscribed = true)))
            get<EpisodesDao>().insert(
                listOf(episode(id = "P1-E1", podcastId = 1L).copy(datePublished = 100L)),
            )
            declareEpisodesApi(
                PodcastResult.Success(
                    EpisodesResponseDto(
                        items = listOf(episodeDto(id = "P1-E1", podcastId = 1L, datePublished = 100L)),
                    ),
                ),
            )

            // Act
            get<PodcastsAndEpisodesRepository>().refreshPodcast(podcastId = 1L)

            // Assert
            assertNull(getPodcast(1L)?.newEpisodesSince)
        }

    @Test
    fun `refreshPodcast leaves existing newEpisodesSince unchanged when no new episodes are inserted`() =
        runBlocking {
            // Arrange
            get<PodcastsDao>().insert(listOf(podcast(id = 1L, subscribed = true).copy(newEpisodesSince = 100L)))
            declareEpisodesApi(
                PodcastResult.Success(EpisodesResponseDto(items = emptyList())),
            )

            // Act
            get<PodcastsAndEpisodesRepository>().refreshPodcast(podcastId = 1L)

            // Assert
            assertEquals(100L, getPodcast(1L)?.newEpisodesSince)
        }

    @Test
    fun `refreshPodcast leaves newEpisodesSince unchanged when refresh fails`() =
        runBlocking {
            // Arrange
            get<PodcastsDao>().insert(
                listOf(
                    podcast(id = 1L, subscribed = true),
                    podcast(id = 2L, subscribed = true).copy(newEpisodesSince = 200L),
                ),
            )
            declareEpisodesApi(PodcastResult.Failure(PodcastError.NoInternet))
            val repository = get<PodcastsAndEpisodesRepository>()

            // Act
            repository.refreshPodcast(podcastId = 1L)
            repository.refreshPodcast(podcastId = 2L)

            // Assert
            assertNull(getPodcast(1L)?.newEpisodesSince)
            assertEquals(200L, getPodcast(2L)?.newEpisodesSince)
        }

    @Test
    fun `subscribeToImportedPodcasts leaves newEpisodesSince null`() =
        runBlocking {
            // Arrange
            declareEpisodesApi(
                PodcastResult.Success(
                    EpisodesResponseDto(
                        items =
                            listOf(
                                episodeDto(id = "P1-E1", podcastId = 1L, datePublished = 100L),
                                episodeDto(id = "P1-E2", podcastId = 1L, datePublished = 200L),
                            ),
                    ),
                ),
            )

            // Act
            get<PodcastsAndEpisodesRepository>().subscribeToImportedPodcasts(
                listOf(podcast(id = 1L, subscribed = false)),
            )

            // Assert
            assertNull(getPodcast(1L)?.newEpisodesSince)
            assertEquals(listOf("P1-E2", "P1-E1"), getEpisodes(podcastIds = listOf(1L)).map { it.id })
        }

    private fun declareEpisodesApi(result: PodcastResult<EpisodesResponseDto>) {
        declare<EpisodesApi> { FakeEpisodesApi(result) }
    }

    private class FakeEpisodesApi(
        var nextResult: PodcastResult<EpisodesResponseDto>,
    ) : EpisodesApi {
        override suspend fun getByPodcastId(request: GetEpisodesRequest): PodcastResult<EpisodesResponseDto> =
            nextResult

        override suspend fun getById(
            id: String,
            podcastId: Long,
        ): PodcastResult<EpisodeResponseDto> = PodcastResult.Failure(PodcastError.NoInternet)
    }

    private fun episodeDto(
        id: String,
        podcastId: Long,
        datePublished: Long,
    ) = EpisodeDto(
        id = id,
        podcastId = podcastId,
        title = "",
        description = "",
        link = "",
        enclosureUrl = "",
        datePublished = datePublished,
        duration = null,
        explicit = 0,
        episode = null,
        season = null,
    )

    private suspend fun getPodcast(podcastId: Long) = get<PodcastsRepository>().get(podcastId)

    private suspend fun removeIrrelevant() {
        get<PodcastsAndEpisodesRepository>().removeIrrelevantPodcastsAndEpisodes()
    }

    private suspend fun insertEpisode(
        episodeId: String,
        podcastId: Long = 1L,
        podcastSubscribed: Boolean = false,
        downloaded: Boolean,
        inQueue: Boolean,
        isFavorite: Boolean,
        previouslyListenedTo: Boolean,
    ) {
        get<PodcastsDao>().insert(
            listOf(
                podcast(id = podcastId, subscribed = podcastSubscribed),
            ),
        )
        get<EpisodesDao>().insert(
            listOf(
                episode(
                    id = episodeId,
                    podcastId = podcastId,
                    downloadStatus = if (downloaded) DownloadStatus.DOWNLOADED else DownloadStatus.NOT_DOWNLOADED,
                    queuePosition = if (inQueue) 1 else Episode.NOT_IN_QUEUE,
                    isFavorite = isFavorite,
                ),
            ),
        )
        if (previouslyListenedTo) {
            get<SessionActionDao>().insert(
                SessionAction(
                    sessionId = "S1",
                    podcastId = podcastId,
                    episodeId = episodeId,
                    time = get<Clock>().now(),
                    action = Action.START,
                    playbackSpeed = 1.0f,
                ),
            )
        }
    }

    private suspend fun getEpisodes(podcastIds: List<Long>) =
        get<EpisodesDao>().getEpisodesForPodcastsFlow(
            podcastIds = podcastIds,
            page = 10,
            showCompleted = true,
        ).first()

    private suspend fun getPodcasts() = get<PodcastsDao>().getAll().first()
}
