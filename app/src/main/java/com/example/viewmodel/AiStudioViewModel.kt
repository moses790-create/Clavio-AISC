package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.ClavioAiRepository
import com.example.data.MarkWeightage
import com.example.data.NoteAiTool
import com.example.data.QuizDifficulty
import com.example.data.QuizQuestion
import com.example.data.StudyNote
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private const val AI_VM_TAG = "AiStudioViewModel"

sealed interface AiTextUiState {
    data object Idle : AiTextUiState
    data object Loading : AiTextUiState
    data class Streaming(val text: String) : AiTextUiState
    data class Success(val text: String) : AiTextUiState
    data class Error(val message: String) : AiTextUiState
}

sealed interface QuizPlayerUiState {
    data object Setup : QuizPlayerUiState
    data object Loading : QuizPlayerUiState
    data class Active(
        val subject: String,
        val topic: String,
        val difficulty: QuizDifficulty,
        val questions: List<QuizQuestion>,
        val currentIndex: Int = 0,
        val selectedOptionIndex: Int? = null,
        val answeredCorrectly: List<Boolean> = emptyList(),
        val missedConceptTags: List<String> = emptyList()
    ) : QuizPlayerUiState

    data class Completed(
        val subject: String,
        val topic: String,
        val difficulty: QuizDifficulty,
        val correctCount: Int,
        val totalCount: Int,
        val weakTopics: List<String>
    ) : QuizPlayerUiState

    data class Error(val message: String) : QuizPlayerUiState
}

