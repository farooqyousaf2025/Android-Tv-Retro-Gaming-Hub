package com.couchretro.hub

import com.couchretro.hub.data.diagnostics.DiagnosticsEnvironment
import com.couchretro.hub.data.diagnostics.DiagnosticsReport
import com.couchretro.hub.data.diagnostics.DiagnosticsSnapshot
import com.couchretro.hub.data.diagnostics.FolderDiagnostic
import com.couchretro.hub.data.diagnostics.ScanIssue
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticsReportTest {
    private val environment = DiagnosticsEnvironment(
        packageName = "com.couchretro.hub",
        versionName = "0.1.0",
        versionCode = 1,
        androidRelease = "14",
        sdkInt = 34,
        deviceLabel = "Google ADT-3",
    )

    @Test
    fun `report includes counts, access status, and emulators`() {
        val report = DiagnosticsReport.build(
            environment = environment,
            snapshot = DiagnosticsSnapshot(
                gameCount = 12,
                folders = listOf(
                    FolderDiagnostic(sourceType = "tree", hasAccess = true),
                    FolderDiagnostic(sourceType = "tree", hasAccess = false),
                ),
                emulators = listOf("RetroArch", "DuckStation"),
                scanIssues = emptyList(),
            ),
            generatedAt = 0L,
        )

        assertTrue(report.contains("Version: 0.1.0 (1)"))
        assertTrue(report.contains("Games: 12"))
        assertTrue(report.contains("Folder 1: tree, access granted"))
        assertTrue(report.contains("Folder 2: tree, access missing"))
        assertTrue(report.contains("DuckStation"))
        assertTrue(report.contains("None"))
    }

    @Test
    fun `scan messages are sanitized of paths and uris`() {
        val report = DiagnosticsReport.build(
            environment = environment,
            snapshot = DiagnosticsSnapshot(
                gameCount = 0,
                folders = emptyList(),
                emulators = emptyList(),
                scanIssues = listOf(
                    ScanIssue(
                        message = "Failed to read content://com.android.externalstorage.documents/" +
                            "tree/roms%3ASecretGame at /storage/emulated/0/Roms/SecretGame.zip",
                        occurredAt = 0L,
                    ),
                ),
            ),
            generatedAt = 0L,
        )

        assertTrue(report.contains("<redacted path>"))
        assertFalse(report.contains("SecretGame"))
        assertFalse(report.contains("content://"))
        assertFalse(report.contains("/storage/"))
        assertTrue(report.contains("None detected"))
    }

    @Test
    fun `sanitize keeps ordinary messages readable`() {
        assertTrue(
            DiagnosticsReport.sanitize("This folder can no longer be read.")
                .contains("This folder can no longer be read."),
        )
    }
}
