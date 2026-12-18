package com.couchretro.hub.data.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import androidx.room.withTransaction
import com.couchretro.hub.data.backup.BackupApplyResult
import com.couchretro.hub.data.backup.BackupFolder
import com.couchretro.hub.data.backup.BackupGame
import com.couchretro.hub.data.backup.LibraryBackup
import com.couchretro.hub.data.local.Console
import com.couchretro.hub.data.local.FolderEntity
import com.couchretro.hub.data.local.GameDao
import com.couchretro.hub.data.local.GameEntity
import com.couchretro.hub.data.local.LibraryDatabase
import com.couchretro.hub.data.local.PlatformCount
import com.couchretro.hub.data.remote.LibretroMetadataScraper
import com.couchretro.hub.data.remote.MetadataScraper
import com.couchretro.hub.data.remote.MetadataRefreshPolicy
import com.couchretro.hub.data.remote.missingArtwork
import com.couchretro.hub.data.remote.withScrapedMetadata
import com.couchretro.hub.data.scanner.DeviceStorageScanner
import com.couchretro.hub.data.scanner.RomNameParser
import com.couchretro.hub.data.scanner.RomScanner
import com.couchretro.hub.data.scanner.ScanEvent
import com.couchretro.hub.data.scanner.ScanReconciler
import com.couchretro.hub.data.scanner.ScannedRom
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class ScanStage {
    SCANNING,
    FETCHING_METADATA,
    COMPLETE,
    ERROR,
}

/** Outcome of a user-triggered artwork lookup for a single game. */
enum class MetadataRefreshStatus {
    UPDATED,
    NO_ARTWORK,
    FAILED,
}

/** Live progress for the bulk "refresh missing artwork" action. */
data class ArtworkRefreshProgress(
    val completed: Int,
    val total: Int,
    val updated: Int,
    val currentName: String,
)

data class ArtworkRefreshSummary(
    val total: Int,
    val checked: Int,
    val updated: Int,
    val cancelled: Boolean,
)

data class ScanProgress(
    val stage: ScanStage,
    val folderName: String,
    val filesScanned: Int = 0,
    val romsFound: Int = 0,
    val currentPath: String = "",
    val error: String? = null,
    val folderUri: String = "",
    val folderIndex: Int = 1,
    val folderCount: Int = 1,
    /** Games removed because they no longer exist in the folder (complete scans only). */
    val removedFiles: Int = 0,
    /** Non-fatal problems such as unreadable files or missing checksums. */
    val warningCount: Int = 0,
    /** True when parts of the folder could not be read, so missing games were kept. */
    val partial: Boolean = false,
    /** True when the stored SAF permission for this folder is no longer usable. */
    val accessLost: Boolean = false,
    val failedFolders: List<String> = emptyList(),
)

