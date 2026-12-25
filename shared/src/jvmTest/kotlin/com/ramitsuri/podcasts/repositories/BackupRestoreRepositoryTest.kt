package com.ramitsuri.podcasts.repositories

import com.ramitsuri.podcasts.BaseTest
import com.ramitsuri.podcasts.database.dao.interfaces.PodcastsDao
import kotlinx.coroutines.runBlocking
import org.koin.test.get
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BackupRestoreRepositoryTest : BaseTest() {
    @Test
    fun `round-trips newEpisodesSince through backup and restore`() =
        runBlocking {
            val podcastsDao = get<PodcastsDao>()
            val podcastsRepository = get<PodcastsRepository>()
            val backupRestoreRepository = get<BackupRestoreRepository>()

            podcastsDao.insert(
                listOf(
                    podcast(id = 1L, subscribed = true).copy(newEpisodesSince = 1_700_000_123L),
                    podcast(id = 2L, subscribed = true).copy(newEpisodesSince = null),
                ),
            )

            val backupBytes = backupRestoreRepository.getBackupData()

            podcastsDao.clearNewEpisodesSince(1L)
            podcastsDao.setNewEpisodesSince(2L, 1_700_000_999L)
            assertNull(podcastsRepository.get(1L)?.newEpisodesSince)
            assertEquals(1_700_000_999L, podcastsRepository.get(2L)?.newEpisodesSince)

            backupRestoreRepository.restoreBackupData(backupBytes)

            val restored1 = podcastsRepository.get(1L)
            val restored2 = podcastsRepository.get(2L)
            assertEquals(1_700_000_123L, restored1?.newEpisodesSince)
            assertTrue(restored1?.hasNewEpisodes == true)
            assertNull(restored2?.newEpisodesSince)
            assertFalse(restored2?.hasNewEpisodes == true)
        }

    @Test
    fun `restores legacy backup with hasNewEpisodes and defaults newEpisodesSince to null`() =
        runBlocking {
            val podcastsRepository = get<PodcastsRepository>()
            val backupRestoreRepository = get<BackupRestoreRepository>()

            val legacyBackupJson =
                """
                {
                  "version": 1,
                  "podcasts": [
                    {
                      "id": 10,
                      "guid": "guid-10",
                      "title": "Legacy Show",
                      "description": "",
                      "author": "Author",
                      "owner": "Owner",
                      "url": "https://example.com/feed.xml",
                      "link": "https://example.com",
                      "image": "",
                      "artwork": "",
                      "explicit": false,
                      "episodeCount": 5,
                      "categories": []
                    }
                  ],
                  "podcastAdditionalInfo": [
                    {
                      "id": 10,
                      "subscribed": true,
                      "autoDownloadEpisodes": false,
                      "newEpisodeNotification": false,
                      "subscribedDate": null,
                      "hasNewEpisodes": true,
                      "autoAddToQueue": false,
                      "showCompletedEpisodes": true,
                      "episodeSortOrder": "DATE_PUBLISHED_DESC"
                    }
                  ],
                  "episodes": [],
                  "episodeAdditionalInfo": [],
                  "sessionActions": [],
                  "categories": [],
                  "prefs": []
                }
                """.trimIndent()

            backupRestoreRepository.restoreBackupData(legacyBackupJson.encodeToByteArray())

            val restored = podcastsRepository.get(10L)
            assertEquals("Legacy Show", restored?.title)
            assertNull(restored?.newEpisodesSince)
            assertFalse(restored?.hasNewEpisodes == true)
        }
}
