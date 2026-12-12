package com.ramitsuri.podcasts.model.ui

import com.ramitsuri.podcasts.model.Episode
import com.ramitsuri.podcasts.model.PlayingState
import com.ramitsuri.podcasts.model.Podcast

data class HomeViewState(
    val subscribedPodcasts: List<Podcast> = listOf(),
    val episodes: List<Episode> = listOf(),
    val currentlyPlayingEpisodeId: String? = null,
    val currentlyPlayingEpisodeState: PlayingState = PlayingState.NOT_PLAYING,
    val yearEndReviewYear: Int? = null,
    val isRefreshing: Boolean = false,
    val showSettingsBadge: Boolean = false,
) {
    fun playingStateFor(episodeId: String): PlayingState =
        if (currentlyPlayingEpisodeId == episodeId) {
            currentlyPlayingEpisodeState
        } else {
            PlayingState.NOT_PLAYING
        }
}
