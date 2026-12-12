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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.ClavioRepository
import com.example.data.LocalGuestRepository
import com.example.data.local.ClavioLocalDatabase
import com.example.data.local.PreferencesRepository
import com.example.firebase.configureAppCheck
import com.example.firebase.onGoogleSignInClicked
import com.example.firebase.signOutUser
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
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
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

        // STEP 1: Configure Firebase App Check with launch intent BEFORE Compose UI or ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            val context = LocalContext.current
            val prefsRepo = remember(context) { PreferencesRepository(context.applicationContext) }
            val themeMode by prefsRepo.themeMode.collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
            val isGuestMode by prefsRepo.isGuestMode.collectAsStateWithLifecycle(initialValue = false)
            val scope = rememberCoroutineScope()

            ClavioTheme(themeMode = themeMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    ClavioAppRoot(
                        prefsRepo = prefsRepo,
                        themeMode = themeMode,
                        isGuestMode = isGuestMode,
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
    isGuestMode: Boolean,
    onThemeModeChange: (ThemeMode) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val guestRepository = remember(context) { LocalGuestRepository(context.applicationContext) }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var pendingSyncNotice by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    // Automatically migrate any local guest workspace data whenever a Google user signs in
    LaunchedEffect(currentUser?.uid) {
        val signedInUser = currentUser ?: return@LaunchedEffect
        prefsRepo.setGuestMode(false)
        val migrationJson = guestRepository.exportMigrationJsonIfHasData()
        if (!migrationJson.isNullOrBlank()) {
            val dao = ClavioLocalDatabase.getInstance(context.applicationContext).localStudyDao()
            val cloudRepo = ClavioRepository(context.applicationContext, dao)
            cloudRepo.importBackupJson(migrationJson).onSuccess { count ->
                guestRepository.clearGuestWorkspace()
                if (count > 0) {
                    pendingSyncNotice = "Signed in as ${signedInUser.displayName ?: "Google user"}! Synced $count guest items to Cloud Firestore."
                }
            }
        }
    }

    val user = currentUser
    when {
        user != null -> {
            val uid = user.uid
            val displayName = user.displayName ?: user.email?.substringBefore("@") ?: "Engineering Scholar"
            key("cloud_$uid") {
                ClavioWorkspaceShell(
                    sessionKey = "cloud_$uid",
                    isGuestMode = false,
                    defaultDisplayName = displayName,
                    guestRepository = guestRepository,
                    authScope = scope,
                    themeMode = themeMode,
                    initialBannerMessage = pendingSyncNotice,
                    onConsumeBannerMessage = { pendingSyncNotice = null },
                    onThemeModeChange = onThemeModeChange,
                    onGuestUpgradedToGoogle = {},
                    onExitGuestToWelcome = {},
                    onSignedOut = {
                        scope.launch { prefsRepo.setGuestMode(false) }
                        currentUser = null
                    }
                )
            }
        }

        isGuestMode -> {
            key("guest_local") {
                ClavioWorkspaceShell(
                    sessionKey = "guest_local",
                    isGuestMode = true,
                    defaultDisplayName = "Guest Scholar",
                    guestRepository = guestRepository,
                    authScope = scope,
                    themeMode = themeMode,
                    initialBannerMessage = null,
                    onConsumeBannerMessage = {},
                    onThemeModeChange = onThemeModeChange,
                    onGuestUpgradedToGoogle = {
                        currentUser = Firebase.auth.currentUser
                    },
                    onExitGuestToWelcome = {
                        scope.launch { prefsRepo.setGuestMode(false) }
                    },
                    onSignedOut = {}
                )
            }
        }

        else -> {
            AuthScreen(
                onAuthSuccess = {
                    currentUser = Firebase.auth.currentUser
                },
                onContinueAsGuest = {
                    scope.launch {
                        prefsRepo.setGuestMode(true)
                    }
                }
            )
        }
    }
}

@Composable
private fun ClavioWorkspaceShell(
    sessionKey: String,
    isGuestMode: Boolean,
    defaultDisplayName: String,
    guestRepository: LocalGuestRepository,
    authScope: kotlinx.coroutines.CoroutineScope,
    themeMode: ThemeMode,
    initialBannerMessage: String?,
    onConsumeBannerMessage: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onGuestUpgradedToGoogle: () -> Unit,
    onExitGuestToWelcome: () -> Unit,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val clavioViewModel: ClavioViewModel = viewModel(
        key = "clavio_$sessionKey",
        factory = viewModelFactory {
            initializer {
                val store = if (isGuestMode) {
                    guestRepository
                } else {
                    val dao = ClavioLocalDatabase.getInstance(context.applicationContext).localStudyDao()
                    ClavioRepository(context.applicationContext, dao)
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
            initializer { AiStudioViewModel() }
        }
    )

    val dashboard by clavioViewModel.dashboardState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var currentDestination by rememberSaveable { mutableStateOf(ClavioDestination.HOME) }
    var aiInitialMode by rememberSaveable { mutableIntStateOf(0) }
    var triggerPdfPickerOnNotes by remember { mutableStateOf(false) }
    var isUpgradingWithGoogle by remember { mutableStateOf(false) }

    // Return to Home tab when pressing back on any secondary tab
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

    fun launchGuestGoogleUpgrade() {
        if (isUpgradingWithGoogle) return
        isUpgradingWithGoogle = true
        onGoogleSignInClicked(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = {
                isUpgradingWithGoogle = false
                onGuestUpgradedToGoogle()
            },
            onAuthError = { msg ->
                isUpgradingWithGoogle = false
                scope.launch { snackbarHostState.showSnackbar(msg) }
            },
            scope = authScope,
            onAuthCancelled = {
                isUpgradingWithGoogle = false
                scope.launch {
                    snackbarHostState.showSnackbar("Google Sign-In cancelled. Staying in Guest Mode.")
                }
            }
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        val screenContent: @Composable (Modifier) -> Unit = { contentModifier ->
            Box(modifier = contentModifier.fillMaxSize()) {
                when (currentDestination) {
                    ClavioDestination.HOME -> {
                        HomeScreen(
                            dashboard = dashboard,
                            isGuestMode = isGuestMode,
                            isSigningIn = isUpgradingWithGoogle,
                            onSignInWithGoogle = ::launchGuestGoogleUpgrade,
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
                            isGuestMode = isGuestMode,
                            isSigningIn = isUpgradingWithGoogle,
                            onSignInWithGoogle = ::launchGuestGoogleUpgrade,
                            onExitGuestToWelcome = onExitGuestToWelcome,
                            onSaveProfile = clavioViewModel::saveProfile,
                            onThemeModeChange = onThemeModeChange,
                            onExportBackupJson = clavioViewModel::exportBackupJson,
                            onImportBackupJson = clavioViewModel::importBackupJson,
                            onShowMessage = clavioViewModel::postMessage,
                            onSignOut = {
                                signOutUser(
                                    credentialManager = credentialManager,
                                    scope = scope,
                                    onSignOutComplete = onSignedOut
                                )
                            }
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
