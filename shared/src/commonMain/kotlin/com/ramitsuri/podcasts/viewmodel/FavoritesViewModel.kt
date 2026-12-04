package com.ramitsuri.podcasts.viewmodel

import com.ramitsuri.podcasts.model.distinctActivePlayback
import com.ramitsuri.podcasts.model.ui.FavoritesViewState
import com.ramitsuri.podcasts.player.PlaybackStateHolder
import com.ramitsuri.podcasts.repositories.EpisodesRepository
import com.ramitsuri.podcasts.utils.EpisodeController
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class FavoritesViewModel internal constructor(
    episodeController: EpisodeController,
    playbackStateHolder: PlaybackStateHolder,
    episodesRepository: EpisodesRepository,
) : ViewModel(), EpisodeController by episodeController {
    val state =
        combine(
            episodesRepository.getFavoritesFlow(),
            playbackStateHolder.state.distinctActivePlayback(),
        ) { subscribedEpisodes, playbackState ->
            FavoritesViewState(
                subscribedEpisodes,
                playbackState.playingEpisode?.id,
                playbackState.playingState,
            )
        }.stateIn(
            viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = FavoritesViewState(),
        )
}
