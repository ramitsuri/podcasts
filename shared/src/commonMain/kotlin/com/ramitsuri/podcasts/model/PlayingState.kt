package com.ramitsuri.podcasts.model

enum class PlayingState(val value: String) {
    PLAYING("playing"),
    NOT_PLAYING("not_playing"),
    LOADING("loading"),
    ;

    val isPlaying: Boolean
        get() = this == PLAYING || this == LOADING

    companion object {
        fun fromValue(value: String?): PlayingState {
            return entries.firstOrNull { it.value == value } ?: NOT_PLAYING
        }

        fun fromPlayerState(
            isBuffering: Boolean,
            playWhenReady: Boolean,
            isPlaying: Boolean,
        ): PlayingState =
            when {
                isBuffering && playWhenReady -> LOADING
                isPlaying -> PLAYING
                else -> NOT_PLAYING
            }
    }
}
