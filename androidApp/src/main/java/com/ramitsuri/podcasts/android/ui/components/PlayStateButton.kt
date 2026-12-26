@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.ramitsuri.podcasts.android.ui.components

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ramitsuri.podcasts.android.R
import com.ramitsuri.podcasts.android.ui.LocalExtendedColors
import com.ramitsuri.podcasts.android.ui.PreviewTheme
import com.ramitsuri.podcasts.android.ui.ThemePreview
import com.ramitsuri.podcasts.android.utils.minutesFormatted
import com.ramitsuri.podcasts.model.PlayingState
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

private const val STATE_CHANGE_DURATION_MS = 120
private val StateChangeEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private const val IN_PROGRESS_FILL_ALPHA = 0.14f
private val PlayPillCorner = 20.dp
private val PlayActiveCorner = 12.dp
private val PlayPressedCorner = 10.dp

@Composable
internal fun animateControlColor(
    targetValue: Color,
    label: String,
): Color =
    animateColorAsState(
        targetValue = targetValue,
        animationSpec = tween(durationMillis = STATE_CHANGE_DURATION_MS, easing = StateChangeEasing),
        label = label,
    ).value

internal sealed interface PlayPillState {
    val contentDescriptionRes: Int
    val hasLabel: Boolean

    data class Playing(
        @StringRes val labelRes: Int,
        @StringRes override val contentDescriptionRes: Int,
    ) : PlayPillState {
        override val hasLabel: Boolean = true
    }

    data class Loading(
        @StringRes val labelRes: Int,
        @StringRes override val contentDescriptionRes: Int,
    ) : PlayPillState {
        override val hasLabel: Boolean = true
    }

    data class Completed(
        @StringRes val labelRes: Int,
        @StringRes override val contentDescriptionRes: Int,
    ) : PlayPillState {
        override val hasLabel: Boolean = true
    }

    data class InProgress(
        val remainingMinutes: Long?,
        val progress: Float,
        @StringRes override val contentDescriptionRes: Int,
    ) : PlayPillState {
        override val hasLabel: Boolean = remainingMinutes != null
    }

    data class Unplayed(
        val totalMinutes: Long?,
        @StringRes override val contentDescriptionRes: Int,
    ) : PlayPillState {
        override val hasLabel: Boolean = totalMinutes != null
    }
}

internal fun resolvePlayPillState(
    playingState: PlayingState,
    isCompleted: Boolean,
    hasBeenPlayed: Boolean,
    remainingDuration: Duration?,
    progress: Float,
): PlayPillState =
    when (playingState) {
        PlayingState.PLAYING ->
            PlayPillState.Playing(
                labelRes = R.string.play_state_button_playing,
                contentDescriptionRes = R.string.pause,
            )

        PlayingState.LOADING ->
            PlayPillState.Loading(
                labelRes = R.string.play_state_button_loading,
                contentDescriptionRes = R.string.play_state_button_loading,
            )

        PlayingState.NOT_PLAYING ->
            when {
                isCompleted ->
                    PlayPillState.Completed(
                        labelRes = R.string.play_state_button_completed,
                        contentDescriptionRes = R.string.play,
                    )

                hasBeenPlayed ->
                    PlayPillState.InProgress(
                        remainingMinutes = remainingDuration?.inWholeMinutes,
                        progress = progress.coerceIn(0f, 1f),
                        contentDescriptionRes = R.string.play,
                    )

                else ->
                    PlayPillState.Unplayed(
                        totalMinutes = remainingDuration?.inWholeMinutes,
                        contentDescriptionRes = R.string.play,
                    )
            }
    }

internal fun episodePlayProgress(
    durationSeconds: Int?,
    progressInSeconds: Int,
): Float {
    if (durationSeconds == null || durationSeconds <= 0 || progressInSeconds <= 0) {
        return 0f
    }
    return (progressInSeconds.toFloat() / durationSeconds.toFloat()).coerceIn(0f, 1f)
}

