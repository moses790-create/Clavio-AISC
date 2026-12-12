package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.data.ALL_SEMESTERS
import com.example.data.ExamPlan
import com.example.data.RevisionTask
import com.example.data.TARGET_GRADES
import com.example.ui.components.ClavioTopAppBar
import com.example.ui.theme.ClavioCoralSpark
import com.example.ui.theme.ClavioMidnightNavy
import com.example.ui.theme.LocalClavioColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

@Composable
fun PlannerScreen(
    exams: List<ExamPlan>,
    tasks: List<RevisionTask>,
    defaultSemester: String,
    onAddExam: (subject: String, examDateMillis: Long, targetGrade: String, semester: String, unitNames: List<String>, onDone: () -> Unit) -> Unit,
    onToggleUnit: (examId: String, unitIndex: Int, done: Boolean) -> Unit,
    onDeleteExam: (examId: String) -> Unit,
    onAddTask: (title: String, subject: String) -> Unit,
    onToggleTask: (taskId: String, completed: Boolean) -> Unit,
    onDeleteTask: (taskId: String) -> Unit
) {
    var showAddExamSheet by remember { mutableStateOf(false) }
    var newTaskTitle by remember { mutableStateOf("") }
    var newTaskSubject by remember { mutableStateOf("") }
    val clavioColors = LocalClavioColors.current

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            ClavioTopAppBar(subtitle = "Exam Planner & Syllabus")

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Section 1: Daily Revision Checklist
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, clavioColors.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.TaskAlt,
                                    contentDescription = null,
                                    tint = ClavioCoralSpark,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Daily Revision Checklist",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = newTaskTitle,
                                    onValueChange = { newTaskTitle = it },
                                    placeholder = { Text("Add today's study target...") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("revision_task_input")
                                )
                                Button(
                                    onClick = {
                                        if (newTaskTitle.isNotBlank()) {
                                            onAddTask(newTaskTitle.trim(), newTaskSubject.trim())
                                            newTaskTitle = ""
                                            newTaskSubject = ""
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ClavioCoralSpark,
                                        contentColor = Color.White
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                                    modifier = Modifier.testTag("add_revision_task_button")
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = "Add revision task")
                                }
                            }

                            if (tasks.isEmpty()) {
                                Text(
                                    text = "No study targets added yet. Completing tasks fills your Daily Study Goal Ring on Home.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                tasks.forEach { task ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = task.completed,
                                            onCheckedChange = { checked -> onToggleTask(task.id, checked) },
                                            colors = CheckboxDefaults.colors(checkedColor = ClavioCoralSpark)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = task.title,
                                                style = MaterialTheme.typography.bodyMedium,
                                                textDecoration = if (task.completed) TextDecoration.LineThrough else TextDecoration.None,
                                                color = if (task.completed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                                            )
                                            if (task.subject.isNotBlank()) {
                                                Text(
                                                    text = task.subject,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                        IconButton(onClick = { onDeleteTask(task.id) }) {
                                            Icon(
                                                imageVector = Icons.Filled.DeleteOutline,
                                                contentDescription = "Remove task",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Section 2: Exam Schedule & 5-Unit Syllabus Tracker
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Exam Schedule & Syllabus Units",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${exams.size} scheduled",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (exams.isEmpty()) {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(1.dp, clavioColors.cardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CalendarMonth,
                                    contentDescription = null,
                                    tint = ClavioCoralSpark,
                                    modifier = Modifier.size(34.dp)
                                )
                                Text(
                                    text = "No Exams Scheduled Yet",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Tap + to add your upcoming university exams with target grades and Units 1–5 tracking.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(exams, key = { it.id }) { exam ->
                        ExamSyllabusCard(
                            exam = exam,
                            onToggleUnit = { unitIdx, done -> onToggleUnit(exam.id, unitIdx, done) },
                            onDelete = { onDeleteExam(exam.id) }
                        )
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showAddExamSheet = true },
            containerColor = ClavioCoralSpark,
            contentColor = Color.White,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .testTag("add_exam_fab")
        ) {
            Icon(Icons.Filled.Add, contentDescription = "Add exam plan")
        }
    }

    if (showAddExamSheet) {
        AddExamBottomSheet(
            defaultSemester = defaultSemester,
            onSave = { subject, dateMillis, targetGrade, semester, unitNames ->
                onAddExam(subject, dateMillis, targetGrade, semester, unitNames) {
                    showAddExamSheet = false
                }
            },
            onDismiss = { showAddExamSheet = false }
        )
    }
}

@Composable
private fun ExamSyllabusCard(
    exam: ExamPlan,
    onToggleUnit: (Int, Boolean) -> Unit,
    onDelete: () -> Unit
) {
    val clavioColors = LocalClavioColors.current
    val dateLabel = remember(exam.examDateMillis) {
        SimpleDateFormat("EEE, dd MMM yyyy", Locale.getDefault()).format(Date(exam.examDateMillis))
    }
    val daysLeft = max(
        0L,
        (exam.examDateMillis - System.currentTimeMillis() + 86_399_999L) / 86_400_000L
    )
    val unitStates = listOf(
        exam.unit1Done, exam.unit2Done, exam.unit3Done, exam.unit4Done, exam.unit5Done
    )

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, clavioColors.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("exam_card_${exam.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            color = ClavioMidnightNavy,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "Target ${exam.targetGrade}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ClavioCoralSpark,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Text(
                            text = "${exam.semester} • $daysLeft days left",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = exam.subject,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = dateLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Delete exam",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Syllabus Progress",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${(exam.progressFraction * 100).toInt()}% (${exam.completedUnitsCount}/5)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = ClavioCoralSpark
                )
            }

            LinearProgressIndicator(
                progress = { exam.progressFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = ClavioCoralSpark,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                strokeCap = StrokeCap.Round
            )

            Column {
                for (i in 0 until 5) {
                    val label = exam.unitNames.getOrNull(i).orEmpty().ifBlank { "Unit ${i + 1}" }
                    val isChecked = unitStates[i]
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = isChecked,
                            onCheckedChange = { checked -> onToggleUnit(i + 1, checked) },
                            colors = CheckboxDefaults.colors(checkedColor = clavioColors.success)
                        )
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyMedium,
                            textDecoration = if (isChecked) TextDecoration.LineThrough else TextDecoration.None,
                            color = if (isChecked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        if (isChecked) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "Completed",
                                tint = clavioColors.success,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddExamBottomSheet(
    defaultSemester: String,
    onSave: (subject: String, dateMillis: Long, targetGrade: String, semester: String, unitNames: List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var subject by remember { mutableStateOf("") }
    var targetGrade by remember { mutableStateOf("A+") }
    var semester by remember { mutableStateOf(defaultSemester) }
    var selectedDateMillis by remember {
        mutableLongStateOf(System.currentTimeMillis() + 14L * 86_400_000L)
    }
    var showDatePicker by remember { mutableStateOf(false) }

    var unit1 by remember { mutableStateOf("Unit 1: Foundations") }
    var unit2 by remember { mutableStateOf("Unit 2: Core Principles") }
    var unit3 by remember { mutableStateOf("Unit 3: Analysis & Design") }
    var unit4 by remember { mutableStateOf("Unit 4: Algorithms & Systems") }
    var unit5 by remember { mutableStateOf("Unit 5: Applications") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val formattedDate = remember(selectedDateMillis) {
        SimpleDateFormat("EEE, dd MMM yyyy", Locale.getDefault()).format(Date(selectedDateMillis))
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Schedule University Exam",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )

            OutlinedTextField(
                value = subject,
                onValueChange = { subject = it; errorMsg = null },
                label = { Text("Subject Name") },
                placeholder = { Text("e.g., Data Structures & Algorithms") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("add_exam_subject_input")
            )

            OutlinedButton(
                onClick = { showDatePicker = true },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pick_exam_date_button")
            ) {
                Icon(Icons.Filled.Event, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Exam Date: $formattedDate")
            }

            Text("Target Grade", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TARGET_GRADES.forEach { grade ->
                    FilterChip(
                        selected = targetGrade == grade,
                        onClick = { targetGrade = grade },
                        label = { Text(grade) }
                    )
                }
            }

            Text("Semester", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ALL_SEMESTERS.forEach { sem ->
                    FilterChip(
                        selected = semester == sem,
                        onClick = { semester = sem },
                        label = { Text(sem) }
                    )
                }
            }

            Text("Syllabus Units (1 to 5)", style = MaterialTheme.typography.labelLarge)
            OutlinedTextField(value = unit1, onValueChange = { unit1 = it }, label = { Text("Unit 1") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = unit2, onValueChange = { unit2 = it }, label = { Text("Unit 2") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = unit3, onValueChange = { unit3 = it }, label = { Text("Unit 3") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = unit4, onValueChange = { unit4 = it }, label = { Text("Unit 4") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = unit5, onValueChange = { unit5 = it }, label = { Text("Unit 5") }, singleLine = true, modifier = Modifier.fillMaxWidth())

            errorMsg?.let {
                Text(text = it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            Button(
                onClick = {
                    if (subject.isBlank()) {
                        errorMsg = "Please enter the exam subject name."
                    } else {
                        onSave(
                            subject,
                            selectedDateMillis,
                            targetGrade,
                            semester,
                            listOf(unit1, unit2, unit3, unit4, unit5)
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = ClavioCoralSpark,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_exam_plan_button")
            ) {
                Text("Save Exam Plan", fontWeight = FontWeight.Bold)
            }

            Spacer(Modifier.height(20.dp))
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = selectedDateMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { selectedDateMillis = it }
                        showDatePicker = false
                    }
                ) { Text("Confirm") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}
