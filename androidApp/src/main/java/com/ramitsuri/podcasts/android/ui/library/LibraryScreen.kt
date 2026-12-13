@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.ramitsuri.podcasts.android.ui.library

import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.ArrowCircleDown
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.view.HapticFeedbackConstantsCompat
import com.ramitsuri.podcasts.android.R
import com.ramitsuri.podcasts.android.ui.PreviewTheme
import com.ramitsuri.podcasts.android.ui.ThemePreview
import com.ramitsuri.podcasts.android.ui.components.BottomSheetDialogMenuItem
import com.ramitsuri.podcasts.android.ui.components.BottomSheetMenu
import com.ramitsuri.podcasts.android.ui.components.CircularIconButton
import com.ramitsuri.podcasts.android.ui.components.CollapsibleHeaderLayout
import com.ramitsuri.podcasts.android.ui.components.EpisodeControls
import com.ramitsuri.podcasts.android.ui.components.Image
import com.ramitsuri.podcasts.android.ui.components.episode
import com.ramitsuri.podcasts.android.ui.components.podcast
import com.ramitsuri.podcasts.android.ui.utils.LocalBottomDockPadding
import com.ramitsuri.podcasts.android.utils.dateFormatted
import com.ramitsuri.podcasts.android.utils.friendlyPublishDate
import com.ramitsuri.podcasts.model.DownloadStatus
import com.ramitsuri.podcasts.model.Episode
import com.ramitsuri.podcasts.model.PlayingState
import com.ramitsuri.podcasts.model.Podcast
import com.ramitsuri.podcasts.model.QueueSort
import com.ramitsuri.podcasts.model.ui.EpisodeHistory
import com.ramitsuri.podcasts.model.ui.LibraryTabState
import com.ramitsuri.podcasts.model.ui.LibraryViewState
import com.ramitsuri.podcasts.navigation.LibraryTab
import kotlinx.datetime.LocalDate
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.ReorderableLazyListState
import sh.calvin.reorderable.rememberReorderableLazyListState
import kotlin.math.roundToInt
import kotlin.time.Instant

