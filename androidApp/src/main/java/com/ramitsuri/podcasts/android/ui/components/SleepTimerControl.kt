package com.ramitsuri.podcasts.android.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ramitsuri.podcasts.android.R
import com.ramitsuri.podcasts.android.ui.PreviewTheme
import com.ramitsuri.podcasts.android.ui.ThemePreview
import com.ramitsuri.podcasts.android.utils.formatHoursMinutesSeconds
import com.ramitsuri.podcasts.model.ui.SleepTimer
import kotlinx.coroutines.launch
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

private const val TOTAL_ITEMS = 18
private const val INITIAL_SELECTED_MINUTES = 30
private const val MINUTES_PER_STEP = 5
private const val MAJOR_TICK_INTERVAL = 5
private val SleepPresetMinutes = listOf(15, 30, 45)

/**
 * Sleep timer bottom sheet content for configuring a new timer or adjusting/canceling an active one.
 */
@Composable
fun SleepTimerControl(
    sleepTimer: SleepTimer,
    sleepTimerDuration: Duration?,
    onEndOfEpisodeTimerSet: () -> Unit,
    onCustomTimerSet: (Int) -> Unit,
    onTimerCanceled: () -> Unit,
    onTimerIncrement: () -> Unit,
    onTimerDecrement: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.player_sleep_timer),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(16.dp))

        when (sleepTimer) {
            is SleepTimer.None -> {
                SleepTimerNotSet(
                    onEndOfEpisodeTimerSet = onEndOfEpisodeTimerSet,
                    onCustomTimerSet = onCustomTimerSet,
                )
            }

            is SleepTimer.Custom -> {
                SleepTimerCustom(
                    sleepTimerDuration = sleepTimerDuration ?: Duration.ZERO,
                    onTimerCanceled = onTimerCanceled,
                    onTimerIncrement = onTimerIncrement,
                    onTimerDecrement = onTimerDecrement,
                )
            }

            is SleepTimer.EndOfEpisode -> {
                SleepTimerEndOfEpisode(
                    sleepTimerDuration = sleepTimerDuration ?: Duration.ZERO,
                    onTimerCanceled = onTimerCanceled,
                )
            }
        }
    }
}

@Composable
private fun SleepTimerEndOfEpisode(
    sleepTimerDuration: Duration,
    onTimerCanceled: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = sleepTimerDuration.formatHoursMinutesSeconds(),
            style = MaterialTheme.typography.displayMedium.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.player_sleep_timer_to_episode_completion),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(24.dp))
        SleepTimerActionPill(
            label = stringResource(R.string.cancel),
            icon = Icons.Outlined.Stop,
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            onClick = onTimerCanceled,
        )
    }
}

