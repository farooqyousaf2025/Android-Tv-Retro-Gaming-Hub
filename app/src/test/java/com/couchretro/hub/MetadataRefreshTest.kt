package com.couchretro.hub

import com.couchretro.hub.data.local.GameEntity
import com.couchretro.hub.data.remote.ScrapedMetadata
import com.couchretro.hub.data.remote.missingArtwork
import com.couchretro.hub.data.remote.withScrapedMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MetadataRefreshTest {
    private val game = GameEntity(
        uri = "content://roms/mario.nes",
        sourceTreeUri = "content://tree/roms",
        relativePath = "NES/mario.nes",
        fileName = "Super Mario Bros. (World).nes",
        displayName = "Super Mario Bros.",
        platform = "nes",
        fileSize = 24_576,
        lastModified = 1_700_000_000_000L,
        crc32 = "ABCD1234",
        coverUrl = null,
        description = null,
        releaseYear = null,
        lastPlayedAt = null,
        metadataUpdatedAt = null,
    )

    @Test
    fun `artwork and year are stored with a source and timestamp`() {
        val refreshed = game.withScrapedMetadata(
            ScrapedMetadata(
                coverUrl = "https://example.invalid/mario.png",
                description = "A plumber saves a kingdom.",
                releaseYear = 1985,
            ),
            now = 42L,
        )

        assertEquals("https://example.invalid/mario.png", refreshed.coverUrl)
        assertEquals("A plumber saves a kingdom.", refreshed.description)
        assertEquals(1985, refreshed.releaseYear)
        assertEquals("Libretro", refreshed.metadataSource)
        assertEquals(42L, refreshed.metadataUpdatedAt)
    }

    @Test
    fun `existing details survive a lookup that found nothing`() {
        val stored = game.copy(
            coverUrl = "https://example.invalid/old.png",
            description = "Known description",
            releaseYear = 1983,
            metadataSource = "Libretro",
            metadataUpdatedAt = 7L,
        )

        val refreshed = stored.withScrapedMetadata(
            ScrapedMetadata(coverUrl = null, description = null, releaseYear = null),
            now = 99L,
        )

        assertEquals("https://example.invalid/old.png", refreshed.coverUrl)
        assertEquals("Known description", refreshed.description)
        assertEquals(1983, refreshed.releaseYear)
        assertEquals("Libretro", refreshed.metadataSource)
        assertEquals(99L, refreshed.metadataUpdatedAt)
    }

    @Test
    fun `an empty first lookup stays unsourced`() {
        val refreshed = game.withScrapedMetadata(
            ScrapedMetadata(coverUrl = null, description = null, releaseYear = null),
            now = 5L,
        )

        assertNull(refreshed.coverUrl)
        assertNull(refreshed.metadataSource)
    }

    @Test
    fun `refresh does not change user library flags`() {
        val stored = game.copy(favorite = true, hidden = true, playTimeMillis = 60_000L)

        val refreshed = stored.withScrapedMetadata(
            ScrapedMetadata(
                coverUrl = "https://example.invalid/mario.png",
                description = null,
                releaseYear = 1985,
            ),
            now = 1L,
        )

        assertEquals(true, refreshed.favorite)
        assertEquals(true, refreshed.hidden)
        assertEquals(60_000L, refreshed.playTimeMillis)
        assertEquals("Super Mario Bros.", refreshed.displayName)
    }

    @Test
    fun `bulk refresh only selects games without artwork`() {
        val withCover = game.copy(
            uri = "content://roms/zelda.nes",
            coverUrl = "https://example.invalid/zelda.png",
        )
        val blankCover = game.copy(
            uri = "content://roms/metroid.nes",
            coverUrl = "  ",
        )

        val missing = listOf(withCover, game, blankCover).missingArtwork()

        assertEquals(listOf(game.uri, blankCover.uri), missing.map { it.uri })
    }

    @Test
    fun `games with a custom cover count as having artwork`() {
        val customCover = game.copy(
            uri = "content://roms/custom.nes",
            customCoverFile = "0123456789abcdef-1.cover",
        )

        val missing = listOf(game, customCover).missingArtwork()

        assertEquals(listOf(game.uri), missing.map { it.uri })
    }

    @Test
    fun `scraped metadata never replaces manual overrides`() {
        val stored = game.copy(
            customTitle = "My Mario",
            customDescription = "My notes",
            customReleaseYear = 1984,
            customCoverFile = "0123456789abcdef-1.cover",
        )

        val refreshed = stored.withScrapedMetadata(
            ScrapedMetadata(
                coverUrl = "https://example.invalid/mario.png",
                description = "A plumber saves a kingdom.",
                releaseYear = 1985,
            ),
            now = 77L,
        )

        assertEquals("My Mario", refreshed.customTitle)
        assertEquals("My notes", refreshed.customDescription)
        assertEquals(1984, refreshed.customReleaseYear)
        assertEquals("0123456789abcdef-1.cover", refreshed.customCoverFile)
        // Scraped values are still stored underneath so Reset has something to show.
        assertEquals("https://example.invalid/mario.png", refreshed.coverUrl)
        assertEquals("A plumber saves a kingdom.", refreshed.description)
        assertEquals(1985, refreshed.releaseYear)
        assertTrue(refreshed.metadataUpdatedAt == 77L)
    }
}
