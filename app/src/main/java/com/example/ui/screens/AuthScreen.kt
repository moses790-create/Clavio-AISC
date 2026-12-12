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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.supabase.EmailSignUpOutcome
import com.example.ui.theme.ClavioCoralSpark
import com.example.ui.theme.ClavioDeepNavy
import com.example.ui.theme.ClavioMidnightNavy
import com.example.ui.theme.ClavioNavyElevated
import kotlinx.coroutines.launch

@Composable
fun AuthScreen(
    isSupabaseConfigured: Boolean,
    onSkipOffline: () -> Unit,
    onContinueAsGuest: suspend () -> String?,
    onEmailSignIn: suspend (email: String, password: String) -> Result<Unit>,
    onEmailSignUp: suspend (email: String, password: String) -> Result<EmailSignUpOutcome>,
    onPasswordReset: suspend (email: String) -> Result<Unit>
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var isSignUpMode by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    var isGuestLoading by remember { mutableStateOf(false) }
    var isEmailLoading by remember { mutableStateOf(false) }

    var showResetDialog by remember { mutableStateOf(false) }
    var resetEmail by remember { mutableStateOf("") }
    var isResetLoading by remember { mutableStateOf(false) }

    val darkFieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = Color.White,
        unfocusedTextColor = Color.White,
        focusedBorderColor = ClavioCoralSpark,
        unfocusedBorderColor = Color(0xFF39557D),
        focusedLabelColor = ClavioCoralSpark,
        unfocusedLabelColor = Color(0xFFA6B8D1),
        cursorColor = ClavioCoralSpark,
        focusedLeadingIconColor = ClavioCoralSpark,
        unfocusedLeadingIconColor = Color(0xFF8EA3C0)
    )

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
                    .padding(horizontal = 24.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // Top Bar with Instant "Skip" Action (48dp minimum touch target)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onSkipOffline,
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
                            contentDescription = "Skip login and enter local offline mode",
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                // Hero Logo + Title
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        color = ClavioMidnightNavy,
                        shape = RoundedCornerShape(26.dp),
                        border = BorderStroke(1.5.dp, ClavioCoralSpark.copy(alpha = 0.45f)),
                        shadowElevation = 10.dp
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.clavio_logo),
                            contentDescription = "Clavio academic study companion logo",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .width(210.dp)
                                .height(92.dp)
                                .padding(horizontal = 20.dp, vertical = 12.dp)
                        )
                    }

                    Text(
                        text = "Your AI Academic Study Companion",
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = "2M–16M university answers, PDF & semester notes vault, 5-unit syllabus planner, and AI practice quizzes — powered by Supabase & Gemini.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFB5C4DA),
                        textAlign = TextAlign.Center
                    )
                }

                // 1. Instant Guest Entry CTA (Supabase Anonymous Auth + Automatic Local Fallback)
                Button(
                    onClick = {
                        if (isGuestLoading) return@Button
                        isGuestLoading = true
                        scope.launch {
                            val notice = onContinueAsGuest()
                            isGuestLoading = false
                            if (!notice.isNullOrBlank()) {
                                snackbarHostState.showSnackbar(notice)
                            }
                        }
                    },
                    enabled = !isGuestLoading,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ClavioCoralSpark,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("continue_as_guest_button")
                ) {
                    if (isGuestLoading) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("Starting Guest Workspace...", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(
                            imageVector = Icons.Filled.PersonOutline,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Continue as Guest (Instant Entry)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Divider
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HorizontalDivider(modifier = Modifier.weight(1f), color = Color(0xFF28436B))
                    Text(
                        text = "OR SYNC WITH SUPABASE",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF8EA3C0)
                    )
                    HorizontalDivider(modifier = Modifier.weight(1f), color = Color(0xFF28436B))
                }

                // Non-blocking status pill when Supabase keys aren't configured yet
                if (!isSupabaseConfigured) {
                    Surface(
                        color = ClavioNavyElevated.copy(alpha = 0.75f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, ClavioCoralSpark.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CloudOff,
                                contentDescription = null,
                                tint = ClavioCoralSpark,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Supabase keys not set yet — tap Continue as Guest or Skip to study offline right now, then enter your Supabase URL & Anon Key anytime in Profile Settings.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFD6E2F2)
                            )
                        }
                    }
                }

                // 2. Email & Password Card (Sign In / Sign Up Toggle + Forgot Password)
                Surface(
                    color = ClavioNavyElevated.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, Color(0xFF28436B)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            SegmentedButton(
                                selected = !isSignUpMode,
                                onClick = { isSignUpMode = false },
                                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                                colors = SegmentedButtonDefaults.colors(
                                    activeContainerColor = ClavioCoralSpark,
                                    activeContentColor = Color.White,
                                    inactiveContainerColor = ClavioMidnightNavy,
                                    inactiveContentColor = Color(0xFFB5C4DA)
                                ),
                                modifier = Modifier.testTag("auth_tab_sign_in")
                            ) {
                                Text("Sign In", fontWeight = FontWeight.SemiBold)
                            }
                            SegmentedButton(
                                selected = isSignUpMode,
                                onClick = { isSignUpMode = true },
                                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                                colors = SegmentedButtonDefaults.colors(
                                    activeContainerColor = ClavioCoralSpark,
                                    activeContentColor = Color.White,
                                    inactiveContainerColor = ClavioMidnightNavy,
                                    inactiveContentColor = Color(0xFFB5C4DA)
                                ),
                                modifier = Modifier.testTag("auth_tab_sign_up")
                            ) {
                                Text("Sign Up", fontWeight = FontWeight.SemiBold)
                            }
                        }

                        OutlinedTextField(
                            value = email,
                            onValueChange = { email = it },
                            label = { Text("Email Address") },
                            leadingIcon = { Icon(Icons.Filled.Email, contentDescription = null) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            colors = darkFieldColors,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("email_input")
                        )

                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("Password (min 6 chars)") },
                            leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                            trailingIcon = {
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(
                                        imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                        contentDescription = if (showPassword) "Hide password" else "Show password",
                                        tint = Color(0xFFA6B8D1)
                                    )
                                }
                            },
                            singleLine = true,
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            colors = darkFieldColors,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("password_input")
                        )

                        if (!isSignUpMode) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(
                                    onClick = {
                                        resetEmail = email
                                        showResetDialog = true
                                    },
                                    colors = ButtonDefaults.textButtonColors(contentColor = ClavioCoralSpark),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("forgot_password_button")
                                ) {
                                    Text("Forgot Password?", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }

                        Button(
                            onClick = {
                                if (isEmailLoading) return@Button
                                isEmailLoading = true
                                scope.launch {
                                    if (isSignUpMode) {
                                        onEmailSignUp(email, password)
                                            .onSuccess { outcome ->
                                                if (outcome is EmailSignUpOutcome.ConfirmationRequired) {
                                                    snackbarHostState.showSnackbar(
                                                        "Account created! Verify ${outcome.email} in your inbox, then Sign In."
                                                    )
                                                    isSignUpMode = false
                                                }
                                            }
                                            .onFailure { err ->
                                                snackbarHostState.showSnackbar(err.localizedMessage ?: "Sign-up failed.")
                                            }
                                    } else {
                                        onEmailSignIn(email, password)
                                            .onFailure { err ->
                                                snackbarHostState.showSnackbar(err.localizedMessage ?: "Sign-in failed.")
                                            }
                                    }
                                    isEmailLoading = false
                                }
                            },
                            enabled = !isEmailLoading,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = ClavioMidnightNavy
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("email_auth_submit_button")
                        ) {
                            if (isEmailLoading) {
                                CircularProgressIndicator(
                                    color = ClavioCoralSpark,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = if (isSignUpMode) "Creating Account..." else "Signing In...",
                                    fontWeight = FontWeight.Bold
                                )
                            } else {
                                Text(
                                    text = if (isSignUpMode) "Create Supabase Account" else "Sign In with Email",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                Text(
                    text = "100% free — link your email inside Profile Settings anytime for reinstall-safe Postgres cloud sync.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF8EA3C0),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { if (!isResetLoading) showResetDialog = false },
            title = { Text("Reset Password", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Enter your registered email address and Supabase will send a password reset link.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = resetEmail,
                        onValueChange = { resetEmail = it },
                        label = { Text("Email Address") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (isResetLoading) return@Button
                        isResetLoading = true
                        scope.launch {
                            onPasswordReset(resetEmail)
                                .onSuccess {
                                    showResetDialog = false
                                    snackbarHostState.showSnackbar("Password reset link sent to ${resetEmail.trim()}")
                                }
                                .onFailure { err ->
                                    snackbarHostState.showSnackbar(err.localizedMessage ?: "Failed to send reset link.")
                                }
                            isResetLoading = false
                        }
                    },
                    enabled = !isResetLoading,
                    colors = ButtonDefaults.buttonColors(containerColor = ClavioCoralSpark, contentColor = Color.White)
                ) {
                    Text(if (isResetLoading) "Sending..." else "Send Reset Link")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showResetDialog = false },
                    enabled = !isResetLoading
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}
