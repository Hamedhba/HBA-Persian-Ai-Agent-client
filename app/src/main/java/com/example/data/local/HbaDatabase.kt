package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ProjectEntity::class,
        ConversationEntity::class,
        MessageEntity::class,
        ProviderEntity::class,
        ModelEntity::class,
        UsageRecordEntity::class,
        AgentLogEntity::class,
        CustomToolEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class HbaDatabase : RoomDatabase() {
    abstract fun appDao(): AppDao

    companion object {
        // Explicit migrations preserving existing user chat history
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `projects` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `description` TEXT NOT NULL, `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))"
                )
                db.execSQL("ALTER TABLE `conversations` ADD COLUMN `projectId` TEXT")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `messages` ADD COLUMN `citationsJson` TEXT NOT NULL DEFAULT '[]'")
                db.execSQL("ALTER TABLE `messages` ADD COLUMN `searchMetaJson` TEXT")
                db.execSQL("ALTER TABLE `messages` ADD COLUMN `timeContextJson` TEXT")
                db.execSQL("ALTER TABLE `messages` ADD COLUMN `reasoningMetaJson` TEXT")
            }
        }

        fun create(context: Context): HbaDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                HbaDatabase::class.java,
                "hba_persian_ai.db"
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()

        fun createInMemory(context: Context): HbaDatabase =
            Room.inMemoryDatabaseBuilder(
                context.applicationContext,
                HbaDatabase::class.java
            )
                .allowMainThreadQueries()
                .build()
    }
}
