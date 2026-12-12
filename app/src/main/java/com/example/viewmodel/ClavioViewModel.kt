package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ClavioStudyStore
import com.example.data.ExamPlan
import com.example.data.QuizDifficulty
import com.example.data.QuizResult
import com.example.data.RevisionTask
import com.example.data.StudentProfile
import com.example.data.StudyNote
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface DataState<out T> {
    data object Loading : DataState<Nothing>
    data class Success<T>(val data: T) : DataState<T>
    data class Error(val message: String) : DataState<Nothing>
}

data class ClavioDashboardSummary(
    val profile: StudentProfile = StudentProfile(),
    val notes: List<StudyNote> = emptyList(),
    val exams: List<ExamPlan> = emptyList(),
    val tasks: List<RevisionTask> = emptyList(),
    val quizResults: List<QuizResult> = emptyList(),
    val errorMessage: String? = null
) {
    val nextUpcomingExam: ExamPlan?
        get() {
            val now = System.currentTimeMillis() - 86_400_000L
            return exams.firstOrNull { it.examDateMillis >= now } ?: exams.firstOrNull()
        }

    val completedTasksCount: Int
        get() = tasks.count { it.completed }

    val dailyProgressCompleted: Int
        get() = completedTasksCount + quizResults.count { result ->
            val ts = result.createdAt?.toDate()?.time ?: 0L
            System.currentTimeMillis() - ts < 86_400_000L
        }

    val dailyGoalFraction: Float
        get() = (dailyProgressCompleted.toFloat() / profile.dailyGoalTarget.coerceAtLeast(1)).coerceIn(0f, 1f)

    val subjectAccuracyMap: Map<String, Int>
        get() = quizResults
            .groupBy { it.subject }
            .mapValues { (_, list) ->
                val correct = list.sumOf { it.correctCount }
                val total = list.sumOf { it.totalCount }
                if (total > 0) ((correct * 100f) / total).toInt() else 0
            }

    val weakTopicsToRevise: List<Pair<String, String>>
        get() = quizResults
            .flatMap { q -> q.weakTopics.map { topic -> topic to q.subject } }
            .distinctBy { it.first.lowercase() }
            .take(12)
}

