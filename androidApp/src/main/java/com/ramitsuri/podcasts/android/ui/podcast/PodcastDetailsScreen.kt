package com.ramitsuri.podcasts.android.ui.podcast

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.ArrowCircleDown
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.Deselect
import androidx.compose.material.icons.outlined.DoNotDisturbOn
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.text.isDigitsOnly
import androidx.core.view.HapticFeedbackConstantsCompat
import be.digitalia.compose.htmlconverter.htmlToAnnotatedString
import be.digitalia.compose.htmlconverter.htmlToString
import com.ramitsuri.podcasts.android.BuildConfig
import com.ramitsuri.podcasts.android.R
import com.ramitsuri.podcasts.android.ui.PreviewTheme
import com.ramitsuri.podcasts.android.ui.ThemePreview
import com.ramitsuri.podcasts.android.ui.components.BottomSheetDialog
import com.ramitsuri.podcasts.android.ui.components.BottomSheetDialogMenuItem
import com.ramitsuri.podcasts.android.ui.components.CircularIconButton
import com.ramitsuri.podcasts.android.ui.components.EpisodeControls
import com.ramitsuri.podcasts.android.ui.components.Image
import com.ramitsuri.podcasts.android.ui.components.SearchBarPill
import com.ramitsuri.podcasts.android.ui.components.SwitchState
import com.ramitsuri.podcasts.android.ui.components.episode
import com.ramitsuri.podcasts.android.ui.components.podcast
import com.ramitsuri.podcasts.android.ui.utils.LocalBottomDockPadding
import com.ramitsuri.podcasts.android.utils.friendlyPublishDate
import com.ramitsuri.podcasts.model.Episode
import com.ramitsuri.podcasts.model.EpisodeSortOrder
import com.ramitsuri.podcasts.model.PlayingState
import com.ramitsuri.podcasts.model.Podcast
import com.ramitsuri.podcasts.model.ui.PodcastDetailsViewState
import com.ramitsuri.podcasts.model.ui.PodcastWithSelectableEpisodes
import com.ramitsuri.podcasts.model.ui.SelectableEpisode
import com.ramitsuri.podcasts.utils.LogHelper

// There is 1 header item above episodes, and pagination triggers when the 10th item from the end
// becomes visible (1 + 10 = 11).
private const val NEXT_PAGE_PREFETCH_OFFSET = 11
private const val COLLAPSED_DESCRIPTION_MAX_LINES = 3
private val HeroArtworkSize = 80.dp

internal fun shouldRequestNextPodcastPage(
    hasEpisodes: Boolean,
    lastVisibleItemIndex: Int?,
    totalItemsCount: Int,
): Boolean =
    hasEpisodes &&
        lastVisibleItemIndex != null &&
        lastVisibleItemIndex >= totalItemsCount - NEXT_PAGE_PREFETCH_OFFSET

