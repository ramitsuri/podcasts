package com.ramitsuri.podcasts.android.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.view.HapticFeedbackConstantsCompat
import com.ramitsuri.podcasts.android.ui.LocalExtendedTypography
import kotlinx.coroutines.flow.drop
import kotlin.math.abs

private val TickItemWidth = 36.dp
private val MajorTickHeight = 28.dp
private val MinorTickHeight = 20.dp
private val TickStrokeWidth = 2.dp
private const val HALF_DIVISOR = 2

/**
 * Snap-scrolling horizontal tick ruler shared by playback speed and sleep timer sheets.
 */
@Composable
internal fun TickRuler(
    listState: LazyListState,
    initialIndex: Int,
    totalItems: Int,
    isMajorTick: (Int) -> Boolean,
    tickLabel: (Int) -> String,
    onIndexChanged: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    var initialScrollDone by remember { mutableStateOf(false) }

    LaunchedEffect(initialIndex) {
        listState.scrollToItem(initialIndex)
        initialScrollDone = true
    }

    val selectedIndex by remember {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val visibleItems = layoutInfo.visibleItemsInfo
            if (visibleItems.isEmpty()) {
                listState.firstVisibleItemIndex
            } else {
                val viewportCenter =
                    (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / HALF_DIVISOR
                visibleItems
                    .minByOrNull { item -> abs((item.offset + item.size / HALF_DIVISOR) - viewportCenter) }
                    ?.index ?: listState.firstVisibleItemIndex
            }
        }
    }

    LaunchedEffect(selectedIndex) {
        onIndexChanged(selectedIndex)
    }

    LaunchedEffect(initialScrollDone) {
        snapshotFlow { selectedIndex }
            .drop(1)
            .collect { index ->
                if (!initialScrollDone) {
                    return@collect
                }
                val feedbackConstant =
                    if (index == 0 || index == totalItems - 1) {
                        HapticFeedbackConstantsCompat.LONG_PRESS
                    } else {
                        HapticFeedbackConstantsCompat.CLOCK_TICK
                    }
                view.performHapticFeedback(feedbackConstant)
            }
    }

    BoxWithConstraints(
        modifier = modifier.fillMaxWidth(),
    ) {
        val horizontalPadding = ((maxWidth - TickItemWidth) / HALF_DIVISOR).coerceAtLeast(0.dp)
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            state = listState,
            contentPadding = PaddingValues(horizontal = horizontalPadding),
            verticalAlignment = Alignment.Bottom,
            flingBehavior = rememberSnapFlingBehavior(lazyListState = listState),
        ) {
            items(totalItems) { index ->
                TickRulerItem(
                    label = tickLabel(index),
                    isMajor = isMajorTick(index),
                )
            }
        }
    }
}

@Composable
private fun TickRulerItem(
    label: String,
    isMajor: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.width(TickItemWidth),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier.height(MajorTickHeight),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(
                modifier =
                    Modifier
                        .width(TickStrokeWidth)
                        .height(if (isMajor) MajorTickHeight else MinorTickHeight)
                        .background(
                            color =
                                if (isMajor) {
                                    MaterialTheme.colorScheme.outline
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                            shape = CircleShape,
                        ),
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            style = LocalExtendedTypography.current.monoSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.alpha(if (isMajor) 1f else 0f),
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
        )
    }
}
