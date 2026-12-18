package com.couchretro.hub.ui.common

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Formats accumulated play time compactly for remote-friendly details rows. */
fun formatPlayTime(millis: Long): String {
    val totalSeconds = millis.coerceAtLeast(0L) / 1_000L
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L
    return when {
        hours > 0 -> "${hours}h ${minutes}m"
        minutes > 0 -> "${minutes}m"
        totalSeconds > 0 -> "${seconds}s"
        else -> "0m"
    }
}

/** Formats a stored last-played timestamp as an ISO local date for tight detail rows. */
fun formatLastPlayed(
    timestampMillis: Long,
    timeZone: TimeZone = TimeZone.getDefault(),
): String {
    val format = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    format.timeZone = timeZone
    return format.format(Date(timestampMillis))
}
