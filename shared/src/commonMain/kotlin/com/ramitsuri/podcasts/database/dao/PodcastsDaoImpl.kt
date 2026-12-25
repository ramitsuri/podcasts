package com.ramitsuri.podcasts.database.dao

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import com.ramitsuri.podcasts.DbPodcast
import com.ramitsuri.podcasts.PodcastAdditionalInfoEntity
import com.ramitsuri.podcasts.PodcastAdditionalInfoEntityQueries
import com.ramitsuri.podcasts.PodcastEntity
import com.ramitsuri.podcasts.PodcastEntityQueries
import com.ramitsuri.podcasts.database.dao.interfaces.PodcastsDao
import com.ramitsuri.podcasts.model.EpisodeSortOrder
import com.ramitsuri.podcasts.model.Podcast
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlin.time.Instant

internal class PodcastsDaoImpl(
    private val podcastEntityQueries: PodcastEntityQueries,
    private val podcastAdditionalInfoEntityQueries: PodcastAdditionalInfoEntityQueries,
    private val ioDispatcher: CoroutineDispatcher,
) : PodcastsDao {
    override fun getAll(): Flow<List<DbPodcast>> {
        return podcastEntityQueries
            .getAllPodcasts()
            .asFlow()
            .mapToList(ioDispatcher)
    }

    override suspend fun getAllSubscribed(subscribed: Boolean): List<DbPodcast> {
        return withContext(ioDispatcher) {
            podcastEntityQueries
                .getAllSubscribedPodcasts(subscribed)
                .executeAsList()
        }
    }

    override fun getAllSubscribedFlow(subscribed: Boolean): Flow<List<DbPodcast>> {
        return podcastEntityQueries
            .getAllSubscribedPodcasts(subscribed)
            .asFlow()
            .mapToList(ioDispatcher)
    }

    override fun getFlow(id: Long): Flow<DbPodcast?> {
        return podcastEntityQueries
            .getPodcast(id)
            .asFlow()
            .mapToOneOrNull(ioDispatcher)
    }

    override suspend fun get(id: Long): DbPodcast? {
        return withContext(ioDispatcher) {
            podcastEntityQueries
                .getPodcast(id)
                .executeAsOneOrNull()
        }
    }

    override suspend fun insert(podcasts: List<Podcast>) {
        withContext(ioDispatcher) {
            podcasts.forEach {
                insert(it)
            }
        }
    }

    override suspend fun updateSubscribed(
        id: Long,
        subscribed: Boolean,
        actionDate: Instant,
    ) {
        withContext(ioDispatcher) {
            podcastAdditionalInfoEntityQueries.transaction {
                podcastAdditionalInfoEntityQueries.updateSubscribed(id = id, subscribed = subscribed)
                if (subscribed) {
                    podcastAdditionalInfoEntityQueries.updateSubscribedDate(id = id, subscribedDate = actionDate)
                }
            }
        }
    }

    override suspend fun updateAutoDownloadEpisodes(
        id: Long,
        autoDownloadEpisodes: Boolean,
    ) {
        withContext(ioDispatcher) {
            podcastAdditionalInfoEntityQueries.updateAutoDownloadEpisodes(
                id = id,
                autoDownloadEpisodes = autoDownloadEpisodes,
            )
        }
    }

    override suspend fun updateNewEpisodeNotification(
        id: Long,
        showNewEpisodeNotification: Boolean,
    ) {
        withContext(ioDispatcher) {
            podcastAdditionalInfoEntityQueries.updateNewEpisodeNotification(
                id = id,
                newEpisodeNotification = showNewEpisodeNotification,
            )
        }
    }

    override suspend fun setNewEpisodesSince(
        id: Long,
        newEpisodesSince: Long,
    ) {
        withContext(ioDispatcher) {
            podcastAdditionalInfoEntityQueries.setNewEpisodesSince(
                id = id,
                newEpisodesSince = newEpisodesSince,
            )
        }
    }

    override suspend fun clearNewEpisodesSince(id: Long) {
        withContext(ioDispatcher) {
            podcastAdditionalInfoEntityQueries.clearNewEpisodesSince(id = id)
        }
    }

    override suspend fun clearNewEpisodesSinceIfSeen(
        id: Long,
        episodeDatePublished: Long,
    ) {
        withContext(ioDispatcher) {
            podcastAdditionalInfoEntityQueries.clearNewEpisodesSinceIfSeen(
                id = id,
                episodeDatePublished = episodeDatePublished,
            )
        }
    }

    override suspend fun updateAutoAddToQueueEpisodes(
        id: Long,
        autoAddToQueue: Boolean,
    ) {
        withContext(ioDispatcher) {
            podcastAdditionalInfoEntityQueries.updateAutoAddToQueue(
                id = id,
                autoAddToQueue = autoAddToQueue,
            )
        }
    }

    override suspend fun updateShowCompletedEpisodes(
        id: Long,
        showCompletedEpisodes: Boolean,
    ) {
        withContext(ioDispatcher) {
            podcastAdditionalInfoEntityQueries.updateShowCompletedEpisodes(
                id = id,
                showCompletedEpisodes = showCompletedEpisodes,
            )
        }
    }

    override suspend fun updateEpisodeSortOrder(
        id: Long,
        episodeSortOrder: EpisodeSortOrder,
    ) {
        withContext(ioDispatcher) {
            podcastAdditionalInfoEntityQueries.updateEpisodeSortOrder(
                id = id,
                episodeSortOrder = episodeSortOrder,
            )
        }
    }

    override suspend fun remove(podcastIds: List<Long>) {
        withContext(ioDispatcher) {
            podcastAdditionalInfoEntityQueries.remove(podcastIds)
            podcastEntityQueries.remove(podcastIds)
        }
    }

    private fun insert(podcast: Podcast) {
        podcastEntityQueries.insertOrReplace(
            PodcastEntity(
                id = podcast.id,
                guid = podcast.guid,
                title = podcast.title,
                description = podcast.description,
                author = podcast.author,
                owner = podcast.owner,
                url = podcast.url,
                link = podcast.link,
                image = podcast.image,
                artwork = podcast.artwork,
                explicit = podcast.explicit,
                episodeCount = podcast.episodeCount,
                categories = podcast.categories.map { it.id },
            ),
        )
        podcastAdditionalInfoEntityQueries.insertOrIgnore(
            PodcastAdditionalInfoEntity(
                id = podcast.id,
                subscribed = podcast.subscribed,
                autoDownloadEpisodes = podcast.autoDownloadEpisodes,
                newEpisodeNotification = podcast.newEpisodeNotifications,
                subscribedDate = podcast.subscribedDate,
                newEpisodesSince = podcast.newEpisodesSince,
                autoAddToQueue = podcast.autoAddToQueue,
                showCompletedEpisodes = podcast.showCompletedEpisodes,
                episodeSortOrder = podcast.episodeSortOrder,
            ),
        )
    }
}
