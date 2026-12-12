package com.ramitsuri.podcasts.android.ui.settings

import android.content.ClipData
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.ramitsuri.podcasts.android.R
import com.ramitsuri.podcasts.android.ui.PreviewTheme
import com.ramitsuri.podcasts.android.ui.ThemePreview
import com.ramitsuri.podcasts.android.ui.components.ScreenHeader
import com.ramitsuri.podcasts.android.ui.utils.LocalBottomDockPadding
import com.ramitsuri.podcasts.android.ui.utils.isVisible
import com.ramitsuri.podcasts.android.utils.friendlyFetchDateTime
import com.ramitsuri.podcasts.model.RemoveDownloadsAfter
import com.ramitsuri.podcasts.model.ui.SettingsViewState
import com.ramitsuri.podcasts.utils.Constants
import kotlinx.coroutines.delay
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import com.ramitsuri.podcasts.android.utils.Constants as AppConstants

private const val WIDGET_ITEM_SEEN_DELAY_MS = 2_000L

internal fun removeDownloadsAfterLabelRes(option: RemoveDownloadsAfter): Int =
    when (option) {
        RemoveDownloadsAfter.TWENTY_FOUR_HOURS -> R.string.settings_remove_after_24_hours
        RemoveDownloadsAfter.SEVEN_DAYS -> R.string.settings_remove_after_7_days
        RemoveDownloadsAfter.THIRTY_DAYS -> R.string.settings_remove_after_30_days
        RemoveDownloadsAfter.NINETY_DAYS -> R.string.settings_remove_after_90_days
    }

internal fun hasFetchedBefore(lastFetchTime: Instant): Boolean =
    lastFetchTime != Constants.NEVER_FETCHED_TIME

@Composable
fun SettingsScreen(
    state: SettingsViewState,
    onBack: () -> Unit,
    toggleAutoPlayNextInQueue: () -> Unit,
    toggleShouldDownloadOnWifiOnly: () -> Unit,
    toggleRemoveFavoritesWhenAutoRemoving: () -> Unit,
    onFetchRequested: () -> Unit,
    onRemoveCompletedAfterSelected: (RemoveDownloadsAfter) -> Unit,
    onRemoveUnfinishedAfterSelected: (RemoveDownloadsAfter) -> Unit,
    onVersionClicked: () -> Unit,
    onBackupRestoreClicked: () -> Unit,
    onAddWidgetClicked: () -> Unit,
    onWidgetItemSeen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var markWidgetItemSeen by remember { mutableStateOf(false) }
    val clipboardManager: Clipboard = LocalClipboard.current
    LaunchedEffect(markWidgetItemSeen) {
        if (markWidgetItemSeen) {
            delay(WIDGET_ITEM_SEEN_DELAY_MS)
            onWidgetItemSeen()
        }
    }
    LaunchedEffect(state.clipboardContent) {
        if (state.clipboardContent.isNotBlank()) {
            clipboardManager.setClipEntry(
                ClipData.newPlainText("", state.clipboardContent).toClipEntry(),
            )
        }
    }
    Column(
        modifier = modifier.fillMaxSize(),
    ) {
        ScreenHeader(
            title = stringResource(id = R.string.settings),
            onBack = onBack,
        )
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
        ) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                PlaybackSettings(
                    autoPlayNextInQueue = state.autoPlayNextInQueue,
                    toggleAutoPlayNextInQueue = toggleAutoPlayNextInQueue,
                )
                FetchSettings(
                    fetching = state.fetching,
                    shouldDownloadOnWifiOnly = state.shouldDownloadOnWifiOnly,
                    lastFetchTime = state.lastFetchTime,
                    removeCompletedAfter = state.removeCompletedAfter,
                    removeUnfinishedAfter = state.removeUnfinishedAfter,
                    removeFavoritesWhenAutoRemoving = state.removeFavoritesWhenAutoRemoving,
                    onFetchRequested = onFetchRequested,
                    toggleShouldDownloadOnWifiOnly = toggleShouldDownloadOnWifiOnly,
                    toggleRemoveFavoritesWhenAutoRemoving = toggleRemoveFavoritesWhenAutoRemoving,
                    onRemoveCompletedAfterSelected = onRemoveCompletedAfterSelected,
                    onRemoveUnfinishedAfterSelected = onRemoveUnfinishedAfterSelected,
                )
                General(
                    showWidgetNewBadge = state.showWidgetNewBadge,
                    onBackupRestoreClicked = onBackupRestoreClicked,
                    onVersionClicked = onVersionClicked,
                    onAddWidgetClicked = onAddWidgetClicked,
                )
            }
            Spacer(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height((LocalBottomDockPadding.current + 16.dp).coerceAtLeast(1.dp))
                        .isVisible {
                            // Marking it seen here because even items behind player and bottom nav bar are considered
                            // visible. So if spacer (which is at the bottom of screen) is seen, widget item definitely
                            // was seen.
                            markWidgetItemSeen = it
                        },
            )
        }
    }
}

