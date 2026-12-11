package com.couchretro.hub

import com.couchretro.hub.data.local.Console
import com.couchretro.hub.data.scanner.RomNameParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Uses only the sample file name. The ROM itself is intentionally not stored in
 * this repository; it can be pushed to a test device's Downloads folder.
 */
class SnowBrosSampleTest {
    private val fileName = "Snow Bros. - Nick _ Tom (Japan).zip"

    @Test
    fun `arcade zip is detected as an arcade ROM`() {
        assertTrue(Console.isRom(fileName))
        assertEquals(Console.ARCADE, Console.detect(fileName))
    }

    @Test
    fun `display name strips region and separator markup`() {
        val parsed = RomNameParser.parse(fileName)
        assertEquals("Snow Bros. - Nick Tom", parsed.displayName)
        assertTrue(parsed.artworkName.startsWith("Snow_Bros"))
    }
}
