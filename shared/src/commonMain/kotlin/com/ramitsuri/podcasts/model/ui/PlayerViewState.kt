package com.ramitsuri.podcasts.model.ui

import com.ramitsuri.podcasts.model.Episode
import com.ramitsuri.podcasts.model.PlayingState
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

data class PlayerViewState(
    val episode: Episode? = null,
    val playingState: PlayingState = PlayingState.NOT_PLAYING,
    val sleepTimer: SleepTimer = SleepTimer.None,
    val sleepTimerDuration: Duration? = null,
    val playbackSpeed: Int = 10,
    val isCasting: Boolean = false,
    val trimSilence: Boolean = false,
    val tempPlayProgress: Float? = null,
    val positionMs: Long? = null,
    val allowSharingToNotificationJournal: Boolean = false,
) {
    val episodeId
        get() = episode?.id

    val podcastId
        get() = episode?.podcastId

    val episodeTitle
        get() = episode?.title ?: ""

    val podcastName
        get() = episode?.podcastName ?: ""

    val episodeArtworkUrl
        get() = episode?.podcastImageUrl ?: ""

    val isFavorite
        get() = episode?.isFavorite ?: false

    private val effectivePositionMs: Long
        get() = (positionMs ?: (episode?.progressInSeconds?.toLong() ?: 0L) * MS_PER_SECOND).coerceAtLeast(0L)

    private val effectivePositionSeconds: Long
        get() = effectivePositionMs / MS_PER_SECOND

    val playedDuration
        get() =
            if (episode?.isCompleted == true) {
                totalDuration ?: Duration.ZERO
            } else {
                effectivePositionSeconds.seconds
            }

    val remainingDuration
        get() =
            if (episode?.isCompleted == true) {
                Duration.ZERO
            } else {
                episode?.duration?.let { duration ->
                    (duration.toLong() - effectivePositionSeconds).coerceAtLeast(0L).seconds
                }
            }

    val progress
        get() =
            tempPlayProgress
                ?: if (episode?.isCompleted == true) {
                    1f
                } else {
                    val durationMs = (episode?.duration?.toFloat() ?: 1f).coerceAtLeast(1f) * MS_PER_SECOND
                    effectivePositionMs
                        .toFloat()
                        .div(durationMs)
                        .coerceIn(0f, 1f)
                }

    val hasEverBeenPlayed
        get() = episode?.id != null

    val totalDuration
        get() = episode?.duration?.seconds

    companion object {
        private const val MS_PER_SECOND = 1_000L
    }
}
