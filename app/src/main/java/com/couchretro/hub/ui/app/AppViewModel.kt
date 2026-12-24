package com.couchretro.hub.ui.app

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.couchretro.hub.AppContainer
import com.couchretro.hub.data.apps.InstalledApp
import com.couchretro.hub.data.apps.InstalledAppCatalog
import com.couchretro.hub.data.backup.LibraryBackupStore
import com.couchretro.hub.data.diagnostics.DiagnosticsEnvironment
import com.couchretro.hub.data.diagnostics.DiagnosticsExporter
import com.couchretro.hub.data.diagnostics.DiagnosticsReport
import com.couchretro.hub.data.diagnostics.DiagnosticsSnapshot
import com.couchretro.hub.data.diagnostics.FolderDiagnostic
import com.couchretro.hub.data.diagnostics.ScanIssue
import com.couchretro.hub.data.library.CollectionRules
import com.couchretro.hub.data.local.CollectionEntity
import com.couchretro.hub.data.local.CollectionGameEntity
import com.couchretro.hub.data.local.Console
import com.couchretro.hub.data.local.FolderEntity
import com.couchretro.hub.data.local.GameEntity
import com.couchretro.hub.data.metadata.GameMetadataOverrides
import com.couchretro.hub.data.metadata.effectiveTitle
import com.couchretro.hub.data.preferences.AppearancePreferences
import com.couchretro.hub.data.preferences.AppearanceSettings
import com.couchretro.hub.data.repository.ArtworkRefreshProgress
import com.couchretro.hub.data.repository.LibraryRepository
import com.couchretro.hub.data.repository.MetadataRefreshStatus
import com.couchretro.hub.data.repository.ScanProgress
import com.couchretro.hub.data.repository.ScanStage
import com.couchretro.hub.emulator.EmulatorId
import com.couchretro.hub.emulator.EmulatorLauncher
import com.couchretro.hub.emulator.EmulatorPreferences
import com.couchretro.hub.emulator.InstalledEmulator
import com.couchretro.hub.emulator.LaunchResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AppUiState(
    /** Visible games only; hidden files live in [hiddenGames]. */
    val games: List<GameEntity> = emptyList(),
    val hiddenGames: List<GameEntity> = emptyList(),
    val platformCounts: Map<String, Int> = emptyMap(),
    val recentGames: List<GameEntity> = emptyList(),
    val folders: List<FolderEntity> = emptyList(),
    val collections: List<CollectionEntity> = emptyList(),
    val collectionGames: List<CollectionGameEntity> = emptyList(),
    val installedEmulators: List<InstalledEmulator> = emptyList(),
    val selectedGame: GameEntity? = null,
    val scanProgress: ScanProgress? = null,
    val message: String? = null,
    /** Bumped when emulator preferences change so UI re-reads them. */
    val emulatorPrefsVersion: Int = 0,
    /** Folders whose persisted SAF read permission is missing or was released. */
    val foldersNeedingAccess: Set<String> = emptySet(),
    /** Recent scan failures and warnings, newest last. */
    val scanIssues: List<ScanIssue> = emptyList(),
    /** Apps and games with a launcher entry on this device. */
    val installedApps: List<InstalledApp> = emptyList(),
    /** Wider, warmer focus outlines chosen in Settings. */
    val highContrastFocus: Boolean = false,
    /** Skips card and header transitions, or Android's animator scale is off. */
    val reduceMotion: Boolean = false,
    /** True while a user-triggered artwork lookup is running. */
    val metadataRefreshing: Boolean = false,
    /** Non-null while the bulk missing-artwork refresh is running. */
    val artworkRefresh: ArtworkRefreshProgress? = null,
)

private data class CollectionState(
    val collections: List<CollectionEntity>,
    val collectionGames: List<CollectionGameEntity>,
)

