@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.ramitsuri.podcasts.android.ui.importsub

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ramitsuri.podcasts.android.R
import com.ramitsuri.podcasts.android.ui.PreviewTheme
import com.ramitsuri.podcasts.android.ui.ThemePreview
import com.ramitsuri.podcasts.android.ui.components.Image
import com.ramitsuri.podcasts.android.ui.components.ScreenHeader
import com.ramitsuri.podcasts.android.ui.components.podcast
import com.ramitsuri.podcasts.android.ui.utils.LocalBottomDockPadding
import com.ramitsuri.podcasts.model.Podcast

private val PodcastArtworkSize = 56.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ImportSubscriptionsScreen(
    viewState: ImportSubscriptionsViewState,
    onSubscriptionsDataFilePicked: (Uri) -> Unit,
    onSubscribeAllPodcasts: () -> Unit,
    onSuggestionAccepted: (FailedToImportWithSuggestion) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val filePicker =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument(),
            onResult = { uri ->
                if (uri == null) {
                    onBack()
                    return@rememberLauncherForActivityResult
                }
                onSubscriptionsDataFilePicked(uri)
            },
        )
    LaunchedEffect(Unit) {
        filePicker.launch(arrayOf("*/*"))
    }
    LaunchedEffect(viewState) {
        if (viewState.subscribed) {
            onBack()
        }
        if (viewState.failure) {
            Toast.makeText(context, R.string.import_error, Toast.LENGTH_SHORT).show()
            onBack()
        }
    }
    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ScreenHeader(
            title = stringResource(id = R.string.home_import_subscriptions),
            onBack = onBack,
        )
        if (viewState.isLoading) {
            LinearWavyProgressIndicator(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            )
        }

        LazyColumn(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (viewState.failedToImportWithSuggestion.isNotEmpty()) {
                stickyHeader(key = "header_suggestions") {
                    SectionHeader(
                        text = stringResource(id = R.string.import_subscriptions_failed_to_import_but_found),
                    )
                }
                items(
                    items = viewState.failedToImportWithSuggestion,
                    key = { "suggestion_${it.text}_${it.suggestion.id}" },
                ) { item ->
                    FailedToImportWithSuggestionItem(
                        failed = item,
                        onSuggestionAccepted = onSuggestionAccepted,
                    )
                }
            }
            if (viewState.failedToImport.isNotEmpty()) {
                stickyHeader(key = "header_failed") {
                    SectionHeader(text = stringResource(id = R.string.import_subscriptions_failed_to_import))
                }
                items(
                    items = viewState.failedToImport,
                    key = { "failed_$it" },
                ) { item ->
                    FailedToImportItem(text = item)
                }
            }
            if (viewState.imported.isNotEmpty()) {
                stickyHeader(key = "header_imported") {
                    SectionHeader(text = stringResource(id = R.string.import_subscriptions_imported))
                }
                items(
                    items = viewState.imported,
                    key = { "imported_${it.id}" },
                ) { item ->
                    ImportedPodcastItem(podcast = item)
                }
            }
        }

        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(
                        start = 16.dp,
                        top = 12.dp,
                        end = 16.dp,
                        bottom = 12.dp + LocalBottomDockPadding.current,
                    ),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Button(
                onClick = onSubscribeAllPodcasts,
                enabled = !viewState.isLoading,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(id = R.string.import_subscriptions_subscribe_all),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(vertical = 8.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun ImportCard(content: @Composable () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
        content = content,
    )
}

@Composable
private fun FailedToImportItem(text: String) {
    ImportCard {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(16.dp),
        )
    }
}

@Composable
private fun FailedToImportWithSuggestionItem(
    failed: FailedToImportWithSuggestion,
    onSuggestionAccepted: (FailedToImportWithSuggestion) -> Unit,
) {
    ImportCard {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PodcastSummaryRow(podcast = failed.suggestion)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                FilledTonalButton(onClick = { onSuggestionAccepted(failed) }) {
                    Text(
                        text = stringResource(id = R.string.import_subscriptions_failed_import_confirm_suggestion),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun ImportedPodcastItem(podcast: Podcast) {
    ImportCard {
        Box(modifier = Modifier.padding(12.dp)) {
            PodcastSummaryRow(podcast = podcast)
        }
    }
}

@Composable
private fun PodcastSummaryRow(podcast: Podcast) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            url = podcast.artwork,
            contentDescription = podcast.title,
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
                text = podcast.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (podcast.author.isNotBlank()) {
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

@ThemePreview
@Composable
private fun FailedToImportWithSuggestionPreview() {
    PreviewTheme {
        FailedToImportWithSuggestionItem(
            failed =
                FailedToImportWithSuggestion(
                    text = "Stuff you should know",
                    suggestion = podcast(),
                ),
            onSuggestionAccepted = { },
        )
    }
}

@ThemePreview
@Composable
private fun ImportedPodcastPreview() {
    PreviewTheme {
        ImportedPodcastItem(podcast())
    }
}

@ThemePreview
@Composable
private fun FailedToImportPreview() {
    PreviewTheme {
        FailedToImportItem(
            text = "Stuff you should know",
        )
    }
}

@ThemePreview
@Composable
private fun ImportSubscriptionsScreenPreview() {
    val viewState =
        ImportSubscriptionsViewState(
            isLoading = false,
            subscribed = false,
            imported =
                listOf(
                    podcast(id = 1),
                    podcast(id = 2),
                    podcast(id = 3),
                ),
            failedToImport = listOf("How To Money", "The Bike Shed"),
            failedToImportWithSuggestion =
                listOf(
                    FailedToImportWithSuggestion(text = "Stuff you should know", podcast(id = 4)),
                ),
        )
    PreviewTheme {
        ImportSubscriptionsScreen(
            viewState = viewState,
            onSubscriptionsDataFilePicked = { },
            onSubscribeAllPodcasts = { },
            onSuggestionAccepted = { },
            onBack = { },
        )
    }
}
