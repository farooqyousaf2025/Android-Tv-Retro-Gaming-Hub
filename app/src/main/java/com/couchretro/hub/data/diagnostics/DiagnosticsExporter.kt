package com.couchretro.hub.data.diagnostics

import android.content.Context
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class DiagnosticsExporter(
    private val context: Context,
) {
    fun environment(): DiagnosticsEnvironment {
        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }
        return DiagnosticsEnvironment(
            packageName = context.packageName,
            versionName = packageInfo.versionName ?: "unknown",
            versionCode = versionCode,
            androidRelease = Build.VERSION.RELEASE ?: "unknown",
            sdkInt = Build.VERSION.SDK_INT,
            deviceLabel = listOf(Build.MANUFACTURER, Build.MODEL)
                .filter { it.isNotBlank() && it != Build.UNKNOWN }
                .joinToString(" "),
        )
    }

    suspend fun export(uri: Uri, report: String) = withContext(Dispatchers.IO) {
        val stream = context.contentResolver.openOutputStream(uri)
            ?: error("The selected file could not be opened.")
        stream.use { it.write(report.toByteArray(Charsets.UTF_8)) }
    }
}
