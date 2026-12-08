package com.ramitsuri.podcasts.android.media

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import com.ramitsuri.podcasts.model.DownloadStatus
import com.ramitsuri.podcasts.model.Episode
import com.ramitsuri.podcasts.player.ExternalPlayPreparation
import androidx.media3.common.Player
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Instant

class ExternalPlaybackHandlerTest {
    @Test
    fun `onSetMediaItems passes already-resolved items through unchanged without calling coordinator`() =
        runTest {
            var prepareExternalPlayCalled = false
            var flushCalled = false
            var clearPlayedEpisodeCalled = false
            var preparedEpisodeUpdated = false
            val resolvedItem = MediaItem.Builder().setMediaId("ep-1").build()
            val handler =
                ExternalPlaybackHandler(
                    getEpisode = { error("Should not query episode for resolved item") },
                    prepareExternalPlay = {
                        prepareExternalPlayCalled = true
                        null
                    },
                    flushOutgoingProgress = { _, _ -> flushCalled = true },
                    clearPlayedEpisodeId = { clearPlayedEpisodeCalled = true },
                    onEpisodePrepared = { preparedEpisodeUpdated = true },
                    buildMediaItem = { error("Should not rebuild resolved item") },
                    getPlayerSnapshot = { PlayerSnapshot() },
                    isItemResolved = { it === resolvedItem },
                )

            val result =
                handler.onSetMediaItems(
                    mediaItems = listOf(resolvedItem),
                    startIndex = 0,
                    startPositionMs = 45_000L,
                )

            assertEquals(1, result.mediaItems.size)
            assertSame(resolvedItem, result.mediaItems.single())
            assertEquals(0, result.startIndex)
            assertEquals(45_000L, result.startPositionMs)
            assertFalse(prepareExternalPlayCalled)
            assertFalse(flushCalled)
            assertFalse(clearPlayedEpisodeCalled)
            assertFalse(preparedEpisodeUpdated)
        }

    @Test
    fun `onAddMediaItems passes already-resolved items through unchanged without calling coordinator`() =
        runTest {
            var prepareExternalPlayCalled = false
            val resolvedItem = MediaItem.Builder().setMediaId("ep-1").build()
            val handler =
                ExternalPlaybackHandler(
                    getEpisode = { error("Should not query episode for resolved item") },
                    prepareExternalPlay = {
                        prepareExternalPlayCalled = true
                        null
                    },
                    flushOutgoingProgress = { _, _ -> },
                    clearPlayedEpisodeId = {},
                    onEpisodePrepared = {},
                    buildMediaItem = { error("Should not rebuild resolved item") },
                    getPlayerSnapshot = { PlayerSnapshot() },
                    isItemResolved = { it === resolvedItem },
                )

            val result = handler.onAddMediaItems(listOf(resolvedItem))

            assertEquals(1, result.size)
            assertSame(resolvedItem, result.single())
            assertFalse(prepareExternalPlayCalled)
        }

    @Test
    fun `onSetMediaItems resolves external item by episode id and returns saved start position`() =
        runTest {
            val ep = episode(id = "ep-1", progressInSeconds = 95)
            val builtItem = MediaItem.Builder().setMediaId("ep-1").build()
            var preparedEpisode: Episode? = null
            val handler =
                createHandler(
                    episodesById = mapOf("ep-1" to ep),
                    onEpisodePrepared = { preparedEpisode = it },
                    buildMediaItem = { builtItem },
                )

            val result =
                handler.onSetMediaItems(
                    mediaItems = listOf(MediaItem.Builder().setMediaId("ep-1").build()),
                    startIndex = C.INDEX_UNSET,
                    startPositionMs = C.TIME_UNSET,
                )

            assertEquals(listOf(builtItem), result.mediaItems)
            assertEquals(0, result.startIndex)
            assertEquals(95_000L, result.startPositionMs)
            assertEquals(ep, preparedEpisode)
        }

    @Test
    fun `onSetMediaItems fails cleanly when external episode is missing or has blank enclosureUrl`() =
        runTest {
            val blankUrlEp = episode(id = "ep-blank", enclosureUrl = "  ")
            var clearCalled = false
            var preparedCalled = false
            val handler =
                createHandler(
                    episodesById = mapOf("ep-blank" to blankUrlEp),
                    clearPlayedEpisodeId = { clearCalled = true },
                    onEpisodePrepared = { preparedCalled = true },
                )

            assertFailsWith<IllegalArgumentException> {
                handler.onSetMediaItems(
                    mediaItems = listOf(MediaItem.Builder().setMediaId("missing").build()),
                    startIndex = C.INDEX_UNSET,
                    startPositionMs = C.TIME_UNSET,
                )
            }
            assertFailsWith<IllegalArgumentException> {
                handler.onSetMediaItems(
                    mediaItems = listOf(MediaItem.Builder().setMediaId("ep-blank").build()),
                    startIndex = C.INDEX_UNSET,
                    startPositionMs = C.TIME_UNSET,
                )
            }
            assertFalse(clearCalled)
            assertFalse(preparedCalled)
        }

