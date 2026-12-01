package com.couchretro.hub.ui.app

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.couchretro.hub.AppContainer
import com.couchretro.hub.data.local.FolderEntity
import com.couchretro.hub.data.local.GameEntity
import com.couchretro.hub.data.repository.LibraryRepository
import com.couchretro.hub.data.repository.ScanProgress
import com.couchretro.hub.data.repository.ScanStage
import com.couchretro.hub.emulator.EmulatorLauncher
import com.couchretro.hub.emulator.InstalledEmulator
import com.couchretro.hub.emulator.LaunchResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AppUiState(
    val games: List<GameEntity> = emptyList(),
    val platformCounts: Map<String, Int> = emptyMap(),
    val recentGames: List<GameEntity> = emptyList(),
    val folders: List<FolderEntity> = emptyList(),
    val installedEmulators: List<InstalledEmulator> = emptyList(),
    val selectedGame: GameEntity? = null,
    val scanProgress: ScanProgress? = null,
    val message: String? = null,
)

private data class LibraryState(
    val games: List<GameEntity>,
    val platformCounts: Map<String, Int>,
    val recentGames: List<GameEntity>,
    val folders: List<FolderEntity>,
)

class AppViewModel(
    private val repository: LibraryRepository,
    private val emulatorLauncher: EmulatorLauncher,
) : ViewModel() {
    private val selectedGameUri = MutableStateFlow<String?>(null)
    private val scanProgress = MutableStateFlow<ScanProgress?>(null)
    private val message = MutableStateFlow<String?>(null)
    private val installedEmulators = MutableStateFlow<List<InstalledEmulator>>(emptyList())
    private var scanJob: Job? = null
    private var pendingPlaySession: Pair<String, Long>? = null

    private val libraryState = combine(
        repository.observeGames(),
        repository.observePlatformCounts(),
        repository.observeRecentlyPlayed(),
        repository.observeFolders(),
    ) { games, counts, recentGames, folders ->
        LibraryState(
            games = games,
            platformCounts = counts.associate { it.platform to it.gameCount },
            recentGames = recentGames,
            folders = folders,
        )
    }

    val uiState = combine(
        libraryState,
        selectedGameUri,
        scanProgress,
        message,
        installedEmulators,
    ) { library, selectedUri, progress, currentMessage, emulators ->
        AppUiState(
            games = library.games,
            platformCounts = library.platformCounts,
            recentGames = library.recentGames,
            folders = library.folders,
            installedEmulators = emulators,
            selectedGame = library.games.firstOrNull { it.uri == selectedUri },
            scanProgress = progress,
            message = currentMessage,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppUiState(),
    )

    init {
        refreshEmulators()
    }

    fun refreshEmulators() {
        installedEmulators.value = emulatorLauncher.installedEmulators()
    }

    /** Completes the previous external-emulator session when CouchRetro becomes active again. */
    fun onHostResumed() {
        val session = pendingPlaySession ?: return
        pendingPlaySession = null
        val duration = (System.currentTimeMillis() - session.second).coerceAtLeast(0)
        viewModelScope.launch {
            repository.recordPlaySession(session.first, duration)
        }
    }

    fun addFolder(uri: Uri) {
        startScan {
            repository.addFolder(uri)
            repository.scanFolder(uri).collect(::handleProgress)
        }
    }

    fun rescanAll() {
        startScan {
            repository.scanAllFolders().collect(::handleProgress)
        }
    }

    fun scanDeviceStorage() {
        startScan {
            repository.scanDeviceStorage().collect(::handleProgress)
        }
    }

    fun cancelScan() {
        scanJob?.cancel()
        scanJob = null
        scanProgress.value = null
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

    fun launchGame(game: GameEntity) {
        when (val result = emulatorLauncher.launch(game)) {
            is LaunchResult.Launched -> {
                val startedAt = System.currentTimeMillis()
                pendingPlaySession = game.uri to startedAt
                viewModelScope.launch {
                    repository.recordPlaySession(game.uri, 0)
                }
            }

            is LaunchResult.MissingEmulator -> {
                message.value = "${result.definition.displayName} is not installed."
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

    private fun startScan(block: suspend () -> Unit) {
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            try {
                block()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                scanProgress.value = null
                message.value = error.message ?: "Could not scan this folder."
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
                message.value = "${progress.romsFound} games found in ${progress.folderName}"
            }

            ScanStage.ERROR -> {
                scanProgress.value = null
                message.value = progress.error ?: "Scan failed."
            }
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                AppViewModel(
                    repository = container.libraryRepository,
                    emulatorLauncher = container.emulatorLauncher,
                )
            }
        }
    }
}
