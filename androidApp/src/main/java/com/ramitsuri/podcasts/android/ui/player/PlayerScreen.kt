@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.ramitsuri.podcasts.android.ui.player

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Forward30
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.core.view.HapticFeedbackConstantsCompat
import com.ramitsuri.podcasts.android.R
import com.ramitsuri.podcasts.android.ui.PreviewTheme
import com.ramitsuri.podcasts.android.ui.ThemePreview
import com.ramitsuri.podcasts.android.ui.components.BottomSheetDialog
import com.ramitsuri.podcasts.android.ui.components.BottomSheetDialogMenuItem
import com.ramitsuri.podcasts.android.ui.components.BottomSheetMenu
import com.ramitsuri.podcasts.android.ui.components.Image
import com.ramitsuri.podcasts.android.ui.components.SleepTimerControl
import com.ramitsuri.podcasts.android.ui.components.SpeedControl
import com.ramitsuri.podcasts.android.ui.components.SquigglySlider
import com.ramitsuri.podcasts.android.ui.components.episode
import com.ramitsuri.podcasts.android.ui.components.intSpeedToSpeedForDisplay
import com.ramitsuri.podcasts.android.ui.utils.DockSeamEdge
import com.ramitsuri.podcasts.android.ui.utils.clipDockShadowAtSeam
import com.ramitsuri.podcasts.android.ui.utils.dockShadow
import com.ramitsuri.podcasts.android.ui.utils.resolvePlayerSheetSurfaceGeometry
import com.ramitsuri.podcasts.android.utils.formatHoursMinutesSeconds
import com.ramitsuri.podcasts.android.utils.friendlyPublishDate
import com.ramitsuri.podcasts.android.utils.minutesFormatted
import com.ramitsuri.podcasts.android.utils.sharePodcast
import com.ramitsuri.podcasts.android.utils.sharePodcastWithNotificationJournal
import com.ramitsuri.podcasts.model.PlayingState
import com.ramitsuri.podcasts.model.SharePodcastInfo
import com.ramitsuri.podcasts.model.ui.PlayerViewState
import com.ramitsuri.podcasts.model.ui.SleepTimer
import com.ramitsuri.podcasts.navigation.sharePodcastInfo
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

private const val MINI_PLAYER_SUBTITLE_ALPHA = 0.8f
private const val MINI_PLAYER_TRACK_ALPHA = 0.25f
private const val DISABLED_ACTION_ALPHA = 0.38f
private const val EXPRESSIVE_EXPANDED_RATIO = 0.25f
private val ExpandedArtworkShadowElevation = 6.dp
private val ExpandedArtworkMaxSize = 320.dp
private val TransportButtonHeight = 64.dp
private val TransportGroupGap = 12.dp
private val TransportCompressionLimit = 18.dp
private val TransportSeekWeight = 1.0f
private val TransportPlayWeight = 1.55f
private val TransportPillCorner = 32.dp
private val TransportActiveCorner = 18.dp
private val TransportPressedCorner = 12.dp
private val UtilityButtonHeight = 44.dp
private val UtilityGroupGap = 8.dp
private val UtilityCompressionLimit = 10.dp
private val UtilitySpeedWeight = 0.85f
private val UtilitySleepInactiveWeight = 0.85f
private val UtilitySleepActiveWeight = 1.28f
private val UtilityQueueWeight = 1.15f
private val UtilityShareWeight = 0.82f
private val UtilityPillCorner = 22.dp
private val UtilitySleepActiveCorner = 14.dp
private val UtilityPressedCorner = 12.dp

internal sealed interface MiniPlayerPlayActionState {
    val contentDescriptionRes: Int

    data class Playing(
        @StringRes override val contentDescriptionRes: Int,
    ) : MiniPlayerPlayActionState

    data class Paused(
        @StringRes override val contentDescriptionRes: Int,
    ) : MiniPlayerPlayActionState

    data class Loading(
        @StringRes override val contentDescriptionRes: Int,
    ) : MiniPlayerPlayActionState
}

internal sealed interface PlayerShareOption {
    val labelRes: Int

    data class Share(
        @StringRes override val labelRes: Int,
    ) : PlayerShareOption

    data class ShareWithNotificationJournal(
        @StringRes override val labelRes: Int,
    ) : PlayerShareOption
}

internal fun resolveMiniPlayerPlayActionState(playingState: PlayingState): MiniPlayerPlayActionState =
    when (playingState) {
        PlayingState.PLAYING -> MiniPlayerPlayActionState.Playing(R.string.pause)
        PlayingState.NOT_PLAYING -> MiniPlayerPlayActionState.Paused(R.string.play)
        PlayingState.LOADING -> MiniPlayerPlayActionState.Loading(R.string.play_state_button_loading)
    }

internal fun resolvePlayerShareOptions(
    hasShareInfo: Boolean,
    allowSharingToNotificationJournal: Boolean,
): List<PlayerShareOption> =
    if (!hasShareInfo) {
        emptyList()
    } else {
        buildList {
            add(PlayerShareOption.Share(R.string.episode_controller_share))
            if (allowSharingToNotificationJournal) {
                add(
                    PlayerShareOption.ShareWithNotificationJournal(
                        R.string.episode_controller_share_notification_journal,
                    ),
                )
            }
        }
    }

