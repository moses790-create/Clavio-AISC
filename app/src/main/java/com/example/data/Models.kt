package com.example.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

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

@Serializable
data class QuizQuestion(
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String,
    val conceptTag: String
)

@Serializable
data class StudentProfile(
    @SerialName("user_id") val userId: String = "",
    @SerialName("student_name") val studentName: String = "Engineering Scholar",
    @SerialName("college") val college: String = "",
    @SerialName("department") val department: String = "Computer Science & Engineering",
    @SerialName("semester") val semester: String = "Sem 5",
    @SerialName("streak_days") val streakDays: Int = 1,
    @SerialName("daily_goal_target") val dailyGoalTarget: Int = 5,
    @SerialName("created_at_millis") val createdAtMillis: Long = System.currentTimeMillis(),
    @SerialName("updated_at_millis") val updatedAtMillis: Long = System.currentTimeMillis()
)

@Serializable
data class StudyNote(
    @SerialName("id") val id: String = "",
    @SerialName("user_id") val userId: String = "",
    @SerialName("title") val title: String = "",
    @SerialName("subject") val subject: String = "",
    @SerialName("semester") val semester: String = "Sem 5",
    @SerialName("content") val content: String = "",
    @SerialName("key_formulas") val keyFormulas: String = "",
    @SerialName("pdf_uri") val pdfUri: String? = null,
    @SerialName("pdf_display_name") val pdfDisplayName: String? = null,
    @SerialName("ai_summary") val aiSummary: String? = null,
    @SerialName("created_at_millis") val createdAtMillis: Long = System.currentTimeMillis(),
    @SerialName("updated_at_millis") val updatedAtMillis: Long = System.currentTimeMillis()
)

@Serializable
data class ExamPlan(
    @SerialName("id") val id: String = "",
    @SerialName("user_id") val userId: String = "",
    @SerialName("subject") val subject: String = "",
    @SerialName("exam_date_millis") val examDateMillis: Long = System.currentTimeMillis() + 14L * 86_400_000L,
    @SerialName("target_grade") val targetGrade: String = "A+",
    @SerialName("semester") val semester: String = "Sem 5",
    @SerialName("unit1_done") val unit1Done: Boolean = false,
    @SerialName("unit2_done") val unit2Done: Boolean = false,
    @SerialName("unit3_done") val unit3Done: Boolean = false,
    @SerialName("unit4_done") val unit4Done: Boolean = false,
    @SerialName("unit5_done") val unit5Done: Boolean = false,
    @SerialName("unit_names") val unitNames: List<String> = listOf(
        "Unit 1: Fundamentals",
        "Unit 2: Core Theory",
        "Unit 3: Design & Analysis",
        "Unit 4: Advanced Systems",
        "Unit 5: Applications & Case Studies"
    ),
    @SerialName("created_at_millis") val createdAtMillis: Long = System.currentTimeMillis(),
    @SerialName("updated_at_millis") val updatedAtMillis: Long = System.currentTimeMillis()
) {
    val completedUnitsCount: Int
        get() = listOf(unit1Done, unit2Done, unit3Done, unit4Done, unit5Done).count { it }

    val progressFraction: Float
        get() = completedUnitsCount / 5f
}

@Serializable
data class RevisionTask(
    @SerialName("id") val id: String = "",
    @SerialName("user_id") val userId: String = "",
    @SerialName("title") val title: String = "",
    @SerialName("subject") val subject: String = "",
    @SerialName("completed") val completed: Boolean = false,
    @SerialName("created_at_millis") val createdAtMillis: Long = System.currentTimeMillis(),
    @SerialName("updated_at_millis") val updatedAtMillis: Long = System.currentTimeMillis()
)

@Serializable
data class QuizResult(
    @SerialName("id") val id: String = "",
    @SerialName("user_id") val userId: String = "",
    @SerialName("subject") val subject: String = "",
    @SerialName("topic") val topic: String = "",
    @SerialName("difficulty") val difficulty: String = "University Exam",
    @SerialName("correct_count") val correctCount: Int = 0,
    @SerialName("total_count") val totalCount: Int = 5,
    @SerialName("weak_topics") val weakTopics: List<String> = emptyList(),
    @SerialName("created_at_millis") val createdAtMillis: Long = System.currentTimeMillis(),
    @SerialName("updated_at_millis") val updatedAtMillis: Long = System.currentTimeMillis()
) {
    val accuracyPercent: Int
        get() = if (totalCount > 0) ((correctCount * 100f) / totalCount).toInt() else 0
}
