package com.ramitsuri.podcasts.android.media

import com.ramitsuri.podcasts.model.EpisodeSortOrder
import com.ramitsuri.podcasts.model.Podcast
import kotlinx.coroutines.test.runTest
import java.io.FileNotFoundException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AlbumArtContentHandlerTest {
    private val expectedAuthority = AlbumArtContentProvider.authority("com.ramitsuri.podcasts.android.debug")

    @Test
    fun `getType returns image wildcard for valid podcast uri and null for invalid uris`() {
        assertEquals(
            "image/*",
            AlbumArtUriRouter.getType(
                uri =
                    AlbumArtRequestUri(
                        scheme = "content",
                        authority = expectedAuthority,
                        pathSegments = listOf("podcast", "42"),
                    ),
                expectedAuthority = expectedAuthority,
            ),
        )
        assertNull(
            AlbumArtUriRouter.getType(
                uri =
                    AlbumArtRequestUri(
                        scheme = "file",
                        authority = expectedAuthority,
                        pathSegments = listOf("podcast", "42"),
                    ),
                expectedAuthority = expectedAuthority,
            ),
        )
        assertNull(
            AlbumArtUriRouter.getType(
                uri =
                    AlbumArtRequestUri(
                        scheme = "content",
                        authority = "com.other.app.albumart",
                        pathSegments = listOf("podcast", "42"),
                    ),
                expectedAuthority = expectedAuthority,
            ),
        )
        assertNull(
            AlbumArtUriRouter.getType(
                uri =
                    AlbumArtRequestUri(
                        scheme = "content",
                        authority = expectedAuthority,
                        pathSegments = listOf("episode", "42"),
                    ),
                expectedAuthority = expectedAuthority,
            ),
        )
        assertNull(
            AlbumArtUriRouter.getType(
                uri =
                    AlbumArtRequestUri(
                        scheme = "content",
                        authority = expectedAuthority,
                        pathSegments = listOf("podcast", "https://evil.com/art.png"),
                    ),
                expectedAuthority = expectedAuthority,
            ),
        )
        assertNull(
            AlbumArtUriRouter.getType(
                uri =
                    AlbumArtRequestUri(
                        scheme = "content",
                        authority = expectedAuthority,
                        pathSegments = listOf("podcast", "42", "extra"),
                    ),
                expectedAuthority = expectedAuthority,
            ),
        )
        assertNull(
            AlbumArtUriRouter.getType(
                uri =
                    AlbumArtRequestUri(
                        scheme = "content",
                        authority = expectedAuthority,
                        pathSegments = listOf("podcast", "-1"),
                    ),
                expectedAuthority = expectedAuthority,
            ),
        )
    }

    @Test
    fun `openArtwork rejects non read-only modes`() =
        runTest {
            val handler = createHandler(podcasts = mapOf(1L to podcast(id = 1L)))

            listOf("w", "rw", "wa", "rwt", "").forEach { mode ->
                assertFailsWith<SecurityException> {
                    handler.openArtwork(
                        uri = podcastUri("1"),
                        mode = mode,
                        expectedAuthority = expectedAuthority,
                    )
                }
            }
        }

    @Test
    fun `openArtwork rejects invalid uri paths and missing or unavailable podcasts`() =
        runTest {
            val missingDbHandler =
                createHandler(
                    resolvePodcast = { null },
                )
            assertFailsWith<FileNotFoundException> {
                missingDbHandler.openArtwork(
                    uri = podcastUri("99"),
                    mode = "r",
                    expectedAuthority = expectedAuthority,
                )
            }

            val handler = createHandler(podcasts = mapOf(1L to podcast(id = 1L)))
            assertFailsWith<FileNotFoundException> {
                handler.openArtwork(
                    uri =
                        AlbumArtRequestUri(
                            scheme = "content",
                            authority = expectedAuthority,
                            pathSegments = listOf("url", "https://example.com/art.png"),
                        ),
                    mode = "r",
                    expectedAuthority = expectedAuthority,
                )
            }
        }

    @Test
    fun `openArtwork normalizes http artwork url and serves from disk cache without network`() =
        runTest {
            val cachedKeys = mutableListOf<String>()
            var fetchCalled = false
            val handler =
                createHandler(
                    podcasts =
                        mapOf(
                            7L to
                                podcast(
                                    id = 7L,
                                    artwork = "http://example.com/art.png",
                                    image = "https://example.com/img.png",
                                ),
                        ),
                    isOnline = { true },
                    openCached = { key ->
                        cachedKeys += key
                        if (key == "https://example.com/art.png") "fd:cached-art" else null
                    },
                    fetchAndCache = {
                        fetchCalled = true
                    },
                )

            val descriptor =
                handler.openArtwork(
                    uri = podcastUri("7"),
                    mode = "r",
                    expectedAuthority = expectedAuthority,
                )

            assertEquals("fd:cached-art", descriptor)
            assertEquals(listOf("https://example.com/art.png"), cachedKeys)
            assertFalse(fetchCalled)
        }

    @Test
    fun `openArtwork falls back from blank artwork to normalized image url`() =
        runTest {
            val cachedKeys = mutableListOf<String>()
            val handler =
                createHandler(
                    podcasts =
                        mapOf(
                            8L to podcast(id = 8L, artwork = "   ", image = "http://example.com/fallback.png"),
                        ),
                    openCached = { key ->
                        cachedKeys += key
                        if (key == "https://example.com/fallback.png") "fd:fallback" else null
                    },
                )

            val descriptor =
                handler.openArtwork(
                    uri = podcastUri("8"),
                    mode = "r",
                    expectedAuthority = expectedAuthority,
                )

            assertEquals("fd:fallback", descriptor)
            assertEquals(listOf("https://example.com/fallback.png"), cachedKeys)
        }

    @Test
    fun `openArtwork throws FileNotFoundException when both artwork and image are blank`() =
        runTest {
            var fetchCalled = false
            val handler =
                createHandler(
                    podcasts = mapOf(9L to podcast(id = 9L, artwork = "", image = "  ")),
                    isOnline = { true },
                    fetchAndCache = { fetchCalled = true },
                )

            assertFailsWith<FileNotFoundException> {
                handler.openArtwork(
                    uri = podcastUri("9"),
                    mode = "r",
                    expectedAuthority = expectedAuthority,
                )
            }
            assertFalse(fetchCalled)
        }

    @Test
    fun `openArtwork throws FileNotFoundException on cache miss when offline`() =
        runTest {
            var fetchCalled = false
            val handler =
                createHandler(
                    podcasts = mapOf(10L to podcast(id = 10L, artwork = "https://example.com/art.png")),
                    isOnline = { false },
                    openCached = { null },
                    fetchAndCache = { fetchCalled = true },
                )

            assertFailsWith<FileNotFoundException> {
                handler.openArtwork(
                    uri = podcastUri("10"),
                    mode = "r",
                    expectedAuthority = expectedAuthority,
                )
            }
            assertFalse(fetchCalled)
        }

    @Test
    fun `openArtwork fetches online when uncached and serves populated cache entry`() =
        runTest {
            val cache = mutableMapOf<String, String>()
            val fetchedKeys = mutableListOf<String>()
            val handler =
                createHandler(
                    podcasts = mapOf(11L to podcast(id = 11L, artwork = "http://example.com/uncached.png")),
                    isOnline = { true },
                    openCached = { key -> cache[key] },
                    fetchAndCache = { key ->
                        fetchedKeys += key
                        cache[key] = "fd:fetched"
                    },
                )

            val descriptor =
                handler.openArtwork(
                    uri = podcastUri("11"),
                    mode = "r",
                    expectedAuthority = expectedAuthority,
                )

            assertEquals("fd:fetched", descriptor)
            assertEquals(listOf("https://example.com/uncached.png"), fetchedKeys)
        }

    @Test
    fun `openArtwork throws FileNotFoundException when online fetch fails or times out without populating cache`() =
        runTest {
            var fetchCalled = false
            val handler =
                createHandler(
                    podcasts = mapOf(12L to podcast(id = 12L, artwork = "https://example.com/slow.png")),
                    isOnline = { true },
                    openCached = { null },
                    fetchAndCache = { fetchCalled = true },
                )

            assertFailsWith<FileNotFoundException> {
                handler.openArtwork(
                    uri = podcastUri("12"),
                    mode = "r",
                    expectedAuthority = expectedAuthority,
                )
            }
            assertTrue(fetchCalled)
        }

    private fun podcastUri(idSegment: String) =
        AlbumArtRequestUri(
            scheme = "content",
            authority = expectedAuthority,
            pathSegments = listOf("podcast", idSegment),
        )

    private fun createHandler(
        podcasts: Map<Long, Podcast> = emptyMap(),
        resolvePodcast: suspend (Long) -> Podcast? = { id -> podcasts[id] },
        isOnline: () -> Boolean = { false },
        openCached: (String) -> String? = { null },
        fetchAndCache: suspend (String) -> Unit = {},
    ): AlbumArtContentHandler<String> =
        AlbumArtContentHandler(
            resolvePodcast = resolvePodcast,
            isOnline = isOnline,
            openCached = openCached,
            fetchAndCache = fetchAndCache,
        )

    private fun podcast(
        id: Long,
        artwork: String = "https://example.com/$id/art.png",
        image: String = "https://example.com/$id/image.png",
    ) = Podcast(
        id = id,
        guid = "guid-$id",
        title = "Podcast $id",
        description = "",
        author = "Author",
        owner = "Owner",
        url = "https://example.com/$id/feed.xml",
        link = "https://example.com/$id",
        image = image,
        artwork = artwork,
        explicit = false,
        episodeCount = 10,
        categories = emptyList(),
        subscribed = true,
        autoDownloadEpisodes = false,
        newEpisodeNotifications = false,
        subscribedDate = null,
        newEpisodesSince = null,
        autoAddToQueue = false,
        showCompletedEpisodes = false,
        episodeSortOrder = EpisodeSortOrder.DATE_PUBLISHED_DESC,
    )
}
