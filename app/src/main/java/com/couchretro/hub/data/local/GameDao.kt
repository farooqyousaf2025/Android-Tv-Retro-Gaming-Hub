package com.couchretro.hub.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface GameDao {
    @Query("SELECT * FROM games ORDER BY displayName COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<GameEntity>>

    @Query("SELECT * FROM games WHERE platform = :platform ORDER BY displayName COLLATE NOCASE ASC")
    fun observeByPlatform(platform: String): Flow<List<GameEntity>>

    @Query("SELECT * FROM games WHERE favorite = 1 AND hidden = 0 ORDER BY displayName COLLATE NOCASE ASC")
    fun observeFavorites(): Flow<List<GameEntity>>

    @Query(
        "SELECT * FROM games WHERE lastPlayedAt IS NOT NULL AND hidden = 0 " +
            "ORDER BY lastPlayedAt DESC LIMIT :limit",
    )
    fun observeRecentlyPlayed(limit: Int): Flow<List<GameEntity>>

    @Query("SELECT * FROM games WHERE uri = :uri LIMIT 1")
    suspend fun findByUri(uri: String): GameEntity?

    @Query("SELECT * FROM games WHERE sourceTreeUri = :treeUri")
    suspend fun getBySourceTree(treeUri: String): List<GameEntity>

    @Query("SELECT * FROM games")
    suspend fun getAll(): List<GameEntity>

    @Query("SELECT platform, COUNT(*) AS gameCount FROM games WHERE hidden = 0 GROUP BY platform")
    fun observePlatformCounts(): Flow<List<PlatformCount>>

    @Upsert
    suspend fun upsertAll(games: List<GameEntity>)

    @Query("UPDATE games SET favorite = :favorite WHERE uri = :uri")
    suspend fun updateFavorite(uri: String, favorite: Boolean)

    @Query("UPDATE games SET hidden = :hidden WHERE uri = :uri")
    suspend fun updateHidden(uri: String, hidden: Boolean)

    @Query(
        "UPDATE games SET customTitle = :title, customDescription = :description, " +
            "customReleaseYear = :releaseYear WHERE uri = :uri",
    )
    suspend fun updateMetadataOverrides(
        uri: String,
        title: String?,
        description: String?,
        releaseYear: Int?,
    ): Int

    @Query("UPDATE games SET customCoverFile = :fileName WHERE uri = :uri")
    suspend fun updateCustomCover(uri: String, fileName: String?): Int

    @Query(
        "UPDATE games SET customTitle = NULL, customDescription = NULL, " +
            "customReleaseYear = NULL, customCoverFile = NULL WHERE uri = :uri",
    )
    suspend fun resetMetadataOverrides(uri: String): Int

    @Query("UPDATE games SET lastPlayedAt = :playedAt WHERE uri = :uri")
    suspend fun recordLaunch(uri: String, playedAt: Long)

    @Query(
        "UPDATE games SET lastPlayedAt = :playedAt, " +
            "playTimeMillis = playTimeMillis + :durationMillis WHERE uri = :uri",
    )
    suspend fun recordPlaySession(uri: String, playedAt: Long, durationMillis: Long)

    @Query("DELETE FROM games WHERE sourceTreeUri = :treeUri")
    suspend fun deleteBySourceTree(treeUri: String)

    @Query("DELETE FROM games WHERE uri = :uri")
    suspend fun deleteByUri(uri: String)
}

data class PlatformCount(
    val platform: String,
    val gameCount: Int,
)
