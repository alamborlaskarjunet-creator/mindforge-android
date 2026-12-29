package com.example.data.ai

import com.example.data.local.ConceptEdge
import com.example.data.local.ConceptNode
import com.example.data.local.ExplanationLevel
import com.example.data.local.NoteCategory
import com.example.data.local.QuestionType
import com.example.data.local.QuizDifficulty
import com.example.data.local.StudyMaterial
import com.example.data.local.TutorMessage
import com.example.data.tutor.TutorAttachmentPayload
import kotlinx.coroutines.flow.Flow

data class QuizQuestionDraft(
    val questionText: String,
    val type: QuestionType,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String,
    val topicTag: String,
)

data class GeneratedQuizDraft(
    val title: String,
    val questions: List<QuizQuestionDraft>,
)

data class GeneratedConceptMapDraft(
    val title: String,
    val nodes: List<ConceptNode>,
    val edges: List<ConceptEdge>,
)

/**
 * Provider-agnostic AI service contract so the underlying LLM backend can be swapped
 * without modifying repositories, ViewModels, or Compose screens.
 */
interface AiStudyService {
    /**
     * Streams grounded ForgeNotes content strictly based on the supplied study material.
     */
    fun streamStudyNote(
        material: StudyMaterial,
        pdfBytes: ByteArray?,
        category: NoteCategory,
    ): Flow<String>

    /**
     * Streams an interactive academic AI Tutor reply with subject-isolated history and optional attachments.
     */
    fun streamTutorReply(
        history: List<TutorMessage>,
        question: String,
        subject: String,
        level: ExplanationLevel,
        attachments: List<TutorAttachmentPayload> = emptyList(),
    ): Flow<String>

    /**
     * Generates a structured quiz strictly grounded in the supplied study material or topic.
     */
    suspend fun generateQuiz(
        material: StudyMaterial?,
        pdfBytes: ByteArray?,
        subject: String,
        difficulty: QuizDifficulty,
        questionCount: Int,
        includeMultipleChoice: Boolean,
        includeTrueFalse: Boolean,
    ): GeneratedQuizDraft

    /**
     * Generates suggested concept nodes and relationships from a study material.
     */
    suspend fun generateConceptMap(
        material: StudyMaterial,
        pdfBytes: ByteArray?,
    ): GeneratedConceptMapDraft
}
