package com.couchretro.hub.data.remote

/**
 * Prevents rescans from repeating unsuccessful artwork lookups indefinitely.
 * Metadata is eligible for another lookup after the refresh interval.
 */
object MetadataRefreshPolicy {
    const val REFRESH_INTERVAL_MILLIS: Long = 30L * 24 * 60 * 60 * 1000

    fun shouldRefresh(lastAttemptAt: Long?, now: Long): Boolean {
        if (lastAttemptAt == null) return true
        if (now < lastAttemptAt) return false
        return now - lastAttemptAt >= REFRESH_INTERVAL_MILLIS
    }
}
