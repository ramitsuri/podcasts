package com.ramitsuri.podcasts.viewmodel

import com.ramitsuri.podcasts.model.PlayingState
import com.ramitsuri.podcasts.model.distinctActivePlayback
import com.ramitsuri.podcasts.model.ui.EpisodeDetailsViewState
import com.ramitsuri.podcasts.player.PlaybackStateHolder
import com.ramitsuri.podcasts.repositories.PodcastsAndEpisodesRepository
import com.ramitsuri.podcasts.utils.EpisodeController
import com.ramitsuri.podcasts.utils.RemoteConfigHelper
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class EpisodeDetailsViewModel internal constructor(
    episodeId: String,
    podcastId: Long,
    podcastsAndEpisodesRepository: PodcastsAndEpisodesRepository,
    episodeController: EpisodeController,
    playbackStateHolder: PlaybackStateHolder,
    remoteConfigHelper: RemoteConfigHelper,
) : ViewModel(), EpisodeController by episodeController {
    val state =
        combine(
            podcastsAndEpisodesRepository.getEpisodeFlow(podcastId, episodeId),
            playbackStateHolder.state.distinctActivePlayback(),
        ) { episode, playbackState ->
            val playingState =
                if (episode != null && episode.id == playbackState.activeEpisode?.id) {
                    playbackState.playingState
                } else {
                    PlayingState.NOT_PLAYING
                }
            EpisodeDetailsViewState(
                loading = false,
                episode = episode,
                playingState = playingState,
                allowSharingToNotificationJournal = remoteConfigHelper.isDevicePrivileged(),
            )
        }.stateIn(
            viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = EpisodeDetailsViewState(),
        )

    companion object {
        private const val TAG = "EpisodeDetails"
    }
}
