package com.ramitsuri.podcasts.database

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.ramitsuri.podcasts.BaseTest
import com.ramitsuri.podcasts.PodcastsDatabase
import com.ramitsuri.podcasts.database.dao.interfaces.PodcastsDao
import kotlinx.coroutines.runBlocking
import org.koin.test.get
import java.nio.file.Files
import java.nio.file.Paths
import java.nio.file.StandardCopyOption
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

class PodcastsDaoNewEpisodesSinceTest : BaseTest() {
    @Test
    fun `setNewEpisodesSince keeps earliest non-null timestamp`() =
        runBlocking {
            val dao = get<PodcastsDao>()
            dao.insert(listOf(podcast(id = 1L, subscribed = true)))
            assertNull(dao.get(1L)?.newEpisodesSince)

            dao.setNewEpisodesSince(id = 1L, newEpisodesSince = 2_000L)
            assertEquals(2_000L, dao.get(1L)?.newEpisodesSince)

            dao.setNewEpisodesSince(id = 1L, newEpisodesSince = 3_000L)
            assertEquals(2_000L, dao.get(1L)?.newEpisodesSince)

            dao.setNewEpisodesSince(id = 1L, newEpisodesSince = 1_500L)
            assertEquals(1_500L, dao.get(1L)?.newEpisodesSince)
        }

    @Test
    fun `clearNewEpisodesSince clears unconditionally`() =
        runBlocking {
            val dao = get<PodcastsDao>()
            dao.insert(listOf(podcast(id = 1L, subscribed = true).copy(newEpisodesSince = 2_000L)))

            dao.clearNewEpisodesSince(id = 1L)
            assertNull(dao.get(1L)?.newEpisodesSince)
        }

    @Test
    fun `clearNewEpisodesSinceIfSeen clears only when episode is at or after threshold`() =
        runBlocking {
            val dao = get<PodcastsDao>()
            dao.insert(listOf(podcast(id = 1L, subscribed = true).copy(newEpisodesSince = 2_000L)))

            dao.clearNewEpisodesSinceIfSeen(id = 1L, episodeDatePublished = 1_999L)
            assertEquals(2_000L, dao.get(1L)?.newEpisodesSince)

            dao.clearNewEpisodesSinceIfSeen(id = 1L, episodeDatePublished = 2_000L)
            assertNull(dao.get(1L)?.newEpisodesSince)

            dao.setNewEpisodesSince(id = 1L, newEpisodesSince = 2_000L)
            dao.clearNewEpisodesSinceIfSeen(id = 1L, episodeDatePublished = 2_500L)
            assertNull(dao.get(1L)?.newEpisodesSince)

            dao.clearNewEpisodesSinceIfSeen(id = 1L, episodeDatePublished = 3_000L)
            assertNull(dao.get(1L)?.newEpisodesSince)
        }

    @Test
    fun `getAllSubscribed orders non-null newEpisodesSince first then subscribedDate asc`() =
        runBlocking {
            val dao = get<PodcastsDao>()
            dao.insert(
                listOf(
                    podcast(id = 1L, subscribed = true).copy(
                        subscribedDate = Instant.fromEpochSeconds(100),
                        newEpisodesSince = null,
                    ),
                    podcast(id = 2L, subscribed = true).copy(
                        subscribedDate = Instant.fromEpochSeconds(300),
                        newEpisodesSince = 500L,
                    ),
                    podcast(id = 3L, subscribed = true).copy(
                        subscribedDate = Instant.fromEpochSeconds(200),
                        newEpisodesSince = 900L,
                    ),
                    podcast(id = 4L, subscribed = true).copy(
                        subscribedDate = Instant.fromEpochSeconds(50),
                        newEpisodesSince = null,
                    ),
                ),
            )

            assertEquals(listOf(3L, 2L, 4L, 1L), dao.getAllSubscribed().map { it.id })
        }

    @Test
    fun `migration 8 to 9 maps hasNewEpisodes 1 to 0 and 0 to null`() {
        val tempDb = Files.createTempFile("migration-8-to-9-", ".db")
        try {
            val sourceDb = Paths.get("src/commonMain/sqldelight/databases/8.db")
            Files.copy(sourceDb, tempDb, StandardCopyOption.REPLACE_EXISTING)
            val driver = JdbcSqliteDriver("jdbc:sqlite:${tempDb.toAbsolutePath()}")
            try {
                driver.execute(
                    identifier = null,
                    sql =
                        """
                        INSERT INTO PodcastEntity(id, guid, title, description, author, owner, url, link, image, artwork, explicit, episodeCount, categories)
                        VALUES
                            (1, 'g1', 'With New', '', '', '', '', '', '', '', 0, 1, ''),
                            (2, 'g2', 'Without New', '', '', '', '', '', '', '', 0, 1, '');
                        """.trimIndent(),
                    parameters = 0,
                )
                driver.execute(
                    identifier = null,
                    sql =
                        """
                        INSERT INTO PodcastAdditionalInfoEntity(id, subscribed, autoDownloadEpisodes, newEpisodeNotification, subscribedDate, hasNewEpisodes, autoAddToQueue, showCompletedEpisodes, episodeSortOrder)
                        VALUES
                            (1, 1, 0, 0, 100, 1, 0, 1, 0),
                            (2, 1, 0, 0, 200, 0, 0, 1, 0);
                        """.trimIndent(),
                    parameters = 0,
                )

                PodcastsDatabase.Schema.migrate(driver, oldVersion = 8, newVersion = 9)

                val migrated =
                    driver.executeQuery(
                        identifier = null,
                        sql =
                            """
                            SELECT id, newEpisodesSince
                            FROM dbPodcast
                            WHERE subscribed = 1
                            ORDER BY (newEpisodesSince IS NOT NULL) DESC, subscribedDate ASC
                            """.trimIndent(),
                        mapper = { cursor ->
                            val rows = mutableListOf<Pair<Long, Long?>>()
                            while (cursor.next().value) {
                                rows.add(cursor.getLong(0)!! to cursor.getLong(1))
                            }
                            QueryResult.Value(rows)
                        },
                        parameters = 0,
                    ).value
                assertEquals(listOf(1L to 0L, 2L to null), migrated)
            } finally {
                driver.close()
            }
        } finally {
            Files.deleteIfExists(tempDb)
        }
    }
}
