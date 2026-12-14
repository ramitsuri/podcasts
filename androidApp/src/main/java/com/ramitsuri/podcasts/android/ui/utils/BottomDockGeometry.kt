package com.ramitsuri.podcasts.android.ui.utils

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp

internal val DockHorizontalInset = 16.dp
internal val DockBottomMargin = 2.dp
internal val MiniPlayerNavGap = 0.dp
internal val DockCornerRadius = 28.dp
internal val SnackbarGapAboveDock = 8.dp

// Generous margin so clipping only affects the seam edge, never the rest of an elevation shadow.
private val DockShadowClipMargin = 64.dp

internal enum class DockSeamEdge { Top, Bottom }

/**
 * Shadow for the floating dock cards (mini player and bottom nav bar).
 *
 * Uses a drawn drop shadow rather than platform elevation (`shadowElevation`). Elevation shadows
 * are lit from a single light source near the top of the screen, so for cards sitting at the very
 * bottom the spot shadow is pushed down and leaves a light band between the card edge and the
 * shadow, which reads as a line under the nav bar. A drop shadow renders the same everywhere.
 */
internal fun Modifier.dockShadow(
    shape: Shape,
    alpha: Float = 1f,
): Modifier =
    if (alpha <= 0f) {
        this
    } else {
        dropShadow(
            shape = shape,
            shadow =
                Shadow(
                    radius = DockShadowRadius,
                    color = Color.Black,
                    offset = DpOffset(x = 0.dp, y = DockShadowOffsetY),
                    alpha = DockShadowAlpha * alpha.coerceIn(0f, 1f),
                ),
        )
    }

private val DockShadowRadius = 12.dp
private val DockShadowOffsetY = 3.dp
private const val DockShadowAlpha = 0.18f

/**
 * Removes the elevation shadow of the following (elevated) layer from the seam between the mini
 * player and the bottom nav bar, i.e. the band directly above/below [edge] within the card's width.
 * The shadow along the sides of the dock is left untouched so it stays continuous.
 * Must be applied with the card's bounds (after any outer padding).
 */
internal fun Modifier.clipDockShadowAtSeam(
    edge: DockSeamEdge,
    gap: Dp = 0.dp,
): Modifier =
    drawWithContent {
        val margin = DockShadowClipMargin.toPx()
        val gapPx = gap.toPx()
        if (gapPx >= margin) {
            this@drawWithContent.drawContent()
        } else {
            clipRect(
                left = 0f,
                top = if (edge == DockSeamEdge.Top) -margin else size.height + gapPx,
                right = size.width,
                bottom = if (edge == DockSeamEdge.Top) -gapPx else size.height + margin,
                clipOp = ClipOp.Difference,
            ) {
                this@drawWithContent.drawContent()
            }
        }
    }

internal data class PlayerSheetSurfaceGeometry(
    val horizontalPadding: Dp,
    val bottomPadding: Dp,
    val topCornerRadius: Dp,
    val bottomCornerRadius: Dp,
)

internal fun resolveBottomSheetPeekHeight(
    bottomSheetVisible: Boolean,
    canShowBottomNav: Boolean = true,
    bottomBarOffsetFraction: Float = 0f,
    navigationBarsBottomPadding: Dp = 0.dp,
    navBarFootprint: Dp,
    miniPlayerPeekHeight: Dp,
): Dp =
    if (bottomSheetVisible) {
        val fullyVisible = miniPlayerPeekHeight + navBarFootprint + MiniPlayerNavGap
        val fullyHidden = miniPlayerPeekHeight + navigationBarsBottomPadding + DockBottomMargin
        val clampedFraction = bottomBarOffsetFraction.coerceIn(0f, 1f)
        if (canShowBottomNav) {
            lerp(fullyVisible, fullyHidden, clampedFraction)
        } else {
            fullyHidden
        }
    } else {
        0.dp
    }

internal fun resolveBottomDockPadding(
    canShowBottomNav: Boolean,
    bottomBarOffsetFraction: Float = 0f,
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
                bottomBarOffsetFraction = bottomBarOffsetFraction,
                navigationBarsBottomPadding = navigationBarsBottomPadding,
                navBarFootprint = navBarFootprint,
                miniPlayerPeekHeight = miniPlayerPeekHeight,
            )

        canShowBottomNav -> {
            val clampedFraction = bottomBarOffsetFraction.coerceIn(0f, 1f)
            lerp(navBarFootprint, navigationBarsBottomPadding, clampedFraction)
        }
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
    bottomBarOffsetFraction: Float = 0f,
    navigationBarsBottomPadding: Dp = 0.dp,
): PlayerSheetSurfaceGeometry {
    val clampedProgress = expandProgress.coerceIn(0f, 1f)
    val barFraction = bottomBarOffsetFraction.coerceIn(0f, 1f)
    val fullyVisibleBottomPadding = navBarFootprint + MiniPlayerNavGap
    val fullyHiddenBottomPadding = navigationBarsBottomPadding + DockBottomMargin
    val collapsedBottomPadding = lerp(fullyVisibleBottomPadding, fullyHiddenBottomPadding, barFraction)
    
    val collapsedBottomCornerRadius = lerp(0.dp, DockCornerRadius, barFraction)

    return PlayerSheetSurfaceGeometry(
        horizontalPadding = lerp(DockHorizontalInset, 0.dp, clampedProgress),
        bottomPadding = lerp(collapsedBottomPadding, 0.dp, clampedProgress),
        topCornerRadius = lerp(DockCornerRadius, 0.dp, clampedProgress),
        bottomCornerRadius = lerp(collapsedBottomCornerRadius, 0.dp, clampedProgress),
    )
}
