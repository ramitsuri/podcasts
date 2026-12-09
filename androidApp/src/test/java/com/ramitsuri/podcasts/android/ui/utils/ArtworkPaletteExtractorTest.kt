package com.ramitsuri.podcasts.android.ui.utils

import androidx.collection.LruCache
import com.ramitsuri.podcasts.android.ui.ColorSchemePair
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class ArtworkPaletteExtractorTest {
    private val testDispatcher = UnconfinedTestDispatcher()

    @Test
    fun `blank url returns null without invoking pixel loader`() =
        runTest(testDispatcher) {
            var loaderCalls = 0
            val extractor = ArtworkPaletteExtractor(dispatcher = testDispatcher)

            assertNull(extractor.extract("") { loaderCalls++; null })
            assertNull(extractor.extract("   ") { loaderCalls++; null })
            assertEquals(0, loaderCalls)
        }

    @Test
    fun `normalizes http to https and caches computed schemes`() =
        runTest(testDispatcher) {
            var loaderCalls = 0
            val greenPixels = IntArray(16) { 0xFF769900.toInt() }
            val extractor = ArtworkPaletteExtractor(dispatcher = testDispatcher)

            val first =
                extractor.extract("http://example.com/art.png") { normalizedUrl ->
                    loaderCalls++
                    assertEquals("https://example.com/art.png", normalizedUrl)
                    greenPixels
                }
            val second =
                extractor.extract("https://example.com/art.png") {
                    loaderCalls++
                    greenPixels
                }

            assertEquals(1, loaderCalls)
            assertEquals(first, second)
        }

    @Test
    fun `bounded lru cache evicts least recently used url`() =
        runTest(testDispatcher) {
            val loaded = mutableListOf<String>()
            val cache = LruCache<String, ColorSchemePair>(2)
            val extractor = ArtworkPaletteExtractor(cache = cache, dispatcher = testDispatcher)
            val pixels = IntArray(16) { 0xFF769900.toInt() }

            extractor.extract("https://example.com/a.png") { loaded.add(it); pixels }
            extractor.extract("https://example.com/b.png") { loaded.add(it); pixels }
            // Touch 'a' so 'b' becomes LRU
            extractor.extract("https://example.com/a.png") { loaded.add(it); pixels }
            // Insert 'c', evicting 'b'
            extractor.extract("https://example.com/c.png") { loaded.add(it); pixels }
            // 'a' should still be cached; 'b' should reload
            extractor.extract("https://example.com/a.png") { loaded.add(it); pixels }
            extractor.extract("https://example.com/b.png") { loaded.add(it); pixels }

            assertEquals(
                listOf(
                    "https://example.com/a.png",
                    "https://example.com/b.png",
                    "https://example.com/c.png",
                    "https://example.com/b.png",
                ),
                loaded,
            )
        }

    @Test
    fun `loader failure returns null without caching`() =
        runTest(testDispatcher) {
            var calls = 0
            val extractor = ArtworkPaletteExtractor(dispatcher = testDispatcher)
            val pixels = IntArray(16) { 0xFF769900.toInt() }

            assertNull(extractor.extract("https://example.com/art.png") { calls++; null })
            val recovered = extractor.extract("https://example.com/art.png") { calls++; pixels }

            assertEquals(2, calls)
            assertEquals(extractColorSchemesFromPixels(pixels), recovered)
        }

    @Test
    fun `extractColorSchemesFromPixels extracts distinct palette for colorful pixels and falls back for empty or gray`() {
        val fallback = colorSchemesFromSeed(BASE_SEED_COLOR_ARGB)
        assertEquals(fallback, extractColorSchemesFromPixels(intArrayOf()))

        val neutralGray = IntArray(16) { 0xFF808080.toInt() }
        assertEquals(fallback, extractColorSchemesFromPixels(neutralGray))

        val oliveGreen = IntArray(16) { 0xFF769900.toInt() }
        val extracted = extractColorSchemesFromPixels(oliveGreen)
        assertNotEquals(fallback.light.primary, extracted.light.primary)
        assertNotEquals(fallback.dark.primary, extracted.dark.primary)
    }
}