@Composable
private fun PlaybackSettings(
    autoPlayNextInQueue: Boolean,
    toggleAutoPlayNextInQueue: () -> Unit,
) {
    Section(title = stringResource(id = R.string.settings_playback)) {
        TitleSwitchRow(
            title = stringResource(id = R.string.settings_auto_play_next_in_queue),
            switchChecked = autoPlayNextInQueue,
            onClick = toggleAutoPlayNextInQueue,
        )
    }
}

@Composable
private fun FetchSettings(
    fetching: Boolean,
    shouldDownloadOnWifiOnly: Boolean,
    lastFetchTime: Instant,
    removeCompletedAfter: RemoveDownloadsAfter,
    removeUnfinishedAfter: RemoveDownloadsAfter,
    removeFavoritesWhenAutoRemoving: Boolean,
    toggleShouldDownloadOnWifiOnly: () -> Unit,
    toggleRemoveFavoritesWhenAutoRemoving: () -> Unit,
    onFetchRequested: () -> Unit,
    onRemoveCompletedAfterSelected: (RemoveDownloadsAfter) -> Unit,
    onRemoveUnfinishedAfterSelected: (RemoveDownloadsAfter) -> Unit,
) {
    var showRemoveCompletedDialog by remember { mutableStateOf(false) }
    var showRemoveUnfinishedDialog by remember { mutableStateOf(false) }

    Section(title = stringResource(id = R.string.settings_fetch)) {
        val lastFetchText =
            if (!hasFetchedBefore(lastFetchTime)) {
                stringResource(id = R.string.settings_last_fetched_never)
            } else {
                stringResource(
                    id = R.string.settings_last_fetched_at_time_format,
                    friendlyFetchDateTime(fetchDateTime = lastFetchTime),
                )
            }
        TitleProgressBarRow(
            title = stringResource(id = R.string.settings_fetch_now),
            showProgress = fetching,
            subtitle = lastFetchText,
            onClick = onFetchRequested,
        )

        TitleSubtitleRow(
            title = stringResource(id = R.string.settings_remove_completed),
            subtitle = stringResource(id = removeDownloadsAfterLabelRes(removeCompletedAfter)),
            onClick = { showRemoveCompletedDialog = true },
        )

        TitleSubtitleRow(
            title = stringResource(id = R.string.settings_remove_unfinished),
            subtitle = stringResource(id = removeDownloadsAfterLabelRes(removeUnfinishedAfter)),
            onClick = { showRemoveUnfinishedDialog = true },
        )

        TitleSwitchRow(
            title = stringResource(id = R.string.settings_remove_favorites_when_auto_removing),
            switchChecked = removeFavoritesWhenAutoRemoving,
            onClick = toggleRemoveFavoritesWhenAutoRemoving,
        )

        TitleSwitchRow(
            title = stringResource(id = R.string.settings_should_download_on_wifi_only),
            switchChecked = shouldDownloadOnWifiOnly,
            onClick = toggleShouldDownloadOnWifiOnly,
        )
    }

    if (showRemoveCompletedDialog) {
        RemoveDownloadsAfterDialog(
            title = stringResource(id = R.string.settings_remove_completed),
            selectedOption = removeCompletedAfter,
            selectableOptions =
                listOf(
                    RemoveDownloadsAfter.TWENTY_FOUR_HOURS,
                    RemoveDownloadsAfter.SEVEN_DAYS,
                    RemoveDownloadsAfter.THIRTY_DAYS,
                    RemoveDownloadsAfter.NINETY_DAYS,
                ),
            onOptionSelected = onRemoveCompletedAfterSelected,
            onDismiss = { showRemoveCompletedDialog = false },
        )
    }

    if (showRemoveUnfinishedDialog) {
        RemoveDownloadsAfterDialog(
            title = stringResource(id = R.string.settings_remove_unfinished),
            selectedOption = removeUnfinishedAfter,
            selectableOptions =
                listOf(
                    RemoveDownloadsAfter.THIRTY_DAYS,
                    RemoveDownloadsAfter.NINETY_DAYS,
                ),
            onOptionSelected = onRemoveUnfinishedAfterSelected,
            onDismiss = { showRemoveUnfinishedDialog = false },
        )
    }
}

