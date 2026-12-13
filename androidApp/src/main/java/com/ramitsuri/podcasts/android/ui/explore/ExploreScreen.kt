@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.ramitsuri.podcasts.android.ui.explore

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.ramitsuri.podcasts.android.R
import com.ramitsuri.podcasts.android.ui.PreviewTheme
import com.ramitsuri.podcasts.android.ui.ThemePreview
import com.ramitsuri.podcasts.android.ui.components.BottomSheetDialog
import com.ramitsuri.podcasts.android.ui.components.CircularIconButton
import com.ramitsuri.podcasts.android.ui.components.CollapsibleHeaderLayout
import com.ramitsuri.podcasts.android.ui.components.Image
import com.ramitsuri.podcasts.android.ui.components.SearchBarPill
import com.ramitsuri.podcasts.android.ui.components.StatusPlaceholder
import com.ramitsuri.podcasts.android.ui.components.trendingPodcast
import com.ramitsuri.podcasts.android.ui.utils.LocalBottomDockPadding
import com.ramitsuri.podcasts.model.TrendingPodcast
import com.ramitsuri.podcasts.model.ui.ExploreViewState
import kotlin.math.roundToInt

private val PodcastTileWidth = 124.dp

internal fun filterSelectorItems(
    allItems: List<String>,
    query: String,
): List<String> {
    val trimmedQuery = query.trim()
    if (trimmedQuery.isEmpty()) {
        return allItems
    }
    return allItems.filter { it.contains(trimmedQuery, ignoreCase = true) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(
    state: ExploreViewState,
    modifier: Modifier = Modifier,
    onBottomBarVisibilityChanged: (Boolean) -> Unit = {},
    onSearchClicked: () -> Unit,
    onSettingsClicked: () -> Unit,
    onPodcastClicked: (Long) -> Unit,
    onLanguageClicked: (String) -> Unit,
    onCategoryClicked: (String) -> Unit,
    onRefresh: () -> Unit,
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
                ExploreHeader(onSettingsClicked = onSettingsClicked)
                SearchBarPill(
                    placeholder = stringResource(id = R.string.search_podcasts),
                    onClick = onSearchClicked,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
        },
        modifier = modifier,
        onBottomBarVisibilityChanged = onBottomBarVisibilityChanged,
    ) { topPadding ->
        ExploreContent(
            state = state,
            topPadding = topPadding,
            onPodcastClicked = onPodcastClicked,
            onLanguageClicked = onLanguageClicked,
            onCategoryClicked = onCategoryClicked,
            onRefresh = onRefresh,
        )
    }
}

@Composable
private fun ExploreHeader(onSettingsClicked: () -> Unit) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(id = R.string.nav_explore),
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExploreContent(
    state: ExploreViewState,
    topPadding: Dp,
    onPodcastClicked: (Long) -> Unit,
    onLanguageClicked: (String) -> Unit,
    onCategoryClicked: (String) -> Unit,
    onRefresh: () -> Unit,
) {
    var showLanguageCategoriesSelector by remember { mutableStateOf(false) }
    var showLanguageSelector by remember { mutableStateOf(false) }
    var showCategoriesSelector by remember { mutableStateOf(false) }

    val pullToRefreshState = rememberPullToRefreshState()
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
        if (state.podcastsByCategory.isEmpty()) {
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(top = topPadding),
            ) {
                TrendingPodcastsHeader(
                    onShowLanguageCategoriesSelector = { showLanguageCategoriesSelector = true },
                )
                EmptyItem(modifier = Modifier.weight(1f))
            }
        } else {
            TrendingPodcasts(
                modifier = Modifier.fillMaxSize(),
                topPadding = topPadding,
                podcastsByCategory = state.podcastsByCategory,
                onPodcastClicked = onPodcastClicked,
                onShowLanguageCategoriesSelector = { showLanguageCategoriesSelector = true },
            )
        }
    }
    LanguageCategoriesSelector(
        show = showLanguageCategoriesSelector,
        selectedLanguages = state.selectedLanguages,
        selectedCategories = state.selectedCategories,
        onDismissRequest = { showLanguageCategoriesSelector = false },
        onLanguageSelectorClicked = {
            showLanguageCategoriesSelector = false
            showLanguageSelector = true
        },
        onCategorySelectorClicked = {
            showLanguageCategoriesSelector = false
            showCategoriesSelector = true
        },
    )
    LanguageSelector(
        show = showLanguageSelector,
        selectedLanguages = state.selectedLanguages,
        languages = state.languages,
        onLanguageClicked = onLanguageClicked,
        onDismissRequest = { showLanguageSelector = false },
    )
    CategoriesSelector(
        show = showCategoriesSelector,
        selectedCategories = state.selectedCategories,
        categories = state.categories,
        onCategoryClicked = onCategoryClicked,
        onDismissRequest = { showCategoriesSelector = false },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TrendingPodcasts(
    modifier: Modifier = Modifier,
    topPadding: Dp,
    podcastsByCategory: Map<String, List<TrendingPodcast>>,
    onPodcastClicked: (Long) -> Unit,
    onShowLanguageCategoriesSelector: () -> Unit,
) {
    val bottomDockPadding = LocalBottomDockPadding.current
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(top = topPadding, bottom = bottomDockPadding + 16.dp),
    ) {
        item(key = "trending_header") {
            TrendingPodcastsHeader(
                onShowLanguageCategoriesSelector = onShowLanguageCategoriesSelector,
            )
        }
        podcastsByCategory
            .forEach { (category, podcasts) ->
                stickyHeader(key = "header_$category") {
                    Text(
                        text = category,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.background)
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }
                item(key = "row_$category") {
                    PodcastsRow(podcasts = podcasts, onPodcastClicked = onPodcastClicked)
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
    }
}

@Composable
private fun TrendingPodcastsHeader(onShowLanguageCategoriesSelector: () -> Unit) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(id = R.string.trending),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        CircularIconButton(
            imageVector = Icons.Filled.Tune,
            contentDescription = stringResource(id = R.string.trending_filter),
            onClick = onShowLanguageCategoriesSelector,
        )
    }
}

