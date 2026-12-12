package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

val ALL_SEMESTERS = listOf(
    "Sem 1", "Sem 2", "Sem 3", "Sem 4",
    "Sem 5", "Sem 6", "Sem 7", "Sem 8"
)

val TARGET_GRADES = listOf("O", "A+", "A", "B+", "B")

enum class MarkWeightage(
    val label: String,
    val shortLabel: String,
    val rubricSummary: String
) {
    TWO_MARKS(
        label = "2 Marks",
        shortLabel = "2M",
        rubricSummary = "Crisp 3–4 line definition + 1 key formula or example"
    ),
    FIVE_MARKS(
        label = "5 Marks",
        shortLabel = "5M",
        rubricSummary = "Brief intro, 4–5 bulleted key points, and concise summary"
    ),
    TEN_MARKS(
        label = "10 Marks",
        shortLabel = "10M",
        rubricSummary = "Headings, step-by-step derivation, ASCII diagram, equations & conclusion"
    ),
    SIXTEEN_MARKS(
        label = "16 Marks",
        shortLabel = "16M",
        rubricSummary = "Full university essay: Intro, subsections, math/algorithm, comparison table & conclusion"
    )
}

enum class NoteAiTool(val label: String, val shortLabel: String) {
    SUMMARIZE_5_BULLETS("Summarize in 5 Bullets", "5-Bullet Summary"),
    EXTRACT_2_MARK_QS("Extract 2-Mark Questions", "2-Mark Q&A"),
    GENERATE_FLASHCARDS("Generate Flashcards", "Flashcards")
}

enum class QuizDifficulty(val label: String) {
    EASY("Easy"),
    UNIVERSITY_EXAM("University Exam"),
    HARD("Hard")
}

data class QuizQuestion(
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String,
    val conceptTag: String
)

@Keep
@IgnoreExtraProperties
data class StudentProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val studentName: String = "Engineering Scholar",
    val college: String = "",
    val department: String = "Computer Science & Engineering",
    val semester: String = "Sem 5",
    val streakDays: Int = 1,
    val dailyGoalTarget: Int = 5,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StudyNote(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val subject: String = "",
    val semester: String = "Sem 5",
    val content: String = "",
    val keyFormulas: String = "",
    val pdfUri: String? = null,
    val pdfDisplayName: String? = null,
    val aiSummary: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ExamPlan(
    @DocumentId val id: String = "",
    val userId: String = "",
    val subject: String = "",
    val examDateMillis: Long = System.currentTimeMillis() + 14L * 86_400_000L,
    val targetGrade: String = "A+",
    val semester: String = "Sem 5",
    val unit1Done: Boolean = false,
    val unit2Done: Boolean = false,
    val unit3Done: Boolean = false,
    val unit4Done: Boolean = false,
    val unit5Done: Boolean = false,
    val unitNames: List<String> = listOf(
        "Unit 1: Fundamentals",
        "Unit 2: Core Theory",
        "Unit 3: Design & Analysis",
        "Unit 4: Advanced Systems",
        "Unit 5: Applications & Case Studies"
    ),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val completedUnitsCount: Int
        get() = listOf(unit1Done, unit2Done, unit3Done, unit4Done, unit5Done).count { it }

    val progressFraction: Float
        get() = completedUnitsCount / 5f
}

@Keep
@IgnoreExtraProperties
data class RevisionTask(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val subject: String = "",
    val completed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class QuizResult(
    @DocumentId val id: String = "",
    val userId: String = "",
    val subject: String = "",
    val topic: String = "",
    val difficulty: String = "University Exam",
    val correctCount: Int = 0,
    val totalCount: Int = 5,
    val weakTopics: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val accuracyPercent: Int
        get() = if (totalCount > 0) ((correctCount * 100f) / totalCount).toInt() else 0
}
