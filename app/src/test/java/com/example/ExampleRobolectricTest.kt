package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import android.content.Intent
import com.example.data.ai.AiStudyService
import com.example.data.ai.AppCheckProviderInstaller
import com.example.data.ai.GeneratedConceptMapDraft
import com.example.data.ai.GeneratedQuizDraft
import com.example.data.ai.buildValidChatHistory
import com.example.data.ai.configureAppCheck
import com.example.data.ai.debugAppCheckToken
import com.example.data.ai.firebaseConfigDiagnostic
import com.example.data.ai.friendlyAiError
import com.example.data.ai.isTransientAiFailure
import com.example.data.ai.resetAppCheckInstallStateForTest
import com.example.data.ai.rootCauseSummary
import com.example.data.local.ExplanationLevel
import com.example.data.local.FolderEntity
import com.example.data.local.GeneratedNote
import com.example.data.local.MindForgeDatabase
import com.example.data.local.NoteCategory
import com.example.data.local.PreferencesStore
import com.example.data.local.Quiz
import com.example.data.local.QuizAttempt
import com.example.data.local.QuizDifficulty
import com.example.data.local.QuizQuestion
import com.example.data.local.SearchHistoryEntry
import com.example.data.local.StudyMaterial
import com.example.data.local.TutorMessage
import com.example.data.pdf.DocumentImporter
import com.example.data.repository.GlobalSearchResults
import com.example.data.repository.MindForgeRepository
import com.example.data.repository.decodeStringList
import com.example.data.repository.encodeStringList
import com.example.ui.viewmodel.ActiveQuizState
import com.example.ui.viewmodel.TutorViewModel
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.type.TextPart
import com.google.firebase.ai.type.UnknownException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app brand strings match Aevyra identity`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Aevyra", context.getString(R.string.app_name))
        assertEquals("Understand More. Achieve Further.", context.getString(R.string.app_tagline))
        assertEquals("Learner", context.getString(R.string.default_learner_name))
    }

    @Test
    fun `firebase initializes from generated google-services resources`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appIdRes = context.resources.getIdentifier("google_app_id", "string", context.packageName)
        val projectIdRes = context.resources.getIdentifier("project_id", "string", context.packageName)
        assertTrue("google_app_id resource should be generated", appIdRes != 0)
        assertTrue("project_id resource should be generated", projectIdRes != 0)
        assertEquals("gen-lang-client-0329765729", context.getString(projectIdRes))

        val app = FirebaseApp.getApps(context).firstOrNull() ?: FirebaseApp.initializeApp(context)
        assertTrue("FirebaseApp should initialize from google-services.json resources", app != null)
        assertEquals("gen-lang-client-0329765729", app?.options?.projectId)
        assertNull("Diagnostic should be null when Firebase is initialized", firebaseConfigDiagnostic(context))
    }

    @Test
    fun `debug app check stores launch intent token synchronously and avoids double install`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        resetAppCheckInstallStateForTest()
        val sampleToken = "test-runtime-uuid-${System.nanoTime()}"
        val intent = Intent().putExtra("FIREBASE_APPCHECK_DEBUG_TOKEN", sampleToken)

        configureAppCheck(context, intent)
        assertEquals(sampleToken, debugAppCheckToken(context))

        // Second call with a different token must not overwrite or reinstall
        val secondIntent = Intent().putExtra("FIREBASE_APPCHECK_DEBUG_TOKEN", "should-be-ignored")
        configureAppCheck(context, secondIntent)
        assertEquals(sampleToken, debugAppCheckToken(context))
        assertEquals(sampleToken, AppCheckProviderInstaller.currentDebugToken(context))
    }

    @Test
    fun `currentDebugToken generates and persists a UUID when prefs are empty`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val app = FirebaseApp.getApps(context).firstOrNull() ?: FirebaseApp.initializeApp(context)!!
        val prefs = context.getSharedPreferences(
            "com.google.firebase.appcheck.debug.store.${app.persistenceKey}",
            Context.MODE_PRIVATE,
        )
        prefs.edit().clear().commit()

        val first = AppCheckProviderInstaller.currentDebugToken(context)
        val second = AppCheckProviderInstaller.currentDebugToken(context)
        assertTrue(!first.isNullOrBlank())
        assertEquals(first, second)
    }

    @Test
    fun `friendlyAiError preserves exact firebase diagnostics and maps common errors`() {
        val missingDiag = "Firebase config missing from this APK (google_app_id). Package is com.aistudio.mindforge.kxqtrm."
        assertEquals(missingDiag, friendlyAiError(IllegalStateException(missingDiag)))
        assertTrue(friendlyAiError(IllegalStateException("Default FirebaseApp is not initialized")).contains("com.aistudio.mindforge.kxqtrm"))
        assertTrue(friendlyAiError(RuntimeException("App Check failed 403")).contains("403"))
        assertTrue(friendlyAiError(RuntimeException("Unable to resolve host")).contains("internet"))
        assertTrue(friendlyAiError(RuntimeException("Weird firebaseapp cache issue")).contains("Weird firebaseapp"))
    }

    private fun wrapUnknown(cause: Throwable): Exception {
        val ctor = UnknownException::class.java.getDeclaredConstructor(String::class.java, Throwable::class.java)
        ctor.isAccessible = true
        return ctor.newInstance("Something unexpected happened.", cause)
    }

    @Test
    fun `friendlyAiError and failover unwrap UnknownException root causes`() {
        val offlineWrapped = wrapUnknown(UnknownHostException("generativelanguage.googleapis.com"))
        assertTrue(friendlyAiError(offlineWrapped).contains("internet"))
        assertFalse(isTransientAiFailure(offlineWrapped))

        val timeoutWrapped = wrapUnknown(SocketTimeoutException("Read timed out"))
        assertTrue(friendlyAiError(timeoutWrapped).contains("timed out"))
        assertTrue(isTransientAiFailure(timeoutWrapped))

        val appCheckWrapped = wrapUnknown(IllegalStateException("App attestation failed"))
        assertTrue(friendlyAiError(appCheckWrapped).contains("403"))
        assertTrue(friendlyAiError(appCheckWrapped).contains("App attestation failed"))
        assertFalse(isTransientAiFailure(appCheckWrapped))

        val detailWrapped = wrapUnknown(IllegalStateException("Unexpected token X"))
        val detailMsg = friendlyAiError(detailWrapped)
        assertTrue(detailMsg.contains("IllegalStateException"))
        assertTrue(detailMsg.contains("Unexpected token X"))
        assertTrue(rootCauseSummary(detailWrapped).contains("Unexpected token X"))
        assertFalse(isTransientAiFailure(detailWrapped))
    }

    @Test
    fun `buildValidChatHistory enforces alternating user-model pairs ending with model`() {
        val raw = listOf(
            TutorMessage(id = 1, role = "model", content = "Stray intro", subject = "Physics", level = "Beginner"),
            TutorMessage(id = 2, role = "user", content = "First question", subject = "Physics", level = "Beginner"),
            TutorMessage(id = 3, role = "user", content = "Refined question", subject = "Physics", level = "Beginner"),
            TutorMessage(id = 4, role = "model", content = "   ", subject = "Physics", level = "Beginner"),
            TutorMessage(id = 5, role = "model", content = "Answer one", subject = "Physics", level = "Beginner"),
            TutorMessage(id = 6, role = "user", content = "Unanswered trailing", subject = "Physics", level = "Beginner"),
        )
        val sanitized = buildValidChatHistory(raw, maxMessages = 10)
        assertEquals(2, sanitized.size)
        assertEquals("user", sanitized[0].role)
        assertEquals("Refined question", (sanitized[0].parts.first() as TextPart).text)
        assertEquals("model", sanitized[1].role)
        assertEquals("Answer one", (sanitized[1].parts.first() as TextPart).text)

        val longer = listOf(
            TutorMessage(id = 1, role = "user", content = "Q1", subject = "Physics", level = "Beginner"),
            TutorMessage(id = 2, role = "model", content = "A1", subject = "Physics", level = "Beginner"),
            TutorMessage(id = 3, role = "user", content = "Q2", subject = "Physics", level = "Beginner"),
            TutorMessage(id = 4, role = "model", content = "A2", subject = "Physics", level = "Beginner"),
        )
        val capped = buildValidChatHistory(longer, maxMessages = 3)
        assertEquals(2, capped.size)
        assertEquals("user", capped[0].role)
        assertEquals("Q2", (capped[0].parts.first() as TextPart).text)
    }

    @Test
    fun `tutor viewmodel retries failed question without duplicating user messages or history`() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(testDispatcher)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, MindForgeDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val recordedCalls = mutableListOf<Pair<List<TutorMessage>, String>>()
            var shouldFailNext = true
            val fakeAi = object : AiStudyService {
                override fun streamStudyNote(material: StudyMaterial, pdfBytes: ByteArray?, category: NoteCategory): Flow<String> = flow { }
                override fun streamTutorReply(
                    history: List<TutorMessage>,
                    question: String,
                    subject: String,
                    level: ExplanationLevel,
                ): Flow<String> = flow {
                    recordedCalls.add(history to question)
                    if (shouldFailNext) throw RuntimeException("Network unavailable")
                    emit("Answer for: $question")
                }
                override suspend fun generateQuiz(
                    material: StudyMaterial?, pdfBytes: ByteArray?, subject: String,
                    difficulty: QuizDifficulty, questionCount: Int,
                    includeMultipleChoice: Boolean, includeTrueFalse: Boolean,
                ): GeneratedQuizDraft = throw UnsupportedOperationException()
                override suspend fun generateConceptMap(material: StudyMaterial, pdfBytes: ByteArray?): GeneratedConceptMapDraft =
                    throw UnsupportedOperationException()
            }

            val repo = MindForgeRepository(db, DocumentImporter(context), fakeAi)
            val vm = TutorViewModel(repo, PreferencesStore(context))
            val collectJob = launch { vm.messages.collect { } }

            fun awaitIdle() {
                repeat(80) {
                    advanceUntilIdle()
                    org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
                    if (!vm.uiState.value.isResponding) return
                    Thread.sleep(25)
                }
            }

            // 1. Send first question (fails)
            vm.sendQuestion("What is inertia?")
            awaitIdle()
            assertEquals("What is inertia?", vm.uiState.value.lastFailedQuestion)
            assertEquals(1, db.tutorMessageDao().search("inertia").size)
            assertTrue(vm.uiState.value.error != null)

            // 2. Retry same failed question (succeeds) — must NOT duplicate user msg or history!
            shouldFailNext = false
            vm.retryLastFailed()
            awaitIdle()
            var allAfterRetry = repo.tutorHistory.first()
            assertEquals(2, allAfterRetry.size)
            assertEquals("user", allAfterRetry[0].role)
            assertEquals("model", allAfterRetry[1].role)
            assertEquals(0, recordedCalls[1].first.size) // No duplicate user turn in history!
            assertEquals("What is inertia?", recordedCalls[1].second)

            // 3. Send a second distinct question
            vm.sendQuestion("Define force")
            awaitIdle()
            val allAfterSecond = repo.tutorHistory.first()
            assertEquals(4, allAfterSecond.size)
            assertEquals(2, recordedCalls[2].first.size)

            // 4. Regenerate last reply — must keep exact clean history before second question
            val lastModel = allAfterSecond.last()
            vm.regenerateLastResponse(lastModel)
            awaitIdle()
            val allAfterRegen = repo.tutorHistory.first()
            assertEquals(4, allAfterRegen.size)
            assertEquals(2, recordedCalls[3].first.size)
            assertEquals("Define force", recordedCalls[3].second)

            collectJob.cancel()
        } finally {
            Dispatchers.resetMain()
            db.close()
        }
    }

    @Test
    fun `string list json round trip preserves entries`() {
        val original = listOf("Newton's Laws", "Kinematics", "Momentum & Impulse")
        val encoded = encodeStringList(original)
        val decoded = decodeStringList(encoded)
        assertEquals(original, decoded)
    }

    @Test
    fun `global search results total count sums all categories`() {
        val results = GlobalSearchResults(
            query = "newton",
            materials = listOf(StudyMaterial(id = 1, title = "Mechanics", subject = "Physics", sourceType = "TEXT", textContent = "Newton")),
            notes = listOf(GeneratedNote(id = 2, materialId = 1, category = NoteCategory.SUMMARY.name, title = "Summary", content = "Force")),
            attempts = listOf(QuizAttempt(id = 3, quizId = 1, quizTitle = "Quiz", subject = "Physics", difficulty = "EASY", correctCount = 2, totalCount = 2, scorePercent = 100, weakTopicsJson = "[]")),
            tutorMessages = listOf(TutorMessage(id = 4, role = "USER", content = "Explain Newton", subject = "Physics", level = "Beginner")),
        )
        assertEquals(4, results.totalCount)
    }

    @Test
    fun `migration 1 to 2 preserves existing v1 rows and adds v2 columns and tables`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_test_${System.nanoTime()}.db"
        val factory = FrameworkSQLiteOpenHelperFactory()
        val helper = factory.create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            "CREATE TABLE study_materials (" +
                                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                                "title TEXT NOT NULL, subject TEXT NOT NULL, sourceType TEXT NOT NULL, " +
                                "textContent TEXT NOT NULL, localFilePath TEXT, fileMimeType TEXT, " +
                                "pageCount INTEGER NOT NULL, characterCount INTEGER NOT NULL, " +
                                "isCompleted INTEGER NOT NULL, createdAt INTEGER NOT NULL, lastOpenedAt INTEGER NOT NULL)"
                        )
                        db.execSQL(
                            "CREATE TABLE generated_notes (" +
                                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                                "materialId INTEGER NOT NULL, category TEXT NOT NULL, title TEXT NOT NULL, " +
                                "content TEXT NOT NULL, sourceGrounded INTEGER NOT NULL, " +
                                "createdAt INTEGER NOT NULL)"
                        )
                        db.execSQL(
                            "INSERT INTO study_materials VALUES (1, 'Legacy Physics', 'Physics', 'TEXT', 'F=ma', NULL, NULL, 1, 4, 0, 1000, 1000)"
                        )
                        db.execSQL(
                            "INSERT INTO generated_notes VALUES (1, 1, 'SUMMARY', 'Legacy Note', 'Newton law', 1, 2000)"
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        val rawDb = helper.writableDatabase
        MindForgeDatabase.MIGRATION_1_2.migrate(rawDb)

        rawDb.query("SELECT title, isPinned, isFavorite, folder, tags FROM study_materials WHERE id = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Legacy Physics", c.getString(0))
            assertEquals(0, c.getInt(1))
            assertEquals(0, c.getInt(2))
            assertEquals("", c.getString(3))
            assertEquals("", c.getString(4))
        }
        rawDb.query("SELECT title, updatedAt FROM generated_notes WHERE id = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Legacy Note", c.getString(0))
            assertEquals(2000L, c.getLong(1))
        }
        rawDb.execSQL("INSERT INTO folders (name, createdAt) VALUES ('Exam Prep', 3000)")
        rawDb.execSQL("INSERT INTO search_history (query, searchedAt) VALUES ('physics', 3000)")
        rawDb.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun `room v2 database persists pin favorite folder notes and search history`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, MindForgeDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val matId = db.studyMaterialDao().insert(
                StudyMaterial(
                    title = "Optics Chapter",
                    subject = "Physics",
                    sourceType = "TEXT",
                    textContent = "Snell's law governs refraction.",
                    folder = "Midterms",
                    tags = "optics,refraction",
                )
            )
            db.studyMaterialDao().setPinned(matId, true)
            db.studyMaterialDao().setFavorite(matId, true)
            db.folderDao().insert(FolderEntity("Midterms"))
            db.searchHistoryDao().upsert(SearchHistoryEntry("snell"))
            db.generatedNoteDao().insert(
                GeneratedNote(
                    materialId = matId,
                    category = NoteCategory.REVISION_NOTES.name,
                    title = "Optics Revision",
                    content = "n1 sin θ1 = n2 sin θ2",
                )
            )

            val saved = db.studyMaterialDao().getById(matId)
            assertTrue(saved != null && saved.isPinned && saved.isFavorite)
            assertEquals("Midterms", saved?.folder)
            assertEquals(1, db.studyMaterialDao().search("refraction").size)
            assertEquals(1, db.studyMaterialDao().search("snell").size)
            assertEquals(1, db.generatedNoteDao().search("sin").size)
            assertEquals(1, db.generatedNoteDao().search("Revision").size)
        } finally {
            db.close()
        }
    }

    @Test
    fun `active quiz state keeps answers hidden before submission`() {
        val quiz = Quiz(id = 1, materialId = null, title = "Sample", subject = "Math", difficulty = "EASY", questionCount = 1)
        val q = QuizQuestion(
            id = 10,
            quizId = 1,
            orderIndex = 0,
            questionText = "2 + 2 = ?",
            type = "MULTIPLE_CHOICE",
            optionsJson = encodeStringList(listOf("3", "4", "5", "6")),
            correctIndex = 1,
            explanation = "Basic arithmetic.",
            topicTag = "Arithmetic",
        )
        val active = ActiveQuizState(quiz = quiz, questions = listOf(q), selectedOption = 1)
        assertFalse(active.isSubmitted)
        assertTrue(active.userAnswers.isEmpty())
        assertEquals(0, active.correctCount)
    }
}
