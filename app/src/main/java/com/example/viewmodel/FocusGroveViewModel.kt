package com.example.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.FocusGroveDataSource
import com.example.data.model.AdminRecord
import com.example.data.model.Announcement
import com.example.data.model.BlockedAppRule
import com.example.data.model.FocusSession
import com.example.data.model.PaymentRequest
import com.example.data.model.StudyCatalog
import com.example.data.model.StudyGoal
import com.example.data.model.StudyScheduleItem
import com.example.data.model.SubscriptionConfig
import com.example.data.model.TreeSpecies
import com.example.data.model.UserProfile
import com.example.system.FocusAmbientAudioEngine
import com.example.system.FocusSoundscape
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class FocusPhase {
    IDLE,
    RUNNING,
    GROWN_CELEBRATION,
    WITHERED_ALERT
}

data class FocusTimerUiState(
    val phase: FocusPhase = FocusPhase.IDLE,
    val plannedMinutes: Int = 25,
    val totalSeconds: Int = 25 * 60,
    val remainingSeconds: Int = 25 * 60,
    val subject: String = "Mathematics",
    val linkedGoalId: String? = null,
    val selectedSpecies: TreeSpecies = TreeSpecies.EMERALD_PINE,
    val selectedSoundscape: FocusSoundscape = FocusSoundscape.SILENT,
    val soundscapeVolume: Float = 0.78f,
    val isSoundPlaying: Boolean = false,
    val isPrimeSession: Boolean = false,
    val strictModeEnabled: Boolean = true,
    val hardLockEnabled: Boolean = false,
    val pinScreenOnFocus: Boolean = false,
    val sessionStartedAtMs: Long = 0L,
    val sessionEndEpochMs: Long = 0L,
    val backgroundedAtMs: Long? = null,
    val witherReason: String? = null,
    val lastCoinsEarned: Int = 0,
    val lastPrimeBonusCoins: Int = 0,
    val lastFocusedMinutes: Int = 0,
    val activeShieldCount: Int = 0,
    val sessionBlockedAttempts: Int = 0,
    val lastBlockedAppName: String? = null
) {
    val progress: Float
        get() = if (totalSeconds <= 0) 0f
        else ((totalSeconds - remainingSeconds).toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f)

    val growthStageLabel: String
        get() = when {
            phase == FocusPhase.WITHERED_ALERT -> "Withered Tree"
            phase == FocusPhase.GROWN_CELEBRATION -> "Full Sanctuary Bloom!"
            phase == FocusPhase.IDLE -> "Ready to Plant"
            progress < 0.20f -> "Stage 1 · Awakening Seed"
            progress < 0.45f -> "Stage 2 · Tender Sprout"
            progress < 0.72f -> "Stage 3 · Leafy Sapling"
            progress < 0.95f -> "Stage 4 · Rising Canopy"
            else -> "Stage 5 · Radiant Bloom"
        }
}

