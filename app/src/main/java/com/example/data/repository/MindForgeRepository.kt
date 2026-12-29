package com.example.data.repository

import android.net.Uri
import com.example.data.ai.AiStudyService
import com.example.data.ai.GeneratedConceptMapDraft
import com.example.data.local.ConceptEdge
import com.example.data.local.ConceptNode
import com.example.data.local.ExplanationLevel
import com.example.data.local.FolderEntity
import com.example.data.local.GeneratedNote
import com.example.data.local.KnowledgeMap
import com.example.data.local.LearningSession
import com.example.data.local.MaterialSourceType
import com.example.data.local.MindForgeDatabase
import com.example.data.local.NoteCategory
import com.example.data.local.Quiz
import com.example.data.local.QuizAttempt
import com.example.data.local.QuizDifficulty
import com.example.data.local.QuizQuestion
import com.example.data.local.SearchHistoryEntry
import com.example.data.local.StudyMaterial
import com.example.data.local.TutorMessage
import com.example.data.pdf.DocumentImporter
import com.example.data.tutor.TutorAttachment
import com.example.data.tutor.TutorAttachmentManager
import com.example.data.tutor.TutorAttachmentPayload
import com.example.data.tutor.decodeTutorAttachments
import com.example.data.tutor.encodeTutorAttachments
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

data class GlobalSearchResults(
    val query: String = "",
    val materials: List<StudyMaterial> = emptyList(),
    val notes: List<GeneratedNote> = emptyList(),
    val attempts: List<QuizAttempt> = emptyList(),
    val tutorMessages: List<TutorMessage> = emptyList(),
) {
    val totalCount: Int
        get() = materials.size + notes.size + attempts.size + tutorMessages.size
}

