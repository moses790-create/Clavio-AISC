package com.example.data

import android.content.Context
import android.util.Log
import com.google.firebase.Timestamp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Date
import java.util.UUID

private const val GUEST_TAG = "LocalGuestRepo"
private const val GUEST_USER_ID = "guest_local"
private const val GUEST_WORKSPACE_FILENAME = "clavio_guest_workspace.json"

/**
 * Local-only study workspace used when a student chooses "Skip" or "Continue as Guest".
 * Persists all profile edits, notes, exams, revision tasks, and quiz analytics to an
 * app-private JSON file so work survives app restarts without ever touching Cloud Firestore.
 */
class LocalGuestRepository(context: Context) : ClavioStudyStore {

    override val isLocalGuestMode: Boolean = true

    private val appContext = context.applicationContext
    private val workspaceFile = File(appContext.filesDir, GUEST_WORKSPACE_FILENAME)
    private val mutex = Mutex()

    private val _profile = MutableStateFlow(defaultGuestProfile())
    private val _notes = MutableStateFlow<List<StudyNote>>(emptyList())
    private val _exams = MutableStateFlow<List<ExamPlan>>(emptyList())
    private val _tasks = MutableStateFlow<List<RevisionTask>>(emptyList())
    private val _quizResults = MutableStateFlow<List<QuizResult>>(emptyList())

    private var hasLoadedFromDisk = false

    init {
        loadFromDiskSync()
    }

    private fun defaultGuestProfile(): StudentProfile = StudentProfile(
        id = GUEST_USER_ID,
        userId = GUEST_USER_ID,
        studentName = "Guest Scholar",
        college = "",
        department = "Computer Science & Engineering",
        semester = "Sem 5",
        streakDays = 1,
        dailyGoalTarget = 5
    )

    private fun loadFromDiskSync() {
        if (hasLoadedFromDisk) return
        hasLoadedFromDisk = true
        if (!workspaceFile.exists()) return
        try {
            val raw = workspaceFile.readText(Charsets.UTF_8)
            if (raw.isBlank()) return
            val root = JSONObject(raw)

            root.optJSONObject("profile")?.let { p ->
                _profile.value = StudentProfile(
                    id = GUEST_USER_ID,
                    userId = GUEST_USER_ID,
                    studentName = p.optString("studentName", "Guest Scholar").ifBlank { "Guest Scholar" },
                    college = p.optString("college", ""),
                    department = p.optString("department", "Computer Science & Engineering"),
                    semester = p.optString("semester", "Sem 5").let {
                        if (it in ALL_SEMESTERS) it else "Sem 5"
                    },
                    streakDays = p.optInt("streakDays", 1).coerceAtLeast(1),
                    dailyGoalTarget = p.optInt("dailyGoalTarget", 5).coerceIn(1, 50)
                )
            }

            root.optJSONArray("notes")?.let { arr ->
                val list = mutableListOf<StudyNote>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val title = o.optString("title").trim()
                    val subject = o.optString("subject").trim()
                    if (title.isNotEmpty() && subject.isNotEmpty()) {
                        val updatedMs = o.optLong("updatedAtMillis", System.currentTimeMillis())
                        list.add(
                            StudyNote(
                                id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                                userId = GUEST_USER_ID,
                                title = title,
                                subject = subject,
                                semester = o.optString("semester", "Sem 5").let {
                                    if (it in ALL_SEMESTERS) it else "Sem 5"
                                },
                                content = o.optString("content", ""),
                                keyFormulas = o.optString("keyFormulas", ""),
                                pdfUri = o.optString("pdfUri").takeIf { it.isNotBlank() },
                                pdfDisplayName = o.optString("pdfDisplayName").takeIf { it.isNotBlank() },
                                aiSummary = o.optString("aiSummary").takeIf { it.isNotBlank() },
                                createdAt = Timestamp(Date(o.optLong("createdAtMillis", updatedMs))),
                                updatedAt = Timestamp(Date(updatedMs))
                            )
                        )
                    }
                }
                _notes.value = list.sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
            }

            root.optJSONArray("exams")?.let { arr ->
                val list = mutableListOf<ExamPlan>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val subject = o.optString("subject").trim()
                    if (subject.isNotEmpty()) {
                        val unitsJson = o.optJSONArray("unitNames")
                        val unitNames = if (unitsJson != null) {
                            (0 until unitsJson.length()).map { unitsJson.getString(it) }
                        } else {
                            listOf("Unit 1", "Unit 2", "Unit 3", "Unit 4", "Unit 5")
                        }
                        list.add(
                            ExamPlan(
                                id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                                userId = GUEST_USER_ID,
                                subject = subject,
                                examDateMillis = o.optLong(
                                    "examDateMillis",
                                    System.currentTimeMillis() + 7L * 86_400_000L
                                ),
                                targetGrade = o.optString("targetGrade", "A+"),
                                semester = o.optString("semester", "Sem 5").let {
                                    if (it in ALL_SEMESTERS) it else "Sem 5"
                                },
                                unit1Done = o.optBoolean("unit1Done", false),
                                unit2Done = o.optBoolean("unit2Done", false),
                                unit3Done = o.optBoolean("unit3Done", false),
                                unit4Done = o.optBoolean("unit4Done", false),
                                unit5Done = o.optBoolean("unit5Done", false),
                                unitNames = unitNames.take(5)
                            )
                        )
                    }
                }
                _exams.value = list.sortedBy { it.examDateMillis }
            }