@OptIn(ExperimentalCoroutinesApi::class)
class FocusGroveViewModel(
    private val repository: FocusGroveDataSource,
    private val currentUserId: String,
    private val currentUserEmail: String? = null,
    private val currentUserEmailVerified: Boolean = false
) : ViewModel() {

    private val retryTrigger = MutableStateFlow(0)

    fun retrySync() {
        retryTrigger.update { it + 1 }
    }

    private fun <T> observeAsUiState(
        tag: String,
        errorLabel: String,
        source: () -> Flow<T>
    ): StateFlow<UiState<T>> =
        retryTrigger.flatMapLatest {
            source()
                .map<T, UiState<T>> { UiState.Success(it) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val rootError = firestoreError ?: error
                    Log.w(tag, errorLabel, rootError)
                    emit(UiState.Error(rootError.message ?: errorLabel))
                }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(
                stopTimeoutMillis = STOP_TIMEOUT_MILLIS,
                replayExpirationMillis = 0L
            ),
            initialValue = UiState.Loading
        )

    private val isBootstrappedOwnerAdmin: Boolean =
        currentUserEmail?.equals(OWNER_ADMIN_EMAIL, ignoreCase = true) == true && currentUserEmailVerified

    val isAdmin: StateFlow<Boolean> =
        if (isBootstrappedOwnerAdmin) {
            MutableStateFlow(true).asStateFlow()
        } else {
            retryTrigger.flatMapLatest {
                repository.observeHasAdminRecord(currentUserId)
                    .catch { emit(false) }
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(
                    stopTimeoutMillis = STOP_TIMEOUT_MILLIS,
                    replayExpirationMillis = 0L
                ),
                initialValue = false
            )
        }

    val profileState: StateFlow<UiState<UserProfile?>> =
        observeAsUiState(TAG, "Failed to load student profile") {
            repository.observeUserProfile(currentUserId)
        }

    val schedulesState: StateFlow<UiState<List<StudyScheduleItem>>> =
        observeAsUiState(TAG, "Failed to load study schedule") {
            repository.observeSchedules(currentUserId)
        }

    val goalsState: StateFlow<UiState<List<StudyGoal>>> =
        observeAsUiState(TAG, "Failed to load study goals") {
            repository.observeGoals(currentUserId)
        }

    val sessionsState: StateFlow<UiState<List<FocusSession>>> =
        observeAsUiState(TAG, "Failed to load focus forest") {
            repository.observeFocusSessions(currentUserId)
        }

    val blockedAppsState: StateFlow<UiState<List<BlockedAppRule>>> =
        observeAsUiState(TAG, "Failed to load distraction shield rules") {
            repository.observeBlockedApps(currentUserId)
        }

    val activeAnnouncementsState: StateFlow<UiState<List<Announcement>>> =
        observeAsUiState(TAG, "Failed to load study notices") {
            repository.observeActiveAnnouncements()
        }

    val subscriptionConfigState: StateFlow<SubscriptionConfig> =
        retryTrigger.flatMapLatest {
            repository.observeSubscriptionConfig()
                .catch { emit(SubscriptionConfig()) }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(
                stopTimeoutMillis = STOP_TIMEOUT_MILLIS,
                replayExpirationMillis = 0L
            ),
            initialValue = SubscriptionConfig()
        )

    val myPaymentRequestsState: StateFlow<UiState<List<PaymentRequest>>> =
        observeAsUiState(TAG, "Failed to load payment history") {
            repository.observeMyPaymentRequests(currentUserId)
        }

    // Admin-only streams: only attach Firestore listeners when verified admin is signed in!
    val adminStudentsState: StateFlow<UiState<List<UserProfile>>> =
        observeAsUiState(TAG, "Failed to load registered students") {
            isAdmin.flatMapLatest { admin ->
                if (admin) repository.observeAllStudents() else flowOf(emptyList())
            }
        }

    val adminAnnouncementsState: StateFlow<UiState<List<Announcement>>> =
        observeAsUiState(TAG, "Failed to load all announcements") {
            isAdmin.flatMapLatest { admin ->
                if (admin) repository.observeAllAnnouncements() else flowOf(emptyList())
            }
        }

    val adminRecordsState: StateFlow<UiState<List<AdminRecord>>> =
        observeAsUiState(TAG, "Failed to load admin records") {
            isAdmin.flatMapLatest { admin ->
                if (admin) repository.observeAdminRecords() else flowOf(emptyList())
            }
        }

    val adminPaymentRequestsState: StateFlow<UiState<List<PaymentRequest>>> =
        observeAsUiState(TAG, "Failed to load student UPI payment requests") {
            isAdmin.flatMapLatest { admin ->
                if (admin) repository.observeAllPaymentRequests() else flowOf(emptyList())
            }
        }

    private val _timerState = MutableStateFlow(FocusTimerUiState())
    val timerState: StateFlow<FocusTimerUiState> = _timerState.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _isSavingOnboarding = MutableStateFlow(false)
    val isSavingOnboarding: StateFlow<Boolean> = _isSavingOnboarding.asStateFlow()

    private var timerJob: Job? = null

    init {
        viewModelScope.launch {
            FocusAmbientAudioEngine.isPlaying.collect { playing ->
                _timerState.update { it.copy(isSoundPlaying = playing) }
            }
        }
        viewModelScope.launch {
            FocusAmbientAudioEngine.volume.collect { vol ->
                _timerState.update { it.copy(soundscapeVolume = vol) }
            }
        }
    }

    fun syncTimerPreferencesFromProfile(speciesKey: String, strictMode: Boolean) {
        _timerState.update { cur ->
            if (cur.phase == FocusPhase.IDLE) {
                cur.copy(
                    selectedSpecies = TreeSpecies.fromKey(speciesKey),
                    strictModeEnabled = strictMode
                )
            } else cur
        }
    }

    fun syncProfileEmailIfMissing(profile: UserProfile) {
        val email = currentUserEmail?.trim().orEmpty()
        if (email.isNotBlank() && !profile.email.equals(email, ignoreCase = true)) {
            viewModelScope.launch {
                repository.syncUserEmail(currentUserId, email)
            }
        }
    }

    fun prepareForSignOut() {
        timerJob?.cancel()
        timerJob = null
        FocusAmbientAudioEngine.stop()
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun showMessage(msg: String) {
        _statusBanner.value = msg
    }

    // --- ONBOARDING (REGAIN-STYLE QUESTIONNAIRE) ---

    fun completeOnboarding(
        displayName: String,
        studyTrack: String,
        dailyDistractionHours: Int,
        dailyStudyTargetMinutes: Int,
        preferredStudyTime: String,
        selectedDistractingPackages: Set<String>
    ) {
        viewModelScope.launch {
            _isSavingOnboarding.value = true
            val existingProfile = (profileState.value as? UiState.Success)?.data
            val profileRes = repository.saveOnboardingProfile(
                userId = currentUserId,
                email = currentUserEmail.orEmpty(),
                displayName = displayName,
                studyTrack = studyTrack,
                dailyDistractionHours = dailyDistractionHours,
                dailyStudyTargetMinutes = dailyStudyTargetMinutes,
                preferredStudyTime = preferredStudyTime,
                existingProfile = existingProfile
            )

            if (profileRes.isFailure) {
                _isSavingOnboarding.value = false
                _statusBanner.value = "Could not save profile: ${profileRes.exceptionOrNull()?.localizedMessage ?: "Try again"}"
                return@launch
            }

            // Seed chosen distracting apps into the Shield list if none exist yet
            val existingApps = (blockedAppsState.value as? UiState.Success)?.data.orEmpty()
            val existingPkgs = existingApps.map { it.packageName }.toSet()
            val toSeed = StudyCatalog.popularDistractingApps.filter {
                it.packageName in selectedDistractingPackages && it.packageName !in existingPkgs
            }
            for (preset in toSeed) {
                repository.addBlockedAppRule(
                    userId = currentUserId,
                    rule = BlockedAppRule(
                        packageName = preset.packageName,
                        appName = preset.appName,
                        category = preset.category,
                        blockDuringFocus = true,
                        dailyLimitMinutes = preset.defaultLimitMinutes,
                        blockedCount = 0
                    )
                )
            }

            // Seed one tailored weekly study goal if user has none yet
            val existingGoals = (goalsState.value as? UiState.Success)?.data.orEmpty()
            if (existingGoals.isEmpty()) {
                val weeklyTarget = (dailyStudyTargetMinutes * 5).coerceIn(60, 60_000)
                val deadlineMs = System.currentTimeMillis() + 7L * 86_400_000L
                repository.addGoal(
                    userId = currentUserId,
                    goal = StudyGoal(
                        title = "Weekly $studyTrack Focus Target",
                        subject = "Exam Prep",
                        targetMinutes = weeklyTarget,
                        completedMinutes = 0,
                        targetSessions = (weeklyTarget / 25).coerceAtLeast(3),
                        completedSessions = 0,
                        deadlineEpochMs = deadlineMs,
                        colorHex = "#34E8A3",
                        status = "active"
                    )
                )
            }

            _isSavingOnboarding.value = false
            _statusBanner.value = "Focus plan ready! Plant your first tree."
        }
    }

    // --- FOCUS TIMER & VIRTUAL TREE CONTROLS ---

    fun setPlannedMinutes(minutes: Int) {
        val clamped = minutes.coerceIn(1, 180)
        _timerState.update {
            if (it.phase == FocusPhase.IDLE) {
                it.copy(
                    plannedMinutes = clamped,
                    totalSeconds = clamped * 60,
                    remainingSeconds = clamped * 60
                )
            } else it
        }
    }

    fun setFocusSubject(subject: String) {
        _timerState.update { it.copy(subject = subject) }
    }

    fun setLinkedGoal(goalId: String?) {
        _timerState.update { it.copy(linkedGoalId = goalId) }
    }

    fun setStrictMode(enabled: Boolean) {
        _timerState.update { it.copy(strictModeEnabled = enabled) }
        viewModelScope.launch {
            repository.updateStrictMode(currentUserId, enabled)
        }
    }

    fun setHardLockEnabled(enabled: Boolean) {
        _timerState.update { it.copy(hardLockEnabled = enabled) }
    }

    fun setPinScreenOnFocus(enabled: Boolean) {
        _timerState.update { it.copy(pinScreenOnFocus = enabled) }
    }

    fun prepareSessionFromSchedule(item: StudyScheduleItem) {
        if (_timerState.value.phase == FocusPhase.RUNNING) {
            _statusBanner.value = "Finish or end your current focus tree before starting another."
            return
        }
        val clamped = item.durationMinutes.coerceIn(5, 180)
        _timerState.update {
            it.copy(
                phase = FocusPhase.IDLE,
                plannedMinutes = clamped,
                totalSeconds = clamped * 60,
                remainingSeconds = clamped * 60,
                subject = item.subject
            )
        }
    }

    fun selectOrUnlockSpecies(species: TreeSpecies, hasProAccess: Boolean = false) {
        val profile = (profileState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            val res = repository.selectOrUnlockTreeSpecies(currentUserId, species, profile, hasProAccess)
            if (res.isSuccess) {
                _timerState.update { it.copy(selectedSpecies = species) }
                val unlockedBefore = profile.unlockedSpecies.contains(species.key)
                if (!unlockedBefore && !hasProAccess) {
                    _statusBanner.value = "Unlocked ${species.displayName}!"
                }
            } else {
                _statusBanner.value = res.exceptionOrNull()?.message ?: "Unable to select tree species"
            }
        }
    }

    fun setSoundscape(soundscape: FocusSoundscape, hasProAccess: Boolean, context: Context? = null) {
        if (soundscape.isPrimeOnly && !hasProAccess) {
            _statusBanner.value = "${soundscape.label} is a Prime soundscape — Soft Rain is free or unlock Prime via UPI!"
            return
        }
        _timerState.update { it.copy(selectedSoundscape = soundscape) }
        if (soundscape == FocusSoundscape.SILENT) {
            FocusAmbientAudioEngine.stop()
        } else {
            // Instant live audio playback in both IDLE (preview) and RUNNING (focus) modes!
            FocusAmbientAudioEngine.start(
                soundscape = soundscape,
                context = context,
                initialVolume = _timerState.value.soundscapeVolume
            )
        }
    }

    fun toggleSoundPlayback(hasProAccess: Boolean, context: Context? = null) {
        val state = _timerState.value
        if (FocusAmbientAudioEngine.isPlaying.value) {
            FocusAmbientAudioEngine.stop()
            return
        }
        val target = when {
            state.selectedSoundscape == FocusSoundscape.SILENT -> FocusSoundscape.SOFT_RAIN
            state.selectedSoundscape.isPrimeOnly && !hasProAccess -> FocusSoundscape.SOFT_RAIN
            else -> state.selectedSoundscape
        }
        _timerState.update { it.copy(selectedSoundscape = target) }
        FocusAmbientAudioEngine.start(
            soundscape = target,
            context = context,
            initialVolume = state.soundscapeVolume
        )
    }

    fun setSoundVolume(volume: Float) {
        val clamped = volume.coerceIn(0.05f, 1.0f)
        _timerState.update { it.copy(soundscapeVolume = clamped) }
        FocusAmbientAudioEngine.setVolume(clamped)
    }

    fun startFocusSession(
        hardLockActive: Boolean = _timerState.value.hardLockEnabled,
        isPrime: Boolean = false,
        context: Context? = null,
        onCompleteCallback: ((speciesName: String, minutes: Int, coins: Int) -> Unit)? = null
    ): Pair<Long, Long> {
        val current = _timerState.value
        if (current.phase == FocusPhase.RUNNING) {
            return current.sessionStartedAtMs to current.sessionEndEpochMs
        }

        val blockedCount = (blockedAppsState.value as? UiState.Success)?.data
            ?.count { it.blockDuringFocus } ?: 0
        val effectiveSound = if (isPrime || !current.selectedSoundscape.isPrimeOnly) {
            current.selectedSoundscape
        } else {
            FocusSoundscape.SILENT
        }
        val totalSecs = current.plannedMinutes * 60
        val startMs = System.currentTimeMillis()
        val endMs = startMs + totalSecs * 1000L

        _timerState.update {
            it.copy(
                phase = FocusPhase.RUNNING,
                totalSeconds = totalSecs,
                remainingSeconds = totalSecs,
                hardLockEnabled = hardLockActive,
                isPrimeSession = isPrime,
                selectedSoundscape = effectiveSound,
                sessionStartedAtMs = startMs,
                sessionEndEpochMs = endMs,
                backgroundedAtMs = null,
                witherReason = null,
                lastPrimeBonusCoins = 0,
                activeShieldCount = blockedCount,
                sessionBlockedAttempts = 0,
                lastBlockedAppName = null
            )
        }

        if (effectiveSound != FocusSoundscape.SILENT) {
            FocusAmbientAudioEngine.start(
                soundscape = effectiveSound,
                context = context,
                initialVolume = current.soundscapeVolume
            )
        } else {
            FocusAmbientAudioEngine.stop()
        }
        launchCountdownLoop(endMs = endMs, onCompleteCallback = onCompleteCallback)
        return startMs to endMs
    }

    fun restoreRunningSessionFromStore(
        sessionStartedAtMs: Long,
        sessionEndEpochMs: Long,
        totalDurationSeconds: Int,
        subject: String,
        speciesKey: String,
        hardLockEnabled: Boolean,
        blockedAppsCount: Int,
        sessionBlockAttempts: Int,
        lastBlockedAppName: String?,
        onCompleteCallback: ((speciesName: String, minutes: Int, coins: Int) -> Unit)? = null
    ) {
        if (_timerState.value.phase == FocusPhase.RUNNING) return
        val remaining = ((sessionEndEpochMs - System.currentTimeMillis() + 999L) / 1000L)
            .toInt()
            .coerceAtLeast(0)
        if (remaining <= 0) return

        val plannedMins = (totalDurationSeconds / 60).coerceIn(1, 180)
        _timerState.update {
            it.copy(
                phase = FocusPhase.RUNNING,
                plannedMinutes = plannedMins,
                totalSeconds = totalDurationSeconds.coerceAtLeast(remaining),
                remainingSeconds = remaining,
                subject = subject,
                selectedSpecies = TreeSpecies.fromKey(speciesKey),
                hardLockEnabled = hardLockEnabled,
                sessionStartedAtMs = sessionStartedAtMs,
                sessionEndEpochMs = sessionEndEpochMs,
                backgroundedAtMs = null,
                witherReason = null,
                activeShieldCount = blockedAppsCount,
                sessionBlockedAttempts = sessionBlockAttempts,
                lastBlockedAppName = lastBlockedAppName
            )
        }
        launchCountdownLoop(endMs = sessionEndEpochMs, onCompleteCallback = onCompleteCallback)
    }

    fun syncBlockedAttemptStats(attempts: Int, lastBlockedAppName: String?) {
        _timerState.update { cur ->
            if (cur.phase == FocusPhase.RUNNING) {
                cur.copy(
                    sessionBlockedAttempts = maxOf(cur.sessionBlockedAttempts, attempts),
                    lastBlockedAppName = lastBlockedAppName ?: cur.lastBlockedAppName
                )
            } else cur
        }
    }

    fun syncPendingBlockedCountsToFirestore(countsByPackage: Map<String, Int>) {
        if (countsByPackage.isEmpty()) return
        val rules = (blockedAppsState.value as? UiState.Success)?.data.orEmpty()
        val profile = (profileState.value as? UiState.Success)?.data
        val totalAdded = countsByPackage.values.sum()
        val blockedNames = mutableListOf<String>()

        viewModelScope.launch {
            countsByPackage.forEach { (pkg, delta) ->
                val rule = rules.firstOrNull { it.packageName == pkg }
                if (rule != null) {
                    blockedNames.add(rule.appName)
                    repository.incrementAppBlockedCount(currentUserId, rule.id, rule.blockedCount + delta)
                }
            }
            if (profile != null && totalAdded > 0) {
                repository.updateProfileStatsAfterSession(
                    userId = currentUserId,
                    profile = profile,
                    addedCoins = 0,
                    addedFocusMinutes = 0,
                    newCurrentStreak = profile.currentStreak,
                    addedDistractionsBlocked = totalAdded
                )
            }
            if (blockedNames.isNotEmpty()) {
                _statusBanner.value = "APP BLOCKED: ${blockedNames.first()} stays locked until Study Mode ends!"
            }
        }
    }

    private fun launchCountdownLoop(
        endMs: Long,
        onCompleteCallback: ((speciesName: String, minutes: Int, coins: Int) -> Unit)?
    ) {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                delay(500L)
                val state = _timerState.value
                if (state.phase != FocusPhase.RUNNING) break

                // If Hard Study Lock is OFF and no app-blocker shield is locking, check strict 10s leave grace
                val bgAt = state.backgroundedAtMs
                if (state.strictModeEnabled && !state.hardLockEnabled && state.activeShieldCount == 0 && bgAt != null) {
                    val awaySecs = ((System.currentTimeMillis() - bgAt) / 1000L).toInt()
                    if (awaySecs >= STRICT_LEAVE_GRACE_SECONDS) {
                        witherActiveTree(
                            reason = "Left FocusGrove for ${awaySecs}s while Deep Focus Shield was active."
                        )
                        break
                    }
                }

                val remaining = ((endMs - System.currentTimeMillis() + 999L) / 1000L).toInt().coerceAtLeast(0)
                _timerState.update { it.copy(remainingSeconds = remaining) }

                if (remaining <= 0) {
                    completeActiveTree(onCompleteCallback)
                    break
                }
            }
        }
    }

    /**
     * Called from MainActivity lifecycle ON_STOP when student navigates away from FocusGrove.
     * Returns true if a strict-mode focus session is active (so caller can fire urgent warning notification).
     */
    fun onAppBackgrounded(): Boolean {
        val state = _timerState.value
        if (state.phase == FocusPhase.RUNNING && state.strictModeEnabled) {
            if (state.backgroundedAtMs == null) {
                _timerState.update { it.copy(backgroundedAtMs = System.currentTimeMillis()) }
            }
            return true
        }
        return false
    }

    /**
     * Called from MainActivity lifecycle ON_RESUME when student returns to FocusGrove.
     * When Study Mode App Blocker is active, blocked-app attempts are intercepted and logged
     * WITHOUT ending or unlocking Study Mode early.
     */
    fun onAppForegrounded(detectedBlockedAppName: String? = null, detectedBlockedRuleId: String? = null) {
        val state = _timerState.value
        if (state.phase != FocusPhase.RUNNING || !state.strictModeEnabled) return
        val bgAt = state.backgroundedAtMs ?: return

        val awaySecs = ((System.currentTimeMillis() - bgAt) / 1000L).toInt()
        _timerState.update { it.copy(backgroundedAtMs = null) }

        if (detectedBlockedAppName != null) {
            // Keep Study Mode running and app blocked until 00:00!
            _statusBanner.value = "Blocked $detectedBlockedAppName! Finish your study timer to unlock it."
        } else if (!state.hardLockEnabled && state.activeShieldCount == 0 && awaySecs >= STRICT_LEAVE_GRACE_SECONDS) {
            witherActiveTree(
                reason = "Left FocusGrove for ${awaySecs}s during strict focus. Your tree withered."
            )
        } else if (awaySecs >= 2) {
            _statusBanner.value = "Welcome back — your ${state.selectedSpecies.displayName} is still growing!"
        }
    }

    fun giveUpActiveSession() {
        val state = _timerState.value
        if (state.phase != FocusPhase.RUNNING) return
        if (state.hardLockEnabled) {
            _statusBanner.value = "Hard Study Lock is ON — finish your timer to unlock apps!"
            return
        }
        witherActiveTree("You ended the study session early before your tree finished growing.")
    }

    fun resetTimerToIdle() {
        timerJob?.cancel()
        FocusAmbientAudioEngine.stop()
        val planned = _timerState.value.plannedMinutes
        _timerState.update {
            it.copy(
                phase = FocusPhase.IDLE,
                totalSeconds = planned * 60,
                remainingSeconds = planned * 60,
                backgroundedAtMs = null,
                witherReason = null
            )
        }
    }

    private fun witherActiveTree(reason: String) {
        timerJob?.cancel()
        FocusAmbientAudioEngine.stop()
        val state = _timerState.value
        val elapsedSecs = (state.totalSeconds - state.remainingSeconds).coerceAtLeast(0)
        val actualMins = (elapsedSecs / 60).coerceIn(0, state.plannedMinutes)

        _timerState.update {
            it.copy(
                phase = FocusPhase.WITHERED_ALERT,
                backgroundedAtMs = null,
                witherReason = reason,
                lastCoinsEarned = 0,
                lastPrimeBonusCoins = 0,
                lastFocusedMinutes = actualMins
            )
        }

        viewModelScope.launch {
            repository.recordFocusSession(
                userId = currentUserId,
                session = FocusSession(
                    subject = state.subject,
                    goalId = state.linkedGoalId,
                    treeSpecies = state.selectedSpecies.key,
                    plannedMinutes = state.plannedMinutes,
                    actualMinutes = actualMins,
                    status = "withered",
                    coinsEarned = 0,
                    strictModeUsed = state.strictModeEnabled,
                    blockedAppsCount = state.activeShieldCount
                )
            )
        }
    }

    private suspend fun completeActiveTree(
        onCompleteCallback: ((speciesName: String, minutes: Int, coins: Int) -> Unit)?
    ) {
        FocusAmbientAudioEngine.stop()
        val state = _timerState.value
        val profile = (profileState.value as? UiState.Success)?.data
        val sessions = (sessionsState.value as? UiState.Success)?.data.orEmpty()
        val alreadyFocusedToday = sessions.any { s ->
            s.status == "grown" && isSameDay(s.createdAt?.toDate()?.time ?: 0L, System.currentTimeMillis())
        }

        val isPrimeReward = state.isPrimeSession || (profile?.isProActive() == true) || isAdmin.value
        val baseCoins = state.plannedMinutes.coerceAtLeast(5)
        val primeMultiplierBonus = if (isPrimeReward) baseCoins else 0
        val dailyPrimeStreakBonus = if (isPrimeReward && !alreadyFocusedToday) 25 else 0
        val coinsEarned = (baseCoins + primeMultiplierBonus + dailyPrimeStreakBonus).coerceIn(5, 500)
        val primeExtraTotal = (coinsEarned - baseCoins).coerceAtLeast(0)
        val blockedSaved = if (state.strictModeEnabled) state.activeShieldCount.coerceAtLeast(1) else 0

        _timerState.update {
            it.copy(
                phase = FocusPhase.GROWN_CELEBRATION,
                remainingSeconds = 0,
                backgroundedAtMs = null,
                witherReason = null,
                lastCoinsEarned = coinsEarned,
                lastPrimeBonusCoins = primeExtraTotal,
                lastFocusedMinutes = state.plannedMinutes
            )
        }

        onCompleteCallback?.invoke(
            state.selectedSpecies.displayName,
            state.plannedMinutes,
            coinsEarned
        )

        // 1. Record grown tree in Virtual Forest
        repository.recordFocusSession(
            userId = currentUserId,
            session = FocusSession(
                subject = state.subject,
                goalId = state.linkedGoalId,
                treeSpecies = state.selectedSpecies.key,
                plannedMinutes = state.plannedMinutes,
                actualMinutes = state.plannedMinutes,
                status = "grown",
                coinsEarned = coinsEarned,
                strictModeUsed = state.strictModeEnabled,
                blockedAppsCount = state.activeShieldCount
            )
        )

        // 2. Update UserProfile wallet, streak, and total minutes
        if (profile != null) {
            val nextStreak = if (alreadyFocusedToday) maxOf(profile.currentStreak, 1) else profile.currentStreak + 1
            repository.updateProfileStatsAfterSession(
                userId = currentUserId,
                profile = profile,
                addedCoins = coinsEarned,
                addedFocusMinutes = state.plannedMinutes,
                newCurrentStreak = nextStreak,
                addedDistractionsBlocked = blockedSaved
            )
        }

        // 3. Auto-advance linked StudyGoal if chosen
        val linkedId = state.linkedGoalId
        if (!linkedId.isNullOrBlank()) {
            val goal = (goalsState.value as? UiState.Success)?.data?.firstOrNull { it.id == linkedId }
            if (goal != null) {
                repository.logGoalProgress(
                    userId = currentUserId,
                    goal = goal,
                    addedMinutes = state.plannedMinutes,
                    addedSessions = 1
                )
            }
        }
    }

    // --- SCHEDULE ACTIONS ---

    fun addScheduleItem(
        subject: String,
        topic: String,
        dayOfWeek: Int,
        startMinutesOfDay: Int,
        durationMinutes: Int,
        colorHex: String,
        reminderEnabled: Boolean,
        reminderOffsetMinutes: Int,
        notes: String,
        onCreated: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = repository.addScheduleItem(
                userId = currentUserId,
                item = StudyScheduleItem(
                    subject = subject,
                    topic = topic,
                    dayOfWeek = dayOfWeek,
                    startMinutesOfDay = startMinutesOfDay,
                    durationMinutes = durationMinutes,
                    colorHex = colorHex,
                    reminderEnabled = reminderEnabled,
                    reminderOffsetMinutes = reminderOffsetMinutes,
                    completed = false,
                    notes = notes
                )
            )
            res.onSuccess { id ->
                onCreated(id)
                _statusBanner.value = "Added $subject to your schedule"
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Failed to add schedule block"
            }
        }
    }

    fun toggleScheduleCompleted(item: StudyScheduleItem) {
        viewModelScope.launch {
            repository.toggleScheduleCompleted(currentUserId, item.id, !item.completed)
        }
    }

    fun toggleScheduleReminder(item: StudyScheduleItem, onChanged: (Boolean) -> Unit = {}) {
        val next = !item.reminderEnabled
        viewModelScope.launch {
            val res = repository.toggleScheduleReminder(currentUserId, item.id, next, item.reminderOffsetMinutes)
            if (res.isSuccess) {
                onChanged(next)
                _statusBanner.value = if (next) "Reminder enabled (${item.reminderOffsetMinutes}m before)" else "Reminder paused"
            }
        }
    }

    fun deleteScheduleItem(scheduleId: String, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            val res = repository.deleteScheduleItem(currentUserId, scheduleId)
            if (res.isSuccess) {
                onDeleted()
                _statusBanner.value = "Removed study block"
            }
        }
    }

    // --- GOAL ACTIONS ---

    fun addGoal(
        title: String,
        subject: String,
        targetMinutes: Int,
        targetSessions: Int,
        daysUntilDeadline: Int,
        colorHex: String
    ) {
        viewModelScope.launch {
            val deadlineMs = System.currentTimeMillis() + daysUntilDeadline.coerceIn(1, 365) * 86_400_000L
            val res = repository.addGoal(
                userId = currentUserId,
                goal = StudyGoal(
                    title = title,
                    subject = subject,
                    targetMinutes = targetMinutes,
                    completedMinutes = 0,
                    targetSessions = targetSessions,
                    completedSessions = 0,
                    deadlineEpochMs = deadlineMs,
                    colorHex = colorHex,
                    status = "active"
                )
            )
            res.onSuccess {
                _statusBanner.value = "Goal created: $title"
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Failed to save goal"
            }
        }
    }

    fun logQuickGoalProgress(goal: StudyGoal, addedMinutes: Int = 25) {
        viewModelScope.launch {
            val res = repository.logGoalProgress(currentUserId, goal, addedMinutes, 1)
            if (res.isSuccess) {
                _statusBanner.value = "+${addedMinutes}m logged toward ${goal.title}"
            }
        }
    }

    fun deleteGoal(goalId: String) {
        viewModelScope.launch {
            repository.deleteGoal(currentUserId, goalId)
        }
    }

    // --- DISTRACTION SHIELD (REGAIN-STYLE) ACTIONS ---

    fun toggleOrAddBlockedApp(
        packageName: String,
        appName: String,
        category: String,
        defaultLimitMinutes: Int = 30
    ) {
        val currentRules = (blockedAppsState.value as? UiState.Success)?.data.orEmpty()
        val existing = currentRules.firstOrNull { it.packageName == packageName }
        viewModelScope.launch {
            if (existing != null) {
                repository.updateBlockedAppRule(
                    userId = currentUserId,
                    ruleId = existing.id,
                    blockDuringFocus = !existing.blockDuringFocus,
                    dailyLimitMinutes = existing.dailyLimitMinutes
                )
            } else {
                repository.addBlockedAppRule(
                    userId = currentUserId,
                    rule = BlockedAppRule(
                        packageName = packageName,
                        appName = appName,
                        category = category,
                        blockDuringFocus = true,
                        dailyLimitMinutes = defaultLimitMinutes,
                        blockedCount = 0
                    )
                )
            }
        }
    }

    fun updateBlockedAppLimit(rule: BlockedAppRule, newLimitMinutes: Int) {
        viewModelScope.launch {
            repository.updateBlockedAppRule(
                userId = currentUserId,
                ruleId = rule.id,
                blockDuringFocus = rule.blockDuringFocus,
                dailyLimitMinutes = newLimitMinutes
            )
        }
    }

    fun deleteBlockedAppRule(ruleId: String) {
        viewModelScope.launch {
            repository.deleteBlockedAppRule(currentUserId, ruleId)
        }
    }

    fun recordShieldInterventionPreview(rule: BlockedAppRule) {
        val profile = (profileState.value as? UiState.Success)?.data
        viewModelScope.launch {
            repository.incrementAppBlockedCount(currentUserId, rule.id, rule.blockedCount + 1)
            if (profile != null) {
                repository.updateProfileStatsAfterSession(
                    userId = currentUserId,
                    profile = profile,
                    addedCoins = 0,
                    addedFocusMinutes = 0,
                    newCurrentStreak = profile.currentStreak,
                    addedDistractionsBlocked = 1
                )
            }
            _statusBanner.value = "Shield held strong! Resisted ${rule.appName}."
        }
    }

    // --- ADMIN PANEL ACTIONS ---

    fun adminAwardCoins(student: UserProfile, deltaCoins: Int) {
        viewModelScope.launch {
            val res = repository.adminAwardStudentCoins(student, deltaCoins)
            if (res.isSuccess) {
                _statusBanner.value = "Awarded +$deltaCoins Focus Coins to ${student.displayName}"
            } else {
                _statusBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to award coins"
            }
        }
    }

    fun adminToggleStudentStrictMode(student: UserProfile) {
        viewModelScope.launch {
            val res = repository.adminToggleStudentStrictMode(student)
            if (res.isSuccess) {
                val stateLabel = if (!student.strictMode) "enabled" else "paused"
                _statusBanner.value = "Strict Shield $stateLabel for ${student.displayName}"
            }
        }
    }

    fun publishAnnouncement(title: String, message: String, category: String) {
        viewModelScope.launch {
            val res = repository.publishAnnouncement(title, message, category)
            if (res.isSuccess) {
                _statusBanner.value = "Announcement published live to all students!"
            } else {
                _statusBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to publish announcement"
            }
        }
    }

    fun toggleAnnouncementActive(announcement: Announcement) {
        viewModelScope.launch {
            repository.toggleAnnouncementActive(announcement.id, !announcement.active)
        }
    }

    fun deleteAnnouncement(announcementId: String) {
        viewModelScope.launch {
            val res = repository.deleteAnnouncement(announcementId)
            if (res.isSuccess) {
                _statusBanner.value = "Announcement removed"
            }
        }
    }

    fun grantAdminAccess(targetUid: String, email: String) {
        viewModelScope.launch {
            val res = repository.grantAdminRecord(targetUid, email)
            if (res.isSuccess) {
                _statusBanner.value = "Admin access granted to $email"
            } else {
                _statusBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to grant admin"
            }
        }
    }

    fun revokeAdminAccess(targetUid: String) {
        viewModelScope.launch {
            val res = repository.revokeAdminRecord(targetUid)
            if (res.isSuccess) {
                _statusBanner.value = "Admin access revoked"
            }
        }
    }

    // --- DIRECT UPI SUBSCRIPTION ACTIONS (STUDENT & ADMIN) ---

    fun submitUpiPaymentRequest(
        planKey: String,
        durationDays: Int,
        amountInr: Int,
        utrNumber: String,
        upiIdPaidTo: String
    ) {
        val profile = (profileState.value as? UiState.Success)?.data
        val studentName = profile?.displayName?.ifBlank { "Student" } ?: "Student"
        val studentEmail = currentUserEmail.orEmpty()
        viewModelScope.launch {
            val res = repository.submitUpiPaymentRequest(
                userId = currentUserId,
                studentName = studentName,
                studentEmail = studentEmail,
                planKey = planKey,
                durationDays = durationDays,
                amountInr = amountInr,
                utrNumber = utrNumber,
                upiIdPaidTo = upiIdPaidTo
            )
            if (res.isSuccess) {
                _statusBanner.value = "Payment proof submitted! All Pro sections will unlock automatically once Admin approves."
            } else {
                _statusBanner.value = res.exceptionOrNull()?.message ?: "Failed to submit UPI proof"
            }
        }
    }

    fun adminSaveSubscriptionConfig(config: SubscriptionConfig) {
        viewModelScope.launch {
            val res = repository.adminSaveSubscriptionConfig(config)
            if (res.isSuccess) {
                _statusBanner.value = "Saved UPI ID & Subscription Plans live!"
            } else {
                _statusBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to save UPI config"
            }
        }
    }

    fun adminApprovePaymentRequest(request: PaymentRequest) {
        viewModelScope.launch {
            val res = repository.adminApprovePaymentRequest(request)
            if (res.isSuccess) {
                _statusBanner.value = "Approved ₹${request.amountInr} · Pro unlocked for ${request.studentName}!"
            } else {
                _statusBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to approve payment"
            }
        }
    }

    fun adminRejectPaymentRequest(request: PaymentRequest, reason: String) {
        viewModelScope.launch {
            val res = repository.adminRejectPaymentRequest(request.id, reason)
            if (res.isSuccess) {
                _statusBanner.value = "Marked payment from ${request.studentName} as rejected"
            }
        }
    }

    fun adminGrantProSubscription(student: UserProfile, planKey: String, durationDays: Int) {
        val targetUid = student.userId.ifBlank { student.id }
        viewModelScope.launch {
            val res = repository.adminSetStudentSubscription(targetUid, "pro", planKey, durationDays)
            if (res.isSuccess) {
                _statusBanner.value = "Pro unlocked (${durationDays}d) for ${student.displayName}!"
            } else {
                _statusBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to activate Pro"
            }
        }
    }

    fun adminRevokeProSubscription(student: UserProfile) {
        val targetUid = student.userId.ifBlank { student.id }
        viewModelScope.launch {
            val res = repository.adminSetStudentSubscription(targetUid, "free", "free", 0)
            if (res.isSuccess) {
                _statusBanner.value = "Reverted ${student.displayName} to Free plan"
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        FocusAmbientAudioEngine.stop()
    }

    private fun isSameDay(ts1: Long, ts2: Long): Boolean {
        if (ts1 <= 0L) return false
        val c1 = Calendar.getInstance().apply { timeInMillis = ts1 }
        val c2 = Calendar.getInstance().apply { timeInMillis = ts2 }
        return c1.get(Calendar.YEAR) == c2.get(Calendar.YEAR) &&
            c1.get(Calendar.DAY_OF_YEAR) == c2.get(Calendar.DAY_OF_YEAR)
    }

    companion object {
        private const val TAG = "FocusGroveVM"
        private const val STOP_TIMEOUT_MILLIS = 0L
        const val STRICT_LEAVE_GRACE_SECONDS = 10
        const val OWNER_ADMIN_EMAIL = "chhayad978@gmail.com"
    }
}
