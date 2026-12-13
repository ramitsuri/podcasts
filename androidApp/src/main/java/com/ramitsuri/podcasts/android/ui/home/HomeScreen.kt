@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.ramitsuri.podcasts.android.ui.home

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Podcasts
import androidx.compose.material3.Badge
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import be.digitalia.compose.htmlconverter.htmlToString
import com.ramitsuri.podcasts.android.R
import com.ramitsuri.podcasts.android.ui.PreviewTheme
import com.ramitsuri.podcasts.android.ui.ThemePreview
import com.ramitsuri.podcasts.android.ui.components.CircularIconButton
import com.ramitsuri.podcasts.android.ui.components.CollapsibleHeaderLayout
import com.ramitsuri.podcasts.android.ui.components.EpisodeControls
import com.ramitsuri.podcasts.android.ui.components.Image
import com.ramitsuri.podcasts.android.ui.components.episode
import com.ramitsuri.podcasts.android.ui.components.podcast
import com.ramitsuri.podcasts.android.ui.utils.LocalBottomDockPadding
import com.ramitsuri.podcasts.android.utils.friendlyPublishDate
import com.ramitsuri.podcasts.model.DownloadStatus
import com.ramitsuri.podcasts.model.Episode
import com.ramitsuri.podcasts.model.PlayingState
import com.ramitsuri.podcasts.model.Podcast
import com.ramitsuri.podcasts.model.ui.HomeViewState
import kotlin.math.roundToInt

// There is 1 Subscriptions item above the list of episodes, and pagination triggers when the
// 10th item from the end becomes visible (1 + 10 = 11).
private const val NEXT_PAGE_PREFETCH_OFFSET = 11
private const val REVIEW_ROTATION_DURATION_MS = 3_000
private const val FULL_ROTATION_DEGREES = 360f
private val SubscriptionTileSize = 80.dp
private val SubscriptionNewBadgeSize = 12.dp
private val EpisodeArtworkSize = 48.dp
private val EmptyIconContainerSize = 72.dp
private val EmptyIconSize = 36.dp

