package com.couchretro.hub.emulator

import android.content.Context
import android.content.SharedPreferences
import com.couchretro.hub.data.local.Console

class EmulatorPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getPreferredEmulatorId(console: Console): EmulatorId? {
        val raw = prefs.getString(consoleKey(console), null) ?: return null
        return runCatching { EmulatorId.valueOf(raw) }.getOrNull()
    }

    fun setPreferredEmulatorId(console: Console, emulatorId: EmulatorId?) {
        prefs.edit().apply {
            if (emulatorId == null) remove(consoleKey(console))
            else putString(consoleKey(console), emulatorId.name)
        }.apply()
    }

    fun getGameEmulatorOverride(gameUri: String): EmulatorId? {
        val raw = prefs.getString(gameKey(gameUri), null) ?: return null
        return runCatching { EmulatorId.valueOf(raw) }.getOrNull()
    }

    fun setGameEmulatorOverride(gameUri: String, emulatorId: EmulatorId?) {
        prefs.edit().apply {
            if (emulatorId == null) remove(gameKey(gameUri))
            else putString(gameKey(gameUri), emulatorId.name)
        }.apply()
    }

    fun clearGameOverride(gameUri: String) {
        setGameEmulatorOverride(gameUri, null)
    }

    private fun consoleKey(console: Console): String = "console_${console.id}"
    private fun gameKey(gameUri: String): String = "game_${gameUri.hashCode()}_${gameUri.length}"

    companion object {
        private const val PREFS_NAME = "emulator_preferences"
    }
}
