package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class MaterialSourceType {
    TEXT, FILE, PDF
}

enum class NoteCategory(val label: String) {
    SUMMARY("Summary"),
    DETAILED("Detailed Notes"),
    DEFINITIONS("Definitions"),
    FORMULAS("Formulas"),
    KEY_POINTS("Key Points"),
    REVISION_NOTES("Revision"),
    QA_CARDS("Q&A Cards"),
}

enum class ExplanationLevel(val label: String, val guidance: String) {
    BEGINNER("Beginner", "Use simple everyday language, analogies, and gentle step-by-step scaffolding."),
    INTERMEDIATE("Intermediate", "Balance intuition with formal definitions, clear derivations, and worked examples."),
    ADVANCED("Advanced", "Use rigorous academic precision, derivations, edge cases, and deeper theoretical links."),
}

enum class QuizDifficulty(val label: String) {
    EASY("Easy"),
    MEDIUM("Medium"),
    HARD("Hard"),
}

enum class QuestionType(val label: String) {
    MULTIPLE_CHOICE("Multiple Choice"),
    TRUE_FALSE("True / False"),
}

enum class SortOrder(val label: String) {
    NEWEST("Newest"),
    OLDEST("Oldest"),
    ALPHABETICAL("A–Z"),
}

@Entity(tableName = "study_materials")
data class StudyMaterial(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val subject: String,
    val sourceType: String,
    val textContent: String,
    val localFilePath: String? = null,
    val fileMimeType: String? = null,
    val pageCount: Int = 0,
    val characterCount: Int = 0,
    val isCompleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val lastOpenedAt: Long = System.currentTimeMillis(),
    // v2 columns
    val isPinned: Boolean = false,
    val isFavorite: Boolean = false,
    val folder: String = "",
    val tags: String = "",
)

@Entity(
    tableName = "generated_notes",
    foreignKeys = [
        ForeignKey(
            entity = StudyMaterial::class,
            parentColumns = ["id"],
            childColumns = ["materialId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [Index("materialId")],
)
data class GeneratedNote(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val materialId: Long,
    val category: String,
    val title: String,
    val content: String,
    val sourceGrounded: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    // v2 columns
    val isPinned: Boolean = false,
    val isFavorite: Boolean = false,
    val folder: String = "",
    val tags: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "quizzes",
    foreignKeys = [
        ForeignKey(
            entity = StudyMaterial::class,
            parentColumns = ["id"],
            childColumns = ["materialId"],
            onDelete = ForeignKey.SET_NULL,
        )
    ],
    indices = [Index("materialId")],
)
data class Quiz(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val materialId: Long?,
    val title: String,
    val subject: String,
    val difficulty: String,
    val questionCount: Int,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "quiz_questions",
    foreignKeys = [
        ForeignKey(
            entity = Quiz::class,
            parentColumns = ["id"],
            childColumns = ["quizId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [Index("quizId")],
)
data class QuizQuestion(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val quizId: Long,
    val orderIndex: Int,
    val questionText: String,
    val type: String,
    val optionsJson: String,
    val correctIndex: Int,
    val explanation: String,
    val topicTag: String,
)

@Entity(
    tableName = "quiz_attempts",
    foreignKeys = [
        ForeignKey(
            entity = Quiz::class,
            parentColumns = ["id"],
            childColumns = ["quizId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [Index("quizId")],
)
data class QuizAttempt(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val quizId: Long,
    val quizTitle: String,
    val subject: String,
    val difficulty: String,
    val correctCount: Int,
    val totalCount: Int,
    val scorePercent: Int,
    val weakTopicsJson: String,
    val completedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "learning_sessions")
data class LearningSession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val activityType: String,
    val subject: String,
    val title: String,
    val durationMinutes: Int,
    val completedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "knowledge_maps",
    foreignKeys = [
        ForeignKey(
            entity = StudyMaterial::class,
            parentColumns = ["id"],
            childColumns = ["materialId"],
            onDelete = ForeignKey.SET_NULL,
        )
    ],
    indices = [Index("materialId")],
)
data class KnowledgeMap(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val materialId: Long?,
    val title: String,
    val subject: String,
    val nodesJson: String,
    val edgesJson: String,
    val updatedAt: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "tutor_messages")
data class TutorMessage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val role: String,
    val content: String,
    val subject: String,
    val level: String,
    val createdAt: Long = System.currentTimeMillis(),
    // v3 column: persisted attachment metadata scoped to this message
    val attachmentsJson: String = "[]",
)

@Entity(tableName = "search_history")
data class SearchHistoryEntry(
    @PrimaryKey val query: String,
    val searchedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "folders")
data class FolderEntity(
    @PrimaryKey val name: String,
    val createdAt: Long = System.currentTimeMillis(),
)

data class ConceptNode(
    val id: String,
    val label: String,
    val summary: String,
    val x: Float,
    val y: Float,
    val colorGroup: Int = 0,
)

data class ConceptEdge(
    val fromId: String,
    val toId: String,
    val relation: String,
)
