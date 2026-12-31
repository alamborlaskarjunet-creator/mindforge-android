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
import com.example.data.tutor.TutorAttachmentKind
import com.example.data.tutor.TutorAttachmentPayload
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.FinishReason
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseStoppedException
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
private const val USE_LIMITED_USE_APP_CHECK_TOKENS = true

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

    private fun ensureFirebaseAppReady(): com.google.firebase.FirebaseApp? {
        val ctx = context ?: return null
        val diag = firebaseConfigDiagnostic(ctx)
        if (diag != null) {
            throw IllegalStateException(diag)
        }
        // Idempotent guard: ensures App Check is installed before any Firebase.ai call
        // even if a service method runs outside MainActivity.
        configureAppCheck(ctx, null)
        return ensureFirebaseApp(ctx)
    }

    private fun baseModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstructionText: String? = null,
        schema: Schema? = null,
        maxTokens: Int = 4096,
    ): GenerativeModel {
        val app = ensureFirebaseAppReady()
        val firebaseAi = if (app != null) {
            Firebase.ai(
                app = app,
                backend = GenerativeBackend.googleAI(),
                useLimitedUseAppCheckTokens = USE_LIMITED_USE_APP_CHECK_TOKENS,
            )
        } else {
            Firebase.ai(
                backend = GenerativeBackend.googleAI(),
                useLimitedUseAppCheckTokens = USE_LIMITED_USE_APP_CHECK_TOKENS,
            )
        }
        Log.d(
            TAG,
            "Creating GenerativeModel '$modelName' [${safeAppCheckDiagnostics(context, USE_LIMITED_USE_APP_CHECK_TOKENS)}]",
        )
        return firebaseAi.generativeModel(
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

    private fun enrichIfAppCheckFailure(operation: String, error: Exception): Exception {
        if (!isAppCheckOrForbiddenFailure(error)) return error
        val diag = safeAppCheckDiagnostics(context, USE_LIMITED_USE_APP_CHECK_TOKENS)
        Log.e(TAG, "AI verification failure in $operation [cause=${rootCauseSummary(error)}, $diag]", error)
        val status = appCheckStatus.value
        if (status is AppCheckStatus.Failed) {
            val serverDetail = causeChain(error).lastOrNull { !it.message.isNullOrBlank() }?.message?.trim()?.take(140)
            val detailPart = serverDetail?.let { " ($it)" }.orEmpty()
            return AppCheckVerificationException(
                "AI service verification failed (403)$detailPart. " +
                    "App Check (${status.provider}) failed to acquire a valid token: ${status.reason}",
                error,
            )
        }
        return error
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
            if (emittedAny || !isTransientAiFailure(e)) throw enrichIfAppCheckFailure("streamStudyNote", e)
            Log.w(TAG, "Primary note stream hit transient error; falling back", e)
            try {
                withTimeout(FALLBACK_TIMEOUT_MS) {
                    fallbackNoteModel.generateContentStream(prompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) emit(delta)
                    }
                }
            } catch (fallbackErr: CancellationException) {
                throw fallbackErr
            } catch (fallbackErr: Exception) {
                throw enrichIfAppCheckFailure("streamStudyNote(fallback)", fallbackErr)
            }
        }
    }

    override fun streamTutorReply(
        history: List<TutorMessage>,
        question: String,
        subject: String,
        level: ExplanationLevel,
        attachments: List<TutorAttachmentPayload>,
    ): Flow<String> = flow {
        val systemText = buildString {
            append("You are Aevyra AI Tutor, an original academic educator specializing in $subject. ")
            append("Explanation level: ${level.label}. ${level.guidance} ")
            append("Always write original, independently phrased explanations and fresh examples; never quote textbook passages, solution manuals, or copyrighted articles verbatim. ")
            append("When solving numerical problems, derivations, or proofs, organize clearly as: ")
            append("1. Concept, 2. Given information, 3. Relevant formula, 4. Step-by-step explanation, 5. Final answer, 6. Practical example. ")
            append("For simple conceptual or definitional questions, answer directly and naturally without forcing all 6 headings. ")
            append("Format mathematical and chemical equations in clean textbook notation using standard LaTeX delimiters ")
            append("(\$\$...\$\$ for display equations/multi-line derivations and \$...\$ for inline math) or clean Unicode symbols (e.g., x², H₂O, →, ±, √, Δ). ")
            append("Never place ordinary mathematical or chemical equations inside programming code blocks (```). ")
            append("Only use fenced code blocks for real programming source code in Computer Science. ")
            if (attachments.isNotEmpty()) {
                append("The learner attached study material(s) (documents and/or images). ")
                append("Read every attached file/image carefully (text, handwritten notes, diagrams, math expressions, chemical equations, physics problems). ")
                append("Base document-specific answers strictly on what is present in the attachments. ")
                append("Clearly label any extra clarifying context outside the attachments with '[Additional Explanation]'. ")
                append("If something requested is missing or illegible in an attachment, state that honestly instead of inventing details. ")
            }
            append("Be accurate, honest when a premise is ambiguous, and concise.")
        }

        val primary = baseModel(PRIMARY_MODEL, ThinkingLevel.LOW, systemText, maxTokens = 4096)
        val fallback by lazy {
            baseModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, systemText, maxTokens = 4096)
        }

        // Strict subject isolation: never leak history from unrelated subjects.
        val subjectHistory = history.filter { it.subject.equals(subject, ignoreCase = true) }
        val chatHistory = buildValidChatHistory(subjectHistory, maxMessages = 10)
        val userMessageContent = buildTutorUserContent(question, attachments)

        var emittedAny = false
        try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                val chat = primary.startChat(history = chatHistory)
                chat.sendMessageStream(userMessageContent).collect { chunk ->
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
                chat.sendMessageStream(userMessageContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) emit(delta)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (emittedAny || !isTransientAiFailure(e)) throw enrichIfAppCheckFailure("streamTutorReply", e)
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary tutor hit transient error (${rootCauseSummary(e)}); falling back", e)
            try {
                withTimeout(FALLBACK_TIMEOUT_MS) {
                    val chat = fallback.startChat(history = chatHistory)
                    chat.sendMessageStream(userMessageContent).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) emit(delta)
                    }
                }
            } catch (fallbackErr: CancellationException) {
                throw fallbackErr
            } catch (fallbackErr: Exception) {
                throw enrichIfAppCheckFailure("streamTutorReply(fallback)", fallbackErr)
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

        val json = parseCompleteJsonObject(rawJson, contextLabel = "quiz")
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

        val json = parseCompleteJsonObject(rawJson, contextLabel = "concept map")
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
            if (!isTransientAiFailure(e)) throw enrichIfAppCheckFailure("runWithFallback", e)
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return try {
            withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
        } catch (fallbackErr: CancellationException) {
            throw fallbackErr
        } catch (fallbackErr: Exception) {
            throw enrichIfAppCheckFailure("runWithFallback(fallback)", fallbackErr)
        }
    }
}