@Composable
private fun General(
    showWidgetNewBadge: Boolean,
    onBackupRestoreClicked: () -> Unit,
    onVersionClicked: () -> Unit,
    onAddWidgetClicked: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    val appVersion = context.packageManager.getPackageInfo(context.packageName, 0)?.versionName ?: ""
    Section(title = stringResource(id = R.string.settings_general)) {
        TitleSubtitleRow(
            title = stringResource(id = R.string.settings_widget_title),
            subtitle = stringResource(id = R.string.settings_widget_subtitle),
            hasNewBadge = showWidgetNewBadge,
            onClick = onAddWidgetClicked,
        )
        TitleSubtitleRow(
            title = stringResource(id = R.string.settings_backup_and_restore),
            onClick = onBackupRestoreClicked,
        )
        TitleSubtitleRow(
            title = stringResource(id = R.string.settings_version),
            subtitle = appVersion,
            onClick = onVersionClicked,
        )
        TitleIconRow(
            title = stringResource(id = R.string.settings_report_bug),
            icon = Icons.AutoMirrored.Filled.OpenInNew,
            onClick = { uriHandler.openUri(AppConstants.GITHUB_LINK) },
        )
    }
}

@Composable
private fun Section(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        content()
    }
}

@Composable
private fun SettingsCard(
    onClick: () -> Unit,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .clickable(enabled = enabled, onClick = onClick),
    ) {
        content()
    }
}

@Composable
private fun TitleSubtitleRow(
    title: String,
    subtitle: String = "",
    hasNewBadge: Boolean = false,
    onClick: () -> Unit,
) {
    SettingsCard(onClick = onClick) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                AnimatedVisibility(hasNewBadge) {
                    NewBadge()
                }
            }
            if (subtitle.isNotEmpty()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun TitleIconRow(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    SettingsCard(onClick = onClick) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun TitleSwitchRow(
    title: String,
    switchChecked: Boolean,
    onClick: () -> Unit,
) {
    SettingsCard(onClick = onClick) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(16.dp))
            Switch(
                checked = switchChecked,
                onCheckedChange = null,
                colors =
                    SwitchDefaults.colors(
                        checkedIconColor = MaterialTheme.colorScheme.primary,
                    ),
                thumbContent =
                    if (switchChecked) {
                        {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                modifier = Modifier.size(SwitchDefaults.IconSize),
                            )
                        }
                    } else {
                        null
                    },
            )
        }
    }
}

