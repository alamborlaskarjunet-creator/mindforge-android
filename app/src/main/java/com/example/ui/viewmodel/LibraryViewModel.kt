package com.example.ui.viewmodel

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.friendlyAiError
import com.example.data.local.FolderEntity
import com.example.data.local.GeneratedNote
import com.example.data.local.NoteCategory
import com.example.data.local.StudyMaterial
import com.example.data.repository.MindForgeRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "LibraryViewModel"

data class NoteGenerationState(
    val activeCategory: NoteCategory = NoteCategory.SUMMARY,
    val isGenerating: Boolean = false,
    val streamingText: String = "",
    val generatedNoteText: String? = null,
    val error: String? = null,
    val savedBanner: String? = null,
)

class LibraryViewModel(
    private val repository: MindForgeRepository,
) : ViewModel() {

    val allMaterials: StateFlow<List<StudyMaterial>> = repository.allMaterials.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
    )

    val folders: StateFlow<List<FolderEntity>> = repository.folders.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
    )

    private val _selectedMaterial = MutableStateFlow<StudyMaterial?>(null)
    val selectedMaterial: StateFlow<StudyMaterial?> = _selectedMaterial.asStateFlow()

    private val _materialNotes = MutableStateFlow<List<GeneratedNote>>(emptyList())
    val materialNotes: StateFlow<List<GeneratedNote>> = _materialNotes.asStateFlow()

    private val _noteGenState = MutableStateFlow(NoteGenerationState())
    val noteGenState: StateFlow<NoteGenerationState> = _noteGenState.asStateFlow()

    private val _importMessage = MutableStateFlow<String?>(null)
    val importMessage: StateFlow<String?> = _importMessage.asStateFlow()

    private val _isImporting = MutableStateFlow(false)
    val isImporting: StateFlow<Boolean> = _isImporting.asStateFlow()

    private var materialObserveJob: Job? = null
    private var notesObserveJob: Job? = null
    private var generationJob: Job? = null

    fun openMaterial(materialId: Long) {
        materialObserveJob?.cancel()
        notesObserveJob?.cancel()
        cancelGeneration()
        _noteGenState.value = NoteGenerationState()

        viewModelScope.launch { repository.touchMaterialOpened(materialId) }
        materialObserveJob = viewModelScope.launch {
            repository.observeMaterial(materialId).collect { _selectedMaterial.value = it }
        }
        notesObserveJob = viewModelScope.launch {
            repository.observeNotesForMaterial(materialId).collect { _materialNotes.value = it }
        }
    }

    fun addManualText(
        title: String,
        subject: String,
        content: String,
        folder: String = "",
        tags: String = "",
        onCreated: (Long) -> Unit,
    ) {
        if (content.isBlank()) {
            _importMessage.value = "Please enter some study text before saving."
            return
        }
        viewModelScope.launch {
            val id = repository.addTextMaterial(title, subject, content, folder, tags)
            _importMessage.value = "Study material saved locally."
            onCreated(id)
        }
    }

    fun importFile(uri: Uri, subject: String, onCreated: (Long) -> Unit) {
        if (_isImporting.value) return
        _isImporting.value = true
        _importMessage.value = null
        viewModelScope.launch {
            try {
                repository.importDocument(uri, subject)
                    .onSuccess { id ->
                        _importMessage.value = "Document imported privately to your device."
                        onCreated(id)
                    }
                    .onFailure { err ->
                        _importMessage.value = err.localizedMessage ?: "Failed to import document."
                    }
            } finally {
                _isImporting.value = false
            }
        }
    }

    fun clearImportMessage() {
        _importMessage.value = null
    }

    fun renameMaterial(id: Long, newTitle: String) {
        viewModelScope.launch { repository.renameMaterial(id, newTitle) }
    }

    fun togglePinned(material: StudyMaterial) {
        viewModelScope.launch { repository.setMaterialPinned(material.id, !material.isPinned) }
    }

    fun toggleFavorite(material: StudyMaterial) {
        viewModelScope.launch { repository.setMaterialFavorite(material.id, !material.isFavorite) }
    }

    fun updateOrganization(id: Long, folder: String, tags: String) {
        viewModelScope.launch { repository.updateMaterialOrganization(id, folder, tags) }
    }

    fun createFolder(name: String) {
        viewModelScope.launch { repository.createFolder(name) }
    }

    fun toggleMaterialCompleted(material: StudyMaterial) {
        viewModelScope.launch {
            repository.setMaterialCompleted(
                id = material.id,
                completed = !material.isCompleted,
                subject = material.subject,
                title = material.title,
            )
        }
    }

    fun deleteMaterial(material: StudyMaterial, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteMaterial(material)
            onDeleted()
        }
    }

    fun selectCategory(category: NoteCategory) {
        _noteGenState.update { it.copy(activeCategory = category, error = null, savedBanner = null) }
    }

    fun generateNote(material: StudyMaterial, category: NoteCategory) {
        if (_noteGenState.value.isGenerating) return
        generationJob?.cancel()

        _noteGenState.value = NoteGenerationState(
            activeCategory = category,
            isGenerating = true,
            streamingText = "",
        )

        generationJob = viewModelScope.launch {
            val buffer = StringBuilder()
            try {
                val stream = repository.streamNoteFromAi(material, category)
                stream.collect { delta ->
                    buffer.append(delta)
                    _noteGenState.update { it.copy(streamingText = buffer.toString()) }
                }
                val finalText = buffer.toString().trim()
                if (finalText.isBlank()) {
                    _noteGenState.update {
                        it.copy(
                            isGenerating = false,
                            error = "Gemini returned an empty note. Please try again.",
                        )
                    }
                } else {
                    repository.saveGeneratedNote(
                        materialId = material.id,
                        category = category,
                        title = "${material.title} — ${category.label}",
                        content = finalText,
                        subject = material.subject,
                        folder = material.folder,
                        tags = material.tags,
                    )
                    _noteGenState.update {
                        it.copy(
                            isGenerating = false,
                            streamingText = "",
                            generatedNoteText = finalText,
                            savedBanner = "Saved ${category.label} locally for offline study.",
                        )
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Note generation timed out", e)
                _noteGenState.update {
                    it.copy(isGenerating = false, error = friendlyAiError(e))
                }
            } catch (e: CancellationException) {
                _noteGenState.update { it.copy(isGenerating = false, streamingText = "") }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Note generation failed", e)
                _noteGenState.update {
                    it.copy(isGenerating = false, error = friendlyAiError(e))
                }
            }
        }
    }

    fun cancelGeneration() {
        generationJob?.cancel()
        generationJob = null
        _noteGenState.update { it.copy(isGenerating = false, streamingText = "") }
    }

    fun saveCustomNote(material: StudyMaterial, title: String, content: String, folder: String, tags: String) {
        if (content.isBlank()) return
        viewModelScope.launch {
            repository.saveGeneratedNote(
                materialId = material.id,
                category = NoteCategory.DETAILED,
                title = title.trim().ifBlank { "${material.title} — Note" },
                content = content.trim(),
                subject = material.subject,
                sourceGrounded = false,
                folder = folder,
                tags = tags,
            )
            _noteGenState.update { it.copy(savedBanner = "Note saved locally.") }
        }
    }

    fun updateNote(note: GeneratedNote) {
        viewModelScope.launch {
            repository.updateNote(note)
            _noteGenState.update { it.copy(savedBanner = "Note updated.") }
        }
    }

    fun toggleNotePinned(note: GeneratedNote) {
        viewModelScope.launch { repository.setNotePinned(note.id, !note.isPinned) }
    }

    fun toggleNoteFavorite(note: GeneratedNote) {
        viewModelScope.launch { repository.setNoteFavorite(note.id, !note.isFavorite) }
    }

    fun deleteNote(noteId: Long) {
        viewModelScope.launch { repository.deleteNote(noteId) }
    }

    fun generateMapFromMaterial(material: StudyMaterial, onCreated: (Long) -> Unit) {
        if (_noteGenState.value.isGenerating) return
        _noteGenState.update { it.copy(isGenerating = true, error = null, savedBanner = null) }
        generationJob = viewModelScope.launch {
            try {
                val mapId = repository.generateKnowledgeMapFromMaterial(material)
                _noteGenState.update {
                    it.copy(isGenerating = false, savedBanner = "KnowledgeMap created from this material.")
                }
                onCreated(mapId)
            } catch (e: CancellationException) {
                _noteGenState.update { it.copy(isGenerating = false) }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Map generation from material failed", e)
                _noteGenState.update { it.copy(isGenerating = false, error = friendlyAiError(e)) }
            }
        }
    }
}
