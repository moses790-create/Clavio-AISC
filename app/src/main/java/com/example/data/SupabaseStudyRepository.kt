package com.example.data

import android.util.Log
import com.example.data.local.CachedNoteEntity
import com.example.data.local.LocalStudyDao
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private const val SUPA_REPO_TAG = "SupabaseStudyRepo"

@Serializable
private data class NoteAiSummaryUpdate(
    @SerialName("ai_summary") val aiSummary: String,
    @SerialName("updated_at_millis") val updatedAtMillis: Long
)

@Serializable
private data class TaskCompletedUpdate(
    @SerialName("completed") val completed: Boolean,
    @SerialName("updated_at_millis") val updatedAtMillis: Long
)

@Serializable
private data class ProfileUpdatePayload(
    @SerialName("student_name") val studentName: String,
    @SerialName("college") val college: String,
    @SerialName("department") val department: String,
    @SerialName("semester") val semester: String,
    @SerialName("daily_goal_target") val dailyGoalTarget: Int,
    @SerialName("updated_at_millis") val updatedAtMillis: Long
)

/**
 * Supabase Postgres-backed study repository implementing [ClavioStudyStore].
 * All queries are explicitly scoped to [userId] (enforced server-side by Postgres RLS),
 * cached in local reactive [StateFlow]s for snappy Compose UI, and mirrored to Room.
 */