internal fun shouldRequestNextHomePage(
    hasEpisodes: Boolean,
    lastVisibleItemIndex: Int?,
    totalItemsCount: Int,
): Boolean =
    hasEpisodes &&
        lastVisibleItemIndex != null &&
        lastVisibleItemIndex >= totalItemsCount - NEXT_PAGE_PREFETCH_OFFSET

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: HomeViewState,
    scrollToTop: Boolean,
    onScrolledToTop: () -> Unit,
    onSettingsClicked: () -> Unit,
    onImportSubscriptionsClicked: () -> Unit,
    onPodcastClicked: (podcastId: Long) -> Unit,
    onPodcastHasNewSeen: (podcastId: Long) -> Boolean,
    onMorePodcastsClicked: () -> Unit,
    onEpisodeClicked: (episodeId: String, podcastId: Long) -> Unit,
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
    onBottomBarVisibilityChanged: (Boolean) -> Unit = {},
    onNextPageRequested: () -> Unit,
    onYearEndReviewClicked: (Int) -> Unit,
    onRefresh: () -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
    val lazyListState = rememberLazyListState()
    LaunchedEffect(scrollToTop) {
        if (scrollToTop) {
            lazyListState.animateScrollToItem(0)
            scrollBehavior.state.heightOffset = 0f
            onScrolledToTop()
        }
    }
    val hasEpisodes by rememberUpdatedState(state.episodes.isNotEmpty())
    val shouldLoadMoreItems by remember {
        derivedStateOf {
            val lastVisibleItem = lazyListState.layoutInfo.visibleItemsInfo.lastOrNull()
            val totalItemsCount = lazyListState.layoutInfo.totalItemsCount
            shouldRequestNextHomePage(
                hasEpisodes = hasEpisodes,
                lastVisibleItemIndex = lastVisibleItem?.index,
                totalItemsCount = totalItemsCount,
            )
        }
    }
    LaunchedEffect(shouldLoadMoreItems) {
        if (shouldLoadMoreItems) {
            onNextPageRequested()
        }
    }
    val hapticFeedback = LocalHapticFeedback.current
    val bottomDockPadding = LocalBottomDockPadding.current

    val pullToRefreshState = rememberPullToRefreshState()
    CollapsibleHeaderLayout(
        scrollBehavior = scrollBehavior,
        header = {
            HomeHeader(onSettingsClicked = onSettingsClicked)
        },
        modifier = modifier,
        onBottomBarVisibilityChanged = onBottomBarVisibilityChanged,
    ) { topPadding ->
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize(),
            state = pullToRefreshState,
            indicator = {
                PullToRefreshDefaults.LoadingIndicator(
                    state = pullToRefreshState,
                    isRefreshing = state.isRefreshing,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            },
        ) {
            LazyColumn(
                state = lazyListState,
                modifier = Modifier.fillMaxSize(),
                contentPadding =
                    PaddingValues(
                        top = topPadding,
                        bottom = bottomDockPadding + 16.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (state.subscribedPodcasts.isNotEmpty()) {
                    item(key = "subscriptions", contentType = "subscriptions") {
                        Subscriptions(
                            podcasts = state.subscribedPodcasts,
                            yearEndReviewYear = state.yearEndReviewYear,
                            onPodcastClicked = { onPodcastClicked(it.id) },
                            onPodcastLongClicked = {
                                val hadNewEpisodes = onPodcastHasNewSeen(it.id)
                                if (hadNewEpisodes) {
                                    hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                            },
                            onMoreClicked = onMorePodcastsClicked,
                            onReviewItemClicked = onYearEndReviewClicked,
                        )
                    }
                }
                if (state.episodes.isEmpty()) {
                    item(key = "empty_state", contentType = "empty_state") {
                        HomeEmptyState(
                            onImportSubscriptionsClicked = onImportSubscriptionsClicked,
                            modifier =
                                if (state.subscribedPodcasts.isEmpty()) {
                                    Modifier.fillParentMaxSize()
                                } else {
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 32.dp)
                                },
                        )
                    }
                } else {
                    items(key = { it.id }, contentType = { "episode" }, items = state.episodes) { episode ->
                        HomeEpisodeCard(
                            episode = episode,
                            playingState = state.playingStateFor(episode.id),
                            onClicked = { onEpisodeClicked(episode.id, episode.podcastId) },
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
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeHeader(
    onSettingsClicked: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(id = R.string.app_name),
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.primary,
        )
        CircularIconButton(
            imageVector = Icons.Filled.Settings,
            contentDescription = stringResource(id = R.string.settings),
            onClick = onSettingsClicked,
        )
    }
}

@Composable
private fun Subscriptions(
    podcasts: List<Podcast>,
    yearEndReviewYear: Int?,
    onPodcastClicked: (Podcast) -> Unit,
    onPodcastLongClicked: (Podcast) -> Unit,
    onMoreClicked: () -> Unit,
    onReviewItemClicked: (Int) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(id = R.string.subscriptions),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier =
                    Modifier
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onMoreClicked),
            ) {
                Text(
                    text = stringResource(id = R.string.more),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (yearEndReviewYear != null) {
                item(key = "year_end_review", contentType = "year_end_review") {
                    YearEndReviewItem(
                        year = yearEndReviewYear,
                        onClicked = { onReviewItemClicked(yearEndReviewYear) },
                    )
                }
            }
            items(items = podcasts, key = { it.id }, contentType = { "podcast" }) { podcast ->
                SubscribedPodcastItem(
                    title = podcast.title,
                    artwork = podcast.artwork,
                    hasNewEpisodes = podcast.hasNewEpisodes,
                    onClicked = { onPodcastClicked(podcast) },
                    onLongClicked = { onPodcastLongClicked(podcast) },
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SubscribedPodcastItem(
    title: String,
    artwork: String,
    hasNewEpisodes: Boolean,
    onClicked: () -> Unit,
    onLongClicked: () -> Unit,
) {
    Box {
        val tileModifier =
            Modifier
                .size(SubscriptionTileSize)
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .let { base ->
                    if (hasNewEpisodes) {
                        base.border(
                            width = 2.dp,
                            color = MaterialTheme.colorScheme.primary,
                            shape = MaterialTheme.shapes.medium,
                        )
                    } else {
                        base
                    }
                }
                .combinedClickable(
                    onClick = onClicked,
                    onLongClick = onLongClicked,
                )
        Box(modifier = tileModifier) {
            Image(
                url = artwork,
                contentDescription = title,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(4.dp)
                        .clip(MaterialTheme.shapes.small),
            )
        }
        if (hasNewEpisodes) {
            Badge(
                containerColor = MaterialTheme.colorScheme.primary,
                modifier =
                    Modifier
                        .size(SubscriptionNewBadgeSize)
                        .border(2.dp, color = MaterialTheme.colorScheme.surface, shape = CircleShape)
                        .align(Alignment.TopEnd),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun YearEndReviewItem(
    year: Int,
    onClicked: () -> Unit,
) {
    val brush =
        remember {
            Brush.sweepGradient(
                listOf(
                    Color(0xFF0000FF),
                    Color(0xFFCC0000),
                    Color(0xFF00AA00),
                ),
            )
        }
    val infiniteTransition = rememberInfiniteTransition(label = "yearEndReviewBorder")
    val angleState =
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = FULL_ROTATION_DEGREES,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(REVIEW_ROTATION_DURATION_MS, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart,
                ),
            label = "yearEndReviewBorderAngle",
        )

    Box(
        modifier =
            Modifier
                .clip(MaterialTheme.shapes.small)
                .size(SubscriptionTileSize)
                .drawWithContent {
                    rotate(angleState.value) {
                        drawCircle(
                            brush = brush,
                            radius = size.width,
                        )
                    }
                    drawContent()
                }
                .combinedClickable(
                    onClick = onClicked,
                ),
    ) {
        Column(
            modifier =
                Modifier
                    .size(76.dp)
                    .align(Alignment.Center)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.background),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                text = stringResource(R.string.year_end_review, year),
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun HomeEmptyState(
    onImportSubscriptionsClicked: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(horizontal = 32.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(EmptyIconContainerSize),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Outlined.Podcasts,
                    contentDescription = null,
                    modifier = Modifier.size(EmptyIconSize),
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(id = R.string.home_empty_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(id = R.string.home_empty_info),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(20.dp))
        FilledTonalButton(onClick = onImportSubscriptionsClicked) {
            Text(
                text = stringResource(id = R.string.home_import_subscriptions),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun HomeEpisodeCard(
    episode: Episode,
    playingState: PlayingState,
    onClicked: () -> Unit,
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
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(MaterialTheme.shapes.large)
                .clickable(onClick = onClicked),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    url = episode.podcastImageUrl,
                    contentDescription = episode.title,
                    modifier =
                        Modifier
                            .size(EpisodeArtworkSize)
                            .clip(MaterialTheme.shapes.small),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = episode.podcastName,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val datePublished = episode.datePublishedInstant
                    if (datePublished != null) {
                        Text(
                            text = friendlyPublishDate(publishedDateTime = datePublished),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = episode.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val description = remember(episode.description) { htmlToString(episode.description).trim() }
                if (description.isNotEmpty()) {
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            EpisodeControls(
                episode = episode,
                playingState = playingState,
                allowSharingToNotificationJournal = false,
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

@Composable
private fun HomeScreenPreviewContent(state: HomeViewState) {
    HomeScreen(
        state = state,
        scrollToTop = false,
        onScrolledToTop = {},
        onSettingsClicked = {},
        onImportSubscriptionsClicked = {},
        onPodcastClicked = {},
        onPodcastHasNewSeen = { false },
        onMorePodcastsClicked = {},
        onEpisodeClicked = { _, _ -> },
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
        onNextPageRequested = {},
        onYearEndReviewClicked = {},
        onRefresh = {},
    )
}

@ThemePreview
@Composable
private fun HomeScreenPreview_Loaded() {
    PreviewTheme {
        HomeScreenPreviewContent(
            state =
                HomeViewState(
                    subscribedPodcasts =
                        listOf(
                            podcast(id = 1, hasNewEpisodes = true),
                            podcast(id = 2, hasNewEpisodes = false),
                        ),
                    episodes =
                        listOf(
                            episode(downloadStatus = DownloadStatus.DOWNLOADING, downloadProgress = 0.65),
                            episode(
                                queuePosition = 1,
                                downloadStatus = DownloadStatus.DOWNLOADED,
                                downloadProgress = 1.0,
                            ).copy(id = "2"),
                        ),
                    currentlyPlayingEpisodeId = "2",
                    currentlyPlayingEpisodeState = PlayingState.PLAYING,
                ),
        )
    }
}

@ThemePreview
@Composable
private fun HomeScreenPreview_Empty() {
    PreviewTheme {
        HomeScreenPreviewContent(state = HomeViewState())
    }
}

@ThemePreview
@Composable
private fun EpisodeItemPreview() {
    PreviewTheme {
        HomeEpisodeCard(
            episode = episode(),
            playingState = PlayingState.NOT_PLAYING,
            onClicked = { },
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
private fun SubscribedPodcastItemPreview_HasNewEpisodes() {
    PreviewTheme {
        val podcast = podcast(hasNewEpisodes = true)
        SubscribedPodcastItem(
            title = podcast.title,
            hasNewEpisodes = podcast.hasNewEpisodes,
            artwork = "",
            onClicked = { },
            onLongClicked = { },
        )
    }
}

@ThemePreview
@Composable
private fun SubscribedPodcastItemPreview() {
    PreviewTheme {
        val podcast = podcast(hasNewEpisodes = false)
        SubscribedPodcastItem(
            title = podcast.title,
            hasNewEpisodes = podcast.hasNewEpisodes,
            artwork = "",
            onClicked = { },
            onLongClicked = { },
        )
    }
}
