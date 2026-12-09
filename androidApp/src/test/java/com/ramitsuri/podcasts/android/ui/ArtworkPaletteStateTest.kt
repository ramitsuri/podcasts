package com.ramitsuri.podcasts.android.ui

import com.ramitsuri.podcasts.android.ui.utils.colorSchemesFromSeed
import kotlin.test.Test
import kotlin.test.assertEquals

class ArtworkPaletteStateTest {
    private val fallbackPair = baseColorSchemes()
    private val schemesA = colorSchemesFromSeed(0xFF769900.toInt())
    private val schemesB = colorSchemesFromSeed(0xFFB3261E.toInt())

    @Test
    fun `idle state resolves to fallback in light and dark themes`() {
        val state = ArtworkPaletteState()
        assertEquals(fallbackPair.light, state.resolveColorScheme(fallbackPair.light, darkTheme = false))
        assertEquals(fallbackPair.dark, state.resolveColorScheme(fallbackPair.dark, darkTheme = true))
    }

    @Test
    fun `holds A palette during A to B switch until B finishes loading and reverts on pause`() {
        var state = ArtworkPaletteState()

        // Start playing A -> still fallback until A loads
        state = state.onUrlChanged("http://example.com/a.png")
        assertEquals(fallbackPair.light, state.resolveColorScheme(fallbackPair.light, darkTheme = false))

        // A finishes loading -> Tier 1 A active
        state = state.onLoadFinished("https://example.com/a.png", schemesA)
        assertEquals(schemesA.light, state.resolveColorScheme(fallbackPair.light, darkTheme = false))
        assertEquals(schemesA.dark, state.resolveColorScheme(fallbackPair.dark, darkTheme = true))

        // Switch A -> B -> holds A while B is loading
        state = state.onUrlChanged("https://example.com/b.png")
        assertEquals(schemesA.light, state.resolveColorScheme(fallbackPair.light, darkTheme = false))
        assertEquals(schemesA.dark, state.resolveColorScheme(fallbackPair.dark, darkTheme = true))

        // B finishes loading -> switches to B
        state = state.onLoadFinished("https://example.com/b.png", schemesB)
        assertEquals(schemesB.light, state.resolveColorScheme(fallbackPair.light, darkTheme = false))
        assertEquals(schemesB.dark, state.resolveColorScheme(fallbackPair.dark, darkTheme = true))

        // Pause / idle -> immediately reverts to fallback
        state = state.onUrlChanged(null)
        assertEquals(fallbackPair.light, state.resolveColorScheme(fallbackPair.light, darkTheme = false))
        assertEquals(fallbackPair.dark, state.resolveColorScheme(fallbackPair.dark, darkTheme = true))
    }

    @Test
    fun `ignores stale completions and reverts to fallback when current artwork load fails`() {
        var state = ArtworkPaletteState()

        state = state.onUrlChanged("https://example.com/a.png")
        state = state.onLoadFinished("https://example.com/a.png", schemesA)

        // Start loading B, then pause before B finishes
        state = state.onUrlChanged("https://example.com/b.png")
        state = state.onUrlChanged(null)
        state = state.onLoadFinished("https://example.com/b.png", schemesB)
        assertEquals(fallbackPair.light, state.resolveColorScheme(fallbackPair.light, darkTheme = false))

        // Play A again, then switch to B and have B fail -> reverts from A to fallback
        state = state.onUrlChanged("https://example.com/a.png")
        state = state.onLoadFinished("https://example.com/a.png", schemesA)
        state = state.onUrlChanged("https://example.com/b.png")
        state = state.onLoadFinished("https://example.com/b.png", null)
        assertEquals(fallbackPair.light, state.resolveColorScheme(fallbackPair.light, darkTheme = false))
    }
}
