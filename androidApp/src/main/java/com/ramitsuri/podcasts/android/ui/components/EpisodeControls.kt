@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.ramitsuri.podcasts.android.ui.components

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.view.HapticFeedbackConstantsCompat
import com.ramitsuri.podcasts.android.R
import com.ramitsuri.podcasts.android.ui.LocalExtendedColors
import com.ramitsuri.podcasts.android.ui.PreviewTheme
import com.ramitsuri.podcasts.android.ui.ThemePreview
import com.ramitsuri.podcasts.android.utils.sharePodcast
import com.ramitsuri.podcasts.android.utils.sharePodcastWithNotificationJournal
import com.ramitsuri.podcasts.model.DownloadStatus
import com.ramitsuri.podcasts.model.Episode
import com.ramitsuri.podcasts.model.PlayingState
import com.ramitsuri.podcasts.model.SharePodcastInfo
import com.ramitsuri.podcasts.navigation.sharePodcastInfo

private const val PROGRESS_ANIMATION_DURATION_MS = 200
private const val PERCENT_MULTIPLIER = 100
private const val DOWNLOAD_TRACK_ALPHA = 0.25f
private const val EXPRESSIVE_EXPANDED_RATIO = 0.25f
private val ActionButtonSize = 40.dp
private val ActionGroupGap = 8.dp
private val ActionPillCorner = 20.dp
private val ActionPressedCorner = 10.dp
private val ActionCompressionLimit = 8.dp
private val PlayButtonCompressionLimit = 10.dp
private val OverflowButtonSize = 40.dp

internal sealed interface QueueButtonState {
    val contentDescriptionRes: Int

    data class NotInQueue(
        @StringRes override val contentDescriptionRes: Int,
    ) : QueueButtonState

    data class InQueue(
        @StringRes override val contentDescriptionRes: Int,
    ) : QueueButtonState
}

internal sealed interface DownloadButtonState {
    val contentDescriptionRes: Int

    data class NotDownloaded(
        @StringRes override val contentDescriptionRes: Int,
    ) : DownloadButtonState

    data class QueuedOrPaused(
        @StringRes override val contentDescriptionRes: Int,
    ) : DownloadButtonState

    data class Downloading(
        val progress: Float,
        val percent: Int,
        @StringRes override val contentDescriptionRes: Int,
    ) : DownloadButtonState

    data class Downloaded(
        @StringRes override val contentDescriptionRes: Int,
    ) : DownloadButtonState
}

internal sealed interface EpisodeOverflowAction {
    val labelRes: Int

    data class MarkFavorite(
        @StringRes override val labelRes: Int,
    ) : EpisodeOverflowAction

    data class MarkNotFavorite(
        @StringRes override val labelRes: Int,
    ) : EpisodeOverflowAction

    data class MarkPlayed(
        @StringRes override val labelRes: Int,
    ) : EpisodeOverflowAction

    data class MarkNotPlayed(
        @StringRes override val labelRes: Int,
    ) : EpisodeOverflowAction

    data class Share(
        @StringRes override val labelRes: Int,
    ) : EpisodeOverflowAction

    data class ShareNotificationJournal(
        @StringRes override val labelRes: Int,
    ) : EpisodeOverflowAction
}

internal fun resolveQueueButtonState(queuePosition: Int): QueueButtonState =
    if (queuePosition == Episode.NOT_IN_QUEUE) {
        QueueButtonState.NotInQueue(
            contentDescriptionRes = R.string.episode_controller_add_to_queue,
        )
    } else {
        QueueButtonState.InQueue(
            contentDescriptionRes = R.string.episode_controller_remove_from_queue,
        )
    }

