package com.ramitsuri.podcasts.android.ui.components

import com.ramitsuri.podcasts.android.R
import com.ramitsuri.podcasts.model.DownloadStatus
import com.ramitsuri.podcasts.model.Episode
import kotlin.test.Test
import kotlin.test.assertEquals

class EpisodeControlsStateTest {
    @Test
    fun `resolveQueueButtonState distinguishes not-in-queue and in-queue positions`() {
        assertEquals(
            QueueButtonState.NotInQueue(
                contentDescriptionRes = R.string.episode_controller_add_to_queue,
            ),
            resolveQueueButtonState(queuePosition = Episode.NOT_IN_QUEUE),
        )
        assertEquals(
            QueueButtonState.InQueue(
                contentDescriptionRes = R.string.episode_controller_remove_from_queue,
            ),
            resolveQueueButtonState(queuePosition = 0),
        )
        assertEquals(
            QueueButtonState.InQueue(
                contentDescriptionRes = R.string.episode_controller_remove_from_queue,
            ),
            resolveQueueButtonState(queuePosition = 3),
        )
    }

    @Test
    fun `resolveDownloadButtonState maps all DownloadStatus values and clamps progress`() {
        assertEquals(
            DownloadButtonState.NotDownloaded(
                contentDescriptionRes = R.string.episode_controller_download,
            ),
            resolveDownloadButtonState(DownloadStatus.NOT_DOWNLOADED, downloadProgress = 0.0),
        )
        assertEquals(
            DownloadButtonState.QueuedOrPaused(
                contentDescriptionRes = R.string.episode_controller_queued,
            ),
            resolveDownloadButtonState(DownloadStatus.QUEUED, downloadProgress = 0.0),
        )
        assertEquals(
            DownloadButtonState.QueuedOrPaused(
                contentDescriptionRes = R.string.episode_controller_queued,
            ),
            resolveDownloadButtonState(DownloadStatus.PAUSED, downloadProgress = 0.4),
        )
        assertEquals(
            DownloadButtonState.Downloading(
                progress = 0.65f,
                percent = 65,
                contentDescriptionRes = R.string.episode_controller_downloading,
            ),
            resolveDownloadButtonState(DownloadStatus.DOWNLOADING, downloadProgress = 0.65),
        )
        assertEquals(
            DownloadButtonState.Downloading(
                progress = 1f,
                percent = 100,
                contentDescriptionRes = R.string.episode_controller_downloading,
            ),
            resolveDownloadButtonState(DownloadStatus.DOWNLOADING, downloadProgress = 1.5),
        )
        assertEquals(
            DownloadButtonState.Downloaded(
                contentDescriptionRes = R.string.episode_controller_remove_download,
            ),
            resolveDownloadButtonState(DownloadStatus.DOWNLOADED, downloadProgress = 1.0),
        )
    }

    @Test
    fun `resolveEpisodeOverflowActions emits expected menu items and notification journal option`() {
        assertEquals(
            listOf(
                EpisodeOverflowAction.MarkFavorite(R.string.episode_controller_mark_favorite),
                EpisodeOverflowAction.MarkPlayed(R.string.episode_controller_mark_played),
                EpisodeOverflowAction.Share(R.string.episode_controller_share),
            ),
            resolveEpisodeOverflowActions(
                isFavorite = false,
                isCompleted = false,
                hasShareInfo = true,
                allowSharingToNotificationJournal = false,
            ),
        )

        assertEquals(
            listOf(
                EpisodeOverflowAction.MarkNotFavorite(R.string.episode_controller_mark_not_favorite),
                EpisodeOverflowAction.MarkNotPlayed(R.string.episode_controller_mark_not_played),
                EpisodeOverflowAction.Share(R.string.episode_controller_share),
                EpisodeOverflowAction.ShareNotificationJournal(
                    R.string.episode_controller_share_notification_journal,
                ),
            ),
            resolveEpisodeOverflowActions(
                isFavorite = true,
                isCompleted = true,
                hasShareInfo = true,
                allowSharingToNotificationJournal = true,
            ),
        )

        assertEquals(
            listOf(
                EpisodeOverflowAction.MarkFavorite(R.string.episode_controller_mark_favorite),
                EpisodeOverflowAction.MarkPlayed(R.string.episode_controller_mark_played),
            ),
            resolveEpisodeOverflowActions(
                isFavorite = false,
                isCompleted = false,
                hasShareInfo = false,
                allowSharingToNotificationJournal = true,
            ),
        )
    }
}
