package com.ramitsuri.podcasts.viewmodel

import com.ramitsuri.podcasts.model.Episode
import com.ramitsuri.podcasts.model.Podcast
import com.ramitsuri.podcasts.model.QueueSort
import com.ramitsuri.podcasts.model.SessionEpisode
import com.ramitsuri.podcasts.model.distinctActivePlayback
import com.ramitsuri.podcasts.model.ui.EpisodeHistory
import com.ramitsuri.podcasts.model.ui.LibraryTabState
import com.ramitsuri.podcasts.model.ui.LibraryViewState
import com.ramitsuri.podcasts.navigation.LibraryTab
import com.ramitsuri.podcasts.player.PlaybackStateHolder
import com.ramitsuri.podcasts.repositories.EpisodesRepository
import com.ramitsuri.podcasts.repositories.PodcastsAndEpisodesRepository
import com.ramitsuri.podcasts.repositories.SessionHistoryRepository
import com.ramitsuri.podcasts.settings.Settings
import com.ramitsuri.podcasts.utils.EpisodeController
import com.ramitsuri.podcasts.utils.QueueRearrangementHelper
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModel internal constructor(
    initialTab: LibraryTab = LibraryTab.SUBSCRIPTIONS,
    episodeController: EpisodeController,
    settings: Settings,
    private val episodesRepository: EpisodesRepository,
    podcastsAndEpisodesRepository: PodcastsAndEpisodesRepository,
    sessionHistoryRepository: SessionHistoryRepository,
    playbackStateHolder: PlaybackStateHolder,
    private val timeZone: TimeZone,
) : ViewModel(), EpisodeController by episodeController {
    private val queueRearrangementHelper =
        QueueRearrangementHelper(viewModelScope, episodesRepository)

    private val selectedTab = MutableStateFlow(initialTab)

    init {
        viewModelScope.launch {
            if (!settings.isDuplicateQueuePositionsIssueFixed()) {
                val queueIds = episodesRepository.getQueue().map { it.id }
                episodesRepository.updateQueueOrder(queueIds)
                settings.setIsDuplicateQueuePositionsIssueFixed(true)
            }
        }
    }

    private val subscriptionsFlow =
        podcastsAndEpisodesRepository
            .getSubscribedPodcastsFlow()
            .map<List<Podcast>, LibraryTabState> { subscribedPodcasts ->
                LibraryTabState.Subscriptions(
                    subscribedPodcasts = subscribedPodcasts.sortedBy { it.title },
                    isLoading = false,
                )
            }
            .shareWarmTab(LibraryTabState.Subscriptions(isLoading = true))

    private val queueFlow =
        combine(
            queueRearrangementHelper.queuePositions,
            episodesRepository.getQueueFlow(),
            playbackStateHolder.state.distinctActivePlayback(),
        ) { queuePositions, queuedEpisodes, playbackState ->
            val episodes =
                queuedEpisodes
                    .map {
                        it.copy(queuePosition = queuePositions[it.id] ?: it.queuePosition)
                    }
                    .sortedBy { it.queuePosition }
            LibraryTabState.Queue(
                episodes = episodes,
                currentlyPlayingEpisodeId = playbackState.playingEpisode?.id,
                currentlyPlayingEpisodeState = playbackState.playingState,
                isLoading = false,
            ) as LibraryTabState
        }
            .shareWarmTab(LibraryTabState.Queue(isLoading = true))

    private val downloadsFlow =
        combine(
            episodesRepository.getDownloadedFlow(),
            episodesRepository.getDownloadingFlow(),
            playbackStateHolder.state.distinctActivePlayback(),
        ) { downloadedEpisodes, downloadingEpisodes, playbackState ->
            LibraryTabState.Downloads(
                episodes = (downloadedEpisodes + downloadingEpisodes).distinctBy { it.id },
                currentlyPlayingEpisodeId = playbackState.playingEpisode?.id,
                currentlyPlayingEpisodeState = playbackState.playingState,
                isLoading = false,
            ) as LibraryTabState
        }
            .shareWarmTab(LibraryTabState.Downloads(isLoading = true))

    private val favoritesFlow =
        combine(
            episodesRepository.getFavoritesFlow(),
            playbackStateHolder.state.distinctActivePlayback(),
        ) { favoriteEpisodes, playbackState ->
            LibraryTabState.Favorites(
                episodes = favoriteEpisodes,
                currentlyPlayingEpisodeId = playbackState.playingEpisode?.id,
                currentlyPlayingEpisodeState = playbackState.playingState,
                isLoading = false,
            ) as LibraryTabState
        }
            .shareWarmTab(LibraryTabState.Favorites(isLoading = true))

    private val historyFlow =
        combine(
            // getEpisodesUpdated is being observed so that updates to Episodes table can trigger updates here.
            episodesRepository.getEpisodesUpdated(),
            sessionHistoryRepository.getEpisodeHistory(timeZone),
            playbackStateHolder.state.distinctActivePlayback(),
        ) { _, episodeHistories, playbackState ->
            val episodes = episodesRepository.getEpisodes(episodeHistories.map { it.episodeId }.distinct())
            LibraryTabState.History(
                episodesByDate = episodeHistories.groupedByDate(episodes),
                currentlyPlayingEpisodeId = playbackState.playingEpisode?.id,
                currentlyPlayingEpisodeState = playbackState.playingState,
                isLoading = false,
            ) as LibraryTabState
        }
            .shareWarmTab(LibraryTabState.History(isLoading = true))

    val state: StateFlow<LibraryViewState> =
        selectedTab
            .flatMapLatest { tab ->
                tabFlowFor(tab).map { tabState ->
                    LibraryViewState(
                        selectedTab = tab,
                        tabState = tabState,
                    )
                }
            }
            .stateIn(
                viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue =
                    LibraryViewState(
                        selectedTab = initialTab,
                        tabState = initialTabStateFor(initialTab),
                    ),
            )

    fun onTabSelected(tab: LibraryTab) {
        selectedTab.value = tab
    }

    fun onEpisodeRearrangementRequested(
        position1: Int,
        position2: Int,
    ) {
        viewModelScope.launch {
            val queueEpisodes = currentQueueEpisodes()
            val currentlyAtPosition1 = queueEpisodes.getOrNull(position1)
            val currentlyAtPosition2 = queueEpisodes.getOrNull(position2)
            if (currentlyAtPosition1 != null && currentlyAtPosition2 != null) {
                queueRearrangementHelper.updateQueuePositions(
                    currentlyAtPosition1.id,
                    currentlyAtPosition2.queuePosition,
                    currentlyAtPosition2.id,
                    currentlyAtPosition1.queuePosition,
                )
            }
        }
    }

    fun onEpisodesSortRequested(queueSort: QueueSort) {
        viewModelScope.launch {
            val episodes = currentQueueEpisodes().ifEmpty { episodesRepository.getQueue() }
            val sortedIds =
                when (queueSort) {
                    QueueSort.SHORTEST -> episodes.sortedBy { it.remainingDuration }
                    QueueSort.LONGEST -> episodes.sortedByDescending { it.remainingDuration }
                    QueueSort.OLDEST -> episodes.sortedBy { it.datePublished }
                    QueueSort.NEWEST -> episodes.sortedByDescending { it.datePublished }
                    QueueSort.PODCAST -> episodes.sortedWith(compareBy({ it.podcastName }, { it.datePublished }))
                }.map { it.id }
            queueRearrangementHelper.updateQueueOrder(sortedIds)
        }
    }

    private fun Flow<LibraryTabState>.shareWarmTab(initialState: LibraryTabState): SharedFlow<LibraryTabState> =
        onStart { emit(initialState) }
            .shareIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                replay = 1,
            )

    private fun currentQueueEpisodes(): List<Episode> =
        (state.value.tabState as? LibraryTabState.Queue)?.episodes
            ?: (queueFlow.replayCache.firstOrNull() as? LibraryTabState.Queue)?.episodes
            ?: emptyList()

    private fun tabFlowFor(tab: LibraryTab): Flow<LibraryTabState> =
        when (tab) {
            LibraryTab.SUBSCRIPTIONS -> subscriptionsFlow
            LibraryTab.QUEUE -> queueFlow
            LibraryTab.DOWNLOADS -> downloadsFlow
            LibraryTab.FAVORITES -> favoritesFlow
            LibraryTab.HISTORY -> historyFlow
        }

    private fun initialTabStateFor(tab: LibraryTab): LibraryTabState =
        when (tab) {
            LibraryTab.SUBSCRIPTIONS -> LibraryTabState.Subscriptions(isLoading = true)
            LibraryTab.QUEUE -> LibraryTabState.Queue(isLoading = true)
            LibraryTab.DOWNLOADS -> LibraryTabState.Downloads(isLoading = true)
            LibraryTab.FAVORITES -> LibraryTabState.Favorites(isLoading = true)
            LibraryTab.HISTORY -> LibraryTabState.History(isLoading = true)
        }

    private fun List<SessionEpisode>.groupedByDate(episodes: List<Episode>): Map<LocalDate, List<EpisodeHistory>> =
        groupBy { sessionEpisode ->
            sessionEpisode.time.toLocalDateTime(timeZone).date
        }.mapValues { (_, sessionEpisodes) ->
            sessionEpisodes
                .sortedByDescending { it.time }
                .mapNotNull { sessionEpisode ->
                    episodes
                        .firstOrNull { it.id == sessionEpisode.episodeId }
                        ?.let { episode ->
                            EpisodeHistory(
                                episode = episode,
                                sessionId = sessionEpisode.sessionId,
                                time = sessionEpisode.time,
                            )
                        }
                }
        }

    companion object {
        private const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