@Composable
private fun EmptyItem(modifier: Modifier = Modifier) {
    val bottomDockPadding = LocalBottomDockPadding.current
    StatusPlaceholder(
        icon = Icons.Default.SearchOff,
        iconContentDescription = stringResource(id = R.string.trending_podcasts_unavailable),
        title = stringResource(id = R.string.trending_podcasts_unavailable),
        modifier =
            modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = bottomDockPadding),
    )
}

@Composable
private fun PodcastsRow(
    podcasts: List<TrendingPodcast>,
    onPodcastClicked: (Long) -> Unit,
) {
    if (podcasts.isEmpty()) {
        Text(
            text = stringResource(R.string.trending_podcasts_no_podcasts_for_category),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        )
    } else {
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
        ) {
            items(items = podcasts, key = { it.id }) { podcast ->
                TrendingPodcastItem(
                    podcast = podcast,
                    onClicked = { onPodcastClicked(it.id) },
                )
            }
        }
    }
}

@Composable
private fun TrendingPodcastItem(
    podcast: TrendingPodcast,
    onClicked: (TrendingPodcast) -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier =
            Modifier
                .width(PodcastTileWidth)
                .clip(MaterialTheme.shapes.medium)
                .clickable(onClick = { onClicked(podcast) }),
    ) {
        Column(
            modifier = Modifier.padding(6.dp),
        ) {
            Image(
                url = podcast.artwork,
                contentDescription = podcast.title,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(MaterialTheme.shapes.small),
            )
            Spacer(modifier = Modifier.height(6.dp))
            Column(
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    text = podcast.title,
                    maxLines = 2,
                    minLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    text = podcast.author,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun LanguageCategoriesSelector(
    show: Boolean,
    selectedLanguages: List<String>,
    selectedCategories: List<String>,
    onDismissRequest: () -> Unit,
    onLanguageSelectorClicked: () -> Unit,
    onCategorySelectorClicked: () -> Unit,
) {
    BottomSheetDialog(
        show = show,
        onDismissRequest = onDismissRequest,
        content = {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FilterCategoryRow(
                    title = stringResource(id = R.string.language),
                    subtitle = selectedLanguages.joinToString(", "),
                    onClick = onLanguageSelectorClicked,
                )
                FilterCategoryRow(
                    title = stringResource(id = R.string.categories),
                    subtitle = selectedCategories.joinToString(", "),
                    onClick = onCategorySelectorClicked,
                )
            }
        },
    )
}

@Composable
private fun FilterCategoryRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .clickable(role = Role.Button, onClick = onClick),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun LanguageSelector(
    show: Boolean,
    selectedLanguages: List<String>,
    languages: List<String>,
    onLanguageClicked: (String) -> Unit,
    onDismissRequest: () -> Unit,
) {
    Selector(
        show = show,
        title = stringResource(id = R.string.language),
        helperText = stringResource(id = R.string.trending_two_languages),
        selectedItems = selectedLanguages,
        allItems = languages,
        onItemClicked = onLanguageClicked,
        onDismissRequest = onDismissRequest,
    )
}

@Composable
private fun CategoriesSelector(
    show: Boolean,
    selectedCategories: List<String>,
    categories: List<String>,
    onCategoryClicked: (String) -> Unit,
    onDismissRequest: () -> Unit,
) {
    Selector(
        show = show,
        title = stringResource(id = R.string.categories),
        helperText = stringResource(id = R.string.trending_five_categories),
        selectedItems = selectedCategories,
        allItems = categories,
        onItemClicked = onCategoryClicked,
        onDismissRequest = onDismissRequest,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Selector(
    show: Boolean,
    title: String,
    helperText: String,
    selectedItems: List<String>,
    allItems: List<String>,
    onItemClicked: (String) -> Unit,
    onDismissRequest: () -> Unit,
) {
    BottomSheetDialog(
        show = show,
        onDismissRequest = onDismissRequest,
        content = {
            var searchText by remember { mutableStateOf("") }
            LaunchedEffect(show) {
                if (!show) {
                    searchText = ""
                }
            }
            val filteredItems =
                remember(allItems, searchText) {
                    filterSelectorItems(allItems = allItems, query = searchText)
                }

            Column(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = helperText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    SearchBarPill(
                        query = searchText,
                        onQueryChange = { searchText = it },
                        onClear = { searchText = "" },
                        placeholder = stringResource(id = R.string.search),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (searchText.isBlank() && selectedItems.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            selectedItems.forEach { selectedItem ->
                                SelectedFilterPill(
                                    label = selectedItem,
                                    onClick = { onItemClicked(selectedItem) },
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }
                LazyColumn(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(items = filteredItems, key = { it }) { item ->
                        val selected = item in selectedItems
                        SelectorOptionRow(
                            label = item,
                            selected = selected,
                            onClick = { onItemClicked(item) },
                        )
                    }
                }
            }
        },
    )
}

@Composable
private fun SelectedFilterPill(
    label: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier =
            Modifier
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
            )
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

@Composable
private fun SelectorOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color =
            if (selected) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            },
        contentColor =
            if (selected) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.onSurface
            },
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .clickable(role = Role.Button, onClick = onClick),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            if (selected) {
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@ThemePreview
@Composable
private fun PreviewExploreScreen() {
    PreviewTheme {
        ExploreScreen(
            state =
                ExploreViewState(
                    isRefreshing = false,
                    podcastsByCategory =
                        mapOf(
                            "News" to
                                listOf(
                                    trendingPodcast(id = 1),
                                    trendingPodcast(id = 2),
                                    trendingPodcast(id = 3),
                                ),
                            "Music" to
                                listOf(),
                            "Politics" to
                                listOf(
                                    trendingPodcast(id = 1),
                                    trendingPodcast(id = 2),
                                    trendingPodcast(id = 3),
                                ),
                            "Entertainment" to
                                listOf(
                                    trendingPodcast(id = 1),
                                    trendingPodcast(id = 2),
                                    trendingPodcast(id = 3),
                                ),
                            "Sports" to
                                listOf(
                                    trendingPodcast(id = 1),
                                    trendingPodcast(id = 2),
                                    trendingPodcast(id = 3),
                                ),
                        ),
                    languages = listOf(),
                    selectedLanguages = listOf("English"),
                ),
            onSearchClicked = {},
            onSettingsClicked = {},
            onPodcastClicked = {},
            onLanguageClicked = {},
            onCategoryClicked = {},
            onRefresh = {},
        )
    }
}

@ThemePreview
@Composable
private fun PreviewExploreScreenPodcastsEmpty() {
    PreviewTheme {
        ExploreScreen(
            state =
                ExploreViewState(
                    isRefreshing = false,
                    podcastsByCategory = mapOf(),
                    languages = listOf(),
                    selectedLanguages = listOf("English", "Spanish"),
                ),
            onSearchClicked = {},
            onSettingsClicked = {},
            onPodcastClicked = {},
            onLanguageClicked = {},
            onCategoryClicked = {},
            onRefresh = {},
        )
    }
}