class SupabaseStudyRepository(
    private val client: SupabaseClient,
    private val userId: String,
    private val localStudyDao: LocalStudyDao? = null
) : ClavioStudyStore {

    override val isLocalGuestMode: Boolean = false

    private val _profile = MutableStateFlow<StudentProfile?>(null)
    private val _notes = MutableStateFlow<List<StudyNote>>(emptyList())
    private val _exams = MutableStateFlow<List<ExamPlan>>(emptyList())
    private val _tasks = MutableStateFlow<List<RevisionTask>>(emptyList())
    private val _quizResults = MutableStateFlow<List<QuizResult>>(emptyList())

    override suspend fun refreshFromCloud(): Result<Unit> {
        return try {
            val profiles = client.from("profiles").select {
                filter { eq("user_id", userId) }
            }.decodeList<StudentProfile>()
            profiles.firstOrNull()?.let { _profile.value = it }

            val notes = client.from("study_notes").select {
                filter { eq("user_id", userId) }
                order("updated_at_millis", Order.DESCENDING)
            }.decodeList<StudyNote>()
            _notes.value = notes
            mirrorNotesToRoom(notes)

            val exams = client.from("exam_plans").select {
                filter { eq("user_id", userId) }
                order("exam_date_millis", Order.ASCENDING)
            }.decodeList<ExamPlan>()
            _exams.value = exams

            val tasks = client.from("revision_tasks").select {
                filter { eq("user_id", userId) }
                order("created_at_millis", Order.DESCENDING)
            }.decodeList<RevisionTask>()
            _tasks.value = tasks

            val quizzes = client.from("quiz_results").select {
                filter { eq("user_id", userId) }
                order("created_at_millis", Order.DESCENDING)
            }.decodeList<QuizResult>()
            _quizResults.value = quizzes

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(SUPA_REPO_TAG, "Cloud refresh failed: ${e.message}", e)
            Result.failure(IllegalStateException(cleanSupabaseError(e, "Could not sync with Supabase.")))
        }
    }

    private suspend fun mirrorNotesToRoom(notes: List<StudyNote>) {
        localStudyDao?.let { dao ->
            try {
                dao.clearUserNotes(userId)
                dao.upsertNotes(
                    notes.map { n ->
                        CachedNoteEntity(
                            id = n.id,
                            userId = userId,
                            title = n.title,
                            subject = n.subject,
                            semester = n.semester,
                            content = n.content,
                            keyFormulas = n.keyFormulas,
                            pdfUri = n.pdfUri,
                            pdfDisplayName = n.pdfDisplayName,
                            aiSummary = n.aiSummary
                        )
                    }
                )
            } catch (_: Exception) {
                // Offline Room mirror error must never interrupt UI state
            }
        }
    }

    // ---- PROFILE ----

    override fun observeProfile(): Flow<StudentProfile?> = _profile.asStateFlow()

    override suspend fun ensureProfileInitialized(defaultName: String): Result<Unit> {
        return try {
            val existing = client.from("profiles").select {
                filter { eq("user_id", userId) }
            }.decodeList<StudentProfile>().firstOrNull()

            if (existing != null) {
                _profile.value = existing
            } else {
                val now = System.currentTimeMillis()
                val newProfile = StudentProfile(
                    userId = userId,
                    studentName = defaultName.trim().ifBlank { "Engineering Scholar" }.take(80),
                    college = "",
                    department = "Computer Science & Engineering",
                    semester = "Sem 5",
                    streakDays = 1,
                    dailyGoalTarget = 5,
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
                client.from("profiles").upsert(newProfile)
                _profile.value = newProfile
            }
            refreshFromCloud()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(SUPA_REPO_TAG, "ensureProfileInitialized failed: ${e.message}", e)
            if (_profile.value == null) {
                _profile.value = StudentProfile(
                    userId = userId,
                    studentName = defaultName.trim().ifBlank { "Engineering Scholar" }.take(80)
                )
            }
            Result.failure(IllegalStateException(cleanSupabaseError(e, "Connected to Supabase — make sure supabase_schema.sql has been run in your SQL Editor.")))
        }
    }

    override suspend fun updateProfile(
        studentName: String,
        college: String,
        department: String,
        semester: String,
        dailyGoalTarget: Int
    ): Result<Unit> {
        return try {
            val now = System.currentTimeMillis()
            val cleanName = studentName.trim().ifBlank { "Engineering Scholar" }.take(80)
            val cleanCollege = college.trim().take(120)
            val cleanDept = department.trim().take(100)
            val cleanSemester = if (semester in ALL_SEMESTERS) semester else "Sem 5"
            val cleanGoal = dailyGoalTarget.coerceIn(1, 50)

            val updated = (_profile.value ?: StudentProfile(userId = userId)).copy(
                userId = userId,
                studentName = cleanName,
                college = cleanCollege,
                department = cleanDept,
                semester = cleanSemester,
                dailyGoalTarget = cleanGoal,
                updatedAtMillis = now
            )

            client.from("profiles").upsert(updated)
            _profile.value = updated
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(SUPA_REPO_TAG, "updateProfile failed", e)
            Result.failure(IllegalStateException(cleanSupabaseError(e, "Failed to update profile in Supabase.")))
        }
    }

    // ---- STUDY NOTES ----

    override fun observeNotes(): Flow<List<StudyNote>> = _notes.asStateFlow()

    override suspend fun saveNote(
        existingNoteId: String?,
        title: String,
        subject: String,
        semester: String,
        content: String,
        keyFormulas: String,
        pdfUri: String?,
        pdfDisplayName: String?,
        aiSummary: String?
    ): Result<String> {
        return try {
            val cleanTitle = title.trim().take(160)
            val cleanSubject = subject.trim().take(100)
            require(cleanTitle.isNotEmpty()) { "Note title cannot be empty." }
            require(cleanSubject.isNotEmpty()) { "Subject name cannot be empty." }
            val cleanSemester = if (semester in ALL_SEMESTERS) semester else "Sem 5"
            val now = System.currentTimeMillis()

            val noteId = if (existingNoteId.isNullOrBlank()) UUID.randomUUID().toString() else existingNoteId
            val previous = _notes.value.firstOrNull { it.id == noteId }

            val record = StudyNote(
                id = noteId,
                userId = userId,
                title = cleanTitle,
                subject = cleanSubject,
                semester = cleanSemester,
                content = content.take(50000),
                keyFormulas = keyFormulas.take(10000),
                pdfUri = pdfUri?.take(1000) ?: previous?.pdfUri,
                pdfDisplayName = pdfDisplayName?.take(200) ?: previous?.pdfDisplayName,
                aiSummary = aiSummary?.take(10000) ?: previous?.aiSummary,
                createdAtMillis = previous?.createdAtMillis ?: now,
                updatedAtMillis = now
            )

            client.from("study_notes").upsert(record)
            val updatedList = (_notes.value.filterNot { it.id == noteId } + record)
                .sortedByDescending { it.updatedAtMillis }
            _notes.value = updatedList
            mirrorNotesToRoom(updatedList)
            Result.success(noteId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(SUPA_REPO_TAG, "saveNote failed", e)
            Result.failure(IllegalStateException(cleanSupabaseError(e, "Could not save note to Supabase.")))
        }
    }

    override suspend fun updateNoteAiSummary(noteId: String, aiSummary: String): Result<Unit> {
        return try {
            require(noteId.isNotBlank()) { "Note ID is required." }
            val now = System.currentTimeMillis()
            val cleanSummary = aiSummary.take(10000)
            client.from("study_notes").update(
                NoteAiSummaryUpdate(aiSummary = cleanSummary, updatedAtMillis = now)
            ) {
                filter {
                    eq("id", noteId)
                    eq("user_id", userId)
                }
            }
            val updatedList = _notes.value.map { n ->
                if (n.id == noteId) n.copy(aiSummary = cleanSummary, updatedAtMillis = now) else n
            }
            _notes.value = updatedList
            mirrorNotesToRoom(updatedList)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(SUPA_REPO_TAG, "updateNoteAiSummary failed", e)
            Result.failure(IllegalStateException(cleanSupabaseError(e, "Could not save AI insight to Supabase.")))
        }
    }

    override suspend fun deleteNote(noteId: String): Result<Unit> {
        return try {
            require(noteId.isNotBlank()) { "Note ID is required." }
            client.from("study_notes").delete {
                filter {
                    eq("id", noteId)
                    eq("user_id", userId)
                }
            }
            val updatedList = _notes.value.filterNot { it.id == noteId }
            _notes.value = updatedList
            mirrorNotesToRoom(updatedList)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(SUPA_REPO_TAG, "deleteNote failed", e)
            Result.failure(IllegalStateException(cleanSupabaseError(e, "Failed to delete note.")))
        }
    }

    // ---- EXAM PLANS ----

    override fun observeExams(): Flow<List<ExamPlan>> = _exams.asStateFlow()

    override suspend fun addExam(
        subject: String,
        examDateMillis: Long,
        targetGrade: String,
        semester: String,
        unitNames: List<String>
    ): Result<Unit> {
        return try {
            val cleanSubject = subject.trim().take(100)
            require(cleanSubject.isNotEmpty()) { "Exam subject cannot be empty." }
            require(examDateMillis > 0L) { "Please pick a valid exam date." }
            val cleanSemester = if (semester in ALL_SEMESTERS) semester else "Sem 5"
            val cleanUnits = unitNames.take(5).mapIndexed { idx, name ->
                name.trim().ifBlank { "Unit ${idx + 1}" }.take(120)
            }
            val now = System.currentTimeMillis()
            val plan = ExamPlan(
                id = UUID.randomUUID().toString(),
                userId = userId,
                subject = cleanSubject,
                examDateMillis = examDateMillis,
                targetGrade = targetGrade.trim().ifBlank { "A+" }.take(20),
                semester = cleanSemester,
                unitNames = cleanUnits,
                createdAtMillis = now,
                updatedAtMillis = now
            )
            client.from("exam_plans").insert(plan)
            _exams.value = (_exams.value + plan).sortedBy { it.examDateMillis }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(SUPA_REPO_TAG, "addExam failed", e)
            Result.failure(IllegalStateException(cleanSupabaseError(e, "Could not add exam to Supabase.")))
        }
    }

    override suspend fun toggleExamUnit(examId: String, unitIndex: Int, done: Boolean): Result<Unit> {
        return try {
            require(examId.isNotBlank()) { "Exam ID is required." }
            val current = _exams.value.firstOrNull { it.id == examId }
                ?: return Result.failure(IllegalArgumentException("Exam not found."))
            val now = System.currentTimeMillis()
            val updated = when (unitIndex) {
                1 -> current.copy(unit1Done = done, updatedAtMillis = now)
                2 -> current.copy(unit2Done = done, updatedAtMillis = now)
                3 -> current.copy(unit3Done = done, updatedAtMillis = now)
                4 -> current.copy(unit4Done = done, updatedAtMillis = now)
                5 -> current.copy(unit5Done = done, updatedAtMillis = now)
                else -> throw IllegalArgumentException("Invalid unit index: $unitIndex")
            }
            client.from("exam_plans").upsert(updated)
            _exams.value = _exams.value.map { if (it.id == examId) updated else it }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(SUPA_REPO_TAG, "toggleExamUnit failed", e)
            Result.failure(IllegalStateException(cleanSupabaseError(e, "Could not update syllabus unit.")))
        }
    }

    override suspend fun deleteExam(examId: String): Result<Unit> {
        return try {
            require(examId.isNotBlank()) { "Exam ID is required." }
            client.from("exam_plans").delete {
                filter {
                    eq("id", examId)
                    eq("user_id", userId)
                }
            }
            _exams.value = _exams.value.filterNot { it.id == examId }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(SUPA_REPO_TAG, "deleteExam failed", e)
            Result.failure(IllegalStateException(cleanSupabaseError(e, "Could not remove exam.")))
        }
    }

    // ---- DAILY REVISION TASKS ----

    override fun observeTasks(): Flow<List<RevisionTask>> = _tasks.asStateFlow()

    override suspend fun addTask(title: String, subject: String): Result<Unit> {
        return try {
            val cleanTitle = title.trim().take(160)
            require(cleanTitle.isNotEmpty()) { "Task title cannot be empty." }
            val now = System.currentTimeMillis()
            val task = RevisionTask(
                id = UUID.randomUUID().toString(),
                userId = userId,
                title = cleanTitle,
                subject = subject.trim().take(100),
                completed = false,
                createdAtMillis = now,
                updatedAtMillis = now
            )
            client.from("revision_tasks").insert(task)
            _tasks.value = listOf(task) + _tasks.value
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(SUPA_REPO_TAG, "addTask failed", e)
            Result.failure(IllegalStateException(cleanSupabaseError(e, "Could not add revision task.")))
        }
    }

    override suspend fun toggleTask(taskId: String, completed: Boolean): Result<Unit> {
        return try {
            require(taskId.isNotBlank()) { "Task ID is required." }
            val now = System.currentTimeMillis()
            client.from("revision_tasks").update(
                TaskCompletedUpdate(completed = completed, updatedAtMillis = now)
            ) {
                filter {
                    eq("id", taskId)
                    eq("user_id", userId)
                }
            }
            _tasks.value = _tasks.value.map { t ->
                if (t.id == taskId) t.copy(completed = completed, updatedAtMillis = now) else t
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(SUPA_REPO_TAG, "toggleTask failed", e)
            Result.failure(IllegalStateException(cleanSupabaseError(e, "Could not update task.")))
        }
    }

    override suspend fun deleteTask(taskId: String): Result<Unit> {
        return try {
            require(taskId.isNotBlank()) { "Task ID is required." }
            client.from("revision_tasks").delete {
                filter {
                    eq("id", taskId)
                    eq("user_id", userId)
                }
            }
            _tasks.value = _tasks.value.filterNot { it.id == taskId }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(SUPA_REPO_TAG, "deleteTask failed", e)
            Result.failure(IllegalStateException(cleanSupabaseError(e, "Could not delete task.")))
        }
    }

    // ---- PRACTICE QUIZ RESULTS ----

    override fun observeQuizResults(): Flow<List<QuizResult>> = _quizResults.asStateFlow()

    override suspend fun saveQuizResult(
        subject: String,
        topic: String,
        difficulty: QuizDifficulty,
        correctCount: Int,
        totalCount: Int,
        weakTopics: List<String>
    ): Result<Unit> {
        return try {
            val cleanTotal = totalCount.coerceIn(1, 50)
            val cleanCorrect = correctCount.coerceIn(0, cleanTotal)
            val now = System.currentTimeMillis()
            val result = QuizResult(
                id = UUID.randomUUID().toString(),
                userId = userId,
                subject = subject.trim().ifBlank { "General Engineering" }.take(100),
                topic = topic.trim().ifBlank { "Practice Quiz" }.take(160),
                difficulty = difficulty.label,
                correctCount = cleanCorrect,
                totalCount = cleanTotal,
                weakTopics = weakTopics.distinct().take(20).map { it.take(160) },
                createdAtMillis = now,
                updatedAtMillis = now
            )
            client.from("quiz_results").insert(result)
            _quizResults.value = listOf(result) + _quizResults.value
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(SUPA_REPO_TAG, "saveQuizResult failed", e)
            Result.failure(IllegalStateException(cleanSupabaseError(e, "Failed to save quiz score.")))
        }
    }

    // ---- JSON BACKUP EXPORT / IMPORT & GUEST MIGRATION ----

    override fun buildBackupJson(
        profile: StudentProfile?,
        notes: List<StudyNote>,
        exams: List<ExamPlan>,
        tasks: List<RevisionTask>,
        quizResults: List<QuizResult>
    ): String {
        val root = JSONObject()
        root.put("schemaVersion", 1)
        root.put("exportedAtMillis", System.currentTimeMillis())

        if (profile != null) {
            root.put("profile", JSONObject().apply {
                put("studentName", profile.studentName)
                put("college", profile.college)
                put("department", profile.department)
                put("semester", profile.semester)
                put("dailyGoalTarget", profile.dailyGoalTarget)
            })
        }

        val notesArr = JSONArray()
        notes.forEach { n ->
            notesArr.put(JSONObject().apply {
                put("title", n.title)
                put("subject", n.subject)
                put("semester", n.semester)
                put("content", n.content)
                put("keyFormulas", n.keyFormulas)
                if (!n.pdfUri.isNullOrBlank()) put("pdfUri", n.pdfUri)
                if (!n.pdfDisplayName.isNullOrBlank()) put("pdfDisplayName", n.pdfDisplayName)
                if (!n.aiSummary.isNullOrBlank()) put("aiSummary", n.aiSummary)
            })
        }
        root.put("notes", notesArr)

        val examsArr = JSONArray()
        exams.forEach { e ->
            examsArr.put(JSONObject().apply {
                put("subject", e.subject)
                put("examDateMillis", e.examDateMillis)
                put("targetGrade", e.targetGrade)
                put("semester", e.semester)
                put("unit1Done", e.unit1Done)
                put("unit2Done", e.unit2Done)
                put("unit3Done", e.unit3Done)
                put("unit4Done", e.unit4Done)
                put("unit5Done", e.unit5Done)
                put("unitNames", JSONArray(e.unitNames))
            })
        }
        root.put("exams", examsArr)

        val tasksArr = JSONArray()
        tasks.forEach { t ->
            tasksArr.put(JSONObject().apply {
                put("title", t.title)
                put("subject", t.subject)
                put("completed", t.completed)
            })
        }
        root.put("tasks", tasksArr)

        val quizzesArr = JSONArray()
        quizResults.forEach { q ->
            quizzesArr.put(JSONObject().apply {
                put("subject", q.subject)
                put("topic", q.topic)
                put("difficulty", q.difficulty)
                put("correctCount", q.correctCount)
                put("totalCount", q.totalCount)
                put("weakTopics", JSONArray(q.weakTopics))
            })
        }
        root.put("quizResults", quizzesArr)
        return root.toString(2)
    }

    override suspend fun importBackupJson(jsonString: String): Result<Int> {
        return try {
            val root = JSONObject(jsonString)
            var importedCount = 0
            val now = System.currentTimeMillis()

            root.optJSONObject("profile")?.let { p ->
                updateProfile(
                    studentName = p.optString("studentName", "Engineering Scholar"),
                    college = p.optString("college", ""),
                    department = p.optString("department", ""),
                    semester = p.optString("semester", "Sem 5"),
                    dailyGoalTarget = p.optInt("dailyGoalTarget", 5)
                ).onSuccess { importedCount++ }
            }

            root.optJSONArray("notes")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val title = obj.optString("title").trim()
                    val subject = obj.optString("subject").trim()
                    if (title.isNotEmpty() && subject.isNotEmpty()) {
                        saveNote(
                            existingNoteId = null,
                            title = title,
                            subject = subject,
                            semester = obj.optString("semester", "Sem 5"),
                            content = obj.optString("content", ""),
                            keyFormulas = obj.optString("keyFormulas", ""),
                            pdfUri = obj.optString("pdfUri").takeIf { it.isNotBlank() },
                            pdfDisplayName = obj.optString("pdfDisplayName").takeIf { it.isNotBlank() },
                            aiSummary = obj.optString("aiSummary").takeIf { it.isNotBlank() }
                        ).onSuccess { importedCount++ }
                    }
                }
            }

            root.optJSONArray("exams")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val subject = obj.optString("subject").trim()
                    val dateMillis = obj.optLong("examDateMillis", now + 7L * 86_400_000L)
                    if (subject.isNotEmpty() && dateMillis > 0L) {
                        val unitsJson = obj.optJSONArray("unitNames")
                        val unitNames = if (unitsJson != null) {
                            (0 until unitsJson.length()).map { unitsJson.getString(it) }
                        } else {
                            listOf("Unit 1", "Unit 2", "Unit 3", "Unit 4", "Unit 5")
                        }
                        val plan = ExamPlan(
                            id = UUID.randomUUID().toString(),
                            userId = userId,
                            subject = subject.take(100),
                            examDateMillis = dateMillis,
                            targetGrade = obj.optString("targetGrade", "A+").take(20),
                            semester = obj.optString("semester", "Sem 5").let {
                                if (it in ALL_SEMESTERS) it else "Sem 5"
                            },
                            unit1Done = obj.optBoolean("unit1Done", false),
                            unit2Done = obj.optBoolean("unit2Done", false),
                            unit3Done = obj.optBoolean("unit3Done", false),
                            unit4Done = obj.optBoolean("unit4Done", false),
                            unit5Done = obj.optBoolean("unit5Done", false),
                            unitNames = unitNames.take(5).map { it.take(120) },
                            createdAtMillis = now,
                            updatedAtMillis = now
                        )
                        client.from("exam_plans").insert(plan)
                        _exams.value = (_exams.value + plan).sortedBy { it.examDateMillis }
                        importedCount++
                    }
                }
            }

            root.optJSONArray("tasks")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val title = obj.optString("title").trim()
                    if (title.isNotEmpty()) {
                        val task = RevisionTask(
                            id = UUID.randomUUID().toString(),
                            userId = userId,
                            title = title.take(160),
                            subject = obj.optString("subject", "").take(100),
                            completed = obj.optBoolean("completed", false),
                            createdAtMillis = now,
                            updatedAtMillis = now
                        )
                        client.from("revision_tasks").insert(task)
                        _tasks.value = listOf(task) + _tasks.value
                        importedCount++
                    }
                }
            }

            root.optJSONArray("quizResults")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val weakJson = obj.optJSONArray("weakTopics")
                    val weakTopics = if (weakJson != null) {
                        (0 until weakJson.length()).map { weakJson.getString(it) }
                    } else {
                        emptyList()
                    }
                    val difficultyLabel = obj.optString("difficulty", QuizDifficulty.UNIVERSITY_EXAM.label)
                    val difficulty = QuizDifficulty.entries.firstOrNull {
                        it.label.equals(difficultyLabel, ignoreCase = true)
                    } ?: QuizDifficulty.UNIVERSITY_EXAM
                    saveQuizResult(
                        subject = obj.optString("subject", "General Engineering"),
                        topic = obj.optString("topic", "Practice Quiz"),
                        difficulty = difficulty,
                        correctCount = obj.optInt("correctCount", 0),
                        totalCount = obj.optInt("totalCount", 5),
                        weakTopics = weakTopics
                    ).onSuccess { importedCount++ }
                }
            }

            Result.success(importedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(SUPA_REPO_TAG, "importBackupJson failed", e)
            Result.failure(IllegalStateException(cleanSupabaseError(e, "Failed to restore backup to Supabase.")))
        }
    }

    private fun cleanSupabaseError(e: Exception, fallback: String): String {
        val msg = e.message.orEmpty()
        return when {
            msg.contains("relation", ignoreCase = true) && msg.contains("does not exist", ignoreCase = true) ->
                "Supabase tables not found yet. Run supabase_schema.sql in your Supabase SQL Editor."
            msg.contains("row-level security", ignoreCase = true) ->
                "Permission denied by Supabase RLS. Please sign in again."
            msg.contains("Unable to resolve host", ignoreCase = true) ->
                "No internet connection to reach Supabase."
            msg.isNotBlank() -> msg.lineSequence().first().take(160)
            else -> fallback
        }
    }
}
