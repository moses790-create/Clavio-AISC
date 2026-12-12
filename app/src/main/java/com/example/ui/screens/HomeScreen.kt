package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.painterResource
import com.example.R
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ExamPlan
import com.example.ui.components.ClavioTopAppBar
import com.example.ui.components.DailyGoalRing
import com.example.ui.theme.ClavioCoralSpark
import com.example.ui.theme.ClavioMidnightNavy
import com.example.ui.theme.LocalClavioColors
import com.example.viewmodel.ClavioDashboardSummary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

@Composable
fun HomeScreen(
    dashboard: ClavioDashboardSummary,
    isGuestMode: Boolean,
    isSigningIn: Boolean,
    onSignInWithGoogle: () -> Unit,
    onOpenAiWriter: () -> Unit,
    onOpenPdfImport: () -> Unit,
    onOpenPracticeQuiz: () -> Unit,
    onOpenSyllabusTracker: () -> Unit
) {
    val clavioColors = LocalClavioColors.current

    Column(modifier = Modifier.fillMaxSize()) {
        ClavioTopAppBar(
            trailingContent = {
                // Study Streak Pill
                Surface(
                    color = clavioColors.goldContainer,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, clavioColors.gold.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LocalFireDepartment,
                            contentDescription = "Study streak",
                            tint = ClavioCoralSpark,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "${dashboard.profile.streakDays}d Streak",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Dynamic Greeting + Semester Badge
            item {
                val firstName = dashboard.profile.studentName.trim().split(" ").firstOrNull().orEmpty()
                    .ifBlank { "Scholar" }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.School,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = dashboard.profile.semester,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        if (dashboard.profile.department.isNotBlank()) {
                            Text(
                                text = dashboard.profile.department,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Text(
                        text = "Welcome back, $firstName",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            // 1b. Guest Mode Banner (only shown when studying locally without Google Sign-In)
            if (isGuestMode) {
                item {
                    GuestModeSyncBanner(
                        isSigningIn = isSigningIn,
                        onSignInWithGoogle = onSignInWithGoogle
                    )
                }
            }

            // 2. Next Exam Countdown Hero Card (Logo Navy + Coral Spark)
            item {
                NextExamCountdownCard(
                    exam = dashboard.nextUpcomingExam,
                    onClick = onOpenSyllabusTracker
                )
            }

            // 3. Daily Study Goal Ring + Snapshot Metrics
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, clavioColors.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        DailyGoalRing(
                            progress = dashboard.dailyGoalFraction,
                            completedCount = dashboard.dailyProgressCompleted,
                            goalCount = dashboard.profile.dailyGoalTarget,
                            size = 92.dp
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Daily Study Goal",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${dashboard.completedTasksCount} revision tasks & ${dashboard.quizResults.size} quizzes logged. Stay consistent to extend your streak!",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                MiniStatChip(label = "${dashboard.notes.size} Notes")
                                MiniStatChip(label = "${dashboard.exams.size} Exams")
                            }
                        }
                    }
                }
            }

            // 4. Quick Action Grid (2x2)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Quick Study Launch",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        QuickActionCard(
                            title = "Exam Answer Writer",
                            subtitle = "2M–16M AI essays",
                            icon = Icons.Filled.AutoAwesome,
                            accent = ClavioCoralSpark,
                            onClick = onOpenAiWriter,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_action_exam_writer")
                        )
                        QuickActionCard(
                            title = "Upload / Scan PDF",
                            subtitle = "Save to Notes Vault",
                            icon = Icons.Filled.UploadFile,
                            accent = Color(0xFF2B6CB0),
                            onClick = onOpenPdfImport,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_action_upload_pdf")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        QuickActionCard(
                            title = "Take 5-Min Quiz",
                            subtitle = "AI MCQs & radar",
                            icon = Icons.Filled.Quiz,
                            accent = clavioColors.success,
                            onClick = onOpenPracticeQuiz,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_action_take_quiz")
                        )
                        QuickActionCard(
                            title = "Syllabus Tracker",
                            subtitle = "Units 1–5 & tasks",
                            icon = Icons.Filled.CalendarMonth,
                            accent = clavioColors.gold,
                            onClick = onOpenSyllabusTracker,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_action_syllabus_tracker")
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun NextExamCountdownCard(
    exam: ExamPlan?,
    onClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = ClavioMidnightNavy),
        border = BorderStroke(1.dp, ClavioCoralSpark.copy(alpha = 0.32f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("next_exam_countdown_card")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(ClavioMidnightNavy, Color(0xFF152A47))
                    )
                )
                .padding(20.dp)
        ) {
            if (exam == null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "NEXT EXAM COUNTDOWN",
                            style = MaterialTheme.typography.labelSmall,
                            color = ClavioCoralSpark
                        )
                        Text(
                            text = "Schedule your first exam",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Add subjects & 5 syllabus units in Planner to track live readiness.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFB0C0D7)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Surface(
                        color = ClavioCoralSpark,
                        shape = CircleShape
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "Open Planner",
                            tint = Color.White,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            } else {
                val daysLeft = max(
                    0L,
                    (exam.examDateMillis - System.currentTimeMillis() + 86_399_999L) / 86_400_000L
                )
                val dateLabel = remember(exam.examDateMillis) {
                    SimpleDateFormat("EEE, dd MMM", Locale.getDefault()).format(Date(exam.examDateMillis))
                }
                val percent = (exam.progressFraction * 100).toInt()

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "NEXT EXAM • $dateLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = ClavioCoralSpark
                            )
                            Text(
                                text = exam.subject,
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${exam.semester} • Target Grade ${exam.targetGrade}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFA8B9D1)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Surface(
                            color = ClavioCoralSpark,
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "$daysLeft",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = if (daysLeft == 1L) "DAY" else "DAYS",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.9f)
                                )
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Syllabus Readiness (${exam.completedUnitsCount}/5 units)",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFD2DDF0)
                            )
                            Text(
                                text = "$percent%",
                                style = MaterialTheme.typography.labelMedium,
                                color = ClavioCoralSpark,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        LinearProgressIndicator(
                            progress = { exam.progressFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(999.dp)),
                            color = ClavioCoralSpark,
                            trackColor = Color(0xFF233A5C),
                            strokeCap = StrokeCap.Round
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickActionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clavioColors = LocalClavioColors.current
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, clavioColors.cardBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun MiniStatChip(label: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun GuestModeSyncBanner(
    isSigningIn: Boolean,
    onSignInWithGoogle: () -> Unit
) {
    val clavioColors = LocalClavioColors.current
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, ClavioCoralSpark.copy(alpha = 0.45f)),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(ClavioCoralSpark.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.CloudOff,
                    contentDescription = "Guest local mode",
                    tint = ClavioCoralSpark,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Guest Mode • Local Only",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Sign in with Google to back up & sync your notes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Button(
                onClick = onSignInWithGoogle,
                enabled = !isSigningIn,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = Color(0xFF1F1F1F)
                ),
                border = BorderStroke(1.dp, clavioColors.cardBorder),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("home_guest_sign_in_button")
            ) {
                if (isSigningIn) {
                    CircularProgressIndicator(
                        color = ClavioCoralSpark,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                } else {
                    Image(
                        painter = painterResource(id = R.drawable.ic_google_g),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Sign in",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
