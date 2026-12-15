package com.couchretro.hub

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.couchretro.hub.ui.theme.focusRing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class FocusRingTest {
    @Test
    fun `standard focus ring stays white and narrow`() {
        val ring = focusRing(highContrast = false)
        assertEquals(3.dp, ring.width)
        assertEquals(Color.White, ring.color)
    }

    @Test
    fun `high contrast widens the ring and changes the colour`() {
        val standard = focusRing(highContrast = false)
        val contrast = focusRing(highContrast = true)
        assertEquals(4.dp, contrast.width)
        assertNotEquals(standard.color, contrast.color)
        assertNotEquals(standard, contrast)
    }
}
