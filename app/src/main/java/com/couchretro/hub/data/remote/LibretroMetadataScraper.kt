package com.couchretro.hub.data.remote

import com.couchretro.hub.data.scanner.RomNameParser
import com.couchretro.hub.data.scanner.ScannedRom
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class ScrapedMetadata(
    val coverUrl: String?,
    val description: String?,
    val releaseYear: Int?,
)

interface MetadataScraper {
    suspend fun scrape(rom: ScannedRom): ScrapedMetadata
}

class LibretroMetadataScraper : MetadataScraper {
    override suspend fun scrape(rom: ScannedRom): ScrapedMetadata {
        val parsedName = RomNameParser.parse(rom.fileName)
        val exactName = normalizeExactName(rom.fileName)
        val coverUrl = findArtwork(rom, exactName, "Named_Boxarts")
            ?: findArtwork(rom, exactName, "Named_Snaps")
            ?: findArtwork(rom, parsedName.artworkName, "Named_Boxarts")
            ?: findArtwork(rom, parsedName.artworkName, "Named_Snaps")

        return ScrapedMetadata(
            coverUrl = coverUrl,
            description = null,
            releaseYear = parsedName.releaseYear,
        )
    }

    private fun normalizeExactName(fileName: String): String =
        fileName.substringBeforeLast('.')
            .replace('_', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
            .replace(' ', '_')

    private fun findArtwork(
        rom: ScannedRom,
        artworkName: String,
        imageFolder: String,
    ): String? {
        if (artworkName.isBlank()) return null
        val url = buildString {
            append(BASE_URL)
            append('/')
            append(encodePathSegment(rom.platform.libretroFolder))
            append("/master/")
            append(imageFolder)
            append('/')
            append(encodePathSegment(artworkName))
            append(".png")
        }
        val available = runCatching { requestSucceeded(url) }.getOrDefault(false)
        return url.takeIf { available }
    }

    private fun requestSucceeded(url: String): Boolean {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "HEAD"
            connectTimeout = 8_000
            readTimeout = 8_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "CouchRetro/0.1")
        }
        return try {
            connection.responseCode in 200..299
        } finally {
            connection.disconnect()
        }
    }

    private fun encodePathSegment(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private companion object {
        const val BASE_URL = "https://raw.githubusercontent.com/libretro-thumbnails"
    }
}
