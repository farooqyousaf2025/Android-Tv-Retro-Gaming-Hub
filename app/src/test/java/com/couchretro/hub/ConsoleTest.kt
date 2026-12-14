package com.couchretro.hub

import com.couchretro.hub.data.local.Console
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConsoleTest {
    @Test
    fun `detects unique extensions`() {
        assertEquals(Console.NES, Console.detect("Super Mario Bros.nes"))
        assertEquals(Console.SNES, Console.detect("Chrono Trigger.sfc"))
        assertEquals(Console.GBA, Console.detect("Metroid Fusion.gba"))
    }

    @Test
    fun `uses folder names for shared extensions`() {
        assertEquals(Console.PS1, Console.detect("Final Fantasy VII.iso", "PS1/Final Fantasy VII.iso"))
        assertEquals(Console.PSP, Console.detect("God of War.iso", "PSP/God of War.iso"))
        assertEquals(Console.DREAMCAST, Console.detect("Sonic Adventure.chd", "Dreamcast/Sonic Adventure.chd"))
    }

    @Test
    fun `does not guess when an image extension maps to multiple consoles`() {
        assertNull(Console.detect("Mystery Game.iso", "ROMs/Mystery Game.iso"))
        assertNull(Console.detect("Mystery Game.chd", "ROMs/Mystery Game.chd"))
    }

    @Test
    fun `uses console hint in folder for ambiguous images`() {
        assertEquals(Console.DREAMCAST, Console.detect("Sonic Adventure.iso", "Dreamcast/Sonic Adventure.iso"))
        assertEquals(Console.GAMECUBE, Console.detect("Super Mario Sunshine.iso", "GameCube/Super Mario Sunshine.iso"))
    }

    @Test
    fun `rejects unsupported files`() {
        assertNull(Console.detect("readme.txt"))
        assertFalse(Console.isRom("bios.bin"))
        assertTrue(Console.isRom("game.zip"))
    }
}
