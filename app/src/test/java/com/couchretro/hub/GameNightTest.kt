package com.couchretro.hub

import com.couchretro.hub.data.library.GameNight
import com.couchretro.hub.data.local.GameEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GameNightTest {
    private fun game(
        name: String,
        platform: String = "nes",
        fileName: String = "$name.nes",
        hidden: Boolean = false,
    ) = GameEntity(
        uri = "content://roms/$fileName",
        sourceTreeUri = "content://tree/roms",
        relativePath = fileName,
        fileName = fileName,
        displayName = name,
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
    )

    @Test
    fun `candidates exclude hidden games and follow platform filters`() {
        val mario = game("Mario")
        val hidden = game("Prototype", hidden = true)
        val zelda = game("Zelda", platform = "snes", fileName = "Zelda.sfc")
        val games = listOf(mario, hidden, zelda)

        assertEquals(listOf("Mario", "Zelda"), GameNight.candidates(games).map { it.displayName })
        assertEquals(listOf("Mario"), GameNight.candidates(games, "nes").map { it.displayName })
        assertTrue(GameNight.candidates(games, "gb").isEmpty())
    }

    @Test
    fun `multi-disc sets collapse to one choice`() {
        val disc1 = game(
            "Final Fantasy VII",
            platform = "ps1",
            fileName = "Final Fantasy VII (USA) (Disc 1).chd",
        )
        val disc2 = game(
            "Final Fantasy VII",
            platform = "ps1",
            fileName = "Final Fantasy VII (USA) (Disc 2).chd",
        )
        val candidates = GameNight.candidates(listOf(disc1, disc2), "ps1")
        assertEquals(1, candidates.size)
    }

    @Test
    fun `platforms list known consoles in console order then unknown ids sorted`() {
        val games = listOf(
            game("Mario", platform = "nes"),
            game("Zelda", platform = "snes"),
            game("Homebrew", platform = "zx"),
            game("Proto", platform = "gb", hidden = true),
        )
        assertEquals(listOf("nes", "snes", "zx"), GameNight.platforms(games))
    }

    @Test
    fun `pick returns null for an empty pool and respects avoidance when possible`() {
        assertNull(GameNight.pick(emptyList(), Random(1)))
        val a = game("A")
        val b = game("B")
        val c = game("C")
        val pool = listOf(a, b, c)
        repeat(10) { seed ->
            val picked = GameNight.pick(pool, Random(seed), avoidUri = a.uri)
            assertTrue(picked == b || picked == c)
        }
        assertEquals(a, GameNight.pick(listOf(a), Random(1), avoidUri = a.uri))
    }
}
