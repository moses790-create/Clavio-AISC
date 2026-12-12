package com.example.data

import kotlinx.coroutines.flow.Flow

/**
 * Unified storage contract for Clavio study workspaces.
 * - Authenticated Supabase users are backed by Supabase Postgres ([SupabaseStudyRepository])
 *   with Room offline caching.
 * - Offline / Skip / Unconfigured Guest users are backed by local on-device storage
 *   ([LocalGuestRepository]) so the app never crashes even without backend credentials.
 */
interface ClavioStudyStore {
    val isLocalGuestMode: Boolean

    suspend fun refreshFromCloud(): Result<Unit> = Result.success(Unit)

    fun observeProfile(): Flow<StudentProfile?>
    suspend fun ensureProfileInitialized(defaultName: String): Result<Unit>
    suspend fun updateProfile(
        studentName: String,
        college: String,
        department: String,
        semester: String,
        dailyGoalTarget: Int
    ): Result<Unit>

    fun observeNotes(): Flow<List<StudyNote>>
    suspend fun saveNote(
        existingNoteId: String?,
        title: String,
        subject: String,
        semester: String,
        content: String,
        keyFormulas: String,
        pdfUri: String? = null,
        pdfDisplayName: String? = null,
        aiSummary: String? = null
    ): Result<String>

    suspend fun updateNoteAiSummary(noteId: String, aiSummary: String): Result<Unit>
    suspend fun deleteNote(noteId: String): Result<Unit>

    fun observeExams(): Flow<List<ExamPlan>>
    suspend fun addExam(
        subject: String,
        examDateMillis: Long,
        targetGrade: String,
        semester: String,
        unitNames: List<String>
    ): Result<Unit>

    suspend fun toggleExamUnit(examId: String, unitIndex: Int, done: Boolean): Result<Unit>
    suspend fun deleteExam(examId: String): Result<Unit>

    fun observeTasks(): Flow<List<RevisionTask>>
    suspend fun addTask(title: String, subject: String): Result<Unit>
    suspend fun toggleTask(taskId: String, completed: Boolean): Result<Unit>
    suspend fun deleteTask(taskId: String): Result<Unit>

    fun observeQuizResults(): Flow<List<QuizResult>>
    suspend fun saveQuizResult(
        subject: String,
        topic: String,
        difficulty: QuizDifficulty,
        correctCount: Int,
        totalCount: Int,
        weakTopics: List<String>
    ): Result<Unit>

    fun buildBackupJson(
        profile: StudentProfile?,
        notes: List<StudyNote>,
        exams: List<ExamPlan>,
        tasks: List<RevisionTask>,
        quizResults: List<QuizResult>
    ): String

    suspend fun importBackupJson(jsonString: String): Result<Int>
}
