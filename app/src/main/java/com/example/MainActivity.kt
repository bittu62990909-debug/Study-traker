package com.example

import android.app.Activity
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Forest
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Forest
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.FocusGroveDataSource
import com.example.data.firestore.FocusGroveRepository
import com.example.data.local.LocalAuthSessionStore
import com.example.data.local.LocalFocusGroveRepository
import com.example.system.AppBlockMonitorService
import com.example.system.DistractionShieldManager
import com.example.system.ReminderScheduler
import com.example.system.StudyBlockStateStore
import com.example.ui.admin.AdminPanelScreen
import com.example.ui.auth.AuthScreen
import com.example.ui.focus.FocusTimerScreen
import com.example.ui.goals.GoalsScreen
import com.example.ui.onboarding.OnboardingScreen
import com.example.ui.schedule.ScheduleScreen
import com.example.ui.shield.ShieldScreen
import com.example.ui.stats.StatsForestScreen
import com.example.ui.subscription.SubscriptionScreen
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.BotanicalGlassBackdrop
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.FocusGroveTheme
import com.example.ui.theme.ForestDeep
import com.example.ui.theme.GlassBorderHighlight
import com.example.ui.theme.GlassCard
import com.example.ui.theme.GlassPrimaryButton
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.FocusGroveViewModel
import com.example.viewmodel.FocusPhase
import com.example.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun ensureFirebaseInitialized(context: android.content.Context): Boolean {
    return try {
        val appContext = context.applicationContext
        if (FirebaseApp.getApps(appContext).isNotEmpty()) {
            true
        } else {
            FirebaseApp.initializeApp(appContext) != null
        }
    } catch (t: Throwable) {
        Log.e("FocusGroveStartup", "Firebase initialization failed", t)
        false
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        try {
            ReminderScheduler.ensureChannels(this)
        } catch (t: Throwable) {
            Log.w("FocusGroveStartup", "Notification channel setup skipped: ${t.message}")
        }
        setContent {
            FocusGroveTheme {
                AppContent()
            }
        }
    }
}

private enum class GroveTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    FOCUS("focus", "Focus", Icons.Rounded.Forest, Icons.Outlined.Forest),
    SCHEDULE("schedule", "Plan", Icons.Rounded.CalendarMonth, Icons.Outlined.CalendarMonth),
    GOALS("goals", "Goals", Icons.Rounded.Flag, Icons.Outlined.Flag),
    SHIELD("shield", "Lock", Icons.Rounded.Shield, Icons.Outlined.Shield),
    PRIME("prime", "Prime", Icons.Rounded.WorkspacePremium, Icons.Outlined.WorkspacePremium),
    STATS("stats", "Stats", Icons.Rounded.BarChart, Icons.Outlined.BarChart)
}

