package com.couchretro.hub.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "folders")
data class FolderEntity(
    @PrimaryKey
    val uri: String,
    val displayName: String,
    val addedAt: Long = System.currentTimeMillis(),
    val sourceType: String = "tree",
)
