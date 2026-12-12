package com.example.ai

import android.util.Log
import com.example.data.MarkWeightage
import com.example.data.NoteAiTool
import com.example.data.QuizDifficulty
import com.example.data.QuizQuestion
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.preparePost
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.utils.io.readUTF8Line
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "ClavioAiRepository"
private const val GEMINI_API_BASE = "https://generativelanguage.googleapis.com/v1beta/models"
private const val PRIMARY_MODEL = "gemini-2.5-flash"
private const val FALLBACK_MODEL = "gemini-2.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 30_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private const val ACADEMIC_SYSTEM_PROMPT =
    "You are Clavio, an expert university engineering professor and academic exam coach. " +
        "Write clear, structured, exam-scoring answers tailored for undergraduate engineering and college exams. " +
        "Use crisp Markdown headings (##), bullet lists (-), bold terms (**term**), and fenced code blocks (```) " +
        "for equations, algorithms, or clean ASCII diagrams."

/**
 * Direct Gemini REST API client powered by Ktor Android engine (Zero-Firebase).
 * Sends the API key exclusively via the `x-goog-api-key` HTTP header (never in URLs or logs),
 * streams exam answers & study tools via Server-Sent Events (`alt=sse`), and enforces
 * structured JSON schema responses for practice quizzes.
 */