@Composable
private fun SleepTimerCustom(
    sleepTimerDuration: Duration,
    onTimerCanceled: () -> Unit,
    onTimerIncrement: () -> Unit,
    onTimerDecrement: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val decreaseLabel = stringResource(R.string.player_sleep_timer_decrease_five)
    val increaseLabel = stringResource(R.string.player_sleep_timer_increase_five)
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SleepTimerActionPill(
                label = stringResource(R.string.player_sleep_timer_minus_five_min),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
                tabularNums = true,
                modifier = Modifier.semantics { contentDescription = decreaseLabel },
                onClick = onTimerDecrement,
            )
            Text(
                text = sleepTimerDuration.formatHoursMinutesSeconds(),
                style = MaterialTheme.typography.displayMedium.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurface,
            )
            SleepTimerActionPill(
                label = stringResource(R.string.player_sleep_timer_plus_five_min),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
                tabularNums = true,
                modifier = Modifier.semantics { contentDescription = increaseLabel },
                onClick = onTimerIncrement,
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
        SleepTimerActionPill(
            label = stringResource(R.string.cancel),
            icon = Icons.Outlined.Stop,
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            onClick = onTimerCanceled,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SleepTimerNotSet(
    modifier: Modifier = Modifier,
    onEndOfEpisodeTimerSet: () -> Unit,
    onCustomTimerSet: (Int) -> Unit,
) {
    val initialIndex = fromSleepMinutesToIndex(INITIAL_SELECTED_MINUTES)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    val coroutineScope = rememberCoroutineScope()

    val timeUnit = stringResource(R.string.player_sleep_timer_minutes)
    var selectedIndex by remember { mutableIntStateOf(initialIndex) }
    val selectedMinutes = fromIndexToSleepMinutes(selectedIndex)
    val sleepTimerLabel = minutesToDisplay(selectedMinutes, unit = timeUnit)

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = sleepTimerLabel,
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
            totalItems = TOTAL_ITEMS,
            isMajorTick = { index -> index % MAJOR_TICK_INTERVAL == 0 },
            tickLabel = { index -> indexToMinutesDisplay(index) },
            onIndexChanged = { index -> selectedIndex = index },
        )
        Spacer(modifier = Modifier.height(20.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SleepPresetMinutes.forEach { presetMinutes ->
                val isSelected = selectedMinutes == presetMinutes
                SleepTimerActionPill(
                    label = minutesToDisplay(presetMinutes, unit = timeUnit),
                    containerColor =
                        if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                    contentColor =
                        if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    tabularNums = true,
                    onClick = {
                        coroutineScope.launch {
                            listState.animateScrollToItem(fromSleepMinutesToIndex(presetMinutes))
                        }
                    },
                )
            }
            SleepTimerActionPill(
                label = stringResource(R.string.player_sleep_timer_episode_end),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
                onClick = onEndOfEpisodeTimerSet,
            )
        }
        Spacer(modifier = Modifier.height(20.dp))
        SleepTimerActionPill(
            label = stringResource(R.string.start),
            icon = Icons.Filled.PlayArrow,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            height = 44.dp,
            horizontalPadding = 24.dp,
            onClick = { onCustomTimerSet(selectedMinutes) },
        )
    }
}

@Composable
private fun SleepTimerActionPill(
    label: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    tabularNums: Boolean = false,
    height: Dp = 40.dp,
    horizontalPadding: Dp = 16.dp,
) {
    val labelStyle =
        if (tabularNums) {
            MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum")
        } else {
            MaterialTheme.typography.labelLarge
        }
    Surface(
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
        modifier =
            modifier
                .height(height)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = horizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = label,
                style = labelStyle,
                color = contentColor,
            )
        }
    }
}

internal fun fromSleepMinutesToIndex(minutes: Int): Int =
    ((minutes / MINUTES_PER_STEP) - 1).coerceIn(0, TOTAL_ITEMS - 1)

internal fun fromIndexToSleepMinutes(index: Int): Int =
    (index.coerceIn(0, TOTAL_ITEMS - 1) + 1) * MINUTES_PER_STEP

private fun indexToMinutesDisplay(
    index: Int,
    unit: String? = null,
): String = minutesToDisplay(fromIndexToSleepMinutes(index), unit)

private fun minutesToDisplay(
    minutes: Int,
    unit: String?,
): String =
    buildString {
        append(minutes)
        if (unit != null) {
            append(" ")
            append(unit)
        }
    }

@ThemePreview
@Composable
private fun SleepControlPreview() {
    PreviewTheme {
        Column {
            SleepTimerControl(
                sleepTimer = SleepTimer.None,
                sleepTimerDuration = null,
                onEndOfEpisodeTimerSet = {},
                onCustomTimerSet = {},
                onTimerCanceled = {},
                onTimerIncrement = {},
                onTimerDecrement = {},
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}

@ThemePreview
@Composable
private fun SleepControlCustomPreview() {
    PreviewTheme {
        Column {
            SleepTimerControl(
                sleepTimer = SleepTimer.Custom(Instant.fromEpochSeconds(0)),
                sleepTimerDuration = 18.minutes,
                onEndOfEpisodeTimerSet = {},
                onCustomTimerSet = {},
                onTimerCanceled = {},
                onTimerIncrement = {},
                onTimerDecrement = {},
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}
