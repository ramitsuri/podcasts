package com.ramitsuri.podcasts.player

import com.ramitsuri.podcasts.model.Episode

interface PlaybackTarget {
    fun play(
        episode: Episode,
        fromBeginning: Boolean = false,
    )

    fun pause()

    fun stop()
}