class ClavioViewModel(
    private val repository: ClavioStudyStore,
    defaultDisplayName: String
) : ViewModel() {

    val isGuestMode: Boolean
        get() = repository.isLocalGuestMode

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private val _selectedSemesterFilter = MutableStateFlow("All")
    val selectedSemesterFilter: StateFlow<String> = _selectedSemesterFilter.asStateFlow()

    private val _selectedSubjectFilter = MutableStateFlow("All")
    val selectedSubjectFilter: StateFlow<String> = _selectedSubjectFilter.asStateFlow()

    private val _noteSearchQuery = MutableStateFlow("")
    val noteSearchQuery: StateFlow<String> = _noteSearchQuery.asStateFlow()

    private fun <T> kotlinx.coroutines.flow.Flow<T>.toDataState(
        fallbackError: String
    ): StateFlow<DataState<T>> =
        map<T, DataState<T>> { DataState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                emit(DataState.Error(rootError.message ?: fallbackError))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = DataState.Loading
            )

    private val profileState: StateFlow<DataState<StudentProfile?>> =
        repository.observeProfile().toDataState("Failed to load student profile.")

    private val notesState: StateFlow<DataState<List<StudyNote>>> =
        repository.observeNotes().toDataState("Failed to load study notes.")

    private val examsState: StateFlow<DataState<List<ExamPlan>>> =
        repository.observeExams().toDataState("Failed to load exam plans.")

    private val tasksState: StateFlow<DataState<List<RevisionTask>>> =
        repository.observeTasks().toDataState("Failed to load revision checklist.")

    private val quizResultsState: StateFlow<DataState<List<QuizResult>>> =
        repository.observeQuizResults().toDataState("Failed to load quiz analytics.")

    val dashboardState: StateFlow<ClavioDashboardSummary> = combine(
        profileState,
        notesState,
        examsState,
        tasksState,
        quizResultsState
    ) { profileRes, notesRes, examsRes, tasksRes, quizzesRes ->
        val firstError = listOf(profileRes, notesRes, examsRes, tasksRes, quizzesRes)
            .filterIsInstance<DataState.Error>()
            .firstOrNull()?.message

        ClavioDashboardSummary(
            profile = (profileRes as? DataState.Success)?.data ?: StudentProfile(),
            notes = (notesRes as? DataState.Success)?.data ?: emptyList(),
            exams = (examsRes as? DataState.Success)?.data ?: emptyList(),
            tasks = (tasksRes as? DataState.Success)?.data ?: emptyList(),
            quizResults = (quizzesRes as? DataState.Success)?.data ?: emptyList(),
            errorMessage = firstError
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = ClavioDashboardSummary()
    )

    init {
        viewModelScope.launch {
            repository.ensureProfileInitialized(defaultDisplayName)
        }
    }

    fun postMessage(message: String) {
        _snackbarEvents.tryEmit(message)
    }

    fun setSemesterFilter(semester: String) {
        _selectedSemesterFilter.value = semester
    }

    fun setSubjectFilter(subject: String) {
        _selectedSubjectFilter.value = subject
    }

    fun setNoteSearchQuery(query: String) {
        _noteSearchQuery.value = query
    }

    fun saveProfile(
        studentName: String,
        college: String,
        department: String,
        semester: String,
        dailyGoalTarget: Int
    ) {
        viewModelScope.launch {
            repository.updateProfile(
                studentName = studentName,
                college = college,
                department = department,
                semester = semester,
                dailyGoalTarget = dailyGoalTarget
            ).onSuccess {
                postMessage(
                    if (repository.isLocalGuestMode) "Profile saved locally on this device"
                    else "Profile updated & synced to cloud"
                )
            }.onFailure { e ->
                postMessage(e.localizedMessage ?: "Failed to update profile")
            }
        }
    }

    fun saveStudyNote(
        existingNoteId: String? = null,
        title: String,
        subject: String,
        semester: String,
        content: String,
        keyFormulas: String = "",
        pdfUri: String? = null,
        pdfDisplayName: String? = null,
        aiSummary: String? = null,
        onSaved: (() -> Unit)? = null
    ) {
        viewModelScope.launch {
            repository.saveNote(
                existingNoteId = existingNoteId,
                title = title,
                subject = subject,
                semester = semester,
                content = content,
                keyFormulas = keyFormulas,
                pdfUri = pdfUri,
                pdfDisplayName = pdfDisplayName,
                aiSummary = aiSummary
            ).onSuccess {
                postMessage(if (existingNoteId == null) "Saved to Notes Vault" else "Note updated")
                onSaved?.invoke()
            }.onFailure { e ->
                postMessage(e.localizedMessage ?: "Could not save note")
            }
        }
    }

    fun saveNoteAiSummary(noteId: String, summary: String) {
        viewModelScope.launch {
            repository.updateNoteAiSummary(noteId, summary)
                .onSuccess { postMessage("AI insight saved to note") }
                .onFailure { e -> postMessage(e.localizedMessage ?: "Could not save AI insight") }
        }
    }

    fun deleteNote(noteId: String) {
        viewModelScope.launch {
            repository.deleteNote(noteId)
                .onSuccess { postMessage("Note deleted") }
                .onFailure { e -> postMessage(e.localizedMessage ?: "Failed to delete note") }
        }
    }

    fun addExamPlan(
        subject: String,
        examDateMillis: Long,
        targetGrade: String,
        semester: String,
        unitNames: List<String>,
        onAdded: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repository.addExam(subject, examDateMillis, targetGrade, semester, unitNames)
                .onSuccess {
                    postMessage("Exam added to Syllabus Tracker")
                    onAdded()
                }
                .onFailure { e -> postMessage(e.localizedMessage ?: "Failed to add exam") }
        }
    }

    fun toggleExamUnit(examId: String, unitIndex: Int, done: Boolean) {
        viewModelScope.launch {
            repository.toggleExamUnit(examId, unitIndex, done)
                .onFailure { e -> postMessage(e.localizedMessage ?: "Could not update syllabus unit") }
        }
    }

    fun deleteExam(examId: String) {
        viewModelScope.launch {
            repository.deleteExam(examId)
                .onSuccess { postMessage("Exam removed") }
                .onFailure { e -> postMessage(e.localizedMessage ?: "Could not remove exam") }
        }
    }

    fun addRevisionTask(title: String, subject: String) {
        viewModelScope.launch {
            repository.addTask(title, subject)
                .onSuccess { postMessage("Revision task added") }
                .onFailure { e -> postMessage(e.localizedMessage ?: "Could not add task") }
        }
    }

    fun toggleRevisionTask(taskId: String, completed: Boolean) {
        viewModelScope.launch {
            repository.toggleTask(taskId, completed)
                .onFailure { e -> postMessage(e.localizedMessage ?: "Could not update task") }
        }
    }

    fun deleteRevisionTask(taskId: String) {
        viewModelScope.launch {
            repository.deleteTask(taskId)
                .onFailure { e -> postMessage(e.localizedMessage ?: "Could not delete task") }
        }
    }

    fun recordQuizCompletion(
        subject: String,
        topic: String,
        difficulty: QuizDifficulty,
        correctCount: Int,
        totalCount: Int,
        weakTopics: List<String>
    ) {
        viewModelScope.launch {
            repository.saveQuizResult(
                subject = subject,
                topic = topic,
                difficulty = difficulty,
                correctCount = correctCount,
                totalCount = totalCount,
                weakTopics = weakTopics
            ).onSuccess {
                postMessage("Quiz score ($correctCount/$totalCount) saved to analytics")
            }.onFailure { e ->
                postMessage(e.localizedMessage ?: "Failed to save quiz score")
            }
        }
    }

    fun exportBackupJson(): String {
        val state = dashboardState.value
        return repository.buildBackupJson(
            profile = state.profile,
            notes = state.notes,
            exams = state.exams,
            tasks = state.tasks,
            quizResults = state.quizResults
        )
    }

    fun importBackupJson(jsonText: String) {
        viewModelScope.launch {
            repository.importBackupJson(jsonText)
                .onSuccess { count ->
                    postMessage(
                        if (repository.isLocalGuestMode) "Restored $count items to local guest workspace"
                        else "Restored $count items from backup to Cloud Firestore"
                    )
                }
                .onFailure { e ->
                    postMessage(e.localizedMessage ?: "Invalid backup JSON file")
                }
        }
    }
}