@Composable
private fun TitleProgressBarRow(
    title: String,
    showProgress: Boolean,
    subtitle: String,
    onClick: () -> Unit,
) {
    SettingsCard(
        enabled = !showProgress,
        onClick = onClick,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (showProgress) {
                Spacer(modifier = Modifier.height(4.dp))
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                )
            } else {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun RemoveDownloadsAfterDialog(
    title: String,
    selectedOption: RemoveDownloadsAfter,
    selectableOptions: List<RemoveDownloadsAfter>,
    onOptionSelected: (RemoveDownloadsAfter) -> Unit,
    onDismiss: () -> Unit,
) {
    var selection by remember(selectedOption) { mutableStateOf(selectedOption) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(16.dp))
                Column(modifier = Modifier.selectableGroup()) {
                    selectableOptions.forEach { option ->
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .clip(MaterialTheme.shapes.small)
                                    .selectable(
                                        selected = selection == option,
                                        onClick = { selection = option },
                                        role = Role.RadioButton,
                                    )
                                    .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = selection == option,
                                onClick = null,
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = stringResource(id = removeDownloadsAfterLabelRes(option)),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    FilledTonalButton(
                        onClick = {
                            onOptionSelected(selection)
                            onDismiss()
                        },
                    ) {
                        Text(text = stringResource(id = R.string.ok))
                    }
                }
            }
        }
    }
}

@Composable
private fun NewBadge() {
    Row {
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.new_badge),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimary,
            modifier =
                Modifier
                    .background(
                        color = MaterialTheme.colorScheme.primary,
                        shape = CircleShape,
                    )
                    .padding(vertical = 2.dp, horizontal = 8.dp),
        )
    }
}

@Composable
private fun SettingsPreviewContent(state: SettingsViewState) {
    SettingsScreen(
        state = state,
        onBack = { },
        toggleAutoPlayNextInQueue = { },
        onFetchRequested = { },
        onRemoveCompletedAfterSelected = { },
        onRemoveUnfinishedAfterSelected = { },
        onVersionClicked = { },
        onBackupRestoreClicked = { },
        toggleShouldDownloadOnWifiOnly = { },
        toggleRemoveFavoritesWhenAutoRemoving = { },
        onAddWidgetClicked = { },
        onWidgetItemSeen = { },
    )
}

@ThemePreview
@Composable
private fun SettingsPreview_LastFetchTimeNever() {
    PreviewTheme {
        SettingsPreviewContent(
            state = SettingsViewState(autoPlayNextInQueue = true, showWidgetNewBadge = true),
        )
    }
}

@ThemePreview
@Composable
private fun SettingsPreview_LastFetchTimeMinutesAgo() {
    PreviewTheme {
        SettingsPreviewContent(
            state =
                SettingsViewState(
                    autoPlayNextInQueue = false,
                    lastFetchTime = Clock.System.now().minus(1.minutes),
                ),
        )
    }
}

@ThemePreview
@Composable
private fun SettingsPreview_Fetching() {
    PreviewTheme {
        SettingsPreviewContent(
            state = SettingsViewState(autoPlayNextInQueue = true, fetching = true),
        )
    }
}

@ThemePreview
@Composable
private fun RemoveCompletedAfterDialogPreview() {
    PreviewTheme {
        RemoveDownloadsAfterDialog(
            title = "Remove completed episodes",
            selectedOption = RemoveDownloadsAfter.THIRTY_DAYS,
            selectableOptions =
                listOf(
                    RemoveDownloadsAfter.TWENTY_FOUR_HOURS,
                    RemoveDownloadsAfter.SEVEN_DAYS,
                    RemoveDownloadsAfter.THIRTY_DAYS,
                    RemoveDownloadsAfter.NINETY_DAYS,
                ),
            onOptionSelected = { },
            onDismiss = { },
        )
    }
}
