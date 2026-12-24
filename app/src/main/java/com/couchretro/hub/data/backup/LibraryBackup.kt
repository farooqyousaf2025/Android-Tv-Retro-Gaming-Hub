package com.couchretro.hub.data.backup

import com.couchretro.hub.data.covers.CustomCoverFiles
import com.couchretro.hub.data.library.CollectionRules
import com.couchretro.hub.data.metadata.GameMetadataOverrides
import java.util.Locale

/**
 * Portable library metadata. ROM contents, BIOS files, firmware and save data
 * are intentionally excluded: only what CouchRetro itself knows is exported.
 */
data class BackupFolder(
    val uri: String,
    val displayName: String,
    val sourceType: String = "tree",
    val addedAt: Long = 0L,
)

data class BackupGame(
    val uri: String,
    val fileName: String,
    val displayName: String,
    val platform: String,
    val favorite: Boolean = false,
    val playTimeMillis: Long = 0L,
    val lastPlayedAt: Long? = null,
    val releaseYear: Int? = null,
    val metadataSource: String? = null,
    val coverUrl: String? = null,
    val description: String? = null,
    val hidden: Boolean = false,
    /** Manual overrides; null means the scanned or scraped value is used. */
    val customTitle: String? = null,
    val customDescription: String? = null,
    val customReleaseYear: Int? = null,
    /**
     * Name of a cover image in the app's private storage. The image itself is not
     * in the text backup, so an import only keeps this when the file already exists.
     */
    val customCoverFile: String? = null,
)

/** A user-made collection. [id] only links records inside one backup file. */
data class BackupCollection(
    val id: Long,
    val name: String,
    val pinned: Boolean = false,
    val sortOrder: Int = 0,
    val createdAt: Long = 0L,
)

/** One game's ordered membership in a [BackupCollection]. */
data class BackupCollectionGame(
    val collectionId: Long,
    val gameUri: String,
    val position: Int = 0,
)

data class LibraryBackup(
    val version: Int = BackupCodec.VERSION,
    val exportedAt: Long = 0L,
    val folders: List<BackupFolder> = emptyList(),
    val games: List<BackupGame> = emptyList(),
    val collections: List<BackupCollection> = emptyList(),
    val collectionGames: List<BackupCollectionGame> = emptyList(),
)

/** What an import changed, so the UI can report an honest result. */
data class BackupApplyResult(
    val matchedGames: Int = 0,
    val missingGames: Int = 0,
    val restoredFolders: Int = 0,
    val restoredCollections: Int = 0,
    val restoredCollectionGames: Int = 0,
    val missingCollectionGames: Int = 0,
)

/**
 * Versioned, line-based archive format.
 *
 * A leading header identifies the file, then one record per line. Fields are
 * separated by `|` and escaped so titles and descriptions survive round trips.
 * Unknown record types are skipped, which keeps older app versions readable
 * when a newer backup introduces new records.
 */
object BackupCodec {
    const val VERSION = 4
    private const val HEADER = "couchretro-library-backup"
    private const val SEPARATOR = '|'
    private const val FIELD_SEPARATOR = "|"

    fun encode(backup: LibraryBackup): String = buildString {
        appendLine(HEADER)
        appendLine("version${FIELD_SEPARATOR}${backup.version}")
        appendLine("exportedAt${FIELD_SEPARATOR}${backup.exportedAt}")
        backup.folders.forEach { folder ->
            appendLine(
                listOf(
                    "folder",
                    escape(folder.uri),
                    escape(folder.displayName),
                    escape(folder.sourceType),
                    folder.addedAt.toString(),
                ).joinToString(FIELD_SEPARATOR),
            )
        }
        backup.games.forEach { game ->
            appendLine(
                listOf(
                    "game",
                    escape(game.uri),
                    escape(game.fileName),
                    escape(game.displayName),
                    escape(game.platform),
                    if (game.favorite) "1" else "0",
                    game.playTimeMillis.toString(),
                    game.lastPlayedAt?.toString().orEmpty(),
                    game.releaseYear?.toString().orEmpty(),
                    escape(game.metadataSource.orEmpty()),
                    escape(game.coverUrl.orEmpty()),
                    escape(game.description.orEmpty()),
                    if (game.hidden) "1" else "0",
                    escape(game.customTitle.orEmpty()),
                    escape(game.customDescription.orEmpty()),
                    game.customReleaseYear?.toString().orEmpty(),
                    escape(game.customCoverFile.orEmpty()),
                ).joinToString(FIELD_SEPARATOR),
            )
        }
        backup.collections.forEach { collection ->
            appendLine(
                listOf(
                    "collection",
                    collection.id.toString(),
                    escape(collection.name),
                    if (collection.pinned) "1" else "0",
                    collection.sortOrder.toString(),
                    collection.createdAt.toString(),
                ).joinToString(FIELD_SEPARATOR),
            )
        }
        backup.collectionGames.forEach { member ->
            appendLine(
                listOf(
                    "collectionGame",
                    member.collectionId.toString(),
                    escape(member.gameUri),
                    member.position.toString(),
                ).joinToString(FIELD_SEPARATOR),
            )
        }
    }

