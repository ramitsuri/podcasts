package com.ramitsuri.podcasts.repositories

import com.ramitsuri.podcasts.BaseTest
import com.ramitsuri.podcasts.database.dao.interfaces.EpisodesDao
import com.ramitsuri.podcasts.database.dao.interfaces.PodcastsDao
import com.ramitsuri.podcasts.database.dao.interfaces.SessionActionDao
import com.ramitsuri.podcasts.model.Action
import com.ramitsuri.podcasts.model.SessionAction
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.Month
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.koin.test.get
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class SessionHistoryRepositoryTest : BaseTest() {
    private val timeZone = TimeZone.of("America/New_York")

    @Test
    fun getEpisodes_returnsEpisodesWhereBothPodcastIdAndEpisodeIdMatch() =
        runBlocking {
            // Arrange
            insertSessionAction(
                podcastId = 1,
                episodeId = "P1-E1",
            )
            insertSessionAction(
                podcastId = 1,
                episodeId = "P1-E2",
            )
            insertSessionAction(
                podcastId = 2,
                episodeId = "P2-E1",
            )

            // Act
            val episodeIds =
                get<SessionHistoryRepository>()
                    .getEpisodes(episodeIds = listOf("P1-E1", "P2-E1"), podcastIds = listOf(1))
                    .map { it.episodeId }

            // Assert
            assertEquals(listOf("P1-E1"), episodeIds)
        }

    @Test
    fun getEpisodeHistory_shouldMerge_ifConsecutiveAndSameDay() =
        runBlocking {
            // Arrange
            val baseDateTime = LocalDateTime.parse("2024-01-01T12:00:00")
            insertSessionAction("P1-E1", 1, "s1", Action.START, baseDateTime)
            insertSessionAction("P1-E1", 1, "s2", Action.START, baseDateTime.plus(1.seconds))

            // Act
            val history = getHistory()

            // Assert
            assertEquals(listOf("P1-E1"), history.map { it.episodeId })
        }

    @Test
    fun getEpisodeHistory_shouldNotMergeConsecutiveEpisodes_ifNotSameDay() =
        runBlocking {
            // Arrange
            val baseDateTime = LocalDateTime.parse("2024-01-01T12:00:00")
            insertSessionAction("P1-E1", 1, "s1", Action.START, baseDateTime)
            insertSessionAction("P1-E1", 1, "s2", Action.START, baseDateTime.plus(1.days))

            // Act
            val history = getHistory()

            // Assert
            assertEquals(listOf("P1-E1", "P1-E1"), history.map { it.episodeId })
        }

    @Test
    fun getEpisodeHistory_shouldNotMerge_ifNotConsecutive() =
        runBlocking {
            // Arrange
            val baseDateTime = LocalDateTime.parse("2024-01-01T12:00:00")
            insertSessionAction("P1-E1", 1, "s1", Action.START, baseDateTime)
            insertSessionAction("P1-E2", 1, "s1", Action.START, baseDateTime.plus(1.seconds))
            insertSessionAction("P1-E1", 1, "s2", Action.START, baseDateTime.plus(2.seconds))

            // Act
            val history = getHistory()

            // Assert
            assertEquals(listOf("P1-E1", "P1-E2", "P1-E1"), history.map { it.episodeId })
        }

    @Test
    fun hasSessionsForYear_returnsFalse_whenOnlyPriorYearSessionsExist() =
        runBlocking {
            insertPairedSession(
                episodeId = "P1-E1",
                podcastId = 1,
                sessionId = "s1",
                start = LocalDateTime.parse("2025-06-15T10:00:00"),
                end = LocalDateTime.parse("2025-06-15T10:30:00"),
            )

            assertFalse(get<SessionHistoryRepository>().hasSessionsForYear(2026, timeZone).first())
        }

    @Test
    fun hasSessionsForYear_returnsFalse_whenOnlyUnpairedActionsExist() =
        runBlocking {
            insertSessionAction(
                episodeId = "P1-E1",
                podcastId = 1,
                sessionId = "s1",
                action = Action.START,
                date = LocalDateTime.parse("2026-06-15T10:00:00"),
            )
            insertSessionAction(
                episodeId = "P1-E1",
                podcastId = 1,
                sessionId = "s2",
                action = Action.STOP,
                date = LocalDateTime.parse("2026-06-15T10:30:00"),
            )

            assertFalse(get<SessionHistoryRepository>().hasSessionsForYear(2026, timeZone).first())
        }

    @Test
    fun hasSessionsForYear_returnsFalse_whenSessionEndsAtYearStart() =
        runBlocking {
            insertPairedSession(
                episodeId = "P1-E1",
                podcastId = 1,
                sessionId = "s1",
                start = LocalDateTime.parse("2025-12-31T23:50:00"),
                end = LocalDateTime.parse("2026-01-01T00:00:00"),
            )

            assertFalse(get<SessionHistoryRepository>().hasSessionsForYear(2026, timeZone).first())
        }

    @Test
    fun hasSessionsForYear_returnsTrue_whenCrossYearSessionOverlapsTargetYear() =
        runBlocking {
            insertPairedSession(
                episodeId = "P1-E1",
                podcastId = 1,
                sessionId = "s1",
                start = LocalDateTime.parse("2025-12-31T23:50:00"),
                end = LocalDateTime.parse("2026-01-01T00:10:00"),
            )

            assertTrue(get<SessionHistoryRepository>().hasSessionsForYear(2026, timeZone).first())
        }

    @Test
    fun hasSessionsForYear_returnsFalse_whenUnpairedActionSharesSessionIdWithPriorYearPair() =
        runBlocking {
            insertPairedSession(
                episodeId = "P1-E1",
                podcastId = 1,
                sessionId = "s1",
                start = LocalDateTime.parse("2025-12-31T23:00:00"),
                end = LocalDateTime.parse("2025-12-31T23:30:00"),
            )
            insertSessionAction(
                episodeId = "P1-E1",
                podcastId = 1,
                sessionId = "s1",
                action = Action.START,
                date = LocalDateTime.parse("2026-06-15T10:00:00"),
            )

            assertFalse(get<SessionHistoryRepository>().hasSessionsForYear(2026, timeZone).first())
        }

    @Test
    fun hasSessionsForYear_returnsFalse_whenStopPrecedesStartInSameSession() =
        runBlocking {
            insertSessionAction(
                episodeId = "P1-E1",
                podcastId = 1,
                sessionId = "s1",
                action = Action.STOP,
                date = LocalDateTime.parse("2026-06-15T10:00:00"),
            )
            insertSessionAction(
                episodeId = "P1-E1",
                podcastId = 1,
                sessionId = "s1",
                action = Action.START,
                date = LocalDateTime.parse("2026-06-15T10:30:00"),
            )

            assertFalse(get<SessionHistoryRepository>().hasSessionsForYear(2026, timeZone).first())
        }

    @Test
    fun hasSessionsForYear_returnsFalse_whenSessionHasZeroDuration() =
        runBlocking {
            val instant = LocalDateTime.parse("2026-06-15T10:00:00")
            insertPairedSession(
                episodeId = "P1-E1",
                podcastId = 1,
                sessionId = "s1",
                start = instant,
                end = instant,
            )

            assertFalse(get<SessionHistoryRepository>().hasSessionsForYear(2026, timeZone).first())
        }

    @Test
    fun hasSessionsForYear_returnsFalse_whenActionsDifferOnPodcastOrEpisodeId() =
        runBlocking {
            insertSessionAction(
                episodeId = "P1-E1",
                podcastId = 1,
                sessionId = "s1",
                action = Action.START,
                date = LocalDateTime.parse("2026-06-15T10:00:00"),
            )
            insertSessionAction(
                episodeId = "P1-E2",
                podcastId = 1,
                sessionId = "s1",
                action = Action.STOP,
                date = LocalDateTime.parse("2026-06-15T10:15:00"),
            )
            insertSessionAction(
                episodeId = "P1-E3",
                podcastId = 1,
                sessionId = "s1",
                action = Action.START,
                date = LocalDateTime.parse("2026-06-15T11:00:00"),
            )
            insertSessionAction(
                episodeId = "P1-E3",
                podcastId = 2,
                sessionId = "s1",
                action = Action.STOP,
                date = LocalDateTime.parse("2026-06-15T11:15:00"),
            )

            assertFalse(get<SessionHistoryRepository>().hasSessionsForYear(2026, timeZone).first())
        }

    @Test
    fun hasSessionsForYear_returnsFalse_whenSessionStartsAtOrAfterYearEnd() =
        runBlocking {
            insertPairedSession(
                episodeId = "P1-E1",
                podcastId = 1,
                sessionId = "s1",
                start = LocalDateTime.parse("2027-01-01T00:00:00"),
                end = LocalDateTime.parse("2027-01-01T00:30:00"),
            )

            assertFalse(get<SessionHistoryRepository>().hasSessionsForYear(2026, timeZone).first())
        }

    @Test
    fun hasSessionsForYear_returnsTrue_whenSessionSpansYearEndIntoNextYear() =
        runBlocking {
            insertPairedSession(
                episodeId = "P1-E1",
                podcastId = 1,
                sessionId = "s1",
                start = LocalDateTime.parse("2026-12-31T23:50:00"),
                end = LocalDateTime.parse("2027-01-01T00:10:00"),
            )

            assertTrue(get<SessionHistoryRepository>().hasSessionsForYear(2026, timeZone).first())
        }

    @Test
    fun hasSessionsForYear_returnsTrue_whenMultiplePairsExistAcrossYearsInSameSession() =
        runBlocking {
            insertPairedSession(
                episodeId = "P1-E1",
                podcastId = 1,
                sessionId = "s1",
                start = LocalDateTime.parse("2025-12-31T23:00:00"),
                end = LocalDateTime.parse("2025-12-31T23:30:00"),
            )
            insertPairedSession(
                episodeId = "P1-E1",
                podcastId = 1,
                sessionId = "s1",
                start = LocalDateTime.parse("2026-06-15T10:00:00"),
                end = LocalDateTime.parse("2026-06-15T10:20:00"),
            )

            assertTrue(get<SessionHistoryRepository>().hasSessionsForYear(2026, timeZone).first())
        }

    @Test
    fun hasSessionsForYear_respectsTimezoneBoundaries() =
        runBlocking {
            // 2026-01-01T04:30Z..04:45Z is 2025-12-31T23:30..23:45 in America/New_York (UTC-5)
            get<PodcastsDao>().insert(listOf(podcast(id = 1, subscribed = true)))
            get<EpisodesDao>().insert(listOf(episode(id = "P1-E1", podcastId = 1)))
            get<SessionActionDao>().insert(
                SessionAction(
                    sessionId = "s1",
                    podcastId = 1,
                    episodeId = "P1-E1",
                    time = Instant.parse("2026-01-01T04:30:00Z"),
                    action = Action.START,
                    playbackSpeed = 1.0f,
                ),
            )
            get<SessionActionDao>().insert(
                SessionAction(
                    sessionId = "s1",
                    podcastId = 1,
                    episodeId = "P1-E1",
                    time = Instant.parse("2026-01-01T04:45:00Z"),
                    action = Action.STOP,
                    playbackSpeed = 1.0f,
                ),
            )

            val repository = get<SessionHistoryRepository>()
            assertTrue(repository.hasSessionsForYear(2026, TimeZone.UTC).first())
            assertFalse(repository.hasSessionsForYear(2026, timeZone).first())
            assertTrue(repository.hasSessionsForYear(2025, timeZone).first())
        }

    @Test
    fun hasSessionsForYear_reactivelyEmitsTrueWhenMatchingStopIsInserted() =
        runBlocking {
            val repository = get<SessionHistoryRepository>()
            val emissions = mutableListOf<Boolean>()
            val collector =
                launch {
                    repository.hasSessionsForYear(2026, timeZone).collect {
                        emissions.add(it)
                    }
                }

            withTimeout(5.seconds) {
                while (emissions.isEmpty()) {
                    kotlinx.coroutines.delay(10)
                }
            }
            assertEquals(listOf(false), emissions)

            insertSessionAction(
                episodeId = "P1-E1",
                podcastId = 1,
                sessionId = "s1",
                action = Action.START,
                date = LocalDateTime.parse("2026-06-15T10:00:00"),
            )
            kotlinx.coroutines.delay(50)
            assertFalse(emissions.last())

            insertSessionAction(
                episodeId = "P1-E1",
                podcastId = 1,
                sessionId = "s1",
                action = Action.STOP,
                date = LocalDateTime.parse("2026-06-15T10:20:00"),
            )
            withTimeout(5.seconds) {
                while (emissions.last() != true) {
                    kotlinx.coroutines.delay(10)
                }
            }
            assertTrue(emissions.last())
            collector.cancel()
        }

    @Test
    fun getReview_returnsNull_whenNoSessionsOverlapTargetYear() =
        runBlocking {
            insertPairedSession(
                episodeId = "P1-E1",
                podcastId = 1,
                sessionId = "s1",
                start = LocalDateTime.parse("2025-12-31T23:50:00"),
                end = LocalDateTime.parse("2026-01-01T00:00:00"),
            )

            assertNull(get<SessionHistoryRepository>().getReview(2026, timeZone))
        }

    @Test
    fun getReview_scopesAnnualMetricsToYearAndKeepsAllTimeListeningSince() =
        runBlocking {
            // 2025 sessions (podcast 1 has more total time all-time, should be excluded from 2026 stats)
            insertPairedSession(
                episodeId = "P1-E0",
                podcastId = 1,
                sessionId = "s-2025",
                start = LocalDateTime.parse("2025-03-15T09:00:00"),
                end = LocalDateTime.parse("2025-03-15T11:00:00"),
            )
            // Session ending exactly at 2026-01-01T00:00:00 should be excluded from 2026
            insertPairedSession(
                episodeId = "P1-E-boundary",
                podcastId = 1,
                sessionId = "s-boundary",
                start = LocalDateTime.parse("2025-12-31T23:40:00"),
                end = LocalDateTime.parse("2026-01-01T00:00:00"),
            )
            // Cross-year session into 2026-01-01: contributes 10 min to 2026 for podcast 1
            insertPairedSession(
                episodeId = "P1-E1",
                podcastId = 1,
                sessionId = "s-jan1",
                start = LocalDateTime.parse("2025-12-31T23:50:00"),
                end = LocalDateTime.parse("2026-01-01T00:10:00"),
            )
            // In-year session for podcast 2: 20 min on 2026-05-10
            insertPairedSession(
                episodeId = "P2-E1",
                podcastId = 2,
                sessionId = "s-may10",
                start = LocalDateTime.parse("2026-05-10T12:00:00"),
                end = LocalDateTime.parse("2026-05-10T12:20:00"),
                playbackSpeed = 1.5f,
            )

            val review = get<SessionHistoryRepository>().getReview(2026, timeZone)

            assertNotNull(review)
            assertEquals(LocalDateTime.parse("2025-03-15T09:00:00"), review.listeningSince)
            assertEquals(listOf(2L, 1L), review.mostListenedToPodcasts)
            assertEquals(30.minutes, review.totalDurationListened)
            assertEquals(40.minutes, review.totalConsumedDuration)
            assertEquals(2, review.totalEpisodesListened)
            assertEquals(LocalDate(2026, 5, 10), review.mostListenedDate.date)
            assertEquals(20.minutes, review.mostListenedDate.duration)
            assertEquals(Month.MAY, review.mostListenedMonth.month)
            assertEquals(20.minutes, review.mostListenedMonth.duration)
        }

    @Test
    fun getReview_clipsDec31CrossYearSessionWithExactDurationParity() =
        runBlocking {
            insertPairedSession(
                episodeId = "P1-E1",
                podcastId = 1,
                sessionId = "s-dec31",
                start = LocalDateTime.parse("2026-12-31T23:45:00"),
                end = LocalDateTime.parse("2027-01-01T00:10:00"),
            )

            val review = get<SessionHistoryRepository>().getReview(2026, timeZone)

            assertNotNull(review)
            assertEquals(15.minutes, review.totalDurationListened)
            assertEquals(LocalDate(2026, 12, 31), review.mostListenedDate.date)
            assertEquals(review.totalDurationListened, review.mostListenedDate.duration)
        }

    @Suppress("LongParameterList")
    private suspend fun insertPairedSession(
        episodeId: String,
        podcastId: Long,
        sessionId: String,
        start: LocalDateTime,
        end: LocalDateTime,
        playbackSpeed: Float = 1.0f,
    ) {
        insertSessionAction(
            episodeId = episodeId,
            podcastId = podcastId,
            sessionId = sessionId,
            action = Action.START,
            date = start,
            playbackSpeed = playbackSpeed,
        )
        insertSessionAction(
            episodeId = episodeId,
            podcastId = podcastId,
            sessionId = sessionId,
            action = Action.STOP,
            date = end,
            playbackSpeed = playbackSpeed,
        )
    }

    @Suppress("LongParameterList")
    private suspend fun insertSessionAction(
        episodeId: String,
        podcastId: Long,
        sessionId: String = "s1",
        action: Action = Action.STOP,
        date: LocalDateTime = LocalDateTime.parse("2024-01-01T12:00:00"),
        playbackSpeed: Float = 0.0f,
    ) {
        get<PodcastsDao>().insert(listOf(podcast(id = podcastId, subscribed = true)))

        get<EpisodesDao>().insert(listOf(episode(id = episodeId, podcastId = podcastId)))

        get<SessionActionDao>().insert(
            SessionAction(
                sessionId = sessionId,
                podcastId = podcastId,
                episodeId = episodeId,
                time = date.toInstant(timeZone),
                action = action,
                playbackSpeed = playbackSpeed,
            ),
        )
    }

    private fun LocalDateTime.plus(duration: Duration): LocalDateTime {
        return this.toInstant(timeZone).plus(duration).toLocalDateTime(timeZone)
    }

    private suspend fun getHistory() = get<SessionHistoryRepository>().getEpisodeHistory(timeZone).first()
}
