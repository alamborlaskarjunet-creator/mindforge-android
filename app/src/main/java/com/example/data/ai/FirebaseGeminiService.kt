package com.example.data.ai

import android.content.Context
import android.util.Log
import com.example.data.local.ConceptEdge
import com.example.data.local.ConceptNode
import com.example.data.local.ExplanationLevel
import com.example.data.local.NoteCategory
import com.example.data.local.QuestionType
import com.example.data.local.QuizDifficulty
import com.example.data.local.StudyMaterial
import com.example.data.local.TutorMessage
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.UnknownException
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import java.io.EOFException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import kotlin.math.cos
import kotlin.math.sin

private const val TAG = "FirebaseGeminiService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class FirebaseGeminiService(
    private val context: Context? = null,
) : AiStudyService {

    private fun ensureFirebaseReady() {
        val ctx = context ?: return
        val diag = firebaseConfigDiagnostic(ctx)
        if (diag != null) {
            throw IllegalStateException(diag)
        }
    }

    private fun baseModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstructionText: String? = null,
        schema: Schema? = null,
        maxTokens: Int = 4096,
    ): GenerativeModel {
        ensureFirebaseReady()
        return Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                maxOutputTokens = maxTokens
                if (schema != null) {
                    responseMimeType = "application/json"
                    responseSchema = schema
                }
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = systemInstructionText?.let { text -> content { text(text) } },
        )
    }

    private val noteSystemPrompt =
        "You are Aevyra ForgeNotes, an academic study assistant. " +
            "Strictly base every statement, definition, formula, and bullet ONLY on the provided study material. " +
            "Clearly label any brief clarifying context with '[AI Note]' so learners can distinguish source facts from explanations. " +
            "If the source material does not contain information needed for a section (for example, no formulas appear), " +
            "explicitly state that the source does not include it. Never fabricate facts, citations, or formulas. " +
            "Use clean headings (##), concise bullet points (- ), bold key terms (**term**), and wrap mathematical formulas in backticks."

    private val primaryNoteModel by lazy {
        baseModel(PRIMARY_MODEL, ThinkingLevel.LOW, noteSystemPrompt, maxTokens = 4096)
    }
    private val fallbackNoteModel by lazy {
        baseModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, noteSystemPrompt, maxTokens = 4096)
    }

    private val quizSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Short descriptive title for this quiz"),
            "questions" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "questionText" to Schema.string(description = "Clear academic question stem"),
                        "type" to Schema.enumeration(
                            values = listOf("MULTIPLE_CHOICE", "TRUE_FALSE"),
                            description = "Question format"
                        ),
                        "options" to Schema.array(
                            items = Schema.string(),
                            description = "4 answer choices for MULTIPLE_CHOICE, or ['True','False'] for TRUE_FALSE"
                        ),
                        "correctIndex" to Schema.integer(description = "Zero-based index of the single correct option"),
                        "explanation" to Schema.string(description = "Clear explanation grounded in the material or academic principles"),
                        "topicTag" to Schema.string(description = "Short 1-3 word concept tag for progress tracking"),
                    )
                ),
                description = "List of generated quiz questions"
            ),
        )
    )

    private val primaryQuizModel by lazy {
        baseModel(PRIMARY_MODEL, ThinkingLevel.LOW, schema = quizSchema, maxTokens = 8192)
    }
    private val fallbackQuizModel by lazy {
        baseModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, schema = quizSchema, maxTokens = 8192)
    }

    private val conceptMapSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Concise title for the concept map"),
            "nodes" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "id" to Schema.string(description = "Short unique slug id like n1, n2"),
                        "label" to Schema.string(description = "Concise concept title (1-4 words)"),
                        "summary" to Schema.string(description = "One-sentence explanation grounded strictly in the material"),
                        "colorGroup" to Schema.integer(description = "Category group 0, 1, 2, or 3"),
                    )
                ),
                description = "6 to 9 key concepts from the material"
            ),
            "edges" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "fromId" to Schema.string(description = "Source node id"),
                        "toId" to Schema.string(description = "Target node id"),
                        "relation" to Schema.string(description = "Short verb phrase like 'causes', 'defines', 'uses'"),
                    )
                ),
                description = "Meaningful directional relationships between nodes"
            ),
        )
    )

    private val primaryMapModel by lazy {
        baseModel(PRIMARY_MODEL, ThinkingLevel.LOW, schema = conceptMapSchema, maxTokens = 4096)
    }
    private val fallbackMapModel by lazy {
        baseModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, schema = conceptMapSchema, maxTokens = 4096)
    }

    override fun streamStudyNote(
        material: StudyMaterial,
        pdfBytes: ByteArray?,
        category: NoteCategory,
    ): Flow<String> = flow {
        val taskInstruction = when (category) {
            NoteCategory.SUMMARY ->
                "Write a clear, structured chapter summary with main thesis, core sections, and a 3-bullet takeaway strictly supported by the source."
            NoteCategory.DETAILED ->
                "Write comprehensive, well-organized study notes covering every major concept, reasoning step, and relationship present in the source."
            NoteCategory.DEFINITIONS ->
                "Extract important terms and definitions strictly from the source. Format each as '**Term** — concise definition grounded in the text.' If none exist, say so."
            NoteCategory.FORMULAS ->
                "Extract all mathematical, scientific, or logical formulas explicitly present in the source. Show each formula inside backticks, define every variable stated in the source, and explain its use. If no formulas appear in the source, clearly state that none were found."
            NoteCategory.KEY_POINTS ->
                "Extract a crisp, prioritized list of the most important exam-ready key points strictly grounded in the source."
            NoteCategory.REVISION_NOTES ->
                "Create rapid-revision cheat-sheet notes structured for exam recall: core ideas, quick checks, common pitfalls mentioned in the source, and brief recap bullets."
            NoteCategory.QA_CARDS ->
                "Generate 6 to 8 question-and-answer study cards strictly grounded in the source. Format each as '**Q:** ...' followed on the next line by '**A:** ...'."
        }

        val prompt = buildGroundedContent(material, pdfBytes) {
            "Task: $taskInstruction\nSubject: ${material.subject}\nTitle: ${material.title}"
        }

        var emittedAny = false
        try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                primaryNoteModel.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        emittedAny = true
                        emit(delta)
                    }
                }
            }
        } catch (e: TimeoutCancellationException) {
            if (emittedAny) throw e
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary note stream timed out before first token; falling back", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                fallbackNoteModel.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) emit(delta)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (emittedAny || !isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary note stream hit transient error; falling back", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                fallbackNoteModel.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) emit(delta)
                }
            }
        }
    }

    override fun streamTutorReply(
        history: List<TutorMessage>,
        question: String,
        subject: String,
        level: ExplanationLevel,
    ): Flow<String> = flow {
        val systemText = "You are Aevyra AI Tutor specializing in $subject and academic subjects. " +
            "Explanation level: ${level.label}. ${level.guidance} " +
            "Provide step-by-step reasoning, clear examples, and explain mathematical formulas clearly using readable notation in backticks. " +
            "Be accurate, honest when a premise is ambiguous, and concise."

        val primary = baseModel(PRIMARY_MODEL, ThinkingLevel.LOW, systemText, maxTokens = 4096)
        val fallback by lazy {
            baseModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, systemText, maxTokens = 4096)
        }

        val chatHistory = buildValidChatHistory(history, maxMessages = 10)

        var emittedAny = false
        try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                val chat = primary.startChat(history = chatHistory)
                chat.sendMessageStream(question).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        emittedAny = true
                        emit(delta)
                    }
                }
            }
        } catch (e: TimeoutCancellationException) {
            if (emittedAny) throw e
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary tutor timed out before first token; falling back", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                val chat = fallback.startChat(history = chatHistory)
                chat.sendMessageStream(question).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) emit(delta)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (emittedAny || !isTransientAiFailure(e)) throw e
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary tutor hit transient error (${rootCauseSummary(e)}); falling back", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                val chat = fallback.startChat(history = chatHistory)
                chat.sendMessageStream(question).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) emit(delta)
                }
            }
        }
    }

    override suspend fun generateQuiz(
        material: StudyMaterial?,
        pdfBytes: ByteArray?,
        subject: String,
        difficulty: QuizDifficulty,
        questionCount: Int,
        includeMultipleChoice: Boolean,
        includeTrueFalse: Boolean,
    ): GeneratedQuizDraft {
        val allowedTypes = buildList {
            if (includeMultipleChoice) add("MULTIPLE_CHOICE")
            if (includeTrueFalse) add("TRUE_FALSE")
            if (isEmpty()) add("MULTIPLE_CHOICE")
        }.joinToString(", ")

        val baseDirective = buildString {
            appendLine("Generate a $questionCount-question academic quiz.")
            appendLine("Subject: $subject")
            appendLine("Difficulty: ${difficulty.label}")
            appendLine("Allowed question types ONLY: $allowedTypes")
            appendLine("Rules:")
            appendLine("- For MULTIPLE_CHOICE provide exactly 4 plausible, distinct options and correctIndex 0..3.")
            appendLine("- For TRUE_FALSE provide exactly ['True', 'False'] and correctIndex 0 or 1.")
            appendLine("- Each explanation must clearly teach why the answer is right.")
            if (material != null) {
                appendLine("- Ground EVERY question strictly in the provided study material. Do not invent facts outside the material.")
            } else {
                appendLine("- Cover fundamental academic concepts accurately for $subject at ${difficulty.label} difficulty.")
            }
        }

        val prompt = if (material != null) {
            buildGroundedContent(material, pdfBytes) { baseDirective }
        } else {
            content { text(baseDirective) }
        }

        val rawJson = runWithFallback(primaryQuizModel, fallbackQuizModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("AI returned an empty quiz response.")
        }

        val json = JSONObject(rawJson)
        val title = json.optString("title", "$subject ${difficulty.label} Quiz").ifBlank { "$subject Quiz" }
        val arr = json.getJSONArray("questions")
        val questions = buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val typeStr = obj.optString("type", "MULTIPLE_CHOICE")
                val qType = if (typeStr == "TRUE_FALSE") QuestionType.TRUE_FALSE else QuestionType.MULTIPLE_CHOICE
                val optsArr = obj.getJSONArray("options")
                val options = (0 until optsArr.length()).map { optsArr.getString(it) }
                val normalizedOptions = if (qType == QuestionType.TRUE_FALSE) {
                    listOf("True", "False")
                } else {
                    options.take(4).ifEmpty { listOf("Option A", "Option B", "Option C", "Option D") }
                }
                val safeCorrect = obj.optInt("correctIndex", 0).coerceIn(0, normalizedOptions.lastIndex)
                add(
                    QuizQuestionDraft(
                        questionText = obj.getString("questionText"),
                        type = qType,
                        options = normalizedOptions,
                        correctIndex = safeCorrect,
                        explanation = obj.optString("explanation", "Review the source material for this concept."),
                        topicTag = obj.optString("topicTag", subject).ifBlank { subject },
                    )
                )
            }
        }

        if (questions.isEmpty()) {
            throw IllegalStateException("No quiz questions were generated. Try again or add more source content.")
        }

        return GeneratedQuizDraft(title = title, questions = questions)
    }

    override suspend fun generateConceptMap(
        material: StudyMaterial,
        pdfBytes: ByteArray?,
    ): GeneratedConceptMapDraft {
        val prompt = buildGroundedContent(material, pdfBytes) {
            "Extract 6 to 8 core concepts and their directional relationships STRICTLY from this study material. " +
                "Do not invent concepts not present in the source. Title: ${material.title}, Subject: ${material.subject}."
        }

        val rawJson = runWithFallback(primaryMapModel, fallbackMapModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("AI returned an empty concept map response.")
        }

        val json = JSONObject(rawJson)
        val title = json.optString("title", "${material.title} Map").ifBlank { "${material.title} Map" }
        val nodesArr = json.getJSONArray("nodes")
        val count = nodesArr.length().coerceAtLeast(1)

        val nodes = buildList {
            for (i in 0 until nodesArr.length()) {
                val obj = nodesArr.getJSONObject(i)
                val angle = (2.0 * Math.PI * i) / count - Math.PI / 2.0
                val radiusX = if (i == 0 && count >= 5) 0f else 310f
                val radiusY = if (i == 0 && count >= 5) 0f else 240f
                val x = if (count >= 5 && i == 0) 0f else (cos(angle) * radiusX).toFloat()
                val y = if (count >= 5 && i == 0) 0f else (sin(angle) * radiusY).toFloat()
                add(
                    ConceptNode(
                        id = obj.getString("id"),
                        label = obj.getString("label").take(42),
                        summary = obj.optString("summary", ""),
                        x = x,
                        y = y,
                        colorGroup = obj.optInt("colorGroup", i % 4).coerceIn(0, 3),
                    )
                )
            }
        }
        val validIds = nodes.map { it.id }.toSet()
        val edgesArr = json.optJSONArray("edges")
        val edges = buildList {
            if (edgesArr != null) {
                for (i in 0 until edgesArr.length()) {
                    val obj = edgesArr.getJSONObject(i)
                    val fromId = obj.optString("fromId")
                    val toId = obj.optString("toId")
                    if (fromId in validIds && toId in validIds && fromId != toId) {
                        add(
                            ConceptEdge(
                                fromId = fromId,
                                toId = toId,
                                relation = obj.optString("relation", "relates to").take(32),
                            )
                        )
                    }
                }
            }
        }

        return GeneratedConceptMapDraft(title = title, nodes = nodes, edges = edges)
    }

    private fun buildGroundedContent(
        material: StudyMaterial,
        pdfBytes: ByteArray?,
        directive: () -> String,
    ): Content = content {
        text(directive())
        if (pdfBytes != null && pdfBytes.isNotEmpty()) {
            text("Attached PDF study material (analyze strictly what is inside this document):")
            inlineData(pdfBytes, material.fileMimeType ?: "application/pdf")
        } else {
            text(
                "STUDY MATERIAL SOURCE:\n\"\"\"\n${material.textContent.take(60_000)}\n\"\"\""
            )
        }
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }
}

