package com.couchretro.hub.emulator

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import com.couchretro.hub.data.local.Console
import com.couchretro.hub.data.local.GameEntity

enum class EmulatorId {
    RETROARCH,
    DUCKSTATION,
    PPSSPP,
    DOLPHIN,
}

data class EmulatorDefinition(
    val id: EmulatorId,
    val displayName: String,
    val packageNames: List<String>,
    val activityNames: List<String>,
)

data class InstalledEmulator(
    val definition: EmulatorDefinition,
    val packageName: String,
)

sealed interface LaunchResult {
    data class Launched(
        val emulator: InstalledEmulator,
        val packageName: String,
    ) : LaunchResult

    data class MissingEmulator(val definition: EmulatorDefinition) : LaunchResult

    data class Failed(
        val definition: EmulatorDefinition,
        val message: String,
    ) : LaunchResult
}

object Emulators {
    val retroArch = EmulatorDefinition(
        id = EmulatorId.RETROARCH,
        displayName = "RetroArch",
        packageNames = listOf("com.retroarch"),
        activityNames = listOf(
            "com.retroarch.browser.RetroArchActivity",
            "com.retroarch.browser.MainActivity",
        ),
    )

    val duckStation = EmulatorDefinition(
        id = EmulatorId.DUCKSTATION,
        displayName = "DuckStation",
        packageNames = listOf("com.github.stinger86.duckstation"),
        activityNames = listOf(
            "com.github.stinger86.duckstation.MainActivity",
        ),
    )

    val ppsspp = EmulatorDefinition(
        id = EmulatorId.PPSSPP,
        displayName = "PPSSPP",
        packageNames = listOf(
            "org.ppsspp.ppsspp",
            "org.ppsspp.ppssppgold",
        ),
        activityNames = listOf(
            "org.ppsspp.ppsspp.PPSSPPActivity",
        ),
    )

    val dolphin = EmulatorDefinition(
        id = EmulatorId.DOLPHIN,
        displayName = "Dolphin",
        packageNames = listOf(
            "org.dolphinemu.dolphinemu",
            "org.dolphinemu.dolphinemu.mmjr",
        ),
        activityNames = listOf(
            "org.dolphinemu.dolphinemu.ui.main.MainActivity",
            "org.dolphinemu.dolphinemu.MainActivity",
        ),
    )

    val all = listOf(retroArch, duckStation, ppsspp, dolphin)

    fun preferredFor(console: Console): EmulatorDefinition = when (console) {
        Console.PS1 -> duckStation
        Console.PSP -> ppsspp
        Console.DREAMCAST, Console.GAMECUBE -> dolphin
        else -> retroArch
    }
}

class EmulatorLauncher(
    private val context: Context,
    private val packageManager: PackageManager = context.packageManager,
) {
    fun installedEmulators(): List<InstalledEmulator> = Emulators.all.mapNotNull { definition ->
        definition.packageNames.firstOrNull { packageName ->
            runCatching { packageManager.getApplicationInfo(packageName, 0) }.isSuccess
        }?.let { packageName -> InstalledEmulator(definition, packageName) }
    }

    fun launch(game: GameEntity): LaunchResult {
        val console = Console.fromId(game.platform)
            ?: return LaunchResult.Failed(Emulators.retroArch, "Unknown console.")
        val definition = Emulators.preferredFor(console)
        val installed = installedPackage(definition)
            ?: return LaunchResult.MissingEmulator(definition)

        val uri = Uri.parse(game.uri)
        val baseIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeTypeFor(game.fileName))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra("rom_uri", game.uri)
            addCategory(Intent.CATEGORY_DEFAULT)
        }

        definition.activityNames.forEach { activityName ->
            val explicit = Intent(baseIntent).apply {
                setClassName(installed, activityName)
            }
            if (explicit.resolveActivity(packageManager) != null) {
                return startActivity(explicit, InstalledEmulator(definition, installed))
            }
        }

        val packageIntent = Intent(baseIntent).setPackage(installed)
        if (packageIntent.resolveActivity(packageManager) != null) {
            return startActivity(packageIntent, InstalledEmulator(definition, installed))
        }

        val launcherIntent = packageManager.getLaunchIntentForPackage(installed)
        if (launcherIntent != null) {
            val fallback = Intent(launcherIntent).apply {
                action = Intent.ACTION_VIEW
                setDataAndType(uri, mimeTypeFor(game.fileName))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra("rom_uri", game.uri)
            }
            if (fallback.resolveActivity(packageManager) != null) {
                return startActivity(fallback, InstalledEmulator(definition, installed))
            }
        }

        return LaunchResult.Failed(
            definition = definition,
            message = "${definition.displayName} is installed, but it did not accept this ROM.",
        )
    }

    private fun startActivity(
        intent: Intent,
        emulator: InstalledEmulator,
    ): LaunchResult = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        LaunchResult.Launched(emulator, emulator.packageName)
    } catch (error: Exception) {
        LaunchResult.Failed(emulator.definition, error.message ?: "Could not launch the emulator.")
    }

    private fun installedPackage(definition: EmulatorDefinition): String? =
        definition.packageNames.firstOrNull { packageName ->
            runCatching { packageManager.getApplicationInfo(packageName, 0) }.isSuccess
        }

    private fun mimeTypeFor(fileName: String): String = when {
        fileName.lowercase().endsWith(".zip") -> "application/zip"
        fileName.lowercase().endsWith(".7z") -> "application/x-7z-compressed"
        else -> "application/octet-stream"
    }
}
