package com.couchretro.hub

import com.couchretro.hub.data.backup.BackupCodec
import com.couchretro.hub.data.backup.BackupCollection
import com.couchretro.hub.data.backup.BackupCollectionGame
import com.couchretro.hub.data.backup.BackupFolder
import com.couchretro.hub.data.backup.BackupGame
import com.couchretro.hub.data.backup.LibraryBackup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryBackupTest {
    private val backup = LibraryBackup(
        exportedAt = 1_700_000_000_000L,
        folders = listOf(
            BackupFolder(
                uri = "content://tree/device%2Fstorage",
                displayName = "Device storage",
                sourceType = "device",
                addedAt = 12L,
            ),
        ),
        games = listOf(
            BackupGame(
                uri = "content://roms/Chrono%20Trigger%20(USA).sfc",
                fileName = "Chrono Trigger (USA).sfc",
                displayName = "Chrono Trigger",
                platform = "snes",
                favorite = true,
                playTimeMillis = 3_600_000L,
                lastPlayedAt = 1_690_000_000_000L,
                releaseYear = 1995,
                metadataSource = "libretro",
                coverUrl = "https://example.invalid/cover.png",
                description = "Line one\nLine two | with a pipe and \\ a slash",
                hidden = true,
                customTitle = "Chrono Trigger | 私の版",
                customDescription = "My own notes\nwith a newline and | pipe",
                customReleaseYear = 1996,
                customCoverFile = "0123456789abcdef-1700000000000.cover",
            ),
        ),
    )

    @Test
    fun `round trip keeps every field`() {
        val decoded = BackupCodec.decode(BackupCodec.encode(backup))
        assertEquals(backup, decoded)
        assertTrue(decoded?.games?.single()?.hidden == true)
    }

    @Test
    fun `archive starts with a recognizable header`() {
        val text = BackupCodec.encode(backup)
        assertTrue(text.startsWith("couchretro-library-backup"))
        assertTrue(text.contains("version|${BackupCodec.VERSION}"))
    }

    @Test
    fun `separators and newlines survive escaping`() {
        val encoded = BackupCodec.encode(backup)
        // The description holds a pipe, a backslash and a newline: the record
        // must stay on one physical line.
        assertEquals(5, encoded.trim().lines().size)
        val decoded = BackupCodec.decode(encoded)
        assertEquals(
            "Line one\nLine two | with a pipe and \\ a slash",
            decoded?.games?.single()?.description,
        )
    }

    @Test
    fun `unrelated text is rejected`() {
        assertNull(BackupCodec.decode("just some notes\nnothing to see"))
        assertNull(BackupCodec.decode(""))
    }

    @Test
    fun `newer archive versions are rejected instead of half imported`() {
        val text = BackupCodec.encode(backup)
            .replace("version|${BackupCodec.VERSION}", "version|99")
        assertNull(BackupCodec.decode(text))
    }

    @Test
    fun `malformed records are skipped but valid ones load`() {
        val text = buildString {
            appendLine("couchretro-library-backup")
            appendLine("version|1")
            appendLine("game|too|few|fields")
            appendLine("folder|content://tree/a|Card|tree|7")
            appendLine("unknown|record|kept|out")
        }
        val decoded = BackupCodec.decode(text)
        assertEquals(1, decoded?.folders?.size)
        assertEquals(0, decoded?.games?.size)
    }

    @Test
    fun `missing optional values decode as null`() {
        val text = buildString {
            appendLine("couchretro-library-backup")
            appendLine("version|1")
            appendLine("game|content://roms/a.nes|a.nes|A|nes|0|0||||| ")
        }
        val game = BackupCodec.decode(text)?.games?.single()
        assertEquals(null, game?.lastPlayedAt)
        assertEquals(null, game?.releaseYear)
        assertEquals(null, game?.coverUrl)
        // Version 1 archives have no hidden field and stay visible.
        assertEquals(false, game?.hidden)
        // Version 1 archives have no manual overrides either.
        assertEquals(null, game?.customTitle)
        assertEquals(null, game?.customDescription)
        assertEquals(null, game?.customReleaseYear)
        assertEquals(null, game?.customCoverFile)
    }

    @Test
    fun `hidden state survives a round trip`() {
        val encoded = BackupCodec.encode(backup)
        assertTrue(BackupCodec.decode(encoded)?.games?.single()?.hidden == true)
    }

    @Test
    fun `manual overrides survive a round trip`() {
        val decoded = BackupCodec.decode(BackupCodec.encode(backup))?.games?.single()
        assertEquals("Chrono Trigger | 私の版", decoded?.customTitle)
        assertEquals("My own notes\nwith a newline and | pipe", decoded?.customDescription)
        assertEquals(1996, decoded?.customReleaseYear)
        assertEquals("0123456789abcdef-1700000000000.cover", decoded?.customCoverFile)
    }

    @Test
    fun `version 2 archives keep working and leave overrides empty`() {
        val text = buildString {
            appendLine("couchretro-library-backup")
            appendLine("version|2")
            appendLine("exportedAt|5")
            appendLine("game|content://roms/a.nes|a.nes|A|nes|1|60||||||1")
        }
        val game = BackupCodec.decode(text)?.games?.single()
        assertEquals(true, game?.favorite)
        assertEquals(true, game?.hidden)
        assertEquals(null, game?.customTitle)
        assertEquals(null, game?.customReleaseYear)
        assertEquals(null, game?.customCoverFile)
    }

    @Test
    fun `unsafe cover names and out of range years are dropped on import`() {
        val text = buildString {
            appendLine("couchretro-library-backup")
            appendLine("version|3")
            appendLine(
                listOf(
                    "game", "content://roms/a.nes", "a.nes", "A", "nes", "0", "0", "", "", "",
                    "", "", "0", "Edited", "Notes", "1800", "../../escape.cover",
                ).joinToString("|"),
            )
        }
        val game = BackupCodec.decode(text)?.games?.single()
        assertEquals("Edited", game?.customTitle)
        assertEquals("Notes", game?.customDescription)
        assertEquals(null, game?.customReleaseYear)
        assertEquals(null, game?.customCoverFile)
    }

    @Test
    fun `collections and their ordered games survive a round trip`() {
        val withCollections = backup.copy(
            collections = listOf(
                BackupCollection(
                    id = 7,
                    name = "Co-op | nights",
                    pinned = true,
                    sortOrder = 0,
                    createdAt = 42L,
                ),
                BackupCollection(id = 9, name = "Backlog", pinned = false, sortOrder = 1),
            ),
            collectionGames = listOf(
                BackupCollectionGame(
                    collectionId = 7,
                    gameUri = "content://roms/Chrono%20Trigger%20(USA).sfc",
                    position = 0,
                ),
                BackupCollectionGame(
                    collectionId = 7,
                    gameUri = "content://roms/other.nes",
                    position = 1,
                ),
                BackupCollectionGame(
                    collectionId = 9,
                    gameUri = "content://roms/Chrono%20Trigger%20(USA).sfc",
                    position = 0,
                ),
            ),
        )
        val decoded = BackupCodec.decode(BackupCodec.encode(withCollections))
        assertEquals(withCollections, decoded)
        assertEquals("Co-op | nights", decoded?.collections?.first()?.name)
        assertEquals(3, decoded?.collectionGames?.size)
    }

    @Test
    fun `version 3 archives still decode and start with no collections`() {
        val text = buildString {
            appendLine("couchretro-library-backup")
            appendLine("version|3")
            appendLine("exportedAt|5")
            appendLine("game|content://roms/a.nes|a.nes|A|nes|1|60||||||0|Edited|Notes|1990|")
        }
        val decoded = BackupCodec.decode(text)
        assertEquals(3, decoded?.version)
        assertEquals("Edited", decoded?.games?.single()?.customTitle)
        assertTrue(decoded?.collections.isNullOrEmpty())
        assertTrue(decoded?.collectionGames.isNullOrEmpty())
    }

    @Test
    fun `invalid collection records and orphan memberships are skipped`() {
        val text = buildString {
            appendLine("couchretro-library-backup")
            appendLine("version|4")
            appendLine("collection|1|  |1|0|0")
            appendLine("collection|2|" + "a".repeat(60) + "|0|0|0")
            appendLine("collection|3|Backlog|1|0|5")
            appendLine("collection|3|Duplicate id|0|1|5")
            appendLine("collection|4|backlog|0|2|5")
            appendLine("collectionGame|3|content://roms/a.nes|0")
            appendLine("collectionGame|3|content://roms/a.nes|1")
            appendLine("collectionGame|99|content://roms/b.nes|0")
            appendLine("collectionGame|3||0")
        }
        val decoded = BackupCodec.decode(text)
        assertEquals(listOf("Backlog"), decoded?.collections?.map { it.name })
        assertEquals(3L, decoded?.collections?.single()?.id)
        assertEquals(true, decoded?.collections?.single()?.pinned)
        assertEquals(1, decoded?.collectionGames?.size)
        assertEquals("content://roms/a.nes", decoded?.collectionGames?.single()?.gameUri)
    }
}
