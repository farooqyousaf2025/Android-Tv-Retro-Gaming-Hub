package com.couchretro.hub.data.remote

import com.couchretro.hub.data.scanner.RomNameParser
import com.couchretro.hub.data.scanner.ScannedRom
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class ScrapedMetadata(val coverUrl: String?, val description: String?, val releaseYear: Int?)
interface MetadataScraper { suspend fun scrape(rom: ScannedRom): ScrapedMetadata }

class LibretroMetadataScraper : MetadataScraper {
    override suspend fun scrape(rom: ScannedRom): ScrapedMetadata {
        val parsedName = RomNameParser.parse(rom.fileName)
        val exactName = rom.fileName.substringBeforeLast('.').replace('_', ' ').replace(Regex("\\s+"), " ").trim().replace(' ', '_')
        val coverUrl = findArtwork(rom, exactName, "Named_Boxarts")
            ?: findArtwork(rom, exactName, "Named_Snaps")
            ?: findArtwork(rom, parsedName.artworkName, "Named_Boxarts")
            ?: findArtwork(rom, parsedName.artworkName, "Named_Snaps")
        return ScrapedMetadata(coverUrl, null, parsedName.releaseYear)
    }

    private fun findArtwork(rom: ScannedRom, artworkName: String, imageFolder: String): String? {
        if (artworkName.isBlank()) return null
        val url = "$BASE_URL/${encodePathSegment(rom.platform.libretroFolder)}/master/$imageFolder/${encodePathSegment(artworkName)}.png"
        return url.takeIf { runCatching { requestSucceeded(url) }.getOrDefault(false) }
    }

    private fun requestSucceeded(url: String): Boolean {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "HEAD"; connectTimeout = 8_000; readTimeout = 8_000
            instanceFollowRedirects = true; setRequestProperty("User-Agent", "CouchRetro/0.1")
        }
        return try { connection.responseCode in 200..299 } finally { connection.disconnect() }
    }

    private fun encodePathSegment(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")
    private companion object { const val BASE_URL = "https://raw.githubusercontent.com/libretro-thumbnails" }
}
