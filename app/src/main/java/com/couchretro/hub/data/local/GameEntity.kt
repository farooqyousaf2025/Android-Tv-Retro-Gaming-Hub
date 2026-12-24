package com.couchretro.hub.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "games",
    indices = [
        Index(value = ["uri"], unique = true),
        Index(value = ["platform"]),
        Index(value = ["favorite"]),
        Index(value = ["sourceTreeUri"]),
    ],
)
data class GameEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val uri: String,
    val sourceTreeUri: String,
    val relativePath: String,
    val fileName: String,
    val displayName: String,
    val platform: String,
    val fileSize: Long,
    val lastModified: Long,
    val crc32: String?,
    val coverUrl: String?,
    val description: String?,
    val releaseYear: Int?,
    @ColumnInfo(defaultValue = "0")
    val favorite: Boolean = false,
    val lastPlayedAt: Long?,
    @ColumnInfo(defaultValue = "0")
    val playTimeMillis: Long = 0,
    val metadataUpdatedAt: Long?,
    /** Where the scraped metadata came from, for the details screen. */
    val metadataSource: String? = null,
    val addedAt: Long = System.currentTimeMillis(),
    /** User asked to keep this file out of shelves, search, and normal filters. */
    @ColumnInfo(defaultValue = "0")
    val hidden: Boolean = false,
    /** User-entered title; null or blank falls back to [displayName]. */
    val customTitle: String? = null,
    /** User-entered description; null or blank falls back to the scraped one. */
    val customDescription: String? = null,
    /** User-entered release year; null falls back to [releaseYear]. */
    val customReleaseYear: Int? = null,
    /** File name under the app's private custom-covers folder; wins over [coverUrl]. */
    val customCoverFile: String? = null,
)
