package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        StudyMaterial::class,
        GeneratedNote::class,
        Quiz::class,
        QuizQuestion::class,
        QuizAttempt::class,
        LearningSession::class,
        KnowledgeMap::class,
        TutorMessage::class,
        SearchHistoryEntry::class,
        FolderEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class MindForgeDatabase : RoomDatabase() {
    abstract fun studyMaterialDao(): StudyMaterialDao
    abstract fun generatedNoteDao(): GeneratedNoteDao
    abstract fun quizDao(): QuizDao
    abstract fun learningSessionDao(): LearningSessionDao
    abstract fun knowledgeMapDao(): KnowledgeMapDao
    abstract fun tutorMessageDao(): TutorMessageDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun folderDao(): FolderDao

    companion object {
        /**
         * Non-destructive migration from v1 to v2 preserving all existing user study data.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE study_materials ADD COLUMN isPinned INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE study_materials ADD COLUMN isFavorite INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE study_materials ADD COLUMN folder TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE study_materials ADD COLUMN tags TEXT NOT NULL DEFAULT ''")

                db.execSQL("ALTER TABLE generated_notes ADD COLUMN isPinned INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE generated_notes ADD COLUMN isFavorite INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE generated_notes ADD COLUMN folder TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE generated_notes ADD COLUMN tags TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE generated_notes ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE generated_notes SET updatedAt = createdAt WHERE updatedAt = 0")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS search_history (" +
                        "query TEXT NOT NULL PRIMARY KEY, " +
                        "searchedAt INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS folders (" +
                        "name TEXT NOT NULL PRIMARY KEY, " +
                        "createdAt INTEGER NOT NULL)"
                )
            }
        }

        /**
         * Non-destructive migration from v2 to v3 adding attachment metadata to tutor messages.
         */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tutor_messages ADD COLUMN attachmentsJson TEXT NOT NULL DEFAULT '[]'")
            }
        }

        @Volatile
        private var INSTANCE: MindForgeDatabase? = null

        fun getInstance(context: Context): MindForgeDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MindForgeDatabase::class.java,
                    "mindforge_database.db",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
