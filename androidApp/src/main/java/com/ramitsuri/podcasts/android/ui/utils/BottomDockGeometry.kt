package com.ramitsuri.podcasts.android.ui.utils

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp

internal val DockHorizontalInset = 16.dp
internal val DockBottomMargin = 2.dp
internal val MiniPlayerNavGap = 2.dp
internal val DockCornerRadius = 28.dp
internal val SnackbarGapAboveDock = 8.dp

internal data class PlayerSheetSurfaceGeometry(
    val horizontalPadding: Dp,
    val bottomPadding: Dp,
    val topCornerRadius: Dp,
    val bottomCornerRadius: Dp,
)

internal fun resolveBottomSheetPeekHeight(
    bottomSheetVisible: Boolean,
    canShowBottomNav: Boolean = true,
    isBottomBarVisible: Boolean = true,
    navigationBarsBottomPadding: Dp = 0.dp,
    navBarFootprint: Dp,
    miniPlayerPeekHeight: Dp,
): Dp =
    if (bottomSheetVisible) {
        if (canShowBottomNav && isBottomBarVisible) {
            miniPlayerPeekHeight + navBarFootprint + MiniPlayerNavGap
        } else {
            miniPlayerPeekHeight + navigationBarsBottomPadding + DockBottomMargin
        }
    } else {
        0.dp
    }

internal fun resolveBottomDockPadding(
    canShowBottomNav: Boolean,
    isBottomBarVisible: Boolean = true,
    bottomSheetVisible: Boolean,
    navigationBarsBottomPadding: Dp,
    navBarFootprint: Dp,
    miniPlayerPeekHeight: Dp,
): Dp =
    when {
        bottomSheetVisible ->
            resolveBottomSheetPeekHeight(
                bottomSheetVisible = true,
                canShowBottomNav = canShowBottomNav,
                isBottomBarVisible = isBottomBarVisible,
                navigationBarsBottomPadding = navigationBarsBottomPadding,
                navBarFootprint = navBarFootprint,
                miniPlayerPeekHeight = miniPlayerPeekHeight,
            )

        canShowBottomNav && isBottomBarVisible -> navBarFootprint
        else -> navigationBarsBottomPadding
    }

internal fun resolveSnackbarBottomPadding(
    dockBottomPadding: Dp,
    expandedNavigationBarsBottomPadding: Dp,
    sheetExpandProgress: Float,
): Dp =
    lerp(
        dockBottomPadding + SnackbarGapAboveDock,
        expandedNavigationBarsBottomPadding,
        sheetExpandProgress.coerceIn(0f, 1f),
    )

internal fun resolvePlayerSheetSurfaceGeometry(
    navBarFootprint: Dp,
    expandProgress: Float,
    isBottomBarVisible: Boolean = true,
    navigationBarsBottomPadding: Dp = 0.dp,
    collapsedBottomCornerRadius: Dp =
        if (isBottomBarVisible) {
            0.dp
        } else {
            DockCornerRadius
        },
): PlayerSheetSurfaceGeometry {
    val clampedProgress = expandProgress.coerceIn(0f, 1f)
    val collapsedBottomPadding =
        if (isBottomBarVisible) {
            navBarFootprint + MiniPlayerNavGap
        } else {
            navigationBarsBottomPadding + DockBottomMargin
        }
    return PlayerSheetSurfaceGeometry(
        horizontalPadding = lerp(DockHorizontalInset, 0.dp, clampedProgress),
        bottomPadding = lerp(collapsedBottomPadding, 0.dp, clampedProgress),
        topCornerRadius = lerp(DockCornerRadius, 0.dp, clampedProgress),
        bottomCornerRadius = lerp(collapsedBottomCornerRadius, 0.dp, clampedProgress),
    )
}
