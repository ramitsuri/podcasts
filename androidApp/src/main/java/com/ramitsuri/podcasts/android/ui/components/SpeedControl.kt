package com.ramitsuri.podcasts.android.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ramitsuri.podcasts.android.R
import com.ramitsuri.podcasts.android.ui.PreviewTheme
import com.ramitsuri.podcasts.android.ui.ThemePreview
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private const val TOTAL_SPEED_ITEMS = 26
private const val MIN_SPEED_TENTHS = 5
private const val SPEED_TENTHS_DIVISOR = 10
private const val MAJOR_TICK_INTERVAL = 5
private val SpeedPresets = listOf(8, 10, 12, 15, 20)

/**
 * Playback speed bottom sheet content with snap-scrolling tick ruler, presets, and trim silence.
 *
 * @param selectedValue The selected playback speed times ten so that it can be represented as integer.
 */
@Composable
fun SpeedControl(
    selectedValue: Int,
    trimSilence: Boolean,
    onSpeedSet: (Int) -> Unit,
    onTrimSilence: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val initialIndex = fromIntSpeedToIndex(selectedValue)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    var currentIndex by remember { mutableIntStateOf(initialIndex) }
    val speedLabel = indexToSpeedForDisplay(index = currentIndex, showX = true)
    val selectedIntSpeed = fromIndexToIntSpeed(currentIndex)
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(listState) {
        snapshotFlow { currentIndex to listState.isScrollInProgress }
            .filter { (_, isScrolling) -> !isScrolling }
            .map { (index, _) -> index }
            .distinctUntilChanged()
            .drop(1)
            .collect { settledIndex ->
                onSpeedSet(fromIndexToIntSpeed(settledIndex))
            }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.player_playback_speed),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = speedLabel,
            style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Icon(
            imageVector = Icons.Default.ArrowDropDown,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.height(4.dp))
        TickRuler(
            listState = listState,
            initialIndex = initialIndex,
            totalItems = TOTAL_SPEED_ITEMS,
            isMajorTick = { index -> index % MAJOR_TICK_INTERVAL == 0 },
            tickLabel = { index -> indexToSpeedForDisplay(index) },
            onIndexChanged = { index -> currentIndex = index },
        )
        Spacer(modifier = Modifier.height(24.dp))
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            SpeedPresets.forEach { preset ->
                SpeedPresetPill(
                    intSpeed = preset,
                    selected = selectedIntSpeed == preset,
                    onClick = {
                        coroutineScope.launch {
                            listState.animateScrollToItem(fromIntSpeedToIndex(preset))
                        }
                    },
                )
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
        TrimSilencePill(
            checked = trimSilence,
            onToggle = onTrimSilence,
        )
    }
}

@Composable
private fun SpeedPresetPill(
    intSpeed: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val containerColor =
        if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        }
    val contentColor =
        if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        }
    Surface(
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
        modifier =
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = intSpeedToSpeedForDisplay(speed = intSpeed, showX = false),
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                color = contentColor,
            )
        }
    }
}

@Composable
private fun TrimSilencePill(
    checked: Boolean,
    onToggle: () -> Unit,
) {
    val containerColor =
        if (checked) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        }
    val contentColor =
        if (checked) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }
    Surface(
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
        modifier =
            Modifier
                .height(40.dp)
                .clip(CircleShape)
                .toggleable(
                    value = checked,
                    role = Role.Switch,
                    onValueChange = { onToggle() },
                ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (checked) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = stringResource(R.string.player_trim_silence_enable),
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
            )
        }
    }
}

internal fun fromIntSpeedToIndex(speed: Int): Int =
    (speed - MIN_SPEED_TENTHS).coerceIn(0, TOTAL_SPEED_ITEMS - 1)

internal fun fromIndexToIntSpeed(index: Int): Int =
    MIN_SPEED_TENTHS + index.coerceIn(0, TOTAL_SPEED_ITEMS - 1)

internal fun indexToSpeedForDisplay(
    index: Int,
    showX: Boolean = false,
): String = intSpeedToSpeedForDisplay(speed = fromIndexToIntSpeed(index), showX = showX)

internal fun intSpeedToSpeedForDisplay(
    speed: Int,
    showX: Boolean,
): String =
    buildString {
        append("${speed / SPEED_TENTHS_DIVISOR}.${speed % SPEED_TENTHS_DIVISOR}")
        if (showX) {
            append("x")
        }
    }

@ThemePreview
@Composable
private fun SpeedControlPreview() {
    PreviewTheme {
        Column {
            SpeedControl(
                selectedValue = 10,
                trimSilence = true,
                onSpeedSet = {},
                onTrimSilence = {},
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}
