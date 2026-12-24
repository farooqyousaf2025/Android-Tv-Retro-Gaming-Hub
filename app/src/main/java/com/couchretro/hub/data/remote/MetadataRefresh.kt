package com.couchretro.hub.data.remote

import com.couchretro.hub.data.local.GameEntity
import com.couchretro.hub.data.metadata.hasArtwork

/**
 * Applies a lookup result on top of a stored game without discarding better data.
 * The attempt is always stamped so automatic rescans back off, while a lookup that
 * found nothing leaves the existing artwork and details untouched.
 */
fun GameEntity.withScrapedMetadata(scraped: ScrapedMetadata, now: Long): GameEntity =
    copy(
        coverUrl = scraped.coverUrl ?: coverUrl,
        description = scraped.description ?: description,
        releaseYear = scraped.releaseYear ?: releaseYear,
        metadataUpdatedAt = now,
        metadataSource = metadataSource ?: scraped.coverUrl?.let { "Libretro" },
    )

/**
 * Games that still have no artwork and are eligible for a bulk lookup. A game
 * with a user-chosen cover already has artwork, even without a scraped cover URL.
 */
fun List<GameEntity>.missingArtwork(): List<GameEntity> =
    filter { !it.hasArtwork }
