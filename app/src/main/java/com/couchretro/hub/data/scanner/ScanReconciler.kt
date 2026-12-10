package com.couchretro.hub.data.scanner

data class ReconcilePlan(
    /** Existing games that the latest complete scan did not find. */
    val missingUris: List<String>,
    /** Whether [missingUris] may be deleted from the library. */
    val deleteMissing: Boolean,
)

/**
 * Decides how a scan result should update the stored library.
 *
 * Missing files are only removed after a complete scan. If the folder was only
 * partially readable, keeping the old rows is safer than dropping games that
 * still exist behind an unreadable directory.
 */
object ScanReconciler {
    fun plan(
        previousUris: Collection<String>,
        scannedUris: Collection<String>,
        partial: Boolean,
    ): ReconcilePlan {
        val scanned = scannedUris.toSet()
        return ReconcilePlan(
            missingUris = previousUris.filterNot { it in scanned },
            deleteMissing = !partial,
        )
    }
}
