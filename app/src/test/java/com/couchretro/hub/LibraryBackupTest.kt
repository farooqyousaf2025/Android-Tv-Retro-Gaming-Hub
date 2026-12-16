package com.couchretro.hub

import com.couchretro.hub.data.backup.BackupCodec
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
    }

    @Test
    fun `hidden state survives a round trip`() {
        val encoded = BackupCodec.encode(backup)
        assertTrue(BackupCodec.decode(encoded)?.games?.single()?.hidden == true)
    }
}