            root.optJSONArray("tasks")?.let { arr ->
                val list = mutableListOf<RevisionTask>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val title = o.optString("title").trim()
                    if (title.isNotEmpty()) {
                        val createdMs = o.optLong("createdAtMillis", System.currentTimeMillis())
                        list.add(
                            RevisionTask(
                                id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                                userId = GUEST_USER_ID,
                                title = title,
                                subject = o.optString("subject", ""),
                                completed = o.optBoolean("completed", false),
                                createdAt = Timestamp(Date(createdMs)),
                                updatedAt = Timestamp(Date(createdMs))
                            )
                        )
                    }
                }
                _tasks.value = list.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }

            root.optJSONArray("quizResults")?.let { arr ->
                val list = mutableListOf<QuizResult>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val weakJson = o.optJSONArray("weakTopics")
                    val weakTopics = if (weakJson != null) {
                        (0 until weakJson.length()).map { weakJson.getString(it) }
                    } else {
                        emptyList()
                    }
                    val createdMs = o.optLong("createdAtMillis", System.currentTimeMillis())
                    list.add(
                        QuizResult(
                            id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                            userId = GUEST_USER_ID,
                            subject = o.optString("subject", "General Engineering"),
                            topic = o.optString("topic", "Practice Quiz"),
                            difficulty = o.optString("difficulty", QuizDifficulty.UNIVERSITY_EXAM.label),
                            correctCount = o.optInt("correctCount", 0),
                            totalCount = o.optInt("totalCount", 5).coerceAtLeast(1),
                            weakTopics = weakTopics,
                            createdAt = Timestamp(Date(createdMs)),
                            updatedAt = Timestamp(Date(createdMs))
                        )
                    )
                }
                _quizResults.value = list.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
        } catch (e: Exception) {
            Log.w(GUEST_TAG, "Failed to read local guest workspace; starting fresh", e)
        }
    }

    private suspend fun persistToDiskLocked() {
        val json = serializeWorkspaceJson(
            profile = _profile.value,
            notes = _notes.value,
            exams = _exams.value,
            tasks = _tasks.value,
            quizResults = _quizResults.value,
            includeLocalMetadata = true
        )
        withContext(Dispatchers.IO) {
            val tmpFile = File(appContext.filesDir, "$GUEST_WORKSPACE_FILENAME.tmp")
            tmpFile.writeText(json, Charsets.UTF_8)
            if (!tmpFile.renameTo(workspaceFile)) {
                workspaceFile.writeText(json, Charsets.UTF_8)
                tmpFile.delete()
            }
        }
    }

    private fun serializeWorkspaceJson(
        profile: StudentProfile?,
        notes: List<StudyNote>,
        exams: List<ExamPlan>,
        tasks: List<RevisionTask>,
        quizResults: List<QuizResult>,
        includeLocalMetadata: Boolean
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
                if (includeLocalMetadata) put("streakDays", profile.streakDays)
            })
        }

        val notesArr = JSONArray()
        notes.forEach { n ->
            notesArr.put(JSONObject().apply {
                if (includeLocalMetadata) {
                    put("id", n.id)
                    put("createdAtMillis", n.createdAt?.toDate()?.time ?: System.currentTimeMillis())
                    put("updatedAtMillis", n.updatedAt?.toDate()?.time ?: System.currentTimeMillis())
                }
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
                if (includeLocalMetadata) put("id", e.id)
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
                if (includeLocalMetadata) {
                    put("id", t.id)
                    put("createdAtMillis", t.createdAt?.toDate()?.time ?: System.currentTimeMillis())
                }
                put("title", t.title)
                put("subject", t.subject)
                put("completed", t.completed)
            })
        }
        root.put("tasks", tasksArr)

        val quizzesArr = JSONArray()
        quizResults.forEach { q ->
            quizzesArr.put(JSONObject().apply {
                if (includeLocalMetadata) {
                    put("id", q.id)
                    put("createdAtMillis", q.createdAt?.toDate()?.time ?: System.currentTimeMillis())
                }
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

    // ---- GUEST-TO-CLOUD MIGRATION HELPERS ----

    suspend fun exportMigrationJsonIfHasData(): String? = mutex.withLock {
        val currentProfile = _profile.value
        val hasCustomProfile = currentProfile.studentName != "Guest Scholar" ||
            currentProfile.college.isNotBlank() ||
            currentProfile.department != "Computer Science & Engineering" ||
            currentProfile.semester != "Sem 5" ||
            currentProfile.dailyGoalTarget != 5

        val hasItems = _notes.value.isNotEmpty() ||
            _exams.value.isNotEmpty() ||
            _tasks.value.isNotEmpty() ||
            _quizResults.value.isNotEmpty()

        if (!hasCustomProfile && !hasItems) return@withLock null

        serializeWorkspaceJson(
            profile = if (hasCustomProfile) currentProfile else null,
            notes = _notes.value,
            exams = _exams.value,
            tasks = _tasks.value,
            quizResults = _quizResults.value,
            includeLocalMetadata = false
        )
    }

    suspend fun clearGuestWorkspace() = mutex.withLock {
        _profile.value = defaultGuestProfile()
        _notes.value = emptyList()
        _exams.value = emptyList()
        _tasks.value = emptyList()
        _quizResults.value = emptyList()
        withContext(Dispatchers.IO) {
            if (workspaceFile.exists()) {
                workspaceFile.delete()
            }
        }
    }

    // ---- PROFILE ----

    override fun observeProfile(): Flow<StudentProfile?> = _profile.asStateFlow()

    override suspend fun ensureProfileInitialized(defaultName: String): Result<Unit> = Result.success(Unit)

    override suspend fun updateProfile(
        studentName: String,
        college: String,
        department: String,
        semester: String,
        dailyGoalTarget: Int
    ): Result<Unit> = try {
        mutex.withLock {
            val cleanName = studentName.trim().ifBlank { "Guest Scholar" }.take(80)
            val cleanSemester = if (semester in ALL_SEMESTERS) semester else "Sem 5"
            val cleanGoal = dailyGoalTarget.coerceIn(1, 50)
            _profile.value = _profile.value.copy(
                studentName = cleanName,
                college = college.trim().take(120),
                department = department.trim().take(100),
                semester = cleanSemester,
                dailyGoalTarget = cleanGoal,
                updatedAt = Timestamp.now()
            )
            persistToDiskLocked()
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    // ---- NOTES ----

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
    ): Result<String> = try {
        val cleanTitle = title.trim().take(160)
        val cleanSubject = subject.trim().take(100)
        require(cleanTitle.isNotEmpty()) { "Note title cannot be empty." }
        require(cleanSubject.isNotEmpty()) { "Subject name cannot be empty." }
        val cleanSemester = if (semester in ALL_SEMESTERS) semester else "Sem 5"
        val now = Timestamp.now()

        val savedId = mutex.withLock {
            val current = _notes.value.toMutableList()
            val id = if (existingNoteId.isNullOrBlank()) UUID.randomUUID().toString() else existingNoteId
            val existingIndex = current.indexOfFirst { it.id == id }
            if (existingIndex >= 0) {
                val old = current[existingIndex]
                current[existingIndex] = old.copy(
                    title = cleanTitle,
                    subject = cleanSubject,
                    semester = cleanSemester,
                    content = content.take(50000),
                    keyFormulas = keyFormulas.take(10000),
                    pdfUri = pdfUri?.take(1000) ?: old.pdfUri,
                    pdfDisplayName = pdfDisplayName?.take(200) ?: old.pdfDisplayName,
                    aiSummary = aiSummary?.take(10000) ?: old.aiSummary,
                    updatedAt = now
                )
            } else {
                current.add(
                    0,
                    StudyNote(
                        id = id,
                        userId = GUEST_USER_ID,
                        title = cleanTitle,
                        subject = cleanSubject,
                        semester = cleanSemester,
                        content = content.take(50000),
                        keyFormulas = keyFormulas.take(10000),
                        pdfUri = pdfUri?.take(1000),
                        pdfDisplayName = pdfDisplayName?.take(200),
                        aiSummary = aiSummary?.take(10000),
                        createdAt = now,
                        updatedAt = now
                    )
                )
            }
            _notes.value = current.sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
            persistToDiskLocked()
            id
        }
        Result.success(savedId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun updateNoteAiSummary(noteId: String, aiSummary: String): Result<Unit> = try {
        require(noteId.isNotBlank()) { "Note ID is required." }
        mutex.withLock {
            val now = Timestamp.now()
            _notes.value = _notes.value.map { note ->
                if (note.id == noteId) note.copy(aiSummary = aiSummary.take(10000), updatedAt = now)
                else note
            }
            persistToDiskLocked()
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun deleteNote(noteId: String): Result<Unit> = try {
        require(noteId.isNotBlank()) { "Note ID is required." }
        mutex.withLock {
            _notes.value = _notes.value.filterNot { it.id == noteId }
            persistToDiskLocked()
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    // ---- EXAMS ----

    override fun observeExams(): Flow<List<ExamPlan>> = _exams.asStateFlow()

    override suspend fun addExam(
        subject: String,
        examDateMillis: Long,
        targetGrade: String,
        semester: String,
        unitNames: List<String>
    ): Result<Unit> = try {
        val cleanSubject = subject.trim().take(100)
        require(cleanSubject.isNotEmpty()) { "Exam subject cannot be empty." }
        require(examDateMillis > 0L) { "Please pick a valid exam date." }
        val cleanSemester = if (semester in ALL_SEMESTERS) semester else "Sem 5"
        val cleanUnits = unitNames.take(5).mapIndexed { idx, name ->
            name.trim().ifBlank { "Unit ${idx + 1}" }.take(120)
        }
        val now = Timestamp.now()

        mutex.withLock {
            val plan = ExamPlan(
                id = UUID.randomUUID().toString(),
                userId = GUEST_USER_ID,
                subject = cleanSubject,
                examDateMillis = examDateMillis,
                targetGrade = targetGrade.trim().ifBlank { "A+" }.take(20),
                semester = cleanSemester,
                unitNames = cleanUnits,
                createdAt = now,
                updatedAt = now
            )
            _exams.value = (_exams.value + plan).sortedBy { it.examDateMillis }
            persistToDiskLocked()
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun toggleExamUnit(examId: String, unitIndex: Int, done: Boolean): Result<Unit> = try {
        require(examId.isNotBlank()) { "Exam ID is required." }
        mutex.withLock {
            val now = Timestamp.now()
            _exams.value = _exams.value.map { exam ->
                if (exam.id != examId) exam
                else when (unitIndex) {
                    1 -> exam.copy(unit1Done = done, updatedAt = now)
                    2 -> exam.copy(unit2Done = done, updatedAt = now)
                    3 -> exam.copy(unit3Done = done, updatedAt = now)
                    4 -> exam.copy(unit4Done = done, updatedAt = now)
                    5 -> exam.copy(unit5Done = done, updatedAt = now)
                    else -> exam
                }
            }
            persistToDiskLocked()
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun deleteExam(examId: String): Result<Unit> = try {
        require(examId.isNotBlank()) { "Exam ID is required." }
        mutex.withLock {
            _exams.value = _exams.value.filterNot { it.id == examId }
            persistToDiskLocked()
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    // ---- TASKS ----

    override fun observeTasks(): Flow<List<RevisionTask>> = _tasks.asStateFlow()

    override suspend fun addTask(title: String, subject: String): Result<Unit> = try {
        val cleanTitle = title.trim().take(160)
        require(cleanTitle.isNotEmpty()) { "Task title cannot be empty." }
        val now = Timestamp.now()

        mutex.withLock {
            val task = RevisionTask(
                id = UUID.randomUUID().toString(),
                userId = GUEST_USER_ID,
                title = cleanTitle,
                subject = subject.trim().take(100),
                completed = false,
                createdAt = now,
                updatedAt = now
            )
            _tasks.value = listOf(task) + _tasks.value
            persistToDiskLocked()
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun toggleTask(taskId: String, completed: Boolean): Result<Unit> = try {
        require(taskId.isNotBlank()) { "Task ID is required." }
        mutex.withLock {
            val now = Timestamp.now()
            _tasks.value = _tasks.value.map { task ->
                if (task.id == taskId) task.copy(completed = completed, updatedAt = now) else task
            }
            persistToDiskLocked()
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun deleteTask(taskId: String): Result<Unit> = try {
        require(taskId.isNotBlank()) { "Task ID is required." }
        mutex.withLock {
            _tasks.value = _tasks.value.filterNot { it.id == taskId }
            persistToDiskLocked()
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    // ---- QUIZ RESULTS ----

    override fun observeQuizResults(): Flow<List<QuizResult>> = _quizResults.asStateFlow()

    override suspend fun saveQuizResult(
        subject: String,
        topic: String,
        difficulty: QuizDifficulty,
        correctCount: Int,
        totalCount: Int,
        weakTopics: List<String>
    ): Result<Unit> = try {
        val cleanTotal = totalCount.coerceIn(1, 50)
        val cleanCorrect = correctCount.coerceIn(0, cleanTotal)
        val now = Timestamp.now()

        mutex.withLock {
            val result = QuizResult(
                id = UUID.randomUUID().toString(),
                userId = GUEST_USER_ID,
                subject = subject.trim().ifBlank { "General Engineering" }.take(100),
                topic = topic.trim().ifBlank { "Practice Quiz" }.take(160),
                difficulty = difficulty.label,
                correctCount = cleanCorrect,
                totalCount = cleanTotal,
                weakTopics = weakTopics.distinct().take(20).map { it.take(160) },
                createdAt = now,
                updatedAt = now
            )
            _quizResults.value = listOf(result) + _quizResults.value
            persistToDiskLocked()
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    // ---- JSON BACKUP EXPORT / IMPORT ----

    override fun buildBackupJson(
        profile: StudentProfile?,
        notes: List<StudyNote>,
        exams: List<ExamPlan>,
        tasks: List<RevisionTask>,
        quizResults: List<QuizResult>
    ): String = serializeWorkspaceJson(
        profile = profile,
        notes = notes,
        exams = exams,
        tasks = tasks,
        quizResults = quizResults,
        includeLocalMetadata = false
    )

    override suspend fun importBackupJson(jsonString: String): Result<Int> = try {
        val root = JSONObject(jsonString)
        var importedCount = 0
        val now = Timestamp.now()

        mutex.withLock {
            root.optJSONObject("profile")?.let { p ->
                _profile.value = _profile.value.copy(
                    studentName = p.optString("studentName", _profile.value.studentName).trim()
                        .ifBlank { "Guest Scholar" }.take(80),
                    college = p.optString("college", "").trim().take(120),
                    department = p.optString("department", "").trim().take(100),
                    semester = p.optString("semester", "Sem 5").let {
                        if (it in ALL_SEMESTERS) it else "Sem 5"
                    },
                    dailyGoalTarget = p.optInt("dailyGoalTarget", 5).coerceIn(1, 50),
                    updatedAt = now
                )
                importedCount++
            }

            root.optJSONArray("notes")?.let { arr ->
                val added = mutableListOf<StudyNote>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val title = o.optString("title").trim()
                    val subject = o.optString("subject").trim()
                    if (title.isNotEmpty() && subject.isNotEmpty()) {
                        added.add(
                            StudyNote(
                                id = UUID.randomUUID().toString(),
                                userId = GUEST_USER_ID,
                                title = title.take(160),
                                subject = subject.take(100),
                                semester = o.optString("semester", "Sem 5").let {
                                    if (it in ALL_SEMESTERS) it else "Sem 5"
                                },
                                content = o.optString("content", "").take(50000),
                                keyFormulas = o.optString("keyFormulas", "").take(10000),
                                pdfUri = o.optString("pdfUri").takeIf { it.isNotBlank() }?.take(1000),
                                pdfDisplayName = o.optString("pdfDisplayName").takeIf { it.isNotBlank() }?.take(200),
                                aiSummary = o.optString("aiSummary").takeIf { it.isNotBlank() }?.take(10000),
                                createdAt = now,
                                updatedAt = now
                            )
                        )
                        importedCount++
                    }
                }
                if (added.isNotEmpty()) {
                    _notes.value = added + _notes.value
                }
            }

            root.optJSONArray("exams")?.let { arr ->
                val added = mutableListOf<ExamPlan>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val subject = o.optString("subject").trim()
                    val dateMillis = o.optLong("examDateMillis", System.currentTimeMillis() + 7L * 86_400_000L)
                    if (subject.isNotEmpty() && dateMillis > 0L) {
                        val unitsJson = o.optJSONArray("unitNames")
                        val unitNames = if (unitsJson != null) {
                            (0 until unitsJson.length()).map { unitsJson.getString(it) }
                        } else {
                            listOf("Unit 1", "Unit 2", "Unit 3", "Unit 4", "Unit 5")
                        }
                        added.add(
                            ExamPlan(
                                id = UUID.randomUUID().toString(),
                                userId = GUEST_USER_ID,
                                subject = subject.take(100),
                                examDateMillis = dateMillis,
                                targetGrade = o.optString("targetGrade", "A+").take(20),
                                semester = o.optString("semester", "Sem 5").let {
                                    if (it in ALL_SEMESTERS) it else "Sem 5"
                                },
                                unit1Done = o.optBoolean("unit1Done", false),
                                unit2Done = o.optBoolean("unit2Done", false),
                                unit3Done = o.optBoolean("unit3Done", false),
                                unit4Done = o.optBoolean("unit4Done", false),
                                unit5Done = o.optBoolean("unit5Done", false),
                                unitNames = unitNames.take(5).map { it.take(120) },
                                createdAt = now,
                                updatedAt = now
                            )
                        )
                        importedCount++
                    }
                }
                if (added.isNotEmpty()) {
                    _exams.value = (_exams.value + added).sortedBy { it.examDateMillis }
                }
            }

            root.optJSONArray("tasks")?.let { arr ->
                val added = mutableListOf<RevisionTask>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val title = o.optString("title").trim()
                    if (title.isNotEmpty()) {
                        added.add(
                            RevisionTask(
                                id = UUID.randomUUID().toString(),
                                userId = GUEST_USER_ID,
                                title = title.take(160),
                                subject = o.optString("subject", "").take(100),
                                completed = o.optBoolean("completed", false),
                                createdAt = now,
                                updatedAt = now
                            )
                        )
                        importedCount++
                    }
                }
                if (added.isNotEmpty()) {
                    _tasks.value = added + _tasks.value
                }
            }

            root.optJSONArray("quizResults")?.let { arr ->
                val added = mutableListOf<QuizResult>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val weakJson = o.optJSONArray("weakTopics")
                    val weakTopics = if (weakJson != null) {
                        (0 until weakJson.length()).map { weakJson.getString(it) }
                    } else {
                        emptyList()
                    }
                    val total = o.optInt("totalCount", 5).coerceIn(1, 50)
                    val correct = o.optInt("correctCount", 0).coerceIn(0, total)
                    added.add(
                        QuizResult(
                            id = UUID.randomUUID().toString(),
                            userId = GUEST_USER_ID,
                            subject = o.optString("subject", "General Engineering").take(100),
                            topic = o.optString("topic", "Practice Quiz").take(160),
                            difficulty = o.optString("difficulty", QuizDifficulty.UNIVERSITY_EXAM.label),
                            correctCount = correct,
                            totalCount = total,
                            weakTopics = weakTopics.distinct().take(20).map { it.take(160) },
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                    importedCount++
                }
                if (added.isNotEmpty()) {
                    _quizResults.value = added + _quizResults.value
                }
            }

            persistToDiskLocked()
        }

        Result.success(importedCount)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}