@Composable
fun PodcastDetailsScreen(
    state: PodcastDetailsViewState,
    onBack: () -> Unit,
    onSubscribeClicked: () -> Unit,
    onUnsubscribeClicked: () -> Unit,
    toggleAutoDownloadClicked: () -> Unit,
    toggleAutoAddToQueueClicked: () -> Unit,
    toggleShowCompletedEpisodesClicked: () -> Unit,
    onEpisodeClicked: (episodeId: String, podcastId: Long) -> Unit,
    onEpisodeSelectionChanged: (episodeId: String) -> Unit,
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
    onEpisodeSortOrderClicked: () -> Unit,
    onSelectAllEpisodesClicked: () -> Unit,
    onUnselectAllEpisodesClicked: () -> Unit,
    onMarkSelectedEpisodesAsPlayed: () -> Unit,
    onMarkSelectedEpisodesAsNotPlayed: () -> Unit,
    onNextPageRequested: () -> Unit,
    onLoadOlderEpisodesRequested: (Long) -> Unit,
    onSearchTermUpdated: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (BuildConfig.DEBUG) {
        LaunchedEffect(key1 = state) {
            LogHelper.d(
                "PodcastDetails",
                "Total: ${state.podcastWithEpisodes?.episodes?.size}, " +
                    "selected: ${state.podcastWithEpisodes?.episodes?.count { it.selected }}",
            )
        }
    }
    Column(modifier = modifier.fillMaxSize()) {
        PodcastDetailsTopBar(onBack = onBack)
        val podcastWithEpisodes = state.podcastWithEpisodes
        if (podcastWithEpisodes != null) {
            PodcastDetails(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                podcastWithEpisodes = podcastWithEpisodes,
                state = state,
                onSubscribeClicked = onSubscribeClicked,
                onUnsubscribeClicked = onUnsubscribeClicked,
                toggleAutoDownloadClicked = toggleAutoDownloadClicked,
                toggleAutoAddToQueueClicked = toggleAutoAddToQueueClicked,
                toggleShowCompletedEpisodesClicked = toggleShowCompletedEpisodesClicked,
                onEpisodeClicked = onEpisodeClicked,
                onEpisodeSelectionChanged = onEpisodeSelectionChanged,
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
                onEpisodeSortOrderClicked = onEpisodeSortOrderClicked,
                onSelectAllEpisodesClicked = onSelectAllEpisodesClicked,
                onUnselectAllEpisodesClicked = onUnselectAllEpisodesClicked,
                onMarkSelectedEpisodesAsPlayed = onMarkSelectedEpisodesAsPlayed,
                onMarkSelectedEpisodesAsNotPlayed = onMarkSelectedEpisodesAsNotPlayed,
                onNextPageRequested = onNextPageRequested,
                onLoadOlderEpisodesRequested = onLoadOlderEpisodesRequested,
                onSearchTermUpdated = onSearchTermUpdated,
            )
        }
    }
}

