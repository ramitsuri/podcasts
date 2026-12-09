package com.ramitsuri.podcasts.android.ui

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class PodcastsThemePaletteTest {
    @Test
    fun `baseColorSchemes applies Stitch light and dark overrides with aligned background`() {
        val schemes = baseColorSchemes()

        // Base Light overrides + background/onBackground alignment
        assertEquals(Color(0xFF381E73), schemes.light.primary)
        assertEquals(Color(0xFFFFFFFF), schemes.light.onPrimary)
        assertEquals(Color(0xFF4F378B), schemes.light.primaryContainer)
        assertEquals(Color(0xFFC0A8FF), schemes.light.onPrimaryContainer)
        assertEquals(Color(0xFFE1D4FD), schemes.light.secondaryContainer)
        assertEquals(Color(0xFF645A7D), schemes.light.onSecondaryContainer)
        assertEquals(Color(0xFFFDF7FF), schemes.light.surface)
        assertEquals(schemes.light.surface, schemes.light.background)
        assertEquals(Color(0xFFF8F2FA), schemes.light.surfaceContainerLow)
        assertEquals(Color(0xFFECE6EE), schemes.light.surfaceContainerHigh)
        assertEquals(Color(0xFF1D1B20), schemes.light.onSurface)
        assertEquals(schemes.light.onSurface, schemes.light.onBackground)
        assertEquals(Color(0xFF494551), schemes.light.onSurfaceVariant)
        // Light surfaceContainer remains tonally derived from SchemeTonalSpot (between low and high, not Unspecified)
        assertNotEquals(Color.Unspecified, schemes.light.surfaceContainer)

        // Base Dark overrides + background/onBackground alignment
        assertEquals(Color(0xFFCFBCFF), schemes.dark.primary)
        assertEquals(Color(0xFF381E73), schemes.dark.onPrimary)
        assertEquals(Color(0xFF4F378B), schemes.dark.primaryContainer)
        assertEquals(Color(0xFFC0A8FF), schemes.dark.onPrimaryContainer)
        assertEquals(Color(0xFF4D4466), schemes.dark.secondaryContainer)
        assertEquals(Color(0xFFBFB2DA), schemes.dark.onSecondaryContainer)
        assertEquals(Color(0xFF141218), schemes.dark.surface)
        assertEquals(schemes.dark.surface, schemes.dark.background)
        assertEquals(Color(0xFF1D1B20), schemes.dark.surfaceContainerLow)
        assertEquals(Color(0xFF211F24), schemes.dark.surfaceContainer)
        assertEquals(Color(0xFF2B292F), schemes.dark.surfaceContainerHigh)
        assertEquals(Color(0xFFE6E0E9), schemes.dark.onSurface)
        assertEquals(schemes.dark.onSurface, schemes.dark.onBackground)
        assertEquals(Color(0xFFCBC4D2), schemes.dark.onSurfaceVariant)
    }

    @Test
    fun `extendedColors returns Stitch light tokens and tonal dark contrast pairs`() {
        val light = extendedColors(darkTheme = false)
        assertEquals(Color(0xFF2E6C3B), light.success)
        assertEquals(Color(0xFFFFFFFF), light.onSuccess)
        assertEquals(Color(0xFFB8F3B9), light.successContainer)
        assertEquals(Color(0xFF0B3917), light.onSuccessContainer)

        val dark = extendedColors(darkTheme = true)
        assertNotEquals(light.success, dark.success)
        assertNotEquals(light.successContainer, dark.successContainer)
        assertNotEquals(Color.Unspecified, dark.success)
        assertNotEquals(Color.Unspecified, dark.onSuccess)
        assertNotEquals(Color.Unspecified, dark.successContainer)
        assertNotEquals(Color.Unspecified, dark.onSuccessContainer)
    }
}
