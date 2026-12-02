package com.couchretro.hub.data.remote

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.MessageDigest
import java.time.LocalDate
import java.time.format.DateTimeParseException

/**
 * A release may enter the downloadable catalogue only after its redistribution
 * permission and the exact binary checksum have been reviewed.
 *
 * This model deliberately requires explicit permission evidence; a free price,
 * an emulator/core licence, or a metadata listing is not sufficient.
 */
data class VerifiedGameRelease(
    val id: String,
    val title: String,
    val platform: String,
    val developerName: String,
    val sourcePageUrl: String,
    /** ISO-8601 calendar date on which this exact release was reviewed. */
    val reviewedOn: String,
    /** Maintainer identity or review team responsible for the rights check. */
    val reviewedBy: String,
    val fileName: String,
    val downloadUrl: String,
    val sha256: String,
    val licenseName: String,
    val licenseEvidenceUrl: String,
    val redistributionAllowed: Boolean,
    val approvedDownloadHosts: Set<String>,
)

sealed interface GameDownloadEvent {
    data class Progress(val bytesDownloaded: Long, val totalBytes: Long?) : GameDownloadEvent
    data class Complete(val fileName: String, val sha256: String, val bytesDownloaded: Long) : GameDownloadEvent
    data class Failed(val reason: String) : GameDownloadEvent
}

/**
 * Pure release-metadata validation shared by the downloader and unit tests.
 */
internal object GameReleaseValidator {
    private val sha256Pattern = Regex("^[a-fA-F0-9]{64}$")
    private val safeFileNamePattern = Regex("^[A-Za-z0-9][A-Za-z0-9._ -]{0,119}$")

    fun validate(release: VerifiedGameRelease): String? {
        if (release.id.isBlank() || release.title.isBlank() || release.platform.isBlank() ||
            release.developerName.isBlank() || release.reviewedBy.isBlank() ||
            !isValidReviewDate(release.reviewedOn)
        ) {
            return "Release metadata is incomplete or the review date is invalid."
        }
        if (!release.redistributionAllowed || release.licenseName.isBlank()) {
            return "This release has no verified redistribution permission."
        }
        if (!isHttps(release.sourcePageUrl)) {
            return "A public HTTPS official source page is required."
        }
        if (!isHttps(release.licenseEvidenceUrl)) {
            return "A public HTTPS licence/evidence URL is required."
        }
        if (!sha256Pattern.matches(release.sha256)) {
            return "The release must provide a valid 64-character SHA-256 checksum."
        }
        if (!safeFileNamePattern.matches(release.fileName) || release.fileName.endsWith(".part", true)) {
            return "The release filename is not allowed."
        }
        if (release.approvedDownloadHosts.isEmpty()) {
            return "At least one reviewed download host is required."
        }
        val uri = runCatching { URI(release.downloadUrl) }.getOrNull()
            ?: return "The download URL is invalid."
        val host = uri.host
        if (!uri.scheme.equals("https", ignoreCase = true) || host.isNullOrBlank() ||
            uri.rawUserInfo != null || uri.rawFragment != null
        ) {
            return "Only valid HTTPS download URLs without embedded credentials or fragments are supported."
        }
        if (host.lowercase() !in release.approvedDownloadHosts.map { it.lowercase() }.toSet()) {
            return "The download host is not in the release's approved host list."
        }
        return null
    }

    private fun isHttps(value: String): Boolean =
        runCatching {
            val uri = URI(value)
            uri.isAbsolute && uri.scheme.equals("https", ignoreCase = true) &&
                !uri.host.isNullOrBlank() && uri.rawUserInfo == null
        }.getOrDefault(false)

    private fun isValidReviewDate(value: String): Boolean =
        try {
            LocalDate.parse(value).toString() == value
        } catch (_: DateTimeParseException) {
            false
        }
}

/**
 * Downloads only an explicitly approved release into a user-selected SAF folder.
 * The file is staged as .part and is renamed only after its SHA-256 matches.
 */
class VerifiedGameDownloader(private val context: Context) {

