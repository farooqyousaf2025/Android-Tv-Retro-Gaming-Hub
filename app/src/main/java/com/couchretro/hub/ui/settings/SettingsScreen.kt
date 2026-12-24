package com.couchretro.hub.ui.settings
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import com.couchretro.hub.R
import com.couchretro.hub.data.diagnostics.DiagnosticsEnvironment
import com.couchretro.hub.data.diagnostics.DiagnosticsReport
import com.couchretro.hub.data.local.FolderEntity
import com.couchretro.hub.data.metadata.hasArtwork
import com.couchretro.hub.ui.app.AppUiState
import com.couchretro.hub.ui.common.DialogDivider
import com.couchretro.hub.ui.common.InfoRow
import com.couchretro.hub.ui.common.launchSaf
import com.couchretro.hub.ui.theme.Background
import com.couchretro.hub.ui.theme.TextPrimary
import com.couchretro.hub.ui.theme.TextSecondary
import java.time.LocalDate

@Composable
fun SettingsScreen(
    uiState: AppUiState,
    environment: DiagnosticsEnvironment,
    onBack: () -> Unit,
    onExport: (Uri) -> Unit,
    onExportBackup: (Uri) -> Unit,
    onImportBackup: (Uri) -> Unit,
    onOpenControllerTest: () -> Unit,
    onSetHighContrastFocus: (Boolean) -> Unit,
    onSetReduceMotion: (Boolean) -> Unit,
    onRefreshMissingArtwork: () -> Unit,
    onCancelArtworkRefresh: () -> Unit,
    onRescanFolder: (FolderEntity) -> Unit,
    onError: (String) -> Unit,
) {
    val pickerUnavailable = stringResource(R.string.file_picker_unavailable)
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        if (uri != null) onExport(uri)
    }
    val backupExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        if (uri != null) onExportBackup(uri)
    }
    val backupImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) onImportBackup(uri)
    }
    BackHandler(onBack = onBack)
    val entryFocus = remember { FocusRequester() }
    val refreshFocus = remember { FocusRequester() }
    val cancelFocus = remember { FocusRequester() }
    var refreshWasActive by remember { mutableStateOf(false) }
    val artworkRefreshActive = uiState.artworkRefresh != null
    LaunchedEffect(artworkRefreshActive) {
        if (artworkRefreshActive) {
            refreshWasActive = true
            withFrameNanos { }
            runCatching { cancelFocus.requestFocus() }
        } else if (refreshWasActive) {
            refreshWasActive = false
            withFrameNanos { }
            runCatching { refreshFocus.requestFocus() }
        }
    }
    LaunchedEffect(Unit) {
        repeat(6) {
            withFrameNanos { }
            if (runCatching { entryFocus.requestFocus() }.isSuccess) return@LaunchedEffect
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Background)
            .padding(horizontal = 24.dp, vertical = 20.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(onClick = onBack, modifier = Modifier.focusRequester(entryFocus)) { Text(stringResource(R.string.back)) }
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.diagnostics_title),
                    color = TextPrimary,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = stringResource(R.string.diagnostics_subtitle),
                    color = TextSecondary,
                    fontSize = 13.sp,
                )
            }
            Button(
                onClick = {
                    val fileName = "couchretro-diagnostics-${LocalDate.now()}.txt"
                    exportLauncher.launchSaf(fileName) { onError(pickerUnavailable) }
                },
            ) {
                Text(stringResource(R.string.export_diagnostics))
            }
        }

        Spacer(Modifier.height(16.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            item {
                SectionTitle(stringResource(R.string.about_section))
                InfoRow(stringResource(R.string.app_version_label), environment.versionName)
                InfoRow(stringResource(R.string.version_code_label), environment.versionCode.toString())
                InfoRow(
                    stringResource(R.string.android_version_label),
                    "${environment.androidRelease} (SDK ${environment.sdkInt})",
                )
                InfoRow(stringResource(R.string.device_label), environment.deviceLabel)
                InfoRow(stringResource(R.string.package_label), environment.packageName)
            }

            item {
                Spacer(Modifier.height(16.dp))
                SectionTitle(stringResource(R.string.library_section))
                InfoRow(stringResource(R.string.games_label), uiState.games.size.toString())
                InfoRow(stringResource(R.string.folders_label), uiState.folders.size.toString())
                InfoRow(
                    stringResource(R.string.consoles_label),
                    uiState.platformCounts.size.toString(),
                )
                uiState.folders.forEachIndexed { index, folder ->
                    FolderRow(
                        name = folder.displayName.ifBlank { "Folder ${index + 1}" },
                        hasAccess = folder.uri !in uiState.foldersNeedingAccess,
                        onRescan = { onRescanFolder(folder) },
                    )
                }
            }

            item {
                Spacer(Modifier.height(16.dp))
                SectionTitle(stringResource(R.string.artwork_section))
                val missingArtwork = remember(uiState.games, uiState.hiddenGames) {
                    (uiState.games + uiState.hiddenGames).count { !it.hasArtwork }
                }
                InfoRow(
                    label = stringResource(R.string.artwork_missing_label),
                    value = missingArtwork.toString(),
                )
                val refresh = uiState.artworkRefresh
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onRefreshMissingArtwork,
                        enabled = refresh == null,
                        modifier = Modifier.focusRequester(refreshFocus),
                    ) {
                        Text(stringResource(R.string.artwork_refresh_missing))
                    }
                    if (refresh != null) {
                        Button(
                            onClick = onCancelArtworkRefresh,
                            modifier = Modifier.focusRequester(cancelFocus),
                        ) {
                            Text(stringResource(R.string.cancel))
                        }
                    }
                }
                if (refresh != null) {
                    Text(
                        text = stringResource(
                            R.string.artwork_refresh_progress,
                            refresh.completed,
                            refresh.total,
                            refresh.updated,
                        ),
                        color = TextPrimary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    Text(
                        text = refresh.currentName,
                        color = TextSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = stringResource(R.string.artwork_refresh_help),
                    color = TextSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }

            item {
                Spacer(Modifier.height(16.dp))
                SectionTitle(stringResource(R.string.emulators_section))
                if (uiState.installedEmulators.isEmpty()) {
                    Text(
                        text = stringResource(R.string.no_emulators),
                        color = TextSecondary,
                        fontSize = 14.sp,
                    )
                } else {
                    uiState.installedEmulators.forEach { emulator ->
                        InfoRow(
                            label = emulator.definition.displayName,
                            value = emulator.packageName,
                        )
                    }
                }
            }

            item {
                Spacer(Modifier.height(16.dp))
                SectionTitle(stringResource(R.string.metadata_backup_section))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            val fileName = "couchretro-metadata-${LocalDate.now()}.txt"
                            backupExportLauncher.launchSaf(fileName) {
                                onError(pickerUnavailable)
                            }
                        },
                    ) {
                        Text(stringResource(R.string.backup_export))
                    }
                    Button(
                        onClick = {
                            backupImportLauncher.launchSaf(arrayOf("text/plain", "*/*")) {
                                onError(pickerUnavailable)
                            }
                        },
                    ) {
                        Text(stringResource(R.string.backup_import))
                    }
                }
                Text(
                    text = stringResource(R.string.metadata_backup_help),
                    color = TextSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }

            item {
                Spacer(Modifier.height(16.dp))
                SectionTitle(stringResource(R.string.controller_section))
                Button(onClick = onOpenControllerTest) {
                    Text(stringResource(R.string.controller_test_open))
                }
                Text(
                    text = stringResource(R.string.controller_test_subtitle),
                    color = TextSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }

            item {
                Spacer(Modifier.height(16.dp))
                SectionTitle(stringResource(R.string.appearance_section))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { onSetHighContrastFocus(!uiState.highContrastFocus) }) {
                        Text(
                            text = settingLabel(
                                label = stringResource(R.string.high_contrast_focus),
                                enabled = uiState.highContrastFocus,
                            ),
                        )
                    }
                    Button(onClick = { onSetReduceMotion(!uiState.reduceMotion) }) {
                        Text(
                            text = settingLabel(
                                label = stringResource(R.string.reduce_motion),
                                enabled = uiState.reduceMotion,
                            ),
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.appearance_help),
                    color = TextSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }

            item {
                Spacer(Modifier.height(16.dp))
                SectionTitle(stringResource(R.string.scan_issues_section))
                if (uiState.scanIssues.isEmpty()) {
                    Text(
                        text = stringResource(R.string.no_scan_issues),
                        color = TextSecondary,
                        fontSize = 14.sp,
                    )
                } else {
                    uiState.scanIssues.reversed().forEach { issue ->
                        Text(
                            text = "${DiagnosticsReport.formatTime(issue.occurredAt)} — " +
                                DiagnosticsReport.sanitize(issue.message),
                            color = TextSecondary,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(vertical = 3.dp),
                        )
                    }
                }
            }

            item {
                Spacer(Modifier.height(20.dp))
                DialogDivider()
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.export_help),
                    color = TextSecondary,
                    fontSize = 12.sp,
                )
            }
        }
    }
}

@Composable
private fun settingLabel(label: String, enabled: Boolean): String =
    "$label: ${stringResource(if (enabled) R.string.setting_on else R.string.setting_off)}"

@Composable
private fun SectionTitle(title: String) {
    Text(
        text = title,
        color = TextPrimary,
        fontSize = 18.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(bottom = 6.dp),
    )
}

@Composable
private fun FolderRow(
    name: String,
    hasAccess: Boolean,
    onRescan: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = name,
            color = TextSecondary,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = stringResource(
                if (hasAccess) R.string.folder_access_ok else R.string.folder_access_missing,
            ),
            color = if (hasAccess) TextPrimary else Color(0xFFFFB86B),
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.width(12.dp))
        Button(
            onClick = onRescan,
            enabled = hasAccess,
        ) {
            Text(stringResource(R.string.rescan))
        }
    }
}