@Composable
fun AppContent() {
    val context = LocalContext.current
    val activity = context as? Activity
    val rootScope = rememberCoroutineScope()
    val credentialManager = remember(context) {
        try {
            CredentialManager.create(context)
        } catch (t: Throwable) {
            Log.w("FocusGroveStartup", "CredentialManager unavailable: ${t.message}")
            null
        }
    }

    var firebaseCheckNonce by remember { mutableIntStateOf(0) }
    val isFirebaseReady = remember(firebaseCheckNonce) {
        ensureFirebaseInitialized(context)
    }

    val firebaseAuth: FirebaseAuth? = remember(firebaseCheckNonce, isFirebaseReady) {
        if (!isFirebaseReady) null
        else try {
            Firebase.auth
        } catch (t: Throwable) {
            Log.e("FocusGroveStartup", "FirebaseAuth unavailable", t)
            null
        }
    }

    if (firebaseAuth == null) {
        // GitHub-built APKs without bundled google-services.json run in full On-Device Mode
        // with real Sign In, Logout, and multi-account switching.
        val localAuthStore = remember(context) { LocalAuthSessionStore(context.applicationContext) }
        var localSession by remember { mutableStateOf(localAuthStore.currentSession()) }
        var localSessionNonce by remember { mutableIntStateOf(0) }

        val activeLocal = localSession
        if (activeLocal == null) {
            AuthScreen(
                skipAutoSignIn = true,
                isCloudMode = false,
                onLocalSignIn = { name, email ->
                    localSession = localAuthStore.signIn(name, email)
                    localSessionNonce++
                }
            )
        } else {
            val localRepository = remember(activeLocal.userId, localSessionNonce) {
                LocalFocusGroveRepository(
                    context = context.applicationContext,
                    activeUserId = activeLocal.userId
                )
            }
            val isLocalOwner = activeLocal.email.equals(FocusGroveViewModel.OWNER_ADMIN_EMAIL, ignoreCase = true)
            key(activeLocal.userId, localSessionNonce) {
                FocusGroveAuthenticatedShell(
                    repository = localRepository,
                    currentUserId = activeLocal.userId,
                    sessionKey = "${activeLocal.userId}_$localSessionNonce",
                    defaultDisplayName = activeLocal.displayName,
                    userEmail = activeLocal.email,
                    userEmailVerified = isLocalOwner,
                    onRequestSignOut = {
                        runCatching { AppBlockMonitorService.stopStudyBlock(context) }
                        runCatching { DistractionShieldManager.tryStopAppPinning(activity) }
                        runCatching { DistractionShieldManager.setFocusDndEnabled(context, false) }
                        localAuthStore.signOut()
                        localSession = null
                        localSessionNonce++
                    }
                )
            }
        }
        return
    }

    var currentUser by remember { mutableStateOf<FirebaseUser?>(firebaseAuth.currentUser) }
    val isSigningOutState = remember { mutableStateOf(false) }
    var justSignedOut by remember { mutableStateOf(false) }
    var pendingSignInName by remember { mutableStateOf("") }
    var sessionNonce by remember { mutableIntStateOf(0) }

    DisposableEffect(firebaseAuth) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            if (!isSigningOutState.value) {
                val signedInUser = auth.currentUser
                if (signedInUser != null) {
                    justSignedOut = false
                }
                currentUser = signedInUser
            }
        }
        firebaseAuth.addAuthStateListener(listener)
        onDispose { firebaseAuth.removeAuthStateListener(listener) }
    }

    fun performSafeSignOut() {
        if (isSigningOutState.value) return
        // 1. Immediately unmount FocusGroveAuthenticatedShell so all Firestore listeners detach BEFORE auth token is revoked
        isSigningOutState.value = true
        runCatching { AppBlockMonitorService.stopStudyBlock(context) }
        runCatching { DistractionShieldManager.tryStopAppPinning(activity) }
        runCatching { DistractionShieldManager.setFocusDndEnabled(context, false) }

        rootScope.launch {
            withContext(NonCancellable) {
                // Allow Compose frame teardown to cancel all snapshot collectors cleanly
                delay(150L)
                try {
                    credentialManager?.clearCredentialState(ClearCredentialStateRequest())
                } catch (e: Exception) {
                    Log.w("Auth", "Failed to clear credential state: ${e.message}")
                } finally {
                    runCatching { firebaseAuth.signOut() }
                    justSignedOut = true
                    currentUser = null
                    sessionNonce++
                    isSigningOutState.value = false
                }
            }
        }
    }

    if (isSigningOutState.value) {
        BotanicalGlassBackdrop {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = EmeraldMint)
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "Signing out safely...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }
        }
        return
    }

    val user = currentUser
    if (user == null) {
        // Gate all Firestore listeners and ViewModels behind Name + Google Sign-In
        AuthScreen(
            skipAutoSignIn = justSignedOut,
            isCloudMode = true,
            onAuthSuccess = { enteredName ->
                pendingSignInName = enteredName
                justSignedOut = false
                currentUser = firebaseAuth.currentUser
            }
        )
    } else {
        val uid = user.uid
        val firestoreInitResult = remember(uid, sessionNonce) {
            runCatching {
                val databaseId = context.applicationContext.getString(R.string.firestore_database_id)
                FocusGroveRepository(FirebaseFirestore.getInstance(databaseId))
            }
        }
        val cloudRepo = firestoreInitResult.getOrNull()
        if (cloudRepo == null) {
            val errMsg = firestoreInitResult.exceptionOrNull()?.localizedMessage
                ?: "Unable to initialize cloud database."
            BotanicalGlassBackdrop {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Cloud Database Unavailable",
                            style = MaterialTheme.typography.titleMedium,
                            color = CoralAlert
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = errMsg,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        Spacer(Modifier.height(16.dp))
                        OutlinedButton(
                            onClick = { performSafeSignOut() },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Back to Sign In", color = TextPrimary)
                        }
                    }
                }
            }
            return
        }
        // Key composition and ViewModel by uid + sessionNonce for clean re-login & listener teardown
        key(uid, sessionNonce) {
            FocusGroveAuthenticatedShell(
                repository = cloudRepo,
                currentUserId = uid,
                sessionKey = "${uid}_$sessionNonce",
                defaultDisplayName = pendingSignInName.ifBlank { user.displayName.orEmpty() },
                userEmail = user.email,
                userEmailVerified = user.isEmailVerified,
                onRequestSignOut = {
                    pendingSignInName = ""
                    performSafeSignOut()
                }
            )
        }
    }
}

