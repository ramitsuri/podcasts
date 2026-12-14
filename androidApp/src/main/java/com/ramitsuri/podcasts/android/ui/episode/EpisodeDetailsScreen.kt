@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.ramitsuri.podcasts.android.ui.episode

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import androidx.compose.ui.window.Dialog
import be.digitalia.compose.htmlconverter.HtmlStyle
import be.digitalia.compose.htmlconverter.htmlToAnnotatedString
import com.ramitsuri.podcasts.android.R
import com.ramitsuri.podcasts.android.ui.PreviewTheme
import com.ramitsuri.podcasts.android.ui.ThemePreview
import com.ramitsuri.podcasts.android.ui.components.CircularIconButton
import com.ramitsuri.podcasts.android.ui.components.CollapsibleHeaderLayout
import com.ramitsuri.podcasts.android.ui.components.EpisodeControls
import com.ramitsuri.podcasts.android.ui.components.Image
import com.ramitsuri.podcasts.android.ui.components.episode
import com.ramitsuri.podcasts.android.ui.utils.LocalBottomDockPadding
import com.ramitsuri.podcasts.android.utils.friendlyPublishDate
import com.ramitsuri.podcasts.model.Episode
import com.ramitsuri.podcasts.model.PlayingState
import com.ramitsuri.podcasts.model.ui.EpisodeDetailsViewState

private val PodcastArtworkSize = 64.dp

internal fun formatEpisodeSubtitle(
    author: String,
    publishedDate: String?,
): String =
    buildList {
        val trimmedAuthor = author.trim()
        if (trimmedAuthor.isNotEmpty()) {
            add(trimmedAuthor)
        }
        val trimmedDate = publishedDate?.trim().orEmpty()
        if (trimmedDate.isNotEmpty()) {
            add(trimmedDate)
        }
    }.joinToString(" · ")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EpisodeDetailsScreen(
    state: EpisodeDetailsViewState,
    onBack: () -> Unit,
    onPodcastNameClicked: (podcastId: Long) -> Unit,
    onEpisodePlayClicked: (episode: Episode) -> Unit,
    onEpisodePauseClicked: () -> Unit,
    onEpisodeAddToQueueClicked: (episode: Episode) -> Unit,
    onEpisodeRemoveFromQueueClicked: (episode: Episode) -> Unit,
    onEpisodeDownloadClicked: (episode: Episode) -> Unit,
    onEpisodeRemoveDownloadClicked: (episode: Episode) -> Unit,
    onEpisodeCancelDownloadClicked: (episode: Episode) -> Unit,
    onEpisodePlayedClicked: (episodeId: String) -> Unit,
    onEpisodeNotPlayedClicked: (episodeId: String) -> Unit,
    onEpisodeFavoriteClicked: (episodeId: String) -> Unit,
    onEpisodeNotFavoriteClicked: (episodeId: String) -> Unit,
    modifier: Modifier = Modifier,
    onBottomBarOffsetFractionChanged: (Float) -> Unit = {},
) {
    var showErrorDialog by remember { mutableStateOf(false) }
    val bottomDockPadding = LocalBottomDockPadding.current

    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()

    CollapsibleHeaderLayout(
        scrollBehavior = scrollBehavior,
        header = {
            EpisodeDetailsTopBar(onBack = onBack)
        },
        modifier = modifier,
        onBottomBarOffsetFractionChanged = onBottomBarOffsetFractionChanged,
    ) { topPadding ->
        val episode = state.episode
        if (episode != null) {
            EpisodeDetails(
                modifier = Modifier.fillMaxSize(),
                topPadding = topPadding,
                episode = episode,
                playingState = state.playingState,
                allowSharingToNotificationJournal = state.allowSharingToNotificationJournal,
                onPodcastNameClicked = { onPodcastNameClicked(episode.podcastId) },
                onPlayClicked = { onEpisodePlayClicked(episode) },
                onPauseClicked = onEpisodePauseClicked,
                onAddToQueueClicked = { onEpisodeAddToQueueClicked(episode) },
                onRemoveFromQueueClicked = { onEpisodeRemoveFromQueueClicked(episode) },
                onDownloadClicked = { onEpisodeDownloadClicked(episode) },
                onRemoveDownloadClicked = { onEpisodeRemoveDownloadClicked(episode) },
                onCancelDownloadClicked = { onEpisodeCancelDownloadClicked(episode) },
                onPlayedClicked = { onEpisodePlayedClicked(episode.id) },
                onNotPlayedClicked = { onEpisodeNotPlayedClicked(episode.id) },
                onFavoriteClicked = { onEpisodeFavoriteClicked(episode.id) },
                onNotFavoriteClicked = { onEpisodeNotFavoriteClicked(episode.id) },
            )
        } else if (state.loading) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(top = topPadding, bottom = bottomDockPadding),
                contentAlignment = Alignment.Center,
            ) {
                LoadingIndicator(
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        } else {
            LaunchedEffect(Unit) {
                showErrorDialog = true
            }
        }
    }
    if (showErrorDialog) {
        MissingEpisodeErrorDialog(
            onDismiss = {
                showErrorDialog = false
                onBack()
            },
        )
    }
}

@Composable
private fun EpisodeDetailsTopBar(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularIconButton(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(id = R.string.back),
            onClick = onBack,
        )
    }
}

