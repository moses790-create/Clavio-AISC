package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.MarkWeightage
import com.example.data.QuizDifficulty
import com.example.data.StudyNote
import com.example.ui.components.ClavioTopAppBar
import com.example.ui.components.FormattedAcademicText
import com.example.ui.theme.ClavioCoralSpark
import com.example.ui.theme.ClavioMidnightNavy
import com.example.ui.theme.LocalClavioColors
import com.example.viewmodel.AiStudioViewModel
import com.example.viewmodel.AiTextUiState
import com.example.viewmodel.ClavioDashboardSummary
import com.example.viewmodel.QuizPlayerUiState

@Composable
fun AiTutorScreen(
    aiViewModel: AiStudioViewModel,
    dashboard: ClavioDashboardSummary,
    initialMode: Int = 0,
    onSaveAnswerToNotes: (title: String, subject: String, semester: String, content: String) -> Unit,
    onRecordQuizResult: (subject: String, topic: String, difficulty: QuizDifficulty, correct: Int, total: Int, weakTopics: List<String>) -> Unit,
    onShowMessage: (String) -> Unit
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(initialMode) }

    LaunchedEffect(initialMode) {
        selectedTab = initialMode
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ClavioTopAppBar(subtitle = "AI Study Studio")

        // Mode Switcher: Exam Answer Writer | Practice Quiz & Analytics
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            SegmentedButton(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                icon = { Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.testTag("ai_tab_exam_writer")
            ) {
                Text("Exam Writer")
            }
            SegmentedButton(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                icon = { Icon(Icons.Filled.Quiz, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.testTag("ai_tab_practice_quiz")
            ) {
                Text("Quiz & Radar")
            }
        }

        if (selectedTab == 0) {
            ExamAnswerWriterContent(
                aiViewModel = aiViewModel,
                currentSemester = dashboard.profile.semester,
                onSaveAnswerToNotes = onSaveAnswerToNotes,
                onShowMessage = onShowMessage
            )
        } else {
            PracticeQuizAndAnalyticsContent(
                aiViewModel = aiViewModel,
                dashboard = dashboard,
                onRecordQuizResult = onRecordQuizResult
            )
        }
    }
}

@Composable
private fun ExamAnswerWriterContent(
    aiViewModel: AiStudioViewModel,
    currentSemester: String,
    onSaveAnswerToNotes: (title: String, subject: String, semester: String, content: String) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val subject by aiViewModel.answerSubject.collectAsStateWithLifecycle()
    val topic by aiViewModel.answerTopic.collectAsStateWithLifecycle()
    val weightage by aiViewModel.selectedWeightage.collectAsStateWithLifecycle()
    val uiState by aiViewModel.answerUiState.collectAsStateWithLifecycle()
    val clavioColors = LocalClavioColors.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, clavioColors.cardBorder)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "University Exam Answer Formatter",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    OutlinedTextField(
                        value = subject,
                        onValueChange = aiViewModel::setAnswerSubject,
                        label = { Text("Subject Name") },
                        placeholder = { Text("e.g., Operating Systems, DBMS, Signals") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("exam_subject_input")
                    )

                    OutlinedTextField(
                        value = topic,
                        onValueChange = aiViewModel::setAnswerTopic,
                        label = { Text("Exam Question or Topic") },
                        placeholder = { Text("e.g., Explain Banker's Algorithm with an example") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("exam_topic_input")
                    )

                    Text(
                        text = "Mark Weightage",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MarkWeightage.entries.forEach { option ->
                            FilterChip(
                                selected = weightage == option,
                                onClick = { aiViewModel.setMarkWeightage(option) },
                                label = { Text(option.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ClavioCoralSpark,
                                    selectedLabelColor = Color.White
                                ),
                                modifier = Modifier.testTag("weightage_${option.shortLabel}")
                            )
                        }
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "${weightage.label} Blueprint: ${weightage.rubricSummary}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(10.dp)
                        )
                    }

                    Button(
                        onClick = { aiViewModel.generateExamAnswer() },
                        enabled = uiState !is AiTextUiState.Loading && uiState !is AiTextUiState.Streaming,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ClavioCoralSpark,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("generate_exam_answer_button")
                    ) {
                        if (uiState is AiTextUiState.Loading || uiState is AiTextUiState.Streaming) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text("Crafting ${weightage.label} Answer...")
                        } else {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Generate ${weightage.label} Answer", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Answer Output Area
        when (val state = uiState) {
            AiTextUiState.Idle -> {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, clavioColors.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = ClavioCoralSpark,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = "Exam-Ready Answers in Seconds",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Pick 2M for definitions, 5M for structured bullets, 10M for derivations + diagrams, or 16M for full university essays.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            AiTextUiState.Loading -> {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, clavioColors.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(24.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            CircularProgressIndicator(
                                color = ClavioCoralSpark,
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.5.dp
                            )
                            Text(
                                text = "Structuring headings, equations, and exam scoring points...",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }

            is AiTextUiState.Error -> {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            OutlinedButton(onClick = { aiViewModel.generateExamAnswer() }) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Retry")
                            }
                        }
                    }
                }
            }

            is AiTextUiState.Streaming, is AiTextUiState.Success -> {
                val answerText = when (state) {
                    is AiTextUiState.Streaming -> state.text
                    is AiTextUiState.Success -> state.text
                    else -> ""
                }
                val isDone = state is AiTextUiState.Success

                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, ClavioCoralSpark.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = ClavioMidnightNavy,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = "${weightage.label} • ${subject.ifBlank { "Study Answer" }}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = ClavioCoralSpark,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                                if (!isDone) {
                                    Text(
                                        text = "Streaming...",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }

                            FormattedAcademicText(markdown = answerText)

                            if (isDone) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            clipboard.setPrimaryClip(ClipData.newPlainText("Clavio Answer", answerText))
                                            onShowMessage("Answer copied to clipboard")
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("copy_answer_button")
                                    ) {
                                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Copy")
                                    }

                                    Button(
                                        onClick = {
                                            onSaveAnswerToNotes(
                                                "${topic.take(120)} (${weightage.shortLabel})",
                                                subject.ifBlank { "General" },
                                                currentSemester,
                                                answerText
                                            )
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = ClavioMidnightNavy,
                                            contentColor = Color.White
                                        ),
                                        modifier = Modifier
                                            .weight(1.2f)
                                            .testTag("save_answer_to_vault_button")
                                    ) {
                                        Icon(Icons.Filled.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Save Note")
                                    }

                                    OutlinedButton(
                                        onClick = { aiViewModel.generateExamAnswer() },
                                        modifier = Modifier.testTag("regenerate_answer_button")
                                    ) {
                                        Icon(Icons.Filled.Refresh, contentDescription = "Regenerate", modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun PracticeQuizAndAnalyticsContent(
    aiViewModel: AiStudioViewModel,
    dashboard: ClavioDashboardSummary,
    onRecordQuizResult: (subject: String, topic: String, difficulty: QuizDifficulty, correct: Int, total: Int, weakTopics: List<String>) -> Unit
) {
    val subject by aiViewModel.quizSubject.collectAsStateWithLifecycle()
    val topic by aiViewModel.quizTopic.collectAsStateWithLifecycle()
    val questionCount by aiViewModel.quizQuestionCount.collectAsStateWithLifecycle()
    val difficulty by aiViewModel.quizDifficulty.collectAsStateWithLifecycle()
    val selectedNote by aiViewModel.selectedNoteForQuiz.collectAsStateWithLifecycle()
    val quizState by aiViewModel.quizState.collectAsStateWithLifecycle()
    val clavioColors = LocalClavioColors.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        when (val state = quizState) {
            QuizPlayerUiState.Setup, is QuizPlayerUiState.Error -> {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, clavioColors.cardBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "AI Practice Quiz Generator",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )

                            if (dashboard.notes.isNotEmpty()) {
                                Text(
                                    text = "Or pick a saved Note from Vault:",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    dashboard.notes.take(8).forEach { note ->
                                        FilterChip(
                                            selected = selectedNote?.id == note.id,
                                            onClick = {
                                                if (selectedNote?.id == note.id) aiViewModel.pickNoteForQuiz(null)
                                                else aiViewModel.pickNoteForQuiz(note)
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Filled.MenuBook,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            },
                                            label = {
                                                Text(
                                                    text = note.title,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = subject,
                                onValueChange = aiViewModel::setQuizSubject,
                                label = { Text("Subject") },
                                placeholder = { Text("e.g., Computer Networks") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("quiz_subject_input")
                            )

                            OutlinedTextField(
                                value = topic,
                                onValueChange = aiViewModel::setQuizTopic,
                                label = { Text("Topic / Syllabus Unit") },
                                placeholder = { Text("e.g., TCP Congestion Control & Sliding Window") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("quiz_topic_input")
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Questions:",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                listOf(5, 10).forEach { count ->
                                    FilterChip(
                                        selected = questionCount == count,
                                        onClick = { aiViewModel.setQuizQuestionCount(count) },
                                        label = { Text("$count MCQs") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = ClavioCoralSpark,
                                            selectedLabelColor = Color.White
                                        )
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                QuizDifficulty.entries.forEach { diff ->
                                    FilterChip(
                                        selected = difficulty == diff,
                                        onClick = { aiViewModel.setQuizDifficulty(diff) },
                                        label = { Text(diff.label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = ClavioMidnightNavy,
                                            selectedLabelColor = Color.White
                                        )
                                    )
                                }
                            }

                            if (state is QuizPlayerUiState.Error) {
                                Text(
                                    text = state.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }

                            Button(
                                onClick = { aiViewModel.startPracticeQuiz() },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ClavioCoralSpark,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("start_quiz_button")
                            ) {
                                Icon(Icons.Filled.Quiz, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Generate $questionCount-Question Quiz", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Progress Analytics & Weak Topics Radar
                item {
                    QuizAnalyticsCard(
                        dashboard = dashboard,
                        onPracticeWeakTopic = { weakTopic, subj ->
                            aiViewModel.pickNoteForQuiz(null)
                            aiViewModel.setQuizSubject(subj)
                            aiViewModel.setQuizTopic(weakTopic)
                        }
                    )
                }
            }

            QuizPlayerUiState.Loading -> {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(color = ClavioCoralSpark)
                            Text(
                                text = "Generating ${difficulty.label} MCQs with step-by-step explanations...",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }

            is QuizPlayerUiState.Active -> {
                val question = state.questions[state.currentIndex]
                val answered = state.selectedOptionIndex != null

                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.dp, clavioColors.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Question ${state.currentIndex + 1} of ${state.questions.size}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = ClavioCoralSpark,
                                    fontWeight = FontWeight.Bold
                                )
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = question.conceptTag,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            LinearProgressIndicator(
                                progress = { (state.currentIndex + 1).toFloat() / state.questions.size },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(999.dp)),
                                color = ClavioCoralSpark,
                                strokeCap = StrokeCap.Round
                            )

                            Text(
                                text = question.question,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )

                            question.options.forEachIndexed { idx, optionText ->
                                val isSelected = state.selectedOptionIndex == idx
                                val isCorrectOption = idx == question.correctIndex
                                val bgColor = when {
                                    !answered -> MaterialTheme.colorScheme.surfaceContainerLow
                                    isCorrectOption -> clavioColors.successContainer
                                    isSelected && !isCorrectOption -> MaterialTheme.colorScheme.errorContainer
                                    else -> MaterialTheme.colorScheme.surfaceContainerLow
                                }
                                val borderColor = when {
                                    !answered -> clavioColors.cardBorder
                                    isCorrectOption -> clavioColors.success
                                    isSelected -> MaterialTheme.colorScheme.error
                                    else -> clavioColors.cardBorder
                                }

                                Surface(
                                    color = bgColor,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.2.dp, borderColor),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = !answered) {
                                            aiViewModel.selectQuizOption(idx)
                                        }
                                        .testTag("quiz_option_$idx")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = "${'A' + idx}.",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = optionText,
                                            style = MaterialTheme.typography.bodyMedium,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (answered && isCorrectOption) {
                                            Icon(
                                                imageVector = Icons.Filled.CheckCircle,
                                                contentDescription = "Correct",
                                                tint = clavioColors.success,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        } else if (answered && isSelected) {
                                            Icon(
                                                imageVector = Icons.Filled.Close,
                                                contentDescription = "Incorrect",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            if (answered) {
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "Step-by-Step Explanation",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = question.explanation,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }

                                Button(
                                    onClick = {
                                        aiViewModel.advanceQuizQuestion(onRecordQuizResult)
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ClavioCoralSpark,
                                        contentColor = Color.White
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("quiz_next_button")
                                ) {
                                    Text(
                                        text = if (state.currentIndex == state.questions.lastIndex) "Finish & Save Analytics" else "Next Question",
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            is QuizPlayerUiState.Completed -> {
                val pct = if (state.totalCount > 0) (state.correctCount * 100) / state.totalCount else 0
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = ClavioMidnightNavy),
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, ClavioCoralSpark.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "QUIZ COMPLETE",
                                style = MaterialTheme.typography.labelMedium,
                                color = ClavioCoralSpark
                            )
                            Text(
                                text = "${state.correctCount} / ${state.totalCount} ($pct%)",
                                style = MaterialTheme.typography.displaySmall,
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "${state.subject} • ${state.topic}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFFB4C3DA)
                            )

                            if (state.weakTopics.isNotEmpty()) {
                                Surface(
                                    color = Color(0xFF172B49),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "Weak Topics Added to Radar:",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = ClavioCoralSpark
                                        )
                                        state.weakTopics.forEach { weak ->
                                            Text(
                                                text = "• $weak",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Color.White
                                            )
                                        }
                                    }
                                }
                            } else {
                                Text(
                                    text = "Perfect mastery! No weak concepts flagged.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = clavioColors.success
                                )
                            }

                            Button(
                                onClick = { aiViewModel.resetQuizToSetup() },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ClavioCoralSpark,
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Text("Back to Quiz & Analytics", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun QuizAnalyticsCard(
    dashboard: ClavioDashboardSummary,
    onPracticeWeakTopic: (weakTopic: String, subject: String) -> Unit
) {
    val clavioColors = LocalClavioColors.current
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, clavioColors.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.TrendingUp,
                    contentDescription = null,
                    tint = ClavioCoralSpark,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Progress Analytics & Weak Topics",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            if (dashboard.subjectAccuracyMap.isEmpty()) {
                Text(
                    text = "Complete your first practice quiz above to unlock subject accuracy bars and automatic weak-topic tracking.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                dashboard.subjectAccuracyMap.forEach { (subj, accuracy) ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = subj,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "$accuracy%",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (accuracy >= 75) clavioColors.success else ClavioCoralSpark
                            )
                        }
                        LinearProgressIndicator(
                            progress = { accuracy / 100f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(999.dp)),
                            color = if (accuracy >= 75) clavioColors.success else ClavioCoralSpark,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            strokeCap = StrokeCap.Round
                        )
                    }
                }
            }

            if (dashboard.weakTopicsToRevise.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WarningAmber,
                            contentDescription = null,
                            tint = clavioColors.gold,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Weak Topics to Revise (Tap to Quiz)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    dashboard.weakTopicsToRevise.forEach { (weakTopic, subj) ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, clavioColors.cardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPracticeWeakTopic(weakTopic, subj) }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = weakTopic,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = subj,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "Quiz →",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ClavioCoralSpark,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