    fun decode(text: String): LibraryBackup? {
        val lines = text.lineSequence().filter { it.isNotBlank() }.toList()
        if (lines.firstOrNull()?.trim() != HEADER) return null
        val fields = lines.map { it.split(SEPARATOR) }
        val version = fields.firstOrNull { it.size >= 2 && it[0] == "version" }
            ?.getOrNull(1)?.toIntOrNull()
            ?: return null
        if (version > VERSION) return null
        val exportedAt = fields.firstOrNull { it.size >= 2 && it[0] == "exportedAt" }
            ?.getOrNull(1)?.toLongOrNull()
            ?: 0L
        val folders = fields.mapNotNull { parts ->
            if (parts.size < 5 || parts[0] != "folder") return@mapNotNull null
            BackupFolder(
                uri = unescape(parts[1]),
                displayName = unescape(parts[2]),
                sourceType = unescape(parts[3]).ifBlank { "tree" },
                addedAt = parts[4].toLongOrNull() ?: 0L,
            )
        }
        val games = fields.mapNotNull { parts ->
            if (parts.size < 12 || parts[0] != "game") return@mapNotNull null
            BackupGame(
                uri = unescape(parts[1]),
                fileName = unescape(parts[2]),
                displayName = unescape(parts[3]),
                platform = unescape(parts[4]),
                favorite = parts[5] == "1",
                playTimeMillis = parts[6].toLongOrNull() ?: 0L,
                lastPlayedAt = parts[7].toLongOrNull(),
                releaseYear = parts[8].toIntOrNull(),
                metadataSource = unescape(parts[9]).ifBlank { null },
                coverUrl = unescape(parts[10]).ifBlank { null },
                description = unescape(parts[11]).ifBlank { null },
                // Version 1 archives end here; a missing field means visible.
                hidden = parts.getOrNull(12) == "1",
                // Version 2 archives end here; missing overrides mean "use scanned info".
                customTitle = unescape(parts.getOrNull(13).orEmpty()).ifBlank { null },
                customDescription = unescape(parts.getOrNull(14).orEmpty()).ifBlank { null },
                customReleaseYear = parts.getOrNull(15)?.toIntOrNull()
                    ?.takeIf(GameMetadataOverrides::isValidYear),
                customCoverFile = unescape(parts.getOrNull(16).orEmpty())
                    .takeIf(CustomCoverFiles::isSafeName),
            )
        }
        val collections = fields.mapNotNull { parts ->
            if (parts.size < 6 || parts[0] != "collection") return@mapNotNull null
            val id = parts[1].toLongOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
            val name = when (
                val validated = CollectionRules.validateName(unescape(parts[2]), emptyList())
            ) {
                is CollectionRules.NameResult.Valid -> validated.name
                else -> return@mapNotNull null
            }
            BackupCollection(
                id = id,
                name = name,
                pinned = parts[3] == "1",
                sortOrder = parts[4].toIntOrNull() ?: 0,
                createdAt = parts[5].toLongOrNull() ?: 0L,
            )
        }
            .distinctBy { it.id }
            .distinctBy { it.name.lowercase(Locale.ROOT) }
        val collectionIds = collections.map { it.id }.toSet()
        val collectionGames = fields.mapNotNull { parts ->
            if (parts.size < 4 || parts[0] != "collectionGame") return@mapNotNull null
            val collectionId = parts[1].toLongOrNull()
                ?.takeIf { it in collectionIds }
                ?: return@mapNotNull null
            val gameUri = unescape(parts[2]).takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            BackupCollectionGame(
                collectionId = collectionId,
                gameUri = gameUri,
                position = (parts[3].toIntOrNull() ?: 0).coerceAtLeast(0),
            )
        }.distinctBy { it.collectionId to it.gameUri }
        return LibraryBackup(
            version = version,
            exportedAt = exportedAt,
            folders = folders,
            games = games,
            collections = collections,
            collectionGames = collectionGames,
        )
    }

    private const val HEADER_SEPARATOR = "="

    private fun escape(value: String): String = buildString {
        value.forEach { char ->
            when (char) {
                '\\' -> append("\\\\")
                '|' -> append("\\p")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                else -> append(char)
            }
        }
    }

    private fun unescape(value: String): String = buildString {
        var index = 0
        while (index < value.length) {
            val char = value[index]
            if (char == '\\' && index + 1 < value.length) {
                when (val next = value[index + 1]) {
                    '\\' -> append('\\')
                    'p' -> append('|')
                    'n' -> append('\n')
                    'r' -> append('\r')
                    else -> append(next)
                }
                index += 2
            } else {
                append(char)
                index += 1
            }
        }
    }
}
