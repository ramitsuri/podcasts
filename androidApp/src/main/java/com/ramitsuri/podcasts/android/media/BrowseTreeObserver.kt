package com.ramitsuri.podcasts.android.media

import com.ramitsuri.podcasts.android.media.MediaLibraryBrowseHandler.Companion.BROWSE_EPISODE_PAGE
import com.ramitsuri.podcasts.android.media.MediaLibraryBrowseHandler.Companion.sortedForBrowse
import com.ramitsuri.podcasts.model.DownloadStatus
import com.ramitsuri.podcasts.model.Episode
import com.ramitsuri.podcasts.model.EpisodeSortOrder
import com.ramitsuri.podcasts.model.Podcast
import com.ramitsuri.podcasts.repositories.EpisodesRepository
import com.ramitsuri.podcasts.repositories.PodcastsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

internal interface BrowseTreeFlowSource {
    fun queueFlow(): Flow<List<Episode>>

    fun subscribedPodcastsFlow(): Flow<List<Podcast>>

    fun homeEpisodesFlow(podcastIds: List<Long>): Flow<List<Episode>>

    fun downloadedUncompletedFlow(): Flow<List<Episode>>

    fun podcastFlow(podcastId: Long): Flow<Podcast?>

    fun podcastEpisodesFlow(
        podcastId: Long,
        sortOrder: EpisodeSortOrder,
        showCompleted: Boolean,
    ): Flow<List<Episode>>
}

internal class RepositoryBrowseTreeFlowSource(
    private val episodesRepository: EpisodesRepository,
    private val podcastsRepository: PodcastsRepository,
) : BrowseTreeFlowSource {
    override fun queueFlow(): Flow<List<Episode>> = episodesRepository.getQueueFlow()

    override fun subscribedPodcastsFlow(): Flow<List<Podcast>> = podcastsRepository.getAllSubscribedFlow()

    override fun homeEpisodesFlow(podcastIds: List<Long>): Flow<List<Episode>> =
        episodesRepository.getEpisodesForPodcastsFlow(
            podcastIds = podcastIds,
            page = BROWSE_EPISODE_PAGE,
            showCompleted = false,
        )

    override fun downloadedUncompletedFlow(): Flow<List<Episode>> = episodesRepository.getDownloadedUncompletedFlow()

    override fun podcastFlow(podcastId: Long): Flow<Podcast?> = podcastsRepository.getFlow(podcastId)

    override fun podcastEpisodesFlow(
        podcastId: Long,
        sortOrder: EpisodeSortOrder,
        showCompleted: Boolean,
    ): Flow<List<Episode>> =
        episodesRepository.getEpisodesForPodcastFlow(
            podcastId = podcastId,
            sortOrder = sortOrder,
            page = BROWSE_EPISODE_PAGE,
            showCompleted = showCompleted,
        )
}

private data class EpisodeStructuralState(
    val id: String,
    val isCompleted: Boolean,
    val downloadStatus: DownloadStatus,
)

private data class PodcastStructuralState(
    val id: Long,
    val title: String,
)

private data class PodcastBrowseSettings(
    val subscribed: Boolean,
    val episodeSortOrder: EpisodeSortOrder,
    val showCompletedEpisodes: Boolean,
)

private data class PodcastFolderStructuralState(
    val subscribed: Boolean,
    val sortOrder: EpisodeSortOrder?,
    val showCompletedEpisodes: Boolean?,
    val episodes: List<EpisodeStructuralState>,
)

