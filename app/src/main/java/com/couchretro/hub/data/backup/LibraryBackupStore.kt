package com.couchretro.hub.data.backup

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Reads and writes [LibraryBackup] archives through SAF document URIs. */
class LibraryBackupStore(
    private val context: Context,
) {
    suspend fun export(uri: Uri, backup: LibraryBackup) = withContext(Dispatchers.IO) {
        val stream = context.contentResolver.openOutputStream(uri)
            ?: error("The selected file could not be opened.")
        stream.use { it.write(BackupCodec.encode(backup).toByteArray(Charsets.UTF_8)) }
    }

    /** Returns null when the file is not a CouchRetro library backup. */
    suspend fun import(uri: Uri): LibraryBackup? = withContext(Dispatchers.IO) {
        val text = context.contentResolver.openInputStream(uri)
            ?.use { it.readBytes().toString(Charsets.UTF_8) }
            ?: error("The selected file could not be read.")
        BackupCodec.decode(text)
    }
}
