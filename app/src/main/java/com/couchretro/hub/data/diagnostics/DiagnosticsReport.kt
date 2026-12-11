package com.couchretro.hub.data.diagnostics

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class DiagnosticsEnvironment(
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val androidRelease: String,
    val sdkInt: Int,
    val deviceLabel: String,
)

data class FolderDiagnostic(
    val sourceType: String,
    val hasAccess: Boolean,
)

/** A scan problem kept in memory for the diagnostics screen and export. */
data class ScanIssue(
    val message: String,
    val occurredAt: Long = System.currentTimeMillis(),
)

data class DiagnosticsSnapshot(
    val gameCount: Int,
    val folders: List<FolderDiagnostic>,
    val emulators: List<String>,
    val scanIssues: List<ScanIssue>,
)

/**
 * Builds a plain-text diagnostics report.
 *
 * Folder names, file paths, ROM URIs, and game titles are intentionally absent
 * so the report can be shared without exposing the user's library.
 */
object DiagnosticsReport {
    private val timeFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault())

    private val pathPattern = Regex(
        """(?:content|file|smb|https?)://\S+|/storage/\S+|/mnt/\S+""",
        RegexOption.IGNORE_CASE,
    )

    fun build(
        environment: DiagnosticsEnvironment,
        snapshot: DiagnosticsSnapshot,
        generatedAt: Long = System.currentTimeMillis(),
    ): String = buildString {
        appendLine("CouchRetro diagnostics")
        appendLine("Generated: ${formatTime(generatedAt)}")
        appendLine()
        appendLine("[App]")
        appendLine("Version: ${environment.versionName} (${environment.versionCode})")
        appendLine("Package: ${environment.packageName}")
        appendLine("Android: ${environment.androidRelease} (SDK ${environment.sdkInt})")
        appendLine("Device: ${environment.deviceLabel}")
        appendLine()
        appendLine("[Library]")
        appendLine("Games: ${snapshot.gameCount}")
        appendLine("Folders: ${snapshot.folders.size}")
        snapshot.folders.forEachIndexed { index, folder ->
            val access = if (folder.hasAccess) "access granted" else "access missing"
            appendLine("  Folder ${index + 1}: ${folder.sourceType}, $access")
        }
        appendLine()
        appendLine("[Emulators]")
        if (snapshot.emulators.isEmpty()) {
            appendLine("None detected")
        } else {
            snapshot.emulators.forEach { appendLine(it) }
        }
        appendLine()
        appendLine("[Recent scan issues]")
        if (snapshot.scanIssues.isEmpty()) {
            appendLine("None")
        } else {
            snapshot.scanIssues.forEach { issue ->
                appendLine("${formatTime(issue.occurredAt)}: ${sanitize(issue.message)}")
            }
        }
    }

    fun formatTime(epochMillis: Long): String =
        timeFormatter.format(Instant.ofEpochMilli(epochMillis))

    fun sanitize(message: String): String =
        pathPattern.replace(message, "<redacted path>")
            .lineSequence()
            .joinToString(" ")
            .take(240)
}
