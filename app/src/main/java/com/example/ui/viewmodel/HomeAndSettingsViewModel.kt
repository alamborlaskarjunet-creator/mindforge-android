package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.ExplanationLevel
import com.example.data.local.LearningSession
import com.example.data.local.PreferencesStore
import com.example.data.local.QuizAttempt
import com.example.data.local.StudyMaterial
import com.example.data.local.UserPreferences
import com.example.data.repository.MindForgeRepository
import com.example.data.repository.decodeStringList
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

data class HomeUiState(
    val learnerName: String = "Learner",
    val dailyGoalMinutes: Int = 45,
    val minutesToday: Int = 0,
    val totalSessions: Int = 0,
    val totalMaterials: Int = 0,
    val completedChapters: Int = 0,
    val totalNotes: Int = 0,
    val averageQuizScore: Int? = null,
    val recentMaterials: List<StudyMaterial> = emptyList(),
    val continueMaterial: StudyMaterial? = null,
    val streakDays: Int = 0,
)

class HomeViewModel(
    repository: MindForgeRepository,
    preferencesStore: PreferencesStore,
) : ViewModel() {

    val uiState: StateFlow<HomeUiState> = combine(
        preferencesStore.preferences,
        repository.recentMaterials,
        repository.totalMaterialsCount,
        repository.completedMaterialsCount,
        repository.totalNotesCount,
    ) { prefs, recent, totalMat, completedMat, totalNotes ->
        HomeUiState(
            learnerName = prefs.learnerName,
            dailyGoalMinutes = prefs.dailyGoalMinutes,
            totalMaterials = totalMat,
            completedChapters = completedMat,
            totalNotes = totalNotes,
            recentMaterials = recent,
            continueMaterial = recent.firstOrNull { !it.isCompleted } ?: recent.firstOrNull(),
        )
    }.combine(repository.allSessions) { state, sessions ->
        val startOfToday = startOfDayMillis(0)
        val todayMinutes = sessions.filter { it.completedAt >= startOfToday }.sumOf { it.durationMinutes }
        state.copy(
            minutesToday = todayMinutes,
            totalSessions = sessions.size,
            streakDays = computeStreakDays(sessions),
        )
    }.combine(repository.allAttempts) { state, attempts ->
        val avg = if (attempts.isEmpty()) null else attempts.map { it.scorePercent }.average().toInt()
        state.copy(averageQuizScore = avg)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = HomeUiState(),
    )
}

data class DailyActivityBar(
    val label: String,
    val minutes: Int,
)

data class TopicRevisionItem(
    val topic: String,
    val missCount: Int,
)

data class ProgressUiState(
    val totalSessions: Int = 0,
    val totalMinutes: Int = 0,
    val savedChapters: Int = 0,
    val completedChapters: Int = 0,
    val savedNotes: Int = 0,
    val quizCount: Int = 0,
    val averageQuizScore: Int? = null,
    val weeklyActivity: List<DailyActivityBar> = emptyList(),
    val recentQuizScores: List<QuizAttempt> = emptyList(),
    val topicsNeedingRevision: List<TopicRevisionItem> = emptyList(),
    val recentSessions: List<LearningSession> = emptyList(),
    val streakDays: Int = 0,
)

class ProgressViewModel(
    repository: MindForgeRepository,
) : ViewModel() {

    val uiState: StateFlow<ProgressUiState> = combine(
        repository.allSessions,
        repository.allAttempts,
        repository.totalMaterialsCount,
        repository.completedMaterialsCount,
        repository.totalNotesCount,
    ) { sessions, attempts, totalMat, completedMat, notesCount ->
        val avgScore = if (attempts.isEmpty()) null else attempts.map { it.scorePercent }.average().toInt()

        val dayLabels = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
        val weekly = (6 downTo 0).map { daysAgo ->
            val start = startOfDayMillis(daysAgo)
            val end = startOfDayMillis(daysAgo - 1)
            val mins = sessions
                .filter { it.completedAt in start until end }
                .sumOf { it.durationMinutes }
            val cal = Calendar.getInstance().apply { timeInMillis = start }
            DailyActivityBar(
                label = dayLabels[cal.get(Calendar.DAY_OF_WEEK) - 1],
                minutes = mins,
            )
        }

        val topicCounts = mutableMapOf<String, Int>()
        attempts.forEach { attempt ->
            decodeStringList(attempt.weakTopicsJson).forEach { topic ->
                val cleaned = topic.trim()
                if (cleaned.isNotEmpty()) {
                    topicCounts[cleaned] = (topicCounts[cleaned] ?: 0) + 1
                }
            }
        }
        val weakTopics = topicCounts.entries
            .sortedByDescending { it.value }
            .take(8)
            .map { TopicRevisionItem(it.key, it.value) }

        ProgressUiState(
            totalSessions = sessions.size,
            totalMinutes = sessions.sumOf { it.durationMinutes },
            savedChapters = totalMat,
            completedChapters = completedMat,
            savedNotes = notesCount,
            quizCount = attempts.size,
            averageQuizScore = avgScore,
            weeklyActivity = weekly,
            recentQuizScores = attempts.take(10).reversed(),
            topicsNeedingRevision = weakTopics,
            recentSessions = sessions.take(12),
            streakDays = computeStreakDays(sessions),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ProgressUiState(),
    )
}

class SettingsViewModel(
    private val preferencesStore: PreferencesStore,
    private val repository: MindForgeRepository,
) : ViewModel() {

    val preferences: StateFlow<UserPreferences> = preferencesStore.preferences.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = UserPreferences(),
    )

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferencesStore.setThemeMode(mode) }
    }

    fun setLearnerName(name: String) {
        viewModelScope.launch { preferencesStore.setLearnerName(name) }
    }

    fun setDailyGoal(minutes: Int) {
        viewModelScope.launch { preferencesStore.setDailyGoalMinutes(minutes) }
    }

    fun setDefaultTutorLevel(level: ExplanationLevel) {
        viewModelScope.launch { preferencesStore.setDefaultTutorLevel(level) }
    }

    fun setDefaultSubject(subject: String) {
        viewModelScope.launch { preferencesStore.setDefaultSubject(subject) }
    }

    fun setTextScale(scale: Float) {
        viewModelScope.launch { preferencesStore.setTextScale(scale) }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setHapticsEnabled(enabled) }
    }

    fun setRemindersEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setRemindersEnabled(enabled) }
    }

    fun wipeAllData(onComplete: () -> Unit) {
        viewModelScope.launch {
            repository.wipeAllUserData()
            onComplete()
        }
    }
}

private fun startOfDayMillis(daysAgo: Int): Long {
    val cal = Calendar.getInstance()
    cal.add(Calendar.DAY_OF_YEAR, -daysAgo)
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    return cal.timeInMillis
}

private fun computeStreakDays(sessions: List<LearningSession>): Int {
    if (sessions.isEmpty()) return 0
    val activeDayStarts = sessions.map { session ->
        val cal = Calendar.getInstance().apply {
            timeInMillis = session.completedAt
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        cal.timeInMillis
    }.toSet()

    var streak = 0
    var offset = if (startOfDayMillis(0) in activeDayStarts) 0 else 1
    while (startOfDayMillis(offset) in activeDayStarts) {
        streak++
        offset++
    }
    return streak
}