@Composable
private fun PodcastDetailsTopBar(onBack: () -> Unit) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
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
private fun PodcastDetails(
    modifier: Modifier = Modifier,
    podcastWithEpisodes: PodcastWithSelectableEpisodes,
    state: PodcastDetailsViewState,
    onSubscribeClicked: () -> Unit,
    onUnsubscribeClicked: () -> Unit,
    toggleAutoDownloadClicked: () -> Unit,
    toggleAutoAddToQueueClicked: () -> Unit,
    toggleShowCompletedEpisodesClicked: () -> Unit,
    onEpisodeClicked: (episodeId: String, podcastId: Long) -> Unit,
    onEpisodeSelectionChanged: (episodeId: String) -> Unit,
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
    onEpisodeSortOrderClicked: () -> Unit,
    onSelectAllEpisodesClicked: () -> Unit,
    onUnselectAllEpisodesClicked: () -> Unit,
    onMarkSelectedEpisodesAsPlayed: () -> Unit,
    onMarkSelectedEpisodesAsNotPlayed: () -> Unit,
    onNextPageRequested: () -> Unit,
    onLoadOlderEpisodesRequested: (Long) -> Unit,
    onSearchTermUpdated: (String) -> Unit,
) {
    val podcast = podcastWithEpisodes.podcast
    val lazyListState = rememberLazyListState()
    val hasEpisodes by rememberUpdatedState(podcastWithEpisodes.episodes.isNotEmpty())
    val shouldLoadMoreItems by remember {
        derivedStateOf {
            val lastVisibleItem = lazyListState.layoutInfo.visibleItemsInfo.lastOrNull()
            val totalItemsCount = lazyListState.layoutInfo.totalItemsCount
            shouldRequestNextPodcastPage(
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
    val bottomDockPadding = LocalBottomDockPadding.current
    LazyColumn(
        modifier = modifier,
        state = lazyListState,
        contentPadding =
            PaddingValues(
                top = 4.dp,
                bottom = bottomDockPadding + 16.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "podcast_header") {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                PodcastHeader(
                    podcast = podcast,
                    count = podcastWithEpisodes.episodes.size,
                    selectedCount = podcastWithEpisodes.selectedCount,
                    sortOrder = state.episodeSortOrder,
                    searchTerm = state.searchTerm,
                    showCompletedEpisodes = podcast.showCompletedEpisodes,
                    onSortOrderClicked = onEpisodeSortOrderClicked,
                    onSelectAllClicked = onSelectAllEpisodesClicked,
                    onUnselectAllClicked = onUnselectAllEpisodesClicked,
                    onMarkSelectedAsPlayed = onMarkSelectedEpisodesAsPlayed,
                    onMarkSelectedAsNotPlayed = onMarkSelectedEpisodesAsNotPlayed,
                    toggleShowCompletedEpisodesClicked = toggleShowCompletedEpisodesClicked,
                    onSubscribeClicked = onSubscribeClicked,
                    onUnsubscribeClicked = onUnsubscribeClicked,
                    toggleAutoDownloadClicked = toggleAutoDownloadClicked,
                    toggleAutoAddToQueueClicked = toggleAutoAddToQueueClicked,
                    onSearchTermUpdated = onSearchTermUpdated,
                )
                Text(
                    text = stringResource(id = R.string.podcast_details_episodes),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }
        items(key = { it.episode.id }, items = podcastWithEpisodes.episodes) { selectableEpisode ->
            val episode = selectableEpisode.episode
            EpisodeItem(
                episode = episode,
                playingState = state.playingStateFor(episode.id),
                inSelectionState = podcastWithEpisodes.inSelectionState,
                selected = selectableEpisode.selected,
                onClicked = { onEpisodeClicked(episode.id, episode.podcastId) },
                onSelectionChanged = { onEpisodeSelectionChanged(episode.id) },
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
        if (!state.hasMorePages) {
            item(key = "load_older_episodes") {
                LoadEvenOlderEpisodesButton(
                    loadingOlderEpisodes = state.loadingOlderEpisodes,
                    alreadyLoadedCount = state.availableEpisodeCount,
                    onLoadOlderEpisodesRequested = onLoadOlderEpisodesRequested,
                )
            }
        }
    }
}

@Composable
private fun LoadEvenOlderEpisodesButton(
    loadingOlderEpisodes: Boolean,
    alreadyLoadedCount: Long,
    onLoadOlderEpisodesRequested: (Long) -> Unit,
) {
    var showLoadEvenOlderEpisodesDialog by remember { mutableStateOf(false) }
    var enteredLoadMoreCount by remember { mutableStateOf("") }

    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        FilledTonalButton(onClick = { showLoadEvenOlderEpisodesDialog = true }) {
            if (loadingOlderEpisodes) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                )
            } else {
                Text(
                    text = stringResource(id = R.string.podcast_details_load_even_older_episodes),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
    if (showLoadEvenOlderEpisodesDialog) {
        Dialog(
            onDismissRequest = { showLoadEvenOlderEpisodesDialog = false },
        ) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                ) {
                    Text(
                        text = stringResource(id = R.string.podcast_details_load_even_older_episodes_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text =
                            stringResource(
                                id = R.string.podcast_details_load_even_older_episodes_message,
                            ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text =
                            stringResource(
                                id = R.string.podcast_details_load_even_older_episodes_message_already_loaded_count,
                                alreadyLoadedCount,
                            ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedTextField(
                        modifier = Modifier.fillMaxWidth(),
                        value = enteredLoadMoreCount,
                        onValueChange = {
                            if (it.isDigitsOnly()) {
                                enteredLoadMoreCount = it
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        label = {
                            Text(
                                text =
                                    stringResource(
                                        id = R.string.podcast_details_load_even_older_episodes_text_field_hint,
                                    ),
                            )
                        },
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(
                            onClick = {
                                showLoadEvenOlderEpisodesDialog = false
                                enteredLoadMoreCount = ""
                            },
                        ) {
                            Text(text = stringResource(id = R.string.cancel))
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        FilledTonalButton(
                            onClick = {
                                showLoadEvenOlderEpisodesDialog = false
                                onLoadOlderEpisodesRequested(enteredLoadMoreCount.toLongOrNull() ?: 0)
                                enteredLoadMoreCount = ""
                            },
                        ) {
                            Text(text = stringResource(id = R.string.podcast_details_load_even_older_episodes_load))
                        }
                    }
                }
            }
        }
    }
}

// Has 2 states - 1 regular and 1 when episodes are selected
@Composable
private fun EpisodesMenu(
    showMenu: Boolean,
    onToggleMenu: () -> Unit,
    showSortOrder: Boolean,
    sortOrder: EpisodeSortOrder,
    showSelectAll: Boolean,
    showUnselectAll: Boolean,
    showMarkAsPlayed: Boolean,
    showMarkAsNotPlayed: Boolean,
    showCompletedEpisodes: Boolean,
    showCompletedEpisodesMenuItem: Boolean,
    showSearchEpisodes: Boolean,
    onSortOrderClicked: () -> Unit,
    onSelectAllClicked: () -> Unit,
    onUnselectAllClicked: () -> Unit,
    onMarkSelectedAsPlayed: () -> Unit,
    onMarkSelectedAsNotPlayed: () -> Unit,
    toggleShowCompletedEpisodesClicked: () -> Unit,
    onSearchEpisodes: () -> Unit,
) {
    Box {
        CircularIconButton(
            imageVector = Icons.Filled.MoreVert,
            contentDescription = stringResource(id = R.string.menu),
            onClick = onToggleMenu,
        )
        BottomSheetDialog(
            show = showMenu,
            onDismissRequest = onToggleMenu,
        ) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Sort order
                if (showSortOrder) {
                    val sortTextResId =
                        when (sortOrder) {
                            EpisodeSortOrder.DATE_PUBLISHED_DESC -> R.string.podcast_details_sort_by_publish_asc
                            EpisodeSortOrder.DATE_PUBLISHED_ASC -> R.string.podcast_details_sort_by_publish_desc
                        }
                    SheetOptionRow(
                        icon = Icons.AutoMirrored.Filled.Sort,
                        text = stringResource(id = sortTextResId),
                        onClick = {
                            onToggleMenu()
                            onSortOrderClicked()
                        },
                    )
                }

                // Show Completed Episodes
                if (showCompletedEpisodesMenuItem) {
                    val showCompletedTextResId =
                        if (showCompletedEpisodes) {
                            R.string.podcast_details_hide_completed_episodes
                        } else {
                            R.string.podcast_details_show_completed_episodes
                        }
                    val icon =
                        if (showCompletedEpisodes) {
                            Icons.Outlined.VisibilityOff
                        } else {
                            Icons.Outlined.Visibility
                        }
                    SheetOptionRow(
                        icon = icon,
                        text = stringResource(id = showCompletedTextResId),
                        onClick = {
                            onToggleMenu()
                            toggleShowCompletedEpisodesClicked()
                        },
                    )
                }

                // Show Search Episodes
                if (showSearchEpisodes) {
                    SheetOptionRow(
                        icon = Icons.Default.Search,
                        text = stringResource(id = R.string.podcast_details_search_episodes),
                        onClick = {
                            onToggleMenu()
                            onSearchEpisodes()
                        },
                    )
                }

                // Mark Played
                if (showMarkAsPlayed) {
                    SheetOptionRow(
                        icon = Icons.Outlined.CheckCircle,
                        text = stringResource(id = R.string.podcast_details_mark_selected_as_played),
                        onClick = {
                            onToggleMenu()
                            onMarkSelectedAsPlayed()
                        },
                    )
                }

                // Mark Not Played
                if (showMarkAsNotPlayed) {
                    SheetOptionRow(
                        icon = Icons.Outlined.RadioButtonUnchecked,
                        text = stringResource(id = R.string.podcast_details_mark_selected_as_not_played),
                        onClick = {
                            onToggleMenu()
                            onMarkSelectedAsNotPlayed()
                        },
                    )
                }

                // Select All
                if (showSelectAll) {
                    SheetOptionRow(
                        icon = Icons.Outlined.SelectAll,
                        text = stringResource(id = R.string.podcast_details_select_all_episodes),
                        onClick = {
                            onToggleMenu()
                            onSelectAllClicked()
                        },
                    )
                }

                // Unselect All
                if (showUnselectAll) {
                    SheetOptionRow(
                        icon = Icons.Outlined.Deselect,
                        text = stringResource(id = R.string.podcast_details_unselect_all_episodes),
                        onClick = {
                            onToggleMenu()
                            onUnselectAllClicked()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SheetOptionRow(
    icon: ImageVector,
    text: String,
    switchState: SwitchState? = null,
    onClick: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        BottomSheetDialogMenuItem(
            startIcon = icon,
            text = text,
            switchState = switchState,
            onClick = onClick,
        )
    }
}

@Composable
private fun PodcastHeader(
    podcast: Podcast,
    count: Int,
    selectedCount: Int,
    sortOrder: EpisodeSortOrder,
    showCompletedEpisodes: Boolean,
    searchTerm: String,
    onSortOrderClicked: () -> Unit,
    onSelectAllClicked: () -> Unit,
    onUnselectAllClicked: () -> Unit,
    onMarkSelectedAsPlayed: () -> Unit,
    onMarkSelectedAsNotPlayed: () -> Unit,
    toggleShowCompletedEpisodesClicked: () -> Unit,
    toggleAutoDownloadClicked: () -> Unit,
    toggleAutoAddToQueueClicked: () -> Unit,
    onSubscribeClicked: () -> Unit,
    onUnsubscribeClicked: () -> Unit,
    onSearchTermUpdated: (String) -> Unit,
) {
    val html = remember(podcast.description) { htmlToAnnotatedString(podcast.description) }
    var isExpanded by remember { mutableStateOf(false) }
    var clickable by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(searchTerm.isNotEmpty()) }

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AnimatedVisibility(showSearch) {
            SearchRow(
                term = searchTerm,
                onSearchTermUpdated = onSearchTermUpdated,
                onSearchCleared = { onSearchTermUpdated("") },
                onSearchCanceled = { showSearch = false },
            )
        }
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
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                TitleAndImage(podcast = podcast)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    SubscribeButton(
                        subscribed = podcast.subscribed,
                        autoDownloadNewEpisodes = podcast.autoDownloadEpisodes,
                        autoAddToQueueNewEpisodes = podcast.autoAddToQueue,
                        onSubscribeClicked = onSubscribeClicked,
                        onUnsubscribeClicked = onUnsubscribeClicked,
                        toggleAutoDownloadClicked = toggleAutoDownloadClicked,
                        toggleAutoAddToQueueClicked = toggleAutoAddToQueueClicked,
                    )
                    EpisodesMenu(
                        showMenu = showMenu,
                        onToggleMenu = { showMenu = !showMenu },
                        showSortOrder = selectedCount == 0,
                        sortOrder = sortOrder,
                        showSelectAll = selectedCount > 0 && selectedCount != count,
                        showUnselectAll = selectedCount != 0,
                        showMarkAsPlayed = selectedCount != 0,
                        showMarkAsNotPlayed = selectedCount != 0,
                        showCompletedEpisodes = showCompletedEpisodes,
                        showCompletedEpisodesMenuItem = selectedCount == 0,
                        showSearchEpisodes = selectedCount == 0,
                        onSortOrderClicked = onSortOrderClicked,
                        onSelectAllClicked = onSelectAllClicked,
                        onUnselectAllClicked = onUnselectAllClicked,
                        onMarkSelectedAsPlayed = onMarkSelectedAsPlayed,
                        onMarkSelectedAsNotPlayed = onMarkSelectedAsNotPlayed,
                        toggleShowCompletedEpisodesClicked = toggleShowCompletedEpisodesClicked,
                        onSearchEpisodes = { showSearch = true },
                    )
                }
                if (html.text.isNotBlank()) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clickable(enabled = clickable) {
                                    isExpanded = !isExpanded
                                },
                    ) {
                        Text(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .animateContentSize(),
                            text = html,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            overflow = TextOverflow.Ellipsis,
                            maxLines = if (isExpanded) Int.MAX_VALUE else COLLAPSED_DESCRIPTION_MAX_LINES,
                            onTextLayout = { textLayoutResult ->
                                if (!isExpanded && textLayoutResult.hasVisualOverflow) {
                                    clickable = true
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchRow(
    term: String,
    onSearchTermUpdated: (String) -> Unit,
    onSearchCleared: () -> Unit,
    onSearchCanceled: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SearchBarPill(
            query = term,
            onQueryChange = onSearchTermUpdated,
            onClear = onSearchCleared,
            placeholder = stringResource(id = R.string.podcast_details_search_episodes),
            autoFocus = true,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onSearchCanceled) {
            Text(
                text = stringResource(R.string.cancel),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun TitleAndImage(podcast: Podcast) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            url = podcast.artwork,
            contentDescription = podcast.title,
            modifier =
                Modifier
                    .size(HeroArtworkSize)
                    .clip(MaterialTheme.shapes.medium),
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                text = podcast.title,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (podcast.author.isNotBlank()) {
                Text(
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    text = podcast.author,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EpisodeItem(
    episode: Episode,
    playingState: PlayingState,
    inSelectionState: Boolean,
    selected: Boolean,
    onClicked: () -> Unit,
    onSelectionChanged: () -> Unit,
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
    val isSelected = inSelectionState && selected
    Surface(
        shape = MaterialTheme.shapes.large,
        color =
            if (isSelected) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            },
        border =
            if (isSelected) {
                BorderStroke(width = 2.dp, color = MaterialTheme.colorScheme.primary)
            } else {
                null
            },
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(MaterialTheme.shapes.large)
                .combinedClickable(
                    onClick =
                        if (inSelectionState) {
                            onSelectionChanged
                        } else {
                            onClicked
                        },
                    onLongClick = {
                        onSelectionChanged()
                        view.performHapticFeedback(HapticFeedbackConstantsCompat.LONG_PRESS)
                    },
                ),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val datePublished = episode.datePublishedInstant
            if (datePublished != null) {
                Text(
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    text = friendlyPublishDate(publishedDateTime = datePublished),
                )
            }
            Text(
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                text = episode.title,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val description = remember(episode.description) { htmlToString(episode.description).trim() }
            if (description.isNotEmpty()) {
                Text(
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    text = description,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Crossfade(
                targetState = inSelectionState,
                label = "EpisodeControlSelectionStateTransition",
            ) { isSelectionState ->
                if (isSelectionState) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        val icon =
                            if (selected) {
                                Icons.Rounded.CheckCircle
                            } else {
                                Icons.Outlined.Circle
                            }
                        val tint =
                            if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        IconButton(onClick = onSelectionChanged) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = tint,
                            )
                        }
                    }
                } else {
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
    }
}

@Composable
private fun SubscribeButton(
    subscribed: Boolean,
    autoDownloadNewEpisodes: Boolean,
    autoAddToQueueNewEpisodes: Boolean,
    onSubscribeClicked: () -> Unit,
    onUnsubscribeClicked: () -> Unit,
    toggleAutoDownloadClicked: () -> Unit,
    toggleAutoAddToQueueClicked: () -> Unit,
) {
    var showMenu by remember { mutableStateOf(false) }
    Box {
        Surface(
            shape = CircleShape,
            color =
                if (subscribed) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.primaryContainer
                },
            contentColor =
                if (subscribed) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onPrimaryContainer
                },
            modifier =
                Modifier
                    .clip(CircleShape)
                    .clickable(
                        role = Role.Button,
                        onClick = {
                            if (subscribed) {
                                showMenu = true
                            } else {
                                onSubscribeClicked()
                                showMenu = true
                            }
                        },
                    ),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = if (subscribed) Icons.Filled.CheckCircle else Icons.Filled.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(id = if (subscribed) R.string.subscribed else R.string.subscribe),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
        BottomSheetDialog(
            show = showMenu,
            onDismissRequest = { showMenu = false },
        ) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SheetOptionRow(
                    icon = Icons.Outlined.ArrowCircleDown,
                    text = stringResource(id = R.string.auto_download_new_episodes),
                    switchState = SwitchState(autoDownloadNewEpisodes),
                    onClick = toggleAutoDownloadClicked,
                )
                SheetOptionRow(
                    icon = Icons.AutoMirrored.Default.PlaylistAdd,
                    text = stringResource(id = R.string.auto_add_to_queue_new_episodes),
                    switchState = SwitchState(autoAddToQueueNewEpisodes),
                    onClick = toggleAutoAddToQueueClicked,
                )
                if (subscribed) {
                    SheetOptionRow(
                        icon = Icons.Outlined.DoNotDisturbOn,
                        text = stringResource(id = R.string.unsubscribe),
                        onClick = {
                            showMenu = false
                            onUnsubscribeClicked()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun PodcastDetailsPreviewContent(state: PodcastDetailsViewState) {
    PodcastDetailsScreen(
        state = state,
        onBack = {},
        onSubscribeClicked = {},
        onUnsubscribeClicked = {},
        toggleAutoDownloadClicked = {},
        toggleAutoAddToQueueClicked = {},
        toggleShowCompletedEpisodesClicked = {},
        onEpisodeClicked = { _, _ -> },
        onEpisodeSelectionChanged = {},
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
        onEpisodeSortOrderClicked = {},
        onSelectAllEpisodesClicked = {},
        onUnselectAllEpisodesClicked = {},
        onMarkSelectedEpisodesAsPlayed = {},
        onMarkSelectedEpisodesAsNotPlayed = {},
        onNextPageRequested = {},
        onLoadOlderEpisodesRequested = {},
        onSearchTermUpdated = {},
    )
}

@ThemePreview
@Composable
private fun PodcastDetailsPreview() {
    PreviewTheme {
        PodcastDetailsPreviewContent(
            state =
                PodcastDetailsViewState(
                    podcastWithEpisodes =
                        PodcastWithSelectableEpisodes(
                            podcast = podcast(),
                            episodes =
                                listOf(
                                    SelectableEpisode(false, episode()),
                                    SelectableEpisode(false, episode()),
                                    SelectableEpisode(false, episode()),
                                    SelectableEpisode(false, episode()),
                                ),
                        ),
                    currentlyPlayingEpisodeId = null,
                    playingState = PlayingState.NOT_PLAYING,
                ),
        )
    }
}

@ThemePreview
@Composable
private fun PodcastDetails_WithSelectionPreview() {
    PreviewTheme {
        PodcastDetailsPreviewContent(
            state =
                PodcastDetailsViewState(
                    podcastWithEpisodes =
                        PodcastWithSelectableEpisodes(
                            podcast = podcast(),
                            episodes =
                                listOf(
                                    SelectableEpisode(true, episode()),
                                    SelectableEpisode(false, episode()),
                                    SelectableEpisode(true, episode()),
                                    SelectableEpisode(false, episode()),
                                ),
                        ),
                    currentlyPlayingEpisodeId = null,
                    playingState = PlayingState.NOT_PLAYING,
                ),
        )
    }
}

@ThemePreview
@Composable
private fun SubscribeButtonPreview_WhenSubscribed() {
    PreviewTheme {
        SubscribeButton(
            subscribed = true,
            autoDownloadNewEpisodes = false,
            autoAddToQueueNewEpisodes = false,
            onSubscribeClicked = {},
            onUnsubscribeClicked = {},
            toggleAutoDownloadClicked = {},
            toggleAutoAddToQueueClicked = {},
        )
    }
}

@ThemePreview
@Composable
private fun SubscribeButtonPreview_WhenNotSubscribed() {
    PreviewTheme {
        SubscribeButton(
            subscribed = false,
            autoDownloadNewEpisodes = false,
            autoAddToQueueNewEpisodes = false,
            onSubscribeClicked = {},
            onUnsubscribeClicked = {},
            toggleAutoDownloadClicked = {},
            toggleAutoAddToQueueClicked = {},
        )
    }
}
