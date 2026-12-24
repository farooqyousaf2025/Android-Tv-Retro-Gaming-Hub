package com.couchretro.hub

import com.couchretro.hub.data.local.GameEntity
import com.couchretro.hub.data.metadata.GameMetadataOverrides
import com.couchretro.hub.data.metadata.effectiveDescription
import com.couchretro.hub.data.metadata.effectiveReleaseYear
import com.couchretro.hub.data.metadata.effectiveTitle
import com.couchretro.hub.data.metadata.hasArtwork
import com.couchretro.hub.data.metadata.hasMetadataOverrides
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameMetadataOverridesTest {
    private val game = GameEntity(
        uri = "content://roms/mario.nes",
        sourceTreeUri = "content://tree/roms",
        relativePath = "NES/mario.nes",
        fileName = "Super Mario Bros. (USA).nes",
        displayName = "Super Mario Bros.",
        platform = "nes",
        fileSize = 24_576,
        lastModified = 1_700_000_000_000L,
        crc32 = "ABCD1234",
        coverUrl = "https://example.invalid/mario.png",
        description = "Scanned description",
        releaseYear = 1985,
        lastPlayedAt = null,
        metadataUpdatedAt = null,
    )

    @Test
    fun `effective values fall back to scanned metadata`() {
        assertEquals("Super Mario Bros.", game.effectiveTitle)
        assertEquals("Scanned description", game.effectiveDescription)
        assertEquals(1985, game.effectiveReleaseYear)
        assertFalse(game.hasMetadataOverrides)
    }

    @Test
    fun `custom title wins and is trimmed`() {
        val renamed = game.copy(customTitle = "  Super Mario Bros. (my copy)  ")
        assertEquals("Super Mario Bros. (my copy)", renamed.effectiveTitle)
        assertTrue(renamed.hasMetadataOverrides)
    }

    @Test
    fun `blank custom title falls back to the scanned name`() {
        val renamed = game.copy(customTitle = "   ")
        assertEquals("Super Mario Bros.", renamed.effectiveTitle)
        assertFalse(renamed.hasMetadataOverrides)
    }

    @Test
    fun `custom description and year win`() {
        val edited = game.copy(
            customDescription = "  My notes  ",
            customReleaseYear = 1986,
        )
        assertEquals("My notes", edited.effectiveDescription)
        assertEquals(1986, edited.effectiveReleaseYear)
        assertTrue(edited.hasMetadataOverrides)
    }

    @Test
    fun `blank custom description falls back but year override still counts`() {
        val edited = game.copy(customDescription = "  ", customReleaseYear = 1986)
        assertEquals("Scanned description", edited.effectiveDescription)
        assertEquals(1986, edited.effectiveReleaseYear)
        assertTrue(edited.hasMetadataOverrides)
    }

    @Test
    fun `out of range stored year falls back to the scanned year`() {
        val edited = game.copy(customReleaseYear = 1800)
        assertEquals(1985, edited.effectiveReleaseYear)
        assertFalse(edited.hasMetadataOverrides)
    }

    @Test
    fun `artwork counts custom cover and scraped cover`() {
        assertTrue(game.hasArtwork)
        assertTrue(game.copy(coverUrl = null, customCoverFile = "abc.cover").hasArtwork)
        assertFalse(game.copy(coverUrl = null, customCoverFile = null).hasArtwork)
        assertFalse(game.copy(coverUrl = "  ", customCoverFile = " ").hasArtwork)
    }

    @Test
    fun `year parsing accepts boundaries and rejects junk`() {
        assertEquals(GameMetadataOverrides.YearResult.Blank, GameMetadataOverrides.parseYear(null))
        assertEquals(GameMetadataOverrides.YearResult.Blank, GameMetadataOverrides.parseYear("  "))
        assertEquals(GameMetadataOverrides.YearResult.Valid(1970), GameMetadataOverrides.parseYear("1970"))
        assertEquals(GameMetadataOverrides.YearResult.Valid(2100), GameMetadataOverrides.parseYear(" 2100 "))
        assertEquals(GameMetadataOverrides.YearResult.Invalid, GameMetadataOverrides.parseYear("1969"))
        assertEquals(GameMetadataOverrides.YearResult.Invalid, GameMetadataOverrides.parseYear("2101"))
        assertEquals(GameMetadataOverrides.YearResult.Invalid, GameMetadataOverrides.parseYear("19x5"))
        assertEquals(GameMetadataOverrides.YearResult.Invalid, GameMetadataOverrides.parseYear("85"))
    }

    @Test
    fun `edits normalize blanks to cleared overrides`() {
        val result = GameMetadataOverrides.editsFromRaw("  My Title  ", "   ", "  ")
        assertEquals(
            GameMetadataOverrides.EditResult.Valid(
                GameMetadataOverrides.Edits(title = "My Title", description = null, releaseYear = null),
            ),
            result,
        )
    }

    @Test
    fun `invalid year rejects the whole edit`() {
        val result = GameMetadataOverrides.editsFromRaw("My Title", "Notes", "abcd")
        assertEquals(GameMetadataOverrides.EditResult.InvalidYear, result)
    }

    @Test
    fun `edits keep all three values when valid`() {
        val result = GameMetadataOverrides.editsFromRaw(" Title ", " Notes ", " 1994 ")
        assertEquals(
            GameMetadataOverrides.EditResult.Valid(
                GameMetadataOverrides.Edits(
                    title = "Title",
                    description = "Notes",
                    releaseYear = 1994,
                ),
            ),
            result,
        )
    }

    @Test
    fun `overlong text is capped`() {
        val title = "a".repeat(GameMetadataOverrides.MAX_TITLE_LENGTH + 50)
        val description = "b".repeat(GameMetadataOverrides.MAX_DESCRIPTION_LENGTH + 50)
        val edits = GameMetadataOverrides.Edits(
            title = GameMetadataOverrides.normalizeTitle(title),
            description = GameMetadataOverrides.normalizeDescription(description),
        )
        assertEquals(GameMetadataOverrides.MAX_TITLE_LENGTH, edits.title?.length)
        assertEquals(GameMetadataOverrides.MAX_DESCRIPTION_LENGTH, edits.description?.length)
        assertNull(GameMetadataOverrides.normalizeTitle("   "))
        assertNull(GameMetadataOverrides.normalizeDescription(""))
    }
}