internal class AppCheckVerificationException(
    message: String,
    cause: Throwable? = null,
) : IllegalStateException(message, cause)

internal fun isAppCheckOrForbiddenFailure(error: Throwable): Boolean {
    val combined = causeChain(error).mapNotNull { it.message?.lowercase() }.joinToString(" | ")
    return "app check" in combined || "attestation" in combined || Regex("\\b403\\b").containsMatchIn(combined)
}

internal fun buildTutorUserContent(
    question: String,
    attachments: List<TutorAttachmentPayload>,
): Content = content(role = "user") {
    attachments.forEach { att ->
        when (att.kind) {
            TutorAttachmentKind.IMAGE -> {
                val bytes = att.inlineBytes
                if (bytes != null && bytes.isNotEmpty()) {
                    val safeMime = com.example.data.tutor.normalizeImageMimeType(att.mimeType)
                    text("Attached image (${att.displayName}) — inspect carefully (text, formulas, diagrams, handwriting, chemical equations):")
                    inlineData(bytes, safeMime)
                }
            }
            TutorAttachmentKind.PDF -> {
                val bytes = att.inlineBytes
                if (bytes != null && bytes.isNotEmpty()) {
                    text("Attached PDF document (${att.displayName}) — base document answers strictly on this file:")
                    inlineData(bytes, "application/pdf")
                }
            }
            TutorAttachmentKind.TEXT, TutorAttachmentKind.DOCX -> {
                val docText = att.extractedText?.trim().orEmpty()
                if (docText.isNotEmpty()) {
                    text("ATTACHED ${att.kind.label.uppercase()} DOCUMENT (${att.displayName}):\n\"\"\"\n${docText.take(50_000)}\n\"\"\"")
                }
            }
        }
    }
    text(question)
}