internal fun causeChain(error: Throwable, maxDepth: Int = 6): List<Throwable> {
    val chain = mutableListOf<Throwable>()
    var current: Throwable? = error
    while (current != null && chain.size < maxDepth && chain.none { it === current }) {
        chain.add(current)
        current = current.cause
    }
    return chain
}

fun rootCauseSummary(error: Throwable): String {
    val chain = causeChain(error)
    val deepest = chain.lastOrNull { it !== error && !it.message.isNullOrBlank() }
        ?: chain.lastOrNull { it !== error }
        ?: error
    val msg = deepest.message?.trim()?.take(180).orEmpty()
    return if (msg.isNotEmpty()) "${deepest.javaClass.simpleName}: $msg" else deepest.javaClass.simpleName
}

internal fun isTransientAiFailure(e: Exception): Boolean {
    if (e is RequestTimeoutException || e is QuotaExceededException) return true
    val chain = causeChain(e)
    val combinedMessage = chain.mapNotNull { it.message?.lowercase() }.joinToString(" | ")
    if ("app check" in combinedMessage || "attestation" in combinedMessage ||
        NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(combinedMessage)
    ) {
        return false
    }
    if (e is ServerException) {
        return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(combinedMessage) ||
            TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in combinedMessage }
    }
    if (e is UnknownException) {
        val hasTransientIoCause = chain.any {
            it is SocketTimeoutException || it is InterruptedIOException || it is EOFException
        }
        return hasTransientIoCause ||
            TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(combinedMessage) ||
            TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in combinedMessage }
    }
    return false
}

