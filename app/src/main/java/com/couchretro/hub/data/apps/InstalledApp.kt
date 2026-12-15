package com.couchretro.hub.data.apps

import android.content.Context
import android.content.Intent
import java.util.Locale

data class InstalledApp(
    val packageName: String,
    val label: String,
)

/** Pure list handling so the launcher screen can be tested without a device. */
object InstalledAppList {
    fun normalize(entries: List<InstalledApp>, ownPackage: String): List<InstalledApp> =
        entries
            .filter { it.packageName != ownPackage && it.label.isNotBlank() }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase(Locale.ROOT) }
}

/**
 * Read-only view of apps that expose a launcher entry. CouchRetro never
 * downloads, modifies, or repackages these applications.
 */
class InstalledAppCatalog(private val context: Context) {
    fun load(): List<InstalledApp> {
        val packageManager = context.packageManager
        // Android TV games usually declare LEANBACK_LAUNCHER instead of LAUNCHER,
        // so both categories are queried and merged.
        val categories = listOf(
            Intent.CATEGORY_LAUNCHER,
            Intent.CATEGORY_LEANBACK_LAUNCHER,
        )
        val entries = runCatching {
            categories.flatMap { category ->
                val intent = Intent(Intent.ACTION_MAIN).addCategory(category)
                packageManager.queryIntentActivities(intent, 0).mapNotNull { info ->
                    val packageName = info.activityInfo?.packageName ?: return@mapNotNull null
                    val label = runCatching { info.loadLabel(packageManager).toString() }
                        .getOrDefault(packageName)
                    InstalledApp(packageName = packageName, label = label)
                }
            }
        }.getOrDefault(emptyList())
        return InstalledAppList.normalize(entries, context.packageName)
    }

    fun launch(app: InstalledApp): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(app.packageName)
            ?: return false
        return runCatching {
            context.startActivity(
                Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            true
        }.getOrDefault(false)
    }
}
