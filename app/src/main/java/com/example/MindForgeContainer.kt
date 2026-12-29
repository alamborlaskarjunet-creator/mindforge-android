package com.example

import android.content.Context
import com.example.data.ai.AiStudyService
import com.example.data.ai.FirebaseGeminiService
import com.example.data.local.MindForgeDatabase
import com.example.data.local.PreferencesStore
import com.example.data.network.ConnectivityObserver
import com.example.data.pdf.DocumentImporter
import com.example.data.repository.MindForgeRepository
import com.example.data.tutor.TutorAttachmentManager

object MindForgeSubjects {
    val all = listOf(
        "Physics",
        "Mathematics",
        "Chemistry",
        "Computer Science",
        "Biology",
        "Economics",
        "History",
        "Literature",
        "General",
    )
}

class MindForgeContainer(context: Context) {
    private val appContext = context.applicationContext
    val database: MindForgeDatabase by lazy { MindForgeDatabase.getInstance(appContext) }
    val preferencesStore: PreferencesStore by lazy { PreferencesStore(appContext) }
    val documentImporter: DocumentImporter by lazy { DocumentImporter(appContext) }
    val tutorAttachmentManager: TutorAttachmentManager by lazy { TutorAttachmentManager(appContext) }
    val aiService: AiStudyService by lazy { FirebaseGeminiService(appContext) }
    val connectivityObserver: ConnectivityObserver by lazy { ConnectivityObserver(appContext) }
    val repository: MindForgeRepository by lazy {
        MindForgeRepository(database, documentImporter, aiService, tutorAttachmentManager)
    }
}
