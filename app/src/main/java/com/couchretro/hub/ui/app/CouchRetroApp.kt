package com.couchretro.hub.ui.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.couchretro.hub.data.local.Console
import com.couchretro.hub.ui.apps.InstalledAppsScreen
import com.couchretro.hub.ui.collections.CollectionsScreen
import com.couchretro.hub.ui.common.Appearance
import com.couchretro.hub.ui.common.GameDetailsDialog
import com.couchretro.hub.ui.common.LocalAppearance
import com.couchretro.hub.ui.common.MessageBanner
import com.couchretro.hub.ui.common.ScanDialog
import com.couchretro.hub.ui.common.systemAnimationsEnabled
import com.couchretro.hub.ui.controller.ControllerTestScreen
import com.couchretro.hub.ui.freegames.FreeGamesScreen
import com.couchretro.hub.ui.home.HomeScreen
import com.couchretro.hub.ui.library.LibraryScreen
import com.couchretro.hub.ui.search.SearchScreen
import com.couchretro.hub.ui.settings.SettingsScreen
import com.couchretro.hub.ui.theme.Background

@Composable
fun CouchRetroApp(viewModel: AppViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val appearance = Appearance(
        highContrastFocus = uiState.highContrastFocus,
        reduceMotion = uiState.reduceMotion || !systemAnimationsEnabled(),
    )

    Box(
        modifier = Modifier.fillMaxSize().background(Background),
    ) {
        CompositionLocalProvider(LocalAppearance provides appearance) {
            NavHost(navController = navController, startDestination = "home") {
                composable("home") {
                    HomeScreen(
                        viewModel = viewModel,
                        uiState = uiState,
                        onConsoleClick = { console -> navController.navigate("library/${console.id}") },
                        onFreeGamesClick = { navController.navigate("free-games") },
                        onSearchClick = { navController.navigate("search") },
                        onSettingsClick = { navController.navigate("settings") },
                        onAppsClick = { navController.navigate("apps") },
                        onCollectionsClick = { navController.navigate("collections/-1") },
                        onCollectionClick = { collection ->
                            navController.navigate("collections/${collection.id}")
                        },
                    )
                }
                composable(
                    route = "collections/{collectionId}",
                    arguments = listOf(
                        navArgument("collectionId") {
                            type = NavType.LongType
                            defaultValue = -1L
                        },
                    ),
                ) { entry ->
                    val collectionId = entry.arguments?.getLong("collectionId") ?: -1L
                    CollectionsScreen(
                        uiState = uiState,
                        initialCollectionId = collectionId.takeIf { it > 0 },
                        onBack = { navController.popBackStack() },
                        onGameClick = viewModel::showGame,
                        onCreateCollection = { name -> viewModel.createCollection(name) },
                        onRenameCollection = viewModel::renameCollection,
                        onDeleteCollection = viewModel::deleteCollection,
                        onSetCollectionPinned = viewModel::setCollectionPinned,
                        onMoveCollection = viewModel::moveCollection,
                        onRemoveGameFromCollection = viewModel::removeGameFromCollection,
                        onMoveGameInCollection = viewModel::moveGameInCollection,
                    )
                }
                composable("search") {
                    SearchScreen(
                        games = uiState.games,
                        hiddenGames = uiState.hiddenGames,
                        onBack = { navController.popBackStack() },
                        onGameClick = viewModel::showGame,
                    )
                }
                composable("apps") {
                    InstalledAppsScreen(
                        apps = uiState.installedApps,
                        onBack = { navController.popBackStack() },
                        onLaunch = viewModel::launchInstalledApp,
                        onRefresh = viewModel::refreshInstalledApps,
                    )
                }
                composable("free-games") {
                    FreeGamesScreen(
                        onBack = { navController.popBackStack() },
                        onAddDownloadedFolder = viewModel::addFolder,
                    )
                }
                composable("settings") {
                    SettingsScreen(
                        uiState = uiState,
                        environment = viewModel.diagnosticsEnvironment,
                        onBack = { navController.popBackStack() },
                        onExport = viewModel::exportDiagnostics,
                        onExportBackup = viewModel::exportLibraryBackup,
                        onImportBackup = viewModel::importLibraryBackup,
                        onOpenControllerTest = { navController.navigate("controller-test") },
                        onSetHighContrastFocus = viewModel::setHighContrastFocus,
                        onSetReduceMotion = viewModel::setReduceMotion,
                        onRefreshMissingArtwork = viewModel::refreshMissingArtwork,
                        onCancelArtworkRefresh = viewModel::cancelArtworkRefresh,
                        onRescanFolder = viewModel::rescanFolder,
                        onError = viewModel::showMessage,
                    )
                }
                composable("controller-test") {
                    ControllerTestScreen(onBack = { navController.popBackStack() })
                }
                composable(
                    route = "library/{consoleId}",
                    arguments = listOf(navArgument("consoleId") { type = NavType.StringType }),
                ) { entry ->
                    val consoleId = entry.arguments?.getString("consoleId")
                    val console = Console.fromId(consoleId.orEmpty()) ?: Console.NES
                    LibraryScreen(
                        console = console,
                        uiState = uiState,
                        onBack = { navController.popBackStack() },
                        onGameClick = viewModel::showGame,
                    )
                }
            }
        }

        uiState.message?.let { message ->
            MessageBanner(
                message = message,
                onDismiss = viewModel::clearMessage,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }
        uiState.scanProgress?.let { progress ->
            ScanDialog(progress = progress, onCancel = viewModel::cancelScan)
        }
        uiState.selectedGame?.let { game ->
            GameDetailsDialog(
                game = game,
                installedEmulators = uiState.installedEmulators,
                emulatorPreferences = viewModel.emulatorPreferences,
                emulatorPrefsVersion = uiState.emulatorPrefsVersion,
                onDismiss = viewModel::dismissGame,
                onPlay = { viewModel.launchGame(game); viewModel.dismissGame() },
                onToggleFavorite = { viewModel.toggleFavorite(game) },
                onToggleHidden = { viewModel.toggleHidden(game) },
                onSetConsoleEmulator = viewModel::setConsoleEmulator,
                onSetGameEmulator = viewModel::setGameEmulatorOverride,
                allGames = uiState.games + uiState.hiddenGames,
                onSelectGame = { disc -> viewModel.showGame(disc.uri) },
                metadataRefreshing = uiState.metadataRefreshing,
                onRefreshMetadata = { viewModel.refreshMetadata(game) },
                onSaveGameMetadata = viewModel::saveGameMetadata,
                onSetCustomCover = viewModel::setCustomCover,
                onRemoveCustomCover = viewModel::removeCustomCover,
                onResetGameMetadata = viewModel::resetGameMetadata,
                collections = uiState.collections,
                collectionGames = uiState.collectionGames,
                onToggleCollection = viewModel::toggleCollectionMembership,
                onCreateCollection = { rawName, gameUri ->
                    viewModel.createCollection(rawName, gameUri)
                },
                onMessage = viewModel::showMessage,
            )
        }
    }
}
