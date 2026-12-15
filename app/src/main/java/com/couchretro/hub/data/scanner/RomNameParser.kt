package com.couchretro.hub.data.scanner

import java.text.Normalizer
import java.util.Locale

data class ParsedRomName(
    val displayName: String,
    val artworkName: String,
    val releaseYear: Int?,
    /** Canonical region tag such as "USA" or "Japan" when the file name declares one. */
    val region: String? = null,
    /** Disc number for multi-disc sets such as "(Disc 2)". */
    val discNumber: Int? = null,
)

object RomNameParser {
    private val regionPattern = Regex(
        "\\((?:USA|US|Europe|EUR|Japan|JPN|World|Korea|China|Australia|Brazil|Asia|En(?:,[A-Za-z]+)*|Fr(?:,[A-Za-z]+)*|De(?:,[A-Za-z]+)*|Ja(?:,[A-Za-z]+)*)\\)",
        RegexOption.IGNORE_CASE,
    )
    private val canonicalRegionPattern = Regex(
        "\\((USA|US|Europe|EUR|Japan|JPN|World|Korea|China|Australia|Brazil|Asia)\\)",
        RegexOption.IGNORE_CASE,
    )
    private val discPattern = Regex(
        """\((?:Disc|Disk)\s*([0-9]+)\)|\[(?:Disc|Disk)\s*([0-9]+)\]|\bCD\s*([0-9]+)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val revisionPattern = Regex(
        "\\[(?:!|a|b|h|p|t|f|o|u|[0-9]+)\\]|\\b(?:Rev|Revision|Disc|Disk|Track)\\s*[0-9]+\\b|\\bv[0-9]+(?:\\.[0-9]+)?\\b",
        RegexOption.IGNORE_CASE,
    )
    private val yearPattern = Regex("\\((19\\d{2}|20\\d{2})\\)")
    private val whitespacePattern = Regex("\\s+")

    fun parse(fileName: String): ParsedRomName {
        val withoutExtension = fileName.substringBeforeLast('.', fileName)
        val year = yearPattern.find(withoutExtension)?.groupValues?.get(1)?.toIntOrNull()
        val region = canonicalRegionPattern.find(withoutExtension)
            ?.groupValues?.get(1)
            ?.let(::canonicalRegion)
        val discNumber = discPattern.find(withoutExtension)?.let { match ->
            match.groupValues.drop(1).firstOrNull { it.isNotBlank() }?.toIntOrNull()
        }
        var cleaned = withoutExtension
            .replace('_', ' ')
            .replace(revisionPattern, " ")
            .replace(regionPattern, " ")
            .replace(yearPattern, " ")
            .replace(Regex("\\(\\s*\\)|\\[\\s*\\]"), " ")
            .replace(Regex("\\s*-\\s*$"), "")
            .replace(whitespacePattern, " ")
            .trim(' ', '-', '_', '.')

        if (cleaned.isBlank()) cleaned = fileName.substringBeforeLast('.', fileName)

        return ParsedRomName(
            displayName = cleaned,
            artworkName = normalizeForArtwork(cleaned),
            releaseYear = year,
            region = region,
            discNumber = discNumber,
        )
    }

    private fun canonicalRegion(raw: String): String = when (raw.uppercase(Locale.ROOT)) {
        "US" -> "USA"
        "EUR" -> "Europe"
        "JPN" -> "Japan"
        else -> raw.replaceFirstChar { it.uppercase(Locale.ROOT) }
    }

    private fun normalizeForArtwork(value: String): String {
        val normalized = Normalizer.normalize(value, Normalizer.Form.NFKD)
            .replace(Regex("\\p{M}+"), "")
            .replace("&", "and")
            .replace(Regex("[^A-Za-z0-9 '\\-]"), " ")
            .replace(whitespacePattern, " ")
            .trim()
        return normalized.replace(' ', '_')
    }

    fun sortKey(value: String): String = value
        .lowercase(Locale.ROOT)
        .replace(Regex("^(the|a|an)\\s+"), "")
}
