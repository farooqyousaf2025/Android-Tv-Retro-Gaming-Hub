package com.couchretro.hub.data.covers

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale

/** Pure naming and limits for cover images copied into app-private storage. */
object CustomCoverFiles {
    const val DIRECTORY = "custom_covers"
    const val MAX_BYTES: Long = 8L * 1024 * 1024
    private const val HASH_LENGTH = 16
    private val NAME_PATTERN = Regex("^[0-9a-f]{$HASH_LENGTH}-\\d+\\.cover$")

    /**
     * A fresh name per update: the game URI decides the hash and [revision] keeps
     * replacements from reusing a path whose image may still be cached.
     */
    fun newName(gameUri: String, revision: Long): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(gameUri.toByteArray(Charsets.UTF_8))
        val hash = digest.take(HASH_LENGTH / 2)
            .joinToString("") { byte -> String.format(Locale.ROOT, "%02x", byte) }
        return "$hash-$revision.cover"
    }

    /** Only names produced by [newName] may be resolved to a file on disk. */
    fun isSafeName(name: String?): Boolean = name != null && NAME_PATTERN.matches(name)
}

/** A problem worth showing to the user word for word. */
class CustomCoverException(message: String) : Exception(message)

/**
 * Copies a user-picked image into private storage so the cover survives after the
 * temporary document grant expires. Nothing is written to shared storage and the
 * original file is never modified or deleted.
 */
class CustomCoverStore(private val context: Context) {
    private val directory: File
        get() = File(context.filesDir, CustomCoverFiles.DIRECTORY)

    fun fileFor(name: String?): File? =
        name?.takeIf(CustomCoverFiles::isSafeName)?.let { File(directory, it) }

    fun exists(name: String?): Boolean = fileFor(name)?.isFile == true

    fun delete(name: String?) {
        val file = fileFor(name) ?: return
        runCatching { if (file.exists()) file.delete() }
    }

    /**
     * Streams [source] into a temporary file, checks its size and that it decodes
     * as an image, then moves it into place. Returns the stored file name.
     */
    fun import(gameUri: String, source: Uri, revision: Long = System.currentTimeMillis()): String {
        val directory = directory
        if (!directory.exists() && !directory.mkdirs()) {
            throw CustomCoverException("CouchRetro could not prepare cover storage.")
        }
        val name = CustomCoverFiles.newName(gameUri, revision)
        val target = File(directory, name)
        val temp = File(directory, "$name.part")
        try {
            val input = context.contentResolver.openInputStream(source)
                ?: throw CustomCoverException("That image could not be opened.")
            input.use { stream ->
                temp.outputStream().use { output ->
                    copyWithLimit(stream, output)
                }
            }
            if (!isReadableImage(temp)) {
                throw CustomCoverException(
                    "That file is not a supported image. Choose a PNG, JPEG, or WebP picture.",
                )
            }
            if (target.exists()) target.delete()
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
            return name
        } catch (error: CustomCoverException) {
            temp.delete()
            throw error
        } catch (_: IOException) {
            temp.delete()
            throw CustomCoverException("That image could not be read.")
        } catch (_: SecurityException) {
            temp.delete()
            throw CustomCoverException("CouchRetro no longer has access to that image.")
        }
    }

    private fun copyWithLimit(input: java.io.InputStream, output: java.io.OutputStream) {
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > CustomCoverFiles.MAX_BYTES) {
                throw CustomCoverException("That image is too large. Choose one under 8 MB.")
            }
            output.write(buffer, 0, read)
        }
        if (total == 0L) throw CustomCoverException("That file is empty.")
    }

    private fun isReadableImage(file: File): Boolean {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, options)
        return options.outWidth > 0 && options.outHeight > 0
    }
}
