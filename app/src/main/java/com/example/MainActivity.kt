package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.ClavioStudyStore
import com.example.data.LocalGuestRepository
import com.example.data.SupabaseStudyRepository
import com.example.data.local.BackendConfig
import com.example.data.local.ClavioLocalDatabase
import com.example.data.local.PreferencesRepository
import com.example.supabase.EmailSignUpOutcome
import com.example.supabase.GuestSignInOutcome
import com.example.supabase.SupabaseClientManager
import com.example.supabase.SupabaseSessionState
import com.example.ui.screens.AiTutorScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.NotesVaultScreen
import com.example.ui.screens.PlannerScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.theme.ClavioCoralSpark
import com.example.ui.theme.ClavioTheme
import com.example.ui.theme.ThemeMode
import com.example.viewmodel.AiStudioViewModel
import com.example.viewmodel.ClavioViewModel
import io.github.jan.supabase.SupabaseClient
import kotlinx.coroutines.launch

enum class ClavioDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("home", "Home", Icons.Filled.Home, Icons.Outlined.Home),
    AI_TUTOR("ai_tutor", "AI Tutor", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
    NOTES("notes", "Notes", Icons.Filled.MenuBook, Icons.Outlined.MenuBook),
    PLANNER("planner", "Planner", Icons.Filled.CalendarMonth, Icons.Outlined.CalendarMonth),
    PROFILE("profile", "Profile", Icons.Filled.Person, Icons.Outlined.Person)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()

        setContent {
            val context = LocalContext.current
            val prefsRepo = remember(context) { PreferencesRepository(context.applicationContext) }
            val themeMode by prefsRepo.themeMode.collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
            val isLocalGuestMode by prefsRepo.isGuestMode.collectAsStateWithLifecycle(initialValue = false)
            val backendConfig by prefsRepo.backendConfig.collectAsStateWithLifecycle(initialValue = BackendConfig())
            val scope = rememberCoroutineScope()

            ClavioTheme(themeMode = themeMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    ClavioAppRoot(
                        prefsRepo = prefsRepo,
                        themeMode = themeMode,
                        isLocalGuestMode = isLocalGuestMode,
                        backendConfig = backendConfig,
                        onThemeModeChange = { newMode ->
                            scope.launch { prefsRepo.setThemeMode(newMode) }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ClavioAppRoot(
    prefsRepo: PreferencesRepository,
    themeMode: ThemeMode,
    isLocalGuestMode: Boolean,
    backendConfig: BackendConfig,
    onThemeModeChange: (ThemeMode) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val guestRepository = remember(context) { LocalGuestRepository(context.applicationContext) }
    val supabaseManager = remember { SupabaseClientManager() }
    val sessionState by supabaseManager.sessionState.collectAsStateWithLifecycle()

    var pendingBannerMessage by remember { mutableStateOf<String?>(null) }

    // Dynamically initialize or reconnect SupabaseClient whenever URL or Anon Key changes
    LaunchedEffect(backendConfig.effectiveSupabaseUrl, backendConfig.effectiveSupabaseAnonKey) {
        supabaseManager.applyConfig(backendConfig)
    }

    // Automatically migrate local offline guest data whenever a Supabase session becomes active
    val authenticatedSession = sessionState as? SupabaseSessionState.Authenticated
    LaunchedEffect(authenticatedSession?.userId) {
        val activeSession = authenticatedSession ?: return@LaunchedEffect
        val client = supabaseManager.currentClient ?: return@LaunchedEffect
        prefsRepo.setGuestMode(false)
        val migrationJson = guestRepository.exportMigrationJsonIfHasData()
        if (!migrationJson.isNullOrBlank()) {
            val dao = ClavioLocalDatabase.getInstance(context.applicationContext).localStudyDao()
            val cloudRepo = SupabaseStudyRepository(client, activeSession.userId, dao)
            cloudRepo.ensureProfileInitialized(activeSession.email?.substringBefore("@") ?: "Engineering Scholar")
            cloudRepo.importBackupJson(migrationJson).onSuccess { count ->
                guestRepository.clearGuestWorkspace()
                if (count > 0) {
                    pendingBannerMessage = "Connected to Supabase! Synced $count local items to Postgres."
                }
            }
        }
    }

    val latestConfig by rememberUpdatedState(backendConfig)

    when {
        authenticatedSession != null && supabaseManager.currentClient != null -> {
            val client = supabaseManager.currentClient!!
            val uid = authenticatedSession.userId
            val displayName = authenticatedSession.email?.substringBefore("@")
                ?: if (authenticatedSession.isAnonymous) "Guest Scholar" else "Engineering Scholar"

            key("supabase_$uid") {
                ClavioWorkspaceShell(
                    sessionKey = "supabase_$uid",
                    isLocalOfflineMode = false,
                    isAnonymousCloudGuest = authenticatedSession.isAnonymous,
                    accountEmail = authenticatedSession.email,
                    defaultDisplayName = displayName,
                    supabaseClient = client,
                    supabaseUserId = uid,
                    guestRepository = guestRepository,
                    backendConfig = backendConfig,
                    geminiApiKeyProvider = { latestConfig.effectiveGeminiApiKey },
                    themeMode = themeMode,
                    initialBannerMessage = pendingBannerMessage,
                    onConsumeBannerMessage = { pendingBannerMessage = null },
                    onThemeModeChange = onThemeModeChange,
                    onLinkAccount = { email, password ->
                        supabaseManager.linkAnonymousAccountWithEmail(email, password)
                    },
                    onSaveBackendConfig = { url, anonKey, geminiKey ->
                        scope.launch {
                            prefsRepo.saveBackendOverrides(url, anonKey, geminiKey)
                            pendingBannerMessage = "Backend & AI configuration saved."
                        }
                    },
                    onResetBackendConfig = {
                        scope.launch {
                            prefsRepo.clearBackendOverrides()
                            pendingBannerMessage = "Reset backend settings to AI Studio Secrets defaults."
                        }
                    },
                    onExitOfflineToWelcome = {},
                    onSignOut = {
                        scope.launch {
                            supabaseManager.signOut()
                            prefsRepo.setGuestMode(false)
                        }
                    }
                )
            }
        }

        isLocalGuestMode -> {
            key("guest_offline") {
                ClavioWorkspaceShell(
                    sessionKey = "guest_offline",
                    isLocalOfflineMode = true,
                    isAnonymousCloudGuest = false,
                    accountEmail = null,
                    defaultDisplayName = "Guest Scholar",
                    supabaseClient = null,
                    supabaseUserId = null,
                    guestRepository = guestRepository,
                    backendConfig = backendConfig,
                    geminiApiKeyProvider = { latestConfig.effectiveGeminiApiKey },
                    themeMode = themeMode,
                    initialBannerMessage = pendingBannerMessage,
                    onConsumeBannerMessage = { pendingBannerMessage = null },
                    onThemeModeChange = onThemeModeChange,
                    onLinkAccount = { email, password ->
                        if (!supabaseManager.isConfigured) {
                            Result.failure(
                                IllegalStateException("Enter your Supabase URL & Anon Key in the configuration card below first.")
                            )
                        } else {
                            // Try sign-up first; if account already exists, sign in
                            val signUpRes = supabaseManager.signUpWithEmail(email, password)
                            signUpRes.fold(
                                onSuccess = { outcome ->
                                    when (outcome) {
                                        is EmailSignUpOutcome.SignedIn ->
                                            Result.success("Account linked! Migrating local notes to Supabase Postgres...")
                                        is EmailSignUpOutcome.ConfirmationRequired ->
                                            Result.success("Account created! Verify ${outcome.email} in your inbox, then sign in.")
                                    }
                                },
                                onFailure = { err ->
                                    if (err.message?.contains("already exists", ignoreCase = true) == true) {
                                        supabaseManager.signInWithEmail(email, password).map {
                                            "Signed in! Migrating local notes to Supabase Postgres..."
                                        }
                                    } else {
                                        Result.failure(err)
                                    }
                                }
                            )
                        }
                    },
                    onSaveBackendConfig = { url, anonKey, geminiKey ->
                        scope.launch {
                            prefsRepo.saveBackendOverrides(url, anonKey, geminiKey)
                            pendingBannerMessage = "Backend & AI configuration saved."
                        }
                    },
                    onResetBackendConfig = {
                        scope.launch {
                            prefsRepo.clearBackendOverrides()
                            pendingBannerMessage = "Reset backend settings to AI Studio Secrets defaults."
                        }
                    },
                    onExitOfflineToWelcome = {
                        scope.launch { prefsRepo.setGuestMode(false) }
                    },
                    onSignOut = {
                        scope.launch { prefsRepo.setGuestMode(false) }
                    }
                )
            }
        }

        else -> {
            AuthScreen(
                isSupabaseConfigured = backendConfig.isSupabaseConfigured,
                onSkipOffline = {
                    scope.launch {
                        prefsRepo.setGuestMode(true)
                        pendingBannerMessage = "Studying in Local Offline Mode — connect Supabase anytime in Profile."
                    }
                },
                onContinueAsGuest = {
                    when (val outcome = supabaseManager.signInAsGuest()) {
                        is GuestSignInOutcome.SupabaseAnonymous -> {
                            pendingBannerMessage = "Signed in as Supabase Guest — link an email in Profile for reinstall backup."
                            null
                        }
                        is GuestSignInOutcome.LocalOfflineFallback -> {
                            prefsRepo.setGuestMode(true)
                            pendingBannerMessage = outcome.reason
                            null
                        }
                    }
                },
                onEmailSignIn = { email, password ->
                    supabaseManager.signInWithEmail(email, password)
                },
                onEmailSignUp = { email, password ->
                    supabaseManager.signUpWithEmail(email, password)
                },
                onPasswordReset = { email ->
                    supabaseManager.sendPasswordReset(email)
                }
            )
        }
    }
}

@Composable
private fun ClavioWorkspaceShell(
    sessionKey: String,
    isLocalOfflineMode: Boolean,
    isAnonymousCloudGuest: Boolean,
    accountEmail: String?,
    defaultDisplayName: String,
    supabaseClient: SupabaseClient?,
    supabaseUserId: String?,
    guestRepository: LocalGuestRepository,
    backendConfig: BackendConfig,
    geminiApiKeyProvider: () -> String,
    themeMode: ThemeMode,
    initialBannerMessage: String?,
    onConsumeBannerMessage: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onLinkAccount: suspend (email: String, password: String) -> Result<String>,
    onSaveBackendConfig: (supabaseUrl: String, supabaseAnonKey: String, geminiApiKey: String) -> Unit,
    onResetBackendConfig: () -> Unit,
    onExitOfflineToWelcome: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current

    val clavioViewModel: ClavioViewModel = viewModel(
        key = "clavio_$sessionKey",
        factory = viewModelFactory {
            initializer {
                val store: ClavioStudyStore = if (isLocalOfflineMode || supabaseClient == null || supabaseUserId.isNullOrBlank()) {
                    guestRepository
                } else {
                    val dao = ClavioLocalDatabase.getInstance(context.applicationContext).localStudyDao()
                    SupabaseStudyRepository(supabaseClient, supabaseUserId, dao)
                }
                ClavioViewModel(
                    repository = store,
                    defaultDisplayName = defaultDisplayName
                )
            }
        }
    )

    val aiViewModel: AiStudioViewModel = viewModel(
        key = "ai_$sessionKey",
        factory = viewModelFactory {
            initializer { AiStudioViewModel(apiKeyProvider = geminiApiKeyProvider) }
        }
    )

    val dashboard by clavioViewModel.dashboardState.collectAsStateWithLifecycle()
    val isSyncing by clavioViewModel.isSyncing.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var currentDestination by rememberSaveable { mutableStateOf(ClavioDestination.HOME) }
    var aiInitialMode by rememberSaveable { mutableIntStateOf(0) }
    var triggerPdfPickerOnNotes by remember { mutableStateOf(false) }

    BackHandler(enabled = currentDestination != ClavioDestination.HOME) {
        currentDestination = ClavioDestination.HOME
    }

    LaunchedEffect(initialBannerMessage) {
        if (!initialBannerMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(initialBannerMessage)
            onConsumeBannerMessage()
        }
    }

    LaunchedEffect(clavioViewModel) {
        clavioViewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(dashboard.errorMessage) {
        dashboard.errorMessage?.let { err ->
            snackbarHostState.showSnackbar(err)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        val screenContent: @Composable (Modifier) -> Unit = { contentModifier ->
            Box(modifier = contentModifier.fillMaxSize()) {
                when (currentDestination) {
                    ClavioDestination.HOME -> {
                        HomeScreen(
                            dashboard = dashboard,
                            isLocalOfflineMode = isLocalOfflineMode,
                            isAnonymousCloudGuest = isAnonymousCloudGuest,
                            onOpenAccountSettings = { currentDestination = ClavioDestination.PROFILE },
                            onOpenAiWriter = {
                                aiInitialMode = 0
                                currentDestination = ClavioDestination.AI_TUTOR
                            },
                            onOpenPdfImport = {
                                triggerPdfPickerOnNotes = true
                                currentDestination = ClavioDestination.NOTES
                            },
                            onOpenPracticeQuiz = {
                                aiInitialMode = 1
                                currentDestination = ClavioDestination.AI_TUTOR
                            },
                            onOpenSyllabusTracker = {
                                currentDestination = ClavioDestination.PLANNER
                            }
                        )
                    }

                    ClavioDestination.AI_TUTOR -> {
                        AiTutorScreen(
                            aiViewModel = aiViewModel,
                            dashboard = dashboard,
                            initialMode = aiInitialMode,
                            onSaveAnswerToNotes = { title, subject, semester, content ->
                                clavioViewModel.saveStudyNote(
                                    title = title,
                                    subject = subject,
                                    semester = semester,
                                    content = content
                                )
                            },
                            onRecordQuizResult = clavioViewModel::recordQuizCompletion,
                            onShowMessage = clavioViewModel::postMessage
                        )
                    }

                    ClavioDestination.NOTES -> {
                        NotesVaultScreen(
                            viewModel = clavioViewModel,
                            aiViewModel = aiViewModel,
                            notes = dashboard.notes,
                            defaultSemester = dashboard.profile.semester,
                            triggerPdfPickerOnOpen = triggerPdfPickerOnNotes,
                            onPdfPickerConsumed = { triggerPdfPickerOnNotes = false },
                            onQuizFromNote = { note ->
                                aiViewModel.pickNoteForQuiz(note)
                                aiViewModel.resetQuizToSetup()
                                aiInitialMode = 1
                                currentDestination = ClavioDestination.AI_TUTOR
                            }
                        )
                    }

                    ClavioDestination.PLANNER -> {
                        PlannerScreen(
                            exams = dashboard.exams,
                            tasks = dashboard.tasks,
                            defaultSemester = dashboard.profile.semester,
                            onAddExam = clavioViewModel::addExamPlan,
                            onToggleUnit = clavioViewModel::toggleExamUnit,
                            onDeleteExam = clavioViewModel::deleteExam,
                            onAddTask = clavioViewModel::addRevisionTask,
                            onToggleTask = clavioViewModel::toggleRevisionTask,
                            onDeleteTask = clavioViewModel::deleteRevisionTask
                        )
                    }

                    ClavioDestination.PROFILE -> {
                        ProfileScreen(
                            profile = dashboard.profile,
                            themeMode = themeMode,
                            backendConfig = backendConfig,
                            isLocalOfflineMode = isLocalOfflineMode,
                            isAnonymousCloudGuest = isAnonymousCloudGuest,
                            accountEmail = accountEmail,
                            isSyncing = isSyncing,
                            onSyncNow = clavioViewModel::syncNow,
                            onLinkAccount = onLinkAccount,
                            onSaveBackendConfig = onSaveBackendConfig,
                            onResetBackendConfig = onResetBackendConfig,
                            onExitOfflineToWelcome = onExitOfflineToWelcome,
                            onSaveProfile = clavioViewModel::saveProfile,
                            onThemeModeChange = onThemeModeChange,
                            onExportBackupJson = clavioViewModel::exportBackupJson,
                            onImportBackupJson = clavioViewModel::importBackupJson,
                            onShowMessage = clavioViewModel::postMessage,
                            onSignOut = onSignOut
                        )
                    }
                }
            }
        }

        if (useNavigationRail) {
            Scaffold(
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                contentWindowInsets = WindowInsets.safeDrawing
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        ClavioDestination.entries.forEach { dest ->
                            val selected = currentDestination == dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentDestination = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = Color.White,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = ClavioCoralSpark
                                ),
                                modifier = Modifier.testTag("nav_${dest.route}")
                            )
                        }
                    }
                    screenContent(Modifier.weight(1f))
                }
            }
        } else {
            Scaffold(
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 4.dp
                    ) {
                        ClavioDestination.entries.forEach { dest ->
                            val selected = currentDestination == dest
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentDestination = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = Color.White,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = ClavioCoralSpark
                                ),
                                modifier = Modifier.testTag("nav_${dest.route}")
                            )
                        }
                    }
                }
            ) { innerPadding ->
                screenContent(Modifier.padding(innerPadding))
            }
        }
    }
}
