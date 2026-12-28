package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.mindForgePrefs by preferencesDataStore(name = "mindforge_settings")

data class UserPreferences(
    val learnerName: String = "Scholar",
    val themeMode: ThemeMode = ThemeMode.DARK,
    val dailyGoalMinutes: Int = 45,
    val defaultTutorLevel: ExplanationLevel = ExplanationLevel.INTERMEDIATE,
    val defaultSubject: String = "Physics",
    val privacyNoticeAcknowledged: Boolean = false,
)

class PreferencesStore(private val context: Context) {
    private object Keys {
        val LEARNER_NAME = stringPreferencesKey("learner_name")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DAILY_GOAL_MINUTES = intPreferencesKey("daily_goal_minutes")
        val DEFAULT_TUTOR_LEVEL = stringPreferencesKey("default_tutor_level")
        val DEFAULT_SUBJECT = stringPreferencesKey("default_subject")
        val PRIVACY_ACK = booleanPreferencesKey("privacy_notice_ack")
    }

    val preferences: Flow<UserPreferences> = context.mindForgePrefs.data.map { prefs ->
        UserPreferences(
            learnerName = prefs[Keys.LEARNER_NAME] ?: "Scholar",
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
            privacyNoticeAcknowledged = prefs[Keys.PRIVACY_ACK] ?: false,
        )
    }

    suspend fun setLearnerName(name: String) {
        val cleaned = name.trim().take(32).ifBlank { "Scholar" }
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

    suspend fun resetAll() {
        context.mindForgePrefs.edit { it.clear() }
    }
}
