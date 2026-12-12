package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.ALL_SEMESTERS
import com.example.data.StudentProfile
import com.example.data.local.BackendConfig
import com.example.ui.components.ClavioTopAppBar
import com.example.ui.theme.ClavioCoralSpark
import com.example.ui.theme.ClavioMidnightNavy
import com.example.ui.theme.LocalClavioColors
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.launch

@Composable
fun ProfileScreen(
    profile: StudentProfile,
    themeMode: ThemeMode,
    backendConfig: BackendConfig,
    isLocalOfflineMode: Boolean,
    isAnonymousCloudGuest: Boolean,
    accountEmail: String?,
    isSyncing: Boolean,
    onSyncNow: () -> Unit,
    onLinkAccount: suspend (email: String, password: String) -> Result<String>,
    onSaveBackendConfig: (supabaseUrl: String, supabaseAnonKey: String, geminiApiKey: String) -> Unit,
    onResetBackendConfig: () -> Unit,
    onExitOfflineToWelcome: () -> Unit,
    onSaveProfile: (name: String, college: String, department: String, semester: String, dailyGoal: Int) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onExportBackupJson: () -> String,
    onImportBackupJson: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clavioColors = LocalClavioColors.current

    // Profile editor state
    var name by remember { mutableStateOf(profile.studentName) }
    var college by remember { mutableStateOf(profile.college) }
    var department by remember { mutableStateOf(profile.department) }
    var semester by remember { mutableStateOf(profile.semester) }
    var dailyGoalText by remember { mutableStateOf(profile.dailyGoalTarget.toString()) }

    // Account linking state
    var linkEmail by remember { mutableStateOf("") }
    var linkPassword by remember { mutableStateOf("") }
    var showLinkPassword by remember { mutableStateOf(false) }
    var isLinkingAccount by remember { mutableStateOf(false) }

    // Editable Supabase & Gemini configuration state
    var supabaseUrlInput by remember { mutableStateOf(backendConfig.customSupabaseUrl) }
    var supabaseAnonKeyInput by remember { mutableStateOf(backendConfig.customSupabaseAnonKey) }
    var geminiApiKeyInput by remember { mutableStateOf(backendConfig.customGeminiApiKey) }
    var showSupabaseKey by remember { mutableStateOf(false) }
    var showGeminiKey by remember { mutableStateOf(false) }

    LaunchedEffect(profile) {
        name = profile.studentName
        college = profile.college
        department = profile.department
        semester = profile.semester
        dailyGoalText = profile.dailyGoalTarget.toString()
    }

    LaunchedEffect(backendConfig) {
        supabaseUrlInput = backendConfig.customSupabaseUrl
        supabaseAnonKeyInput = backendConfig.customSupabaseAnonKey
        geminiApiKeyInput = backendConfig.customGeminiApiKey
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            try {
                val jsonPayload = onExportBackupJson()
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(jsonPayload.toByteArray(Charsets.UTF_8))
                }
                onShowMessage("Clavio JSON backup exported successfully")
            } catch (e: Exception) {
                onShowMessage(e.localizedMessage ?: "Failed to write backup file")
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                val content = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                if (!content.isNullOrBlank()) {
                    onImportBackupJson(content)
                } else {
                    onShowMessage("Selected backup file is empty")
                }
            } catch (e: Exception) {
                onShowMessage(e.localizedMessage ?: "Failed to read backup file")
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ClavioTopAppBar(subtitle = "Profile & Supabase")

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Account & Supabase Cloud Sync Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = ClavioMidnightNavy),
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, ClavioCoralSpark.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = when {
                                    isLocalOfflineMode -> Icons.Filled.CloudOff
                                    isAnonymousCloudGuest -> Icons.Filled.Shield
                                    else -> Icons.Filled.CloudDone
                                },
                                contentDescription = "Sync status",
                                tint = ClavioCoralSpark,
                                modifier = Modifier.size(24.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = when {
                                        isLocalOfflineMode -> "Local Offline Workspace"
                                        isAnonymousCloudGuest -> "Supabase Anonymous Guest"
                                        else -> "Supabase Cloud Sync Active"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = when {
                                        isLocalOfflineMode -> "Saved locally on this device (Room / DataStore)"
                                        isAnonymousCloudGuest -> "Synced to Postgres — link email below for reinstall protection"
                                        else -> accountEmail ?: "Signed in with Supabase Email"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFB3C3DA)
                                )
                            }
                        }

                        if (!isLocalOfflineMode) {
                            Button(
                                onClick = onSyncNow,
                                enabled = !isSyncing,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ClavioCoralSpark,
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("supabase_sync_now_button")
                            ) {
                                if (isSyncing) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Syncing with Postgres...", fontWeight = FontWeight.Bold)
                                } else {
                                    Icon(Icons.Filled.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Sync Now with Supabase", fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { exportBackupLauncher.launch("clavio_study_backup.json") },
                                border = BorderStroke(1.dp, ClavioCoralSpark.copy(alpha = 0.7f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("export_json_backup_button")
                            ) {
                                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Export JSON")
                            }
                            OutlinedButton(
                                onClick = { importBackupLauncher.launch(arrayOf("application/json")) },
                                border = BorderStroke(1.dp, Color(0xFF45648F)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("import_json_backup_button")
                            ) {
                                Icon(Icons.Filled.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Import JSON")
                            }
                        }
                    }
                }
            }

            // 2. Link Account for Reinstall Protection (shown for Offline Guest or Anonymous Supabase Guest)
            if (isLocalOfflineMode || isAnonymousCloudGuest) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, ClavioCoralSpark.copy(alpha = 0.45f)),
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
                                Icon(Icons.Filled.Link, contentDescription = null, tint = ClavioCoralSpark)
                                Text(
                                    text = "Link Account for Reinstall Protection",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Text(
                                text = if (isAnonymousCloudGuest) {
                                    "Attach an email and password to your guest session so your Supabase Postgres notes, exams, and quiz analytics stay recoverable after reinstall."
                                } else {
                                    "Create or sign into a Supabase email account to automatically upload your local guest notes, exams, and tasks to Postgres."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            OutlinedTextField(
                                value = linkEmail,
                                onValueChange = { linkEmail = it },
                                label = { Text("Email Address") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("link_account_email_input")
                            )

                            OutlinedTextField(
                                value = linkPassword,
                                onValueChange = { linkPassword = it },
                                label = { Text("Password (min 6 chars)") },
                                singleLine = true,
                                visualTransformation = if (showLinkPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                trailingIcon = {
                                    IconButton(onClick = { showLinkPassword = !showLinkPassword }) {
                                        Icon(
                                            imageVector = if (showLinkPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                            contentDescription = "Toggle password visibility"
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("link_account_password_input")
                            )

                            Button(
                                onClick = {
                                    if (isLinkingAccount) return@Button
                                    isLinkingAccount = true
                                    scope.launch {
                                        onLinkAccount(linkEmail, linkPassword)
                                            .onSuccess { msg ->
                                                linkEmail = ""
                                                linkPassword = ""
                                                onShowMessage(msg)
                                            }
                                            .onFailure { err ->
                                                onShowMessage(err.localizedMessage ?: "Failed to link account")
                                            }
                                        isLinkingAccount = false
                                    }
                                },
                                enabled = !isLinkingAccount,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ClavioCoralSpark,
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("link_account_button")
                            ) {
                                if (isLinkingAccount) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Linking Account...", fontWeight = FontWeight.Bold)
                                } else {
                                    Icon(Icons.Filled.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Link Email & Protect Data", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // 3. Editable Supabase & Gemini API Settings Card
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
                            Icon(Icons.Filled.Key, contentDescription = null, tint = ClavioCoralSpark)
                            Text(
                                text = "Supabase & Gemini Configuration",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ConfigStatusPill(
                                label = if (backendConfig.isSupabaseConfigured) "Supabase Ready" else "Supabase Offline",
                                isReady = backendConfig.isSupabaseConfigured
                            )
                            ConfigStatusPill(
                                label = if (backendConfig.isGeminiConfigured) "Gemini Ready" else "Gemini Key Needed",
                                isReady = backendConfig.isGeminiConfigured
                            )
                        }

                        Text(
                            text = "Keys from AI Studio Secrets load automatically. You can also enter or override your Supabase URL, Anon Key, and Gemini API Key below.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        OutlinedTextField(
                            value = supabaseUrlInput,
                            onValueChange = { supabaseUrlInput = it },
                            label = { Text("Supabase Project URL") },
                            placeholder = {
                                Text(
                                    if (backendConfig.hasBuildConfigSupabase) "Using Secrets panel value (leave blank)"
                                    else "https://your-project.supabase.co"
                                )
                            },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("supabase_url_input")
                        )

                        OutlinedTextField(
                            value = supabaseAnonKeyInput,
                            onValueChange = { supabaseAnonKeyInput = it },
                            label = { Text("Supabase Anon Key") },
                            placeholder = {
                                Text(
                                    if (backendConfig.hasBuildConfigSupabase) "Using Secrets panel value (leave blank)"
                                    else "Paste your Supabase anon key"
                                )
                            },
                            singleLine = true,
                            visualTransformation = if (showSupabaseKey) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showSupabaseKey = !showSupabaseKey }) {
                                    Icon(
                                        imageVector = if (showSupabaseKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                        contentDescription = "Toggle Supabase key visibility"
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("supabase_anon_key_input")
                        )

                        OutlinedTextField(
                            value = geminiApiKeyInput,
                            onValueChange = { geminiApiKeyInput = it },
                            label = { Text("Gemini API Key (AI Tutor)") },
                            placeholder = {
                                Text(
                                    if (backendConfig.hasBuildConfigGemini) "Using Secrets panel value (leave blank)"
                                    else "Paste your Gemini API key"
                                )
                            },
                            singleLine = true,
                            visualTransformation = if (showGeminiKey) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showGeminiKey = !showGeminiKey }) {
                                    Icon(
                                        imageVector = if (showGeminiKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                        contentDescription = "Toggle Gemini key visibility"
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("gemini_api_key_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    val cleanUrl = supabaseUrlInput.trim()
                                    if (cleanUrl.isNotEmpty() && !cleanUrl.startsWith("https://", ignoreCase = true)) {
                                        onShowMessage("Supabase URL must start with https://")
                                        return@Button
                                    }
                                    onSaveBackendConfig(
                                        cleanUrl,
                                        supabaseAnonKeyInput.trim(),
                                        geminiApiKeyInput.trim()
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ClavioCoralSpark,
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("save_backend_config_button")
                            ) {
                                Text("Save & Reconnect", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = onResetBackendConfig,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("reset_backend_config_button")
                            ) {
                                Text("Reset")
                            }
                        }
                    }
                }
            }

            // 4. Editable Student Academic Profile Card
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
                            Icon(Icons.Filled.Person, contentDescription = null, tint = ClavioCoralSpark)
                            Text(
                                text = "Academic Profile",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text("Student Name") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("profile_name_input")
                        )

                        OutlinedTextField(
                            value = college,
                            onValueChange = { college = it },
                            label = { Text("College / University") },
                            placeholder = { Text("e.g., IIT / NIT / Anna University") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = department,
                            onValueChange = { department = it },
                            label = { Text("Department / Branch") },
                            placeholder = { Text("e.g., Computer Science & Engineering") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = dailyGoalText,
                            onValueChange = { input -> dailyGoalText = input.filter { it.isDigit() }.take(2) },
                            label = { Text("Daily Study Goal (tasks + quizzes)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Text("Current Semester", style = MaterialTheme.typography.labelLarge)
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
                                    label = { Text(sem) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = ClavioCoralSpark,
                                        selectedLabelColor = Color.White
                                    )
                                )
                            }
                        }

                        Button(
                            onClick = {
                                val goalInt = dailyGoalText.toIntOrNull()?.coerceIn(1, 50) ?: 5
                                onSaveProfile(name, college, department, semester, goalInt)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ClavioCoralSpark,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("save_profile_button")
                        ) {
                            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Save Profile", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // 5. Appearance & Theme Mode Switch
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
                            Icon(Icons.Filled.Palette, contentDescription = null, tint = ClavioCoralSpark)
                            Text(
                                text = "Appearance Theme",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            ThemeMode.entries.forEachIndexed { index, mode ->
                                SegmentedButton(
                                    selected = themeMode == mode,
                                    onClick = { onThemeModeChange(mode) },
                                    shape = SegmentedButtonDefaults.itemShape(
                                        index = index,
                                        count = ThemeMode.entries.size
                                    ),
                                    modifier = Modifier.testTag("theme_mode_${mode.name}")
                                ) {
                                    Text(mode.label)
                                }
                            }
                        }
                    }
                }
            }

            // 6. Sign Out (Supabase) or Back to Welcome Screen (Local Offline Guest)
            item {
                if (isLocalOfflineMode) {
                    OutlinedButton(
                        onClick = onExitOfflineToWelcome,
                        border = BorderStroke(1.dp, clavioColors.cardBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("back_to_welcome_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Back to Welcome Screen", fontWeight = FontWeight.Bold)
                    }
                } else {
                    OutlinedButton(
                        onClick = onSignOut,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Sign Out of Supabase", fontWeight = FontWeight.Bold)
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun ConfigStatusPill(label: String, isReady: Boolean) {
    val clavioColors = LocalClavioColors.current
    Surface(
        color = if (isReady) clavioColors.successContainer else MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(
            1.dp,
            if (isReady) clavioColors.success.copy(alpha = 0.4f) else clavioColors.cardBorder
        )
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (isReady) clavioColors.success else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}
