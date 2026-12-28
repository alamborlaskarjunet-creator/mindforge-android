package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface StudyMaterialDao {
    @Query("SELECT * FROM study_materials ORDER BY lastOpenedAt DESC")
    fun observeAll(): Flow<List<StudyMaterial>>

    @Query("SELECT * FROM study_materials WHERE id = :id")
    fun observeById(id: Long): Flow<StudyMaterial?>

    @Query("SELECT * FROM study_materials WHERE id = :id")
    suspend fun getById(id: Long): StudyMaterial?

    @Query("SELECT * FROM study_materials ORDER BY lastOpenedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<StudyMaterial>>

    @Query("SELECT COUNT(*) FROM study_materials")
    fun observeCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM study_materials WHERE isCompleted = 1")
    fun observeCompletedCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(material: StudyMaterial): Long

    @Update
    suspend fun update(material: StudyMaterial)

    @Query("UPDATE study_materials SET lastOpenedAt = :timestamp WHERE id = :id")
    suspend fun touchLastOpened(id: Long, timestamp: Long = System.currentTimeMillis())

    @Query("UPDATE study_materials SET isCompleted = :completed WHERE id = :id")
    suspend fun setCompleted(id: Long, completed: Boolean)

    @Delete
    suspend fun delete(material: StudyMaterial)

    @Query("DELETE FROM study_materials WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT localFilePath FROM study_materials WHERE localFilePath IS NOT NULL")
    suspend fun getAllFilePaths(): List<String>

    @Query("DELETE FROM study_materials")
    suspend fun deleteAll()
}

@Dao
interface GeneratedNoteDao {
    @Query("SELECT * FROM generated_notes WHERE materialId = :materialId ORDER BY createdAt DESC")
    fun observeForMaterial(materialId: Long): Flow<List<GeneratedNote>>

    @Query("SELECT * FROM generated_notes ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<GeneratedNote>>

    @Query("SELECT COUNT(*) FROM generated_notes")
    fun observeCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(note: GeneratedNote): Long

    @Query("DELETE FROM generated_notes WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM generated_notes")
    suspend fun deleteAll()
}

@Dao
interface QuizDao {
    @Query("SELECT * FROM quizzes ORDER BY createdAt DESC")
    fun observeAllQuizzes(): Flow<List<Quiz>>

    @Query("SELECT * FROM quizzes WHERE id = :id")
    suspend fun getQuizById(id: Long): Quiz?

    @Query("SELECT * FROM quiz_questions WHERE quizId = :quizId ORDER BY orderIndex ASC")
    suspend fun getQuestionsForQuiz(quizId: Long): List<QuizQuestion>

    @Query("SELECT * FROM quiz_attempts ORDER BY completedAt DESC")
    fun observeAllAttempts(): Flow<List<QuizAttempt>>

    @Query("SELECT * FROM quiz_attempts ORDER BY completedAt DESC LIMIT :limit")
    fun observeRecentAttempts(limit: Int): Flow<List<QuizAttempt>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQuiz(quiz: Quiz): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQuestions(questions: List<QuizQuestion>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAttempt(attempt: QuizAttempt): Long

    @Query("DELETE FROM quizzes WHERE id = :id")
    suspend fun deleteQuizById(id: Long)

    @Query("DELETE FROM quizzes")
    suspend fun deleteAllQuizzes()

    @Query("DELETE FROM quiz_attempts")
    suspend fun deleteAllAttempts()
}

@Dao
interface LearningSessionDao {
    @Query("SELECT * FROM learning_sessions ORDER BY completedAt DESC")
    fun observeAll(): Flow<List<LearningSession>>

    @Query("SELECT * FROM learning_sessions WHERE completedAt >= :sinceMillis ORDER BY completedAt DESC")
    fun observeSince(sinceMillis: Long): Flow<List<LearningSession>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(session: LearningSession): Long

    @Query("DELETE FROM learning_sessions")
    suspend fun deleteAll()
}

@Dao
interface KnowledgeMapDao {
    @Query("SELECT * FROM knowledge_maps ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<KnowledgeMap>>

    @Query("SELECT * FROM knowledge_maps WHERE id = :id")
    fun observeById(id: Long): Flow<KnowledgeMap?>

    @Query("SELECT * FROM knowledge_maps WHERE id = :id")
    suspend fun getById(id: Long): KnowledgeMap?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(map: KnowledgeMap): Long

    @Update
    suspend fun update(map: KnowledgeMap)

    @Query("DELETE FROM knowledge_maps WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM knowledge_maps")
    suspend fun deleteAll()
}

@Dao
interface TutorMessageDao {
    @Query("SELECT * FROM tutor_messages ORDER BY createdAt ASC, id ASC")
    fun observeAll(): Flow<List<TutorMessage>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(message: TutorMessage): Long

    @Query("DELETE FROM tutor_messages")
    suspend fun clearHistory()
}
