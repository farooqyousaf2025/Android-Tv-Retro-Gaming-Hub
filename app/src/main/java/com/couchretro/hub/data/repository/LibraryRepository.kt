package com.couchretro.hub.data.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import androidx.room.withTransaction
import com.couchretro.hub.data.local.FolderEntity
import com.couchretro.hub.data.local.GameDao
import com.couchretro.hub.data.local.GameEntity
import com.couchretro.hub.data.local.LibraryDatabase
import com.couchretro.hub.data.local.PlatformCount
import com.couchretro.hub.data.remote.LibretroMetadataScraper
import com.couchretro.hub.data.remote.MetadataScraper
import com.couchretro.hub.data.scanner.DeviceStorageScanner
import com.couchretro.hub.data.scanner.RomNameParser
import com.couchretro.hub.data.scanner.RomScanner
import com.couchretro.hub.data.scanner.ScanEvent
import com.couchretro.hub.data.scanner.ScannedRom
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class ScanStage {
    SCANNING,
    FETCHING_METADATA,
    COMPLETE,
    ERROR,
}

data class ScanProgress(
    val stage: ScanStage,
    val folderName: String,
    val filesScanned: Int = 0,
    val romsFound: Int = 0,
    val currentPath: String = "",
    val error: String? = null,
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

    suspend fun addFolder(treeUri: Uri): FolderEntity = withContext(Dispatchers.IO) {
        context.contentResolver.takePersistableUriPermission(
            treeUri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION,
        )
        val document = DocumentFile.fromTreeUri(context, treeUri)
        val folder = FolderEntity(
            uri = treeUri.toString(),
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

    fun scanFolder(treeUri: Uri): Flow<ScanProgress> = flow {
        scanMutex.withLock {
            val folder = folderDao.getAll().firstOrNull { it.uri == treeUri.toString() }
                ?: FolderEntity(treeUri.toString(), queryFolderName(treeUri) ?: "ROM folder")
            folderDao.upsert(folder)
            scanFolderInternal(treeUri, folder).collect { emit(it) }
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
            deviceStorageScanner.scan().collect { event ->
                when (event) {
                    is ScanEvent.Progress -> emit(
                        ScanProgress(
                            stage = ScanStage.SCANNING,
                            folderName = folder.displayName,
                            filesScanned = event.filesScanned,
                            romsFound = event.romsFound,
                            currentPath = event.currentPath,
                        ),
                    )

                    is ScanEvent.Failed -> emit(
                        ScanProgress(
                            stage = ScanStage.ERROR,
                            folderName = folder.displayName,
                            error = event.message,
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
                            ),
                        )
                        val count = persistScan(folder, event)
                        emit(
                            ScanProgress(
                                stage = ScanStage.COMPLETE,
                                folderName = folder.displayName,
                                filesScanned = event.roms.size,
                                romsFound = count,
                                currentPath = "Library updated",
                            ),
                        )
                    }
                }
            }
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
            folders.forEach { folder ->
                if (folder.sourceType == "device") {
                    scanDeviceFolder(folder).collect { emit(it) }
                } else {
                    scanFolderInternal(Uri.parse(folder.uri), folder).collect { emit(it) }
                }
            }
        }
    }.flowOn(Dispatchers.IO)

    private fun scanDeviceFolder(folder: FolderEntity): Flow<ScanProgress> = flow {
        deviceStorageScanner.scan().collect { event ->
            when (event) {
                is ScanEvent.Progress -> emit(
                    ScanProgress(
                        stage = ScanStage.SCANNING,
                        folderName = folder.displayName,
                        filesScanned = event.filesScanned,
                        romsFound = event.romsFound,
                        currentPath = event.currentPath,
                    ),
                )

                is ScanEvent.Failed -> emit(
                    ScanProgress(
                        stage = ScanStage.ERROR,
                        folderName = folder.displayName,
                        error = event.message,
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
                        ),
                    )
                    val count = persistScan(folder, event)
                    emit(
                        ScanProgress(
                            stage = ScanStage.COMPLETE,
                            folderName = folder.displayName,
                            filesScanned = event.roms.size,
                            romsFound = count,
                            currentPath = "Library updated",
                        ),
                    )
                }
            }
        }
    }

    private suspend fun persistScan(
        folder: FolderEntity,
        event: ScanEvent.Complete,
    ): Int {
        val existing = gameDao.getBySourceTree(folder.uri).associateBy { it.uri }
        val now = System.currentTimeMillis()
        val merged = event.roms.map { rom -> mergeRom(rom, existing[rom.uri], now) }
        database.withTransaction {
            gameDao.deleteBySourceTree(folder.uri)
            gameDao.upsertAll(merged)
        }
        return merged.size
    }

    private fun scanFolderInternal(
        treeUri: Uri,
        folder: FolderEntity,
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
                    ),
                )

                is ScanEvent.Failed -> emit(
                    ScanProgress(
                        stage = ScanStage.ERROR,
                        folderName = folder.displayName,
                        error = event.message,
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
                                ),
                            )
                        }
                        game
                    }
                    database.withTransaction {
                        gameDao.deleteBySourceTree(treeUri.toString())
                        gameDao.upsertAll(merged)
                    }
                    emit(
                        ScanProgress(
                            stage = ScanStage.COMPLETE,
                            folderName = folder.displayName,
                            filesScanned = event.roms.size,
                            romsFound = merged.size,
                            currentPath = "Library updated",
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
        val metadata = if (previous?.coverUrl != null) null else metadataScraper.scrape(rom)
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
            metadataUpdatedAt = previous?.metadataUpdatedAt ?: metadata?.let { now },
            addedAt = previous?.addedAt ?: now,
        )
    }

    private fun queryFolderName(treeUri: Uri): String? {
        val documentId = DocumentsContract.getTreeDocumentId(treeUri)
        return documentId.substringAfterLast(':').ifBlank { null }
    }
}
