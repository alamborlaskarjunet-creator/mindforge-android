package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.friendlyAiError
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

    fun sendQuestion(rawQuestion: String, saveUserMessage: Boolean = true) {
        val question = rawQuestion.trim()
        if (question.isEmpty() || _uiState.value.isResponding) return

        val currentSubject = _uiState.value.subject
        val currentLevel = _uiState.value.level
        val historySnapshot = messages.value

        replyJob?.cancel()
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
                        it.copy(isResponding = false, streamingReply = "", lastFailedQuestion = null)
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
                Log.e(TAG, "Tutor stream failed", e)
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
        val failed = _uiState.value.lastFailedQuestion ?: return
        sendQuestion(failed, saveUserMessage = false)
    }

    fun regenerateLastResponse(modelMessage: TutorMessage) {
        if (_uiState.value.isResponding) return
        val all = messages.value
        val modelIndex = all.indexOfFirst { it.id == modelMessage.id }
        val precedingUser = if (modelIndex > 0) {
            all.subList(0, modelIndex).lastOrNull { it.role == "user" }
        } else null
        if (precedingUser == null) return

        viewModelScope.launch {
            repository.deleteTutorMessage(modelMessage.id)
            sendQuestion(precedingUser.content, saveUserMessage = false)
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
