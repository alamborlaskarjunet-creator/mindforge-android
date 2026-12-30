package com.example.ui.viewmodel

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.friendlyAiError
import com.example.data.ai.rootCauseSummary
import com.example.data.local.ExplanationLevel
import com.example.data.local.PreferencesStore
import com.example.data.local.TutorMessage
import com.example.data.repository.MindForgeRepository
import com.example.data.tutor.TutorAttachment
import com.example.data.tutor.TutorAttachmentManager
import com.example.data.tutor.decodeTutorAttachments
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

private const val TAG = "TutorViewModel"
private const val DEFAULT_ATTACHMENT_PROMPT =
    "Please analyze the attached file(s) and explain the key concepts, formulas, or problems clearly."

data class TutorUiState(
    val subject: String = "Physics",
    val level: ExplanationLevel = ExplanationLevel.INTERMEDIATE,
    val draftText: String = "",
    val isResponding: Boolean = false,
    val activeStreamingSubject: String? = null,
    val streamingReply: String = "",
    val error: String? = null,
    val lastFailedQuestion: String? = null,
    val lastFailedAttachments: List<TutorAttachment> = emptyList(),
    val pendingAttachmentsBySubject: Map<String, List<TutorAttachment>> = emptyMap(),
    val isProcessingAttachment: Boolean = false,
    val attachmentError: String? = null,
) {
    val activePendingAttachments: List<TutorAttachment>
        get() = pendingAttachmentsBySubject[subject].orEmpty()

    val isStreamingForCurrentSubject: Boolean
        get() = isResponding && (activeStreamingSubject == null || activeStreamingSubject == subject)
}