private fun joinNonBlankWithDot(
    first: String,
    second: String?,
): String {
    val left = first.trim()
    val right = second?.trim().orEmpty()
    return when {
        left.isNotEmpty() && right.isNotEmpty() -> "$left · $right"
        left.isNotEmpty() -> left
        right.isNotEmpty() -> right
        else -> ""
    }
}

internal fun formatMiniPlayerSubtitle(
    podcastName: String,
    remainingText: String?,
): String = joinNonBlankWithDot(podcastName, remainingText)

internal fun formatShowAndPublishDate(
    podcastName: String,
    publishDate: String?,
): String = joinNonBlankWithDot(podcastName, publishDate)

internal fun clampMiniPlayerProgress(progress: Float): Float =
    if (progress.isNaN()) 0f else progress.coerceIn(0f, 1f)

@Composable
fun PlayerScreen(
    expandProgress: Float,
    state: PlayerViewState,
    modifier: Modifier = Modifier,
    navBarFootprint: Dp = 0.dp,
    bottomBarOffsetFraction: Float = 0f,
    navigationBarsBottomPadding: Dp = 0.dp,
    miniPlayerPeekHeight: Dp = 0.dp,
    showShareChooser: Boolean = false,
    onNotExpandedHeightKnown: (Int) -> Unit,
    onCollapseClicked: () -> Unit = {},
    onGoToQueueClicked: () -> Unit,
    onShareClicked: () -> Unit = {},
    onDismissShareChooser: () -> Unit = {},
    onEpisodeTitleClicked: () -> Unit,
    onPodcastNameClicked: () -> Unit,
    onReplayClicked: () -> Unit,
    onPauseClicked: () -> Unit,
    onPlayClicked: () -> Unit,
    onSkipClicked: () -> Unit,
    onSeekValueChange: (Float) -> Unit,
    onPlaybackSpeedSet: (Int) -> Unit,
    onToggleTrimSilence: () -> Unit,
    onEndOfEpisodeTimerSet: () -> Unit,
    onCustomTimerSet: (Int) -> Unit,
    onTimerCanceled: () -> Unit,
    onTimerIncrement: () -> Unit,
    onTimerDecrement: () -> Unit,
    onNotExpandedPlayerClicked: () -> Unit,
    onFavoriteClicked: () -> Unit,
    onNotFavoriteClicked: () -> Unit,
) {
    val clampedProgress = expandProgress.coerceIn(0f, 1f)
    val surfaceGeometry =
        resolvePlayerSheetSurfaceGeometry(
            navBarFootprint = navBarFootprint,
            expandProgress = clampedProgress,
            bottomBarOffsetFraction = bottomBarOffsetFraction,
            navigationBarsBottomPadding = navigationBarsBottomPadding,
        )
    val surfaceColor =
        lerp(
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.surfaceContainerLow,
            clampedProgress,
        )
    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        val miniPlayerHeightDp = if (miniPlayerPeekHeight > 0.dp) miniPlayerPeekHeight else 72.dp
        val backgroundCardHeight = lerp(miniPlayerHeightDp, maxHeight, clampedProgress)
        val dockGap = navBarFootprint * bottomBarOffsetFraction

        val miniPlayerShape =
            RoundedCornerShape(
                topStart = surfaceGeometry.topCornerRadius,
                topEnd = surfaceGeometry.topCornerRadius,
                bottomStart = surfaceGeometry.bottomCornerRadius,
                bottomEnd = surfaceGeometry.bottomCornerRadius,
            )
        Surface(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(backgroundCardHeight)
                    .padding(
                        start = surfaceGeometry.horizontalPadding,
                        end = surfaceGeometry.horizontalPadding,
                    )
                    .clipDockShadowAtSeam(edge = DockSeamEdge.Bottom, gap = dockGap)
                    .dockShadow(shape = miniPlayerShape, alpha = 1f - clampedProgress),
            shape = miniPlayerShape,
            color = surfaceColor,
        ) {}

        if (state.hasEverBeenPlayed) {
            PlayerScreenNotExpanded(
                modifier =
                    Modifier
                        .padding(
                            start = surfaceGeometry.horizontalPadding,
                            end = surfaceGeometry.horizontalPadding,
                        )
                        .onGloballyPositioned {
                            onNotExpandedHeightKnown(it.size.height)
                        }
                        .alpha(1f - clampedProgress),
                clickable = clampedProgress == 0f,
                episodeTitle = state.episodeTitle,
                podcastName = state.podcastName,
                remainingDuration = state.remainingDuration,
                episodeArtwork = state.episodeArtworkUrl,
                playingState = state.playingState,
                playProgress = state.progress,
                onPlayClicked = onPlayClicked,
                onPauseClicked = onPauseClicked,
                onClicked = onNotExpandedPlayerClicked,
            )
            if (clampedProgress > 0f) {
                PlayerScreenExpanded(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .displayCutoutPadding()
                                .navigationBarsPadding()
                                .padding(horizontal = 24.dp, vertical = 16.dp)
                                .alpha(clampedProgress),
                        shareInfo = state.episode.sharePodcastInfo(),
                        episodeTitle = state.episodeTitle,
                        episodeArtwork = state.episodeArtworkUrl,
                        podcastName = state.podcastName,
                        episodePublishDate = state.episode?.datePublishedInstant,
                        playingState = state.playingState,
                        playedDuration = state.playedDuration,
                        remainingDuration = state.remainingDuration,
                        playProgress = state.progress,
                        sleepTimer = state.sleepTimer,
                        sleepTimerDuration = state.sleepTimerDuration,
                        playbackSpeed = state.playbackSpeed,
                        trimSilence = state.trimSilence,
                        isCasting = state.isCasting,
                        isFavorite = state.isFavorite,
                        allowSharingToNotificationJournal = state.allowSharingToNotificationJournal,
                        showShareChooser = showShareChooser,
                        onCollapseClicked = onCollapseClicked,
                        onEpisodeTitleClicked = onEpisodeTitleClicked,
                        onPodcastNameClicked = onPodcastNameClicked,
                        onGoToQueueClicked = onGoToQueueClicked,
                        onShareClicked = onShareClicked,
                        onDismissShareChooser = onDismissShareChooser,
                        onReplayClicked = onReplayClicked,
                        onPauseClicked = onPauseClicked,
                        onPlayClicked = onPlayClicked,
                        onSkipClicked = onSkipClicked,
                        onSeekValueChange = onSeekValueChange,
                        onPlaybackSpeedSet = onPlaybackSpeedSet,
                        onToggleTrimSilence = onToggleTrimSilence,
                        onEndOfEpisodeTimerSet = onEndOfEpisodeTimerSet,
                        onCustomTimerSet = onCustomTimerSet,
                        onTimerCanceled = onTimerCanceled,
                        onTimerIncrement = onTimerIncrement,
                        onTimerDecrement = onTimerDecrement,
                        onFavoriteClicked = onFavoriteClicked,
                        onNotFavoriteClicked = onNotFavoriteClicked,
                    )
                }
            }
        }
    }