internal fun resolveDownloadButtonState(
    downloadStatus: DownloadStatus,
    downloadProgress: Double,
): DownloadButtonState =
    when (downloadStatus) {
        DownloadStatus.NOT_DOWNLOADED ->
            DownloadButtonState.NotDownloaded(
                contentDescriptionRes = R.string.episode_controller_download,
            )

        DownloadStatus.PAUSED,
        DownloadStatus.QUEUED,
        ->
            DownloadButtonState.QueuedOrPaused(
                contentDescriptionRes = R.string.episode_controller_queued,
            )

        DownloadStatus.DOWNLOADING -> {
            val clampedProgress = downloadProgress.toFloat().coerceIn(0f, 1f)
            DownloadButtonState.Downloading(
                progress = clampedProgress,
                percent = (clampedProgress * PERCENT_MULTIPLIER).toInt(),
                contentDescriptionRes = R.string.episode_controller_downloading,
            )
        }

        DownloadStatus.DOWNLOADED ->
            DownloadButtonState.Downloaded(
                contentDescriptionRes = R.string.episode_controller_remove_download,
            )
    }

internal fun resolveEpisodeOverflowActions(
    isFavorite: Boolean,
    isCompleted: Boolean,
    hasShareInfo: Boolean,
    allowSharingToNotificationJournal: Boolean,
): List<EpisodeOverflowAction> =
    buildList {
        add(
            if (isFavorite) {
                EpisodeOverflowAction.MarkNotFavorite(R.string.episode_controller_mark_not_favorite)
            } else {
                EpisodeOverflowAction.MarkFavorite(R.string.episode_controller_mark_favorite)
            },
        )
        add(
            if (isCompleted) {
                EpisodeOverflowAction.MarkNotPlayed(R.string.episode_controller_mark_not_played)
            } else {
                EpisodeOverflowAction.MarkPlayed(R.string.episode_controller_mark_played)
            },
        )
        if (hasShareInfo) {
            add(EpisodeOverflowAction.Share(R.string.episode_controller_share))
            if (allowSharingToNotificationJournal) {
                add(
                    EpisodeOverflowAction.ShareNotificationJournal(
                        R.string.episode_controller_share_notification_journal,
                    ),
                )
            }
        }
    }

@Composable
fun EpisodeControls(
    episode: Episode,
    playingState: PlayingState,
    allowSharingToNotificationJournal: Boolean,
    onPlayClicked: () -> Unit,
    onPauseClicked: () -> Unit,
    onAddToQueueClicked: () -> Unit,
    onRemoveFromQueueClicked: () -> Unit,
    onDownloadClicked: () -> Unit,
    onRemoveDownloadClicked: () -> Unit,
    onCancelDownloadClicked: () -> Unit,
    onPlayedClicked: () -> Unit,
    onNotPlayedClicked: () -> Unit,
    onFavoriteClicked: () -> Unit,
    onNotFavoriteClicked: () -> Unit,
) {
    val view = LocalView.current
    var showMenu by remember { mutableStateOf(false) }
    val playInteraction = remember { MutableInteractionSource() }
    val queueInteraction = remember { MutableInteractionSource() }
    val downloadInteraction = remember { MutableInteractionSource() }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ButtonGroup(
            overflowIndicator = {},
            expandedRatio = EXPRESSIVE_EXPANDED_RATIO,
            horizontalArrangement = Arrangement.spacedBy(ActionGroupGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            customItem(
                buttonGroupContent = {
                    PlayStateButton(
                        playingState = playingState,
                        hasBeenPlayed = episode.progressInSeconds > 0,
                        remainingDuration = episode.remainingDuration,
                        isCompleted = episode.isCompleted,
                        progress =
                            episodePlayProgress(
                                durationSeconds = episode.duration,
                                progressInSeconds = episode.progressInSeconds,
                            ),
                        interactionSource = playInteraction,
                        modifier = Modifier.animateWidth(playInteraction, compressionLimit = PlayButtonCompressionLimit),
                        onClick = {
                            when (playingState) {
                                PlayingState.PLAYING -> {
                                    onPauseClicked()
                                    view.performHapticFeedback(HapticFeedbackConstantsCompat.TOGGLE_OFF)
                                }

                                PlayingState.NOT_PLAYING -> {
                                    onPlayClicked()
                                    view.performHapticFeedback(HapticFeedbackConstantsCompat.TOGGLE_ON)
                                }

                                PlayingState.LOADING -> {}
                            }
                        },
                    )
                },
                menuContent = {},
            )
            customItem(
                buttonGroupContent = {
                    QueueButton(
                        queuePosition = episode.queuePosition,
                        interactionSource = queueInteraction,
                        modifier = Modifier.animateWidth(queueInteraction, compressionLimit = ActionCompressionLimit),
                        onAddToQueueClicked = onAddToQueueClicked,
                        onRemoveFromQueueClicked = onRemoveFromQueueClicked,
                    )
                },
                menuContent = {},
            )
            customItem(
                buttonGroupContent = {
                    DownloadButton(
                        downloadStatus = episode.downloadStatus,
                        downloadProgress = episode.downloadProgress,
                        interactionSource = downloadInteraction,
                        modifier = Modifier.animateWidth(downloadInteraction, compressionLimit = ActionCompressionLimit),
                        onDownloadClicked = onDownloadClicked,
                        onCancelDownloadClicked = onCancelDownloadClicked,
                        onRemoveDownloadClicked = onRemoveDownloadClicked,
                    )
                },
                menuContent = {},
            )
        }
        Spacer(modifier = Modifier.weight(1f))
        EpisodeMenu(
            showMenu = showMenu,
            allowSharingToNotificationJournal = allowSharingToNotificationJournal,
            onToggleMenu = { showMenu = !showMenu },
            episodeCompleted = episode.isCompleted,
            shareInfo = episode.sharePodcastInfo(),
            isFavorite = episode.isFavorite,
            onFavoriteClicked = onFavoriteClicked,
            onNotFavoriteClicked = onNotFavoriteClicked,
            onPlayedClicked = onPlayedClicked,
            onNotPlayedClicked = onNotPlayedClicked,
        )
    }
}

