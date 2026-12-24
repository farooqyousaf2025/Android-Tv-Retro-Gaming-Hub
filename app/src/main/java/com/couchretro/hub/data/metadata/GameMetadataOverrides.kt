package com.couchretro.hub.data.metadata

import com.couchretro.hub.data.local.GameEntity

/**
 * User-entered information for one game. Overrides live in their own columns so a
 * rescan or metadata refresh never overwrites them, and clearing an override reveals
 * the scanned or scraped value again.
 */
object GameMetadataOverrides {
    const val MIN_YEAR = 1970
    const val MAX_YEAR = 2100
    const val MAX_TITLE_LENGTH = 120
    const val MAX_DESCRIPTION_LENGTH = 2000

    data class Edits(
        val title: String? = null,
        val description: String? = null,
        val releaseYear: Int? = null,
    )

    sealed interface EditResult {
        data class Valid(val edits: Edits) : EditResult
        data object InvalidYear : EditResult
    }

    sealed interface YearResult {
        data object Blank : YearResult
        data class Valid(val year: Int) : YearResult
        data object Invalid : YearResult
    }

    fun normalizeTitle(raw: String?): String? = normalizeText(raw, MAX_TITLE_LENGTH)

    fun normalizeDescription(raw: String?): String? = normalizeText(raw, MAX_DESCRIPTION_LENGTH)

    fun isValidYear(year: Int): Boolean = year in MIN_YEAR..MAX_YEAR

    fun parseYear(raw: String?): YearResult {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return YearResult.Blank
        val year = text.toIntOrNull() ?: return YearResult.Invalid
        return if (isValidYear(year)) YearResult.Valid(year) else YearResult.Invalid
    }

    /**
     * Turns raw text-field input into normalized edits. Blank fields clear their
     * override, and an out-of-range or non-numeric year rejects the whole edit so
     * nothing is saved half-validated.
     */
    fun editsFromRaw(rawTitle: String?, rawDescription: String?, rawYear: String?): EditResult {
        val year = when (val parsed = parseYear(rawYear)) {
            YearResult.Blank -> null
            YearResult.Invalid -> return EditResult.InvalidYear
            is YearResult.Valid -> parsed.year
        }
        return EditResult.Valid(
            Edits(
                title = normalizeTitle(rawTitle),
                description = normalizeDescription(rawDescription),
                releaseYear = year,
            ),
        )
    }

    private fun normalizeText(raw: String?, maxLength: Int): String? =
        raw?.trim()?.takeIf { it.isNotEmpty() }?.take(maxLength)
}

/** Title shown in shelves, search, and details, preferring the user's override. */
val GameEntity.effectiveTitle: String
    get() = GameMetadataOverrides.normalizeTitle(customTitle) ?: displayName

/** Description shown in details, preferring the user's override. */
val GameEntity.effectiveDescription: String?
    get() = GameMetadataOverrides.normalizeDescription(customDescription)
        ?: description?.takeIf { it.isNotBlank() }

/** Release year shown in details, preferring the user's override. */
val GameEntity.effectiveReleaseYear: Int?
    get() = customReleaseYear?.takeIf(GameMetadataOverrides::isValidYear) ?: releaseYear

/** True when the user changed anything shown on the details screen. */
val GameEntity.hasMetadataOverrides: Boolean
    get() = GameMetadataOverrides.normalizeTitle(customTitle) != null ||
        GameMetadataOverrides.normalizeDescription(customDescription) != null ||
        customReleaseYear?.let(GameMetadataOverrides::isValidYear) == true ||
        !customCoverFile.isNullOrBlank()

/** Artwork that will actually be shown: a custom cover wins over scraped art. */
val GameEntity.hasArtwork: Boolean
    get() = !customCoverFile.isNullOrBlank() || !coverUrl.isNullOrBlank()