class AiStudioViewModel(
    apiKeyProvider: () -> String
) : ViewModel() {

    private val aiRepository = ClavioAiRepository(apiKeyProvider)

    override fun onCleared() {
        super.onCleared()
        aiRepository.close()
    }

    // ---- Exam Answer Writer State ----
    private val _answerSubject = MutableStateFlow("")
    val answerSubject: StateFlow<String> = _answerSubject.asStateFlow()

    private val _answerTopic = MutableStateFlow("")
    val answerTopic: StateFlow<String> = _answerTopic.asStateFlow()

    private val _selectedWeightage = MutableStateFlow(MarkWeightage.TEN_MARKS)
    val selectedWeightage: StateFlow<MarkWeightage> = _selectedWeightage.asStateFlow()

    private val _answerUiState = MutableStateFlow<AiTextUiState>(AiTextUiState.Idle)
    val answerUiState: StateFlow<AiTextUiState> = _answerUiState.asStateFlow()

    private var answerJob: Job? = null

    fun setAnswerSubject(value: String) {
        _answerSubject.value = value
    }

    fun setAnswerTopic(value: String) {
        _answerTopic.value = value
    }

    fun setMarkWeightage(weightage: MarkWeightage) {
        _selectedWeightage.value = weightage
    }

    fun generateExamAnswer() {
        val subject = _answerSubject.value.trim()
        val topic = _answerTopic.value.trim()
        if (subject.isEmpty() || topic.isEmpty()) {
            _answerUiState.value = AiTextUiState.Error("Enter both a subject name and a question or topic.")
            return
        }
        val weightage = _selectedWeightage.value
        answerJob?.cancel()
        answerJob = viewModelScope.launch {
            _answerUiState.value = AiTextUiState.Loading
            try {
                val fullText = aiRepository.streamExamAnswer(
                    subject = subject,
                    topicOrQuestion = topic,
                    weightage = weightage
                ) { partial ->
                    _answerUiState.value = AiTextUiState.Streaming(partial)
                }
                if (fullText.isNotBlank()) {
                    _answerUiState.value = AiTextUiState.Success(fullText)
                } else {
                    _answerUiState.value = AiTextUiState.Error("Clavio AI returned an empty answer. Try again.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(AI_VM_TAG, "Exam answer timed out", e)
                _answerUiState.value = AiTextUiState.Error("Request timed out. Please retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(AI_VM_TAG, "Exam answer generation failed", e)
                _answerUiState.value = AiTextUiState.Error(
                    e.localizedMessage ?: "Failed to generate exam answer."
                )
            }
        }
    }

    // ---- 1-Tap Note AI Study Tools ----
    private val _noteToolState = MutableStateFlow<AiTextUiState>(AiTextUiState.Idle)
    val noteToolState: StateFlow<AiTextUiState> = _noteToolState.asStateFlow()

    private val _activeNoteTool = MutableStateFlow<NoteAiTool?>(null)
    val activeNoteTool: StateFlow<NoteAiTool?> = _activeNoteTool.asStateFlow()

    private var noteToolJob: Job? = null

    fun clearNoteToolState() {
        noteToolJob?.cancel()
        _noteToolState.value = AiTextUiState.Idle
        _activeNoteTool.value = null
    }

    fun runNoteAiTool(note: StudyNote, tool: NoteAiTool) {
        noteToolJob?.cancel()
        _activeNoteTool.value = tool
        noteToolJob = viewModelScope.launch {
            _noteToolState.value = AiTextUiState.Loading
            try {
                val text = aiRepository.streamNoteStudyTool(
                    noteTitle = note.title,
                    subject = note.subject,
                    noteContent = note.content.ifBlank { note.title },
                    keyFormulas = note.keyFormulas,
                    tool = tool
                ) { partial ->
                    _noteToolState.value = AiTextUiState.Streaming(partial)
                }
                if (text.isNotBlank()) {
                    _noteToolState.value = AiTextUiState.Success(text)
                } else {
                    _noteToolState.value = AiTextUiState.Error("Empty response from AI. Please retry.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(AI_VM_TAG, "Note AI tool timed out", e)
                _noteToolState.value = AiTextUiState.Error("AI request timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(AI_VM_TAG, "Note AI tool failed", e)
                _noteToolState.value = AiTextUiState.Error(
                    e.localizedMessage ?: "AI tool failed. Please retry."
                )
            }
        }
    }

    // ---- Practice Quiz State ----
    private val _quizSubject = MutableStateFlow("")
    val quizSubject: StateFlow<String> = _quizSubject.asStateFlow()

    private val _quizTopic = MutableStateFlow("")
    val quizTopic: StateFlow<String> = _quizTopic.asStateFlow()

    private val _quizQuestionCount = MutableStateFlow(5)
    val quizQuestionCount: StateFlow<Int> = _quizQuestionCount.asStateFlow()

    private val _quizDifficulty = MutableStateFlow(QuizDifficulty.UNIVERSITY_EXAM)
    val quizDifficulty: StateFlow<QuizDifficulty> = _quizDifficulty.asStateFlow()

    private val _selectedNoteForQuiz = MutableStateFlow<StudyNote?>(null)
    val selectedNoteForQuiz: StateFlow<StudyNote?> = _selectedNoteForQuiz.asStateFlow()

    private val _quizState = MutableStateFlow<QuizPlayerUiState>(QuizPlayerUiState.Setup)
    val quizState: StateFlow<QuizPlayerUiState> = _quizState.asStateFlow()

    fun setQuizSubject(value: String) {
        _quizSubject.value = value
    }

    fun setQuizTopic(value: String) {
        _quizTopic.value = value
    }

    fun setQuizQuestionCount(count: Int) {
        _quizQuestionCount.value = count
    }

    fun setQuizDifficulty(difficulty: QuizDifficulty) {
        _quizDifficulty.value = difficulty
    }

    fun pickNoteForQuiz(note: StudyNote?) {
        _selectedNoteForQuiz.value = note
        if (note != null) {
            _quizSubject.value = note.subject
            _quizTopic.value = note.title
        }
    }

    fun resetQuizToSetup() {
        _quizState.value = QuizPlayerUiState.Setup
    }

    fun startPracticeQuiz() {
        val subject = _quizSubject.value.trim()
        val topic = _quizTopic.value.trim()
        val note = _selectedNoteForQuiz.value
        if (subject.isEmpty() || topic.isEmpty()) {
            _quizState.value = QuizPlayerUiState.Error("Enter a subject and topic (or pick a note from your Vault).")
            return
        }
        val count = _quizQuestionCount.value
        val difficulty = _quizDifficulty.value
        viewModelScope.launch {
            _quizState.value = QuizPlayerUiState.Loading
            try {
                val questions = aiRepository.generatePracticeQuiz(
                    subject = subject,
                    topic = topic,
                    sourceNoteContent = note?.let { "${it.content}\n${it.keyFormulas}" },
                    questionCount = count,
                    difficulty = difficulty
                )
                _quizState.value = QuizPlayerUiState.Active(
                    subject = subject,
                    topic = topic,
                    difficulty = difficulty,
                    questions = questions
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(AI_VM_TAG, "Quiz generation timed out", e)
                _quizState.value = QuizPlayerUiState.Error("Quiz generation timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(AI_VM_TAG, "Quiz generation failed", e)
                _quizState.value = QuizPlayerUiState.Error(
                    e.localizedMessage ?: "Failed to generate practice quiz."
                )
            }
        }
    }

    fun selectQuizOption(optionIndex: Int) {
        val active = _quizState.value as? QuizPlayerUiState.Active ?: return
        if (active.selectedOptionIndex != null) return
        val currentQ = active.questions[active.currentIndex]
        val isCorrect = optionIndex == currentQ.correctIndex
        val updatedMissed = if (isCorrect) {
            active.missedConceptTags
        } else {
            active.missedConceptTags + currentQ.conceptTag
        }
        _quizState.value = active.copy(
            selectedOptionIndex = optionIndex,
            answeredCorrectly = active.answeredCorrectly + isCorrect,
            missedConceptTags = updatedMissed
        )
    }

    fun advanceQuizQuestion(
        onCompleted: (subject: String, topic: String, difficulty: QuizDifficulty, correct: Int, total: Int, weakTopics: List<String>) -> Unit
    ) {
        val active = _quizState.value as? QuizPlayerUiState.Active ?: return
        val nextIndex = active.currentIndex + 1
        if (nextIndex < active.questions.size) {
            _quizState.value = active.copy(
                currentIndex = nextIndex,
                selectedOptionIndex = null
            )
        } else {
            val correctCount = active.answeredCorrectly.count { it }
            val totalCount = active.questions.size
            val weakTopics = active.missedConceptTags.distinct()
            _quizState.value = QuizPlayerUiState.Completed(
                subject = active.subject,
                topic = active.topic,
                difficulty = active.difficulty,
                correctCount = correctCount,
                totalCount = totalCount,
                weakTopics = weakTopics
            )
            onCompleted(active.subject, active.topic, active.difficulty, correctCount, totalCount, weakTopics)
        }
    }
}
