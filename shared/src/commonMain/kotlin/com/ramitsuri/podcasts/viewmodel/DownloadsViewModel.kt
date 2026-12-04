package com.ramitsuri.podcasts.viewmodel

import com.ramitsuri.podcasts.model.distinctActivePlayback
import com.ramitsuri.podcasts.model.ui.DownloadsViewState
import com.ramitsuri.podcasts.player.PlaybackStateHolder
import com.ramitsuri.podcasts.repositories.EpisodesRepository
import com.ramitsuri.podcasts.utils.EpisodeController
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class DownloadsViewModel internal constructor(
    episodeController: EpisodeController,
    playbackStateHolder: PlaybackStateHolder,
    episodesRepository: EpisodesRepository,
) : ViewModel(), EpisodeController by episodeController {
    val state =
        combine(
            episodesRepository.getDownloadedFlow(),
            episodesRepository.getDownloadingFlow(),
            playbackStateHolder.state.distinctActivePlayback(),
        ) { downloadedEpisodes, downloadingEpisodes, playbackState ->
            DownloadsViewState(
                episodes = (downloadedEpisodes + downloadingEpisodes).distinctBy { it.id },
                currentlyPlayingEpisodeId = playbackState.playingEpisode?.id,
                currentlyPlayingEpisodeState = playbackState.playingState,
            )
        }.stateIn(
            viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = DownloadsViewState(),
        )
}