/**
 * Validates that a collected structured-generation response is a complete, non-truncated JSON object
 * before invoking JSONObject, preventing raw EOF / JSONException crashes.
 */
internal fun parseCompleteJsonObject(rawJson: String, contextLabel: String): JSONObject {
    val trimmed = rawJson.trim()
    if (trimmed.isEmpty()) {
        throw IllegalStateException("AI returned an empty $contextLabel response. Please retry.")
    }
    if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) {
        throw IllegalStateException(
            "AI returned an incomplete $contextLabel response before finishing. Please retry or use a smaller source."
        )
    }
    return try {
        JSONObject(trimmed)
    } catch (e: Exception) {
        throw IllegalStateException(
            "AI returned a malformed $contextLabel response. Please retry.",
            e,
        )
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

internal fun isJsonDecodingOrTruncatedError(chain: List<Throwable>, combinedMessage: String): Boolean {
    val classNames = chain.map { it.javaClass.simpleName.lowercase() }
    return classNames.any {
        "jsondecodingexception" in it || "serializationexception" in it || "eofexception" in it
    } ||
        "expected end of the object" in combinedMessage ||
        "but had eof" in combinedMessage ||
        "unexpected eof" in combinedMessage ||
        "unexpected json token" in combinedMessage ||
        "malformed json" in combinedMessage
}

internal fun finishReasonFromError(error: Throwable): FinishReason? {
    val stopped = causeChain(error).filterIsInstance<ResponseStoppedException>().firstOrNull() ?: return null
    return stopped.response.candidates.firstOrNull()?.finishReason
}

internal fun isTransientAiFailure(e: Exception): Boolean {
    // Never retry/bypass content-policy, copyright/recitation, or safety finish reasons.
    if (e is ResponseStoppedException) return false
    if (e is RequestTimeoutException || e is QuotaExceededException) return true
    val chain = causeChain(e)
    val combinedMessage = chain.mapNotNull { it.message?.lowercase() }.joinToString(" | ")
    if ("recitation" in combinedMessage || "app check" in combinedMessage || "attestation" in combinedMessage ||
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
            isJsonDecodingOrTruncatedError(chain, combinedMessage) ||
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

    // 1. Handle distinct generation finish reasons (RECITATION, SAFETY, MAX_TOKENS, etc.)
    val finishReason = finishReasonFromError(error)
    if (finishReason == FinishReason.RECITATION || finishReason == FinishReason.IMAGE_RECITATION || "recitation" in combinedMsg) {
        return "Response paused by the originality filter (Recitation): the draft closely matched published material. " +
            "Try rephrasing your question, asking for a step-by-step explanation in simpler words, or attaching your own notes."
    }
    if (finishReason == FinishReason.MAX_TOKENS || "max_tokens" in combinedMsg) {
        return "The explanation hit the output length limit before finishing. Ask a narrower follow-up or request a shorter summary."
    }
    if (finishReason == FinishReason.SAFETY || finishReason == FinishReason.BLOCKLIST ||
        finishReason == FinishReason.PROHIBITED_CONTENT || finishReason == FinishReason.IMAGE_SAFETY ||
        "prohibited_content" in combinedMsg || "blocklist" in combinedMsg || "reason: safety" in combinedMsg
    ) {
        return "This response was blocked by Gemini's safety filters. Please rephrase your question or verify the attached content."
    }
    if (finishReason == FinishReason.MALFORMED_RESPONSE || "malformed_response" in combinedMsg) {
        return "The AI returned an incomplete response format. Please tap Retry to generate a fresh answer."
    }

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
        error is AppCheckVerificationException ->
            error.message ?: "AI service verification failed (403). Ensure Firebase AI Logic and App Check are configured."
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
        isJsonDecodingOrTruncatedError(chain, combinedMsg) ->
            "The AI stream was interrupted or returned an incomplete response before finishing. Please tap Retry to try again."
        "response stopped" in combinedMsg ->
            "Response stopped before finishing. Try asking a more specific question or attaching a shorter excerpt."
        error is UnknownException && root !== error ->
            "AI request failed (${root.javaClass.simpleName}${rootDetail?.let { ": $it" }.orEmpty()}). Please retry."
        else -> rootDetail
            ?: error.localizedMessage?.take(180)?.ifBlank { null }
            ?: "Something went wrong while contacting Gemini AI. Please try again."
    }
}
