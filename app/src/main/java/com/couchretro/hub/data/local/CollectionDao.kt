package com.couchretro.hub.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CollectionDao {
    @Query("SELECT * FROM collections ORDER BY sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<CollectionEntity>>

    @Query("SELECT * FROM collection_games ORDER BY collectionId ASC, position ASC, addedAt ASC")
    fun observeMemberships(): Flow<List<CollectionGameEntity>>

    @Query("SELECT * FROM collections ORDER BY sortOrder ASC, id ASC")
    suspend fun getAll(): List<CollectionEntity>

    @Query("SELECT * FROM collections WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): CollectionEntity?

    @Query("SELECT * FROM collections WHERE LOWER(name) = LOWER(:name) LIMIT 1")
    suspend fun findByName(name: String): CollectionEntity?

    @Insert
    suspend fun insert(collection: CollectionEntity): Long

    @Update
    suspend fun update(collection: CollectionEntity)

    @Query("DELETE FROM collections WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT * FROM collection_games WHERE collectionId = :collectionId ORDER BY position ASC, addedAt ASC")
    suspend fun getMembers(collectionId: Long): List<CollectionGameEntity>

    @Query("SELECT * FROM collection_games ORDER BY collectionId ASC, position ASC, addedAt ASC")
    suspend fun getAllMemberships(): List<CollectionGameEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMembership(membership: CollectionGameEntity): Long

    @Query("DELETE FROM collection_games WHERE collectionId = :collectionId AND gameUri = :gameUri")
    suspend fun deleteMembership(collectionId: Long, gameUri: String): Int

    @Query("DELETE FROM collection_games WHERE collectionId = :collectionId")
    suspend fun deleteMembershipsForCollection(collectionId: Long)

    @Query("DELETE FROM collection_games WHERE gameUri = :gameUri")
    suspend fun deleteMembershipsForGame(gameUri: String)

    @Query("UPDATE collection_games SET position = :position WHERE collectionId = :collectionId AND gameUri = :gameUri")
    suspend fun updateMembershipPosition(collectionId: Long, gameUri: String, position: Int)
}
