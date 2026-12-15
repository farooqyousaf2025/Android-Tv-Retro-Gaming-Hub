package com.couchretro.hub.data.preferences

import android.content.Context
import android.content.SharedPreferences

/** User-visible display options that are safe to change at any time. */
data class AppearanceSettings(
    val highContrastFocus: Boolean = false,
    val reduceMotion: Boolean = false,
)

class AppearancePreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): AppearanceSettings = AppearanceSettings(
        highContrastFocus = prefs.getBoolean(KEY_HIGH_CONTRAST, false),
        reduceMotion = prefs.getBoolean(KEY_REDUCE_MOTION, false),
    )

    fun setHighContrastFocus(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HIGH_CONTRAST, enabled).apply()
    }

    fun setReduceMotion(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_REDUCE_MOTION, enabled).apply()
    }

    companion object {
        private const val PREFS_NAME = "appearance_preferences"
        private const val KEY_HIGH_CONTRAST = "high_contrast_focus"
        private const val KEY_REDUCE_MOTION = "reduce_motion"
    }
}
