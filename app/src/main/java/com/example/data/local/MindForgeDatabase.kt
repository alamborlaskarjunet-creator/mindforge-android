package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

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
    ],
    version = 1,
    exportSchema = false,
)
abstract class MindForgeDatabase : RoomDatabase() {
    abstract fun studyMaterialDao(): StudyMaterialDao
    abstract fun generatedNoteDao(): GeneratedNoteDao
    abstract fun quizDao(): QuizDao
    abstract fun learningSessionDao(): LearningSessionDao
    abstract fun knowledgeMapDao(): KnowledgeMapDao
    abstract fun tutorMessageDao(): TutorMessageDao

    companion object {
        @Volatile
        private var INSTANCE: MindForgeDatabase? = null

        fun getInstance(context: Context): MindForgeDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MindForgeDatabase::class.java,
                    "mindforge_database.db",
                ).build().also { INSTANCE = it }
            }
        }
    }
}
