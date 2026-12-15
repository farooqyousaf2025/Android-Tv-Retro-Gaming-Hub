package com.couchretro.hub.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [GameEntity::class, FolderEntity::class],
    version = 3,
    exportSchema = false,
)
abstract class LibraryDatabase : RoomDatabase() {
    abstract fun gameDao(): GameDao
    abstract fun folderDao(): FolderDao

    companion object {
        fun create(context: Context): LibraryDatabase = Room.databaseBuilder(
            context.applicationContext,
            LibraryDatabase::class.java,
            "couchretro.db",
        ).addMigrations(MIGRATION_1_2, MIGRATION_2_3).build()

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
