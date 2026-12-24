package com.couchretro.hub.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** A user-made shelf. [sortOrder] is the display order on Home and in Collections. */
@Entity(tableName = "collections")
data class CollectionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val pinned: Boolean = false,
    val sortOrder: Int = 0,
    val createdAt: Long = 0L,
)

/** Membership of one game in one collection, ordered by [position] inside it. */
@Entity(
    tableName = "collection_games",
    primaryKeys = ["collectionId", "gameUri"],
    indices = [Index(value = ["gameUri"])],
)
data class CollectionGameEntity(
    val collectionId: Long,
    val gameUri: String,
    val position: Int = 0,
    val addedAt: Long = 0L,
)
