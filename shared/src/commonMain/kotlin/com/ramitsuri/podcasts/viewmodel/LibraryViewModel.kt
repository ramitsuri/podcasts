package com.ramitsuri.podcasts.viewmodel

import com.ramitsuri.podcasts.model.distinctActivePlayback
import com.ramitsuri.podcasts.model.ui.LibraryViewState
import com.ramitsuri.podcasts.player.PlaybackStateHolder
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class LibraryViewModel internal constructor(
    playbackStateHolder: PlaybackStateHolder,
) : ViewModel() {
    val state =
        playbackStateHolder.state
            .distinctActivePlayback()
            .map { playbackState ->
                LibraryViewState(
                    currentlyPlayingEpisodeArtworkUrl = playbackState.playingEpisode?.podcastImageUrl,
                )
            }.stateIn(
                viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = LibraryViewState(),
            )
}