class MindForgeRepository(
    private val db: MindForgeDatabase,
    private val importer: DocumentImporter,
    private val aiService: AiStudyService,
    val tutorAttachments: TutorAttachmentManager? = null,
) {
    private val materialDao = db.studyMaterialDao()
    private val noteDao = db.generatedNoteDao()
    private val quizDao = db.quizDao()
    private val sessionDao = db.learningSessionDao()
    private val mapDao = db.knowledgeMapDao()
    private val tutorDao = db.tutorMessageDao()
    private val searchHistoryDao = db.searchHistoryDao()
    private val folderDao = db.folderDao()

    val allMaterials: Flow<List<StudyMaterial>> = materialDao.observeAll()
    val recentMaterials: Flow<List<StudyMaterial>> = materialDao.observeRecent(4)
    val totalMaterialsCount: Flow<Int> = materialDao.observeCount()
    val completedMaterialsCount: Flow<Int> = materialDao.observeCompletedCount()
    val totalNotesCount: Flow<Int> = noteDao.observeCount()
    val allNotes: Flow<List<GeneratedNote>> = noteDao.observeAll()
    val allQuizzes: Flow<List<Quiz>> = quizDao.observeAllQuizzes()
    val allAttempts: Flow<List<QuizAttempt>> = quizDao.observeAllAttempts()
    val allSessions: Flow<List<LearningSession>> = sessionDao.observeAll()
    val allKnowledgeMaps: Flow<List<KnowledgeMap>> = mapDao.observeAll()
    val tutorHistory: Flow<List<TutorMessage>> = tutorDao.observeAll()
    val searchHistory: Flow<List<SearchHistoryEntry>> = searchHistoryDao.observeRecent()
    val folders: Flow<List<FolderEntity>> = folderDao.observeAll()

    fun observeMaterial(id: Long): Flow<StudyMaterial?> = materialDao.observeById(id)
    fun observeNotesForMaterial(materialId: Long): Flow<List<GeneratedNote>> = noteDao.observeForMaterial(materialId)
    fun observeKnowledgeMap(id: Long): Flow<KnowledgeMap?> = mapDao.observeById(id)

    suspend fun getMaterial(id: Long): StudyMaterial? = materialDao.getById(id)
    suspend fun getNote(id: Long): GeneratedNote? = noteDao.getById(id)

    suspend fun touchMaterialOpened(id: Long) = materialDao.touchLastOpened(id)

    suspend fun setMaterialCompleted(id: Long, completed: Boolean, subject: String, title: String) {
        materialDao.setCompleted(id, completed)
        if (completed) {
            recordSession(activityType = "READING", subject = subject, title = title, durationMinutes = 10)
        }
    }

    suspend fun renameMaterial(id: Long, title: String) {
        val cleaned = title.trim().take(100)
        if (cleaned.isNotEmpty()) materialDao.rename(id, cleaned)
    }

    suspend fun setMaterialPinned(id: Long, pinned: Boolean) = materialDao.setPinned(id, pinned)
    suspend fun setMaterialFavorite(id: Long, favorite: Boolean) = materialDao.setFavorite(id, favorite)

    suspend fun updateMaterialOrganization(id: Long, folder: String, tags: String) {
        val f = folder.trim().take(40)
        if (f.isNotEmpty()) folderDao.insert(FolderEntity(f))
        materialDao.updateOrganization(id, f, tags.trim().take(160))
    }

    suspend fun createFolder(name: String) {
        val cleaned = name.trim().take(40)
        if (cleaned.isNotEmpty()) folderDao.insert(FolderEntity(cleaned))
    }

    suspend fun addTextMaterial(title: String, subject: String, content: String, folder: String = "", tags: String = ""): Long {
        val cleaned = content.trim()
        val f = folder.trim().take(40)
        if (f.isNotEmpty()) folderDao.insert(FolderEntity(f))
        val id = materialDao.insert(
            StudyMaterial(
                title = title.trim().ifBlank { "Untitled Study Note" },
                subject = subject,
                sourceType = MaterialSourceType.TEXT.name,
                textContent = cleaned,
                characterCount = cleaned.length,
                pageCount = 1,
                folder = f,
                tags = tags.trim().take(160),
            )
        )
        recordSession("NOTES", subject, "Added: ${title.trim().take(40)}", 3)
        return id
    }

    suspend fun importDocument(uri: Uri, subject: String): Result<Long> {
        val imported = importer.importFromUri(uri).getOrElse { return Result.failure(it) }
        val id = materialDao.insert(
            StudyMaterial(
                title = imported.displayTitle,
                subject = subject,
                sourceType = imported.sourceType.name,
                textContent = imported.textContent,
                localFilePath = imported.localFilePath,
                fileMimeType = imported.mimeType,
                pageCount = imported.pageCount,
                characterCount = imported.textContent.length,
            )
        )
        recordSession("NOTES", subject, "Imported: ${imported.displayTitle.take(36)}", 2)
        return Result.success(id)
    }

    suspend fun deleteMaterial(material: StudyMaterial) {
        importer.deleteLocalFile(material.localFilePath)
        materialDao.delete(material)
    }

    suspend fun saveGeneratedNote(
        materialId: Long,
        category: NoteCategory,
        title: String,
        content: String,
        subject: String,
        sourceGrounded: Boolean = true,
        folder: String = "",
        tags: String = "",
    ): Long {
        val now = System.currentTimeMillis()
        val f = folder.trim().take(40)
        if (f.isNotEmpty()) folderDao.insert(FolderEntity(f))
        val noteId = noteDao.insert(
            GeneratedNote(
                materialId = materialId,
                category = category.name,
                title = title,
                content = content,
                sourceGrounded = sourceGrounded,
                createdAt = now,
                updatedAt = now,
                folder = f,
                tags = tags.trim().take(160),
            )
        )
        recordSession("NOTES", subject, "${category.label}: ${title.take(32)}", 5)
        return noteId
    }

    suspend fun updateNote(note: GeneratedNote) {
        val f = note.folder.trim().take(40)
        if (f.isNotEmpty()) folderDao.insert(FolderEntity(f))
        noteDao.update(note.copy(folder = f, updatedAt = System.currentTimeMillis()))
    }

    suspend fun setNotePinned(id: Long, pinned: Boolean) = noteDao.setPinned(id, pinned)
    suspend fun setNoteFavorite(id: Long, favorite: Boolean) = noteDao.setFavorite(id, favorite)
    suspend fun deleteNote(noteId: Long) = noteDao.deleteById(noteId)

    suspend fun streamNoteFromAi(material: StudyMaterial, category: NoteCategory): Flow<String> {
        val pdfBytes = material.localFilePath?.let { importer.readLocalPdfBytes(it) }
        return aiService.streamStudyNote(material, pdfBytes, category)
    }

    fun observeTutorHistory(subject: String): Flow<List<TutorMessage>> = tutorDao.observeBySubject(subject)

    suspend fun getTutorHistoryForSubject(subject: String): List<TutorMessage> = tutorDao.getBySubject(subject)

    suspend fun saveTutorMessage(
        role: String,
        content: String,
        subject: String,
        level: ExplanationLevel,
        attachments: List<TutorAttachment> = emptyList(),
    ): Long = tutorDao.insert(
        TutorMessage(
            role = role,
            content = content,
            subject = subject,
            level = level.name,
            attachmentsJson = encodeTutorAttachments(attachments),
        )
    )

    suspend fun deleteTutorMessage(id: Long) = tutorDao.deleteById(id)

    fun streamTutorReply(
        history: List<TutorMessage>,
        question: String,
        subject: String,
        level: ExplanationLevel,
        attachments: List<TutorAttachmentPayload> = emptyList(),
    ): Flow<String> = aiService.streamTutorReply(
        history = history,
        question = question,
        subject = subject,
        level = level,
        attachments = attachments,
    )

    suspend fun clearTutorHistoryForSubject(subject: String) {
        val existing = tutorDao.getBySubject(subject)
        val filesToDelete = existing.flatMap { decodeTutorAttachments(it.attachmentsJson) }
        tutorAttachments?.deleteAttachments(filesToDelete)
        tutorDao.clearHistoryForSubject(subject)
    }

    suspend fun clearTutorHistory() = tutorDao.clearHistory()

    suspend fun recordSession(
        activityType: String,
        subject: String,
        title: String,
        durationMinutes: Int,
    ) {
        sessionDao.insert(
            LearningSession(
                activityType = activityType,
                subject = subject,
                title = title,
                durationMinutes = durationMinutes.coerceAtLeast(1),
            )
        )
    }

    // Global Search
    suspend fun globalSearch(rawQuery: String): GlobalSearchResults {
        val q = rawQuery.trim()
        if (q.isEmpty()) return GlobalSearchResults()
        return GlobalSearchResults(
            query = q,
            materials = materialDao.search(q),
            notes = noteDao.search(q),
            attempts = quizDao.searchAttempts(q),
            tutorMessages = tutorDao.search(q),
        )
    }

    suspend fun recordSearch(query: String) {
        val cleaned = query.trim().take(80)
        if (cleaned.length >= 2) {
            searchHistoryDao.upsert(SearchHistoryEntry(cleaned, System.currentTimeMillis()))
        }
    }

    suspend fun clearSearchHistory() = searchHistoryDao.clear()

    // Quiz operations
    suspend fun generateAndSaveQuiz(
        material: StudyMaterial?,
        subject: String,
        difficulty: QuizDifficulty,
        questionCount: Int,
        includeMcq: Boolean,
        includeTf: Boolean,
    ): Pair<Quiz, List<QuizQuestion>> {
        val pdfBytes = material?.localFilePath?.let { importer.readLocalPdfBytes(it) }
        val draft = aiService.generateQuiz(
            material = material,
            pdfBytes = pdfBytes,
            subject = subject,
            difficulty = difficulty,
            questionCount = questionCount,
            includeMultipleChoice = includeMcq,
            includeTrueFalse = includeTf,
        )
        val quiz = Quiz(
            materialId = material?.id,
            title = draft.title,
            subject = subject,
            difficulty = difficulty.name,
            questionCount = draft.questions.size,
        )
        val quizId = quizDao.insertQuiz(quiz)
        val entities = draft.questions.mapIndexed { idx, q ->
            QuizQuestion(
                quizId = quizId,
                orderIndex = idx,
                questionText = q.questionText,
                type = q.type.name,
                optionsJson = encodeStringList(q.options),
                correctIndex = q.correctIndex,
                explanation = q.explanation,
                topicTag = q.topicTag,
            )
        }
        quizDao.insertQuestions(entities)
        return quiz.copy(id = quizId) to entities
    }

    suspend fun getQuizWithQuestions(quizId: Long): Pair<Quiz, List<QuizQuestion>>? {
        val quiz = quizDao.getQuizById(quizId) ?: return null
        val questions = quizDao.getQuestionsForQuiz(quizId)
        return quiz to questions
    }

    suspend fun saveQuizAttempt(
        quiz: Quiz,
        correctCount: Int,
        totalCount: Int,
        weakTopics: List<String>,
    ) {
        val percent = if (totalCount > 0) (correctCount * 100) / totalCount else 0
        quizDao.insertAttempt(
            QuizAttempt(
                quizId = quiz.id,
                quizTitle = quiz.title,
                subject = quiz.subject,
                difficulty = quiz.difficulty,
                correctCount = correctCount,
                totalCount = totalCount,
                scorePercent = percent,
                weakTopicsJson = encodeStringList(weakTopics.distinct()),
            )
        )
        recordSession(
            activityType = "QUIZ",
            subject = quiz.subject,
            title = "${quiz.title} ($percent%)",
            durationMinutes = (totalCount * 2).coerceAtLeast(3),
        )
    }

    suspend fun deleteQuiz(quizId: Long) = quizDao.deleteQuizById(quizId)

    // KnowledgeMap operations
    suspend fun createKnowledgeMap(
        title: String,
        subject: String,
        materialId: Long? = null,
        nodes: List<ConceptNode> = listOf(
            ConceptNode(
                id = "n_root",
                label = title.ifBlank { "Central Topic" }.take(28),
                summary = "Tap to edit or add related concepts.",
                x = 0f,
                y = 0f,
                colorGroup = 0,
            )
        ),
        edges: List<ConceptEdge> = emptyList(),
    ): Long {
        return mapDao.insert(
            KnowledgeMap(
                materialId = materialId,
                title = title.ifBlank { "New Concept Map" },
                subject = subject,
                nodesJson = encodeConceptNodes(nodes),
                edgesJson = encodeConceptEdges(edges),
            )
        )
    }

    suspend fun generateKnowledgeMapFromMaterial(material: StudyMaterial): Long {
        val pdfBytes = material.localFilePath?.let { importer.readLocalPdfBytes(it) }
        val draft: GeneratedConceptMapDraft = aiService.generateConceptMap(material, pdfBytes)
        val id = createKnowledgeMap(
            title = draft.title,
            subject = material.subject,
            materialId = material.id,
            nodes = draft.nodes,
            edges = draft.edges,
        )
        recordSession("MAP", material.subject, "Mapped: ${draft.title.take(32)}", 6)
        return id
    }

    suspend fun saveKnowledgeMapGraph(
        map: KnowledgeMap,
        nodes: List<ConceptNode>,
        edges: List<ConceptEdge>,
    ) {
        mapDao.update(
            map.copy(
                nodesJson = encodeConceptNodes(nodes),
                edgesJson = encodeConceptEdges(edges),
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    suspend fun deleteKnowledgeMap(id: Long) = mapDao.deleteById(id)

    suspend fun wipeAllUserData() {
        importer.clearAllLocalFiles()
        noteDao.deleteAll()
        quizDao.deleteAllAttempts()
        quizDao.deleteAllQuizzes()
        mapDao.deleteAll()
        materialDao.deleteAll()
        sessionDao.deleteAll()
        tutorDao.clearHistory()
        searchHistoryDao.clear()
        folderDao.deleteAll()
    }
}

fun encodeStringList(items: List<String>): String = JSONArray(items).toString()

fun decodeStringList(json: String): List<String> = try {
    val arr = JSONArray(json)
    (0 until arr.length()).map { arr.getString(it) }
} catch (_: Exception) {
    emptyList()
}

fun encodeConceptNodes(nodes: List<ConceptNode>): String {
    val arr = JSONArray()
    nodes.forEach { n ->
        arr.put(
            JSONObject().apply {
                put("id", n.id)
                put("label", n.label)
                put("summary", n.summary)
                put("x", n.x.toDouble())
                put("y", n.y.toDouble())
                put("colorGroup", n.colorGroup)
            }
        )
    }
    return arr.toString()
}

fun decodeConceptNodes(json: String): List<ConceptNode> = try {
    val arr = JSONArray(json)
    (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        ConceptNode(
            id = o.getString("id"),
            label = o.getString("label"),
            summary = o.optString("summary", ""),
            x = o.optDouble("x", 0.0).toFloat(),
            y = o.optDouble("y", 0.0).toFloat(),
            colorGroup = o.optInt("colorGroup", 0),
        )
    }
} catch (_: Exception) {
    emptyList()
}

fun encodeConceptEdges(edges: List<ConceptEdge>): String {
    val arr = JSONArray()
    edges.forEach { e ->
        arr.put(
            JSONObject().apply {
                put("fromId", e.fromId)
                put("toId", e.toId)
                put("relation", e.relation)
            }
        )
    }
    return arr.toString()
}

fun decodeConceptEdges(json: String): List<ConceptEdge> = try {
    val arr = JSONArray(json)
    (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        ConceptEdge(
            fromId = o.getString("fromId"),
            toId = o.getString("toId"),
            relation = o.optString("relation", "relates to"),
        )
    }
} catch (_: Exception) {
    emptyList()
}