@Composable
private fun FocusGroveAuthenticatedShell(
    repository: FocusGroveDataSource,
    currentUserId: String,
    sessionKey: String,
    defaultDisplayName: String,
    userEmail: String?,
    userEmailVerified: Boolean,
    onRequestSignOut: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity

    val viewModel: FocusGroveViewModel = viewModel(
        key = sessionKey,
        factory = viewModelFactory {
            initializer {
                checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                FocusGroveViewModel(
                    repository = repository,
                    currentUserId = currentUserId,
                    currentUserEmail = userEmail,
                    currentUserEmailVerified = userEmailVerified
                )
            }
        }
    )

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val schedulesState by viewModel.schedulesState.collectAsStateWithLifecycle()
    val goalsState by viewModel.goalsState.collectAsStateWithLifecycle()
    val sessionsState by viewModel.sessionsState.collectAsStateWithLifecycle()
    val blockedAppsState by viewModel.blockedAppsState.collectAsStateWithLifecycle()
    val activeAnnouncementsState by viewModel.activeAnnouncementsState.collectAsStateWithLifecycle()
    val subscriptionConfig by viewModel.subscriptionConfigState.collectAsStateWithLifecycle()
    val myPaymentRequestsState by viewModel.myPaymentRequestsState.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val adminStudentsState by viewModel.adminStudentsState.collectAsStateWithLifecycle()
    val adminAnnouncementsState by viewModel.adminAnnouncementsState.collectAsStateWithLifecycle()
    val adminRecordsState by viewModel.adminRecordsState.collectAsStateWithLifecycle()
    val adminPaymentRequestsState by viewModel.adminPaymentRequestsState.collectAsStateWithLifecycle()
    val timerState by viewModel.timerState.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val isSavingOnboarding by viewModel.isSavingOnboarding.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(GroveTab.FOCUS) }
    var forceShowOnboarding by remember { mutableStateOf(false) }
    var showAdminPanel by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    val blockSnapshot by StudyBlockStateStore.snapshot.collectAsStateWithLifecycle()

    // Restore running Study Mode lock if MainActivity was recreated while Study Mode was active
    LaunchedEffect(currentUserId) {
        val snap = StudyBlockStateStore.ensureLoaded(context)
        if (snap.isStillLocked()) {
            viewModel.restoreRunningSessionFromStore(
                sessionStartedAtMs = snap.sessionStartedAtMs,
                sessionEndEpochMs = snap.sessionEndEpochMs,
                totalDurationSeconds = snap.totalDurationSeconds,
                subject = snap.subject,
                speciesKey = snap.speciesKey,
                hardLockEnabled = snap.hardLockEnabled,
                blockedAppsCount = snap.blockedPackages.size,
                sessionBlockAttempts = snap.sessionBlockAttempts,
                lastBlockedAppName = snap.lastBlockedAppName
            ) { speciesName, minutes, coins ->
                AppBlockMonitorService.stopStudyBlock(context)
                ReminderScheduler.sendTreeGrownNotification(
                    context = context,
                    speciesName = speciesName,
                    minutes = minutes,
                    coins = coins
                )
            }
        }
    }

    // Keep ViewModel live attempt counter synced with StudyBlockStateStore
    LaunchedEffect(blockSnapshot.sessionBlockAttempts, blockSnapshot.lastBlockedAppName) {
        if (blockSnapshot.isActive) {
            viewModel.syncBlockedAttemptStats(
                attempts = blockSnapshot.sessionBlockAttempts,
                lastBlockedAppName = blockSnapshot.lastBlockedAppName
            )
        }
    }

    // Lifecycle observer for Deep Focus + syncing real AppBlockMonitorService intercepts
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    val isStrictActive = viewModel.onAppBackgrounded()
                    val snap = StudyBlockStateStore.ensureLoaded(context)
                    if (isStrictActive && !snap.isStillLocked()) {
                        ReminderScheduler.sendTreeWiltingWarning(
                            context = context,
                            subject = viewModel.timerState.value.subject,
                            secondsGrace = FocusGroveViewModel.STRICT_LEAVE_GRACE_SECONDS
                        )
                    }
                }

                Lifecycle.Event.ON_RESUME -> {
                    val pendingCounts = StudyBlockStateStore.consumePendingBlockedCounts(context)
                    if (pendingCounts.isNotEmpty()) {
                        viewModel.syncPendingBlockedCountsToFirestore(pendingCounts)
                    }
                    val state = viewModel.timerState.value
                    if (state.phase == FocusPhase.RUNNING && state.backgroundedAtMs != null) {
                        val activeRules = (viewModel.blockedAppsState.value as? UiState.Success)?.data
                            .orEmpty()
                            .filter { it.blockDuringFocus }
                        val blockedPkgSet = activeRules.map { it.packageName }.toSet()
                        val offendingPkg = DistractionShieldManager.detectBlockedAppOpenedSince(
                            context = context,
                            blockedPackages = blockedPkgSet,
                            sinceEpochMs = state.backgroundedAtMs
                        )
                        val offendingRule = offendingPkg?.let { pkg ->
                            activeRules.firstOrNull { it.packageName == pkg }
                        }
                        viewModel.onAppForegrounded(
                            detectedBlockedAppName = offendingRule?.appName,
                            detectedBlockedRuleId = offendingRule?.id
                        )
                    }
                }

                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Release App Blocker Service, Android Screen Pinning & DND whenever a focus session concludes
    LaunchedEffect(timerState.phase) {
        if (timerState.phase == FocusPhase.GROWN_CELEBRATION ||
            timerState.phase == FocusPhase.WITHERED_ALERT
        ) {
            AppBlockMonitorService.stopStudyBlock(context)
            DistractionShieldManager.tryStopAppPinning(activity)
            DistractionShieldManager.setFocusDndEnabled(context, false)
        }
    }

    // BackHandler returns secondary tabs cleanly to Focus
    BackHandler(enabled = currentTab != GroveTab.FOCUS) {
        currentTab = GroveTab.FOCUS
    }

    // Handle initial loading / error / onboarding gate
    when (val pState = profileState) {
        is UiState.Loading -> {
            BotanicalGlassBackdrop {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = EmeraldMint)
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = "Entering FocusGrove...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
            }
            return
        }

        is UiState.Error -> {
            BotanicalGlassBackdrop {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Unable to sync your Grove",
                            style = MaterialTheme.typography.titleMedium,
                            color = CoralAlert
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = pState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        Spacer(Modifier.height(16.dp))
                        GlassPrimaryButton(
                            text = "Retry Sync",
                            onClick = { viewModel.retrySync() },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = {
                                viewModel.prepareForSignOut()
                                onRequestSignOut()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Sign Out & Switch Account", color = TextPrimary)
                        }
                    }
                }
            }
            return
        }

        is UiState.Success -> {
            val profile = pState.data
            LaunchedEffect(profile?.selectedTreeSpecies, profile?.strictMode) {
                if (profile != null) {
                    viewModel.syncTimerPreferencesFromProfile(
                        speciesKey = profile.selectedTreeSpecies,
                        strictMode = profile.strictMode
                    )
                }
            }
            LaunchedEffect(profile?.id, profile?.email, userEmail) {
                if (profile != null) {
                    viewModel.syncProfileEmailIfMissing(profile)
                }
            }
            if (profile == null || !profile.onboardingCompleted || forceShowOnboarding) {
                BackHandler(enabled = forceShowOnboarding) {
                    forceShowOnboarding = false
                }
                OnboardingScreen(
                    initialName = profile?.displayName?.ifBlank { defaultDisplayName } ?: defaultDisplayName,
                    isSaving = isSavingOnboarding,
                    onComplete = { name, track, distractionHrs, targetMins, prefTime, blockedPkgs ->
                        forceShowOnboarding = false
                        viewModel.completeOnboarding(
                            displayName = name,
                            studyTrack = track,
                            dailyDistractionHours = distractionHrs,
                            dailyStudyTargetMinutes = targetMins,
                            preferredStudyTime = prefTime,
                            selectedDistractingPackages = blockedPkgs
                        )
                    }
                )
                return
            }

            val hasProAccess = isAdmin || !subscriptionConfig.proGatingEnabled || profile.isProActive()

            if (showAdminPanel && isAdmin) {
                BackHandler { showAdminPanel = false }
                val allStudents = (adminStudentsState as? UiState.Success)?.data.orEmpty()
                val allAnnouncements = (adminAnnouncementsState as? UiState.Success)?.data.orEmpty()
                val adminRecords = (adminRecordsState as? UiState.Success)?.data.orEmpty()
                val allPayments = (adminPaymentRequestsState as? UiState.Success)?.data.orEmpty()
                AdminPanelScreen(
                    students = allStudents,
                    announcements = allAnnouncements,
                    admins = adminRecords,
                    subscriptionConfig = subscriptionConfig,
                    paymentRequests = allPayments,
                    onBack = { showAdminPanel = false },
                    onSaveSubscriptionConfig = viewModel::adminSaveSubscriptionConfig,
                    onApprovePayment = viewModel::adminApprovePaymentRequest,
                    onRejectPayment = viewModel::adminRejectPaymentRequest,
                    onGrantPro = viewModel::adminGrantProSubscription,
                    onRevokePro = viewModel::adminRevokeProSubscription,
                    onAwardCoins = viewModel::adminAwardCoins,
                    onPublishAnnouncement = viewModel::publishAnnouncement,
                    onToggleAnnouncementActive = viewModel::toggleAnnouncementActive,
                    onDeleteAnnouncement = viewModel::deleteAnnouncement,
                    onGrantAdmin = viewModel::grantAdminAccess,
                    onRevokeAdmin = viewModel::revokeAdminAccess
                )
                return
            }

            val schedules = (schedulesState as? UiState.Success)?.data.orEmpty()
            val goals = (goalsState as? UiState.Success)?.data.orEmpty()
            val sessions = (sessionsState as? UiState.Success)?.data.orEmpty()
            val blockedApps = (blockedAppsState as? UiState.Success)?.data.orEmpty()
            val activeAnnouncements = (activeAnnouncementsState as? UiState.Success)?.data.orEmpty()
            val myRequests = (myPaymentRequestsState as? UiState.Success)?.data.orEmpty()

            BotanicalGlassBackdrop {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val useNavRail = maxWidth >= 720.dp

                    Row(modifier = Modifier.fillMaxSize()) {
                        if (useNavRail) {
                            GlassNavigationRail(
                                currentTab = currentTab,
                                onSelectTab = { currentTab = it }
                            )
                        }

                        Scaffold(
                            modifier = Modifier.weight(1f),
                            containerColor = Color.Transparent,
                            contentWindowInsets = WindowInsets(0, 0, 0, 0),
                            snackbarHost = {
                                SnackbarHost(hostState = snackbarHostState) { data ->
                                    Snackbar(
                                        snackbarData = data,
                                        containerColor = ForestDeep,
                                        contentColor = TextPrimary,
                                        actionColor = EmeraldMint
                                    )
                                }
                            },
                            bottomBar = {
                                if (!useNavRail) {
                                    GlassBottomNavigationBar(
                                        currentTab = currentTab,
                                        onSelectTab = { currentTab = it }
                                    )
                                }
                            }
                        ) { innerPadding ->
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .statusBarsPadding()
                                    .padding(innerPadding)
                            ) {
                                when (currentTab) {
                                    GroveTab.FOCUS -> FocusTimerScreen(
                                        profile = profile,
                                        timerState = timerState,
                                        goals = goals,
                                        blockedApps = blockedApps,
                                        announcements = activeAnnouncements,
                                        isAdmin = isAdmin,
                                        hasProAccess = hasProAccess,
                                        onSelectMinutes = viewModel::setPlannedMinutes,
                                        onSelectSubject = viewModel::setFocusSubject,
                                        onSelectGoal = viewModel::setLinkedGoal,
                                        onSelectSpecies = { species -> viewModel.selectOrUnlockSpecies(species, hasProAccess) },
                                        onSelectSoundscape = { sound ->
                                            if (sound.isPrimeOnly && !hasProAccess) {
                                                viewModel.showMessage("${sound.label} is a Prime soundscape — Soft Rain is free or unlock Prime via UPI!")
                                                currentTab = GroveTab.PRIME
                                            } else {
                                                viewModel.setSoundscape(sound, hasProAccess, context)
                                            }
                                        },
                                        onToggleSoundPlayback = {
                                            viewModel.toggleSoundPlayback(hasProAccess, context)
                                        },
                                        onChangeSoundVolume = viewModel::setSoundVolume,
                                        onToggleHardLock = viewModel::setHardLockEnabled,
                                        onToggleOrAddBlockedApp = { pkg, name, cat, limit ->
                                            val currentlyBlocked = blockedApps.any { it.packageName == pkg && it.blockDuringFocus }
                                            val activeCount = blockedApps.count { it.blockDuringFocus }
                                            if (!currentlyBlocked && !hasProAccess && activeCount >= 2) {
                                                viewModel.showMessage("Free plan blocks up to 2 apps. Unlock Prime via UPI for unlimited apps!")
                                                currentTab = GroveTab.PRIME
                                            } else {
                                                viewModel.toggleOrAddBlockedApp(pkg, name, cat, limit)
                                            }
                                        },
                                        onStartFocus = {
                                            val effectiveHardLock = timerState.hardLockEnabled && hasProAccess
                                            val (startMs, endMs) = viewModel.startFocusSession(
                                                hardLockActive = effectiveHardLock,
                                                isPrime = hasProAccess,
                                                context = context
                                            ) { speciesName, minutes, coins ->
                                                AppBlockMonitorService.stopStudyBlock(context)
                                                ReminderScheduler.sendTreeGrownNotification(
                                                    context = context,
                                                    speciesName = speciesName,
                                                    minutes = minutes,
                                                    coins = coins
                                                )
                                            }
                                            val selectedMap = blockedApps
                                                .filter { it.blockDuringFocus }
                                                .associate { it.packageName to it.appName }
                                            AppBlockMonitorService.startStudyBlock(
                                                context = context,
                                                sessionStartedAtMs = startMs,
                                                sessionEndEpochMs = endMs,
                                                totalDurationSeconds = timerState.plannedMinutes * 60,
                                                subject = timerState.subject,
                                                speciesKey = timerState.selectedSpecies.key,
                                                hardLockEnabled = effectiveHardLock,
                                                blockedAppNames = selectedMap
                                            )
                                        },
                                        onGiveUp = {
                                            if (!(timerState.hardLockEnabled && hasProAccess)) {
                                                AppBlockMonitorService.stopStudyBlock(context)
                                            }
                                            viewModel.giveUpActiveSession()
                                        },
                                        onResetToIdle = {
                                            AppBlockMonitorService.stopStudyBlock(context)
                                            viewModel.resetTimerToIdle()
                                        },
                                        onOpenShieldTab = { currentTab = GroveTab.SHIELD },
                                        onOpenSubscription = { currentTab = GroveTab.PRIME },
                                        onOpenAdminPanel = { showAdminPanel = true }
                                    )

                                    GroveTab.SCHEDULE -> ScheduleScreen(
                                        schedules = schedules,
                                        onAddSchedule = { subject, topic, dayOfWeek, startMin, durMin, colorHex, remEnabled, remOffset, notes, onCreated ->
                                            if (!hasProAccess && schedules.size >= 2) {
                                                viewModel.showMessage("Free plan allows 2 study blocks. Unlock Prime via UPI for unlimited schedule!")
                                                currentTab = GroveTab.PRIME
                                            } else {
                                                viewModel.addScheduleItem(
                                                    subject, topic, dayOfWeek, startMin, durMin,
                                                    colorHex, remEnabled, remOffset, notes, onCreated
                                                )
                                            }
                                        },
                                        onToggleCompleted = viewModel::toggleScheduleCompleted,
                                        onToggleReminder = viewModel::toggleScheduleReminder,
                                        onDeleteSchedule = viewModel::deleteScheduleItem,
                                        onStartFocusFromSchedule = { item ->
                                            viewModel.prepareSessionFromSchedule(item)
                                            currentTab = GroveTab.FOCUS
                                        },
                                        onNotifyUser = viewModel::showMessage
                                    )

                                    GroveTab.GOALS -> GoalsScreen(
                                        goals = goals,
                                        onAddGoal = { title, subject, targetMins, targetSess, days, colorHex ->
                                            if (!hasProAccess && goals.size >= 1) {
                                                viewModel.showMessage("Free plan allows 1 active goal. Unlock Prime via UPI for unlimited goals!")
                                                currentTab = GroveTab.PRIME
                                            } else {
                                                viewModel.addGoal(title, subject, targetMins, targetSess, days, colorHex)
                                            }
                                        },
                                        onLogQuickProgress = { goal -> viewModel.logQuickGoalProgress(goal, 25) },
                                        onFocusOnGoal = { goal ->
                                            viewModel.setFocusSubject(goal.subject)
                                            viewModel.setLinkedGoal(goal.id)
                                            currentTab = GroveTab.FOCUS
                                        },
                                        onDeleteGoal = viewModel::deleteGoal
                                    )

                                    GroveTab.SHIELD -> ShieldScreen(
                                        profile = profile,
                                        blockedApps = blockedApps,
                                        hasProAccess = hasProAccess,
                                        onToggleOrAddApp = viewModel::toggleOrAddBlockedApp,
                                        onOpenSubscription = { currentTab = GroveTab.PRIME },
                                        onNotifyUser = viewModel::showMessage
                                    )

                                    GroveTab.PRIME -> SubscriptionScreen(
                                        profile = profile,
                                        config = subscriptionConfig,
                                        myRequests = myRequests,
                                        isAdmin = isAdmin,
                                        showBackButton = false,
                                        onBack = { currentTab = GroveTab.FOCUS },
                                        onSubmitUpiPayment = viewModel::submitUpiPaymentRequest,
                                        onNotifyUser = viewModel::showMessage
                                    )

                                    GroveTab.STATS -> StatsForestScreen(
                                        profile = profile,
                                        sessions = sessions,
                                        userEmail = userEmail,
                                        isAdmin = isAdmin,
                                        hasProAccess = hasProAccess,
                                        onOpenSubscription = { currentTab = GroveTab.PRIME },
                                        onOpenAdminPanel = { showAdminPanel = true },
                                        onEditOnboardingPlan = { forceShowOnboarding = true },
                                        onSignOut = {
                                            viewModel.prepareForSignOut()
                                            onRequestSignOut()
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassBottomNavigationBar(
    currentTab: GroveTab,
    onSelectTab: (GroveTab) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(Color(0xD9091B16))
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.11f),
                            Color.White.copy(alpha = 0.03f)
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            GlassBorderHighlight,
                            EmeraldMint.copy(alpha = 0.25f),
                            Color.White.copy(alpha = 0.08f)
                        )
                    ),
                    shape = RoundedCornerShape(26.dp)
                )
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            GroveTab.entries.forEach { tab ->
                val selected = tab == currentTab
                val isPrimeTab = tab == GroveTab.PRIME
                val activeColor = if (isPrimeTab) AmberGlow else EmeraldMint
                val inactiveColor = if (isPrimeTab) AmberGlow.copy(alpha = 0.72f) else TextSecondary
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            if (selected) activeColor.copy(alpha = 0.18f) else Color.Transparent
                        )
                        .clickable { onSelectTab(tab) }
                        .padding(vertical = 8.dp)
                        .testTag("nav_tab_${tab.route}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                        contentDescription = tab.label,
                        tint = if (selected) activeColor else inactiveColor,
                        modifier = Modifier.size(21.dp)
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) activeColor else inactiveColor,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun GlassNavigationRail(
    currentTab: GroveTab,
    onSelectTab: (GroveTab) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxHeight()
            .width(88.dp)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(10.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(Color(0xCC091B16))
            .border(1.dp, GlassBorderHighlight.copy(alpha = 0.3f), RoundedCornerShape(26.dp))
            .padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        GroveTab.entries.forEach { tab ->
            val selected = tab == currentTab
            val isPrimeTab = tab == GroveTab.PRIME
            val activeColor = if (isPrimeTab) AmberGlow else EmeraldMint
            val inactiveColor = if (isPrimeTab) AmberGlow.copy(alpha = 0.72f) else TextSecondary
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (selected) activeColor.copy(alpha = 0.2f) else Color.Transparent)
                    .clickable { onSelectTab(tab) }
                    .padding(vertical = 10.dp)
                    .testTag("nav_rail_${tab.route}"),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                    contentDescription = tab.label,
                    tint = if (selected) activeColor else inactiveColor,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = tab.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) activeColor else inactiveColor,
                    maxLines = 1
                )
            }
        }
    }
}
