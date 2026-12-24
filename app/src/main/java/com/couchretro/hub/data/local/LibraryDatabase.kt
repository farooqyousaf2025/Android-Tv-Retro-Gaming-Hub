package com.couchretro.hub.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        GameEntity::class,
        FolderEntity::class,
        CollectionEntity::class,
        CollectionGameEntity::class,
    ],
    version = 6,
    exportSchema = false,
)
abstract class LibraryDatabase : RoomDatabase() {
    abstract fun gameDao(): GameDao
    abstract fun folderDao(): FolderDao
    abstract fun collectionDao(): CollectionDao

    companion object {
        fun create(context: Context): LibraryDatabase = Room.databaseBuilder(
            context.applicationContext,
            LibraryDatabase::class.java,
            "couchretro.db",
        ).addMigrations(
            MIGRATION_1_2,
            MIGRATION_2_3,
            MIGRATION_3_4,
            MIGRATION_4_5,
            MIGRATION_5_6,
        ).build()

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "CREATE TABLE IF NOT EXISTS `collections` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`pinned` INTEGER NOT NULL, " +
                        "`sortOrder` INTEGER NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL)",
                )
                database.execSQL(
                    "CREATE TABLE IF NOT EXISTS `collection_games` (" +
                        "`collectionId` INTEGER NOT NULL, " +
                        "`gameUri` TEXT NOT NULL, " +
                        "`position` INTEGER NOT NULL, " +
                        "`addedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`collectionId`, `gameUri`))",
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_collection_games_gameUri` " +
                        "ON `collection_games` (`gameUri`)",
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE games ADD COLUMN customTitle TEXT")
                database.execSQL("ALTER TABLE games ADD COLUMN customDescription TEXT")
                database.execSQL("ALTER TABLE games ADD COLUMN customReleaseYear INTEGER")
                database.execSQL("ALTER TABLE games ADD COLUMN customCoverFile TEXT")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE games ADD COLUMN hidden INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE games ADD COLUMN metadataSource TEXT")
            }
        }

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "ALTER TABLE folders ADD COLUMN sourceType TEXT NOT NULL DEFAULT 'tree'",
                )
            }
        }
    }
}
