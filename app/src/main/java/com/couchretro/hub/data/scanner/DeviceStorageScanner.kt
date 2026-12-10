package com.couchretro.hub.data.scanner

import android.content.Context
import android.os.Environment
import androidx.core.content.FileProvider
import com.couchretro.hub.data.local.Console
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.File
import java.io.FileInputStream

class DeviceStorageScanner(
    private val context: Context,
) {
    fun scan(): Flow<ScanEvent> = flow {
        val roots = discoverRoots()
        if (roots.isEmpty()) {
            emit(ScanEvent.Failed("No readable ROM folders were found on this device."))
            return@flow
        }

        val roms = mutableListOf<ScannedRom>()
        val visited = mutableSetOf<String>()
        val warnings = mutableListOf<ScanWarning>()
        var totalWarnings = 0
        var filesScanned = 0
        var skippedFiles = 0
        var partial = false

        fun warn(path: String, message: String) {
            totalWarnings++
            if (warnings.size < MAX_WARNINGS) warnings += ScanWarning(path, message)
        }

        suspend fun visit(file: File, depth: Int) {
            currentCoroutineContext().ensureActive()
            if (depth > MAX_DEPTH) return
            if (!visited.add(file.absolutePath)) return
            val name = file.name
            if (name.startsWith(".") || name == "Android") return

            if (file.isDirectory) {
                val children = try {
                    file.listFiles()
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    null
                }
                if (children == null) {
                    partial = true
                    warn(displayPath(file), "Could not list this folder.")
                    return
                }
                children.forEach { child -> visit(child, depth + 1) }
                return
            }
            if (!file.isFile) return

            filesScanned++
            emit(
                ScanEvent.Progress(
                    filesScanned = filesScanned,
                    romsFound = roms.size,
                    currentPath = displayPath(file),
                ),
            )

            if (!Console.isRom(name)) {
                skippedFiles++
                return
            }
            val relativePath = file.absolutePath.substringAfter("/storage/", file.absolutePath)
            val console = Console.detect(name, relativePath)
            if (console == null) {
                skippedFiles++
                return
            }
            val parsedName = RomNameParser.parse(name)
            val crc32 = runCatching {
                Crc32.calculate(FileInputStream(file))
            }.getOrNull()
            if (crc32 == null) {
                warn(relativePath, "Could not read this file for checksum verification.")
            }

            roms += ScannedRom(
                uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.files",
                    file,
                ).toString(),
                sourceTreeUri = DEVICE_SOURCE_URI,
                relativePath = relativePath,
                fileName = name,
                displayName = parsedName.displayName,
                platform = console,
                fileSize = file.length(),
                lastModified = file.lastModified(),
                crc32 = crc32,
            )
        }

        runCatching {
            roots.forEach { root ->
                visit(root, 0)
            }
        }.onSuccess {
            emit(
                ScanEvent.Complete(
                    roms = roms.toList(),
                    skippedFiles = skippedFiles,
                    warnings = warnings.toList(),
                    totalWarnings = totalWarnings,
                    partial = partial,
                ),
            )
        }.onFailure { throwable ->
            if (throwable is CancellationException) throw throwable
            emit(ScanEvent.Failed(throwable.message ?: "Device storage scan failed."))
        }
    }.flowOn(Dispatchers.IO)

    private fun displayPath(file: File): String =
        file.absolutePath.substringAfter("/storage/emulated/0/", file.absolutePath)

    private fun discoverRoots(): List<File> {
        val result = linkedSetOf<File>()
        val external = Environment.getExternalStorageDirectory()
        COMMON_FOLDERS.forEach { folder ->
            val candidate = File(external, folder)
            if (candidate.isDirectory && candidate.canRead()) result += candidate
        }

        File("/storage").listFiles()
            ?.filter { volume ->
                volume.isDirectory &&
                    volume.canRead() &&
                    volume.name !in setOf("emulated", "self")
            }
            ?.forEach { volume ->
                COMMON_FOLDERS.forEach { folder ->
                    val candidate = File(volume, folder)
                    if (candidate.isDirectory && candidate.canRead()) result += candidate
                }
            }

        return result.toList()
    }

    companion object {
        const val DEVICE_SOURCE_URI = "device://storage"
        private const val MAX_DEPTH = 9
        private const val MAX_WARNINGS = 25
        val COMMON_FOLDERS = listOf(
            "Download",
            "Downloads",
            "Roms",
            "ROMs",
            "roms",
            "Games",
            "games",
        )
    }
}
