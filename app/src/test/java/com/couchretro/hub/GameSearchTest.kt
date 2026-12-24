package com.couchretro.hub

import com.couchretro.hub.data.library.GameSearch
import com.couchretro.hub.data.local.GameEntity
import com.couchretro.hub.data.metadata.effectiveTitle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GameSearchTest {
    private fun game(
        fileName: String,
        displayName: String = fileName.substringBeforeLast('.'),
        platform: String = "nes",
        hidden: Boolean = false,
        customTitle: String? = null,
    ) = GameEntity(
        uri = "content://roms/$fileName",
        sourceTreeUri = "content://tree/roms",
        relativePath = fileName,
        fileName = fileName,
        displayName = displayName,
        platform = platform,
        fileSize = 100,
        lastModified = 0,
        crc32 = null,
        coverUrl = null,
        description = null,
        releaseYear = null,
        lastPlayedAt = null,
        metadataUpdatedAt = null,
        hidden = hidden,
        customTitle = customTitle,
    )

    @Test
    fun `blank query returns nothing`() {
        val games = listOf(game("Mario.nes"))
        assertTrue(GameSearch.search(games, "   ").isEmpty())
    }

    @Test
    fun `matches titles case-insensitively`() {
        val games = listOf(
            game("Mario.nes", displayName = "Super Mario Bros"),
            game("Zelda.nes", displayName = "The Legend of Zelda"),
        )
        val results = GameSearch.search(games, "mario")
        assertEquals(1, results.size)
        assertEquals("Super Mario Bros", results.single().displayName)
    }

    @Test
    fun `every token must match and filenames count`() {
        val games = listOf(
            game("Super Mario Bros 3.nes", displayName = "Super Mario Bros 3"),
            game("Super Mario World.sfc", displayName = "Super Mario World", platform = "snes"),
        )
        assertEquals(1, GameSearch.search(games, "mario 3").size)
        assertEquals(2, GameSearch.search(games, "mario").size)
        assertEquals(1, GameSearch.search(games, "world sfc").size)
    }

    @Test
    fun `console names are searchable`() {
        val games = listOf(
            game("Sonic.md", displayName = "Sonic the Hedgehog", platform = "genesis"),
            game("Mario.nes", displayName = "Super Mario Bros"),
        )
        val results = GameSearch.search(games, "genesis")
        assertEquals(1, results.size)
        assertEquals("Sonic the Hedgehog", results.single().displayName)
    }

    @Test
    fun `hidden games never appear`() {
        val games = listOf(
            game("Mario.nes", displayName = "Super Mario Bros", hidden = true),
        )
        assertTrue(GameSearch.search(games, "mario").isEmpty())
        assertEquals(1, GameSearch.search(games, "mario", includeHidden = true).size)
    }

    @Test
    fun `title prefix ranks above title contains`() {
        val games = listOf(
            game("Adventure.nes", displayName = "Adventure"),
            game("Mario Adventure.nes", displayName = "Mario Adventure"),
            game("Super Mario.nes", displayName = "Super Mario"),
        )
        val results = GameSearch.search(games, "mario")
        assertEquals("Mario Adventure", results.first().displayName)
    }

    @Test
    fun `custom titles are searchable alongside scanned names and filenames`() {
        val games = listOf(
            game("smb.nes", displayName = "Super Mario Bros", customTitle = "Classic Platformer"),
            game("Mario Adventure.nes", displayName = "Mario Adventure"),
        )

        val renamed = GameSearch.search(games, "classic").single()
        assertEquals("smb.nes", renamed.fileName)
        assertEquals("Classic Platformer", renamed.effectiveTitle)
        // The scanned name and the filename both remain searchable.
        assertEquals(1, GameSearch.search(games, "smb").size)
        assertEquals(2, GameSearch.search(games, "mario").size)
    }

    @Test
    fun `custom titles drive search ranking`() {
        val games = listOf(
            // Matches "mario" only through its filename, so it ranks last.
            game("Mario.nes", displayName = "Adventure"),
            // The custom title starts with "mario", so it ranks first.
            game("smb.nes", displayName = "Super Mario Bros", customTitle = "Mario Classic"),
        )

        val results = GameSearch.search(games, "mario")

        assertEquals(listOf("smb.nes", "Mario.nes"), results.map { it.fileName })
    }
}
