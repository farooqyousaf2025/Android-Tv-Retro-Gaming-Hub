package com.couchretro.hub.emulator

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import com.couchretro.hub.data.local.Console
import com.couchretro.hub.data.local.GameEntity
import java.io.File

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
    /** Consoles this emulator is known to support well in CouchRetro. */
    val supportedConsoles: Set<Console>,
    /** Extra used to pass the ROM URI in addition to the VIEW data. */
    val contentUriExtra: String? = null,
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
        val definition: EmulatorDefinition?,
        val message: String,
    ) : LaunchResult
}

object Emulators {
    val retroArch = EmulatorDefinition(
        id = EmulatorId.RETROARCH,
        displayName = "RetroArch",
        packageNames = listOf(
            "com.retroarch",
            "com.retroarch.ra32",
            "com.retroarch.aarch64",
            "com.retroarch.quest",
        ),
        activityNames = listOf(
            "com.retroarch.browser.retroactivity.RetroActivityFuture",
            "com.retroarch.browser.mainmenu.MainMenuActivity",
            "com.retroarch.browser.RetroArchActivity",
            "com.retroarch.browser.MainActivity",
        ),
        supportedConsoles = setOf(
            Console.NES, Console.SNES, Console.GB, Console.GBC, Console.GBA,
            Console.NDS, Console.N64, Console.GENESIS, Console.GAME_GEAR,
            Console.MASTER_SYSTEM, Console.PS1, Console.PSP, Console.SATURN,
            Console.DREAMCAST, Console.ARCADE, Console.GAMECUBE,
        ),
        contentUriExtra = "ROM",
    )

    val duckStation = EmulatorDefinition(
        id = EmulatorId.DUCKSTATION,
        displayName = "DuckStation",
        packageNames = listOf("com.github.stinger86.duckstation"),
        activityNames = listOf(
            "com.github.stinger86.duckstation.MainActivity",
        ),
        supportedConsoles = setOf(Console.PS1),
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
        supportedConsoles = setOf(Console.PSP),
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
        supportedConsoles = setOf(Console.GAMECUBE),
    )

    val all = listOf(retroArch, duckStation, ppsspp, dolphin)

    fun byId(id: EmulatorId): EmulatorDefinition? = all.firstOrNull { it.id == id }

    fun preferredFor(console: Console): EmulatorDefinition = when (console) {
        Console.PS1 -> duckStation
        Console.PSP -> ppsspp
        Console.GAMECUBE -> dolphin
        else -> retroArch
    }

    /** Installed emulators that declare support for [console], preferred first. */
    fun installedForConsole(
        console: Console,
        installed: List<InstalledEmulator>,
    ): List<InstalledEmulator> {
        val preferred = preferredFor(console)
        return installed
            .filter { console in it.definition.supportedConsoles }
            .sortedBy { if (it.definition.id == preferred.id) 0 else 1 }
    }
}

