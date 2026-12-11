package com.couchretro.hub.ui.home

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import com.couchretro.hub.R
import com.couchretro.hub.data.local.Console
import com.couchretro.hub.data.local.FolderEntity
import com.couchretro.hub.data.local.GameEntity
import com.couchretro.hub.ui.app.AppUiState
import com.couchretro.hub.ui.app.AppViewModel
import com.couchretro.hub.ui.common.ConsoleCard
import com.couchretro.hub.ui.common.EmptyLibrary
import com.couchretro.hub.ui.common.GameCard
import com.couchretro.hub.ui.common.SectionHeader
import com.couchretro.hub.ui.common.TvTextButton
import com.couchretro.hub.ui.common.launchSaf
import com.couchretro.hub.ui.theme.Background
import com.couchretro.hub.ui.theme.TextPrimary
import com.couchretro.hub.ui.theme.TextSecondary

@Composable
fun HomeScreen(
    viewModel: AppViewModel,
    uiState: AppUiState,
    onConsoleClick: (Console) -> Unit,
    onFreeGamesClick: () -> Unit,
    onSettingsClick: () -> Unit,
) {
    var focusedConsole by remember { mutableStateOf(Console.NES) }
    var folderAwaitingAccess by remember { mutableStateOf<FolderEntity?>(null) }
    val pickerUnavailable = stringResource(R.string.file_picker_unavailable)
    val addFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) viewModel.addFolder(uri)
    }
    val restoreAccessLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        val folder = folderAwaitingAccess
        folderAwaitingAccess = null
        if (uri != null && folder != null) viewModel.restoreFolderAccess(folder, uri)
    }
    val launchAddFolder: () -> Unit = {
        addFolderLauncher.launchSaf(null) { viewModel.showMessage(pickerUnavailable) }
    }
    val consolesWithGames = Console.entries.filter { console ->
        (uiState.platformCounts[console.id] ?: 0) > 0
    }
    val accent by animateColorAsState(
        targetValue = Color(focusedConsole.accentColor).copy(alpha = 0.22f),
        label = "homeAccent",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(accent, Background, Background),
                ),
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 20.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.home_title),
                        color = TextPrimary,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "${uiState.games.size} games • ${uiState.folders.size} folders",
                        color = TextSecondary,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                Button(onClick = onFreeGamesClick) { Text("Free Games") }
                Spacer(Modifier.width(10.dp))
                Button(onClick = { viewModel.rescanAll() }) {
                    Text(stringResource(R.string.rescan))
                }
                Spacer(Modifier.width(10.dp))
                Button(onClick = launchAddFolder) {
                    Text(stringResource(R.string.add_games))
                }
                Spacer(Modifier.width(10.dp))
                Button(onClick = onSettingsClick) {
                    Text(stringResource(R.string.settings))
                }
            }

            Text(
                text = if (uiState.installedEmulators.isEmpty()) {
                    stringResource(R.string.no_emulators)
                } else {
                    stringResource(
                        R.string.emulators_installed,
                        uiState.installedEmulators.joinToString { it.definition.displayName },
                    )
                },
                color = if (uiState.installedEmulators.isEmpty()) TextSecondary else TextPrimary,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp),
            )

            RobloxLauncher(
                onMessage = viewModel::showMessage,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
            )

            if (uiState.games.isEmpty()) {
                EmptyLibrary(
                    onAddGames = launchAddFolder,
                    onScanDevice = viewModel::scanDeviceStorage,
                    modifier = Modifier.weight(1f),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 28.dp),
                ) {
                    if (uiState.recentGames.isNotEmpty()) {
                        item {
                            GameShelf(
                                title = stringResource(R.string.continue_playing),
                                games = uiState.recentGames,
                                onGameClick = viewModel::showGame,
                            )
                        }
                    }

                    val recentlyAdded = uiState.games
                        .sortedByDescending { it.addedAt }
                        .take(12)
                    if (recentlyAdded.isNotEmpty()) {
                        item {
                            GameShelf(
                                title = stringResource(R.string.recently_added),
                                games = recentlyAdded,
                                onGameClick = viewModel::showGame,
                            )
                        }
                    }

                    item {
                        SectionHeader(title = stringResource(R.string.consoles))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 24.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            items(consolesWithGames, key = { it.id }) { console ->
                                ConsoleCard(
                                    console = console,
                                    gameCount = uiState.platformCounts[console.id] ?: 0,
                                    onFocused = { focusedConsole = console },
                                    onClick = { onConsoleClick(console) },
                                )
                            }
                        }
                    }

                    val favorites = uiState.games.filter { it.favorite }
                    if (favorites.isNotEmpty()) {
                        item {
                            GameShelf(
                                title = stringResource(R.string.favorites),
                                games = favorites,
                                onGameClick = viewModel::showGame,
                            )
                        }
                    }

                    if (uiState.folders.isNotEmpty()) {
                        item {
                            SectionHeader(title = stringResource(R.string.folders))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 24.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(uiState.folders, key = { it.uri }) { folder ->
                                    FolderItem(
                                        folder = folder,
                                        needsAccess = folder.uri in uiState.foldersNeedingAccess,
                                        onRemove = { viewModel.removeFolder(folder) },
                                        onRestoreAccess = {
                                            folderAwaitingAccess = folder
                                            restoreAccessLauncher.launchSaf(null) {
                                                folderAwaitingAccess = null
                                                viewModel.showMessage(pickerUnavailable)
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GameShelf(
    title: String,
    games: List<GameEntity>,
    onGameClick: (String) -> Unit,
) {
    SectionHeader(title = title)
    LazyRow(
        contentPadding = PaddingValues(horizontal = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        items(games, key = { it.uri }) { game ->
            GameCard(
                game = game,
                onClick = { onGameClick(game.uri) },
            )
        }
    }
}

@Composable
private fun FolderItem(
    folder: FolderEntity,
    needsAccess: Boolean,
    onRemove: () -> Unit,
    onRestoreAccess: () -> Unit,
) {
    Row(
        modifier = Modifier
            .background(Color(0xFF1A2030), androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
            .padding(start = 14.dp, top = 6.dp, bottom = 6.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.width(220.dp)) {
            Text(
                text = folder.displayName,
                color = TextPrimary,
                fontSize = 14.sp,
                maxLines = 1,
            )
            if (needsAccess) {
                Text(
                    text = stringResource(R.string.folder_access_needed),
                    color = Color(0xFFFFB86B),
                    fontSize = 12.sp,
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        if (needsAccess) {
            TvTextButton(
                text = stringResource(R.string.restore_access),
                onClick = onRestoreAccess,
            )
        }
        TvTextButton(
            text = stringResource(R.string.remove_folder_action),
            onClick = onRemove,
        )
    }
}
