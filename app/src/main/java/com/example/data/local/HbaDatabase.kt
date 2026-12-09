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
        ContentReportEntity::class,
        SearchEngineEntity::class,
    ],
    version = 5,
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

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `content_reports` (
                        `id` TEXT NOT NULL,
                        `messageId` TEXT NOT NULL,
                        `conversationId` TEXT,
                        `reportedContent` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `userExplanation` TEXT,
                        `timestampMs` INTEGER NOT NULL,
                        `timestampIso` TEXT NOT NULL,
                        `appVersion` TEXT NOT NULL,
                        `providerId` TEXT,
                        `providerName` TEXT,
                        `modelId` TEXT,
                        `submissionStatus` TEXT NOT NULL,
                        `endpointUsed` TEXT,
                        `errorMessage` TEXT,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_content_reports_messageId` ON `content_reports` (`messageId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_content_reports_timestampMs` ON `content_reports` (`timestampMs`)")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `search_engines` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `isBuiltIn` INTEGER NOT NULL,
                        `adapterKind` TEXT NOT NULL,
                        `legacyEngineId` TEXT,
                        `baseUrl` TEXT NOT NULL,
                        `searchUrlTemplate` TEXT NOT NULL,
                        `httpMethod` TEXT NOT NULL,
                        `queryParamName` TEXT NOT NULL,
                        `customHeadersJson` TEXT NOT NULL,
                        `requestBodyTemplate` TEXT NOT NULL,
                        `authType` TEXT NOT NULL,
                        `authHeaderName` TEXT NOT NULL,
                        `authQueryParamName` TEXT NOT NULL,
                        `requiresApiKey` INTEGER NOT NULL,
                        `requiresSecondaryId` INTEGER NOT NULL,
                        `responseFormat` TEXT NOT NULL,
                        `resultsJsonPath` TEXT NOT NULL,
                        `resultsHtmlSelector` TEXT NOT NULL,
                        `titleField` TEXT NOT NULL,
                        `urlField` TEXT NOT NULL,
                        `snippetField` TEXT NOT NULL,
                        `publishedDateField` TEXT NOT NULL,
                        `isEnabled` INTEGER NOT NULL,
                        `isDefault` INTEGER NOT NULL,
                        `priority` INTEGER NOT NULL,
                        `timeoutSeconds` INTEGER NOT NULL,
                        `maxRetries` INTEGER NOT NULL,
                        `maxResults` INTEGER NOT NULL,
                        `languageCode` TEXT NOT NULL,
                        `lastTestStatus` TEXT NOT NULL,
                        `lastTestHttpCode` INTEGER,
                        `lastTestError` TEXT,
                        `lastTestedAtMs` INTEGER,
                        `createdAtMs` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_search_engines_priority` ON `search_engines` (`priority`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_search_engines_isBuiltIn` ON `search_engines` (`isBuiltIn`)")
            }
        }

        fun create(context: Context): HbaDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                HbaDatabase::class.java,
                "hba_persian_ai.db"
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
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
