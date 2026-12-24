package com.couchretro.hub

import com.couchretro.hub.data.covers.CustomCoverFiles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomCoverFilesTest {
    @Test
    fun `generated names are safe and recognizable`() {
        val name = CustomCoverFiles.newName("content://roms/Mario%20(USA).nes", 1_700_000_000_000L)
        assertTrue(CustomCoverFiles.isSafeName(name))
        assertTrue(name.endsWith("-1700000000000.cover"))
        assertEquals(16, name.substringBefore('-').length)
    }

    @Test
    fun `same game and revision always produce the same name`() {
        val first = CustomCoverFiles.newName("content://roms/a.nes", 42L)
        val second = CustomCoverFiles.newName("content://roms/a.nes", 42L)
        assertEquals(first, second)
    }

    @Test
    fun `a new revision or a different game gets a different name`() {
        val original = CustomCoverFiles.newName("content://roms/a.nes", 1L)
        val replaced = CustomCoverFiles.newName("content://roms/a.nes", 2L)
        val otherGame = CustomCoverFiles.newName("content://roms/b.nes", 1L)
        assertNotEquals(original, replaced)
        assertNotEquals(original, otherGame)
        // The hash prefix identifies the game even when the revision changes.
        assertEquals(original.substringBefore('-'), replaced.substringBefore('-'))
    }

    @Test
    fun `names from outside the generator are rejected`() {
        assertFalse(CustomCoverFiles.isSafeName(null))
        assertFalse(CustomCoverFiles.isSafeName(""))
        assertFalse(CustomCoverFiles.isSafeName("../secret.cover"))
        assertFalse(CustomCoverFiles.isSafeName("custom_covers/0123456789abcdef-1.cover"))
        assertFalse(CustomCoverFiles.isSafeName("0123456789ABCDEF-1.cover"))
        assertFalse(CustomCoverFiles.isSafeName("0123456789abcdef-1.png"))
        assertFalse(CustomCoverFiles.isSafeName("0123456789abcdef.cover"))
        assertTrue(CustomCoverFiles.isSafeName("0123456789abcdef-1700000000000.cover"))
    }

    @Test
    fun `size cap stays at eight megabytes`() {
        assertEquals(8L * 1024 * 1024, CustomCoverFiles.MAX_BYTES)
    }
}
