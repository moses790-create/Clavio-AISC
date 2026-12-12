package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.firebase.attemptAutoSignIn
import com.example.firebase.onGoogleSignInClicked
import com.example.firebase.resetCredentialState
import com.example.ui.theme.ClavioCoralSpark
import com.example.ui.theme.ClavioDeepNavy
import com.example.ui.theme.ClavioMidnightNavy
import com.example.ui.theme.ClavioNavyElevated
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit,
    onContinueAsGuest: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    // Never disable interactive controls during silent background check!
    var isButtonLoading by remember { mutableStateOf(false) }
    var authErrorMessage by remember { mutableStateOf<String?>(null) }
    var autoSignInJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(Unit) {
        autoSignInJob = attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = {
                autoSignInJob = null
                onAuthSuccess()
            },
            onUnauthenticated = {
                autoSignInJob = null
            },
            scope = scope
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            autoSignInJob?.cancel()
            autoSignInJob = null
        }
    }

    fun enterGuestWorkspace() {
        autoSignInJob?.cancel()
        autoSignInJob = null
        isButtonLoading = false
        onContinueAsGuest()
    }

    fun launchInteractiveGoogleSignIn() {
        // Cancel any background One-Tap check first so two CredentialManager requests never collide
        autoSignInJob?.cancel()
        autoSignInJob = null
        authErrorMessage = null
        isButtonLoading = true

        onGoogleSignInClicked(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = {
                isButtonLoading = false
                authErrorMessage = null
                onAuthSuccess()
            },
            onAuthError = { msg ->
                isButtonLoading = false
                authErrorMessage = msg
                scope.launch {
                    snackbarHostState.showSnackbar(msg)
                }
            },
            scope = scope,
            onAuthCancelled = {
                isButtonLoading = false
                scope.launch {
                    snackbarHostState.showSnackbar("Sign-in cancelled. Tap Continue with Google or Continue as Guest.")
                }
            }
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        containerColor = ClavioDeepNavy
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            ClavioMidnightNavy,
                            ClavioDeepNavy,
                            Color(0xFF0A1629)
                        )
                    )
                )
                .padding(innerPadding)
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top Bar with quick "Skip" button (48dp minimum touch target)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = { enterGuestWorkspace() },
                        colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFD6E2F2)),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("skip_sign_in_button")
                    ) {
                        Text(
                            text = "Skip",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "Skip sign-in and study as guest",
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                // Hero Logo + Tagline
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Surface(
                        color = ClavioMidnightNavy,
                        shape = RoundedCornerShape(28.dp),
                        border = BorderStroke(1.5.dp, ClavioCoralSpark.copy(alpha = 0.45f)),
                        shadowElevation = 12.dp
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.clavio_logo),
                            contentDescription = "Clavio academic study companion logo",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .width(224.dp)
                                .height(98.dp)
                                .padding(horizontal = 22.dp, vertical = 12.dp)
                        )
                    }

                    Text(
                        text = "Your AI Academic Study Companion",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = "Write 2M to 16M university answers, organize semester PDFs & notes, track syllabus units, and ace exams with AI practice quizzes.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFB5C4DA),
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(Modifier.height(20.dp))

                // Feature Pillars Card
                Surface(
                    color = ClavioNavyElevated.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, Color(0xFF28436B)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        AuthHighlightRow(
                            icon = Icons.Filled.AutoAwesome,
                            title = "University Exam Answer Formatter",
                            subtitle = "Structured 2, 5, 10 & 16-mark essays with equations & ASCII diagrams"
                        )
                        AuthHighlightRow(
                            icon = Icons.Filled.MenuBook,
                            title = "PDF & Semester Notes Vault",
                            subtitle = "1-tap AI summaries, 2-mark question extraction & flashcards"
                        )
                        AuthHighlightRow(
                            icon = Icons.Filled.Quiz,
                            title = "Practice Quizzes & Weak-Topic Radar",
                            subtitle = "Instant MCQ validation, explanations & subject accuracy insights"
                        )
                        AuthHighlightRow(
                            icon = Icons.Filled.CloudDone,
                            title = "Cloud Sync or Local Guest Mode",
                            subtitle = "Sign in with Google for auto-backup, or jump straight in locally"
                        )
                    }
                }

                Spacer(Modifier.height(20.dp))

                // Sign-In & Guest Action Area
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Inline Recovery Card when a sign-in error occurs
                    if (!authErrorMessage.isNullOrBlank()) {
                        Surface(
                            color = Color(0xFF3A1D24),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, ClavioCoralSpark.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ErrorOutline,
                                        contentDescription = "Sign-in error",
                                        tint = ClavioCoralSpark,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = authErrorMessage.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFFFFE4DE)
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        isButtonLoading = true
                                        resetCredentialState(credentialManager, scope) {
                                            isButtonLoading = false
                                            authErrorMessage = null
                                            scope.launch {
                                                snackbarHostState.showSnackbar("Sign-in session reset. Tap Continue with Google.")
                                            }
                                        }
                                    },
                                    enabled = !isButtonLoading,
                                    border = BorderStroke(1.dp, ClavioCoralSpark.copy(alpha = 0.7f)),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("reset_google_session_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Reset Sign-In State")
                                }
                            }
                        }
                    }

                    // Primary CTA: Official-style White Google Sign-In Button
                    Button(
                        onClick = { launchInteractiveGoogleSignIn() },
                        enabled = !isButtonLoading,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color(0xFF1F1F1F),
                            disabledContainerColor = Color.White.copy(alpha = 0.7f),
                            disabledContentColor = Color(0xFF475569)
                        ),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .testTag("google_sign_in_button")
                    ) {
                        if (isButtonLoading) {
                            CircularProgressIndicator(
                                color = ClavioCoralSpark,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = "Signing in with Google...",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        } else {
                            Image(
                                painter = painterResource(id = R.drawable.ic_google_g),
                                contentDescription = null,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = "Continue with Google",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Secondary CTA: Always-available Continue as Guest Button
                    OutlinedButton(
                        onClick = { enterGuestWorkspace() },
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.2.dp, Color(0xFF3E5B84)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = ClavioNavyElevated.copy(alpha = 0.55f),
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("continue_as_guest_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PersonOutline,
                            contentDescription = null,
                            tint = ClavioCoralSpark,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Continue as Guest",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Text(
                        text = "100% free — study locally as a guest or sign in with Google anytime to cloud-sync your notes and progress.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF8EA3C0),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AuthHighlightRow(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(ClavioCoralSpark.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = ClavioCoralSpark,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFA7B8D0)
            )
        }
    }
}
