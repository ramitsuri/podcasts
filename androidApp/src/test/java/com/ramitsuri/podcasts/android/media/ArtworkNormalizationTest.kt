package com.ramitsuri.podcasts.android.media

import com.ramitsuri.podcasts.utils.normalizeImageUrl
import com.ramitsuri.podcasts.utils.normalizeImageUrlOrNull
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ArtworkNormalizationTest {
    @Test
    fun `normalizeImageUrl upgrades http scheme to https and leaves https or blank unchanged`() {
        assertEquals("https://example.com/art.png", normalizeImageUrl("http://example.com/art.png"))
        assertEquals("https://example.com/art.png", normalizeImageUrl("HTTP://example.com/art.png"))
        assertEquals("https://example.com/art.png", normalizeImageUrl("https://example.com/art.png"))
        assertEquals("", normalizeImageUrl(""))
    }

    @Test
    fun `normalizeImageUrlOrNull normalizes http urls and returns null when blank`() {
        assertEquals(
            "https://example.com/art.png",
            normalizeImageUrlOrNull("http://example.com/art.png"),
        )
        assertEquals(
            "https://example.com/art.png",
            normalizeImageUrlOrNull("https://example.com/art.png"),
        )
        assertNull(normalizeImageUrlOrNull(""))
        assertNull(normalizeImageUrlOrNull("   "))
    }
}
