package com.couchretro.hub

import com.couchretro.hub.data.apps.InstalledApp
import com.couchretro.hub.data.apps.InstalledAppList
import org.junit.Assert.assertEquals
import org.junit.Test

class InstalledAppListTest {
    @Test
    fun `filters self, blanks, and duplicate packages`() {
        val apps = listOf(
            InstalledApp("com.couchretro.hub", "CouchRetro"),
            InstalledApp("com.retroarch", "RetroArch"),
            InstalledApp("com.retroarch", "RetroArch duplicate"),
            InstalledApp("com.example.blank", "  "),
        )

        val result = InstalledAppList.normalize(apps, "com.couchretro.hub")

        assertEquals(listOf("com.retroarch"), result.map { it.packageName })
    }

    @Test
    fun `sorts labels case-insensitively`() {
        val result = InstalledAppList.normalize(
            listOf(
                InstalledApp("b.pkg", "zeta"),
                InstalledApp("a.pkg", "Alpha"),
                InstalledApp("c.pkg", "beta"),
            ),
            ownPackage = "com.couchretro.hub",
        )

        assertEquals(listOf("Alpha", "beta", "zeta"), result.map { it.label })
    }
}