@OptIn(ExperimentalCoroutinesApi::class)
class TutorViewModel(
    private val repository: MindForgeRepository,
    private val preferencesStore: PreferencesStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow(TutorUiState())
    val uiState: StateFlow<TutorUiState> = _uiState.asStateFlow()

    // Strictly isolated per-subject conversation history.
    val messages: StateFlow<List<TutorMessage>> = _uiState
        .map { it.subject }
        .distinctUntilChanged()
        .flatMapLatest { subject -> repository.observeTutorHistory(subject) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList(),
        )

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
        if (subject == _uiState.value.subject) return
        _uiState.update {
            it.copy(
                subject = subject,
                error = null,
                attachmentError = null,
            )
        }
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

    fun clearAttachmentError() {
        _uiState.update { it.copy(attachmentError = null) }
    }

    fun createCameraCaptureUri(): Pair<Uri, File>? {
        val manager = repository.tutorAttachments ?: return null
        return runCatching { manager.createCameraCaptureUri() }
            .onFailure {
                Log.e(TAG, "Failed to create camera capture URI", it)
                _uiState.update { state ->
                    state.copy(attachmentError = "Unable to prepare camera capture storage.")
                }
            }
            .getOrNull()
    }

    fun discardTempCameraFile(file: File?) {
        if (file == null) return
        viewModelScope.launch {
            repository.tutorAttachments?.deleteTempCameraFile(file)
        }
    }

    fun tryPersistReadPermission(uris: List<Uri>) {
        val manager = repository.tutorAttachments ?: return
        uris.forEach { manager.tryTakePersistableReadPermission(it) }
    }

    fun addAttachmentsFromUris(uris: List<Uri>, fromCamera: Boolean = false) {
        val manager = repository.tutorAttachments ?: run {
            _uiState.update { it.copy(attachmentError = "Attachment storage is unavailable.") }
            return
        }
        if (uris.isEmpty()) return
        val targetSubject = _uiState.value.subject
        val existingCount = _uiState.value.pendingAttachmentsBySubject[targetSubject].orEmpty().size
        val remainingSlots = TutorAttachmentManager.MAX_ATTACHMENTS_PER_MESSAGE - existingCount
        if (remainingSlots <= 0) {
            _uiState.update {
                it.copy(
                    attachmentError = "You can attach up to ${TutorAttachmentManager.MAX_ATTACHMENTS_PER_MESSAGE} files per message."
                )
            }
            return
        }

        val acceptedUris = uris.take(remainingSlots)
        val skippedCount = uris.size - acceptedUris.size

        viewModelScope.launch {
            _uiState.update { it.copy(isProcessingAttachment = true, attachmentError = null) }
            val imported = mutableListOf<TutorAttachment>()
            var lastError: String? = if (skippedCount > 0) {
                "Only the first $remainingSlots file(s) were added (max ${TutorAttachmentManager.MAX_ATTACHMENTS_PER_MESSAGE} per message)."
            } else null

            for (uri in acceptedUris) {
                val res = manager.importFromUri(uri, fromCamera = fromCamera)
                res.onSuccess { imported.add(it) }
                    .onFailure { err ->
                        lastError = err.message ?: "Failed to attach one of the selected files."
                    }
            }

            if (imported.isNotEmpty()) {
                _uiState.update { state ->
                    val currentMap = state.pendingAttachmentsBySubject.toMutableMap()
                    val updatedList = currentMap[targetSubject].orEmpty() + imported
                    currentMap[targetSubject] = updatedList
                    state.copy(
                        pendingAttachmentsBySubject = currentMap,
                        isProcessingAttachment = false,
                        attachmentError = lastError,
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isProcessingAttachment = false,
                        attachmentError = lastError ?: "No compatible files could be attached.",
                    )
                }
            }
        }
    }

    fun importCameraCapture(
        uri: Uri,
        tempFile: File?,
        replaceAttachmentId: String? = null,
    ) {
        val manager = repository.tutorAttachments ?: run {
            discardTempCameraFile(tempFile)
            _uiState.update { it.copy(attachmentError = "Attachment storage is unavailable.") }
            return
        }
        val targetSubject = _uiState.value.subject
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessingAttachment = true, attachmentError = null) }
            val result = manager.importFromUri(uri, fromCamera = true)
            manager.deleteTempCameraFile(tempFile)
            result.onSuccess { newAttachment ->
                var replacedPath: String? = null
                _uiState.update { state ->
                    val map = state.pendingAttachmentsBySubject.toMutableMap()
                    val current = map[targetSubject].orEmpty()
                    val updated = if (replaceAttachmentId != null) {
                        val idx = current.indexOfFirst { it.id == replaceAttachmentId }
                        if (idx >= 0) {
                            replacedPath = current[idx].localFilePath
                            current.toMutableList().apply { set(idx, newAttachment) }
                        } else {
                            if (current.size < TutorAttachmentManager.MAX_ATTACHMENTS_PER_MESSAGE) current + newAttachment else current
                        }
                    } else {
                        if (current.size < TutorAttachmentManager.MAX_ATTACHMENTS_PER_MESSAGE) current + newAttachment else current
                    }
                    map[targetSubject] = updated
                    state.copy(
                        pendingAttachmentsBySubject = map,
                        isProcessingAttachment = false,
                        attachmentError = null,
                    )
                }
                if (replacedPath != null) {
                    manager.deleteLocalAttachment(replacedPath)
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isProcessingAttachment = false,
                        attachmentError = err.message ?: "Failed to process captured photo.",
                    )
                }
            }
        }
    }

    fun removePendingAttachment(attachmentId: String) {
        val targetSubject = _uiState.value.subject
        val removed = _uiState.value.pendingAttachmentsBySubject[targetSubject]
            ?.firstOrNull { it.id == attachmentId } ?: return
        _uiState.update { state ->
            val map = state.pendingAttachmentsBySubject.toMutableMap()
            val updated = map[targetSubject].orEmpty().filterNot { it.id == attachmentId }
            if (updated.isEmpty()) map.remove(targetSubject) else map[targetSubject] = updated
            state.copy(pendingAttachmentsBySubject = map, attachmentError = null)
        }
        viewModelScope.launch {
            repository.tutorAttachments?.deleteLocalAttachment(removed.localFilePath)
        }
    }

    fun sendQuestion(
        rawQuestion: String,
        saveUserMessage: Boolean = true,
        historyOverride: List<TutorMessage>? = null,
        attachmentsOverride: List<TutorAttachment>? = null,
    ) {
        if (_uiState.value.isResponding || replyJob?.isActive == true) return
        if (_uiState.value.isProcessingAttachment) return

        val currentSubject = _uiState.value.subject
        val currentLevel = _uiState.value.level
        val attachmentsToSend = attachmentsOverride ?: if (saveUserMessage) {
            _uiState.value.pendingAttachmentsBySubject[currentSubject].orEmpty()
        } else {
            emptyList()
        }

        val trimmed = rawQuestion.trim()
        val question = when {
            trimmed.isNotEmpty() -> trimmed
            attachmentsToSend.isNotEmpty() -> DEFAULT_ATTACHMENT_PROMPT
            else -> return
        }

        // On retry (saveUserMessage = false), never send the trailing duplicate user message in history.
        val historySnapshot = historyOverride ?: if (!saveUserMessage) {
            val all = messages.value.filter { it.subject.equals(currentSubject, ignoreCase = true) }
            val last = all.lastOrNull()
            if (last != null && last.role == "user" && last.content.trim() == question) {
                all.dropLast(1)
            } else {
                all
            }
        } else {
            messages.value.filter { it.subject.equals(currentSubject, ignoreCase = true) }
        }

        if (saveUserMessage) {
            clearDraft()
            if (attachmentsToSend.isNotEmpty()) {
                _uiState.update { state ->
                    val map = state.pendingAttachmentsBySubject.toMutableMap()
                    map.remove(currentSubject)
                    state.copy(pendingAttachmentsBySubject = map, attachmentError = null)
                }
            }
        }

        _uiState.update {
            it.copy(
                isResponding = true,
                activeStreamingSubject = currentSubject,
                streamingReply = "",
                error = null,
                lastFailedQuestion = null,
                lastFailedAttachments = emptyList(),
            )
        }

        replyJob = viewModelScope.launch {
            if (saveUserMessage) {
                repository.saveTutorMessage(
                    role = "user",
                    content = question,
                    subject = currentSubject,
                    level = currentLevel,
                    attachments = attachmentsToSend,
                )
            }

            val buffer = StringBuilder()
            try {
                // Build inline/extracted payloads strictly on explicit user Send (never beforehand).
                val payloads = if (attachmentsToSend.isNotEmpty()) {
                    repository.tutorAttachments?.buildPayloads(attachmentsToSend).orEmpty()
                } else {
                    emptyList()
                }

                repository.streamTutorReply(
                    history = historySnapshot,
                    question = question,
                    subject = currentSubject,
                    level = currentLevel,
                    attachments = payloads,
                ).collect { delta ->
                    buffer.append(delta)
                    _uiState.update { it.copy(streamingReply = buffer.toString()) }
                }

                val finalReply = buffer.toString().trim()
                if (finalReply.isNotEmpty()) {
                    repository.saveTutorMessage(
                        role = "model",
                        content = finalReply,
                        subject = currentSubject,
                        level = currentLevel,
                    )
                    repository.recordSession(
                        activityType = "TUTOR",
                        subject = currentSubject,
                        title = question.take(40),
                        durationMinutes = 4,
                    )
                    _uiState.update {
                        it.copy(
                            isResponding = false,
                            activeStreamingSubject = null,
                            streamingReply = "",
                            lastFailedQuestion = null,
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isResponding = false,
                            activeStreamingSubject = null,
                            streamingReply = "",
                            error = "AI Tutor returned an empty reply. Please retry.",
                            lastFailedQuestion = question,
                            lastFailedAttachments = attachmentsToSend,
                        )
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Tutor stream timed out", e)
                _uiState.update {
                    it.copy(
                        isResponding = false,
                        activeStreamingSubject = null,
                        streamingReply = "",
                        error = friendlyAiError(e),
                        lastFailedQuestion = question,
                        lastFailedAttachments = attachmentsToSend,
                    )
                }
            } catch (e: CancellationException) {
                _uiState.update {
                    it.copy(
                        isResponding = false,
                        activeStreamingSubject = null,
                        streamingReply = "",
                    )
                }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Tutor stream failed [cause=${rootCauseSummary(e)}]", e)
                _uiState.update {
                    it.copy(
                        isResponding = false,
                        activeStreamingSubject = null,
                        streamingReply = "",
                        error = friendlyAiError(e),
                        lastFailedQuestion = question,
                        lastFailedAttachments = attachmentsToSend,
                    )
                }
            }
        }
    }

    fun retryLastFailed() {
        val lastUser = messages.value.lastOrNull()?.takeIf { it.role == "user" }
        val failed = _uiState.value.lastFailedQuestion ?: lastUser?.content ?: return
        val fromDb = lastUser?.let { decodeTutorAttachments(it.attachmentsJson) }.orEmpty()
        val attachments = if (fromDb.isNotEmpty()) fromDb else _uiState.value.lastFailedAttachments
        sendQuestion(
            rawQuestion = failed,
            saveUserMessage = false,
            attachmentsOverride = attachments,
        )
    }

    fun retryUnansweredUserMessage(userMessage: TutorMessage) {
        if (_uiState.value.isResponding || replyJob?.isActive == true) return
        val currentSubject = _uiState.value.subject
        val all = messages.value.filter { it.subject.equals(currentSubject, ignoreCase = true) }
        val idx = all.indexOfFirst { it.id == userMessage.id }
        val priorHistory = if (idx >= 0) all.subList(0, idx) else all
        val savedAttachments = decodeTutorAttachments(userMessage.attachmentsJson)
        sendQuestion(
            rawQuestion = userMessage.content,
            saveUserMessage = false,
            historyOverride = priorHistory,
            attachmentsOverride = savedAttachments,
        )
    }

    fun regenerateLastResponse(modelMessage: TutorMessage) {
        if (_uiState.value.isResponding || replyJob?.isActive == true) return
        val currentSubject = _uiState.value.subject
        val currentLevel = _uiState.value.level
        val all = messages.value.filter { it.subject.equals(currentSubject, ignoreCase = true) }
        val modelIndex = all.indexOfFirst { it.id == modelMessage.id }
        val precedingUserIndex = if (modelIndex > 0) {
            (modelIndex - 1 downTo 0).firstOrNull { all[it].role == "user" } ?: -1
        } else -1
        if (precedingUserIndex < 0) return

        val precedingUser = all[precedingUserIndex]
        val cleanHistoryBefore = all.subList(0, precedingUserIndex).toList()
        val savedAttachments = decodeTutorAttachments(precedingUser.attachmentsJson)

        _uiState.update {
            it.copy(
                isResponding = true,
                activeStreamingSubject = currentSubject,
                streamingReply = "",
                error = null,
                lastFailedQuestion = null,
            )
        }

        replyJob = viewModelScope.launch {
            repository.deleteTutorMessage(modelMessage.id)
            val buffer = StringBuilder()
            try {
                val payloads = if (savedAttachments.isNotEmpty()) {
                    repository.tutorAttachments?.buildPayloads(savedAttachments).orEmpty()
                } else {
                    emptyList()
                }
                repository.streamTutorReply(
                    history = cleanHistoryBefore,
                    question = precedingUser.content,
                    subject = currentSubject,
                    level = currentLevel,
                    attachments = payloads,
                ).collect { delta ->
                    buffer.append(delta)
                    _uiState.update { it.copy(streamingReply = buffer.toString()) }
                }
                val finalReply = buffer.toString().trim()
                if (finalReply.isNotEmpty()) {
                    repository.saveTutorMessage(
                        role = "model",
                        content = finalReply,
                        subject = currentSubject,
                        level = currentLevel,
                    )
                    _uiState.update {
                        it.copy(
                            isResponding = false,
                            activeStreamingSubject = null,
                            streamingReply = "",
                            lastFailedQuestion = null,
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isResponding = false,
                            activeStreamingSubject = null,
                            streamingReply = "",
                            error = "AI Tutor returned an empty reply. Please retry.",
                            lastFailedQuestion = precedingUser.content,
                            lastFailedAttachments = savedAttachments,
                        )
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Tutor regenerate timed out", e)
                _uiState.update {
                    it.copy(
                        isResponding = false,
                        activeStreamingSubject = null,
                        streamingReply = "",
                        error = friendlyAiError(e),
                        lastFailedQuestion = precedingUser.content,
                        lastFailedAttachments = savedAttachments,
                    )
                }
            } catch (e: CancellationException) {
                _uiState.update {
                    it.copy(
                        isResponding = false,
                        activeStreamingSubject = null,
                        streamingReply = "",
                    )
                }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Tutor regenerate failed [cause=${rootCauseSummary(e)}]", e)
                _uiState.update {
                    it.copy(
                        isResponding = false,
                        activeStreamingSubject = null,
                        streamingReply = "",
                        error = friendlyAiError(e),
                        lastFailedQuestion = precedingUser.content,
                        lastFailedAttachments = savedAttachments,
                    )
                }
            }
        }
    }

    fun cancelResponse() {
        replyJob?.cancel()
        replyJob = null
        _uiState.update {
            it.copy(
                isResponding = false,
                activeStreamingSubject = null,
                streamingReply = "",
            )
        }
    }

    fun clearConversation() {
        val targetSubject = _uiState.value.subject
        if (_uiState.value.activeStreamingSubject == targetSubject) {
            cancelResponse()
        }
        viewModelScope.launch {
            repository.clearTutorHistoryForSubject(targetSubject)
            _uiState.update {
                it.copy(
                    error = null,
                    lastFailedQuestion = null,
                    lastFailedAttachments = emptyList(),
                )
            }
        }
    }

    fun dismissError() {
        _uiState.update { it.copy(error = null) }
    }
}
