package com.ramitsuri.podcasts.android.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollapsibleHeaderLayout(
    scrollBehavior: TopAppBarScrollBehavior,
    header: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    onBottomBarVisibilityChanged: (Boolean) -> Unit = {},
    content: @Composable (topPadding: Dp) -> Unit,
) {
    val collapsedFraction = scrollBehavior.state.collapsedFraction
    val isBottomBarVisible = collapsedFraction < 0.5f
    LaunchedEffect(isBottomBarVisible) {
        onBottomBarVisibilityChanged(isBottomBarVisible)
    }

    val density = LocalDensity.current
    var headerHeightPx by remember { mutableFloatStateOf(0f) }

    val currentHeaderHeightDp = remember(collapsedFraction, headerHeightPx) {
        val currentHeightPx = headerHeightPx * (1f - collapsedFraction)
        with(density) { currentHeightPx.toDp() }
    }
    val headerOffsetPx = remember(collapsedFraction, headerHeightPx) {
        (-headerHeightPx * collapsedFraction).roundToInt()
    }

    Layout(
        modifier =
            modifier
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
        content = {
            Box {
                content(currentHeaderHeightDp)
            }
            Box {
                header()
            }
        },
    ) { measurables, constraints ->
        val headerMeasurable = measurables[1]
        val headerPlaceable = headerMeasurable.measure(constraints.copy(minHeight = 0))

        val measuredHeight = headerPlaceable.height.toFloat()
        if (measuredHeight > 0f && measuredHeight != headerHeightPx) {
            headerHeightPx = measuredHeight
            scrollBehavior.state.heightOffsetLimit = -measuredHeight
        }

        val contentMeasurable = measurables[0]
        val contentPlaceable = contentMeasurable.measure(constraints)

        layout(constraints.maxWidth, constraints.maxHeight) {
            contentPlaceable.placeRelative(0, 0)
            headerPlaceable.placeRelative(0, headerOffsetPx)
        }
    }
}
