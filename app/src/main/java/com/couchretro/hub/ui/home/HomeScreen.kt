package com.couchretro.hub.ui.home

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import com.couchretro.hub.R
import com.couchretro.hub.data.library.CollectionOrganizer
import com.couchretro.hub.data.library.GameGrouper
import com.couchretro.hub.data.local.CollectionEntity
import com.couchretro.hub.data.local.Console
import com.couchretro.hub.data.local.FolderEntity
import com.couchretro.hub.data.local.GameEntity
import com.couchretro.hub.ui.app.AppUiState
import com.couchretro.hub.ui.app.AppViewModel
import com.couchretro.hub.ui.common.ConsoleCard
import com.couchretro.hub.ui.common.EmptyLibrary
import com.couchretro.hub.ui.common.GameCard
import com.couchretro.hub.ui.common.LocalAppearance
import com.couchretro.hub.ui.common.SectionHeader
import com.couchretro.hub.ui.common.TvTextButton
import com.couchretro.hub.ui.common.launchSaf
import com.couchretro.hub.ui.theme.Background
import com.couchretro.hub.ui.theme.Primary
import com.couchretro.hub.ui.theme.TextPrimary
import com.couchretro.hub.ui.theme.TextSecondary

@Composable
fun HomeScreen(
    viewModel: AppViewModel,
    uiState: AppUiState,
    onConsoleClick: (Console) -> Unit,
    onFreeGamesClick: () -> Unit,
    onSearchClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onAppsClick: () -> Unit,
    onCollectionsClick: () -> Unit,
    onCollectionClick: (CollectionEntity) -> Unit,
) {
    var focusedConsole by remember { mutableStateOf(Console.NES) }
    var folderAwaitingAccess by remember { mutableStateOf<FolderEntity?>(null) }
    var showGameNight by rememberSaveable { mutableStateOf(false) }
    val firstShelfFocus = remember { FocusRequester() }
    val emptyStateFocus = remember { FocusRequester() }
    // Land on something actionable instead of the Roblox banner, which sits above
    // the shelves and would otherwise be the first focusable element on the screen.
    LaunchedEffect(uiState.games.isEmpty()) {
        val target = if (uiState.games.isEmpty()) emptyStateFocus else firstShelfFocus
        repeat(6) {
            withFrameNanos { }
            if (runCatching { target.requestFocus() }.isSuccess) return@LaunchedEffect
        }
    }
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
    // Collapse multi-disc sets into a single shelf entry, keeping the first
    // matching disc so shelf ordering (recent, newest) still makes sense.
    val groupKeyByUri = remember(uiState.games) {
        GameGrouper.group(uiState.games)
            .flatMap { group -> group.games.map { it.uri to group.key } }
            .toMap()
    }
    val collapseDiscs: (List<GameEntity>) -> List<GameEntity> = { games ->
        games.mapNotNull { game -> groupKeyByUri[game.uri]?.let { it to game } }
            .distinctBy { it.first }
            .map { it.second }
    }
    val pinnedCollectionShelves = remember(
        uiState.collections,
        uiState.collectionGames,
        uiState.games,
    ) {
        CollectionOrganizer.pinnedShelves(
            collections = uiState.collections,
            memberships = uiState.collectionGames,
            games = uiState.games,
        )
    }
    val collectionGameCounts = remember(
        uiState.collections,
        uiState.collectionGames,
        uiState.games,
    ) {
        CollectionOrganizer.gamesByCollection(
            memberships = uiState.collectionGames,
            games = uiState.games,
            visibleOnly = true,
        ).mapValues { (_, games) -> games.size }
    }
    val appearance = LocalAppearance.current
    val accent by animateColorAsState(
        targetValue = Color(focusedConsole.accentColor).copy(alpha = 0.22f),
        animationSpec = if (appearance.reduceMotion) snap() else tween(durationMillis = 300),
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
                Button(onClick = onSearchClick) { Text("Search") }
                Spacer(Modifier.width(10.dp))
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
                Spacer(Modifier.width(10.dp))
                Button(onClick = onAppsClick) {
                    Text(stringResource(R.string.apps_button))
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

            if (uiState.games.isEmpty()) {
                Column(modifier = Modifier.weight(1f)) {
                    EmptyLibrary(
                        onAddGames = launchAddFolder,
                        onScanDevice = viewModel::scanDeviceStorage,
                        modifier = Modifier.weight(1f),
                        focusRequester = emptyStateFocus,
                    )
                    RobloxLauncher(
                        onMessage = viewModel::showMessage,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 28.dp),
                ) {
                    item(key = "game-night-banner") {
                        GameNightBanner(
                            onClick = { showGameNight = true },
                            modifier = Modifier
                                .padding(horizontal = 24.dp, vertical = 6.dp)
                                .testTag("home-game-night"),
                        )
                    }

                    val playNext = collapseDiscs(
                        uiState.recentGames + uiState.games.filter { it.favorite },
                    ).take(12)
                    if (playNext.isNotEmpty()) {
                        item {
                            GameShelf(
                                title = stringResource(R.string.play_next),
                                games = playNext,
                                onGameClick = viewModel::showGame,
                                initialFocusRequester = firstShelfFocus,
                            )
                        }
                    }

                    val recentlyAdded = collapseDiscs(
                        uiState.games.sortedByDescending { it.addedAt },
                    ).take(12)
                    if (recentlyAdded.isNotEmpty()) {
                        item {
                            GameShelf(
                                title = stringResource(R.string.recently_added),
                                games = recentlyAdded,
                                onGameClick = viewModel::showGame,
                                initialFocusRequester =
                                    if (playNext.isEmpty()) firstShelfFocus else null,
                            )
                        }
                    }

                    pinnedCollectionShelves.forEach { shelf ->
                        item(key = "pinned-collection-${shelf.collection.id}") {
                            GameShelf(
                                title = shelf.collection.name,
                                games = collapseDiscs(shelf.games),
                                onGameClick = viewModel::showGame,
                            )
                        }
                    }

                    item {
                        SectionHeader(title = stringResource(R.string.collections_title))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 24.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            items(uiState.collections, key = { it.id }) { collection ->
                                CollectionTile(
                                    title = collection.name,
                                    subtitle = stringResource(
                                        if ((collectionGameCounts[collection.id] ?: 0) == 1) {
                                            R.string.collections_game_count_one
                                        } else {
                                            R.string.collections_game_count
                                        },
                                        collectionGameCounts[collection.id] ?: 0,
                                    ),
                                    badge = if (collection.pinned) {
                                        stringResource(R.string.collections_pinned)
                                    } else {
                                        null
                                    },
                                    accent = Primary,
                                    onClick = { onCollectionClick(collection) },
                                    modifier = Modifier.testTag("home-collection-${collection.id}"),
                                )
                            }
                            item(key = "manage-collections") {
                                CollectionTile(
                                    title = stringResource(R.string.collections_manage),
                                    subtitle = stringResource(R.string.collections_create_card_hint),
                                    badge = null,
                                    accent = Color(0xFF6A5ACD),
                                    onClick = onCollectionsClick,
                                    modifier = Modifier.testTag("home-manage-collections"),
                                )
                            }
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

                    val favorites = collapseDiscs(uiState.games.filter { it.favorite })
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

                    // Kept at the end of the list so the Roblox tile never sits
                    // between the header and the library in the D-pad path.
                    item {
                        SectionHeader(title = stringResource(R.string.more_section))
                        RobloxLauncher(
                            onMessage = viewModel::showMessage,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }
    }

    if (showGameNight) {
        GameNightDialog(
            games = uiState.games,
            onDismiss = { showGameNight = false },
            onPlay = { game ->
                showGameNight = false
                viewModel.launchGame(game)
            },
            onDetails = { game ->
                showGameNight = false
                viewModel.showGame(game.uri)
            },
        )
    }
}

@Composable
private fun GameNightBanner(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val appearance = LocalAppearance.current
    val ring = appearance.focusRing
    val scale by animateFloatAsState(
        targetValue = if (focused && !appearance.reduceMotion) 1.02f else 1f,
        animationSpec = if (appearance.reduceMotion) snap() else tween(durationMillis = 150),
        label = "gameNightBannerScale",
    )
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF5B3FD1).copy(alpha = 0.85f), Color(0xFF1B2340)),
                ),
            )
            .then(
                if (focused) {
                    Modifier.border(ring.width, ring.color, shape)
                } else {
                    Modifier
                },
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.game_night_title),
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(R.string.game_night_banner_hint),
                color = Color.White.copy(alpha = 0.82f),
                fontSize = 13.sp,
            )
        }
        Text(
            text = stringResource(R.string.game_night_banner_action),
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Black.copy(alpha = 0.32f))
                .padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun GameShelf(
    title: String,
    games: List<GameEntity>,
    onGameClick: (String) -> Unit,
    initialFocusRequester: FocusRequester? = null,
) {
    SectionHeader(title = title)
    LazyRow(
        // Preserve the last focused game card when a modal (such as Game Details)
        // temporarily takes focus and then closes.
        modifier = Modifier.focusRestorer(),
        contentPadding = PaddingValues(horizontal = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        itemsIndexed(games, key = { _, game -> game.uri }) { index, game ->
            GameCard(
                game = game,
                onClick = { onGameClick(game.uri) },
                modifier = Modifier.testTag("game-card-${game.uri}").then(
                    if (index == 0 && initialFocusRequester != null) {
                        Modifier.focusRequester(initialFocusRequester)
                    } else {
                        Modifier
                    },
                ),
            )
        }
    }
}

@Composable
private fun CollectionTile(
    title: String,
    subtitle: String,
    badge: String?,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val appearance = LocalAppearance.current
    val ring = appearance.focusRing
    val scale by animateFloatAsState(
        targetValue = if (focused && !appearance.reduceMotion) 1.05f else 1f,
        animationSpec = if (appearance.reduceMotion) snap() else tween(durationMillis = 150),
        label = "collectionTileScale",
    )
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .width(240.dp)
            .height(132.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(accent.copy(alpha = 0.72f), Color(0xFF171B24)),
                ),
            )
            .then(
                if (focused) {
                    Modifier.border(ring.width, ring.color, shape)
                } else {
                    Modifier
                },
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(16.dp),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = subtitle,
                color = Color.White.copy(alpha = 0.82f),
                fontSize = 12.sp,
                maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }
        if (badge != null) {
            Text(
                text = badge,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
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
