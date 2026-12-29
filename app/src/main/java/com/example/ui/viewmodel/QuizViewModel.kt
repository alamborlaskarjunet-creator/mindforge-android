package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.friendlyAiError
import com.example.data.local.Quiz
import com.example.data.local.QuizAttempt
import com.example.data.local.QuizDifficulty
import com.example.data.local.QuizQuestion
import com.example.data.local.StudyMaterial
import com.example.data.repository.MindForgeRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "QuizViewModel"

enum class QuizPhase {
    SETUP, ACTIVE, RESULTS, HISTORY
}

data class ActiveQuizState(
    val quiz: Quiz,
    val questions: List<QuizQuestion>,
    val currentIndex: Int = 0,
    val selectedOption: Int? = null,
    val isSubmitted: Boolean = false,
    val correctCount: Int = 0,
    val weakTopics: List<String> = emptyList(),
    val userAnswers: Map<Int, Int> = emptyMap(),
)

data class QuizUiState(
    val phase: QuizPhase = QuizPhase.SETUP,
    val selectedMaterialId: Long? = null,
    val subject: String = "Physics",
    val difficulty: QuizDifficulty = QuizDifficulty.MEDIUM,
    val questionCount: Int = 5,
    val includeMcq: Boolean = true,
    val includeTrueFalse: Boolean = true,
    val isGenerating: Boolean = false,
    val error: String? = null,
    val active: ActiveQuizState? = null,
)

class QuizViewModel(
    private val repository: MindForgeRepository,
) : ViewModel() {

    val materials: StateFlow<List<StudyMaterial>> = repository.allMaterials.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
    )

    val savedQuizzes: StateFlow<List<Quiz>> = repository.allQuizzes.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
    )

    val attempts: StateFlow<List<QuizAttempt>> = repository.allAttempts.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
    )

    private val _uiState = MutableStateFlow(QuizUiState())
    val uiState: StateFlow<QuizUiState> = _uiState.asStateFlow()

    private var generateJob: Job? = null

    fun setPhase(phase: QuizPhase) {
        _uiState.update { it.copy(phase = phase, error = null) }
    }

    fun selectMaterial(material: StudyMaterial?) {
        _uiState.update {
            it.copy(
                selectedMaterialId = material?.id,
                subject = material?.subject ?: it.subject,
                error = null,
            )
        }
    }

    fun selectMaterialById(id: Long) {
        viewModelScope.launch {
            val mat = repository.getMaterial(id)
            if (mat != null) {
                _uiState.update {
                    it.copy(selectedMaterialId = mat.id, subject = mat.subject, phase = QuizPhase.SETUP)
                }
            }
        }
    }

    fun setSubject(subject: String) = _uiState.update { it.copy(subject = subject) }
    fun setDifficulty(difficulty: QuizDifficulty) = _uiState.update { it.copy(difficulty = difficulty) }
    fun setQuestionCount(count: Int) = _uiState.update { it.copy(questionCount = count.coerceIn(3, 10)) }
    fun toggleMcq() = _uiState.update {
        val next = !it.includeMcq
        if (!next && !it.includeTrueFalse) it else it.copy(includeMcq = next)
    }
    fun toggleTf() = _uiState.update {
        val next = !it.includeTrueFalse
        if (!next && !it.includeMcq) it else it.copy(includeTrueFalse = next)
    }

    fun generateQuiz() {
        val state = _uiState.value
        if (state.isGenerating) return
        generateJob?.cancel()
        _uiState.update { it.copy(isGenerating = true, error = null) }

        generateJob = viewModelScope.launch {
            try {
                val material = state.selectedMaterialId?.let { repository.getMaterial(it) }
                val (quiz, questions) = repository.generateAndSaveQuiz(
                    material = material,
                    subject = state.subject,
                    difficulty = state.difficulty,
                    questionCount = state.questionCount,
                    includeMcq = state.includeMcq,
                    includeTf = state.includeTrueFalse,
                )
                _uiState.update {
                    it.copy(
                        isGenerating = false,
                        phase = QuizPhase.ACTIVE,
                        active = ActiveQuizState(quiz = quiz, questions = questions),
                    )
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(isGenerating = false) }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Quiz generation failed", e)
                _uiState.update { it.copy(isGenerating = false, error = friendlyAiError(e)) }
            }
        }
    }

    fun cancelGeneration() {
        generateJob?.cancel()
        generateJob = null
        _uiState.update { it.copy(isGenerating = false) }
    }

    fun retakeActiveQuiz() {
        val active = _uiState.value.active ?: return
        _uiState.update {
            it.copy(
                phase = QuizPhase.ACTIVE,
                active = ActiveQuizState(quiz = active.quiz, questions = active.questions),
            )
        }
    }

    fun retakeSavedQuiz(quizId: Long) {
        viewModelScope.launch {
            val pair = repository.getQuizWithQuestions(quizId) ?: return@launch
            if (pair.second.isEmpty()) return@launch
            _uiState.update {
                it.copy(
                    phase = QuizPhase.ACTIVE,
                    error = null,
                    active = ActiveQuizState(quiz = pair.first, questions = pair.second),
                )
            }
        }
    }

    fun deleteSavedQuiz(quizId: Long) {
        viewModelScope.launch { repository.deleteQuiz(quizId) }
    }

    fun selectOption(optionIndex: Int) {
        val active = _uiState.value.active ?: return
        if (active.isSubmitted) return
        _uiState.update { it.copy(active = active.copy(selectedOption = optionIndex)) }
    }

    fun submitAnswer() {
        val active = _uiState.value.active ?: return
        val selected = active.selectedOption ?: return
        if (active.isSubmitted) return

        val current = active.questions[active.currentIndex]
        val isCorrect = selected == current.correctIndex
        val updatedCorrect = active.correctCount + if (isCorrect) 1 else 0
        val updatedWeak = if (isCorrect) active.weakTopics else active.weakTopics + current.topicTag
        val updatedAnswers = active.userAnswers + (active.currentIndex to selected)

        _uiState.update {
            it.copy(
                active = active.copy(
                    isSubmitted = true,
                    correctCount = updatedCorrect,
                    weakTopics = updatedWeak,
                    userAnswers = updatedAnswers,
                )
            )
        }
    }

    fun nextQuestionOrFinish() {
        val active = _uiState.value.active ?: return
        if (!active.isSubmitted) return

        if (active.currentIndex < active.questions.lastIndex) {
            _uiState.update {
                it.copy(
                    active = active.copy(
                        currentIndex = active.currentIndex + 1,
                        selectedOption = null,
                        isSubmitted = false,
                    )
                )
            }
        } else {
            viewModelScope.launch {
                repository.saveQuizAttempt(
                    quiz = active.quiz,
                    correctCount = active.correctCount,
                    totalCount = active.questions.size,
                    weakTopics = active.weakTopics,
                )
            }
            _uiState.update { it.copy(phase = QuizPhase.RESULTS) }
        }
    }
}
