package com.ramitsuri.podcasts.model.ui

import com.ramitsuri.podcasts.model.Episode
import com.ramitsuri.podcasts.model.PlayingState
import com.ramitsuri.podcasts.model.Podcast
import com.ramitsuri.podcasts.navigation.LibraryTab
import kotlinx.datetime.LocalDate
import kotlin.time.Instant

data class LibraryViewState(
    val selectedTab: LibraryTab = LibraryTab.SUBSCRIPTIONS,
    val tabState: LibraryTabState = LibraryTabState.Subscriptions(),
)

sealed interface LibraryTabState {
    val isLoading: Boolean

    data class Subscriptions(
        val subscribedPodcasts: List<Podcast> = emptyList(),
        override val isLoading: Boolean = true,
    ) : LibraryTabState

    data class Queue(
        val episodes: List<Episode> = emptyList(),
        val currentlyPlayingEpisodeId: String? = null,
        val currentlyPlayingEpisodeState: PlayingState = PlayingState.NOT_PLAYING,
        override val isLoading: Boolean = true,
    ) : LibraryTabState

    data class Downloads(
        val episodes: List<Episode> = emptyList(),
        val currentlyPlayingEpisodeId: String? = null,
        val currentlyPlayingEpisodeState: PlayingState = PlayingState.NOT_PLAYING,
        override val isLoading: Boolean = true,
    ) : LibraryTabState

    data class Favorites(
        val episodes: List<Episode> = emptyList(),
        val currentlyPlayingEpisodeId: String? = null,
        val currentlyPlayingEpisodeState: PlayingState = PlayingState.NOT_PLAYING,
        override val isLoading: Boolean = true,
    ) : LibraryTabState

    data class History(
        val episodesByDate: Map<LocalDate, List<EpisodeHistory>> = emptyMap(),
        val currentlyPlayingEpisodeId: String? = null,
        val currentlyPlayingEpisodeState: PlayingState = PlayingState.NOT_PLAYING,
        override val isLoading: Boolean = true,
    ) : LibraryTabState
}

data class EpisodeHistory(
    val episode: Episode,
    val sessionId: String,
    val time: Instant,
)
