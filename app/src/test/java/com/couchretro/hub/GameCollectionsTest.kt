package com.couchretro.hub

import com.couchretro.hub.data.library.CollectionOrdering
import com.couchretro.hub.data.library.CollectionOrganizer
import com.couchretro.hub.data.library.CollectionRules
import com.couchretro.hub.data.local.CollectionEntity
import com.couchretro.hub.data.local.CollectionGameEntity
import com.couchretro.hub.data.local.GameEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class GameCollectionsTest {
    private fun game(
        name: String,
        hidden: Boolean = false,
    ) = GameEntity(
        uri = "content://roms/$name",
        sourceTreeUri = "content://tree/roms",
        relativePath = "$name.nes",
        fileName = "$name.nes",
        displayName = name,
        platform = "nes",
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

    private fun membership(collectionId: Long, name: String, position: Int, addedAt: Long = 0) =
        CollectionGameEntity(
            collectionId = collectionId,
            gameUri = "content://roms/$name",
            position = position,
            addedAt = addedAt,
        )

    @Test
    fun `names are trimmed and collapsed to single spaces`() {
        assertEquals("Co-op nights", CollectionRules.normalizeName("  Co-op \n  nights  "))
        assertEquals("", CollectionRules.normalizeName("   \t "))
    }

    @Test
    fun `name validation reports blank, long, duplicate, and valid names`() {
        assertEquals(
            CollectionRules.NameResult.Blank,
            CollectionRules.validateName("   ", listOf("RPG")),
        )
        assertEquals(
            CollectionRules.NameResult.TooLong,
            CollectionRules.validateName("a".repeat(CollectionRules.MAX_NAME_LENGTH + 1), emptyList()),
        )
        assertEquals(
            CollectionRules.NameResult.Duplicate,
            CollectionRules.validateName("  rpg ", listOf("RPG", "Backlog")),
        )
        assertEquals(
            CollectionRules.NameResult.Valid("Backlog"),
            CollectionRules.validateName(" Backlog ", listOf("RPG")),
        )
    }

    @Test
    fun `renaming keeps its own name but still rejects another collection's name`() {
        val names = listOf("RPG", "Backlog")
        assertEquals(
            CollectionRules.NameResult.Valid("rpg"),
            CollectionRules.validateName("rpg", names, currentName = "RPG"),
        )
        assertEquals(
            CollectionRules.NameResult.Duplicate,
            CollectionRules.validateName("backlog", names, currentName = "RPG"),
        )
    }

    @Test
    fun `ordering moves one slot and ignores boundaries`() {
        val items = listOf("a", "b", "c")
        assertEquals(listOf("b", "a", "c"), CollectionOrdering.move(items, 1, -1))
        assertEquals(listOf("a", "c", "b"), CollectionOrdering.move(items, 1, 1))
        assertEquals(items, CollectionOrdering.move(items, 0, -1))
        assertEquals(items, CollectionOrdering.move(items, 2, 1))
        assertEquals(items, CollectionOrdering.move(items, 9, -1))
    }

    @Test
    fun `collection games follow membership position and skip missing or hidden games`() {
        val visible = game("Mario")
        val hidden = game("Zelda", hidden = true)
        val memberships = listOf(
            membership(1, "Zelda", position = 0),
            membership(1, "Mario", position = 1),
            membership(1, "Deleted", position = 2),
            membership(1, "Mario", position = 3, addedAt = 5),
        )

        val visibleGames = CollectionOrganizer.gamesByCollection(
            memberships = memberships,
            games = listOf(visible, hidden),
            visibleOnly = true,
        )
        assertEquals(listOf("Mario"), visibleGames[1]?.map { it.displayName })

        // Same position falls back to addedAt, so the older membership comes first.
        val allGames = CollectionOrganizer.gamesByCollection(
            memberships = listOf(
                membership(1, "Zelda", position = 1, addedAt = 20),
                membership(1, "Mario", position = 1, addedAt = 10),
            ),
            games = listOf(visible, hidden),
            visibleOnly = false,
        )
        assertEquals(listOf("Mario", "Zelda"), allGames[1]?.map { it.displayName })
    }

    @Test
    fun `pinned shelves keep collection order and skip empty or fully hidden shelves`() {
        val collections = listOf(
            CollectionEntity(id = 1, name = "Empty", pinned = true, sortOrder = 0),
            CollectionEntity(id = 2, name = "Later", pinned = true, sortOrder = 2),
            CollectionEntity(id = 3, name = "Earlier", pinned = true, sortOrder = 1),
            CollectionEntity(id = 4, name = "Hidden only", pinned = true, sortOrder = 3),
            CollectionEntity(id = 5, name = "Not pinned", pinned = false, sortOrder = 4),
        )
        val games = listOf(game("Mario"), game("Zelda", hidden = true), game("Metroid"))
        val memberships = listOf(
            membership(2, "Metroid", position = 0),
            membership(2, "Mario", position = 1),
            membership(3, "Mario", position = 0),
            membership(4, "Zelda", position = 0),
            membership(5, "Mario", position = 0),
        )

        val shelves = CollectionOrganizer.pinnedShelves(collections, memberships, games)
        assertEquals(listOf("Earlier", "Later"), shelves.map { it.collection.name })
        assertEquals(listOf("Metroid", "Mario"), shelves.last().games.map { it.displayName })
    }

    @Test
    fun `collection editor includes hidden games in their saved order`() {
        val games = listOf(game("Mario"), game("Zelda", hidden = true))
        val memberships = listOf(
            membership(1, "Zelda", position = 0),
            membership(1, "Mario", position = 1),
        )
        val ordered = CollectionOrganizer.orderedGames(1, memberships, games)
        assertEquals(listOf("Zelda", "Mario"), ordered.map { it.displayName })
    }
}
