package com.couchretro.hub

import com.couchretro.hub.data.scanner.RomNameParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RomNameParserTest {
    @Test
    fun `removes region and revision tags`() {
        val parsed = RomNameParser.parse("The_Legend_of_Zelda_(USA)_[!]_v1.0.sfc")
        assertEquals("The Legend of Zelda", parsed.displayName)
        assertEquals("The_Legend_of_Zelda", parsed.artworkName)
    }

    @Test
    fun `extracts release year`() {
        val parsed = RomNameParser.parse("Final Fantasy VII (USA) (1997).cue")
        assertEquals("Final Fantasy VII", parsed.displayName)
        assertEquals(1997, parsed.releaseYear)
    }

    @Test
    fun `handles names without tags`() {
        val parsed = RomNameParser.parse("Super_Mario_World.smc")
        assertEquals("Super Mario World", parsed.displayName)
        assertNull(parsed.releaseYear)
        assertNull(parsed.region)
    }

    @Test
    fun `extracts canonical region and disc number`() {
        val parsed = RomNameParser.parse("Final Fantasy VII (Europe) (Disc 2).cue")
        assertEquals("Final Fantasy VII", parsed.displayName)
        assertEquals("Europe", parsed.region)
        assertEquals(2, parsed.discNumber)
    }

    @Test
    fun `normalizes short region tags`() {
        assertEquals("USA", RomNameParser.parse("Contra (US).nes").region)
        assertEquals("Japan", RomNameParser.parse("Contra (JPN).nes").region)
        assertEquals("Europe", RomNameParser.parse("Contra (EUR).nes").region)
    }

    @Test
    fun `detects bracket and cd disc forms`() {
        assertEquals(1, RomNameParser.parse("Game [Disc 1].iso").discNumber)
        assertEquals(3, RomNameParser.parse("Game CD3.iso").discNumber)
    }
}
