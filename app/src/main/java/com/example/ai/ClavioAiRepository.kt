package com.example.ai

import android.util.Log
import com.example.data.MarkWeightage
import com.example.data.NoteAiTool
import com.example.data.QuizDifficulty
import com.example.data.QuizQuestion
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "ClavioAiRepository"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class ClavioAiRepository {

    private val academicSystemInstruction = content {
        text(
            "You are Clavio, an expert university engineering professor and academic exam coach. " +
                "Write clear, structured, exam-scoring answers tailored for undergraduate engineering and college exams. " +
                "Use crisp Markdown headings (##), bullet lists (-), bold terms (**term**), and fenced code blocks (```) " +
                "for equations, algorithms, or clean ASCII diagrams."
        )
    }

    private fun createTextModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = academicSystemInstruction,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryTextModel by lazy {
        createTextModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackTextModel by lazy {
        createTextModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private val quizResponseSchema = Schema.obj(
        properties = mapOf(
            "questions" to Schema.array(
                description = "List of university-grade multiple choice questions",
                items = Schema.obj(
                    properties = mapOf(
                        "question" to Schema.string(description = "Clear MCQ stem"),
                        "options" to Schema.array(
                            items = Schema.string(),
                            description = "Exactly 4 concise answer options"
                        ),
                        "correctIndex" to Schema.integer(description = "Zero-based index (0..3) of the correct option"),
                        "explanation" to Schema.string(description = "Step-by-step academic explanation for the correct answer"),
                        "conceptTag" to Schema.string(description = "Short sub-topic name (2-5 words) for weak-topic tracking")
                    )
                )
            )
        )
    )

    private fun createQuizModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = quizResponseSchema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryQuizModel by lazy {
        createQuizModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackQuizModel by lazy {
        createQuizModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun streamExamAnswer(
        subject: String,
        topicOrQuestion: String,
        weightage: MarkWeightage,
        onChunk: (String) -> Unit
    ): String {
        val formatInstruction = when (weightage) {
            MarkWeightage.TWO_MARKS -> """
                Format strictly for a **2-Mark University Short Answer**:
                - Crisp 3–4 line formal definition.
                - 1 key formula, law, or concrete engineering example inside a code block if mathematical.
                - Keep concise, punchy, and exam-ready.
            """.trimIndent()

            MarkWeightage.FIVE_MARKS -> """
                Format strictly for a **5-Mark University Answer**:
                - ## Introduction (2 sentences)
                - ## Key Points (4–5 crisp bullet points with **bold lead-ins**)
                - ## Formula / Example (if applicable)
                - ## Concise Summary (2 lines)
            """.trimIndent()

            MarkWeightage.TEN_MARKS -> """
                Format strictly for a **10-Mark University Answer**:
                - ## Introduction & Concept Overview
                - ## Step-by-Step Explanation / Derivation (numbered steps)
                - ## Architecture / Block Diagram (clean ASCII diagram inside ``` text block where helpful)
                - ## Key Equations & Properties
                - ## Conclusion
            """.trimIndent()

            MarkWeightage.SIXTEEN_MARKS -> """
                Format strictly for a **16-Mark Full University Essay**:
                - ## 1. Introduction & Motivation
                - ## 2. Detailed Theoretical Subsections (clear subheadings and bullet points)
                - ## 3. Mathematical Formulation / Algorithm / Architecture Steps (use ``` blocks for formulas, pseudocode, and an ASCII diagram)
                - ## 4. Comparison Table (clean aligned ASCII or Markdown table comparing trade-offs/approaches)
                - ## 5. Real-World Engineering Applications
                - ## 6. Exam-Ready Conclusion & Key Takeaways
            """.trimIndent()
        }

        val prompt = """
            Subject: $subject
            Question / Topic: $topicOrQuestion
            Weightage: ${weightage.label}

            $formatInstruction
        """.trimIndent()

        return runWithFallback(primaryTextModel, fallbackTextModel) { model ->
            val accumulated = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onChunk(accumulated.toString())
                }
            }
            accumulated.toString()
        }
    }

    suspend fun streamNoteStudyTool(
        noteTitle: String,
        subject: String,
        noteContent: String,
        keyFormulas: String,
        tool: NoteAiTool,
        onChunk: (String) -> Unit
    ): String {
        val taskDirective = when (tool) {
            NoteAiTool.SUMMARIZE_5_BULLETS ->
                "Summarize these study notes into **5 high-yield exam revision bullet points**. Highlight critical definitions and formulas in bold."

            NoteAiTool.EXTRACT_2_MARK_QS ->
                "Extract **6 high-probability University 2-Mark Exam Questions** from these notes, each followed by a crisp 2–3 line model answer."

            NoteAiTool.GENERATE_FLASHCARDS ->
                "Generate **6 rapid-revision Q&A Flashcards** formatted clearly as:\n## Card N\n**Front (Prompt):** ...\n**Back (Answer):** ..."
        }

        val prompt = """
            Subject: $subject
            Note Title: $noteTitle
            Key Formulas: ${keyFormulas.ifBlank { "None listed" }}
            Study Notes:
            ${noteContent.take(12000)}

            Task: $taskDirective
        """.trimIndent()

        return runWithFallback(primaryTextModel, fallbackTextModel) { model ->
            val accumulated = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onChunk(accumulated.toString())
                }
            }
            accumulated.toString()
        }
    }

    suspend fun generatePracticeQuiz(
        subject: String,
        topic: String,
        sourceNoteContent: String?,
        questionCount: Int,
        difficulty: QuizDifficulty
    ): List<QuizQuestion> {
        val count = questionCount.coerceIn(5, 10)
        val contextSection = if (!sourceNoteContent.isNullOrBlank()) {
            "\nBase the questions strictly on these student notes:\n${sourceNoteContent.take(10000)}\n"
        } else {
            ""
        }

        val prompt = """
            Create exactly $count undergraduate engineering/college multiple-choice questions.
            Subject: $subject
            Topic: $topic
            Difficulty: ${difficulty.label}
            $contextSection
            Requirements:
            - Exactly 4 distinct options per question.
            - correctIndex must be 0, 1, 2, or 3.
            - Provide a clear step-by-step explanation for every question.
            - Provide a concise conceptTag (2-5 words) describing the specific concept tested.
        """.trimIndent()

        val jsonString = runWithFallback(primaryQuizModel, fallbackQuizModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("AI returned an empty quiz response.")
        }

        val root = JSONObject(jsonString)
        val arr = root.getJSONArray("questions")
        val questions = mutableListOf<QuizQuestion>()
        for (i in 0 until arr.length()) {
            val item = arr.getJSONObject(i)
            val optionsJson = item.getJSONArray("options")
            val options = (0 until optionsJson.length()).map { optionsJson.getString(it) }
            if (options.size >= 2) {
                val safeCorrectIndex = item.optInt("correctIndex", 0).coerceIn(0, options.lastIndex)
                questions.add(
                    QuizQuestion(
                        question = item.getString("question"),
                        options = options,
                        correctIndex = safeCorrectIndex,
                        explanation = item.optString("explanation", "Review this concept in your notes."),
                        conceptTag = item.optString("conceptTag", topic).ifBlank { topic }
                    )
                )
            }
        }
        if (questions.isEmpty()) {
            throw IllegalStateException("No valid quiz questions could be parsed.")
        }
        return questions
    }
}
