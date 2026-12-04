package com.ramitsuri.podcasts.model

data class PlaybackError(
    val episodeId: String?,
    val message: String? = null,
)
