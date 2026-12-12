package com.ramitsuri.podcasts.android.ui.search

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ramitsuri.podcasts.android.R
import com.ramitsuri.podcasts.android.ui.PreviewTheme
import com.ramitsuri.podcasts.android.ui.ThemePreview
import com.ramitsuri.podcasts.android.ui.components.CircularIconButton
import com.ramitsuri.podcasts.android.ui.components.Image
import com.ramitsuri.podcasts.android.ui.components.SearchBarPill
import com.ramitsuri.podcasts.android.ui.components.StatusPlaceholder
import com.ramitsuri.podcasts.android.ui.components.podcast
import com.ramitsuri.podcasts.android.ui.utils.LocalBottomDockPadding
import com.ramitsuri.podcasts.model.Podcast
import com.ramitsuri.podcasts.model.ui.SearchResult
import com.ramitsuri.podcasts.model.ui.SearchViewState

private val ResultArtworkSize = 56.dp

@Composable
fun SearchScreen(
    state: SearchViewState,
    modifier: Modifier = Modifier,
    onBack: () -> Unit,
    onPodcastClicked: (Long) -> Unit,
    onSearchTermUpdated: (String) -> Unit,
    onSearchRequested: () -> Unit,
    onSearchCleared: () -> Unit,
) {
    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SearchTopBar(
            term = state.term,
            autoFocus = state.result == SearchResult.Default,
            onBack = onBack,
            onSearchTermUpdated = onSearchTermUpdated,
            onSearchRequested = onSearchRequested,
            onSearchCleared = onSearchCleared,
        )
        SearchOutput(
            searchResult = state.result,
            onPodcastClicked = onPodcastClicked,
            onRetryClicked = onSearchRequested,
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
        )
    }
}

@Composable
private fun SearchTopBar(
    term: String,
    autoFocus: Boolean,
    onBack: () -> Unit,
    onSearchTermUpdated: (String) -> Unit,
    onSearchRequested: () -> Unit,
    onSearchCleared: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CircularIconButton(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(id = R.string.back),
            onClick = onBack,
        )
        SearchBarPill(
            query = term,
            onQueryChange = onSearchTermUpdated,
            onClear = onSearchCleared,
            placeholder = stringResource(id = R.string.search_podcasts),
            autoFocus = autoFocus,
            onSearch = onSearchRequested,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun SearchOutput(
    searchResult: SearchResult,
    onPodcastClicked: (Long) -> Unit,
    onRetryClicked: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bottomDockPadding = LocalBottomDockPadding.current
    when (searchResult) {
        is SearchResult.Default -> {
            StatusPlaceholder(
                icon = Icons.Default.Search,
                iconContentDescription = stringResource(id = R.string.search_tip),
                title = stringResource(id = R.string.search_tip),
                modifier =
                    modifier
                        .fillMaxSize()
                        .padding(bottom = bottomDockPadding),
            )
        }

        is SearchResult.Error -> {
            StatusPlaceholder(
                icon = Icons.Outlined.ErrorOutline,
                iconContentDescription = stringResource(id = R.string.generic_error),
                title = stringResource(id = R.string.generic_error),
                iconContainerColor = MaterialTheme.colorScheme.errorContainer,
                iconTint = MaterialTheme.colorScheme.onErrorContainer,
                actionLabel = stringResource(id = R.string.retry),
                onActionClick = onRetryClicked,
                modifier =
                    modifier
                        .fillMaxSize()
                        .padding(bottom = bottomDockPadding),
            )
        }

        is SearchResult.Searching -> {
            SearchLoading(modifier = modifier)
        }

        is SearchResult.Success -> {
            SearchResults(
                podcasts = searchResult.podcasts,
                onPodcastClicked = onPodcastClicked,
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun SearchLoading(modifier: Modifier = Modifier) {
    val bottomDockPadding = LocalBottomDockPadding.current
    Box(
        modifier =
            modifier
                .fillMaxSize()
                .padding(bottom = bottomDockPadding),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        )
    }
}

@Composable
private fun SearchResults(
    podcasts: List<Podcast>,
    onPodcastClicked: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val bottomDockPadding = LocalBottomDockPadding.current
    if (podcasts.isEmpty()) {
        StatusPlaceholder(
            icon = Icons.Default.SearchOff,
            iconContentDescription = stringResource(id = R.string.search_did_not_find_anything),
            title = stringResource(id = R.string.search_did_not_find_anything),
            modifier =
                modifier
                    .fillMaxSize()
                    .padding(bottom = bottomDockPadding),
        )
    } else {
        LazyColumn(
            modifier = modifier.fillMaxWidth(),
            contentPadding =
                PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 4.dp,
                    bottom = bottomDockPadding + 16.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(items = podcasts, key = { it.id }) { podcast ->
                SearchPodcastRow(
                    podcast = podcast,
                    onClick = { onPodcastClicked(podcast.id) },
                )
            }
        }
    }
}

@Composable
private fun SearchPodcastRow(
    podcast: Podcast,
    onClick: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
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
                    .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                url = podcast.artwork,
                contentDescription = podcast.title,
                modifier =
                    Modifier
                        .size(ResultArtworkSize)
                        .clip(MaterialTheme.shapes.small),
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

@Composable
private fun SearchScreenPreviewContent(state: SearchViewState) {
    SearchScreen(
        state = state,
        onBack = {},
        onSearchTermUpdated = {},
        onSearchRequested = {},
        onSearchCleared = {},
        onPodcastClicked = {},
    )
}

@ThemePreview
@Composable
private fun SearchScreenPreview_Default() {
    PreviewTheme {
        SearchScreenPreviewContent(state = SearchViewState(term = ""))
    }
}

@ThemePreview
@Composable
private fun SearchScreenPreview_Default_SearchTermNotEmpty() {
    PreviewTheme {
        SearchScreenPreviewContent(state = SearchViewState(term = "Science Vs"))
    }
}

@ThemePreview
@Composable
private fun SearchScreenPreview_Loading() {
    PreviewTheme {
        SearchScreenPreviewContent(state = SearchViewState(term = "Science Vs", result = SearchResult.Searching))
    }
}

@ThemePreview
@Composable
private fun SearchScreenPreview_Error() {
    PreviewTheme {
        SearchScreenPreviewContent(state = SearchViewState(term = "Science Vs", result = SearchResult.Error))
    }
}

@ThemePreview
@Composable
private fun SearchScreenPreview_Success_Empty() {
    PreviewTheme {
        SearchScreenPreviewContent(
            state = SearchViewState(term = "Nonexistent", result = SearchResult.Success(listOf())),
        )
    }
}

@ThemePreview
@Composable
private fun SearchScreenPreview_Success_NotEmpty() {
    PreviewTheme {
        SearchScreenPreviewContent(
            state =
                SearchViewState(
                    term = "Science",
                    result =
                        SearchResult.Success(
                            listOf(
                                podcast(id = 1),
                                podcast(id = 2),
                                podcast(id = 3),
                                podcast(id = 4),
                                podcast(id = 5),
                                podcast(id = 6),
                            ),
                        ),
                ),
        )
    }
}
