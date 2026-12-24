package com.couchretro.hub.data.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import androidx.room.withTransaction
import com.couchretro.hub.data.backup.BackupApplyResult
import com.couchretro.hub.data.backup.BackupCollection
import com.couchretro.hub.data.backup.BackupCollectionGame
import com.couchretro.hub.data.backup.BackupFolder
import com.couchretro.hub.data.backup.BackupGame
import com.couchretro.hub.data.backup.LibraryBackup
import com.couchretro.hub.data.covers.CustomCoverStore
import com.couchretro.hub.data.library.CollectionOrdering
import com.couchretro.hub.data.library.CollectionRules
import com.couchretro.hub.data.metadata.GameMetadataOverrides
import com.couchretro.hub.data.metadata.effectiveTitle
import com.couchretro.hub.data.local.CollectionEntity
import com.couchretro.hub.data.local.CollectionGameEntity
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
import java.util.Locale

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
    private val customCoverStore: CustomCoverStore = CustomCoverStore(context),
) {
    private val gameDao: GameDao = database.gameDao()
    private val folderDao = database.folderDao()
    private val collectionDao = database.collectionDao()
    private val scanMutex = Mutex()

    fun observeGames(): Flow<List<GameEntity>> = gameDao.observeAll()

    fun observeFolders(): Flow<List<FolderEntity>> = folderDao.observeAll()

    fun observeCollections(): Flow<List<CollectionEntity>> = collectionDao.observeAll()

    fun observeCollectionGames(): Flow<List<CollectionGameEntity>> = collectionDao.observeMemberships()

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
                gameDao.getBySourceTree(stale.uri).forEach { game ->
                    customCoverStore.delete(game.customCoverFile)
                    collectionDao.deleteMembershipsForGame(game.uri)
                }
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
            deleteFolderContents(treeUri.toString())
            return@withContext
        }

        val persisted = context.contentResolver.persistedUriPermissions
        if (persisted.any { it.uri == treeUri }) {
            context.contentResolver.releasePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        deleteFolderContents(treeUri.toString())
    }

    private suspend fun deleteFolderContents(treeUri: String) {
        gameDao.getBySourceTree(treeUri).forEach { game ->
            customCoverStore.delete(game.customCoverFile)
            collectionDao.deleteMembershipsForGame(game.uri)
        }
        gameDao.deleteBySourceTree(treeUri)
        folderDao.delete(treeUri)
    }

    suspend fun toggleFavorite(uri: String, favorite: Boolean) {
        gameDao.updateFavorite(uri, favorite)
    }

    /** Hides a file from shelves, search, and normal library filters. */
    suspend fun setGameHidden(uri: String, hidden: Boolean) {
        gameDao.updateHidden(uri, hidden)
    }

    /**
     * Saves manual title, description, and year overrides. Null fields clear that
     * override so the scanned or scraped value shows again. Returns false when the
     * game is no longer in the library.
     */
    suspend fun updateGameMetadata(uri: String, edits: GameMetadataOverrides.Edits): Boolean =
        withContext(Dispatchers.IO) {
            gameDao.updateMetadataOverrides(
                uri = uri,
                title = GameMetadataOverrides.normalizeTitle(edits.title),
                description = GameMetadataOverrides.normalizeDescription(edits.description),
                releaseYear = edits.releaseYear?.takeIf(GameMetadataOverrides::isValidYear),
            ) > 0
        }

    /**
     * Copies a picked image into private storage and makes it the game's cover.
     * Throws [com.couchretro.hub.data.covers.CustomCoverException] with a readable
     * reason when the image cannot be used. The previous custom cover is deleted
     * only after the database points at the new file.
     */
    suspend fun setCustomCover(uri: String, imageUri: Uri): Boolean = withContext(Dispatchers.IO) {
        val game = gameDao.findByUri(uri) ?: return@withContext false
        val newFile = customCoverStore.import(uri, imageUri)
        val updated = try {
            gameDao.updateCustomCover(uri, newFile) > 0
        } catch (error: Exception) {
            customCoverStore.delete(newFile)
            throw error
        }
        if (!updated) {
            customCoverStore.delete(newFile)
            return@withContext false
        }
        if (game.customCoverFile != null && game.customCoverFile != newFile) {
            customCoverStore.delete(game.customCoverFile)
        }
        true
    }

    /** Removes the custom cover image and falls back to scraped artwork. */
    suspend fun clearCustomCover(uri: String): Boolean = withContext(Dispatchers.IO) {
        val game = gameDao.findByUri(uri) ?: return@withContext false
        val updated = gameDao.updateCustomCover(uri, null) > 0
        if (updated) customCoverStore.delete(game.customCoverFile)
        updated
    }

    /** Clears every manual override for one game, including its custom cover. */
    suspend fun resetGameMetadata(uri: String): Boolean = withContext(Dispatchers.IO) {
        val game = gameDao.findByUri(uri) ?: return@withContext false
        val updated = gameDao.resetMetadataOverrides(uri) > 0
        if (updated) customCoverStore.delete(game.customCoverFile)
        updated
    }

    /**
     * Creates a collection after checking the name against existing ones. Returns
     * the new row id, or null when the name is invalid or already taken.
     */
    suspend fun createCollection(rawName: String): Long? = withContext(Dispatchers.IO) {
        val existing = collectionDao.getAll()
        val name = when (
            val validation = CollectionRules.validateName(rawName, existing.map { it.name })
        ) {
            is CollectionRules.NameResult.Valid -> validation.name
            else -> return@withContext null
        }
        if (collectionDao.findByName(name) != null) return@withContext null
        collectionDao.insert(
            CollectionEntity(
                name = name,
                sortOrder = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1,
                createdAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun renameCollection(id: Long, rawName: String): Boolean = withContext(Dispatchers.IO) {
        val collection = collectionDao.findById(id) ?: return@withContext false
        val names = collectionDao.getAll().map { it.name }
        val name = when (
            val validation = CollectionRules.validateName(rawName, names, collection.name)
        ) {
            is CollectionRules.NameResult.Valid -> validation.name
            else -> return@withContext false
        }
        collectionDao.update(collection.copy(name = name))
        true
    }

    suspend fun setCollectionPinned(id: Long, pinned: Boolean): Boolean = withContext(Dispatchers.IO) {
        val collection = collectionDao.findById(id) ?: return@withContext false
        collectionDao.update(collection.copy(pinned = pinned))
        true
    }

    suspend fun deleteCollection(id: Long): Boolean = withContext(Dispatchers.IO) {
        if (collectionDao.findById(id) == null) return@withContext false
        database.withTransaction {
            collectionDao.deleteMembershipsForCollection(id)
            collectionDao.deleteById(id)
        }
        normalizeCollectionOrder()
        true
    }

    /** Moves a collection one slot earlier or later and rewrites the order. */
    suspend fun moveCollection(id: Long, delta: Int): Boolean = withContext(Dispatchers.IO) {
        val ordered = collectionDao.getAll()
        val index = ordered.indexOfFirst { it.id == id }
        if (index < 0) return@withContext false
        val moved = CollectionOrdering.move(ordered, index, delta)
        if (moved == ordered) return@withContext false
        database.withTransaction {
            moved.forEachIndexed { order, collection ->
                collectionDao.update(collection.copy(sortOrder = order))
            }
        }
        true
    }

    /** Adds a game to a collection if both exist; adding twice is harmless. */
    suspend fun addGameToCollection(collectionId: Long, gameUri: String): Boolean =
        withContext(Dispatchers.IO) {
            collectionDao.findById(collectionId) ?: return@withContext false
            if (gameDao.findByUri(gameUri) == null) return@withContext false
            val members = collectionDao.getMembers(collectionId)
            if (members.any { it.gameUri == gameUri }) return@withContext true
            val position = (members.maxOfOrNull { it.position } ?: -1) + 1
            collectionDao.insertMembership(
                CollectionGameEntity(
                    collectionId = collectionId,
                    gameUri = gameUri,
                    position = position,
                    addedAt = System.currentTimeMillis(),
                ),
            ) > 0
        }

    suspend fun removeGameFromCollection(collectionId: Long, gameUri: String): Boolean =
        withContext(Dispatchers.IO) {
            collectionDao.deleteMembership(collectionId, gameUri) > 0
        }

    /** Moves a game one slot earlier or later inside its collection. */
    suspend fun moveGameInCollection(collectionId: Long, gameUri: String, delta: Int): Boolean =
        withContext(Dispatchers.IO) {
            val members = collectionDao.getMembers(collectionId)
            val index = members.indexOfFirst { it.gameUri == gameUri }
            if (index < 0) return@withContext false
            val moved = CollectionOrdering.move(members, index, delta)
            if (moved == members) return@withContext false
            database.withTransaction {
                moved.forEachIndexed { position, member ->
                    collectionDao.updateMembershipPosition(
                        collectionId = collectionId,
                        gameUri = member.gameUri,
                        position = position,
                    )
                }
            }
            true
        }

    private suspend fun normalizeCollectionOrder() {
        val ordered = collectionDao.getAll()
        database.withTransaction {
            ordered.forEachIndexed { order, collection ->
                if (collection.sortOrder != order) {
                    collectionDao.update(collection.copy(sortOrder = order))
                }
            }
        }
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
                    currentName = game.effectiveTitle,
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
                    currentName = game.effectiveTitle,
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
                    customTitle = game.customTitle,
                    customDescription = game.customDescription,
                    customReleaseYear = game.customReleaseYear,
                    customCoverFile = game.customCoverFile,
                )
            },
            collections = collectionDao.getAll().map { collection ->
                BackupCollection(
                    id = collection.id,
                    name = collection.name,
                    pinned = collection.pinned,
                    sortOrder = collection.sortOrder,
                    createdAt = collection.createdAt,
                )
            },
            collectionGames = collectionDao.getAllMemberships().map { member ->
                BackupCollectionGame(
                    collectionId = member.collectionId,
                    gameUri = member.gameUri,
                    position = member.position,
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
            // Manual overrides first appear in version 3 archives. The backup wins
            // when it carries them; a custom cover is kept only if its image is
            // already present on this device, since the text file cannot hold it.
            val hasOverrides = backup.version >= 3
            val restoredCustomTitle = if (hasOverrides) saved.customTitle else existing.customTitle
            val restoredCustomDescription =
                if (hasOverrides) saved.customDescription else existing.customDescription
            val restoredCustomYear =
                if (hasOverrides) saved.customReleaseYear else existing.customReleaseYear
            val restoredCustomCover = if (hasOverrides) {
                saved.customCoverFile?.takeIf(customCoverStore::exists)
            } else {
                existing.customCoverFile
            }
            val hasMetadata = restoredCover != null || restoredDescription != null ||
                restoredYear != null || restoredSource != null ||
                restoredCustomTitle != null || restoredCustomDescription != null ||
                restoredCustomYear != null || restoredCustomCover != null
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
                        customTitle = restoredCustomTitle,
                        customDescription = restoredCustomDescription,
                        customReleaseYear = restoredCustomYear,
                        customCoverFile = restoredCustomCover,
                    ),
                ),
            )
            if (existing.customCoverFile != null && existing.customCoverFile != restoredCustomCover) {
                customCoverStore.delete(existing.customCoverFile)
            }
        }

        var restoredCollections = 0
        var restoredCollectionGames = 0
        var missingCollectionGames = 0
        if (backup.version >= 4) {
            val localByName = collectionDao.getAll()
                .associateBy { it.name.lowercase(Locale.ROOT) }
                .toMutableMap()
            val backupIdToLocalId = mutableMapOf<Long, Long>()
            val backupMembersByCollection = backup.collectionGames.groupBy { it.collectionId }
            backup.collections.forEach { saved ->
                val key = saved.name.lowercase(Locale.ROOT)
                val existing = localByName[key]
                val localId = if (existing != null) {
                    collectionDao.update(
                        existing.copy(
                            pinned = saved.pinned,
                            sortOrder = saved.sortOrder,
                            createdAt = saved.createdAt.takeIf { it > 0 } ?: existing.createdAt,
                        ),
                    )
                    existing.id
                } else {
                    val newId = collectionDao.insert(
                        CollectionEntity(
                            name = saved.name,
                            pinned = saved.pinned,
                            sortOrder = saved.sortOrder,
                            createdAt = saved.createdAt.takeIf { it > 0 } ?: now,
                        ),
                    )
                    val created = collectionDao.findById(newId)
                    if (created != null) localByName[key] = created
                    newId
                }
                backupIdToLocalId[saved.id] = localId
                restoredCollections += 1
            }
            backupIdToLocalId.forEach { (backupId, localId) ->
                // Restore the collection's order and membership from the backup,
                // keeping only games that are actually present on this device.
                collectionDao.deleteMembershipsForCollection(localId)
                val members = backupMembersByCollection[backupId].orEmpty()
                    .sortedWith(
                        compareBy<BackupCollectionGame> { it.position }
                            .thenBy { it.gameUri },
                    )
                var position = 0
                members.forEach { member ->
                    if (gameDao.findByUri(member.gameUri) == null) {
                        missingCollectionGames += 1
                        return@forEach
                    }
                    collectionDao.insertMembership(
                        CollectionGameEntity(
                            collectionId = localId,
                            gameUri = member.gameUri,
                            position = position,
                            addedAt = now,
                        ),
                    )
                    position += 1
                    restoredCollectionGames += 1
                }
            }
            normalizeCollectionOrder()
        }
        BackupApplyResult(
            matchedGames = matched,
            missingGames = missing,
            restoredFolders = restoredFolders,
            restoredCollections = restoredCollections,
            restoredCollectionGames = restoredCollectionGames,
            missingCollectionGames = missingCollectionGames,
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
                plan.missingUris.forEach { uri ->
                    collectionDao.deleteMembershipsForGame(uri)
                    gameDao.deleteByUri(uri)
                }
            }
            gameDao.upsertAll(merged)
        }
        if (plan.deleteMissing) {
            val missing = plan.missingUris.toSet()
            previous.filter { it.uri in missing }
                .forEach { game -> customCoverStore.delete(game.customCoverFile) }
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
                            plan.missingUris.forEach { uri ->
                                collectionDao.deleteMembershipsForGame(uri)
                                gameDao.deleteByUri(uri)
                            }
                        }
                        gameDao.upsertAll(merged)
                    }
                    if (plan.deleteMissing) {
                        plan.missingUris.forEach { uri ->
                            customCoverStore.delete(existing[uri]?.customCoverFile)
                        }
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
            // Manual overrides belong to the user, not the scan, so they survive rescans.
            customTitle = previous?.customTitle,
            customDescription = previous?.customDescription,
            customReleaseYear = previous?.customReleaseYear,
            customCoverFile = previous?.customCoverFile,
        )
    }

    private fun queryFolderName(treeUri: Uri): String? = runCatching {
        val documentId = DocumentsContract.getTreeDocumentId(treeUri)
        documentId.substringAfterLast(':').ifBlank { null }
    }.getOrNull()
}
