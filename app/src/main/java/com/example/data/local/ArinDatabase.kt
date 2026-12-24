package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        UserAccountEntity::class,
        ChatMessageEntity::class,
        UserMemoryEntity::class,
        CharacterSettingsEntity::class,
        LearnedKnowledgeEntity::class,
        BrainModuleEntity::class,
        KnowledgeEntryEntity::class,
        PluginItemEntity::class,
        DiagnosisLogEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class ArinDatabase : RoomDatabase() {
    abstract fun arinDao(): ArinDao

    companion object {
        @Volatile
        private var INSTANCE: ArinDatabase? = null

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE chat_messages ADD COLUMN attachmentSummary TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE chat_messages ADD COLUMN mciTraceSummary TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE chat_messages ADD COLUMN isCompressed INTEGER NOT NULL DEFAULT 0")

                db.execSQL("ALTER TABLE user_memories ADD COLUMN priority INTEGER NOT NULL DEFAULT 3")
                db.execSQL("ALTER TABLE user_memories ADD COLUMN sourceType TEXT NOT NULL DEFAULT 'chat'")
                db.execSQL("ALTER TABLE user_memories ADD COLUMN isCompressed INTEGER NOT NULL DEFAULT 0")

                db.execSQL("ALTER TABLE character_settings ADD COLUMN speechPauseMs INTEGER NOT NULL DEFAULT 220")
                db.execSQL("ALTER TABLE character_settings ADD COLUMN internetSearchEnabled INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE character_settings ADD COLUMN autoBackupEnabled INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE character_settings ADD COLUMN encryptBackups INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE character_settings ADD COLUMN humorLevel REAL NOT NULL DEFAULT 0.55")
                db.execSQL("ALTER TABLE character_settings ADD COLUMN politenessLevel REAL NOT NULL DEFAULT 0.85")

                db.execSQL("ALTER TABLE learned_knowledge ADD COLUMN sourceType TEXT NOT NULL DEFAULT 'chat'")
                db.execSQL("ALTER TABLE learned_knowledge ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS brain_modules (
                        userId TEXT NOT NULL,
                        moduleId INTEGER NOT NULL,
                        name TEXT NOT NULL,
                        category TEXT NOT NULL,
                        description TEXT NOT NULL,
                        customPromptRule TEXT NOT NULL,
                        enabled INTEGER NOT NULL,
                        isCustom INTEGER NOT NULL,
                        version INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        PRIMARY KEY(userId, moduleId)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS knowledge_entries (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        userId TEXT NOT NULL,
                        domain TEXT NOT NULL,
                        title TEXT NOT NULL,
                        content TEXT NOT NULL,
                        source TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS plugin_items (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        userId TEXT NOT NULL,
                        type TEXT NOT NULL,
                        title TEXT NOT NULL,
                        content TEXT NOT NULL,
                        scheduleText TEXT NOT NULL,
                        isDone INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS diagnosis_logs (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        userId TEXT NOT NULL,
                        summary TEXT NOT NULL,
                        healthy INTEGER NOT NULL,
                        detailsJson TEXT NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE character_settings ADD COLUMN voiceVolume REAL NOT NULL DEFAULT 1.0")
                db.execSQL("ALTER TABLE character_settings ADD COLUMN voiceProfileName TEXT NOT NULL DEFAULT 'Arin Voice'")
                db.execSQL("ALTER TABLE character_settings ADD COLUMN autoDiagnosisEnabled INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE character_settings ADD COLUMN autoUpdateEnabled INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE character_settings ADD COLUMN autoOptimizationEnabled INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE character_settings ADD COLUMN autoEvolutionEnabled INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE character_settings ADD COLUMN serverHubSyncEnabled INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE character_settings ADD COLUMN uiAccentStyle TEXT NOT NULL DEFAULT 'COSMIC_NEON'")
            }
        }

        fun getInstance(context: Context): ArinDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ArinDatabase::class.java,
                    "arin_ultimate_db"
                )
                    .addMigrations(MIGRATION_3_4, MIGRATION_4_5)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