    @Test
    fun `onAddMediaItems resolves external items by episode id and fails on missing or blank enclosureUrl`() =
        runTest {
            val ep = episode(id = "ep-1")
            val blankUrlEp = episode(id = "ep-blank", enclosureUrl = "")
            val builtItem = MediaItem.Builder().setMediaId("ep-1").build()
            var prepareCalled = false
            val handler =
                createHandler(
                    episodesById = mapOf("ep-1" to ep, "ep-blank" to blankUrlEp),
                    prepareExternalPlay = {
                        prepareCalled = true
                        null
                    },
                    buildMediaItem = { builtItem },
                )

            val resolved = handler.onAddMediaItems(listOf(MediaItem.Builder().setMediaId("ep-1").build()))
            assertEquals(listOf(builtItem), resolved)
            assertFalse(prepareCalled)

            assertFailsWith<IllegalArgumentException> {
                handler.onAddMediaItems(listOf(MediaItem.Builder().setMediaId("missing").build()))
            }
            assertFailsWith<IllegalArgumentException> {
                handler.onAddMediaItems(listOf(MediaItem.Builder().setMediaId("ep-blank").build()))
            }
        }

    @Test
    fun `switching from outgoing playing episode flushes progress clears played id and updates active episode before return`() =
        runTest {
            val ep1 = episode(id = "ep-1", progressInSeconds = 10)
            val ep2 = episode(id = "ep-2", progressInSeconds = 40)
            val events = mutableListOf<String>()
            val handler =
                createHandler(
                    episodesById = mapOf("ep-1" to ep1, "ep-2" to ep2),
                    prepareExternalPlay = { id ->
                        events.add("prepare:$id")
                        ExternalPlayPreparation(episode = ep2, wasCompleted = false)
                    },
                    flushOutgoingProgress = { id, posMs ->
                        events.add("flush:$id:$posMs")
                    },
                    clearPlayedEpisodeId = { events.add("clearPlayed") },
                    onEpisodePrepared = { ep -> events.add("active:${ep.id}") },
                    getPlayerSnapshot = {
                        PlayerSnapshot(
                            currentMediaId = "ep-1",
                            playbackState = Player.STATE_READY,
                            currentPositionMs = 54_321L,
                            isPlaying = true,
                        )
                    },
                )

            val result =
                handler.onSetMediaItems(
                    mediaItems = listOf(MediaItem.Builder().setMediaId("ep-2").build()),
                    startIndex = C.INDEX_UNSET,
                    startPositionMs = C.TIME_UNSET,
                )

            assertEquals(40_000L, result.startPositionMs)
            assertEquals(
                listOf("flush:ep-1:54321", "clearPlayed", "prepare:ep-2", "active:ep-2"),
                events,
            )
        }

    @Test
    fun `switching from idle ended or completed outgoing episode skips progress flush but clears played id`() =
        runTest {
            val ep1Completed = episode(id = "ep-1", completedAt = Instant.fromEpochSeconds(1_000L))
            val ep2 = episode(id = "ep-2", progressInSeconds = 15)
            val flushed = mutableListOf<Pair<String, Long>>()
            var clearedCount = 0

            val endedHandler =
                createHandler(
                    episodesById = mapOf("ep-1" to episode("ep-1"), "ep-2" to ep2),
                    flushOutgoingProgress = { id, pos -> flushed.add(id to pos) },
                    clearPlayedEpisodeId = { clearedCount++ },
                    getPlayerSnapshot = {
                        PlayerSnapshot(
                            currentMediaId = "ep-1",
                            playbackState = Player.STATE_ENDED,
                            currentPositionMs = 300_000L,
                            isPlaying = false,
                        )
                    },
                )
            endedHandler.onSetMediaItems(listOf(MediaItem.Builder().setMediaId("ep-2").build()), C.INDEX_UNSET, C.TIME_UNSET)

            val completedHandler =
                createHandler(
                    episodesById = mapOf("ep-1" to ep1Completed, "ep-2" to ep2),
                    flushOutgoingProgress = { id, pos -> flushed.add(id to pos) },
                    clearPlayedEpisodeId = { clearedCount++ },
                    getPlayerSnapshot = {
                        PlayerSnapshot(
                            currentMediaId = "ep-1",
                            playbackState = Player.STATE_READY,
                            currentPositionMs = 300_000L,
                            isPlaying = true,
                        )
                    },
                )
            completedHandler.onSetMediaItems(listOf(MediaItem.Builder().setMediaId("ep-2").build()), C.INDEX_UNSET, C.TIME_UNSET)

            assertTrue(flushed.isEmpty())
            assertEquals(2, clearedCount)
        }

