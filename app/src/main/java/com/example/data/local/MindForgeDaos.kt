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
    @Query("SELECT * FROM study_materials ORDER BY isPinned DESC, lastOpenedAt DESC")
    fun observeAll(): Flow<List<StudyMaterial>>

    @Query("SELECT * FROM study_materials WHERE id = :id")
    fun observeById(id: Long): Flow<StudyMaterial?>

    @Query("SELECT * FROM study_materials WHERE id = :id")
    suspend fun getById(id: Long): StudyMaterial?

    @Query("SELECT * FROM study_materials ORDER BY isPinned DESC, lastOpenedAt DESC LIMIT :limit")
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

    @Query("UPDATE study_materials SET title = :title WHERE id = :id")
    suspend fun rename(id: Long, title: String)

    @Query("UPDATE study_materials SET isPinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean)

    @Query("UPDATE study_materials SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Query("UPDATE study_materials SET folder = :folder, tags = :tags WHERE id = :id")
    suspend fun updateOrganization(id: Long, folder: String, tags: String)

    @Query(
        "SELECT * FROM study_materials WHERE title LIKE '%' || :q || '%' " +
            "OR textContent LIKE '%' || :q || '%' OR subject LIKE '%' || :q || '%' " +
            "OR folder LIKE '%' || :q || '%' OR tags LIKE '%' || :q || '%' " +
            "ORDER BY isPinned DESC, lastOpenedAt DESC LIMIT 30"
    )
    suspend fun search(q: String): List<StudyMaterial>

    @Delete
    suspend fun delete(material: StudyMaterial)

    @Query("DELETE FROM study_materials WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM study_materials")
    suspend fun deleteAll()
}

@Dao
interface GeneratedNoteDao {
    @Query("SELECT * FROM generated_notes WHERE materialId = :materialId ORDER BY isPinned DESC, updatedAt DESC, createdAt DESC")
    fun observeForMaterial(materialId: Long): Flow<List<GeneratedNote>>

    @Query("SELECT * FROM generated_notes ORDER BY isPinned DESC, updatedAt DESC, createdAt DESC")
    fun observeAll(): Flow<List<GeneratedNote>>

    @Query("SELECT * FROM generated_notes WHERE id = :id")
    suspend fun getById(id: Long): GeneratedNote?

    @Query("SELECT COUNT(*) FROM generated_notes")
    fun observeCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(note: GeneratedNote): Long

    @Update
    suspend fun update(note: GeneratedNote)

    @Query("UPDATE generated_notes SET isPinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean)

    @Query("UPDATE generated_notes SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Query(
        "SELECT * FROM generated_notes WHERE title LIKE '%' || :q || '%' " +
            "OR content LIKE '%' || :q || '%' OR folder LIKE '%' || :q || '%' " +
            "OR tags LIKE '%' || :q || '%' ORDER BY isPinned DESC, updatedAt DESC LIMIT 30"
    )
    suspend fun search(q: String): List<GeneratedNote>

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

    @Query(
        "SELECT * FROM quiz_attempts WHERE quizTitle LIKE '%' || :q || '%' " +
            "OR subject LIKE '%' || :q || '%' ORDER BY completedAt DESC LIMIT 20"
    )
    suspend fun searchAttempts(q: String): List<QuizAttempt>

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

    @Query("SELECT * FROM tutor_messages WHERE LOWER(subject) = LOWER(:subject) ORDER BY createdAt ASC, id ASC")
    fun observeBySubject(subject: String): Flow<List<TutorMessage>>

    @Query("SELECT * FROM tutor_messages WHERE LOWER(subject) = LOWER(:subject) ORDER BY createdAt ASC, id ASC")
    suspend fun getBySubject(subject: String): List<TutorMessage>

    @Query(
        "SELECT * FROM tutor_messages WHERE content LIKE '%' || :q || '%' " +
            "OR subject LIKE '%' || :q || '%' ORDER BY createdAt DESC LIMIT 20"
    )
    suspend fun search(q: String): List<TutorMessage>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(message: TutorMessage): Long

    @Query("DELETE FROM tutor_messages WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM tutor_messages WHERE LOWER(subject) = LOWER(:subject)")
    suspend fun clearHistoryForSubject(subject: String)

    @Query("DELETE FROM tutor_messages")
    suspend fun clearHistory()
}

@Dao
interface SearchHistoryDao {
    @Query("SELECT * FROM search_history ORDER BY searchedAt DESC LIMIT 10")
    fun observeRecent(): Flow<List<SearchHistoryEntry>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: SearchHistoryEntry)

    @Query("DELETE FROM search_history")
    suspend fun clear()
}

@Dao
interface FolderDao {
    @Query("SELECT * FROM folders ORDER BY name ASC")
    fun observeAll(): Flow<List<FolderEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(folder: FolderEntity)

    @Query("DELETE FROM folders WHERE name = :name")
    suspend fun delete(name: String)

    @Query("DELETE FROM folders")
    suspend fun deleteAll()
}
