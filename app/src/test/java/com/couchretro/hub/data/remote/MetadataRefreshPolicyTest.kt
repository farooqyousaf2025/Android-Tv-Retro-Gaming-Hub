package com.couchretro.hub.data.remote

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MetadataRefreshPolicyTest {
    @Test
    fun `metadata is fetched when no previous attempt exists`() {
        assertTrue(MetadataRefreshPolicy.shouldRefresh(lastAttemptAt = null, now = 1_000L))
    }

    @Test
    fun `recent unsuccessful lookup is not repeated on every scan`() {
        assertFalse(
            MetadataRefreshPolicy.shouldRefresh(
                lastAttemptAt = 10_000L,
                now = 10_000L + MetadataRefreshPolicy.REFRESH_INTERVAL_MILLIS - 1,
            ),
        )
    }

    @Test
    fun `metadata lookup becomes eligible after thirty days`() {
        assertTrue(
            MetadataRefreshPolicy.shouldRefresh(
                lastAttemptAt = 10_000L,
                now = 10_000L + MetadataRefreshPolicy.REFRESH_INTERVAL_MILLIS,
            ),
        )
    }

    @Test
    fun `clock moving backwards does not trigger repeated lookup`() {
        assertFalse(MetadataRefreshPolicy.shouldRefresh(lastAttemptAt = 20_000L, now = 10_000L))
    }
}
