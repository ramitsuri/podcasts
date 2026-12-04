package com.ramitsuri.podcasts.player

interface PlayerController : PlaybackTarget {
    fun initializePlayer()

    suspend fun seek(byPercentOfDuration: Float)

    suspend fun skip()

    suspend fun replay()
}
