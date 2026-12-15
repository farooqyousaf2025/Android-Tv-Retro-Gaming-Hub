package com.couchretro.hub.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Focus outline used by cards, tiles, and text buttons. High contrast widens
 * the ring and uses a warm colour that stays distinct from white game art.
 */
data class FocusRing(
    val width: Dp,
    val color: Color,
)

fun focusRing(highContrast: Boolean): FocusRing = if (highContrast) {
    FocusRing(width = 4.dp, color = Color(0xFFFFE082))
} else {
    FocusRing(width = 3.dp, color = Color.White)
}
