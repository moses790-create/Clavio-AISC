package com.example.data

import android.content.Context
import com.example.R
import com.example.data.local.CachedNoteEntity
import com.example.data.local.LocalStudyDao
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

class ClavioRepository(
    private val db: FirebaseFirestore,
    private val localStudyDao: LocalStudyDao? = null
) : ClavioStudyStore {
    override val isLocalGuestMode: Boolean = false

    constructor(context: Context, localStudyDao: LocalStudyDao? = null) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        localStudyDao = localStudyDao
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("Please sign in with Google to access your Clavio study workspace.")
        }
        return uid
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    private fun <T> Flow<T>.logFirestoreErrors(
        uid: String,
        operation: OperationType,
        path: String
    ): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operation, path)
        }
        throw error
    }

    // ---- PROFILE ----

    override fun observeProfile(): Flow<StudentProfile?> = flow {
        val uid = requireUserId()
        val path = "users/$uid"
        emitAll(
            userDoc(uid)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(
                        StudentProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .logFirestoreErrors(uid, OperationType.GET, path)
        )
    }

    override suspend fun ensureProfileInitialized(defaultName: String): Result<Unit> {
        var docPath = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid)
            docPath = ref.path
            val snap = ref.get().await()
            if (!snap.exists()) {
                val safeName = defaultName.trim().ifBlank { "Engineering Scholar" }.take(80)
                val payload = mapOf(
                    "userId" to uid,
                    "studentName" to safeName,
                    "college" to "",
                    "department" to "Computer Science & Engineering",
                    "semester" to "Sem 5",
                    "streakDays" to 1,
                    "dailyGoalTarget" to 5,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun updateProfile(
        studentName: String,
        college: String,
        department: String,
        semester: String,
        dailyGoalTarget: Int
    ): Result<Unit> {
        var docPath = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid)
            docPath = ref.path
            val cleanName = studentName.trim().ifBlank { "Engineering Scholar" }.take(80)
            val cleanSemester = if (semester in ALL_SEMESTERS) semester else "Sem 5"
            val cleanGoal = dailyGoalTarget.coerceIn(1, 50)
            ref.update(
                mapOf(
                    "studentName" to cleanName,
                    "college" to college.trim().take(120),
                    "department" to department.trim().take(100),
                    "semester" to cleanSemester,
                    "dailyGoalTarget" to cleanGoal,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun incrementStreak(currentStreak: Int): Result<Unit> {
        var docPath = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid)
            docPath = ref.path
            ref.update(
                mapOf(
                    "streakDays" to (currentStreak + 1).coerceAtMost(10000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // ---- STUDY NOTES ----

    override fun observeNotes(): Flow<List<StudyNote>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/notes"
        emitAll(
            userDoc(uid).collection("notes")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    val notes = snapshot.toObjects(
                        StudyNote::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    // Mirror to Room offline cache safely
                    localStudyDao?.let { dao ->
                        try {
                            dao.clearUserNotes(uid)
                            dao.upsertNotes(
                                notes.map { n ->
                                    CachedNoteEntity(
                                        id = n.id,
                                        userId = uid,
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
                            // Local cache mirror failure should never disrupt Firestore stream
                        }
                    }
                    notes
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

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
        var docPath = "users/unauthenticated/notes"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(160)
            val cleanSubject = subject.trim().take(100)
            require(cleanTitle.isNotEmpty()) { "Note title cannot be empty." }
            require(cleanSubject.isNotEmpty()) { "Subject name cannot be empty." }
            val cleanSemester = if (semester in ALL_SEMESTERS) semester else "Sem 5"

            val collection = userDoc(uid).collection("notes")
            if (existingNoteId.isNullOrBlank()) {
                val docRef = collection.document()
                docPath = docRef.path
                val payload = mapOf<String, Any?>(
                    "userId" to uid,
                    "title" to cleanTitle,
                    "subject" to cleanSubject,
                    "semester" to cleanSemester,
                    "content" to content.take(50000),
                    "keyFormulas" to keyFormulas.take(10000),
                    "pdfUri" to pdfUri?.take(1000),
                    "pdfDisplayName" to pdfDisplayName?.take(200),
                    "aiSummary" to aiSummary?.take(10000),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
                Result.success(docRef.id)
            } else {
                val docRef = collection.document(existingNoteId)
                docPath = docRef.path
                val updates = mutableMapOf<String, Any>(
                    "title" to cleanTitle,
                    "subject" to cleanSubject,
                    "semester" to cleanSemester,
                    "content" to content.take(50000),
                    "keyFormulas" to keyFormulas.take(10000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (pdfUri != null) updates["pdfUri"] = pdfUri.take(1000)
                if (pdfDisplayName != null) updates["pdfDisplayName"] = pdfDisplayName.take(200)
                if (aiSummary != null) updates["aiSummary"] = aiSummary.take(10000)
                docRef.update(updates).await()
                Result.success(existingNoteId)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (existingNoteId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE,
                docPath
            )
            Result.failure(e)
        }
    }

    override suspend fun updateNoteAiSummary(noteId: String, aiSummary: String): Result<Unit> {
        var docPath = "users/unauthenticated/notes/$noteId"
        return try {
            val uid = requireUserId()
            require(noteId.isNotBlank()) { "Note ID is required." }
            val ref = userDoc(uid).collection("notes").document(noteId)
            docPath = ref.path
            ref.update(
                mapOf(
                    "aiSummary" to aiSummary.take(10000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteNote(noteId: String): Result<Unit> {
        var docPath = "users/unauthenticated/notes/$noteId"
        return try {
            val uid = requireUserId()
            require(noteId.isNotBlank()) { "Note ID is required." }
            val ref = userDoc(uid).collection("notes").document(noteId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // ---- EXAM PLANS ----

    override fun observeExams(): Flow<List<ExamPlan>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/exams"
        emitAll(
            userDoc(uid).collection("exams")
                .orderBy("examDateMillis", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ExamPlan::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    override suspend fun addExam(
        subject: String,
        examDateMillis: Long,
        targetGrade: String,
        semester: String,
        unitNames: List<String>
    ): Result<Unit> {
        var docPath = "users/unauthenticated/exams"
        return try {
            val uid = requireUserId()
            val cleanSubject = subject.trim().take(100)
            require(cleanSubject.isNotEmpty()) { "Exam subject cannot be empty." }
            require(examDateMillis > 0L) { "Please pick a valid exam date." }
            val cleanSemester = if (semester in ALL_SEMESTERS) semester else "Sem 5"
            val cleanUnits = unitNames.take(5).mapIndexed { idx, name ->
                name.trim().ifBlank { "Unit ${idx + 1}" }.take(120)
            }
            val ref = userDoc(uid).collection("exams").document()
            docPath = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "subject" to cleanSubject,
                    "examDateMillis" to examDateMillis,
                    "targetGrade" to targetGrade.trim().ifBlank { "A+" }.take(20),
                    "semester" to cleanSemester,
                    "unit1Done" to false,
                    "unit2Done" to false,
                    "unit3Done" to false,
                    "unit4Done" to false,
                    "unit5Done" to false,
                    "unitNames" to cleanUnits,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun toggleExamUnit(examId: String, unitIndex: Int, done: Boolean): Result<Unit> {
        var docPath = "users/unauthenticated/exams/$examId"
        return try {
            val uid = requireUserId()
            require(examId.isNotBlank()) { "Exam ID is required." }
            val fieldName = when (unitIndex) {
                1 -> "unit1Done"
                2 -> "unit2Done"
                3 -> "unit3Done"
                4 -> "unit4Done"
                5 -> "unit5Done"
                else -> throw IllegalArgumentException("Invalid unit index: $unitIndex")
            }
            val ref = userDoc(uid).collection("exams").document(examId)
            docPath = ref.path
            ref.update(
                mapOf(
                    fieldName to done,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteExam(examId: String): Result<Unit> {
        var docPath = "users/unauthenticated/exams/$examId"
        return try {
            val uid = requireUserId()
            require(examId.isNotBlank()) { "Exam ID is required." }
            val ref = userDoc(uid).collection("exams").document(examId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // ---- DAILY REVISION TASKS ----

    override fun observeTasks(): Flow<List<RevisionTask>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/tasks"
        emitAll(
            userDoc(uid).collection("tasks")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        RevisionTask::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    override suspend fun addTask(title: String, subject: String): Result<Unit> {
        var docPath = "users/unauthenticated/tasks"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(160)
            require(cleanTitle.isNotEmpty()) { "Task title cannot be empty." }
            val ref = userDoc(uid).collection("tasks").document()
            docPath = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "title" to cleanTitle,
                    "subject" to subject.trim().take(100),
                    "completed" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun toggleTask(taskId: String, completed: Boolean): Result<Unit> {
        var docPath = "users/unauthenticated/tasks/$taskId"
        return try {
            val uid = requireUserId()
            require(taskId.isNotBlank()) { "Task ID is required." }
            val ref = userDoc(uid).collection("tasks").document(taskId)
            docPath = ref.path
            ref.update(
                mapOf(
                    "completed" to completed,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteTask(taskId: String): Result<Unit> {
        var docPath = "users/unauthenticated/tasks/$taskId"
        return try {
            val uid = requireUserId()
            require(taskId.isNotBlank()) { "Task ID is required." }
            val ref = userDoc(uid).collection("tasks").document(taskId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // ---- PRACTICE QUIZ RESULTS ----

    override fun observeQuizResults(): Flow<List<QuizResult>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/quizResults"
        emitAll(
            userDoc(uid).collection("quizResults")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        QuizResult::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    override suspend fun saveQuizResult(
        subject: String,
        topic: String,
        difficulty: QuizDifficulty,
        correctCount: Int,
        totalCount: Int,
        weakTopics: List<String>
    ): Result<Unit> {
        var docPath = "users/unauthenticated/quizResults"
        return try {
            val uid = requireUserId()
            val cleanTotal = totalCount.coerceIn(1, 50)
            val cleanCorrect = correctCount.coerceIn(0, cleanTotal)
            val ref = userDoc(uid).collection("quizResults").document()
            docPath = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "subject" to subject.trim().ifBlank { "General Engineering" }.take(100),
                    "topic" to topic.trim().ifBlank { "Practice Quiz" }.take(160),
                    "difficulty" to difficulty.label,
                    "correctCount" to cleanCorrect,
                    "totalCount" to cleanTotal,
                    "weakTopics" to weakTopics.distinct().take(20).map { it.take(160) },
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    // ---- JSON EXPORT / IMPORT FOR REINSTALL-SAFE OFFLINE BACKUP ----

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
            val uid = requireUserId()
            ensureProfileInitialized(auth.currentUser?.displayName ?: "Engineering Scholar")
            val root = JSONObject(jsonString)
            var importedCount = 0

            root.optJSONObject("profile")?.let { p ->
                updateProfile(
                    studentName = p.optString("studentName", "Engineering Scholar"),
                    college = p.optString("college", ""),
                    department = p.optString("department", ""),
                    semester = p.optString("semester", "Sem 5"),
                    dailyGoalTarget = p.optInt("dailyGoalTarget", 5)
                )
                importedCount++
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
                    val dateMillis = obj.optLong("examDateMillis", System.currentTimeMillis() + 7L * 86_400_000L)
                    if (subject.isNotEmpty() && dateMillis > 0L) {
                        val unitsJson = obj.optJSONArray("unitNames")
                        val unitNames = if (unitsJson != null) {
                            (0 until unitsJson.length()).map { unitsJson.getString(it) }
                        } else {
                            listOf("Unit 1", "Unit 2", "Unit 3", "Unit 4", "Unit 5")
                        }
                        val ref = userDoc(uid).collection("exams").document()
                        ref.set(
                            mapOf(
                                "userId" to uid,
                                "subject" to subject.take(100),
                                "examDateMillis" to dateMillis,
                                "targetGrade" to obj.optString("targetGrade", "A+").take(20),
                                "semester" to obj.optString("semester", "Sem 5").let {
                                    if (it in ALL_SEMESTERS) it else "Sem 5"
                                },
                                "unit1Done" to obj.optBoolean("unit1Done", false),
                                "unit2Done" to obj.optBoolean("unit2Done", false),
                                "unit3Done" to obj.optBoolean("unit3Done", false),
                                "unit4Done" to obj.optBoolean("unit4Done", false),
                                "unit5Done" to obj.optBoolean("unit5Done", false),
                                "unitNames" to unitNames.take(5).map { it.take(120) },
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                        importedCount++
                    }
                }
            }

            root.optJSONArray("tasks")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val title = obj.optString("title").trim()
                    if (title.isNotEmpty()) {
                        val ref = userDoc(uid).collection("tasks").document()
                        ref.set(
                            mapOf(
                                "userId" to uid,
                                "title" to title.take(160),
                                "subject" to obj.optString("subject", "").take(100),
                                "completed" to obj.optBoolean("completed", false),
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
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
            handleFirestoreError(e, OperationType.WRITE, "users/${auth.currentUser?.uid}/import")
            Result.failure(e)
        }
    }
}
