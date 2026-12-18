package com.couchretro.hub

import com.couchretro.hub.ui.common.formatLastPlayed
import com.couchretro.hub.ui.common.formatPlayTime
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.TimeZone

class PlayStatsFormatTest {
    @Test
    fun `play time formats seconds minutes and hours`() {
        assertEquals("0m", formatPlayTime(0L))
        assertEquals("0m", formatPlayTime(-5_000L))
        assertEquals("45s", formatPlayTime(45_000L))
        assertEquals("1m", formatPlayTime(60_000L))
        assertEquals("59m", formatPlayTime(59L * 60_000L + 30_000L))
        assertEquals("1h 0m", formatPlayTime(3_600_000L))
        assertEquals("2h 5m", formatPlayTime(2L * 3_600_000L + 5L * 60_000L + 42_000L))
    }

    @Test
    fun `last played formats as a compact local date`() {
        val utc = TimeZone.getTimeZone("UTC")
        assertEquals("1970-01-01", formatLastPlayed(0L, utc))
        assertEquals("2023-11-14", formatLastPlayed(1_700_000_000_000L, utc))
    }
}
