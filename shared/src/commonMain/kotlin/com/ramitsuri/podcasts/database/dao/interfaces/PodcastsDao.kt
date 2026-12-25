package com.ramitsuri.podcasts.database.dao.interfaces

import com.ramitsuri.podcasts.DbPodcast
import com.ramitsuri.podcasts.model.EpisodeSortOrder
import com.ramitsuri.podcasts.model.Podcast
import kotlinx.coroutines.flow.Flow
import kotlin.time.Clock
import kotlin.time.Instant

internal interface PodcastsDao {
    fun getAll(): Flow<List<DbPodcast>>

    suspend fun getAllSubscribed(subscribed: Boolean = true): List<DbPodcast>

    fun getAllSubscribedFlow(subscribed: Boolean = true): Flow<List<DbPodcast>>

    fun getFlow(id: Long): Flow<DbPodcast?>

    suspend fun get(id: Long): DbPodcast?

    suspend fun insert(podcasts: List<Podcast>)

    suspend fun updateSubscribed(
        id: Long,
        subscribed: Boolean,
        actionDate: Instant = Clock.System.now(),
    )

    suspend fun updateAutoDownloadEpisodes(
        id: Long,
        autoDownloadEpisodes: Boolean,
    )

    suspend fun updateNewEpisodeNotification(
        id: Long,
        showNewEpisodeNotification: Boolean,
    )

    suspend fun setNewEpisodesSince(
        id: Long,
        newEpisodesSince: Long,
    )

    suspend fun clearNewEpisodesSince(id: Long)

    suspend fun clearNewEpisodesSinceIfSeen(
        id: Long,
        episodeDatePublished: Long,
    )

    suspend fun updateAutoAddToQueueEpisodes(
        id: Long,
        autoAddToQueue: Boolean,
    )

    suspend fun updateShowCompletedEpisodes(
        id: Long,
        showCompletedEpisodes: Boolean,
    )

    suspend fun updateEpisodeSortOrder(
        id: Long,
        episodeSortOrder: EpisodeSortOrder,
    )

    suspend fun remove(podcastIds: List<Long>)
}