@Composable
private fun QueueButton(
    queuePosition: Int,
    interactionSource: MutableInteractionSource,
    modifier: Modifier = Modifier,
    onAddToQueueClicked: () -> Unit,
    onRemoveFromQueueClicked: () -> Unit,
) {
    val view = LocalView.current
    val state = resolveQueueButtonState(queuePosition)
    val inQueue = state is QueueButtonState.InQueue
    val extendedColors = LocalExtendedColors.current

    val (targetContainerColor, targetContentColor) =
        if (inQueue) {
            extendedColors.successContainer to extendedColors.onSuccessContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurfaceVariant
        }
    val containerColor = animateControlColor(targetContainerColor, label = "queueButtonContainerColor")
    val contentColor = animateControlColor(targetContentColor, label = "queueButtonContentColor")
    val label = stringResource(id = state.contentDescriptionRes)

    CircularActionWithTooltip(
        toolTipLabel = label,
        containerColor = containerColor,
        contentColor = contentColor,
        interactionSource = interactionSource,
        modifier = modifier,
        onClicked = {
            if (inQueue) {
                onRemoveFromQueueClicked()
                view.performHapticFeedback(HapticFeedbackConstantsCompat.REJECT)
            } else {
                onAddToQueueClicked()
                view.performHapticFeedback(HapticFeedbackConstantsCompat.CONFIRM)
            }
        },
    ) {
        Icon(
            imageVector =
                if (inQueue) {
                    Icons.Filled.CheckCircle
                } else {
                    Icons.AutoMirrored.Filled.PlaylistAdd
                },
            contentDescription = label,
            tint = contentColor,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun DownloadButton(
    downloadStatus: DownloadStatus,
    downloadProgress: Double,
    interactionSource: MutableInteractionSource,
    modifier: Modifier = Modifier,
    onDownloadClicked: () -> Unit,
    onCancelDownloadClicked: () -> Unit,
    onRemoveDownloadClicked: () -> Unit,
) {
    val view = LocalView.current
    val state = resolveDownloadButtonState(downloadStatus = downloadStatus, downloadProgress = downloadProgress)
    val extendedColors = LocalExtendedColors.current

    val (targetContainerColor, targetContentColor) =
        when (state) {
            is DownloadButtonState.NotDownloaded ->
                MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurfaceVariant

            is DownloadButtonState.QueuedOrPaused,
            is DownloadButtonState.Downloading,
            -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer

            is DownloadButtonState.Downloaded ->
                extendedColors.successContainer to extendedColors.onSuccessContainer
        }

    val containerColor = animateControlColor(targetContainerColor, label = "downloadButtonContainerColor")
    val contentColor = animateControlColor(targetContentColor, label = "downloadButtonContentColor")

    val (toolTipLabel, onClick) =
        when (state) {
            is DownloadButtonState.NotDownloaded ->
                stringResource(id = state.contentDescriptionRes) to {
                    onDownloadClicked()
                    view.performHapticFeedback(HapticFeedbackConstantsCompat.CONFIRM)
                    Unit
                }

            is DownloadButtonState.QueuedOrPaused ->
                stringResource(id = state.contentDescriptionRes) to {
                    onCancelDownloadClicked()
                    view.performHapticFeedback(HapticFeedbackConstantsCompat.REJECT)
                    Unit
                }

            is DownloadButtonState.Downloading ->
                stringResource(id = state.contentDescriptionRes, state.percent.toString()) to {
                    onCancelDownloadClicked()
                    view.performHapticFeedback(HapticFeedbackConstantsCompat.REJECT)
                    Unit
                }

            is DownloadButtonState.Downloaded ->
                stringResource(id = state.contentDescriptionRes) to {
                    onRemoveDownloadClicked()
                    view.performHapticFeedback(HapticFeedbackConstantsCompat.REJECT)
                    Unit
                }
        }

    CircularActionWithTooltip(
        toolTipLabel = toolTipLabel,
        containerColor = containerColor,
        contentColor = contentColor,
        interactionSource = interactionSource,
        modifier = modifier,
        onClicked = onClick,
    ) {
        DownloadButtonIcon(
            state = state,
            contentColor = contentColor,
            contentDescription = toolTipLabel,
        )
    }
}

@Composable
private fun DownloadButtonIcon(
    state: DownloadButtonState,
    contentColor: Color,
    contentDescription: String,
) {
    when (state) {
        is DownloadButtonState.NotDownloaded -> {
            Icon(
                imageVector = Icons.Outlined.DownloadForOffline,
                contentDescription = contentDescription,
                tint = contentColor,
                modifier = Modifier.size(20.dp),
            )
        }

        is DownloadButtonState.QueuedOrPaused -> {
            CircularDownloadRing(
                icon = Icons.Filled.Schedule,
                contentColor = contentColor,
                contentDescription = contentDescription,
            )
        }

        is DownloadButtonState.Downloading -> {
            val animatedProgress by animateFloatAsState(
                targetValue = state.progress,
                animationSpec = tween(durationMillis = PROGRESS_ANIMATION_DURATION_MS),
                label = "downloadProgress",
            )
            CircularDownloadRing(
                icon = Icons.Filled.Stop,
                contentColor = contentColor,
                contentDescription = contentDescription,
                progress = animatedProgress,
            )
        }

        is DownloadButtonState.Downloaded -> {
            Icon(
                imageVector = Icons.Filled.DownloadDone,
                contentDescription = contentDescription,
                tint = contentColor,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun CircularDownloadRing(
    icon: ImageVector,
    contentColor: Color,
    contentDescription: String,
    progress: Float? = null,
) {
    Box(
        modifier = Modifier.height(ActionButtonSize).defaultMinSize(minWidth = ActionButtonSize),
        contentAlignment = Alignment.Center,
    ) {
        val trackColor = contentColor.copy(alpha = DOWNLOAD_TRACK_ALPHA)
        if (progress != null) {
            CircularWavyProgressIndicator(
                progress = { progress },
                modifier = Modifier.size(34.dp),
                color = contentColor,
                trackColor = trackColor,
            )
        } else {
            CircularWavyProgressIndicator(
                modifier = Modifier.size(34.dp),
                color = contentColor,
                trackColor = trackColor,
            )
        }
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = contentColor,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun EpisodeMenu(
    showMenu: Boolean,
    allowSharingToNotificationJournal: Boolean,
    onToggleMenu: () -> Unit,
    episodeCompleted: Boolean,
    isFavorite: Boolean,
    shareInfo: SharePodcastInfo?,
    onFavoriteClicked: () -> Unit,
    onNotFavoriteClicked: () -> Unit,
    onPlayedClicked: () -> Unit,
    onNotPlayedClicked: () -> Unit,
) {
    val context = LocalContext.current
    val actions =
        resolveEpisodeOverflowActions(
            isFavorite = isFavorite,
            isCompleted = episodeCompleted,
            hasShareInfo = shareInfo != null,
            allowSharingToNotificationJournal = allowSharingToNotificationJournal,
        )

    Box {
        IconButton(
            onClick = onToggleMenu,
            modifier = Modifier.size(OverflowButtonSize),
        ) {
            Icon(
                imageVector = Icons.Filled.MoreVert,
                modifier = Modifier.size(20.dp),
                contentDescription = stringResource(id = R.string.menu),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        BottomSheetMenu(
            show = showMenu,
            onDismissRequest = onToggleMenu,
        ) {
            actions.forEach { action ->
                val (icon, onAction) =
                    when (action) {
                        is EpisodeOverflowAction.MarkFavorite ->
                            Icons.Filled.FavoriteBorder to onFavoriteClicked

                        is EpisodeOverflowAction.MarkNotFavorite ->
                            Icons.Filled.Favorite to onNotFavoriteClicked

                        is EpisodeOverflowAction.MarkPlayed ->
                            Icons.Filled.Check to onPlayedClicked

                        is EpisodeOverflowAction.MarkNotPlayed ->
                            Icons.Filled.Check to onNotPlayedClicked

                        is EpisodeOverflowAction.Share ->
                            Icons.Filled.Share to { shareInfo?.let(context::sharePodcast); Unit }

                        is EpisodeOverflowAction.ShareNotificationJournal ->
                            Icons.Filled.Share to {
                                shareInfo?.let(context::sharePodcastWithNotificationJournal)
                                Unit
                            }
                    }
                BottomSheetDialogMenuItem(
                    startIcon = icon,
                    text = stringResource(id = action.labelRes),
                    onClick = {
                        onToggleMenu()
                        onAction()
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CircularActionWithTooltip(
    toolTipLabel: String,
    containerColor: Color,
    contentColor: Color,
    interactionSource: MutableInteractionSource,
    modifier: Modifier = Modifier,
    onClicked: () -> Unit,
    content: @Composable () -> Unit,
) {
    val state = rememberTooltipState()
    val isPressed by interactionSource.collectIsPressedAsState()
    val cornerRadius by animateDpAsState(
        targetValue = if (isPressed) ActionPressedCorner else ActionPillCorner,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "actionButtonCorner",
    )
    val shape = RoundedCornerShape(cornerRadius)
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = {
            PlainTooltip {
                Text(toolTipLabel)
            }
        },
        state = state,
        modifier = modifier,
    ) {
        Surface(
            shape = shape,
            color = containerColor,
            contentColor = contentColor,
            modifier =
                Modifier
                    .height(ActionButtonSize)
                    .defaultMinSize(minWidth = ActionButtonSize)
                    .clip(shape)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = ripple(),
                        role = Role.Button,
                        onClick = onClicked,
                    )
                    .semantics { contentDescription = toolTipLabel },
        ) {
            Box(contentAlignment = Alignment.Center) {
                content()
            }
        }
    }
}

@ThemePreview
@Composable
private fun EpisodeControlsPreview_IsPlaying() {
    PreviewTheme {
        EpisodeControls(
            episode(),
            playingState = PlayingState.PLAYING,
            allowSharingToNotificationJournal = false,
            onPlayClicked = { },
            onPauseClicked = { },
            onAddToQueueClicked = { },
            onRemoveFromQueueClicked = { },
            onDownloadClicked = { },
            onRemoveDownloadClicked = { },
            onCancelDownloadClicked = { },
            onPlayedClicked = { },
            onNotPlayedClicked = { },
            onFavoriteClicked = { },
            onNotFavoriteClicked = { },
        )
    }
}

@ThemePreview
@Composable
private fun EpisodeControlsPreview_IsNotPlaying() {
    PreviewTheme {
        EpisodeControls(
            episode(),
            playingState = PlayingState.NOT_PLAYING,
            allowSharingToNotificationJournal = false,
            onPlayClicked = { },
            onPauseClicked = { },
            onAddToQueueClicked = { },
            onRemoveFromQueueClicked = { },
            onDownloadClicked = { },
            onRemoveDownloadClicked = { },
            onCancelDownloadClicked = { },
            onPlayedClicked = { },
            onNotPlayedClicked = { },
            onFavoriteClicked = { },
            onNotFavoriteClicked = { },
        )
    }
}

@ThemePreview
@Composable
private fun EpisodeControlsPreview_IsInProgress() {
    PreviewTheme {
        EpisodeControls(
            episode().copy(progressInSeconds = 1_800),
            playingState = PlayingState.NOT_PLAYING,
            allowSharingToNotificationJournal = false,
            onPlayClicked = { },
            onPauseClicked = { },
            onAddToQueueClicked = { },
            onRemoveFromQueueClicked = { },
            onDownloadClicked = { },
            onRemoveDownloadClicked = { },
            onCancelDownloadClicked = { },
            onPlayedClicked = { },
            onNotPlayedClicked = { },
            onFavoriteClicked = { },
            onNotFavoriteClicked = { },
        )
    }
}

@ThemePreview
@Composable
private fun EpisodeControlsPreview_IsLoading() {
    PreviewTheme {
        EpisodeControls(
            episode(),
            playingState = PlayingState.LOADING,
            allowSharingToNotificationJournal = false,
            onPlayClicked = { },
            onPauseClicked = { },
            onAddToQueueClicked = { },
            onRemoveFromQueueClicked = { },
            onDownloadClicked = { },
            onRemoveDownloadClicked = { },
            onCancelDownloadClicked = { },
            onPlayedClicked = { },
            onNotPlayedClicked = { },
            onFavoriteClicked = { },
            onNotFavoriteClicked = { },
        )
    }
}

@ThemePreview
@Composable
private fun EpisodeControlsPreview_IsInQueue() {
    PreviewTheme {
        EpisodeControls(
            episode(queuePosition = 1),
            playingState = PlayingState.NOT_PLAYING,
            allowSharingToNotificationJournal = false,
            onPlayClicked = { },
            onPauseClicked = { },
            onAddToQueueClicked = { },
            onRemoveFromQueueClicked = { },
            onDownloadClicked = { },
            onRemoveDownloadClicked = { },
            onCancelDownloadClicked = { },
            onPlayedClicked = { },
            onNotPlayedClicked = { },
            onFavoriteClicked = { },
            onNotFavoriteClicked = { },
        )
    }
}

@ThemePreview
@Composable
private fun EpisodeControlsPreview_IsNotInQueue() {
    PreviewTheme {
        EpisodeControls(
            episode(queuePosition = Episode.NOT_IN_QUEUE),
            playingState = PlayingState.NOT_PLAYING,
            allowSharingToNotificationJournal = false,
            onPlayClicked = { },
            onPauseClicked = { },
            onAddToQueueClicked = { },
            onRemoveFromQueueClicked = { },
            onDownloadClicked = { },
            onRemoveDownloadClicked = { },
            onCancelDownloadClicked = { },
            onPlayedClicked = { },
            onNotPlayedClicked = { },
            onFavoriteClicked = { },
            onNotFavoriteClicked = { },
        )
    }
}

@ThemePreview
@Composable
private fun EpisodeControlsPreview_IsDownloaded() {
    PreviewTheme {
        EpisodeControls(
            episode(downloadStatus = DownloadStatus.DOWNLOADED, downloadProgress = 1.0),
            playingState = PlayingState.NOT_PLAYING,
            allowSharingToNotificationJournal = false,
            onPlayClicked = { },
            onPauseClicked = { },
            onAddToQueueClicked = { },
            onRemoveFromQueueClicked = { },
            onDownloadClicked = { },
            onRemoveDownloadClicked = { },
            onCancelDownloadClicked = { },
            onPlayedClicked = { },
            onNotPlayedClicked = { },
            onFavoriteClicked = { },
            onNotFavoriteClicked = { },
        )
    }
}

@ThemePreview
@Composable
private fun EpisodeControlsPreview_IsNotDownloaded() {
    PreviewTheme {
        EpisodeControls(
            episode(downloadStatus = DownloadStatus.NOT_DOWNLOADED),
            playingState = PlayingState.NOT_PLAYING,
            allowSharingToNotificationJournal = false,
            onPlayClicked = { },
            onPauseClicked = { },
            onAddToQueueClicked = { },
            onRemoveFromQueueClicked = { },
            onDownloadClicked = { },
            onRemoveDownloadClicked = { },
            onCancelDownloadClicked = { },
            onPlayedClicked = { },
            onNotPlayedClicked = { },
            onFavoriteClicked = { },
            onNotFavoriteClicked = { },
        )
    }
}

@ThemePreview
@Composable
private fun EpisodeControlsPreview_IsQueued() {
    PreviewTheme {
        EpisodeControls(
            episode(downloadStatus = DownloadStatus.QUEUED),
            playingState = PlayingState.NOT_PLAYING,
            allowSharingToNotificationJournal = false,
            onPlayClicked = { },
            onPauseClicked = { },
            onAddToQueueClicked = { },
            onRemoveFromQueueClicked = { },
            onDownloadClicked = { },
            onRemoveDownloadClicked = { },
            onCancelDownloadClicked = { },
            onPlayedClicked = { },
            onNotPlayedClicked = { },
            onFavoriteClicked = { },
            onNotFavoriteClicked = { },
        )
    }
}

@ThemePreview
@Composable
private fun EpisodeControlsPreview_IsDownloading() {
    PreviewTheme {
        EpisodeControls(
            episode(downloadStatus = DownloadStatus.DOWNLOADING, downloadProgress = 0.65),
            playingState = PlayingState.NOT_PLAYING,
            allowSharingToNotificationJournal = false,
            onPlayClicked = { },
            onPauseClicked = { },
            onAddToQueueClicked = { },
            onRemoveFromQueueClicked = { },
            onDownloadClicked = { },
            onRemoveDownloadClicked = { },
            onCancelDownloadClicked = { },
            onPlayedClicked = { },
            onNotPlayedClicked = { },
            onFavoriteClicked = { },
            onNotFavoriteClicked = { },
        )
    }
}

@ThemePreview
@Composable
private fun EpisodeControlsPreview_IsFavorite() {
    PreviewTheme {
        EpisodeControls(
            episode(isFavorite = true),
            playingState = PlayingState.NOT_PLAYING,
            allowSharingToNotificationJournal = false,
            onPlayClicked = { },
            onPauseClicked = { },
            onAddToQueueClicked = { },
            onRemoveFromQueueClicked = { },
            onDownloadClicked = { },
            onRemoveDownloadClicked = { },
            onCancelDownloadClicked = { },
            onPlayedClicked = { },
            onNotPlayedClicked = { },
            onFavoriteClicked = { },
            onNotFavoriteClicked = { },
        )
    }
}

@ThemePreview
@Composable
private fun EpisodeControlsPreview_IsNotFavorite() {
    PreviewTheme {
        EpisodeControls(
            episode(isFavorite = false),
            playingState = PlayingState.NOT_PLAYING,
            allowSharingToNotificationJournal = false,
            onPlayClicked = { },
            onPauseClicked = { },
            onAddToQueueClicked = { },
            onRemoveFromQueueClicked = { },
            onDownloadClicked = { },
            onRemoveDownloadClicked = { },
            onCancelDownloadClicked = { },
            onPlayedClicked = { },
            onNotPlayedClicked = { },
            onFavoriteClicked = { },
            onNotFavoriteClicked = { },
        )
    }
}
