package com.ramitsuri.podcasts.android.ui.utils

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals

class BottomDockGeometryTest {
    @Test
    fun `resolveBottomDockPadding returns expected clearance across all three dock states`() {
        val navBarsBottom = 24.dp
        val navBarFootprint = 104.dp
        val miniPlayerPeek = 72.dp

        assertEquals(
            24.dp,
            resolveBottomDockPadding(
                canShowBottomNav = false,
                bottomSheetVisible = false,
                navigationBarsBottomPadding = navBarsBottom,
                navBarFootprint = navBarFootprint,
                miniPlayerPeekHeight = miniPlayerPeek,
            ),
        )

        assertEquals(
            104.dp,
            resolveBottomDockPadding(
                canShowBottomNav = true,
                bottomSheetVisible = false,
                navigationBarsBottomPadding = navBarsBottom,
                navBarFootprint = navBarFootprint,
                miniPlayerPeekHeight = miniPlayerPeek,
            ),
        )

        assertEquals(
            178.dp,
            resolveBottomDockPadding(
                canShowBottomNav = true,
                bottomSheetVisible = true,
                navigationBarsBottomPadding = navBarsBottom,
                navBarFootprint = navBarFootprint,
                miniPlayerPeekHeight = miniPlayerPeek,
            ),
        )
    }

    @Test
    fun `resolveBottomSheetPeekHeight includes navBarFootprint and 2dp gap only when visible`() {
        assertEquals(
            0.dp,
            resolveBottomSheetPeekHeight(
                bottomSheetVisible = false,
                navBarFootprint = 104.dp,
                miniPlayerPeekHeight = 72.dp,
            ),
        )
        assertEquals(
            178.dp,
            resolveBottomSheetPeekHeight(
                bottomSheetVisible = true,
                navBarFootprint = 104.dp,
                miniPlayerPeekHeight = 72.dp,
            ),
        )
    }

    @Test
    fun `resolveSnackbarBottomPadding adds 8dp when collapsed and interpolates to nav bars when expanded`() {
        assertEquals(
            186.dp,
            resolveSnackbarBottomPadding(
                dockBottomPadding = 178.dp,
                expandedNavigationBarsBottomPadding = 24.dp,
                sheetExpandProgress = 0f,
            ),
        )
        assertEquals(
            105.dp,
            resolveSnackbarBottomPadding(
                dockBottomPadding = 178.dp,
                expandedNavigationBarsBottomPadding = 24.dp,
                sheetExpandProgress = 0.5f,
            ),
        )
        assertEquals(
            24.dp,
            resolveSnackbarBottomPadding(
                dockBottomPadding = 178.dp,
                expandedNavigationBarsBottomPadding = 24.dp,
                sheetExpandProgress = 1f,
            ),
        )
        assertEquals(
            24.dp,
            resolveSnackbarBottomPadding(
                dockBottomPadding = 178.dp,
                expandedNavigationBarsBottomPadding = 24.dp,
                sheetExpandProgress = 1.5f,
            ),
        )
    }

    @Test
    fun `resolvePlayerSheetSurfaceGeometry interpolates padding and top corners across expandProgress`() {
        assertEquals(
            PlayerSheetSurfaceGeometry(
                horizontalPadding = 16.dp,
                bottomPadding = 106.dp,
                topCornerRadius = 28.dp,
                bottomCornerRadius = 0.dp,
            ),
            resolvePlayerSheetSurfaceGeometry(navBarFootprint = 104.dp, expandProgress = 0f),
        )
        assertEquals(
            PlayerSheetSurfaceGeometry(
                horizontalPadding = 8.dp,
                bottomPadding = 53.dp,
                topCornerRadius = 14.dp,
                bottomCornerRadius = 0.dp,
            ),
            resolvePlayerSheetSurfaceGeometry(navBarFootprint = 104.dp, expandProgress = 0.5f),
        )
        assertEquals(
            PlayerSheetSurfaceGeometry(
                horizontalPadding = 0.dp,
                bottomPadding = 0.dp,
                topCornerRadius = 0.dp,
                bottomCornerRadius = 0.dp,
            ),
            resolvePlayerSheetSurfaceGeometry(navBarFootprint = 104.dp, expandProgress = 1f),
        )
        assertEquals(
            PlayerSheetSurfaceGeometry(
                horizontalPadding = 16.dp,
                bottomPadding = 106.dp,
                topCornerRadius = 28.dp,
                bottomCornerRadius = 0.dp,
            ),
            resolvePlayerSheetSurfaceGeometry(navBarFootprint = 104.dp, expandProgress = -0.2f),
        )
    }

    @Test
    fun `resolvePlayerSheetSurfaceGeometry uses rounded bottom corners when bottom bar is hidden`() {
        assertEquals(
            PlayerSheetSurfaceGeometry(
                horizontalPadding = 16.dp,
                bottomPadding = 32.dp, // navigationBarsBottomPadding (24.dp) + DockBottomMargin (8.dp)
                topCornerRadius = 28.dp,
                bottomCornerRadius = 28.dp,
            ),
            resolvePlayerSheetSurfaceGeometry(
                navBarFootprint = 104.dp,
                expandProgress = 0f,
                isBottomBarVisible = false,
                navigationBarsBottomPadding = 24.dp,
            ),
        )
    }
}