class LibraryRepository(
    private val context: Context,
    private val database: LibraryDatabase,
    private val scanner: RomScanner = RomScanner(context),
    private val deviceStorageScanner: DeviceStorageScanner = DeviceStorageScanner(context),
    private val metadataScraper: MetadataScraper = LibretroMetadataScraper(),
) {
    private val gameDao: GameDao = database.gameDao()
    private val folderDao = database.folderDao()
    private val scanMutex = Mutex()

    fun observeGames(): Flow<List<GameEntity>> = gameDao.observeAll()

    fun observeFolders(): Flow<List<FolderEntity>> = folderDao.observeAll()

    fun observePlatformCounts(): Flow<List<PlatformCount>> = gameDao.observePlatformCounts()

    fun observeFavorites(): Flow<List<GameEntity>> = gameDao.observeFavorites()

    fun observeRecentlyPlayed(limit: Int = 12): Flow<List<GameEntity>> =
        gameDao.observeRecentlyPlayed(limit)

    suspend fun findByUri(uri: String): GameEntity? = gameDao.findByUri(uri)

    /**
     * True when a stored folder can still be opened. Device-storage scans are
     * owned by this app and do not depend on a SAF grant.
     */
    fun hasFolderAccess(folder: FolderEntity): Boolean {
        if (folder.sourceType == "device") return true
        return context.contentResolver.persistedUriPermissions.any { permission ->
            permission.uri.toString() == folder.uri && permission.isReadPermission
        }
    }

    /** Compares two tree URIs by document id so equivalent picker results match. */
    fun isSameTree(first: Uri, second: Uri): Boolean = runCatching {
        DocumentsContract.getTreeDocumentId(first) == DocumentsContract.getTreeDocumentId(second)
    }.getOrDefault(first == second)

    suspend fun addFolder(treeUri: Uri): FolderEntity = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        } catch (error: SecurityException) {
            throw IllegalStateException(
                "CouchRetro could not keep access to this folder. Add it again and allow access.",
                error,
            )
        }
        val document = runCatching { DocumentFile.fromTreeUri(context, treeUri) }.getOrNull()
        val newUri = treeUri.toString()
        // The picker can return an equivalent URI with a different string form.
        // Drop the old folder row and its games so the library is not duplicated.
        folderDao.getAll()
            .filter { it.uri != newUri && isSameTree(Uri.parse(it.uri), treeUri) }
            .forEach { stale ->
                gameDao.deleteBySourceTree(stale.uri)
                folderDao.delete(stale.uri)
            }
        val folder = FolderEntity(
            uri = newUri,
            displayName = document?.name ?: queryFolderName(treeUri) ?: "ROM folder",
        )
        folderDao.upsert(folder)
        folder
    }

    suspend fun removeFolder(treeUri: Uri) = withContext(Dispatchers.IO) {
        if (treeUri.scheme == "device") {
            gameDao.deleteBySourceTree(treeUri.toString())
            folderDao.delete(treeUri.toString())
            return@withContext
        }

        val persisted = context.contentResolver.persistedUriPermissions
        if (persisted.any { it.uri == treeUri }) {
            context.contentResolver.releasePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        gameDao.deleteBySourceTree(treeUri.toString())
        folderDao.delete(treeUri.toString())
    }

    suspend fun toggleFavorite(uri: String, favorite: Boolean) {
        gameDao.updateFavorite(uri, favorite)
    }

    /** Hides a file from shelves, search, and normal library filters. */
    suspend fun setGameHidden(uri: String, hidden: Boolean) {
        gameDao.updateHidden(uri, hidden)
    }

    /**
     * Looks up artwork for one game on demand, bypassing the rescan cooldown.
     * Useful when the first scan ran offline or matched nothing.
     */
    suspend fun refreshMetadata(game: GameEntity): MetadataRefreshStatus =
        withContext(Dispatchers.IO) {
            val rom = game.toScannedRom()
                ?: return@withContext MetadataRefreshStatus.FAILED
            val scraped = scrapeOrNull(rom)
                ?: return@withContext MetadataRefreshStatus.FAILED
            val updated = game.withScrapedMetadata(scraped, System.currentTimeMillis())
            gameDao.upsertAll(listOf(updated))
            if (updated.coverUrl != null && updated.coverUrl != game.coverUrl) {
                MetadataRefreshStatus.UPDATED
            } else {
                MetadataRefreshStatus.NO_ARTWORK
            }
        }

    /**
     * Looks up artwork for every game that still has none, one at a time so it can
     * be cancelled and so the archive host is not hammered. Stops early when the
     * caller's coroutine is cancelled, keeping whatever was already updated.
     */
    suspend fun refreshMissingArtwork(
        onProgress: (ArtworkRefreshProgress) -> Unit = {},
    ): ArtworkRefreshSummary = withContext(Dispatchers.IO) {
        val missing = gameDao.getAll().missingArtwork()
        var checked = 0
        var updated = 0
        var cancelled = false
        for (game in missing) {
            if (!currentCoroutineContext().isActive) {
                cancelled = true
                break
            }
            onProgress(
                ArtworkRefreshProgress(
                    completed = checked,
                    total = missing.size,
                    updated = updated,
                    currentName = game.displayName,
                ),
            )
            val scraped = game.toScannedRom()?.let { scrapeOrNull(it) }
            if (scraped != null) {
                val refreshed = game.withScrapedMetadata(scraped, System.currentTimeMillis())
                gameDao.upsertAll(listOf(refreshed))
                if (!refreshed.coverUrl.isNullOrBlank()) updated++
            }
            checked++
            onProgress(
                ArtworkRefreshProgress(
                    completed = checked,
                    total = missing.size,
                    updated = updated,
                    currentName = game.displayName,
                ),
            )
        }
        ArtworkRefreshSummary(
            total = missing.size,
            checked = checked,
            updated = updated,
            cancelled = cancelled,
        )
    }

    private suspend fun scrapeOrNull(rom: ScannedRom) = try {
        metadataScraper.scrape(rom)
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        null
    }

    private fun GameEntity.toScannedRom(): ScannedRom? {
        val console = Console.fromId(platform) ?: return null
        return ScannedRom(
            uri = uri,
            sourceTreeUri = sourceTreeUri,
            relativePath = relativePath,
            fileName = fileName,
            displayName = displayName,
            platform = console,
            fileSize = fileSize,
            lastModified = lastModified,
            crc32 = crc32,
        )
    }

    suspend fun recordGameLaunch(uri: String) {
        gameDao.recordLaunch(uri, System.currentTimeMillis())
    }

    suspend fun recordPlaySession(uri: String, durationMillis: Long) {
        gameDao.recordPlaySession(
            uri = uri,
            playedAt = System.currentTimeMillis(),
            durationMillis = durationMillis.coerceAtLeast(0),
        )
    }

    /** Snapshot of user-visible metadata. ROM and BIOS contents are never included. */
    suspend fun buildBackup(): LibraryBackup = withContext(Dispatchers.IO) {
        LibraryBackup(
            exportedAt = System.currentTimeMillis(),
            folders = folderDao.getAll().map { folder ->
                BackupFolder(
                    uri = folder.uri,
                    displayName = folder.displayName,
                    sourceType = folder.sourceType,
                    addedAt = folder.addedAt,
                )
            },
            games = gameDao.getAll().map { game ->
                BackupGame(
                    uri = game.uri,
                    fileName = game.fileName,
                    displayName = game.displayName,
                    platform = game.platform,
                    favorite = game.favorite,
                    playTimeMillis = game.playTimeMillis,
                    lastPlayedAt = game.lastPlayedAt,
                    releaseYear = game.releaseYear,
                    metadataSource = game.metadataSource,
                    coverUrl = game.coverUrl,
                    description = game.description,
                    hidden = game.hidden,
                )
            },
        )
    }

    /**
     * Applies a backup to the current library. Games are matched by URI, so
     * metadata lands only on files that are present on this device; entries
     * are never created from a backup alone.
     */
    suspend fun applyBackup(backup: LibraryBackup): BackupApplyResult = withContext(Dispatchers.IO) {
        var restoredFolders = 0
        backup.folders.forEach { saved ->
            if (saved.uri.isBlank()) return@forEach
            folderDao.upsert(
                FolderEntity(
                    uri = saved.uri,
                    displayName = saved.displayName,
                    addedAt = saved.addedAt.takeIf { it > 0 } ?: System.currentTimeMillis(),
                    sourceType = saved.sourceType.ifBlank { "tree" },
                ),
            )
            restoredFolders += 1
        }

        var matched = 0
        var missing = 0
        val now = System.currentTimeMillis()
        backup.games.forEach { saved ->
            val existing = gameDao.findByUri(saved.uri)
            if (existing == null) {
                missing += 1
                return@forEach
            }
            matched += 1
            val restoredCover = existing.coverUrl ?: saved.coverUrl
            val restoredDescription = existing.description ?: saved.description
            val restoredYear = existing.releaseYear ?: saved.releaseYear
            val restoredSource = existing.metadataSource ?: saved.metadataSource
            val hasMetadata = restoredCover != null || restoredDescription != null ||
                restoredYear != null || restoredSource != null
            gameDao.upsertAll(
                listOf(
                    existing.copy(
                        favorite = saved.favorite,
                        playTimeMillis = maxOf(existing.playTimeMillis, saved.playTimeMillis),
                        lastPlayedAt = listOfNotNull(existing.lastPlayedAt, saved.lastPlayedAt)
                            .maxOrNull(),
                        coverUrl = restoredCover,
                        description = restoredDescription,
                        releaseYear = restoredYear,
                        metadataSource = restoredSource,
                        metadataUpdatedAt = existing.metadataUpdatedAt
                            ?: if (hasMetadata) now else null,
                        hidden = if (backup.version >= 2) saved.hidden else existing.hidden,
                    ),
                ),
            )
        }
        BackupApplyResult(
            matchedGames = matched,
            missingGames = missing,
            restoredFolders = restoredFolders,
        )
    }

    fun scanFolder(treeUri: Uri): Flow<ScanProgress> = flow {
        scanMutex.withLock {
            val folder = folderDao.getAll().firstOrNull { it.uri == treeUri.toString() }
                ?: FolderEntity(treeUri.toString(), queryFolderName(treeUri) ?: "ROM folder")
            folderDao.upsert(folder)
            scanFolderInternal(treeUri, folder).collect { emit(it) }
        }
    }.flowOn(Dispatchers.IO)

    /** Rescans one registered folder without touching the others. */
    fun rescanFolder(folder: FolderEntity): Flow<ScanProgress> = flow {
        scanMutex.withLock {
            val events = if (folder.sourceType == "device") {
                scanDeviceFolder(folder)
            } else {
                scanFolderInternal(Uri.parse(folder.uri), folder)
            }
            events.collect { emit(it) }
        }
    }.flowOn(Dispatchers.IO)

    fun scanDeviceStorage(): Flow<ScanProgress> = flow {
        scanMutex.withLock {
            val folder = FolderEntity(
                uri = DeviceStorageScanner.DEVICE_SOURCE_URI,
                displayName = "Device storage",
                sourceType = "device",
            )
            folderDao.upsert(folder)
            scanDeviceFolder(folder).collect { emit(it) }
        }
    }.flowOn(Dispatchers.IO)

    fun scanAllFolders(): Flow<ScanProgress> = flow {
        scanMutex.withLock {
            val folders = folderDao.getAll()
            if (folders.isEmpty()) {
                emit(
                    ScanProgress(
                        stage = ScanStage.COMPLETE,
                        folderName = "Library",
                        currentPath = "No folders to scan",
                    ),
                )
                return@withLock
            }

            var filesScanned = 0
            var romsFound = 0
            var removedFiles = 0
            var warningCount = 0
            var partial = false
            var completedFolders = 0
            val failures = mutableListOf<String>()

            folders.forEachIndexed { index, folder ->
                val events = if (folder.sourceType == "device") {
                    scanDeviceFolder(folder, index + 1, folders.size)
                } else {
                    scanFolderInternal(Uri.parse(folder.uri), folder, index + 1, folders.size)
                }
                events.collect { progress ->
                    when (progress.stage) {
                        ScanStage.COMPLETE -> {
                            completedFolders++
                            filesScanned += progress.filesScanned
                            romsFound += progress.romsFound
                            removedFiles += progress.removedFiles
                            warningCount += progress.warningCount
                            partial = partial || progress.partial
                        }

                        ScanStage.ERROR -> {
                            failures += "${folder.displayName}: ${progress.error ?: "Scan failed."}"
                        }

                        else -> emit(progress)
                    }
                }
            }

            if (completedFolders == 0) {
                emit(
                    ScanProgress(
                        stage = ScanStage.ERROR,
                        folderName = "Library",
                        error = failures.joinToString("\n").ifBlank { "No folders could be scanned." },
                        folderCount = folders.size,
                        failedFolders = failures,
                    ),
                )
            } else {
                emit(
                    ScanProgress(
                        stage = ScanStage.COMPLETE,
                        folderName = "Library",
                        filesScanned = filesScanned,
                        romsFound = romsFound,
                        currentPath = "Library updated",
                        folderCount = folders.size,
                        removedFiles = removedFiles,
                        warningCount = warningCount,
                        partial = partial,
                        failedFolders = failures,
                    ),
                )
            }
        }
    }.flowOn(Dispatchers.IO)

    private data class PersistResult(
        val gameCount: Int,
        val removedFiles: Int,
    )

    private fun scanDeviceFolder(
        folder: FolderEntity,
        folderIndex: Int = 1,
        folderCount: Int = 1,
    ): Flow<ScanProgress> = flow {
        deviceStorageScanner.scan().collect { event ->
            when (event) {
                is ScanEvent.Progress -> emit(
                    ScanProgress(
                        stage = ScanStage.SCANNING,
                        folderName = folder.displayName,
                        filesScanned = event.filesScanned,
                        romsFound = event.romsFound,
                        currentPath = event.currentPath,
                        folderUri = folder.uri,
                        folderIndex = folderIndex,
                        folderCount = folderCount,
                    ),
                )

                is ScanEvent.Failed -> emit(
                    ScanProgress(
                        stage = ScanStage.ERROR,
                        folderName = folder.displayName,
                        error = event.message,
                        folderUri = folder.uri,
                        folderIndex = folderIndex,
                        folderCount = folderCount,
                        accessLost = event.accessLost,
                    ),
                )

                is ScanEvent.Complete -> {
                    emit(
                        ScanProgress(
                            stage = ScanStage.FETCHING_METADATA,
                            folderName = folder.displayName,
                            filesScanned = event.roms.size,
                            romsFound = event.roms.size,
                            currentPath = "Finding cover art",
                            folderUri = folder.uri,
                            folderIndex = folderIndex,
                            folderCount = folderCount,
                            warningCount = event.totalWarnings,
                            partial = event.partial,
                        ),
                    )
                    val result = persistScan(folder, event)
                    emit(
                        ScanProgress(
                            stage = ScanStage.COMPLETE,
                            folderName = folder.displayName,
                            filesScanned = event.roms.size,
                            romsFound = result.gameCount,
                            currentPath = "Library updated",
                            folderUri = folder.uri,
                            folderIndex = folderIndex,
                            folderCount = folderCount,
                            removedFiles = result.removedFiles,
                            warningCount = event.totalWarnings,
                            partial = event.partial,
                        ),
                    )
                }
            }
        }
    }

    private suspend fun persistScan(
        folder: FolderEntity,
        event: ScanEvent.Complete,
    ): PersistResult {
        val previous = gameDao.getBySourceTree(folder.uri)
        val existing = previous.associateBy { it.uri }
        val now = System.currentTimeMillis()
        val merged = event.roms.map { rom -> mergeRom(rom, existing[rom.uri], now) }
        val plan = ScanReconciler.plan(
            previousUris = previous.map { it.uri },
            scannedUris = merged.map { it.uri },
            partial = event.partial,
        )
        database.withTransaction {
            if (plan.deleteMissing) {
                plan.missingUris.forEach { uri -> gameDao.deleteByUri(uri) }
            }
            gameDao.upsertAll(merged)
        }
        return PersistResult(
            gameCount = merged.size,
            removedFiles = if (plan.deleteMissing) plan.missingUris.size else 0,
        )
    }

    private fun scanFolderInternal(
        treeUri: Uri,
        folder: FolderEntity,
        folderIndex: Int = 1,
        folderCount: Int = 1,
    ): Flow<ScanProgress> = flow {
        scanner.scan(treeUri).collect { event ->
            when (event) {
                is ScanEvent.Progress -> emit(
                    ScanProgress(
                        stage = ScanStage.SCANNING,
                        folderName = folder.displayName,
                        filesScanned = event.filesScanned,
                        romsFound = event.romsFound,
                        currentPath = event.currentPath,
                        folderUri = folder.uri,
                        folderIndex = folderIndex,
                        folderCount = folderCount,
                    ),
                )

                is ScanEvent.Failed -> emit(
                    ScanProgress(
                        stage = ScanStage.ERROR,
                        folderName = folder.displayName,
                        error = event.message,
                        folderUri = folder.uri,
                        folderIndex = folderIndex,
                        folderCount = folderCount,
                        accessLost = event.accessLost,
                    ),
                )

                is ScanEvent.Complete -> {
                    emit(
                        ScanProgress(
                            stage = ScanStage.FETCHING_METADATA,
                            folderName = folder.displayName,
                            filesScanned = event.roms.size,
                            romsFound = event.roms.size,
                            currentPath = "Finding cover art",
                            folderUri = folder.uri,
                            folderIndex = folderIndex,
                            folderCount = folderCount,
                            warningCount = event.totalWarnings,
                            partial = event.partial,
                        ),
                    )
                    val existing = gameDao.getBySourceTree(treeUri.toString())
                        .associateBy { it.uri }
                    val now = System.currentTimeMillis()
                    val merged = event.roms.mapIndexed { index, rom ->
                        val game = mergeRom(rom, existing[rom.uri], now)
                        if (index % 8 == 0) {
                            emit(
                                ScanProgress(
                                    stage = ScanStage.FETCHING_METADATA,
                                    folderName = folder.displayName,
                                    filesScanned = event.roms.size,
                                    romsFound = index,
                                    currentPath = rom.displayName,
                                    folderUri = folder.uri,
                                    folderIndex = folderIndex,
                                    folderCount = folderCount,
                                    warningCount = event.totalWarnings,
                                    partial = event.partial,
                                ),
                            )
                        }
                        game
                    }
                    val plan = ScanReconciler.plan(
                        previousUris = existing.keys,
                        scannedUris = merged.map { it.uri },
                        partial = event.partial,
                    )
                    database.withTransaction {
                        if (plan.deleteMissing) {
                            plan.missingUris.forEach { uri -> gameDao.deleteByUri(uri) }
                        }
                        gameDao.upsertAll(merged)
                    }
                    emit(
                        ScanProgress(
                            stage = ScanStage.COMPLETE,
                            folderName = folder.displayName,
                            filesScanned = event.roms.size,
                            romsFound = merged.size,
                            currentPath = "Library updated",
                            folderUri = folder.uri,
                            folderIndex = folderIndex,
                            folderCount = folderCount,
                            removedFiles = if (plan.deleteMissing) plan.missingUris.size else 0,
                            warningCount = event.totalWarnings,
                            partial = event.partial,
                        ),
                    )
                }
            }
        }
    }

    private suspend fun mergeRom(
        rom: ScannedRom,
        previous: GameEntity?,
        now: Long,
    ): GameEntity {
        val shouldRefreshMetadata = MetadataRefreshPolicy.shouldRefresh(
            lastAttemptAt = previous?.metadataUpdatedAt,
            now = now,
        )
        val metadata = if (shouldRefreshMetadata) metadataScraper.scrape(rom) else null
        val parsedName = RomNameParser.parse(rom.fileName)
        return GameEntity(
            uri = rom.uri,
            sourceTreeUri = rom.sourceTreeUri,
            relativePath = rom.relativePath,
            fileName = rom.fileName,
            displayName = rom.displayName,
            platform = rom.platform.id,
            fileSize = rom.fileSize,
            lastModified = rom.lastModified,
            crc32 = rom.crc32,
            coverUrl = previous?.coverUrl ?: metadata?.coverUrl,
            description = previous?.description ?: metadata?.description,
            releaseYear = previous?.releaseYear ?: metadata?.releaseYear ?: parsedName.releaseYear,
            favorite = previous?.favorite ?: false,
            lastPlayedAt = previous?.lastPlayedAt,
            playTimeMillis = previous?.playTimeMillis ?: 0,
            metadataUpdatedAt = if (shouldRefreshMetadata) now else previous?.metadataUpdatedAt,
            metadataSource = previous?.metadataSource
                ?: metadata?.coverUrl?.let { "Libretro" },
            addedAt = previous?.addedAt ?: now,
            hidden = previous?.hidden ?: false,
        )
    }

    private fun queryFolderName(treeUri: Uri): String? = runCatching {
        val documentId = DocumentsContract.getTreeDocumentId(treeUri)
        documentId.substringAfterLast(':').ifBlank { null }
    }.getOrNull()
}