class EmulatorLauncher(
    private val context: Context,
    private val packageManager: PackageManager = context.packageManager,
    private val preferences: EmulatorPreferences = EmulatorPreferences(context),
) {
    fun installedEmulators(): List<InstalledEmulator> = Emulators.all.mapNotNull { definition ->
        definition.packageNames.firstOrNull { packageName ->
            runCatching { packageManager.getApplicationInfo(packageName, 0) }.isSuccess
        }?.let { packageName -> InstalledEmulator(definition, packageName) }
    }

    fun resolveEmulator(game: GameEntity, console: Console): EmulatorDefinition? =
        resolveEmulator(game, console, installedEmulators())

    private fun resolveEmulator(
        game: GameEntity,
        console: Console,
        installed: List<InstalledEmulator>,
    ): EmulatorDefinition? {
        fun installedSupporting(id: EmulatorId?): EmulatorDefinition? =
            id?.let(Emulators::byId)?.takeIf { definition ->
                console in definition.supportedConsoles &&
                    installed.any { it.definition.id == definition.id }
            }

        return installedSupporting(preferences.getGameEmulatorOverride(game.uri))
            ?: installedSupporting(preferences.getPreferredEmulatorId(console))
            ?: Emulators.preferredFor(console).takeIf { preferred ->
                installed.any { it.definition.id == preferred.id }
            }
            ?: Emulators.installedForConsole(console, installed).firstOrNull()?.definition
    }

    fun launch(game: GameEntity): LaunchResult {
        val console = Console.fromId(game.platform)
            ?: return LaunchResult.Failed(null, "Unknown console: ${game.platform}.")

        val installed = installedEmulators()
        val candidates = Emulators.installedForConsole(console, installed)
        if (candidates.isEmpty()) {
            return LaunchResult.MissingEmulator(Emulators.preferredFor(console))
        }

        val definition = resolveEmulator(game, console, installed)
            ?: return LaunchResult.MissingEmulator(Emulators.preferredFor(console))
        val emulator = installed.firstOrNull { it.definition.id == definition.id }
            ?: return LaunchResult.MissingEmulator(definition)

        val uri = parseGameUri(game.uri)
            ?: return LaunchResult.Failed(definition, "The game file location is invalid.")
        val canRead = canReadUri(uri)
        if (!canRead) {
            return LaunchResult.Failed(
                definition,
                "CouchRetro cannot read this file. Re-scan the folder or grant storage access.",
            )
        }

        val baseIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeTypeFor(game.fileName))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra("rom_uri", game.uri)
            definition.contentUriExtra?.let { putExtra(it, game.uri) }
            addCategory(Intent.CATEGORY_DEFAULT)
        }

        definition.activityNames.forEach { activityName ->
            val explicit = Intent(baseIntent).apply { setClassName(emulator.packageName, activityName) }
            if (explicit.resolveActivity(packageManager) != null) {
                return startActivity(explicit, emulator)
            }
        }

        val packageIntent = Intent(baseIntent).setPackage(emulator.packageName)
        if (packageIntent.resolveActivity(packageManager) != null) {
            return startActivity(packageIntent, emulator)
        }

        val launcherIntent = packageManager.getLaunchIntentForPackage(emulator.packageName)
        if (launcherIntent != null) {
            val fallback = Intent(launcherIntent).apply {
                action = Intent.ACTION_VIEW
                setDataAndType(uri, mimeTypeFor(game.fileName))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra("rom_uri", game.uri)
                definition.contentUriExtra?.let { putExtra(it, game.uri) }
            }
            if (fallback.resolveActivity(packageManager) != null) {
                return startActivity(fallback, emulator)
            }
        }

        return LaunchResult.Failed(
            definition,
            "${definition.displayName} is installed but could not accept this ROM. " +
                "Try setting a different emulator for ${console.shortName}.",
        )
    }

    private fun parseGameUri(raw: String): Uri? = runCatching {
        val uri = Uri.parse(raw)
        if (uri.scheme.isNullOrBlank()) return@runCatching null
        uri
    }.getOrNull()

    private fun canReadUri(uri: Uri): Boolean = when (uri.scheme) {
        "content" -> runCatching {
            context.contentResolver.openInputStream(uri)?.use { }
            true
        }.getOrDefault(false)
        "file" -> uri.path?.let { File(it).canRead() } ?: false
        else -> false
    }

    private fun startActivity(intent: Intent, emulator: InstalledEmulator): LaunchResult =
        try {
            context.startActivity(intent)
            LaunchResult.Launched(emulator, emulator.packageName)
        } catch (error: Exception) {
            LaunchResult.Failed(
                emulator.definition,
                error.message?.takeIf { it.isNotBlank() }
                    ?: "Could not launch ${emulator.definition.displayName}.",
            )
        }

    private fun mimeTypeFor(fileName: String): String = when {
        fileName.lowercase().endsWith(".zip") -> "application/zip"
        fileName.lowercase().endsWith(".7z") -> "application/x-7z-compressed"
        else -> "application/octet-stream"
    }
}