@Composable
private fun EpisodeDetails(
    topPadding: Dp,
    modifier: Modifier = Modifier,
    episode: Episode,
    playingState: PlayingState,
    allowSharingToNotificationJournal: Boolean,
    onPodcastNameClicked: () -> Unit,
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
    val bottomDockPadding = LocalBottomDockPadding.current
    val linkColor = MaterialTheme.colorScheme.primary
    val htmlStyle =
        remember(linkColor) {
            HtmlStyle.DEFAULT.copy(
                linkSpanStyle =
                    SpanStyle(
                        color = linkColor,
                        textDecoration = TextDecoration.Underline,
                    ),
            )
        }
    val convertedText =
        remember(episode.description, htmlStyle) {
            htmlToAnnotatedString(html = episode.description, style = htmlStyle)
        }

    Column(
        modifier =
            modifier
                .verticalScroll(rememberScrollState())
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = topPadding + 4.dp,
                    bottom = bottomDockPadding + 16.dp,
                ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        EpisodeHeaderCard(
            episode = episode,
            playingState = playingState,
            allowSharingToNotificationJournal = allowSharingToNotificationJournal,
            onPodcastNameClicked = onPodcastNameClicked,
            onPlayClicked = onPlayClicked,
            onPauseClicked = onPauseClicked,
            onAddToQueueClicked = onAddToQueueClicked,
            onRemoveFromQueueClicked = onRemoveFromQueueClicked,
            onDownloadClicked = onDownloadClicked,
            onRemoveDownloadClicked = onRemoveDownloadClicked,
            onCancelDownloadClicked = onCancelDownloadClicked,
            onPlayedClicked = onPlayedClicked,
            onNotPlayedClicked = onNotPlayedClicked,
            onFavoriteClicked = onFavoriteClicked,
            onNotFavoriteClicked = onNotFavoriteClicked,
        )
        if (convertedText.text.isNotBlank()) {
            ShowNotesCard(convertedText = convertedText)
        }
    }
}

@Composable
private fun EpisodeHeaderCard(
    episode: Episode,
    playingState: PlayingState,
    allowSharingToNotificationJournal: Boolean,
    onPodcastNameClicked: () -> Unit,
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
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable(role = Role.Button, onClick = onPodcastNameClicked)
                        .padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    url = episode.podcastImageUrl,
                    contentDescription = episode.podcastName.ifBlank { episode.title },
                    modifier =
                        Modifier
                            .size(PodcastArtworkSize)
                            .clip(MaterialTheme.shapes.small),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = episode.podcastName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val datePublished = episode.datePublishedInstant
                    val formattedDate = datePublished?.let { friendlyPublishDate(publishedDateTime = it) }
                    val subtitle =
                        formatEpisodeSubtitle(
                            author = episode.podcastAuthor,
                            publishedDate = formattedDate,
                        )
                    if (subtitle.isNotEmpty()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Text(
                text = episode.title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            EpisodeControls(
                episode = episode,
                playingState = playingState,
                allowSharingToNotificationJournal = allowSharingToNotificationJournal,
                onPlayClicked = onPlayClicked,
                onPauseClicked = onPauseClicked,
                onAddToQueueClicked = onAddToQueueClicked,
                onRemoveFromQueueClicked = onRemoveFromQueueClicked,
                onDownloadClicked = onDownloadClicked,
                onRemoveDownloadClicked = onRemoveDownloadClicked,
                onCancelDownloadClicked = onCancelDownloadClicked,
                onPlayedClicked = onPlayedClicked,
                onNotPlayedClicked = onNotPlayedClicked,
                onFavoriteClicked = onFavoriteClicked,
                onNotFavoriteClicked = onNotFavoriteClicked,
            )
        }
    }
}

@OptIn(ExperimentalTextApi::class)
@Composable
private fun ShowNotesCard(convertedText: AnnotatedString) {
    val uriHandler = LocalUriHandler.current
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(id = R.string.episode_details_show_notes),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            ClickableText(
                style =
                    MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                text = convertedText,
                modifier = Modifier.fillMaxWidth(),
                onClick = { position ->
                    convertedText
                        .getUrlAnnotations(position, position)
                        .firstOrNull()?.let { range ->
                            uriHandler.openUri(range.item.url)
                        }
                },
            )
        }
    }
}

@Composable
private fun MissingEpisodeErrorDialog(
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.generic_error),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                FilledTonalButton(onClick = onDismiss) {
                    Text(
                        text = stringResource(R.string.ok),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun EpisodeDetailsPreviewContent(state: EpisodeDetailsViewState) {
    EpisodeDetailsScreen(
        state = state,
        onBack = {},
        onPodcastNameClicked = {},
        onEpisodePlayClicked = {},
        onEpisodePauseClicked = {},
        onEpisodeAddToQueueClicked = {},
        onEpisodeRemoveFromQueueClicked = {},
        onEpisodeDownloadClicked = {},
        onEpisodeRemoveDownloadClicked = {},
        onEpisodeCancelDownloadClicked = {},
        onEpisodePlayedClicked = {},
        onEpisodeNotPlayedClicked = {},
        onEpisodeFavoriteClicked = {},
        onEpisodeNotFavoriteClicked = {},
    )
}

@ThemePreview
@Composable
private fun EpisodeDetailsPreview() {
    PreviewTheme {
        EpisodeDetailsPreviewContent(
            state = EpisodeDetailsViewState(loading = false, episode = episode()),
        )
    }
}

@ThemePreview
@Composable
private fun EpisodeDetailsLoadingPreview() {
    PreviewTheme {
        EpisodeDetailsPreviewContent(
            state = EpisodeDetailsViewState(loading = true, episode = null),
        )
    }
}
