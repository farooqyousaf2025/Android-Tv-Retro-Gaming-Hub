package com.couchretro.hub

import com.couchretro.hub.data.scanner.RomFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RomFormatTest {
    @Test
    fun `labels archives and disc images`() {
        assertEquals("ZIP archive", RomFormat.label("Snow Bros. (Japan).zip"))
        assertEquals("7z archive", RomFormat.label("Collection.7z"))
        assertEquals("CHD image", RomFormat.label("Final Fantasy VII (Disc 1).chd"))
        assertEquals("NKit ISO", RomFormat.label("Metroid Prime.nkit.iso"))
        assertEquals("CUE sheet", RomFormat.label("Game.cue"))
    }

    @Test
    fun `falls back to uppercase extension`() {
        assertEquals("SFC file", RomFormat.label("Chrono Trigger.sfc"))
        assertEquals("ROM", RomFormat.label("unknown"))
    }

    @Test
    fun `detects archive containers case-insensitively`() {
        assertTrue(RomFormat.isArchive("SNOW.ZIP"))
        assertTrue(RomFormat.isArchive("set.7z"))
        assertFalse(RomFormat.isArchive("game.iso"))
    }
}
