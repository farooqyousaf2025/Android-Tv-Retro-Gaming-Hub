package com.couchretro.hub.data.scanner

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.couchretro.hub.data.local.Console
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

data class ScannedRom(
    val uri: String,
    val sourceTreeUri: String,
    val relativePath: String,
    val fileName: String,
    val displayName: String,
    val platform: Console,
    val fileSize: Long,
    val lastModified: Long,
    val crc32: String?,
)

/** A non-fatal problem found while scanning, kept for user-facing reporting. */
data class ScanWarning(
    val path: String,
    val message: String,
)

sealed interface ScanEvent {
    data class Progress(
        val filesScanned: Int,
        val romsFound: Int,
        val currentPath: String,
    ) : ScanEvent

    data class Complete(
        val roms: List<ScannedRom>,
        val skippedFiles: Int,
        val warnings: List<ScanWarning> = emptyList(),
        val totalWarnings: Int = warnings.size,
        /**
         * True when part of the folder could not be inspected. Callers must not
         * reconcile missing files in that case, otherwise still-present games
         * would be dropped from the library.
         */
        val partial: Boolean = false,
    ) : ScanEvent

    data class Failed(
        val message: String,
        val accessLost: Boolean = false,
    ) : ScanEvent
}

class RomScanner(
    private val context: Context,
) {
    fun scan(treeUri: Uri): Flow<ScanEvent> = flow {
        val root = runCatching { DocumentFile.fromTreeUri(context, treeUri) }.getOrNull()
        if (root == null || !root.canRead()) {
            emit(
                ScanEvent.Failed(
                    message = "This folder can no longer be read. Restore access to it, or remove and add it again.",
                    accessLost = true,
                ),
            )
            return@flow
        }

        val roms = mutableListOf<ScannedRom>()
        val warnings = mutableListOf<ScanWarning>()
        var totalWarnings = 0
        var filesScanned = 0
        var skippedFiles = 0
        var partial = false

        fun warn(path: String, message: String) {
            totalWarnings++
            if (warnings.size < MAX_WARNINGS) warnings += ScanWarning(path, message)
        }

        suspend fun visit(
            directory: DocumentFile,
            parentPath: String,
        ) {
            currentCoroutineContext().ensureActive()
            val files = try {
                directory.listFiles()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                partial = true
                warn(
                    parentPath.ifBlank { directory.name ?: "Folder" },
                    "Could not list this folder: ${error.message ?: "access denied"}",
                )
                return
            }

            for (file in files) {
                currentCoroutineContext().ensureActive()
                val name = file.name ?: continue
                if (name.startsWith(".") || name == "lost.dir") continue

                val relativePath = if (parentPath.isBlank()) name else "$parentPath/$name"
                if (file.isDirectory) {
                    visit(file, relativePath)
                    continue
                }

                if (!file.isFile) continue
                filesScanned++
                emit(ScanEvent.Progress(filesScanned, roms.size, relativePath))

                if (!Console.isRom(name)) {
                    skippedFiles++
                    continue
                }

                val console = Console.detect(name, relativePath)
                if (console == null) {
                    skippedFiles++
                    continue
                }
                val parsedName = RomNameParser.parse(name)
                val uri = file.uri
                val crc32 = runCatching {
                    context.contentResolver.openInputStream(uri)?.use { Crc32.calculate(it) }
                }.getOrNull()
                if (crc32 == null) {
                    warn(relativePath, "Could not read this file for checksum verification.")
                }

                roms += ScannedRom(
                    uri = uri.toString(),
                    sourceTreeUri = treeUri.toString(),
                    relativePath = relativePath,
                    fileName = name,
                    displayName = parsedName.displayName,
                    platform = console,
                    fileSize = file.length(),
                    lastModified = file.lastModified(),
                    crc32 = crc32,
                )
            }
        }

        runCatching { visit(root, "") }
            .onSuccess {
                emit(
                    ScanEvent.Complete(
                        roms = roms.toList(),
                        skippedFiles = skippedFiles,
                        warnings = warnings.toList(),
                        totalWarnings = totalWarnings,
                        partial = partial,
                    ),
                )
            }
            .onFailure { throwable ->
                if (throwable is CancellationException) throw throwable
                emit(ScanEvent.Failed(throwable.message ?: "Folder scan failed."))
            }
    }.flowOn(Dispatchers.IO)

    private companion object {
        const val MAX_WARNINGS = 25
    }
}
