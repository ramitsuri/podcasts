package com.ramitsuri.podcasts.model.ui

import com.ramitsuri.podcasts.model.DownloadStatus
import com.ramitsuri.podcasts.model.Episode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class PlayerViewStateTest {
    @Test
    fun defaultsAllowSharingToNotificationJournalToFalse() {
        assertFalse(PlayerViewState().allowSharingToNotificationJournal)
    }

    @Test
    fun usesLivePositionMsForPlayedRemainingAndProgress() {
        val state =
            PlayerViewState(
                episode = testEpisode(durationSeconds = 100, progressInSeconds = 10),
                positionMs = 25_500L,
            )

        assertEquals(25.seconds, state.playedDuration)
        assertEquals(75.seconds, state.remainingDuration)
        assertEquals(0.255f, state.progress)
    }

    @Test
    fun fallsBackToEpisodeProgressWhenPositionMsIsNull() {
        val state =
            PlayerViewState(
                episode = testEpisode(durationSeconds = 100, progressInSeconds = 20),
                positionMs = null,
            )

        assertEquals(20.seconds, state.playedDuration)
        assertEquals(80.seconds, state.remainingDuration)
        assertEquals(0.2f, state.progress)
    }

    @Test
    fun completedEpisodeOverridesPositionMs() {
        val state =
            PlayerViewState(
                episode =
                    testEpisode(durationSeconds = 100, progressInSeconds = 10).copy(
                        completedAt = Instant.fromEpochSeconds(1_000L),
                    ),
                positionMs = 5_000L,
            )

        assertEquals(100.seconds, state.playedDuration)
        assertEquals(Duration.ZERO, state.remainingDuration)
        assertEquals(1f, state.progress)
    }

    private fun testEpisode(
        durationSeconds: Int,
        progressInSeconds: Int,
    ) = Episode(
        id = "e1",
        podcastId = 1L,
        podcastName = "",
        podcastAuthor = "",
        podcastImageUrl = "",
        podcastLink = "",
        podcastUrl = "",
        title = "",
        description = "",
        link = "",
        enclosureUrl = "",
        datePublished = 0L,
        duration = durationSeconds,
        explicit = false,
        episode = null,
        season = null,
        progressInSeconds = progressInSeconds,
        downloadStatus = DownloadStatus.NOT_DOWNLOADED,
        downloadProgress = 0.0,
        downloadBlocked = false,
        downloadedAt = null,
        queuePosition = Episode.NOT_IN_QUEUE,
        completedAt = null,
        isFavorite = false,
        needsDownload = false,
    )
}
