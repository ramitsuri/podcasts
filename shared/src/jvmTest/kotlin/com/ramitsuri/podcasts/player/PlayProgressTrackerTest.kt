package com.ramitsuri.podcasts.player

import com.ramitsuri.podcasts.BaseTest
import com.ramitsuri.podcasts.database.dao.interfaces.EpisodesDao
import com.ramitsuri.podcasts.database.dao.interfaces.PodcastsDao
import com.ramitsuri.podcasts.model.Episode
import com.ramitsuri.podcasts.repositories.EpisodesRepository
import com.ramitsuri.podcasts.settings.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.koin.test.get
import org.koin.test.mock.declare
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class PlayProgressTrackerTest : BaseTest() {
    @Test
    fun twelveSecondPlaybackAndPauseWritesProgressThreeTimes() =
        runBlocking {
            val realDao = get<EpisodesDao>()
            val writeLog = mutableListOf<Pair<String, Int>>()
            declare<EpisodesDao> { RecordingProgressDao(realDao, writeLog) }

            val repository = get<EpisodesRepository>()
            val holder = get<PlaybackStateHolder>()
            val clock = FakeClock()
            insertEpisodes(episode(id = "e1", podcastId = 1).copy(duration = DURATION_SECONDS))
            repository.setCurrentlyPlayingEpisodeId("e1")
            delay(SETTLE_DELAY_MS)

            val tracker = PlayProgressTracker(repository, holder, clock)
            tracker.onPlaybackStarted("e1", 0L)

            for (second in 1..12) {
                clock.advanceBy(1.seconds)
                tracker.onProgressTick("e1", second * 1_000L)
                assertEquals(second * 1_000L, holder.positionMs.value)
            }
            tracker.flush("e1", 12_000L)

            assertEquals(
                listOf(
                    "e1" to 5,
                    "e1" to 10,
                    "e1" to 12,
                ),
                writeLog,
            )
            assertEquals(12, repository.getEpisode("e1")?.progressInSeconds)
        }

    @Test
    fun scrubWhilePausedFlushesImmediatelyAndSurvivesForceStopRehydration() =
        runBlocking {
            val repository = get<EpisodesRepository>()
            val settings = get<Settings>()
            val holder = get<PlaybackStateHolder>()
            val clock = FakeClock()
            insertEpisodes(
                episode(id = "e1", podcastId = 1).copy(
                    duration = DURATION_SECONDS,
                    progressInSeconds = 10,
                ),
            )
            repository.setCurrentlyPlayingEpisodeId("e1")
            delay(SETTLE_DELAY_MS)

            val tracker = PlayProgressTracker(repository, holder, clock)
            tracker.flush("e1", 75_000L)

            // Simulate process death / force-stop by hydrating a fresh PlaybackStateHolder from persisted storage
            val rehydratedHolder =
                PlaybackStateHolder(
                    episodesRepository = repository,
                    settings = settings,
                    coroutineScope = get<CoroutineScope>(),
                )
            delay(SETTLE_DELAY_MS)

            assertEquals(75, rehydratedHolder.state.value.activeEpisode?.progressInSeconds)
            assertEquals(75_000L, rehydratedHolder.positionMs.value)
        }

    @Test
    fun flushDeduplicatesUnchangedSecondAndAllowsScrubToZero() =
        runBlocking {
            val realDao = get<EpisodesDao>()
            val writeLog = mutableListOf<Pair<String, Int>>()
            declare<EpisodesDao> { RecordingProgressDao(realDao, writeLog) }

            val repository = get<EpisodesRepository>()
            val holder = get<PlaybackStateHolder>()
            val clock = FakeClock()
            insertEpisodes(
                episode(id = "e1", podcastId = 1).copy(
                    duration = DURATION_SECONDS,
                    progressInSeconds = 40,
                ),
            )
            val tracker = PlayProgressTracker(repository, holder, clock)

            tracker.flush("e1", 40_000L)
            tracker.flush("e1", 40_400L)
            tracker.flush("e1", 0L)

            assertEquals(
                listOf(
                    "e1" to 40,
                    "e1" to 0,
                ),
                writeLog,
            )
            assertEquals(0, repository.getEpisode("e1")?.progressInSeconds)
        }

    @Test
    fun resetClearsLastPersistedSecondSoReplayWritesAgain() =
        runBlocking {
            val realDao = get<EpisodesDao>()
            val writeLog = mutableListOf<Pair<String, Int>>()
            declare<EpisodesDao> { RecordingProgressDao(realDao, writeLog) }

            val repository = get<EpisodesRepository>()
            val holder = get<PlaybackStateHolder>()
            val clock = FakeClock()
            insertEpisodes(episode(id = "e1", podcastId = 1).copy(duration = DURATION_SECONDS))
            val tracker = PlayProgressTracker(repository, holder, clock)

            tracker.flush("e1", 5_000L)
            tracker.reset("e1")
            tracker.onPlaybackStarted("e1", 0L)
            clock.advanceBy(5.seconds)
            tracker.onProgressTick("e1", 5_000L)

            assertEquals(
                listOf(
                    "e1" to 5,
                    "e1" to 5,
                ),
                writeLog,
            )
        }

    private suspend fun insertEpisodes(vararg episodes: Episode) {
        val podcasts =
            episodes
                .distinctBy { it.podcastId }
                .map { podcast(id = it.podcastId, subscribed = false) }
        get<PodcastsDao>().insert(podcasts)
        episodes.forEach { episode ->
            get<EpisodesDao>().insert(listOf(episode))
        }
    }

    private class FakeClock(
        private var current: Instant = Instant.fromEpochSeconds(1_000L),
    ) : Clock {
        override fun now(): Instant = current

        fun advanceBy(duration: kotlin.time.Duration) {
            current += duration
        }
    }

    private class RecordingProgressDao(
        private val delegate: EpisodesDao,
        private val writeLog: MutableList<Pair<String, Int>>,
    ) : EpisodesDao by delegate {
        override suspend fun updatePlayProgress(
            id: String,
            playProgressInSeconds: Int,
        ) {
            writeLog.add(id to playProgressInSeconds)
            delegate.updatePlayProgress(id, playProgressInSeconds)
        }
    }

    companion object {
        private const val DURATION_SECONDS = 300
        private const val SETTLE_DELAY_MS = 100L
    }
}