/**
 * Observes local browse-tree flows projected onto structural fields and emits
 * `notifyChildrenChanged` only when list membership, order, status, or sort/filter state changes.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class BrowseTreeObserver(
    private val flowSource: BrowseTreeFlowSource,
    private val scope: CoroutineScope,
    private val notifyChildrenChanged: (parentId: String, itemCount: Int) -> Unit,
) {
    private val rootObserverJobs = mutableListOf<Job>()
    private val podcastObserverJobs = mutableMapOf<String, Job>()

    fun start() {
        if (rootObserverJobs.isNotEmpty()) {
            return
        }
        rootObserverJobs.add(
            observeEpisodeList(
                parentId = BrowseIds.TAB_QUEUE,
                flow = flowSource.queueFlow(),
            ),
        )
        rootObserverJobs.add(observeHome())
        rootObserverJobs.add(observeSubscriptions())
        rootObserverJobs.add(
            observeEpisodeList(
                parentId = BrowseIds.TAB_DOWNLOADS,
                flow = flowSource.downloadedUncompletedFlow(),
            ),
        )
    }

    fun syncPodcastObserver(
        parentId: String,
        hasSubscribers: Boolean,
    ) {
        val podcastId = BrowseIds.parsePodcastId(parentId) ?: return
        if (!hasSubscribers) {
            podcastObserverJobs.remove(parentId)?.cancel()
            return
        }
        if (podcastObserverJobs[parentId]?.isActive == true) {
            return
        }
        podcastObserverJobs[parentId] =
            scope.launch {
                flowSource
                    .podcastFlow(podcastId)
                    .map { podcast ->
                        podcast?.let {
                            PodcastBrowseSettings(
                                subscribed = it.subscribed,
                                episodeSortOrder = it.episodeSortOrder,
                                showCompletedEpisodes = it.showCompletedEpisodes,
                            )
                        }
                    }
                    .distinctUntilChanged()
                    .flatMapLatest { settings ->
                        if (settings == null || !settings.subscribed) {
                            flowOf(
                                PodcastFolderStructuralState(
                                    subscribed = false,
                                    sortOrder = null,
                                    showCompletedEpisodes = null,
                                    episodes = emptyList(),
                                ),
                            )
                        } else {
                            flowSource
                                .podcastEpisodesFlow(
                                    podcastId = podcastId,
                                    sortOrder = settings.episodeSortOrder,
                                    showCompleted = settings.showCompletedEpisodes,
                                )
                                .map { episodes ->
                                    PodcastFolderStructuralState(
                                        subscribed = true,
                                        sortOrder = settings.episodeSortOrder,
                                        showCompletedEpisodes = settings.showCompletedEpisodes,
                                        episodes = episodes.map { it.toStructuralState() },
                                    )
                                }
                        }
                    }
                    .distinctUntilChanged()
                    .drop(1)
                    .collect { state ->
                        notifyChildrenChanged(parentId, state.episodes.size)
                    }
            }
    }

    fun onControllersChanged(hasSubscribersForParent: (String) -> Boolean) {
        podcastObserverJobs.keys.toList().forEach { parentId ->
            if (!hasSubscribersForParent(parentId)) {
                podcastObserverJobs.remove(parentId)?.cancel()
            }
        }
    }

    fun stop() {
        rootObserverJobs.forEach { it.cancel() }
        rootObserverJobs.clear()
        podcastObserverJobs.values.forEach { it.cancel() }
        podcastObserverJobs.clear()
    }

    private fun observeHome(): Job =
        observeEpisodeList(
            parentId = BrowseIds.TAB_HOME,
            flow =
                flowSource
                    .subscribedPodcastsFlow()
                    .map { podcasts -> podcasts.map { it.id }.sorted() }
                    .distinctUntilChanged()
                    .flatMapLatest { podcastIds ->
                        if (podcastIds.isEmpty()) {
                            flowOf(emptyList())
                        } else {
                            flowSource.homeEpisodesFlow(podcastIds)
                        }
                    },
        )

    private fun observeSubscriptions(): Job =
        scope.launch {
            flowSource
                .subscribedPodcastsFlow()
                .map { podcasts ->
                    podcasts
                        .sortedForBrowse()
                        .map { PodcastStructuralState(id = it.id, title = it.title) }
                }
                .distinctUntilChanged()
                .drop(1)
                .collect { structuralPodcasts ->
                    notifyChildrenChanged(BrowseIds.TAB_SUBSCRIPTIONS, structuralPodcasts.size)
                }
        }

    private fun observeEpisodeList(
        parentId: String,
        flow: Flow<List<Episode>>,
    ): Job =
        scope.launch {
            flow
                .map { episodes -> episodes.map { it.toStructuralState() } }
                .distinctUntilChanged()
                .drop(1)
                .collect { structuralEpisodes ->
                    notifyChildrenChanged(parentId, structuralEpisodes.size)
                }
        }

    private fun Episode.toStructuralState(): EpisodeStructuralState =
        EpisodeStructuralState(
            id = id,
            isCompleted = isCompleted,
            downloadStatus = downloadStatus,
        )
}
