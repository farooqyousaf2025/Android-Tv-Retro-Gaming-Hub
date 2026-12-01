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
    fun `removes parenthesized revision tags`() {
        val parsed = RomNameParser.parse("Sonic the Hedgehog (USA) (Rev 1).md")
        assertEquals("Sonic the Hedgehog", parsed.displayName)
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
    }
}
