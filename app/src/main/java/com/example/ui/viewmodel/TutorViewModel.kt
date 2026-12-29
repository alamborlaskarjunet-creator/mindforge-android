package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.friendlyAiError
import com.example.data.ai.rootCauseSummary
import com.example.data.local.ExplanationLevel
import com.example.data.local.PreferencesStore
import com.example.data.local.TutorMessage
import com.example.data.repository.MindForgeRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "TutorViewModel"

data class TutorUiState(
    val subject: String = "Physics",
    val level: ExplanationLevel = ExplanationLevel.INTERMEDIATE,
    val draftText: String = "",
    val isResponding: Boolean = false,
    val streamingReply: String = "",
    val error: String? = null,
    val lastFailedQuestion: String? = null,
)

class TutorViewModel(
    private val repository: MindForgeRepository,
    private val preferencesStore: PreferencesStore,
) : ViewModel() {

    val messages: StateFlow<List<TutorMessage>> = repository.tutorHistory.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
    )

    private val _uiState = MutableStateFlow(TutorUiState())
    val uiState: StateFlow<TutorUiState> = _uiState.asStateFlow()

    private var replyJob: Job? = null
    private var draftSaveJob: Job? = null

    init {
        viewModelScope.launch {
            val prefs = preferencesStore.preferences.first()
            _uiState.update {
                it.copy(
                    subject = prefs.defaultSubject,
                    level = prefs.defaultTutorLevel,
                    draftText = prefs.tutorDraft,
                )
            }
        }
    }

    fun setSubject(subject: String) {
        _uiState.update { it.copy(subject = subject, error = null) }
    }

    fun setLevel(level: ExplanationLevel) {
        _uiState.update { it.copy(level = level, error = null) }
    }

    fun updateDraft(text: String) {
        _uiState.update { it.copy(draftText = text) }
        draftSaveJob?.cancel()
        draftSaveJob = viewModelScope.launch {
            delay(350)
            preferencesStore.setTutorDraft(text)
        }
    }

    fun clearDraft() {
        _uiState.update { it.copy(draftText = "") }
        draftSaveJob?.cancel()
        viewModelScope.launch { preferencesStore.setTutorDraft("") }
    }

    fun sendQuestion(
        rawQuestion: String,
        saveUserMessage: Boolean = true,
        historyOverride: List<TutorMessage>? = null,
    ) {
        val question = rawQuestion.trim()
        if (question.isEmpty()) return
        if (_uiState.value.isResponding || replyJob?.isActive == true) return

        val currentSubject = _uiState.value.subject
        val currentLevel = _uiState.value.level

        // On retry (saveUserMessage = false), never send the trailing duplicate user message in history.
        val historySnapshot = historyOverride ?: if (!saveUserMessage) {
            val all = messages.value
            val last = all.lastOrNull()
            if (last != null && last.role == "user" && last.content.trim() == question) {
                all.dropLast(1)
            } else {
                all
            }
        } else {
            messages.value
        }

        if (saveUserMessage) clearDraft()

        _uiState.update {
            it.copy(
                isResponding = true,
                streamingReply = "",
                error = null,
                lastFailedQuestion = null,
            )
        }

        replyJob = viewModelScope.launch {
            if (saveUserMessage) {
                repository.saveTutorMessage("user", question, currentSubject, currentLevel)
            }
            val buffer = StringBuilder()
            try {
                repository.streamTutorReply(
                    history = historySnapshot,
                    question = question,
                    subject = currentSubject,
                    level = currentLevel,
                ).collect { delta ->
                    buffer.append(delta)
                    _uiState.update { it.copy(streamingReply = buffer.toString()) }
                }
                val finalReply = buffer.toString().trim()
                if (finalReply.isNotEmpty()) {
                    repository.saveTutorMessage("model", finalReply, currentSubject, currentLevel)
                    repository.recordSession(
                        activityType = "TUTOR",
                        subject = currentSubject,
                        title = question.take(40),
                        durationMinutes = 4,
                    )
                    _uiState.update {
                        it.copy(
                            isResponding = false,
                            streamingReply = "",
                            lastFailedQuestion = null,
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isResponding = false,
                            streamingReply = "",
                            error = "AI Tutor returned an empty reply. Please retry.",
                            lastFailedQuestion = question,
                        )
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Tutor stream timed out", e)
                _uiState.update {
                    it.copy(
                        isResponding = false,
                        streamingReply = "",
                        error = friendlyAiError(e),
                        lastFailedQuestion = question,
                    )
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(isResponding = false, streamingReply = "") }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Tutor stream failed [cause=${rootCauseSummary(e)}]", e)
                _uiState.update {
                    it.copy(
                        isResponding = false,
                        streamingReply = "",
                        error = friendlyAiError(e),
                        lastFailedQuestion = question,
                    )
                }
            }
        }
    }

    fun retryLastFailed() {
        val failed = _uiState.value.lastFailedQuestion
            ?: messages.value.lastOrNull()?.takeIf { it.role == "user" }?.content
            ?: return
        sendQuestion(failed, saveUserMessage = false)
    }

    fun retryUnansweredUserMessage(userMessage: TutorMessage) {
        if (_uiState.value.isResponding || replyJob?.isActive == true) return
        val all = messages.value
        val idx = all.indexOfFirst { it.id == userMessage.id }
        val priorHistory = if (idx >= 0) all.subList(0, idx) else all
        sendQuestion(
            rawQuestion = userMessage.content,
            saveUserMessage = false,
            historyOverride = priorHistory,
        )
    }

    fun regenerateLastResponse(modelMessage: TutorMessage) {
        if (_uiState.value.isResponding || replyJob?.isActive == true) return
        val all = messages.value
        val modelIndex = all.indexOfFirst { it.id == modelMessage.id }
        val precedingUserIndex = if (modelIndex > 0) {
            (modelIndex - 1 downTo 0).firstOrNull { all[it].role == "user" } ?: -1
        } else -1
        if (precedingUserIndex < 0) return

        val precedingUser = all[precedingUserIndex]
        val cleanHistoryBefore = all.subList(0, precedingUserIndex).toList()
        val currentSubject = _uiState.value.subject
        val currentLevel = _uiState.value.level

        _uiState.update {
            it.copy(
                isResponding = true,
                streamingReply = "",
                error = null,
                lastFailedQuestion = null,
            )
        }

        replyJob = viewModelScope.launch {
            repository.deleteTutorMessage(modelMessage.id)
            val buffer = StringBuilder()
            try {
                repository.streamTutorReply(
                    history = cleanHistoryBefore,
                    question = precedingUser.content,
                    subject = currentSubject,
                    level = currentLevel,
                ).collect { delta ->
                    buffer.append(delta)
                    _uiState.update { it.copy(streamingReply = buffer.toString()) }
                }
                val finalReply = buffer.toString().trim()
                if (finalReply.isNotEmpty()) {
                    repository.saveTutorMessage("model", finalReply, currentSubject, currentLevel)
                    _uiState.update {
                        it.copy(isResponding = false, streamingReply = "", lastFailedQuestion = null)
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isResponding = false,
                            streamingReply = "",
                            error = "AI Tutor returned an empty reply. Please retry.",
                            lastFailedQuestion = precedingUser.content,
                        )
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Tutor regenerate timed out", e)
                _uiState.update {
                    it.copy(
                        isResponding = false,
                        streamingReply = "",
                        error = friendlyAiError(e),
                        lastFailedQuestion = precedingUser.content,
                    )
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(isResponding = false, streamingReply = "") }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Tutor regenerate failed [cause=${rootCauseSummary(e)}]", e)
                _uiState.update {
                    it.copy(
                        isResponding = false,
                        streamingReply = "",
                        error = friendlyAiError(e),
                        lastFailedQuestion = precedingUser.content,
                    )
                }
            }
        }
    }

    fun cancelResponse() {
        replyJob?.cancel()
        replyJob = null
        _uiState.update { it.copy(isResponding = false, streamingReply = "") }
    }

    fun clearConversation() {
        cancelResponse()
        viewModelScope.launch {
            repository.clearTutorHistory()
            _uiState.update { it.copy(error = null, lastFailedQuestion = null) }
        }
    }

    fun dismissError() {
        _uiState.update { it.copy(error = null) }
    }
}