@Composable
fun PlayStateButton(
    playingState: PlayingState,
    isCompleted: Boolean,
    hasBeenPlayed: Boolean,
    remainingDuration: Duration?,
    progress: Float = 0f,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val pillState =
        resolvePlayPillState(
            playingState = playingState,
            isCompleted = isCompleted,
            hasBeenPlayed = hasBeenPlayed,
            remainingDuration = remainingDuration,
            progress = progress,
        )

    val (targetContainerColor, targetContentColor) =
        when (pillState) {
            is PlayPillState.Playing,
            is PlayPillState.Loading,
            -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.onPrimary

            is PlayPillState.Completed ->
                MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurfaceVariant

            is PlayPillState.InProgress,
            is PlayPillState.Unplayed,
            -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        }

    val containerColor = animateControlColor(targetContainerColor, label = "playPillContainerColor")
    val contentColor = animateControlColor(targetContentColor, label = "playPillContentColor")
    val isPressed by interactionSource.collectIsPressedAsState()
    val cornerRadius by animateDpAsState(
        targetValue =
            when {
                isPressed -> PlayPressedCorner
                pillState is PlayPillState.Playing -> PlayActiveCorner
                else -> PlayPillCorner
            },
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "playPillCorner",
    )
    val shape = RoundedCornerShape(cornerRadius)

    val progressFillColor = MaterialTheme.colorScheme.primary.copy(alpha = IN_PROGRESS_FILL_ALPHA)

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
                    enabled = pillState !is PlayPillState.Loading,
                    role = Role.Button,
                    onClick = onClick,
                ),
    ) {
        AnimatedContent(
            targetState = pillState,
            transitionSpec = {
                (
                    fadeIn(animationSpec = tween(STATE_CHANGE_DURATION_MS, easing = StateChangeEasing)) togetherWith
                        fadeOut(animationSpec = tween(STATE_CHANGE_DURATION_MS, easing = StateChangeEasing))
                ).using(
                    SizeTransform(
                        clip = false,
                        sizeAnimationSpec = { _, _ ->
                            tween(STATE_CHANGE_DURATION_MS, easing = StateChangeEasing)
                        },
                    )
                )
            },
            label = "PlayPillContentAnimation",
        ) { state ->
            val inProgressFraction = (state as? PlayPillState.InProgress)?.progress ?: 0f
            Row(
                modifier =
                    Modifier
                        .drawBehind {
                            if (inProgressFraction > 0f) {
                                drawRect(
                                    color = progressFillColor,
                                    size = Size(width = size.width * inProgressFraction, height = size.height),
                                )
                            }
                        }
                        .height(40.dp)
                        .padding(horizontal = if (state.hasLabel) 16.dp else 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                when (state) {
                    is PlayPillState.Playing -> {
                        PlayingContent(
                            labelRes = state.labelRes,
                            contentDescriptionRes = state.contentDescriptionRes,
                            contentColor = contentColor,
                        )
                    }

                    is PlayPillState.Loading -> {
                        LoadingContent(
                            labelRes = state.labelRes,
                            contentDescriptionRes = state.contentDescriptionRes,
                            contentColor = contentColor,
                        )
                    }

                    is PlayPillState.Completed -> {
                        CompletedContent(
                            labelRes = state.labelRes,
                            contentDescriptionRes = state.contentDescriptionRes,
                            contentColor = contentColor,
                        )
                    }

                    is PlayPillState.InProgress -> {
                        DurationPlayContent(
                            minutes = state.remainingMinutes,
                            suffix = stringResource(id = R.string.play_state_button_left),
                            contentDescriptionRes = state.contentDescriptionRes,
                            contentColor = contentColor,
                        )
                    }

                    is PlayPillState.Unplayed -> {
                        DurationPlayContent(
                            minutes = state.totalMinutes,
                            suffix = "",
                            contentDescriptionRes = state.contentDescriptionRes,
                            contentColor = contentColor,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompletedContent(
    @StringRes labelRes: Int,
    @StringRes contentDescriptionRes: Int,
    contentColor: Color,
) {
    Icon(
        imageVector = Icons.Filled.Check,
        contentDescription = stringResource(id = contentDescriptionRes),
        tint = LocalExtendedColors.current.success,
        modifier = Modifier.size(18.dp),
    )
    Spacer(modifier = Modifier.width(6.dp))
    Text(
        text = stringResource(id = labelRes),
        style = MaterialTheme.typography.labelLarge,
        color = contentColor,
    )
}

@Composable
private fun PlayingContent(
    @StringRes labelRes: Int,
    @StringRes contentDescriptionRes: Int,
    contentColor: Color,
) {
    PlayingWaveIndicator(
        color = contentColor,
        contentDescription = stringResource(id = contentDescriptionRes),
    )
    Spacer(modifier = Modifier.width(6.dp))
    Text(
        text = stringResource(id = labelRes),
        style = MaterialTheme.typography.labelLarge,
        color = contentColor,
    )
}

@Composable
private fun PlayingWaveIndicator(
    color: Color,
    contentDescription: String,
) {
    val squigglesSpec = SquigglySlider.SquigglesSpec()
    val squigglesAnimator = SquigglySlider.rememberSquigglesAnimator()
    Box(
        modifier =
            Modifier
                .size(width = 24.dp, height = 16.dp)
                .semantics { this.contentDescription = contentDescription },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val path = Path()
            with(SquigglySlider) {
                path.buildSquigglesFor(
                    drawScope = this@Canvas,
                    squigglesSpec = squigglesSpec,
                    startOffset = Offset(0f, center.y),
                    endOffset = Offset(size.width, center.y),
                    animationProgress = squigglesAnimator.animationProgress,
                )
            }
            drawPath(
                path = path,
                color = color,
                style =
                    Stroke(
                        width = squigglesSpec.strokeWidth.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
            )
        }
    }
}

@Composable
private fun DurationPlayContent(
    minutes: Long?,
    suffix: String,
    @StringRes contentDescriptionRes: Int,
    contentColor: Color,
) {
    Icon(
        imageVector = Icons.Filled.PlayArrow,
        contentDescription = stringResource(id = contentDescriptionRes),
        tint = contentColor,
        modifier = Modifier.size(18.dp),
    )
    minutes?.let {
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = minutesFormatted(minutes = it, suffix = suffix),
            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
            color = contentColor,
        )
    }
}

@Composable
private fun LoadingContent(
    @StringRes labelRes: Int,
    @StringRes contentDescriptionRes: Int,
    contentColor: Color,
) {
    val loadingLabel = stringResource(id = contentDescriptionRes)
    LoadingIndicator(
        modifier =
            Modifier
                .size(18.dp)
                .semantics { contentDescription = loadingLabel },
        color = contentColor,
    )
    Spacer(modifier = Modifier.width(6.dp))
    Text(
        text = stringResource(id = labelRes),
        style = MaterialTheme.typography.labelLarge,
        color = contentColor,
    )
}

@ThemePreview
@Composable
private fun PlayStateButtonPreview_Playing() {
    PreviewTheme {
        Column(modifier = Modifier.padding(16.dp)) {
            PlayStateButton(
                playingState = PlayingState.PLAYING,
                hasBeenPlayed = false,
                remainingDuration = 5.minutes,
                isCompleted = false,
                onClick = { },
            )
        }
    }
}

@ThemePreview
@Composable
private fun PlayStateButtonPreview_Loading() {
    PreviewTheme {
        Column(modifier = Modifier.padding(16.dp)) {
            PlayStateButton(
                playingState = PlayingState.LOADING,
                hasBeenPlayed = false,
                remainingDuration = 5.minutes,
                isCompleted = false,
                onClick = { },
            )
        }
    }
}

@ThemePreview
@Composable
private fun PausedPreview_HasBeenPlayed() {
    PreviewTheme {
        Column(modifier = Modifier.padding(16.dp)) {
            PlayStateButton(
                playingState = PlayingState.NOT_PLAYING,
                hasBeenPlayed = true,
                remainingDuration = 65.minutes,
                isCompleted = false,
                progress = 0.45f,
                onClick = { },
            )
        }
    }
}

@ThemePreview
@Composable
private fun PausedPreview_HasNotBeenPlayed() {
    PreviewTheme {
        Column(modifier = Modifier.padding(16.dp)) {
            PlayStateButton(
                playingState = PlayingState.NOT_PLAYING,
                hasBeenPlayed = false,
                remainingDuration = 65.minutes,
                isCompleted = false,
                onClick = { },
            )
        }
    }
}

@ThemePreview
@Composable
private fun PausedPreview_HasBeenPlayed_JustMinutes() {
    PreviewTheme {
        Column(modifier = Modifier.padding(16.dp)) {
            PlayStateButton(
                playingState = PlayingState.NOT_PLAYING,
                hasBeenPlayed = true,
                remainingDuration = 32.minutes,
                isCompleted = false,
                progress = 0.6f,
                onClick = { },
            )
        }
    }
}

@ThemePreview
@Composable
private fun PausedPreview_HasNotBeenPlayed_JustMinutes() {
    PreviewTheme {
        Column(modifier = Modifier.padding(16.dp)) {
            PlayStateButton(
                playingState = PlayingState.NOT_PLAYING,
                hasBeenPlayed = false,
                remainingDuration = 32.minutes,
                isCompleted = false,
                onClick = { },
            )
        }
    }
}

@ThemePreview
@Composable
private fun PausedPreview_DurationNull() {
    PreviewTheme {
        Column(modifier = Modifier.padding(16.dp)) {
            PlayStateButton(
                playingState = PlayingState.NOT_PLAYING,
                hasBeenPlayed = false,
                remainingDuration = null,
                isCompleted = false,
                onClick = { },
            )
        }
    }
}

@ThemePreview
@Composable
private fun CompletedPreview() {
    PreviewTheme {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            PlayStateButton(
                playingState = PlayingState.NOT_PLAYING,
                hasBeenPlayed = false,
                remainingDuration = null,
                isCompleted = true,
                onClick = { },
            )
        }
    }
}