    @Test
    fun `already loaded non-completed episode in ready or buffering preserves live currentPosition`() =
        runTest {
            val ep1 = episode(id = "ep-1", progressInSeconds = 20)
            var clearedCount = 0

            for (state in listOf(Player.STATE_READY, Player.STATE_BUFFERING)) {
                val handler =
                    createHandler(
                        episodesById = mapOf("ep-1" to ep1),
                        clearPlayedEpisodeId = { clearedCount++ },
                        getPlayerSnapshot = {
                            PlayerSnapshot(
                                currentMediaId = "ep-1",
                                playbackState = state,
                                currentPositionMs = 47_500L,
                                isPlaying = false,
                            )
                        },
                    )

                val result =
                    handler.onSetMediaItems(
                        mediaItems = listOf(MediaItem.Builder().setMediaId("ep-1").build()),
                        startIndex = C.INDEX_UNSET,
                        startPositionMs = C.TIME_UNSET,
                    )

                assertEquals(47_500L, result.startPositionMs)
            }
            assertEquals(0, clearedCount)
        }

    @Test
    fun `already loaded completed episode or idle and ended states do not preserve live currentPosition`() =
        runTest {
            val completedEp =
                episode(
                    id = "ep-completed",
                    progressInSeconds = 250,
                    completedAt = Instant.fromEpochSeconds(1_000L),
                )
            val idleEp = episode(id = "ep-idle", progressInSeconds = 35)

            val completedHandler =
                createHandler(
                    episodesById = mapOf("ep-completed" to completedEp),
                    getPlayerSnapshot = {
                        PlayerSnapshot(
                            currentMediaId = "ep-completed",
                            playbackState = Player.STATE_READY,
                            currentPositionMs = 250_000L,
                        )
                    },
                )
            val completedResult =
                completedHandler.onSetMediaItems(
                    listOf(MediaItem.Builder().setMediaId("ep-completed").build()),
                    C.INDEX_UNSET,
                    C.TIME_UNSET,
                )
            assertEquals(0L, completedResult.startPositionMs)

            val idleHandler =
                createHandler(
                    episodesById = mapOf("ep-idle" to idleEp),
                    getPlayerSnapshot = {
                        PlayerSnapshot(
                            currentMediaId = "ep-idle",
                            playbackState = Player.STATE_IDLE,
                            currentPositionMs = 300_000L,
                        )
                    },
                )
            val idleResult =
                idleHandler.onSetMediaItems(
                    listOf(MediaItem.Builder().setMediaId("ep-idle").build()),
                    C.INDEX_UNSET,
                    C.TIME_UNSET,
                )
            assertEquals(35_000L, idleResult.startPositionMs)
        }

    private fun createHandler(
        episodesById: Map<String, Episode> = emptyMap(),
        prepareExternalPlay: suspend (String) -> ExternalPlayPreparation? = { id ->
            episodesById[id]?.takeIf { it.enclosureUrl.isNotBlank() }?.let { ep ->
                ExternalPlayPreparation(
                    episode = ep.copy(completedAt = null, progressInSeconds = if (ep.isCompleted) 0 else ep.progressInSeconds),
                    wasCompleted = ep.isCompleted,
                )
            }
        },
        flushOutgoingProgress: suspend (String, Long) -> Unit = { _, _ -> },
        clearPlayedEpisodeId: () -> Unit = {},
        onEpisodePrepared: (Episode) -> Unit = {},
        buildMediaItem: (Episode) -> MediaItem = { ep -> MediaItem.Builder().setMediaId(ep.id).build() },
        getPlayerSnapshot: () -> PlayerSnapshot = { PlayerSnapshot() },
        isItemResolved: (MediaItem) -> Boolean = { false },
    ) = ExternalPlaybackHandler(
        getEpisode = { id -> episodesById[id] },
        prepareExternalPlay = prepareExternalPlay,
        flushOutgoingProgress = flushOutgoingProgress,
        clearPlayedEpisodeId = clearPlayedEpisodeId,
        onEpisodePrepared = onEpisodePrepared,
        buildMediaItem = buildMediaItem,
        getPlayerSnapshot = getPlayerSnapshot,
        isItemResolved = isItemResolved,
    )

    private fun episode(
        id: String,
        enclosureUrl: String = "https://example.com/$id.mp3",
        progressInSeconds: Int = 0,
        completedAt: Instant? = null,
    ) = Episode(
        id = id,
        podcastId = 1L,
        podcastName = "Podcast",
        podcastAuthor = "Author",
        podcastImageUrl = "https://example.com/art.png",
        podcastLink = "https://example.com",
        podcastUrl = "https://example.com/feed.xml",
        title = "Episode $id",
        description = "",
        link = "https://example.com/$id",
        enclosureUrl = enclosureUrl,
        datePublished = 0L,
        duration = 300,
        explicit = false,
        episode = 1,
        season = 1,
        progressInSeconds = progressInSeconds,
        downloadStatus = DownloadStatus.NOT_DOWNLOADED,
        downloadProgress = 0.0,
        downloadBlocked = false,
        downloadedAt = null,
        queuePosition = Episode.NOT_IN_QUEUE,
        completedAt = completedAt,
        isFavorite = false,
        needsDownload = false,
    )
}