/**
 * Ensures chat history sent to Gemini's startChat() strictly alternates user -> model,
 * starts with "user", ends with "model", and contains no blank entries.
 */
internal fun buildValidChatHistory(history: List<TutorMessage>, maxMessages: Int = 10): List<Content> {
    if (history.isEmpty() || maxMessages <= 0) return emptyList()

    val normalized = mutableListOf<Pair<String, String>>()
    for (msg in history) {
        val text = msg.content.trim()
        if (text.isEmpty()) continue
        val role = if (msg.role.equals("user", ignoreCase = true)) "user" else "model"
        if (normalized.isEmpty()) {
            if (role == "user") normalized.add(role to text)
        } else if (normalized.last().first == role) {
            normalized[normalized.lastIndex] = role to text
        } else {
            normalized.add(role to text)
        }
    }

    while (normalized.isNotEmpty() && normalized.last().first != "model") {
        normalized.removeAt(normalized.lastIndex)
    }

    var capped = normalized.takeLast(maxMessages)
    if (capped.isNotEmpty() && capped.first().first != "user") {
        capped = capped.drop(1)
    }
    return capped.map { (role, text) ->
        content(role = role) { text(text) }
    }
}

fun friendlyAiError(error: Throwable): String {
    val chain = causeChain(error)
    val combinedMsg = chain.mapNotNull { it.message?.lowercase() }.joinToString(" | ")
    val root = chain.lastOrNull { it !== error && !it.message.isNullOrBlank() }
        ?: chain.lastOrNull { it !== error }
        ?: error
    val rootDetail = root.localizedMessage?.trim()?.take(140)?.ifBlank { null }

    return when {
        chain.any { it is TimeoutCancellationException || it is RequestTimeoutException || it is SocketTimeoutException } ||
            "deadline" in combinedMsg || "timed out" in combinedMsg ->
            "The AI request timed out. Check your connection and try again."
        error is QuotaExceededException || "429" in combinedMsg || "quota" in combinedMsg ||
            "rate limit" in combinedMsg || "resource_exhausted" in combinedMsg ->
            "AI rate limit reached. Please wait a moment and try again."
        "firebase config missing from this apk" in combinedMsg || "firebase failed to initialize" in combinedMsg ->
            error.message ?: "Firebase is not initialized in this build."
        "default firebaseapp is not initialized" in combinedMsg ->
            "Firebase is not initialized in this build. Verify app/google-services.json matches com.aistudio.mindforge.kxqtrm and rebuild."
        "app check" in combinedMsg || "attestation" in combinedMsg || "403" in combinedMsg -> {
            val detail = rootDetail?.let { " ($it)" }.orEmpty()
            "AI service verification failed (403)$detail. Ensure Firebase AI Logic and App Check are configured for this build."
        }
        chain.any { it is SSLException } || "ssl" in combinedMsg || "handshake" in combinedMsg ||
            "certpathvalidatorexception" in combinedMsg ->
            "Secure connection to Gemini AI failed. Check your device date/time and network, then retry."
        chain.any { it is UnknownHostException || it is ConnectException } ||
            "unable to resolve host" in combinedMsg || "failed to connect" in combinedMsg ||
            "no address associated" in combinedMsg || "network" in combinedMsg || "offline" in combinedMsg ->
            "No internet connection. Your saved notes, quizzes, and maps remain available offline."
        "response stopped" in combinedMsg ->
            "Response was cut short. Try selecting a shorter study passage or fewer questions."
        "serialization" in combinedMsg || "unexpected json" in combinedMsg || "malformed" in combinedMsg ->
            "Received an unexpected stream format from Gemini AI (${root.javaClass.simpleName}). Please retry."
        error is UnknownException && root !== error ->
            "AI request failed (${root.javaClass.simpleName}${rootDetail?.let { ": $it" }.orEmpty()}). Please retry."
        else -> rootDetail
            ?: error.localizedMessage?.take(180)?.ifBlank { null }
            ?: "Something went wrong while contacting Gemini AI. Please try again."
    }
}