private data class LibraryState(
    val games: List<GameEntity>,
    val platformCounts: Map<String, Int>,
    val recentGames: List<GameEntity>,
    val folders: List<FolderEntity>,
    val collections: List<CollectionEntity>,
    val collectionGames: List<CollectionGameEntity>,
)

private data class UiCoreState(
    val library: LibraryState,
    val selectedUri: String?,
    val progress: ScanProgress?,
    val transient: TransientState,
    val emulators: List<InstalledEmulator>,
)

/** Message and in-flight flags that change often and are not part of the library. */
private data class TransientState(
    val message: String?,
    val metadataRefreshing: Boolean,
    val artworkRefresh: ArtworkRefreshProgress?,
)

private data class UiSettingsState(
    val installedApps: List<InstalledApp>,
    val appearance: AppearanceSettings,
    val emulatorPrefsVersion: Int,
)

class AppViewModel(
    private val repository: LibraryRepository,
    private val emulatorLauncher: EmulatorLauncher,
    val emulatorPreferences: EmulatorPreferences,
    private val diagnosticsExporter: DiagnosticsExporter,
    private val installedAppCatalog: InstalledAppCatalog,
    private val backupStore: LibraryBackupStore,
    private val appearancePreferences: AppearancePreferences,
) : ViewModel() {
    val diagnosticsEnvironment: DiagnosticsEnvironment = diagnosticsExporter.environment()

    private val selectedGameUri = MutableStateFlow<String?>(null)
    private val scanProgress = MutableStateFlow<ScanProgress?>(null)
    private val message = MutableStateFlow<String?>(null)
    private val metadataRefreshing = MutableStateFlow(false)
    private val artworkRefresh = MutableStateFlow<ArtworkRefreshProgress?>(null)
    private val installedEmulators = MutableStateFlow<List<InstalledEmulator>>(emptyList())
    private val scanIssues = MutableStateFlow<List<ScanIssue>>(emptyList())
    private val installedApps = MutableStateFlow<List<InstalledApp>>(emptyList())
    private val appearance = MutableStateFlow(appearancePreferences.load())
    private val emulatorPrefsVersion = MutableStateFlow(0)
    private val folderAccessRefresh = MutableStateFlow(0)
    private val foldersNeedingAccess = combine(
        repository.observeFolders(),
        folderAccessRefresh,
    ) { folders, _ ->
        folders.filterNot(repository::hasFolderAccess).map { it.uri }.toSet()
    }.flowOn(Dispatchers.IO)
    private var scanJob: Job? = null
    private var artworkRefreshJob: Job? = null

    private val collectionState = combine(
        repository.observeCollections(),
        repository.observeCollectionGames(),
    ) { collections, memberships ->
        CollectionState(collections = collections, collectionGames = memberships)
    }

    private val libraryState = combine(
        repository.observeGames(),
        repository.observePlatformCounts(),
        repository.observeRecentlyPlayed(),
        repository.observeFolders(),
        collectionState,
    ) { games, counts, recentGames, folders, collections ->
        LibraryState(
            games = games,
            platformCounts = counts.associate { it.platform to it.gameCount },
            recentGames = recentGames,
            folders = folders,
            collections = collections.collections,
            collectionGames = collections.collectionGames,
        )
    }

    private val transientState = combine(
        message,
        metadataRefreshing,
        artworkRefresh,
    ) { currentMessage, refreshing, bulkRefresh ->
        TransientState(
            message = currentMessage,
            metadataRefreshing = refreshing,
            artworkRefresh = bulkRefresh,
        )
    }

    private val uiCoreState = combine(
        libraryState,
        selectedGameUri,
        scanProgress,
        transientState,
        installedEmulators,
    ) { library, selectedUri, progress, transient, emulators ->
        UiCoreState(
            library = library,
            selectedUri = selectedUri,
            progress = progress,
            transient = transient,
            emulators = emulators,
        )
    }

    private val uiSettingsState = combine(
        installedApps,
        appearance,
        emulatorPrefsVersion,
    ) { apps, look, prefsVersion ->
        UiSettingsState(
            installedApps = apps,
            appearance = look,
            emulatorPrefsVersion = prefsVersion,
        )
    }

    val uiState = combine(
        uiCoreState,
        uiSettingsState,
        foldersNeedingAccess,
        scanIssues,
    ) { core, settings, revokedFolders, issues ->
        AppUiState(
            games = core.library.games.filterNot { it.hidden },
            hiddenGames = core.library.games.filter { it.hidden },
            platformCounts = core.library.platformCounts,
            recentGames = core.library.recentGames,
            folders = core.library.folders,
            collections = core.library.collections,
            collectionGames = core.library.collectionGames,
            installedEmulators = core.emulators,
            selectedGame = core.library.games.firstOrNull { it.uri == core.selectedUri },
            scanProgress = core.progress,
            message = core.transient.message,
            emulatorPrefsVersion = settings.emulatorPrefsVersion,
            foldersNeedingAccess = revokedFolders,
            scanIssues = issues,
            installedApps = settings.installedApps,
            highContrastFocus = settings.appearance.highContrastFocus,
            reduceMotion = settings.appearance.reduceMotion,
            metadataRefreshing = core.transient.metadataRefreshing,
            artworkRefresh = core.transient.artworkRefresh,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppUiState(),
    )

    init {
        refreshEmulators()
        refreshInstalledApps()
    }

    fun refreshEmulators() {
        installedEmulators.value = emulatorLauncher.installedEmulators()
    }

    fun refreshInstalledApps() {
        viewModelScope.launch(Dispatchers.IO) {
            installedApps.value = runCatching { installedAppCatalog.load() }
                .getOrDefault(emptyList())
        }
    }

    fun launchInstalledApp(app: InstalledApp) {
        val launched = runCatching { installedAppCatalog.launch(app) }.getOrDefault(false)
        if (!launched) {
            message.value = "Could not open ${app.label}. It may have been uninstalled."
        }
    }

    fun addFolder(uri: Uri) {
        startScan {
            repository.addFolder(uri)
            repository.scanFolder(uri).collect(::handleProgress)
        }
    }

    /** Re-grants access when the user picks the same tree again. */
    fun restoreFolderAccess(folder: FolderEntity, uri: Uri) {
        if (!repository.isSameTree(Uri.parse(folder.uri), uri)) {
            message.value = "Choose the same folder (${folder.displayName}) to restore access."
            return
        }
        addFolder(uri)
    }

    fun refreshFolderAccess() {
        folderAccessRefresh.value += 1
    }

    fun rescanAll() {
        startScan {
            repository.scanAllFolders().collect(::handleProgress)
        }
    }

    fun rescanFolder(folder: FolderEntity) {
        startScan {
            repository.rescanFolder(folder).collect(::handleProgress)
        }
    }

    fun scanDeviceStorage() {
        startScan {
            repository.scanDeviceStorage().collect(::handleProgress)
        }
    }

    fun cancelScan() {
        val wasScanning = scanJob?.isActive == true
        scanJob?.cancel()
        scanJob = null
        scanProgress.value = null
        if (wasScanning) message.value = "Scan cancelled."
    }

    fun removeFolder(folder: FolderEntity) {
        viewModelScope.launch {
            runCatching { repository.removeFolder(Uri.parse(folder.uri)) }
                .onSuccess { message.value = "Folder removed" }
                .onFailure { message.value = it.message ?: "Could not remove folder" }
        }
    }

    fun showGame(uri: String) {
        selectedGameUri.value = uri
    }

    fun dismissGame() {
        selectedGameUri.value = null
    }

    fun toggleFavorite(game: GameEntity) {
        viewModelScope.launch {
            repository.toggleFavorite(game.uri, !game.favorite)
        }
    }

    fun toggleHidden(game: GameEntity) {
        val hide = !game.hidden
        viewModelScope.launch {
            repository.setGameHidden(game.uri, hide)
            message.value = if (hide) {
                "${game.effectiveTitle} is hidden. Find it under Search → Show hidden."
            } else {
                "${game.effectiveTitle} is back in the library."
            }
        }
    }

    /**
     * Saves manual title, release year, and description edits from the details
     * screen. Blank fields clear that override. Returns false when the year is
     * invalid so the editor can stay open with the user's input intact.
     */
    fun saveGameMetadata(
        game: GameEntity,
        rawTitle: String,
        rawDescription: String,
        rawYear: String,
    ): Boolean {
        val edits = when (
            val result = GameMetadataOverrides.editsFromRaw(rawTitle, rawDescription, rawYear)
        ) {
            is GameMetadataOverrides.EditResult.InvalidYear -> {
                message.value = "Enter a release year from ${GameMetadataOverrides.MIN_YEAR} " +
                    "to ${GameMetadataOverrides.MAX_YEAR}, or leave it blank."
                return false
            }

            is GameMetadataOverrides.EditResult.Valid -> result.edits
        }
        viewModelScope.launch {
            try {
                val saved = repository.updateGameMetadata(game.uri, edits)
                message.value = if (saved) {
                    "Game info saved."
                } else {
                    "This game is no longer in the library."
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                message.value = "Could not save game info."
            }
        }
        return true
    }

    /** Copies a picked image into private storage and uses it as the game's cover. */
    fun setCustomCover(game: GameEntity, imageUri: Uri) {
        viewModelScope.launch {
            try {
                val saved = repository.setCustomCover(game.uri, imageUri)
                message.value = if (saved) {
                    "Custom cover saved."
                } else {
                    "This game is no longer in the library."
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                message.value = error.message ?: "Could not use that image."
            }
        }
    }

    fun removeCustomCover(game: GameEntity) {
        viewModelScope.launch {
            try {
                val removed = repository.clearCustomCover(game.uri)
                message.value = if (removed) {
                    "Custom cover removed."
                } else {
                    "This game is no longer in the library."
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                message.value = "Could not remove the custom cover."
            }
        }
    }

    /** Clears every manual override for one game and restores scanned/scraped info. */
    fun resetGameMetadata(game: GameEntity) {
        viewModelScope.launch {
            try {
                val reset = repository.resetGameMetadata(game.uri)
                message.value = if (reset) {
                    "Game info reset to scanned details."
                } else {
                    "This game is no longer in the library."
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                message.value = "Could not reset game info."
            }
        }
    }

    /**
     * Creates a collection, optionally adding [gameUri] straight away. Returns
     * false synchronously when the name is blank, too long, or already taken.
     */
    fun createCollection(rawName: String, gameUri: String? = null): Boolean {
        val existing = uiState.value.collections.map { it.name }
        val name = when (val result = CollectionRules.validateName(rawName, existing)) {
            is CollectionRules.NameResult.Valid -> result.name
            else -> {
                message.value = collectionNameMessage(result)
                return false
            }
        }
        viewModelScope.launch {
            try {
                val id = repository.createCollection(name)
                if (id == null) {
                    message.value = collectionNameMessage(CollectionRules.NameResult.Duplicate)
                    return@launch
                }
                val added = gameUri != null && repository.addGameToCollection(id, gameUri)
                message.value = if (gameUri != null && added) {
                    "Created \"$name\" and added the game."
                } else {
                    "Collection \"$name\" created."
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                message.value = "Could not create the collection."
            }
        }
        return true
    }

    /** Renames a collection; returns false synchronously on invalid or duplicate names. */
    fun renameCollection(collection: CollectionEntity, rawName: String): Boolean {
        val state = uiState.value.collections
        val existing = state.firstOrNull { it.id == collection.id } ?: return false
        val name = when (
            val result = CollectionRules.validateName(
                rawName,
                state.map { it.name },
                currentName = existing.name,
            )
        ) {
            is CollectionRules.NameResult.Valid -> result.name
            else -> {
                message.value = collectionNameMessage(result)
                return false
            }
        }
        viewModelScope.launch {
            try {
                val renamed = repository.renameCollection(collection.id, name)
                message.value = if (renamed) {
                    "Collection renamed to \"$name\"."
                } else {
                    "Could not rename the collection."
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                message.value = "Could not rename the collection."
            }
        }
        return true
    }

    fun setCollectionPinned(collection: CollectionEntity, pinned: Boolean) {
        viewModelScope.launch {
            try {
                val saved = repository.setCollectionPinned(collection.id, pinned)
                message.value = when {
                    !saved -> "Collection no longer exists."
                    pinned -> "\"${collection.name}\" pinned to Home."
                    else -> "\"${collection.name}\" unpinned from Home."
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                message.value = "Could not update the collection."
            }
        }
    }

    fun deleteCollection(collection: CollectionEntity) {
        viewModelScope.launch {
            try {
                val deleted = repository.deleteCollection(collection.id)
                message.value = if (deleted) {
                    "Deleted collection \"${collection.name}\"."
                } else {
                    "Collection no longer exists."
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                message.value = "Could not delete the collection."
            }
        }
    }

    fun moveCollection(collection: CollectionEntity, delta: Int) {
        viewModelScope.launch {
            runCatching { repository.moveCollection(collection.id, delta) }
        }
    }

    /** Adds or removes [game] from [collection] depending on its current membership. */
    fun toggleCollectionMembership(collection: CollectionEntity, game: GameEntity) {
        val isMember = uiState.value.collectionGames.any {
            it.collectionId == collection.id && it.gameUri == game.uri
        }
        viewModelScope.launch {
            try {
                if (isMember) {
                    repository.removeGameFromCollection(collection.id, game.uri)
                    message.value = "Removed ${game.effectiveTitle} from \"${collection.name}\"."
                } else {
                    repository.addGameToCollection(collection.id, game.uri)
                    message.value = "Added ${game.effectiveTitle} to \"${collection.name}\"."
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                message.value = "Could not update the collection."
            }
        }
    }

    fun removeGameFromCollection(collection: CollectionEntity, game: GameEntity) {
        viewModelScope.launch {
            try {
                val removed = repository.removeGameFromCollection(collection.id, game.uri)
                message.value = if (removed) {
                    "Removed ${game.effectiveTitle} from \"${collection.name}\"."
                } else {
                    "Game was not in that collection."
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                message.value = "Could not update the collection."
            }
        }
    }

    fun moveGameInCollection(collection: CollectionEntity, gameUri: String, delta: Int) {
        viewModelScope.launch {
            runCatching { repository.moveGameInCollection(collection.id, gameUri, delta) }
        }
    }

    private fun collectionNameMessage(result: CollectionRules.NameResult): String = when (result) {
        CollectionRules.NameResult.Blank -> "Enter a collection name."
        CollectionRules.NameResult.TooLong ->
            "Use ${CollectionRules.MAX_NAME_LENGTH} characters or fewer."
        CollectionRules.NameResult.Duplicate ->
            "A collection with that name already exists."
        is CollectionRules.NameResult.Valid -> ""
    }

    /** Retries artwork lookup for one game, even if a scan tried recently. */
    fun refreshMetadata(game: GameEntity) {
        if (metadataRefreshing.value) return
        metadataRefreshing.value = true
        viewModelScope.launch(Dispatchers.IO) {
            try {
                when (repository.refreshMetadata(game)) {
                    MetadataRefreshStatus.UPDATED ->
                        message.value = "Artwork updated."

                    MetadataRefreshStatus.NO_ARTWORK ->
                        message.value = "No artwork found."

                    MetadataRefreshStatus.FAILED ->
                        message.value = "Could not refresh metadata."
                }
            } finally {
                metadataRefreshing.value = false
            }
        }
    }

    /** Retries artwork lookup for every game that still has no cover art. */
    fun refreshMissingArtwork() {
        if (artworkRefreshJob?.isActive == true) return
        artworkRefreshJob = viewModelScope.launch(Dispatchers.IO) {
            var latest: ArtworkRefreshProgress? = null
            try {
                val summary = repository.refreshMissingArtwork { progress ->
                    latest = progress
                    artworkRefresh.value = progress
                }
                message.value = when {
                    summary.total == 0 -> "Every game already has artwork."
                    summary.cancelled ->
                        "Artwork refresh stopped after ${summary.checked} of ${summary.total} checked " +
                            "(${summary.updated} updated)."
                    summary.updated == 0 ->
                        "No new artwork found for ${summary.total} games."
                    else ->
                        "Artwork updated for ${summary.updated} of ${summary.total} games."
                }
            } catch (_: CancellationException) {
                val progress = latest
                message.value = if (progress == null) {
                    "Artwork refresh cancelled."
                } else {
                    "Artwork refresh stopped after ${progress.completed} of ${progress.total} checked " +
                        "(${progress.updated} updated)."
                }
            } finally {
                artworkRefresh.value = null
            }
        }
    }

    fun cancelArtworkRefresh() {
        artworkRefreshJob?.cancel()
    }

    fun setConsoleEmulator(console: Console, emulatorId: EmulatorId?) {
        emulatorPreferences.setPreferredEmulatorId(console, emulatorId)
        emulatorPrefsVersion.value += 1
        message.value = if (emulatorId == null) {
            "Using default emulator for ${console.shortName}."
        } else {
            "Emulator preference saved for ${console.shortName}."
        }
    }

    fun setGameEmulatorOverride(game: GameEntity, emulatorId: EmulatorId?) {
        emulatorPreferences.setGameEmulatorOverride(game.uri, emulatorId)
        emulatorPrefsVersion.value += 1
        message.value = if (emulatorId == null) {
            "Game will use the console emulator setting."
        } else {
            "Game emulator override saved."
        }
    }

    fun launchGame(game: GameEntity) {
        when (val result = emulatorLauncher.launch(game)) {
            is LaunchResult.Launched -> {
                viewModelScope.launch {
                    repository.recordGameLaunch(game.uri)
                }
            }

            is LaunchResult.MissingEmulator -> {
                val console = Console.fromId(game.platform)
                val hint = if (console != null) " for ${console.shortName}" else ""
                message.value = "${result.definition.displayName} is not installed$hint. Install it or pick another emulator."
            }

            is LaunchResult.Failed -> {
                message.value = result.message
            }
        }
    }

    fun clearMessage() {
        message.value = null
    }

    fun showMessage(value: String) {
        message.value = value
    }

    fun setHighContrastFocus(enabled: Boolean) {
        appearancePreferences.setHighContrastFocus(enabled)
        appearance.update { it.copy(highContrastFocus = enabled) }
    }

    fun setReduceMotion(enabled: Boolean) {
        appearancePreferences.setReduceMotion(enabled)
        appearance.update { it.copy(reduceMotion = enabled) }
    }

    fun exportDiagnostics(uri: Uri) {
        val state = uiState.value
        val snapshot = DiagnosticsSnapshot(
            gameCount = state.games.size,
            folders = state.folders.map { folder ->
                FolderDiagnostic(
                    sourceType = folder.sourceType,
                    hasAccess = folder.uri !in state.foldersNeedingAccess,
                )
            },
            emulators = state.installedEmulators.map { it.definition.displayName },
            scanIssues = state.scanIssues,
        )
        val report = DiagnosticsReport.build(diagnosticsEnvironment, snapshot)
        viewModelScope.launch {
            runCatching { diagnosticsExporter.export(uri, report) }
                .onSuccess { message.value = "Diagnostics exported." }
                .onFailure {
                    message.value = "Could not export diagnostics: ${it.message ?: "unknown error"}"
                }
        }
    }

    fun exportLibraryBackup(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val backup = repository.buildBackup()
                backupStore.export(uri, backup)
                backup
            }.onSuccess { backup ->
                message.value = "Library metadata saved (${backup.games.size} games, " +
                    "${backup.folders.size} folders, ${backup.collections.size} collections)."
            }.onFailure {
                message.value = "Could not save library metadata: ${it.message ?: "unknown error"}"
            }
        }
    }

    fun importLibraryBackup(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val backup = backupStore.import(uri)
                    ?: error("This file is not a CouchRetro library backup.")
                backup to repository.applyBackup(backup)
            }.onSuccess { (_, result) ->
                message.value = buildString {
                    append("Imported metadata for ${result.matchedGames} games")
                    if (result.missingGames > 0) {
                        append(" (${result.missingGames} not on this device)")
                    }
                    append(" and ${result.restoredFolders} folders")
                    if (result.restoredCollections > 0) {
                        append(", ${result.restoredCollections} collections")
                        append(" (${result.restoredCollectionGames} games)")
                    }
                    if (result.missingCollectionGames > 0) {
                        append(" (${result.missingCollectionGames} collection games not on this device)")
                    }
                    append(".")
                }
            }.onFailure {
                message.value = "Could not import library metadata: ${it.message ?: "unknown error"}"
            }
        }
    }

    private fun recordScanIssue(scanMessage: String) {
        scanIssues.update { issues ->
            (issues + ScanIssue(scanMessage, System.currentTimeMillis()))
                .takeLast(MAX_SCAN_ISSUES)
        }
    }

    private fun startScan(block: suspend () -> Unit) {
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            try {
                block()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                scanProgress.value = null
                refreshFolderAccess()
                val failure = error.message ?: "Could not scan this folder."
                recordScanIssue(failure)
                message.value = failure
            }
        }
    }

    private fun handleProgress(progress: ScanProgress) {
        when (progress.stage) {
            ScanStage.SCANNING, ScanStage.FETCHING_METADATA -> {
                scanProgress.value = progress
            }

            ScanStage.COMPLETE -> {
                scanProgress.value = null
                refreshFolderAccess()
                val summary = completionSummary(progress)
                if (progress.warningCount > 0 || progress.partial || progress.failedFolders.isNotEmpty()) {
                    recordScanIssue(summary)
                }
                message.value = summary
            }

            ScanStage.ERROR -> {
                scanProgress.value = null
                refreshFolderAccess()
                val failure = progress.error ?: "Scan failed."
                recordScanIssue(failure)
                message.value = failure
            }
        }
    }

    private fun completionSummary(progress: ScanProgress): String = buildString {
        append("${progress.romsFound} games found")
        if (progress.folderCount > 1) {
            append(" across ${progress.folderCount} folders")
        } else {
            append(" in ${progress.folderName}")
        }
        if (progress.removedFiles > 0) {
            append(" • ${progress.removedFiles} missing removed")
        }
        if (progress.warningCount > 0) {
            append(" • ${progress.warningCount} issues")
        }
        if (progress.partial) {
            append(" • partial scan, missing games kept")
        }
        if (progress.failedFolders.isNotEmpty()) {
            append(" • ${progress.failedFolders.size} folder(s) failed")
        }
    }

    companion object {
        private const val MAX_SCAN_ISSUES = 10

        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                AppViewModel(
                    repository = container.libraryRepository,
                    emulatorLauncher = container.emulatorLauncher,
                    emulatorPreferences = container.emulatorPreferences,
                    diagnosticsExporter = container.diagnosticsExporter,
                    installedAppCatalog = container.installedAppCatalog,
                    backupStore = container.backupStore,
                    appearancePreferences = container.appearancePreferences,
                )
            }
        }
    }
}