private const val TAB_STATE_ANIMATION_MS = 120
private val TabStateEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private val SheetTopCornerRadius = 28.dp
private val PullToRefreshThreshold = 200.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    state: LibraryViewState,
    onSettingsClicked: () -> Unit,
    onTabSelected: (LibraryTab) -> Unit,
    onPodcastClicked: (podcastId: Long) -> Unit,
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
    onEpisodesRearranged: (from: Int, to: Int) -> Unit,
    onEpisodesSortRequested: (QueueSort) -> Unit,
    modifier: Modifier = Modifier,
    onBottomBarVisibilityChanged: (Boolean) -> Unit = {},
) {
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()

    CollapsibleHeaderLayout(
        scrollBehavior = scrollBehavior,
        header = {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background)
                        .statusBarsPadding(),
            ) {
                LibraryHeader(onSettingsClicked = onSettingsClicked)
                LibraryTabSelector(
                    selectedTab = state.selectedTab,
                    onTabSelected = onTabSelected,
                )
            }
        },
        modifier = modifier,
        onBottomBarVisibilityChanged = onBottomBarVisibilityChanged,
    ) { topPadding ->
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape =
                RoundedCornerShape(
                    topStart = SheetTopCornerRadius,
                    topEnd = SheetTopCornerRadius,
                ),
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(top = topPadding),
        ) {
            AnimatedContent(
                targetState = state.tabState,
                transitionSpec = {
                    val initialTab = initialState.toLibraryTab()
                    val targetTab = targetState.toLibraryTab()
                    if (targetTab == initialTab) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else if (targetTab.ordinal > initialTab.ordinal) {
                        (
                            slideInHorizontally(
                                animationSpec = tween(durationMillis = 200, easing = TabStateEasing),
                                initialOffsetX = { fullWidth -> fullWidth },
                            ) + fadeIn(animationSpec = tween(durationMillis = 200, easing = TabStateEasing))
                        ) togetherWith (
                            slideOutHorizontally(
                                animationSpec = tween(durationMillis = 200, easing = TabStateEasing),
                                targetOffsetX = { fullWidth -> -fullWidth },
                            ) + fadeOut(animationSpec = tween(durationMillis = 200, easing = TabStateEasing))
                        )
                    } else {
                        (
                            slideInHorizontally(
                                animationSpec = tween(durationMillis = 200, easing = TabStateEasing),
                                initialOffsetX = { fullWidth -> -fullWidth },
                            ) + fadeIn(animationSpec = tween(durationMillis = 200, easing = TabStateEasing))
                        ) togetherWith (
                            slideOutHorizontally(
                                animationSpec = tween(durationMillis = 200, easing = TabStateEasing),
                                targetOffsetX = { fullWidth -> fullWidth },
                            ) + fadeOut(animationSpec = tween(durationMillis = 200, easing = TabStateEasing))
                        )
                    }
                },
                label = "LibraryTabContentAnimation",
                modifier = Modifier.clipToBounds(),
            ) { tabState ->
                when (tabState) {
                    is LibraryTabState.Subscriptions -> {
                        SubscriptionsTabContent(
                            state = tabState,
                            onPodcastClicked = onPodcastClicked,
                        )
                    }

                    is LibraryTabState.Queue -> {
                        QueueTabContent(
                            state = tabState,
                            onEpisodeClicked = onEpisodeClicked,
                            onEpisodePlayClicked = onEpisodePlayClicked,
                            onEpisodePauseClicked = onEpisodePauseClicked,
                            onEpisodeRemoveFromQueueClicked = onEpisodeRemoveFromQueueClicked,
                            onEpisodeDownloadClicked = onEpisodeDownloadClicked,
                            onEpisodeRemoveDownloadClicked = onEpisodeRemoveDownloadClicked,
                            onEpisodeCancelDownloadClicked = onEpisodeCancelDownloadClicked,
                            onEpisodePlayedClicked = onEpisodePlayedClicked,
                            onEpisodeNotPlayedClicked = onEpisodeNotPlayedClicked,
                            onEpisodeFavoriteClicked = onEpisodeFavoriteClicked,
                            onEpisodeNotFavoriteClicked = onEpisodeNotFavoriteClicked,
                            onEpisodesRearranged = onEpisodesRearranged,
                            onEpisodesSortRequested = onEpisodesSortRequested,
                        )
                    }

                    is LibraryTabState.Downloads -> {
                        EpisodeListTabContent(
                            isLoading = tabState.isLoading,
                            episodes = tabState.episodes,
                            currentlyPlayingEpisodeId = tabState.currentlyPlayingEpisodeId,
                            currentlyPlayingEpisodeState = tabState.currentlyPlayingEpisodeState,
                            emptyIcon = Icons.Outlined.ArrowCircleDown,
                            emptyIconContentDescription = stringResource(id = R.string.library_downloads),
                            emptyTitle = stringResource(id = R.string.downloads_empty_title),
                            emptyInfo = stringResource(id = R.string.downloads_empty_info),
                            onEpisodeClicked = onEpisodeClicked,
                            onEpisodePlayClicked = onEpisodePlayClicked,
                            onEpisodePauseClicked = onEpisodePauseClicked,
                            onEpisodeAddToQueueClicked = onEpisodeAddToQueueClicked,
                            onEpisodeRemoveFromQueueClicked = onEpisodeRemoveFromQueueClicked,
                            onEpisodeDownloadClicked = onEpisodeDownloadClicked,
                            onEpisodeRemoveDownloadClicked = onEpisodeRemoveDownloadClicked,
                            onEpisodeCancelDownloadClicked = onEpisodeCancelDownloadClicked,
                            onEpisodePlayedClicked = onEpisodePlayedClicked,
                            onEpisodeNotPlayedClicked = onEpisodeNotPlayedClicked,
                            onEpisodeFavoriteClicked = onEpisodeFavoriteClicked,
                            onEpisodeNotFavoriteClicked = onEpisodeNotFavoriteClicked,
                        )
                    }

                    is LibraryTabState.Favorites -> {
                        EpisodeListTabContent(
                            isLoading = tabState.isLoading,
                            episodes = tabState.episodes,
                            currentlyPlayingEpisodeId = tabState.currentlyPlayingEpisodeId,
                            currentlyPlayingEpisodeState = tabState.currentlyPlayingEpisodeState,
                            emptyIcon = Icons.Filled.FavoriteBorder,
                            emptyIconContentDescription = stringResource(id = R.string.library_favorites),
                            emptyTitle = stringResource(id = R.string.favorites_empty_title),
                            emptyInfo = stringResource(id = R.string.favorites_empty_info),
                            onEpisodeClicked = onEpisodeClicked,
                            onEpisodePlayClicked = onEpisodePlayClicked,
                            onEpisodePauseClicked = onEpisodePauseClicked,
                            onEpisodeAddToQueueClicked = onEpisodeAddToQueueClicked,
                            onEpisodeRemoveFromQueueClicked = onEpisodeRemoveFromQueueClicked,
                            onEpisodeDownloadClicked = onEpisodeDownloadClicked,
                            onEpisodeRemoveDownloadClicked = onEpisodeRemoveDownloadClicked,
                            onEpisodeCancelDownloadClicked = onEpisodeCancelDownloadClicked,
                            onEpisodePlayedClicked = onEpisodePlayedClicked,
                            onEpisodeNotPlayedClicked = onEpisodeNotPlayedClicked,
                            onEpisodeFavoriteClicked = onEpisodeFavoriteClicked,
                            onEpisodeNotFavoriteClicked = onEpisodeNotFavoriteClicked,
                        )
                    }

                    is LibraryTabState.History -> {
                        HistoryTabContent(
                            state = tabState,
                            onEpisodeClicked = onEpisodeClicked,
                            onEpisodePlayClicked = onEpisodePlayClicked,
                            onEpisodePauseClicked = onEpisodePauseClicked,
                            onEpisodeAddToQueueClicked = onEpisodeAddToQueueClicked,
                            onEpisodeRemoveFromQueueClicked = onEpisodeRemoveFromQueueClicked,
                            onEpisodeDownloadClicked = onEpisodeDownloadClicked,
                            onEpisodeRemoveDownloadClicked = onEpisodeRemoveDownloadClicked,
                            onEpisodeCancelDownloadClicked = onEpisodeCancelDownloadClicked,
                            onEpisodePlayedClicked = onEpisodePlayedClicked,
                            onEpisodeNotPlayedClicked = onEpisodeNotPlayedClicked,
                            onEpisodeFavoriteClicked = onEpisodeFavoriteClicked,
                            onEpisodeNotFavoriteClicked = onEpisodeNotFavoriteClicked,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryHeader(onSettingsClicked: () -> Unit) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(id = R.string.nav_library),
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
private fun LibraryTabSelector(
    selectedTab: LibraryTab,
    onTabSelected: (LibraryTab) -> Unit,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(selectedTab) {
        listState.animateScrollToItem(selectedTab.ordinal)
    }

    LazyRow(
        state = listState,
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
    ) {
        items(items = LibraryTab.entries, key = { it.name }) { tab ->
            val selected = tab == selectedTab
            val containerColor by animateColorAsState(
                targetValue =
                    if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                animationSpec = tween(durationMillis = TAB_STATE_ANIMATION_MS, easing = TabStateEasing),
                label = "libraryTabContainerColor",
            )
            val contentColor by animateColorAsState(
                targetValue =
                    if (selected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                animationSpec = tween(durationMillis = TAB_STATE_ANIMATION_MS, easing = TabStateEasing),
                label = "libraryTabContentColor",
            )
            Surface(
                shape = CircleShape,
                color = containerColor,
                contentColor = contentColor,
                modifier =
                    Modifier
                        .clip(CircleShape)
                        .selectable(
                            selected = selected,
                            role = Role.Tab,
                            onClick = { onTabSelected(tab) },
                        ),
            ) {
                Text(
                    text = stringResource(id = tab.labelRes()),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                )
            }
        }
    }
}

@StringRes
private fun LibraryTab.labelRes(): Int =
    when (this) {
        LibraryTab.SUBSCRIPTIONS -> R.string.subscriptions
        LibraryTab.QUEUE -> R.string.library_queue
        LibraryTab.DOWNLOADS -> R.string.library_downloads
        LibraryTab.FAVORITES -> R.string.library_favorites
        LibraryTab.HISTORY -> R.string.library_history
    }

private fun LibraryTabState.toLibraryTab(): LibraryTab =
    when (this) {
        is LibraryTabState.Subscriptions -> LibraryTab.SUBSCRIPTIONS
        is LibraryTabState.Queue -> LibraryTab.QUEUE
        is LibraryTabState.Downloads -> LibraryTab.DOWNLOADS
        is LibraryTabState.Favorites -> LibraryTab.FAVORITES
        is LibraryTabState.History -> LibraryTab.HISTORY
    }

@Composable
private fun SubscriptionsTabContent(
    state: LibraryTabState.Subscriptions,
    onPodcastClicked: (podcastId: Long) -> Unit,
) {
    when {
        state.isLoading -> Unit
        state.subscribedPodcasts.isEmpty() -> {
            LibraryEmptyState(
                icon = Icons.Outlined.Subscriptions,
                iconContentDescription = stringResource(id = R.string.subscriptions),
                title = stringResource(id = R.string.subscriptions_empty_title),
                info = stringResource(id = R.string.subscriptions_empty_info),
            )
        }

        else -> {
            val bottomDockPadding = LocalBottomDockPadding.current
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding =
                    PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 16.dp,
                        bottom = bottomDockPadding + 16.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(items = state.subscribedPodcasts, key = { it.id }) { podcast ->
                    SubscriptionRow(
                        podcast = podcast,
                        onClick = { onPodcastClicked(podcast.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SubscriptionRow(
    podcast: Podcast,
    onClick: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .clickable(onClick = onClick),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                url = podcast.artwork,
                contentDescription = podcast.title,
                modifier =
                    Modifier
                        .size(48.dp)
                        .clip(MaterialTheme.shapes.extraSmall),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = podcast.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (podcast.author.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = podcast.author,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QueueTabContent(
    state: LibraryTabState.Queue,
    onEpisodeClicked: (episodeId: String, podcastId: Long) -> Unit,
    onEpisodePlayClicked: (episode: Episode) -> Unit,
    onEpisodePauseClicked: () -> Unit,
    onEpisodeRemoveFromQueueClicked: (episode: Episode) -> Unit,
    onEpisodeDownloadClicked: (episode: Episode) -> Unit,
    onEpisodeRemoveDownloadClicked: (episode: Episode) -> Unit,
    onEpisodeCancelDownloadClicked: (episode: Episode) -> Unit,
    onEpisodePlayedClicked: (episodeId: String) -> Unit,
    onEpisodeNotPlayedClicked: (episodeId: String) -> Unit,
    onEpisodeFavoriteClicked: (episodeId: String) -> Unit,
    onEpisodeNotFavoriteClicked: (episodeId: String) -> Unit,
    onEpisodesRearranged: (from: Int, to: Int) -> Unit,
    onEpisodesSortRequested: (QueueSort) -> Unit,
) {
    when {
        state.isLoading -> Unit
        state.episodes.isEmpty() -> {
            LibraryEmptyState(
                icon = Icons.AutoMirrored.Default.PlaylistAdd,
                iconContentDescription = stringResource(id = R.string.library_queue),
                title = stringResource(id = R.string.queue_empty_title),
                info = stringResource(id = R.string.queue_empty_info),
            )
        }

        else -> {
            var showSortMenu by remember { mutableStateOf(false) }
            val view = LocalView.current
            val lazyListState = rememberLazyListState()
            val reorderableLazyColumnState =
                rememberReorderableLazyListState(lazyListState) { from, to ->
                    onEpisodesRearranged(from.index, to.index)
                    view.performHapticFeedback(HapticFeedbackConstantsCompat.CONFIRM)
                }

            val pullToRefreshState = rememberPullToRefreshState()
            var showQueueSize by remember { mutableStateOf(false) }
            val itemsInQueue =
                pluralStringResource(
                    id = R.plurals.queue_items_in_queue,
                    count = state.episodes.size,
                    state.episodes.size,
                )
            val context = LocalContext.current
            LaunchedEffect(showQueueSize) {
                if (showQueueSize) {
                    Toast.makeText(context, itemsInQueue, Toast.LENGTH_SHORT).show()
                    showQueueSize = false
                }
            }

            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier =
                            Modifier
                                .clip(CircleShape)
                                .clickable(role = Role.Button, onClick = { showSortMenu = true }),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Sort,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(id = R.string.sort),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
                val bottomDockPadding = LocalBottomDockPadding.current
                Box(
                    modifier =
                        Modifier
                            .weight(1f)
                            .pullToRefresh(
                                isRefreshing = false,
                                state = pullToRefreshState,
                                threshold = PullToRefreshThreshold,
                                onRefresh = { showQueueSize = true },
                            ),
                ) {
                    LazyColumn(
                        state = lazyListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding =
                            PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 4.dp,
                                bottom = bottomDockPadding + 16.dp,
                            ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(state.episodes, key = { it.id }) { episode ->
                            QueueEpisodeCard(
                                reorderableLazyColumnState = reorderableLazyColumnState,
                                episode = episode,
                                playingState =
                                    playingStateFor(
                                        episodeId = episode.id,
                                        currentlyPlayingEpisodeId = state.currentlyPlayingEpisodeId,
                                        currentlyPlayingEpisodeState = state.currentlyPlayingEpisodeState,
                                    ),
                                onClicked = { onEpisodeClicked(episode.id, episode.podcastId) },
                                onPlayClicked = { onEpisodePlayClicked(episode) },
                                onPauseClicked = onEpisodePauseClicked,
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
                    PullToRefreshDefaults.LoadingIndicator(
                        state = pullToRefreshState,
                        isRefreshing = false,
                        modifier = Modifier.align(Alignment.TopCenter),
                    )
                }
            }

            QueueSortMenu(
                showMenu = showSortMenu,
                onEpisodesSortRequested = {
                    showSortMenu = false
                    onEpisodesSortRequested(it)
                },
                onDismiss = { showSortMenu = false },
            )
        }
    }
}

@Composable
private fun QueueSortMenu(
    showMenu: Boolean,
    onEpisodesSortRequested: (QueueSort) -> Unit,
    onDismiss: () -> Unit,
) {
    BottomSheetMenu(
        show = showMenu,
        onDismissRequest = onDismiss,
    ) {
        BottomSheetDialogMenuItem(
            text = stringResource(id = R.string.queue_sort_duration_shortest),
            onClick = { onEpisodesSortRequested(QueueSort.SHORTEST) },
        )
        BottomSheetDialogMenuItem(
            text = stringResource(id = R.string.queue_sort_duration_longest),
            onClick = { onEpisodesSortRequested(QueueSort.LONGEST) },
        )
        BottomSheetDialogMenuItem(
            text = stringResource(id = R.string.queue_sort_oldest),
            onClick = { onEpisodesSortRequested(QueueSort.OLDEST) },
        )
        BottomSheetDialogMenuItem(
            text = stringResource(id = R.string.queue_sort_newest),
            onClick = { onEpisodesSortRequested(QueueSort.NEWEST) },
        )
        BottomSheetDialogMenuItem(
            text = stringResource(id = R.string.queue_sort_podcast),
            onClick = { onEpisodesSortRequested(QueueSort.PODCAST) },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LazyItemScope.QueueEpisodeCard(
    reorderableLazyColumnState: ReorderableLazyListState,
    episode: Episode,
    playingState: PlayingState,
    onClicked: () -> Unit,
    onPlayClicked: () -> Unit,
    onPauseClicked: () -> Unit,
    onRemoveFromQueueClicked: () -> Unit,
    onDownloadClicked: () -> Unit,
    onRemoveDownloadClicked: () -> Unit,
    onCancelDownloadClicked: () -> Unit,
    onPlayedClicked: () -> Unit,
    onNotPlayedClicked: () -> Unit,
    onFavoriteClicked: () -> Unit,
    onNotFavoriteClicked: () -> Unit,
) {
    ReorderableItem(
        state = reorderableLazyColumnState,
        key = episode.id,
    ) {
        val interactionSource = remember { MutableInteractionSource() }
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .clickable(onClick = onClicked),
        ) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 4.dp, top = 12.dp, end = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    modifier = Modifier.draggableHandle(interactionSource = interactionSource),
                    onClick = {},
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DragHandle,
                        contentDescription = "Reorder",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    LibraryEpisodeHeader(episode = episode)
                    Spacer(modifier = Modifier.height(10.dp))
                    EpisodeControls(
                        episode = episode,
                        playingState = playingState,
                        allowSharingToNotificationJournal = false,
                        onPlayClicked = onPlayClicked,
                        onPauseClicked = onPauseClicked,
                        onAddToQueueClicked = {},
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
    }
}

@Composable
private fun EpisodeListTabContent(
    isLoading: Boolean,
    episodes: List<Episode>,
    currentlyPlayingEpisodeId: String?,
    currentlyPlayingEpisodeState: PlayingState,
    emptyIcon: ImageVector,
    emptyIconContentDescription: String,
    emptyTitle: String,
    emptyInfo: String,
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
) {
    when {
        isLoading -> Unit
        episodes.isEmpty() -> {
            LibraryEmptyState(
                icon = emptyIcon,
                iconContentDescription = emptyIconContentDescription,
                title = emptyTitle,
                info = emptyInfo,
            )
        }

        else -> {
            val bottomDockPadding = LocalBottomDockPadding.current
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding =
                    PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 16.dp,
                        bottom = bottomDockPadding + 16.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(items = episodes, key = { it.id }) { episode ->
                    LibraryEpisodeCard(
                        episode = episode,
                        playingState =
                            playingStateFor(
                                episodeId = episode.id,
                                currentlyPlayingEpisodeId = currentlyPlayingEpisodeId,
                                currentlyPlayingEpisodeState = currentlyPlayingEpisodeState,
                            ),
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HistoryTabContent(
    state: LibraryTabState.History,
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
) {
    when {
        state.isLoading -> Unit
        state.episodesByDate.isEmpty() -> {
            LibraryEmptyState(
                icon = Icons.Default.History,
                iconContentDescription = stringResource(id = R.string.library_history),
                title = stringResource(id = R.string.episode_history_empty_title),
                info = stringResource(id = R.string.episode_history_empty_info),
            )
        }

        else -> {
            val bottomDockPadding = LocalBottomDockPadding.current
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding =
                    PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 8.dp,
                        bottom = bottomDockPadding + 16.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                state.episodesByDate.forEach { (date, episodes) ->
                    item(key = date.toString()) {
                        HistoryDateHeader(date = date)
                    }
                    items(
                        items = episodes,
                        key = { "${date}_${it.episode.id}_${it.sessionId}" },
                    ) { historyItem ->
                        val episode = historyItem.episode
                        LibraryEpisodeCard(
                            episode = episode,
                            playingState =
                                playingStateFor(
                                    episodeId = episode.id,
                                    currentlyPlayingEpisodeId = state.currentlyPlayingEpisodeId,
                                    currentlyPlayingEpisodeState = state.currentlyPlayingEpisodeState,
                                ),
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
private fun HistoryDateHeader(date: LocalDate) {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(vertical = 8.dp),
    ) {
        Text(
            text = dateFormatted(date),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun LibraryEpisodeCard(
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
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .clickable(onClick = onClicked),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
        ) {
            LibraryEpisodeHeader(episode = episode)
            Spacer(modifier = Modifier.height(10.dp))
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
private fun LibraryEpisodeHeader(episode: Episode) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            url = episode.podcastImageUrl,
            contentDescription = episode.title,
            modifier =
                Modifier
                    .size(40.dp)
                    .clip(MaterialTheme.shapes.extraSmall),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            val datePublished = episode.datePublishedInstant
            val metadata =
                buildList {
                    if (episode.podcastName.isNotBlank()) {
                        add(episode.podcastName)
                    }
                    if (datePublished != null) {
                        add(friendlyPublishDate(publishedDateTime = datePublished))
                    }
                }.joinToString(" · ")
            if (metadata.isNotEmpty()) {
                Text(
                    text = metadata,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = episode.title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun LibraryEmptyState(
    icon: ImageVector,
    iconContentDescription: String,
    title: String,
    info: String,
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 32.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(72.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = iconContentDescription,
                    modifier = Modifier.size(36.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = info,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

private fun playingStateFor(
    episodeId: String,
    currentlyPlayingEpisodeId: String?,
    currentlyPlayingEpisodeState: PlayingState,
): PlayingState =
    if (currentlyPlayingEpisodeId == episodeId) {
        currentlyPlayingEpisodeState
    } else {
        PlayingState.NOT_PLAYING
    }

@ThemePreview
@Composable
private fun LibraryScreenPreview_Subscriptions() {
    PreviewTheme {
        LibraryScreen(
            state =
                LibraryViewState(
                    selectedTab = LibraryTab.SUBSCRIPTIONS,
                    tabState =
                        LibraryTabState.Subscriptions(
                            subscribedPodcasts = (1..5).map { podcast(id = it.toLong()) },
                            isLoading = false,
                        ),
                ),
            onSettingsClicked = {},
            onTabSelected = {},
            onPodcastClicked = {},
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
            onEpisodesRearranged = { _, _ -> },
            onEpisodesSortRequested = {},
        )
    }
}

@ThemePreview
@Composable
private fun LibraryScreenPreview_Queue() {
    PreviewTheme {
        LibraryScreen(
            state =
                LibraryViewState(
                    selectedTab = LibraryTab.QUEUE,
                    tabState =
                        LibraryTabState.Queue(
                            episodes =
                                listOf(
                                    episode(queuePosition = 0),
                                    episode(queuePosition = 1, downloadStatus = DownloadStatus.DOWNLOADING, downloadProgress = 0.6),
                                ),
                            isLoading = false,
                        ),
                ),
            onSettingsClicked = {},
            onTabSelected = {},
            onPodcastClicked = {},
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
            onEpisodesRearranged = { _, _ -> },
            onEpisodesSortRequested = {},
        )
    }
}

@ThemePreview
@Composable
private fun LibraryScreenPreview_History() {
    PreviewTheme {
        LibraryScreen(
            state =
                LibraryViewState(
                    selectedTab = LibraryTab.HISTORY,
                    tabState =
                        LibraryTabState.History(
                            episodesByDate =
                                mapOf(
                                    LocalDate(2026, 12, 9) to
                                        listOf(
                                            EpisodeHistory(
                                                episode = episode(),
                                                sessionId = "s1",
                                                time = Instant.fromEpochSeconds(1710609953),
                                            ),
                                        ),
                                ),
                            isLoading = false,
                        ),
                ),
            onSettingsClicked = {},
            onTabSelected = {},
            onPodcastClicked = {},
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
            onEpisodesRearranged = { _, _ -> },
            onEpisodesSortRequested = {},
        )
    }
}

@ThemePreview
@Composable
private fun LibraryScreenPreview_Empty() {
    PreviewTheme {
        LibraryScreen(
            state =
                LibraryViewState(
                    selectedTab = LibraryTab.DOWNLOADS,
                    tabState = LibraryTabState.Downloads(isLoading = false),
                ),
            onSettingsClicked = {},
            onTabSelected = {},
            onPodcastClicked = {},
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
            onEpisodesRearranged = { _, _ -> },
            onEpisodesSortRequested = {},
        )
    }
}
