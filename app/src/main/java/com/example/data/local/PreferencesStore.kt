package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.mindForgePrefs by preferencesDataStore(name = "mindforge_settings")

data class UserPreferences(
    val learnerName: String = "Learner",
    val themeMode: ThemeMode = ThemeMode.DARK,
    val dailyGoalMinutes: Int = 45,
    val defaultTutorLevel: ExplanationLevel = ExplanationLevel.INTERMEDIATE,
    val defaultSubject: String = "Physics",
    val textScale: Float = 1.0f,
    val hapticsEnabled: Boolean = true,
    val remindersEnabled: Boolean = false,
    val tutorDraft: String = "",
)

class PreferencesStore(private val context: Context) {
    private object Keys {
        val LEARNER_NAME = stringPreferencesKey("learner_name")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DAILY_GOAL_MINUTES = intPreferencesKey("daily_goal_minutes")
        val DEFAULT_TUTOR_LEVEL = stringPreferencesKey("default_tutor_level")
        val DEFAULT_SUBJECT = stringPreferencesKey("default_subject")
        val TEXT_SCALE = floatPreferencesKey("text_scale")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val REMINDERS_ENABLED = booleanPreferencesKey("reminders_enabled")
        val TUTOR_DRAFT = stringPreferencesKey("tutor_draft")
    }

    val preferences: Flow<UserPreferences> = context.mindForgePrefs.data.map { prefs ->
        val rawName = prefs[Keys.LEARNER_NAME]
        // Migrate legacy default "Scholar" seamlessly to neutral "Learner"
        val cleanName = if (rawName.isNullOrBlank() || rawName == "Scholar") "Learner" else rawName
        UserPreferences(
            learnerName = cleanName,
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.DARK.name)
            }.getOrDefault(ThemeMode.DARK),
            dailyGoalMinutes = (prefs[Keys.DAILY_GOAL_MINUTES] ?: 45).coerceIn(10, 240),
            defaultTutorLevel = runCatching {
                ExplanationLevel.valueOf(
                    prefs[Keys.DEFAULT_TUTOR_LEVEL] ?: ExplanationLevel.INTERMEDIATE.name
                )
            }.getOrDefault(ExplanationLevel.INTERMEDIATE),
            defaultSubject = prefs[Keys.DEFAULT_SUBJECT] ?: "Physics",
            textScale = (prefs[Keys.TEXT_SCALE] ?: 1.0f).coerceIn(0.85f, 1.3f),
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            remindersEnabled = prefs[Keys.REMINDERS_ENABLED] ?: false,
            tutorDraft = prefs[Keys.TUTOR_DRAFT] ?: "",
        )
    }

    suspend fun setLearnerName(name: String) {
        val cleaned = name.trim().take(32).ifBlank { "Learner" }
        context.mindForgePrefs.edit { it[Keys.LEARNER_NAME] = cleaned }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.mindForgePrefs.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDailyGoalMinutes(minutes: Int) {
        context.mindForgePrefs.edit { it[Keys.DAILY_GOAL_MINUTES] = minutes.coerceIn(10, 240) }
    }

    suspend fun setDefaultTutorLevel(level: ExplanationLevel) {
        context.mindForgePrefs.edit { it[Keys.DEFAULT_TUTOR_LEVEL] = level.name }
    }

    suspend fun setDefaultSubject(subject: String) {
        context.mindForgePrefs.edit { it[Keys.DEFAULT_SUBJECT] = subject }
    }

    suspend fun setTextScale(scale: Float) {
        context.mindForgePrefs.edit { it[Keys.TEXT_SCALE] = scale.coerceIn(0.85f, 1.3f) }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.mindForgePrefs.edit { it[Keys.HAPTICS_ENABLED] = enabled }
    }

    suspend fun setRemindersEnabled(enabled: Boolean) {
        context.mindForgePrefs.edit { it[Keys.REMINDERS_ENABLED] = enabled }
    }

    suspend fun setTutorDraft(draft: String) {
        context.mindForgePrefs.edit { it[Keys.TUTOR_DRAFT] = draft.take(4000) }
    }
}
