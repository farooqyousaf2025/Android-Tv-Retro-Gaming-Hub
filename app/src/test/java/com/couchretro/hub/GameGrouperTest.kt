package com.couchretro.hub

import com.couchretro.hub.data.library.GameGrouper
import com.couchretro.hub.data.local.GameEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GameGrouperTest {
    private fun game(
        fileName: String,
        displayName: String,
        platform: String = "ps1",
        uri: String = "content://roms/$fileName",
        customTitle: String? = null,
    ) = GameEntity(
        uri = uri,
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
        customTitle = customTitle,
    )

    @Test
    fun `discs renamed to the same custom title stay grouped under it`() {
        val groups = GameGrouper.group(
            listOf(
                game("Final Fantasy VII (Disc 2).cue", "Final Fantasy VII", customTitle = "FF7 (my copy)"),
                game("Final Fantasy VII (Disc 1).cue", "Final Fantasy VII", customTitle = "FF7 (my copy)"),
            ),
        )

        assertEquals(1, groups.size)
        assertEquals("FF7 (my copy)", groups.single().title)
        assertEquals(listOf(1, 2), groups.single().games.map { GameGrouper.discNumber(it) })
    }

    @Test
    fun `discs of the same game are grouped and ordered`() {
        val groups = GameGrouper.group(
            listOf(
                game("Final Fantasy VII (Disc 2).cue", "Final Fantasy VII"),
                game("Final Fantasy VII (Disc 1).cue", "Final Fantasy VII"),
                game("Final Fantasy VII (Disc 3).cue", "Final Fantasy VII"),
            ),
        )

        assertEquals(1, groups.size)
        assertTrue(groups.single().isMultiDisc)
        assertEquals(
            listOf(1, 2, 3),
            groups.single().games.map { GameGrouper.discNumber(it) },
        )
    }

    @Test
    fun `games without disc tags stay separate`() {
        val groups = GameGrouper.group(
            listOf(
                game("Sonic.cue", "Sonic"),
                game("Sonic 2.cue", "Sonic 2"),
            ),
        )
        assertEquals(2, groups.size)
        assertTrue(groups.none { it.isMultiDisc })
    }

    @Test
    fun `same title on different platforms is not merged`() {
        val groups = GameGrouper.group(
            listOf(
                game("Doom (Disc 1).cue", "Doom", platform = "ps1"),
                game("Doom (Disc 1).cue", "Doom", platform = "saturn"),
            ),
        )
        assertEquals(2, groups.size)
    }

    @Test
    fun `single disc file with a disc marker does not merge with another title`() {
        val groups = GameGrouper.group(
            listOf(
                game("Game A (Disc 1).cue", "Game A"),
                game("Game B.cue", "Game B"),
            ),
        )
        assertEquals(2, groups.size)
    }

    @Test
    fun `search ordering can skip the title sort`() {
        val groups = GameGrouper.group(
            listOf(
                game("Zelda.nes", "Zelda"),
                game("Mario.nes", "Mario"),
            ),
            sortByTitle = false,
        )
        assertEquals(listOf("Zelda", "Mario"), groups.map { it.title })
    }
}
