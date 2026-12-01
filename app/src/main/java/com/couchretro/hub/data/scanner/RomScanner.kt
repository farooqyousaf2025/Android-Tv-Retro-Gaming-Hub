package com.couchretro.hub.data.scanner

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.couchretro.hub.data.local.Console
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

sealed interface ScanEvent {
    data class Progress(
        val filesScanned: Int,
        val romsFound: Int,
        val currentPath: String,
    ) : ScanEvent

    data class Complete(
        val roms: List<ScannedRom>,
        val skippedFiles: Int,
    ) : ScanEvent

    data class Failed(val message: String) : ScanEvent
}

class RomScanner(
    private val context: Context,
) {
    fun scan(treeUri: Uri): Flow<ScanEvent> = flow {
        val root = DocumentFile.fromTreeUri(context, treeUri)
        if (root == null || !root.canRead()) {
            emit(ScanEvent.Failed("This folder cannot be read. Please add it again."))
            return@flow
        }

        val roms = mutableListOf<ScannedRom>()
        var filesScanned = 0
        var skippedFiles = 0

        suspend fun visit(
            directory: DocumentFile,
            parentPath: String,
        ) {
            currentCoroutineContext().ensureActive()
            val files = directory.listFiles()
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
            .onSuccess { emit(ScanEvent.Complete(roms.toList(), skippedFiles)) }
            .onFailure { throwable ->
                if (throwable is kotlinx.coroutines.CancellationException) throw throwable
                emit(ScanEvent.Failed(throwable.message ?: "Folder scan failed."))
            }
    }.flowOn(Dispatchers.IO)
}
