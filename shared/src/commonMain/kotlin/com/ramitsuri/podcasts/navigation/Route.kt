package com.ramitsuri.podcasts.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

sealed interface TopLevelRoute

enum class LibraryTab {
    SUBSCRIPTIONS,
    QUEUE,
    DOWNLOADS,
    FAVORITES,
    HISTORY,
}

@Serializable
sealed interface Route : NavKey {
    @Serializable
    object Home : Route, TopLevelRoute

    @Serializable
    object ImportSubscriptions : Route

    @Serializable
    object Explore : Route, TopLevelRoute

    @Serializable
    class Library(
        val initialTab: LibraryTab = LibraryTab.SUBSCRIPTIONS,
    ) : Route, TopLevelRoute {
        override fun equals(other: Any?): Boolean = other is Library

        override fun hashCode(): Int = this::class.hashCode()
    }

    @Serializable
    data class EpisodeDetails(
        @SerialName("episode_id")
        val episodeId: String,
        @SerialName("podcast_id")
        val podcastId: Long,
    ) : Route

    @Serializable
    data class PodcastDetails(
        @SerialName("podcast_id")
        val podcastId: Long,
        @SerialName("refresh_podcast")
        val refreshPodcast: Boolean,
    ) : Route

    @Serializable
    object Settings : Route

    @Serializable
    data class YearEndReview(
        @SerialName("year")
        val year: Int,
    ) : Route

    @Serializable
    object BackupRestore : Route

    @Serializable
    object Search : Route
}
