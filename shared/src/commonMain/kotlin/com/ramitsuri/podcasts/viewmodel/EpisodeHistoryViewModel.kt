package com.ramitsuri.podcasts.viewmodel

import com.ramitsuri.podcasts.model.Episode
import com.ramitsuri.podcasts.model.SessionEpisode
import com.ramitsuri.podcasts.model.distinctActivePlayback
import com.ramitsuri.podcasts.model.ui.EpisodeHistory
import com.ramitsuri.podcasts.model.ui.EpisodeHistoryViewState
import com.ramitsuri.podcasts.player.PlaybackStateHolder
import com.ramitsuri.podcasts.repositories.EpisodesRepository
import com.ramitsuri.podcasts.repositories.SessionHistoryRepository
import com.ramitsuri.podcasts.utils.EpisodeController
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

class EpisodeHistoryViewModel internal constructor(
    episodeController: EpisodeController,
    episodesRepository: EpisodesRepository,
    repository: SessionHistoryRepository,
    playbackStateHolder: PlaybackStateHolder,
    private val timeZone: TimeZone,
) : ViewModel(), EpisodeController by episodeController {
    val state =
        combine(
            // getEpisodesUpdated is being observed so that updates to Episodes table can trigger updates here.
            episodesRepository.getEpisodesUpdated(),
            repository.getEpisodeHistory(timeZone),
            playbackStateHolder.state.distinctActivePlayback(),
        ) { _, episodeHistories, playbackState ->
            val episodes = episodesRepository.getEpisodes(episodeHistories.map { it.episodeId }.distinct())
            EpisodeHistoryViewState(
                episodesByDate = episodeHistories.groupedByDate(episodes),
                currentlyPlayingEpisodeId = playbackState.playingEpisode?.id,
                currentlyPlayingEpisodeState = playbackState.playingState,
            )
        }.stateIn(
            viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = EpisodeHistoryViewState(),
        )

    private fun List<SessionEpisode>.groupedByDate(episodes: List<Episode>): Map<LocalDate, List<EpisodeHistory>> {
        return groupBy { sessionEpisode ->
            sessionEpisode.time.toLocalDateTime(timeZone).date
        }.mapValues { (_, sessionEpisodes) ->
            sessionEpisodes
                .sortedByDescending { it.time }
                .mapNotNull { sessionEpisode ->
                    episodes
                        .firstOrNull { it.id == sessionEpisode.episodeId }
                        ?.let { episode ->
                            EpisodeHistory(
                                episode,
                                sessionEpisode.sessionId,
                                sessionEpisode.time,
                            )
                        }
                }
        }
    }
}