    fun download(
        release: VerifiedGameRelease,
        destinationTreeUri: Uri,
    ): Flow<GameDownloadEvent> = channelFlow {
        val validationError = validate(release)
        if (validationError != null) {
            send(GameDownloadEvent.Failed(validationError))
            return@channelFlow
        }

        withContext(Dispatchers.IO) {
            val destination = DocumentFile.fromTreeUri(context, destinationTreeUri)
            if (destination == null || !destination.isDirectory || !destination.canWrite()) {
                send(GameDownloadEvent.Failed("The selected destination folder is not writable."))
                return@withContext
            }
            if (destination.findFile(release.fileName) != null) {
                send(GameDownloadEvent.Failed("A file with this name already exists. Rename or remove it before downloading."))
                return@withContext
            }

            val partialName = "${release.fileName}.part"
            if (destination.findFile(partialName) != null) {
                send(GameDownloadEvent.Failed("A previous partial download exists. Remove it before retrying."))
                return@withContext
            }

            var partial: DocumentFile? = null
            var connection: HttpURLConnection? = null
            try {
                val response = openApprovedConnection(release)
                connection = response
                val status = response.responseCode
                if (status !in 200..299) {
                    throw IllegalStateException("Download server returned HTTP $status.")
                }

                val totalBytes = response.contentLengthLong.takeIf { it >= 0L }
                if (totalBytes != null && totalBytes > MAX_DOWNLOAD_BYTES) {
                    throw IllegalStateException("This release exceeds the 512 MB download limit.")
                }

                val stagedFile = destination.createFile("application/octet-stream", partialName)
                    ?: throw IllegalStateException("Could not create a temporary file in the selected folder.")
                partial = stagedFile

                val digest = MessageDigest.getInstance("SHA-256")
                var downloaded = 0L
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                context.contentResolver.openOutputStream(partial.uri, "w")?.use { output ->
                    response.inputStream.use { input ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            downloaded += count
                            if (downloaded > MAX_DOWNLOAD_BYTES) {
                                throw IllegalStateException("This release exceeds the 512 MB download limit.")
                            }
                            digest.update(buffer, 0, count)
                            output.write(buffer, 0, count)
                            send(GameDownloadEvent.Progress(downloaded, totalBytes))
                        }
                    }
                    output.flush()
                } ?: throw IllegalStateException("Could not write to the selected folder.")

                val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
                if (!actualHash.equals(release.sha256, ignoreCase = true)) {
                    throw IllegalStateException("SHA-256 verification failed. The downloaded file was discarded.")
                }

                if (!stagedFile.renameTo(release.fileName)) {
                    throw IllegalStateException("Checksum passed, but Android could not finalize the downloaded file.")
                }
                partial = null
                send(GameDownloadEvent.Complete(release.fileName, actualHash, downloaded))
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                send(GameDownloadEvent.Failed(error.message ?: "Download failed."))
            } finally {
                connection?.disconnect()
                partial?.delete()
            }
        }
    }

    private fun validate(release: VerifiedGameRelease): String? =
        GameReleaseValidator.validate(release)

    private fun openApprovedConnection(release: VerifiedGameRelease): HttpURLConnection {
        val approvedHosts = release.approvedDownloadHosts.map { it.lowercase() }.toSet()
        var current = URL(release.downloadUrl)
        repeat(MAX_REDIRECTS + 1) { redirectCount ->
            if (current.protocol != "https" || current.host.lowercase() !in approvedHosts) {
                throw IllegalStateException("The download redirected to an unapproved host.")
            }
            val connection = (current.openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = false
                requestMethod = "GET"
                setRequestProperty("User-Agent", "CouchRetro/0.1")
            }
            val status = connection.responseCode
            if (status in REDIRECT_CODES) {
                val location = connection.getHeaderField("Location")
                connection.disconnect()
                if (location.isNullOrBlank() || redirectCount == MAX_REDIRECTS) {
                    throw IllegalStateException("The download redirect chain is invalid or too long.")
                }
                current = URL(current, location)
            } else {
                return connection
            }
        }
        throw IllegalStateException("The download redirect chain is invalid.")
    }

    private fun isHttps(value: String): Boolean =
        runCatching { Uri.parse(value).let { it.scheme == "https" && !it.host.isNullOrBlank() } }
            .getOrDefault(false)

    private companion object {
        const val MAX_DOWNLOAD_BYTES = 512L * 1024L * 1024L
        const val CONNECT_TIMEOUT_MS = 15_000
        const val READ_TIMEOUT_MS = 30_000
        const val MAX_REDIRECTS = 5
        val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
        val SHA256 = Regex("^[a-fA-F0-9]{64}$")
        val SAFE_FILE_NAME = Regex("^[A-Za-z0-9][A-Za-z0-9._ -]{0,119}$")
    }
}