class ClavioAiRepository(
    private val apiKeyProvider: () -> String
) {
    private val httpClient = HttpClient(Android) {
        engine {
            connectTimeout = 20_000
            socketTimeout = 35_000
        }
    }

    fun close() {
        runCatching { httpClient.close() }
    }

    private fun requireApiKey(): String {
        val key = apiKeyProvider().trim()
        if (key.length < 16 || key.startsWith("YOUR_", ignoreCase = true)) {
            throw IllegalStateException(
                "Gemini API key is not configured yet. Add GEMINI_API_KEY in AI Studio Secrets or enter it in Profile -> Backend & AI Settings."
            )
        }
        return key
    }

    private fun isTransientStatus(statusCode: Int): Boolean =
        statusCode == 429 || statusCode == 500 || statusCode == 503 || statusCode == 504

    private suspend fun <T> runWithFallback(
        block: suspend (modelName: String, apiKey: String) -> T
    ): T {
        val apiKey = requireApiKey()
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(PRIMARY_MODEL, apiKey) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; falling back to $FALLBACK_MODEL")
        } catch (e: CancellationException) {
            throw e
        } catch (e: TransientGeminiException) {
            Log.w(TAG, "Primary model hit transient error (${e.statusCode}); falling back to $FALLBACK_MODEL")
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(FALLBACK_MODEL, apiKey) }
    }

    private class TransientGeminiException(val statusCode: Int, message: String) : Exception(message)

    private fun buildTextRequestBody(prompt: String): String {
        val root = JSONObject()
        root.put(
            "system_instruction",
            JSONObject().put(
                "parts",
                JSONArray().put(JSONObject().put("text", ACADEMIC_SYSTEM_PROMPT))
            )
        )
        root.put(
            "contents",
            JSONArray().put(
                JSONObject()
                    .put("role", "user")
                    .put("parts", JSONArray().put(JSONObject().put("text", prompt)))
            )
        )
        root.put(
            "generationConfig",
            JSONObject()
                .put("temperature", 0.4)
                .put("maxOutputTokens", 4096)
        )
        return root.toString()
    }

    private fun extractCandidateText(jsonPayload: String): String {
        val obj = JSONObject(jsonPayload)
        val candidates = obj.optJSONArray("candidates") ?: return ""
        if (candidates.length() == 0) return ""
        val content = candidates.getJSONObject(0).optJSONObject("content") ?: return ""
        val parts = content.optJSONArray("parts") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i)
            val text = part?.optString("text").orEmpty()
            if (text.isNotEmpty()) sb.append(text)
        }
        return sb.toString()
    }

    private fun parseApiErrorMessage(statusCode: Int, rawBody: String): String {
        val serverMsg = runCatching {
            JSONObject(rawBody).optJSONObject("error")?.optString("message").orEmpty()
        }.getOrDefault("")
        return when {
            statusCode == 400 && serverMsg.contains("API key", ignoreCase = true) ->
                "Invalid Gemini API key. Check your key in Profile -> Backend & AI Settings."
            statusCode == 401 || statusCode == 403 ->
                "Gemini API key was rejected ($statusCode). Verify your key in Profile Settings."
            statusCode == 429 ->
                "Gemini rate limit reached. Please wait a few seconds and try again."
            serverMsg.isNotBlank() -> serverMsg.take(180)
            else -> "Gemini request failed (HTTP $statusCode). Please try again."
        }
    }

    private suspend fun streamGeminiPrompt(
        prompt: String,
        onChunk: (String) -> Unit
    ): String = runWithFallback { modelName, apiKey ->
        val accumulated = StringBuilder()
        val bodyJson = buildTextRequestBody(prompt)
        httpClient.preparePost("$GEMINI_API_BASE/$modelName:streamGenerateContent?alt=sse") {
            header("x-goog-api-key", apiKey)
            contentType(ContentType.Application.Json)
            setBody(bodyJson)
        }.execute { response ->
            if (!response.status.isSuccess()) {
                val errBody = runCatching { response.bodyAsText() }.getOrDefault("")
                val friendly = parseApiErrorMessage(response.status.value, errBody)
                if (isTransientStatus(response.status.value)) {
                    throw TransientGeminiException(response.status.value, friendly)
                }
                throw IllegalStateException(friendly)
            }

            val channel = response.bodyAsChannel()
            while (!channel.isClosedForRead) {
                val line = channel.readUTF8Line() ?: break
                if (line.startsWith("data:")) {
                    val data = line.removePrefix("data:").trim()
                    if (data.isNotEmpty() && data != "[DONE]") {
                        val delta = runCatching { extractCandidateText(data) }.getOrDefault("")
                        if (delta.isNotEmpty()) {
                            accumulated.append(delta)
                            onChunk(accumulated.toString())
                        }
                    }
                }
            }
        }
        accumulated.toString()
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

        return streamGeminiPrompt(prompt, onChunk)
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

        return streamGeminiPrompt(prompt, onChunk)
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

        val quizSchema = JSONObject()
            .put("type", "OBJECT")
            .put(
                "properties",
                JSONObject().put(
                    "questions",
                    JSONObject()
                        .put("type", "ARRAY")
                        .put(
                            "items",
                            JSONObject()
                                .put("type", "OBJECT")
                                .put(
                                    "properties",
                                    JSONObject()
                                        .put("question", JSONObject().put("type", "STRING"))
                                        .put(
                                            "options",
                                            JSONObject()
                                                .put("type", "ARRAY")
                                                .put("items", JSONObject().put("type", "STRING"))
                                        )
                                        .put("correctIndex", JSONObject().put("type", "INTEGER"))
                                        .put("explanation", JSONObject().put("type", "STRING"))
                                        .put("conceptTag", JSONObject().put("type", "STRING"))
                                )
                                .put(
                                    "required",
                                    JSONArray()
                                        .put("question")
                                        .put("options")
                                        .put("correctIndex")
                                        .put("explanation")
                                        .put("conceptTag")
                                )
                        )
                )
            )
            .put("required", JSONArray().put("questions"))

        val requestBody = JSONObject()
            .put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                )
            )
            .put(
                "generationConfig",
                JSONObject()
                    .put("responseMimeType", "application/json")
                    .put("responseSchema", quizSchema)
                    .put("maxOutputTokens", 8192)
            )
            .toString()

        val jsonString = runWithFallback { modelName, apiKey ->
            val response = httpClient.post("$GEMINI_API_BASE/$modelName:generateContent") {
                header("x-goog-api-key", apiKey)
                contentType(ContentType.Application.Json)
                setBody(requestBody)
            }
            val rawText = response.bodyAsText()
            if (!response.status.isSuccess()) {
                val friendly = parseApiErrorMessage(response.status.value, rawText)
                if (isTransientStatus(response.status.value)) {
                    throw TransientGeminiException(response.status.value, friendly)
                }
                throw IllegalStateException(friendly)
            }
            extractCandidateText(rawText)
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("AI returned an empty quiz response.")
        }

        val cleanedJson = jsonString.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

        val root = JSONObject(cleanedJson)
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
