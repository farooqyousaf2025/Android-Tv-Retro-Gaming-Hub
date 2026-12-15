package com.couchretro.hub.ui.common

import android.animation.ValueAnimator
import androidx.compose.runtime.staticCompositionLocalOf
import com.couchretro.hub.ui.theme.FocusRing
import com.couchretro.hub.ui.theme.focusRing

/**
 * Display options shared by every screen. Screens read this through
 * [LocalAppearance] instead of threading parameters through every component.
 */
data class Appearance(
    val highContrastFocus: Boolean = false,
    val reduceMotion: Boolean = false,
) {
    val focusRing: FocusRing
        get() = focusRing(highContrastFocus)
}

val LocalAppearance = staticCompositionLocalOf { Appearance() }

/**
 * Android's "remove animations" accessibility setting disables the platform
 * animator scale. Respect it the same way as the in-app toggle.
 */
fun systemAnimationsEnabled(): Boolean = ValueAnimator.areAnimatorsEnabled()
