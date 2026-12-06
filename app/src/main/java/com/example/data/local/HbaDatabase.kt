package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ConversationEntity::class,
        MessageEntity::class,
        ProviderEntity::class,
        ModelEntity::class,
        UsageRecordEntity::class,
        AgentLogEntity::class,
        CustomToolEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class HbaDatabase : RoomDatabase() {
    abstract fun appDao(): AppDao

    companion object {
        // Explicit migration placeholder for future schema upgrades without losing conversations
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Additive migrations preserve user chat history
            }
        }

        fun create(context: Context): HbaDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                HbaDatabase::class.java,
                "hba_persian_ai.db"
            )
                .addMigrations(MIGRATION_1_2)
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