@Composable
private fun PlayerScreenExpanded(
    modifier: Modifier = Modifier,
    shareInfo: SharePodcastInfo?,
    episodeTitle: String,
    episodeArtwork: String,
    podcastName: String,
    episodePublishDate: Instant?,
    playingState: PlayingState,
    playedDuration: Duration,
    remainingDuration: Duration?,
    playProgress: Float,
    sleepTimer: SleepTimer,
    sleepTimerDuration: Duration?,
    playbackSpeed: Int,
    trimSilence: Boolean,
    isCasting: Boolean,
    isFavorite: Boolean,
    allowSharingToNotificationJournal: Boolean,
    showShareChooser: Boolean,
    onCollapseClicked: () -> Unit,
    onEpisodeTitleClicked: () -> Unit,
    onPodcastNameClicked: () -> Unit,
    onGoToQueueClicked: () -> Unit,
    onShareClicked: () -> Unit,
    onDismissShareChooser: () -> Unit,
    onReplayClicked: () -> Unit,
    onPauseClicked: () -> Unit,
    onPlayClicked: () -> Unit,
    onSkipClicked: () -> Unit,
    onSeekValueChange: (Float) -> Unit,
    onPlaybackSpeedSet: (Int) -> Unit,
    onToggleTrimSilence: () -> Unit,
    onEndOfEpisodeTimerSet: () -> Unit,
    onCustomTimerSet: (Int) -> Unit,
    onTimerCanceled: () -> Unit,
    onTimerIncrement: () -> Unit,
    onTimerDecrement: () -> Unit,
    onFavoriteClicked: () -> Unit,
    onNotFavoriteClicked: () -> Unit,
) {
    val context = LocalContext.current
    var showSleepTimerControl by remember { mutableStateOf(false) }
    var showSpeedControl by remember { mutableStateOf(false) }

    val formattedPublishDate = episodePublishDate?.let { friendlyPublishDate(publishedDateTime = it) }
    val showAndDate = formatShowAndPublishDate(podcastName = podcastName, publishDate = formattedPublishDate)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        ExpandedTopBar(
            isCasting = isCasting,
            onCollapseClicked = onCollapseClicked,
        )
        ExpandedArtwork(
            episodeArtwork = episodeArtwork,
            episodeTitle = episodeTitle,
            modifier =
                Modifier
                    .weight(1f, fill = false)
                    .padding(vertical = 12.dp),
        )
        ExpandedMetadataAndFavorite(
            episodeTitle = episodeTitle,
            showAndDate = showAndDate,
            isFavorite = isFavorite,
            onEpisodeTitleClicked = onEpisodeTitleClicked,
            onPodcastNameClicked = onPodcastNameClicked,
            onFavoriteClicked = onFavoriteClicked,
            onNotFavoriteClicked = onNotFavoriteClicked,
        )
        Seekbar(
            playing = playingState.isPlaying,
            playedDuration = playedDuration,
            remainingDuration = remainingDuration,
            playProgress = playProgress,
            onSeekValueChange = onSeekValueChange,
            modifier = Modifier.padding(vertical = 8.dp),
        )
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            TransportButtonGroup(
                playingState = playingState,
                onReplayClicked = onReplayClicked,
                onPlayClicked = onPlayClicked,
                onPauseClicked = onPauseClicked,
                onSkipClicked = onSkipClicked,
            )
            UtilityButtonGroup(
                playbackSpeed = playbackSpeed,
                sleepTimer = sleepTimer,
                sleepTimerDuration = sleepTimerDuration,
                hasShareInfo = shareInfo != null,
                onShowSpeedControl = { showSpeedControl = true },
                onShowSleepControl = { showSleepTimerControl = true },
                onGoToQueueClicked = onGoToQueueClicked,
                onShareClicked = onShareClicked,
            )
        }
    }

    BottomSheetDialog(
        show = showSpeedControl,
        onDismissRequest = { showSpeedControl = false },
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SpeedControl(
                selectedValue = playbackSpeed,
                trimSilence = trimSilence,
                onSpeedSet = onPlaybackSpeedSet,
                onTrimSilence = onToggleTrimSilence,
            )
            Spacer(modifier = Modifier.height(16.dp))
            SheetCloseButton(onClick = { showSpeedControl = false })
        }
    }

    BottomSheetDialog(
        show = showSleepTimerControl,
        onDismissRequest = { showSleepTimerControl = false },
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SleepTimerControl(
                sleepTimer = sleepTimer,
                sleepTimerDuration = sleepTimerDuration,
                onEndOfEpisodeTimerSet = {
                    onEndOfEpisodeTimerSet()
                    showSleepTimerControl = false
                },
                onTimerCanceled = {
                    onTimerCanceled()
                    showSleepTimerControl = false
                },
                onTimerDecrement = onTimerDecrement,
                onTimerIncrement = onTimerIncrement,
                onCustomTimerSet = { minutes ->
                    onCustomTimerSet(minutes)
                    showSleepTimerControl = false
                },
            )
            Spacer(modifier = Modifier.height(16.dp))
            SheetCloseButton(onClick = { showSleepTimerControl = false })
        }
    }

    val shareOptions =
        resolvePlayerShareOptions(
            hasShareInfo = shareInfo != null,
            allowSharingToNotificationJournal = allowSharingToNotificationJournal,
        )
    BottomSheetMenu(
        show = showShareChooser && shareOptions.isNotEmpty(),
        onDismissRequest = onDismissShareChooser,
    ) {
        shareOptions.forEach { option ->
            BottomSheetDialogMenuItem(
                startIcon = Icons.Filled.Share,
                text = stringResource(id = option.labelRes),
                onClick = {
                    onDismissShareChooser()
                    when (option) {
                        is PlayerShareOption.Share -> shareInfo?.let(context::sharePodcast)
                        is PlayerShareOption.ShareWithNotificationJournal ->
                            shareInfo?.let(context::sharePodcastWithNotificationJournal)
                    }
                },
            )
        }
    }
}

