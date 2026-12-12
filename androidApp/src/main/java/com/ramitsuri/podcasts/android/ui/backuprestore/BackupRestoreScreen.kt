package com.ramitsuri.podcasts.android.ui.backuprestore

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SettingsBackupRestore
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ramitsuri.podcasts.android.R
import com.ramitsuri.podcasts.android.ui.PreviewTheme
import com.ramitsuri.podcasts.android.ui.ThemePreview
import com.ramitsuri.podcasts.android.ui.components.ScreenHeader
import com.ramitsuri.podcasts.android.ui.utils.LocalBottomDockPadding

private val HeroIconContainerSize = 72.dp
private val HeroIconSize = 36.dp

@Composable
fun BackupRestoreScreen(
    state: BackupRestoreViewState,
    onBack: () -> Unit,
    onBackupFilePicked: (Uri) -> Unit,
    onRestoreFilePicked: (Uri) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize(),
    ) {
        ScreenHeader(
            title = stringResource(id = R.string.settings_backup_and_restore),
            onBack = onBack,
        )
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 16.dp)
                    .padding(bottom = LocalBottomDockPadding.current),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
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
                            .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(HeroIconContainerSize),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.SettingsBackupRestore,
                                contentDescription = null,
                                modifier = Modifier.size(HeroIconSize),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                    BackupButton(
                        suggestedFileName = state.backupSuggestedFileName,
                        mimeType = state.mimeType,
                        onBackupFilePicked = onBackupFilePicked,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    RestoreButton(
                        mimeType = state.mimeType,
                        onRestoreFilePicked = onRestoreFilePicked,
                    )
                }
            }
        }
    }
}

@Composable
private fun BackupButton(
    suggestedFileName: String,
    mimeType: String,
    onBackupFilePicked: (Uri) -> Unit,
) {
    val filePicker =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument(mimeType),
            onResult = { uri ->
                if (uri != null) {
                    onBackupFilePicked(uri)
                }
            },
        )
    Button(
        onClick = { filePicker.launch(suggestedFileName) },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = stringResource(id = R.string.backup_restore_backup),
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
private fun RestoreButton(
    mimeType: String,
    onRestoreFilePicked: (Uri) -> Unit,
) {
    val filePicker =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.GetContent(),
            onResult = { uri ->
                if (uri != null) {
                    onRestoreFilePicked(uri)
                }
            },
        )
    FilledTonalButton(
        onClick = { filePicker.launch(mimeType) },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = stringResource(id = R.string.backup_restore_restore),
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@ThemePreview
@Composable
private fun BackupRestoreScreenPreview() {
    PreviewTheme {
        BackupRestoreScreen(
            state =
                BackupRestoreViewState(
                    backupSuggestedFileName = "podcasts_backup.json",
                    mimeType = "application/json",
                ),
            onBack = { },
            onBackupFilePicked = { },
            onRestoreFilePicked = { },
        )
    }
}
