package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.FolderEntity
import com.example.data.local.GeneratedNote
import com.example.data.local.MindForgeDatabase
import com.example.data.local.NoteCategory
import com.example.data.local.Quiz
import com.example.data.local.QuizAttempt
import com.example.data.local.QuizQuestion
import com.example.data.local.SearchHistoryEntry
import com.example.data.local.StudyMaterial
import com.example.data.local.TutorMessage
import com.example.data.repository.GlobalSearchResults
import com.example.data.repository.decodeStringList
import com.example.data.repository.encodeStringList
import com.example.ui.viewmodel.ActiveQuizState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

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