@Composable
private fun ExpandedTopBar(
    isCasting: Boolean,
    onCollapseClicked: () -> Unit,
) {
    Box(
        modifier = Modifier.fillMaxWidth(),
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier =
                Modifier
                    .align(Alignment.CenterStart)
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onCollapseClicked),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = stringResource(id = R.string.player_collapse),
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        Box(
            modifier =
                Modifier
                    .align(Alignment.Center)
                    .width(36.dp)
                    .height(4.dp)
                    .background(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        shape = CircleShape,
                    ),
        )
        if (isCasting) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier =
                    Modifier
                        .align(Alignment.CenterEnd)
                        .size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.CastConnected,
                        contentDescription = stringResource(id = R.string.player_casting),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ExpandedArtwork(
    episodeArtwork: String,
    episodeTitle: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainer,
            shadowElevation = ExpandedArtworkShadowElevation,
            modifier =
                Modifier
                    .sizeIn(maxWidth = ExpandedArtworkMaxSize, maxHeight = ExpandedArtworkMaxSize)
                    .aspectRatio(1f),
        ) {
            Image(
                url = episodeArtwork,
                contentDescription = episodeTitle,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun ExpandedMetadataAndFavorite(
    episodeTitle: String,
    showAndDate: String,
    isFavorite: Boolean,
    onEpisodeTitleClicked: () -> Unit,
    onPodcastNameClicked: () -> Unit,
    onFavoriteClicked: () -> Unit,
    onNotFavoriteClicked: () -> Unit,
) {
    val view = LocalView.current
    val favoriteDescription =
        stringResource(
            id =
                if (isFavorite) {
                    R.string.episode_controller_mark_not_favorite
                } else {
                    R.string.episode_controller_mark_favorite
                },
        )
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = episodeTitle,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier =
                    Modifier
                        .clip(MaterialTheme.shapes.extraSmall)
                        .clickable(onClick = onEpisodeTitleClicked),
            )
            if (showAndDate.isNotEmpty()) {
                Text(
                    text = showAndDate,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier =
                        Modifier
                            .padding(top = 4.dp)
                            .clip(MaterialTheme.shapes.extraSmall)
                            .clickable(onClick = onPodcastNameClicked),
                )
            }
        }
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier =
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable(
                        role = Role.Button,
                        onClick = {
                            if (isFavorite) {
                                onNotFavoriteClicked()
                                view.performHapticFeedback(HapticFeedbackConstantsCompat.TOGGLE_OFF)
                            } else {
                                onFavoriteClicked()
                                view.performHapticFeedback(HapticFeedbackConstantsCompat.TOGGLE_ON)
                            }
                        },
                    ),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = favoriteDescription,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@Composable
private fun ExpressiveActionSurface(
    containerColor: Color,
    contentColor: Color,
    targetCornerRadius: Dp,
    interactionSource: MutableInteractionSource,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val cornerRadius by animateDpAsState(
        targetValue = targetCornerRadius,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "expressiveButtonCorner",
    )
    val shape = RoundedCornerShape(cornerRadius)
    Surface(
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
        modifier =
            modifier
                .clip(shape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(),
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                )
                .alpha(if (enabled) 1f else DISABLED_ACTION_ALPHA),
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}

@Composable
private fun TransportButtonGroup(
    playingState: PlayingState,
    onReplayClicked: () -> Unit,
    onPlayClicked: () -> Unit,
    onPauseClicked: () -> Unit,
    onSkipClicked: () -> Unit,
) {
    val replayInteraction = remember { MutableInteractionSource() }
    val playInteraction = remember { MutableInteractionSource() }
    val skipInteraction = remember { MutableInteractionSource() }

    ButtonGroup(
        overflowIndicator = {},
        modifier = Modifier.fillMaxWidth(),
        expandedRatio = EXPRESSIVE_EXPANDED_RATIO,
        horizontalArrangement = Arrangement.spacedBy(TransportGroupGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        customItem(
            buttonGroupContent = {
                val isPressed by replayInteraction.collectIsPressedAsState()
                ExpressiveActionSurface(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    targetCornerRadius = if (isPressed) TransportPressedCorner else TransportPillCorner,
                    interactionSource = replayInteraction,
                    onClick = onReplayClicked,
                    modifier =
                        Modifier
                            .weight(TransportSeekWeight)
                            .animateWidth(replayInteraction, compressionLimit = TransportCompressionLimit)
                            .height(TransportButtonHeight),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Replay10,
                        contentDescription = stringResource(id = R.string.replay_10),
                        modifier = Modifier.size(26.dp),
                    )
                }
            },
            menuContent = {},
        )
        customItem(
            buttonGroupContent = {
                ExpandedPlayPauseButton(
                    playingState = playingState,
                    interactionSource = playInteraction,
                    onPlayClicked = onPlayClicked,
                    onPauseClicked = onPauseClicked,
                    modifier =
                        Modifier
                            .weight(TransportPlayWeight)
                            .animateWidth(playInteraction, compressionLimit = TransportCompressionLimit)
                            .height(TransportButtonHeight),
                )
            },
            menuContent = {},
        )
        customItem(
            buttonGroupContent = {
                val isPressed by skipInteraction.collectIsPressedAsState()
                ExpressiveActionSurface(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    targetCornerRadius = if (isPressed) TransportPressedCorner else TransportPillCorner,
                    interactionSource = skipInteraction,
                    onClick = onSkipClicked,
                    modifier =
                        Modifier
                            .weight(TransportSeekWeight)
                            .animateWidth(skipInteraction, compressionLimit = TransportCompressionLimit)
                            .height(TransportButtonHeight),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Forward30,
                        contentDescription = stringResource(id = R.string.skip_30),
                        modifier = Modifier.size(26.dp),
                    )
                }
            },
            menuContent = {},
        )
    }
}

@Composable
private fun ExpandedPlayPauseButton(
    playingState: PlayingState,
    interactionSource: MutableInteractionSource,
    onPlayClicked: () -> Unit,
    onPauseClicked: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val actionState = resolveMiniPlayerPlayActionState(playingState)
    val contentDescription = stringResource(id = actionState.contentDescriptionRes)
    val isPressed by interactionSource.collectIsPressedAsState()
    val targetCorner =
        when {
            isPressed -> TransportPressedCorner
            actionState is MiniPlayerPlayActionState.Paused -> TransportPillCorner
            else -> TransportActiveCorner
        }
    val onClick: (() -> Unit)? =
        when (actionState) {
            is MiniPlayerPlayActionState.Playing -> {
                {
                    onPauseClicked()
                    view.performHapticFeedback(HapticFeedbackConstantsCompat.TOGGLE_OFF)
                }
            }

            is MiniPlayerPlayActionState.Paused -> {
                {
                    onPlayClicked()
                    view.performHapticFeedback(HapticFeedbackConstantsCompat.TOGGLE_ON)
                }
            }

            is MiniPlayerPlayActionState.Loading -> null
        }

    ExpressiveActionSurface(
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        targetCornerRadius = targetCorner,
        interactionSource = interactionSource,
        enabled = onClick != null,
        onClick = { onClick?.invoke() },
        modifier = modifier,
    ) {
        when (actionState) {
            is MiniPlayerPlayActionState.Playing -> {
                Icon(
                    imageVector = Icons.Filled.Pause,
                    contentDescription = contentDescription,
                    modifier = Modifier.size(34.dp),
                )
            }

            is MiniPlayerPlayActionState.Paused -> {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = contentDescription,
                    modifier = Modifier.size(34.dp),
                )
            }

            is MiniPlayerPlayActionState.Loading -> {
                LoadingIndicator(
                    modifier =
                        Modifier
                            .size(28.dp)
                            .semantics { this.contentDescription = contentDescription },
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}

@Composable
private fun UtilityButtonGroup(
    playbackSpeed: Int,
    sleepTimer: SleepTimer,
    sleepTimerDuration: Duration?,
    hasShareInfo: Boolean,
    onShowSpeedControl: () -> Unit,
    onShowSleepControl: () -> Unit,
    onGoToQueueClicked: () -> Unit,
    onShareClicked: () -> Unit,
) {
    val speedInteraction = remember { MutableInteractionSource() }
    val sleepInteraction = remember { MutableInteractionSource() }
    val queueInteraction = remember { MutableInteractionSource() }
    val shareInteraction = remember { MutableInteractionSource() }
    val isSleepActive = sleepTimer !is SleepTimer.None
    val sleepWeight by animateFloatAsState(
        targetValue = if (isSleepActive) UtilitySleepActiveWeight else UtilitySleepInactiveWeight,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "sleepButtonWeight",
    )

    ButtonGroup(
        overflowIndicator = {},
        modifier = Modifier.fillMaxWidth(),
        expandedRatio = EXPRESSIVE_EXPANDED_RATIO,
        horizontalArrangement = Arrangement.spacedBy(UtilityGroupGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        customItem(
            buttonGroupContent = {
                val isPressed by speedInteraction.collectIsPressedAsState()
                val speedText = intSpeedToSpeedForDisplay(speed = playbackSpeed, showX = true)
                val accessibilityLabel = stringResource(id = R.string.player_playback_speed_label, speedText)
                ExpressiveActionSurface(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    targetCornerRadius = if (isPressed) UtilityPressedCorner else UtilityPillCorner,
                    interactionSource = speedInteraction,
                    onClick = onShowSpeedControl,
                    modifier =
                        Modifier
                            .weight(UtilitySpeedWeight)
                            .animateWidth(speedInteraction, compressionLimit = UtilityCompressionLimit)
                            .height(UtilityButtonHeight)
                            .semantics { contentDescription = accessibilityLabel },
                ) {
                    Text(
                        text = speedText,
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                        maxLines = 1,
                    )
                }
            },
            menuContent = {},
        )
        customItem(
            buttonGroupContent = {
                val isPressed by sleepInteraction.collectIsPressedAsState()
                val activeDuration = if (isSleepActive) sleepTimerDuration else null
                val sleepTimerLabel = stringResource(id = R.string.player_sleep_timer)
                val containerColor =
                    if (isSleepActive) {
                        MaterialTheme.colorScheme.tertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    }
                val contentColor =
                    if (isSleepActive) {
                        MaterialTheme.colorScheme.onTertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                val targetCorner =
                    when {
                        isPressed -> UtilityPressedCorner
                        isSleepActive -> UtilitySleepActiveCorner
                        else -> UtilityPillCorner
                    }
                ExpressiveActionSurface(
                    containerColor = containerColor,
                    contentColor = contentColor,
                    targetCornerRadius = targetCorner,
                    interactionSource = sleepInteraction,
                    onClick = onShowSleepControl,
                    modifier =
                        Modifier
                            .weight(sleepWeight)
                            .animateWidth(sleepInteraction, compressionLimit = UtilityCompressionLimit)
                            .height(UtilityButtonHeight)
                            .semantics { contentDescription = sleepTimerLabel },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = if (isSleepActive) Icons.Filled.Bedtime else Icons.Outlined.Bedtime,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        if (activeDuration != null) {
                            Text(
                                text = activeDuration.formatHoursMinutesSeconds(),
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                maxLines = 1,
                            )
                        }
                    }
                }
            },
            menuContent = {},
        )
        customItem(
            buttonGroupContent = {
                val isPressed by queueInteraction.collectIsPressedAsState()
                ExpressiveActionSurface(
                    containerColor =
                        if (isPressed) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                    contentColor =
                        if (isPressed) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    targetCornerRadius = if (isPressed) UtilityPressedCorner else UtilityPillCorner,
                    interactionSource = queueInteraction,
                    onClick = onGoToQueueClicked,
                    modifier =
                        Modifier
                            .weight(UtilityQueueWeight)
                            .animateWidth(queueInteraction, compressionLimit = UtilityCompressionLimit)
                            .height(UtilityButtonHeight),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(id = R.string.library_queue),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Clip,
                        )
                    }
                }
            },
            menuContent = {},
        )
        customItem(
            buttonGroupContent = {
                val isPressed by shareInteraction.collectIsPressedAsState()
                ExpressiveActionSurface(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    targetCornerRadius = if (isPressed) UtilityPressedCorner else UtilityPillCorner,
                    interactionSource = shareInteraction,
                    enabled = hasShareInfo,
                    onClick = onShareClicked,
                    modifier =
                        Modifier
                            .weight(UtilityShareWeight)
                            .animateWidth(shareInteraction, compressionLimit = UtilityCompressionLimit)
                            .height(UtilityButtonHeight),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = stringResource(id = R.string.episode_controller_share),
                        modifier = Modifier.size(18.dp),
                    )
                }
            },
            menuContent = {},
        )
    }
}

@ThemePreview
@Composable
private fun PlayerControlGroupsPreview() {
    PreviewTheme {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                TransportButtonGroup(
                    playingState = PlayingState.PLAYING,
                    onReplayClicked = {},
                    onPlayClicked = {},
                    onPauseClicked = {},
                    onSkipClicked = {},
                )
                UtilityButtonGroup(
                    playbackSpeed = 12,
                    sleepTimer = SleepTimer.Custom(Instant.fromEpochSeconds(0)),
                    sleepTimerDuration = 15.minutes,
                    hasShareInfo = true,
                    onShowSpeedControl = {},
                    onShowSleepControl = {},
                    onGoToQueueClicked = {},
                    onShareClicked = {},
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                TransportButtonGroup(
                    playingState = PlayingState.NOT_PLAYING,
                    onReplayClicked = {},
                    onPlayClicked = {},
                    onPauseClicked = {},
                    onSkipClicked = {},
                )
                UtilityButtonGroup(
                    playbackSpeed = 10,
                    sleepTimer = SleepTimer.None,
                    sleepTimerDuration = null,
                    hasShareInfo = false,
                    onShowSpeedControl = {},
                    onShowSleepControl = {},
                    onGoToQueueClicked = {},
                    onShareClicked = {},
                )
            }
        }
    }
}

@Composable
private fun SheetCloseButton(onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        shape = CircleShape,
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary),
    ) {
        Icon(
            imageVector = Icons.Outlined.Close,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.close),
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Seekbar(
    playing: Boolean,
    playedDuration: Duration,
    remainingDuration: Duration?,
    playProgress: Float,
    onSeekValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    SquigglySlider(
        value = playProgress,
        onValueChange = onSeekValueChange,
        modifier = modifier,
        textStart = playedDuration.formatHoursMinutesSeconds(),
        textEnd = if (remainingDuration != null) "-${remainingDuration.formatHoursMinutesSeconds()}" else "",
        colors =
            SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            ),
        squigglesSpec =
            if (playing) {
                SquigglySlider.SquigglesSpec()
            } else {
                SquigglySlider.SquigglesSpec(amplitude = 0.dp)
            },
        squigglesAnimator = SquigglySlider.rememberSquigglesAnimator(enabled = playing),
    )
}

@Composable
private fun PlayerScreenNotExpanded(
    modifier: Modifier = Modifier,
    clickable: Boolean,
    episodeTitle: String,
    podcastName: String,
    remainingDuration: Duration?,
    episodeArtwork: String,
    playingState: PlayingState,
    playProgress: Float,
    onPlayClicked: () -> Unit,
    onPauseClicked: () -> Unit,
    onClicked: () -> Unit,
) {
    val view = LocalView.current
    val remainingText =
        remainingDuration?.let {
            minutesFormatted(
                minutes = it.inWholeMinutes,
                suffix = stringResource(id = R.string.play_state_button_left),
            )
        }
    val subtitle = formatMiniPlayerSubtitle(podcastName = podcastName, remainingText = remainingText)
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clickable(enabled = clickable, onClick = onClicked)
                .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                url = episodeArtwork,
                contentDescription = episodeTitle,
                modifier =
                    Modifier
                        .size(44.dp)
                        .clip(MaterialTheme.shapes.small),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = episodeTitle,
                    maxLines = 1,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle.isNotEmpty()) {
                    Text(
                        text = subtitle,
                        maxLines = 1,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = MINI_PLAYER_SUBTITLE_ALPHA),
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            MiniPlayerPlayButton(
                playingState = playingState,
                onPlayClicked = {
                    onPlayClicked()
                    view.performHapticFeedback(HapticFeedbackConstantsCompat.TOGGLE_ON)
                },
                onPauseClicked = {
                    onPauseClicked()
                    view.performHapticFeedback(HapticFeedbackConstantsCompat.TOGGLE_OFF)
                },
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        PlayProgressNotExpanded(playProgress = playProgress)
    }
}

@Composable
private fun MiniPlayerPlayButton(
    playingState: PlayingState,
    onPlayClicked: () -> Unit,
    onPauseClicked: () -> Unit,
) {
    val actionState = resolveMiniPlayerPlayActionState(playingState)
    val contentDescription = stringResource(id = actionState.contentDescriptionRes)
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.onSecondaryContainer,
        contentColor = MaterialTheme.colorScheme.secondaryContainer,
        modifier =
            Modifier
                .size(40.dp)
                .clip(MaterialTheme.shapes.small)
                .clickable(
                    enabled = actionState !is MiniPlayerPlayActionState.Loading,
                    role = Role.Button,
                    onClick = {
                        when (actionState) {
                            is MiniPlayerPlayActionState.Playing -> onPauseClicked()
                            is MiniPlayerPlayActionState.Paused -> onPlayClicked()
                            is MiniPlayerPlayActionState.Loading -> Unit
                        }
                    },
                ),
    ) {
        Box(contentAlignment = Alignment.Center) {
            when (actionState) {
                is MiniPlayerPlayActionState.Playing -> {
                    Icon(
                        imageVector = Icons.Filled.Pause,
                        contentDescription = contentDescription,
                        modifier = Modifier.size(24.dp),
                    )
                }

                is MiniPlayerPlayActionState.Paused -> {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = contentDescription,
                        modifier = Modifier.size(24.dp),
                    )
                }

                is MiniPlayerPlayActionState.Loading -> {
                    LoadingIndicator(
                        modifier =
                            Modifier
                                .size(20.dp)
                                .semantics { this.contentDescription = contentDescription },
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayProgressNotExpanded(playProgress: Float) {
    val clampedProgress = clampMiniPlayerProgress(playProgress)
    val activeColor = MaterialTheme.colorScheme.onSecondaryContainer
    val trackColor = activeColor.copy(alpha = MINI_PLAYER_TRACK_ALPHA)
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
                .height(4.dp)
                .clip(CircleShape)
                .background(trackColor),
    ) {
        if (clampedProgress > 0f) {
            Box(
                modifier =
                    Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(clampedProgress)
                        .clip(CircleShape)
                        .background(activeColor),
            )
        }
    }
}

@ThemePreview
@Composable
private fun PlayerScreenPreview_IsPlaying_NotExpanded() {
    PreviewTheme {
        Column(modifier = Modifier.fillMaxWidth()) {
            PlayerScreen(
                expandProgress = 0f,
                state =
                    PlayerViewState(
                        episode = episode(),
                        playingState = PlayingState.PLAYING,
                        sleepTimer = SleepTimer.None,
                        sleepTimerDuration = null,
                        playbackSpeed = 10,
                        isCasting = false,
                    ),
                onNotExpandedHeightKnown = { },
                onEpisodeTitleClicked = { },
                onPodcastNameClicked = { },
                onGoToQueueClicked = { },
                onReplayClicked = { },
                onPauseClicked = { },
                onPlayClicked = { },
                onSkipClicked = { },
                onSeekValueChange = { },
                onPlaybackSpeedSet = { },
                onToggleTrimSilence = { },
                onTimerDecrement = { },
                onTimerIncrement = { },
                onTimerCanceled = { },
                onEndOfEpisodeTimerSet = { },
                onCustomTimerSet = { },
                onNotExpandedPlayerClicked = { },
                onFavoriteClicked = { },
                onNotFavoriteClicked = { },
            )
        }
    }
}

@ThemePreview
@Composable
private fun PlayerScreenPreview_IsNotPlaying_NotExpanded() {
    PreviewTheme {
        Column(modifier = Modifier.fillMaxWidth()) {
            PlayerScreen(
                expandProgress = 0f,
                state =
                    PlayerViewState(
                        episode = episode(),
                        playingState = PlayingState.NOT_PLAYING,
                        sleepTimer = SleepTimer.None,
                        sleepTimerDuration = null,
                        playbackSpeed = 10,
                        isCasting = false,
                    ),
                onNotExpandedHeightKnown = { },
                onEpisodeTitleClicked = { },
                onPodcastNameClicked = { },
                onGoToQueueClicked = { },
                onReplayClicked = { },
                onPauseClicked = { },
                onPlayClicked = { },
                onSkipClicked = { },
                onSeekValueChange = { },
                onPlaybackSpeedSet = { },
                onToggleTrimSilence = { },
                onTimerDecrement = { },
                onTimerIncrement = { },
                onTimerCanceled = { },
                onEndOfEpisodeTimerSet = { },
                onCustomTimerSet = { },
                onNotExpandedPlayerClicked = { },
                onFavoriteClicked = { },
                onNotFavoriteClicked = { },
            )
        }
    }
}

@ThemePreview
@Composable
private fun PlayerScreenPreview_IsPlaying_Expanded() {
    PreviewTheme {
        Column(modifier = Modifier.fillMaxWidth()) {
            PlayerScreen(
                expandProgress = 1f,
                state =
                    PlayerViewState(
                        episode = episode(isFavorite = true),
                        playingState = PlayingState.PLAYING,
                        sleepTimer = SleepTimer.Custom(Instant.fromEpochSeconds(0)),
                        sleepTimerDuration = 15.minutes,
                        playbackSpeed = 12,
                        isCasting = true,
                    ),
                onNotExpandedHeightKnown = { },
                onEpisodeTitleClicked = { },
                onPodcastNameClicked = { },
                onGoToQueueClicked = { },
                onReplayClicked = { },
                onPauseClicked = { },
                onPlayClicked = { },
                onSkipClicked = { },
                onSeekValueChange = { },
                onPlaybackSpeedSet = { },
                onToggleTrimSilence = { },
                onTimerDecrement = { },
                onTimerIncrement = { },
                onTimerCanceled = { },
                onEndOfEpisodeTimerSet = { },
                onCustomTimerSet = { },
                onNotExpandedPlayerClicked = { },
                onFavoriteClicked = { },
                onNotFavoriteClicked = { },
            )
        }
    }
}

@ThemePreview
@Composable
private fun PlayerScreenPreview_IsNotPlaying_Expanded() {
    PreviewTheme {
        PlayerScreen(
            expandProgress = 1f,
            state =
                PlayerViewState(
                    episode = episode(),
                    playingState = PlayingState.NOT_PLAYING,
                    sleepTimer = SleepTimer.None,
                    sleepTimerDuration = null,
                    playbackSpeed = 10,
                    isCasting = false,
                ),
            onNotExpandedHeightKnown = { },
            onEpisodeTitleClicked = { },
            onPodcastNameClicked = { },
            onGoToQueueClicked = { },
            onReplayClicked = { },
            onPauseClicked = { },
            onPlayClicked = { },
            onSkipClicked = { },
            onSeekValueChange = { },
            onPlaybackSpeedSet = { },
            onToggleTrimSilence = { },
            onTimerDecrement = { },
            onTimerIncrement = { },
            onTimerCanceled = { },
            onEndOfEpisodeTimerSet = { },
            onCustomTimerSet = { },
            onNotExpandedPlayerClicked = { },
            onFavoriteClicked = { },
            onNotFavoriteClicked = { },
        )
    }
}
