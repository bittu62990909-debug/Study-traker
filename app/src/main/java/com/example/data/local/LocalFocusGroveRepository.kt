package com.example.data.local

import android.content.Context
import com.example.data.FocusGroveDataSource
import com.example.data.model.AdminRecord
import com.example.data.model.Announcement
import com.example.data.model.BlockedAppRule
import com.example.data.model.FocusSession
import com.example.data.model.PaymentRequest
import com.example.data.model.StudyGoal
import com.example.data.model.StudyScheduleItem
import com.example.data.model.SubscriptionConfig
import com.example.data.model.TreeSpecies
import com.example.data.model.UserProfile
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Durable per-account on-device repository used when Firebase configuration
 * (app/google-services.json) is not bundled in an APK build. Per-user profile,
 * schedules, goals, sessions, and blocked apps are isolated by userId while
 * subscription config, announcements, and payment requests stay shared on device.
 */
class LocalFocusGroveRepository(
    context: Context,
    private val activeUserId: String = LOCAL_USER_ID
) : FocusGroveDataSource {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val profileFlow = MutableStateFlow(loadProfile(activeUserId))
    private val schedulesFlow = MutableStateFlow(loadSchedules(activeUserId))
    private val goalsFlow = MutableStateFlow(loadGoals(activeUserId))
    private val sessionsFlow = MutableStateFlow(loadSessions(activeUserId))
    private val blockedAppsFlow = MutableStateFlow(loadBlockedApps(activeUserId))
    private val allStudentsFlow = MutableStateFlow(loadAllStudents())
    private val announcementsFlow = MutableStateFlow(loadAnnouncements())
    private val subscriptionConfigFlow = MutableStateFlow(loadSubscriptionConfig())
    private val paymentRequestsFlow = MutableStateFlow(loadPaymentRequests())

    private fun nowTs(): Timestamp = Timestamp(System.currentTimeMillis() / 1000L, 0)
    private fun newId(): String = UUID.randomUUID().toString().replace("-", "").take(16)

    override fun observeUserProfile(userId: String): Flow<UserProfile?> = profileFlow.asStateFlow()

    override fun observeSchedules(userId: String): Flow<List<StudyScheduleItem>> =
        schedulesFlow.map { list ->
            list.sortedWith(compareBy({ it.dayOfWeek }, { it.startMinutesOfDay }))
        }

    override fun observeGoals(userId: String): Flow<List<StudyGoal>> =
        goalsFlow.map { list ->
            list.sortedByDescending { it.createdAt?.seconds ?: 0L }
        }

    override fun observeFocusSessions(userId: String): Flow<List<FocusSession>> =
        sessionsFlow.map { list ->
            list.sortedByDescending { it.createdAt?.seconds ?: 0L }
        }

    override fun observeBlockedApps(userId: String): Flow<List<BlockedAppRule>> =
        blockedAppsFlow.map { list ->
            list.sortedWith(compareByDescending<BlockedAppRule> { it.blockDuringFocus }.thenBy { it.appName })
        }

    override suspend fun saveOnboardingProfile(
        userId: String,
        email: String,
        displayName: String,
        studyTrack: String,
        dailyDistractionHours: Int,
        dailyStudyTargetMinutes: Int,
        preferredStudyTime: String,
        existingProfile: UserProfile?
    ): Result<Unit> {
        val safeEmail = email.trim().take(120)
        val safeName = displayName.trim().ifBlank { "Student" }.take(60)
        val safeTrack = studyTrack.trim().ifBlank { "College" }.take(40)
        val safeDistraction = dailyDistractionHours.coerceIn(1, 16)
        val safeTargetMin = dailyStudyTargetMinutes.coerceIn(15, 720)
        val safeTime = if (preferredStudyTime in setOf("morning", "afternoon", "evening", "night")) {
            preferredStudyTime
        } else {
            "morning"
        }
        val ts = nowTs()
        val updated = (existingProfile ?: UserProfile(
            id = userId,
            userId = userId,
            email = safeEmail,
            createdAt = ts
        )).copy(
            id = userId,
            userId = userId,
            email = safeEmail.ifBlank { existingProfile?.email.orEmpty() },
            displayName = safeName,
            studyTrack = safeTrack,
            dailyDistractionHours = safeDistraction,
            dailyStudyTargetMinutes = safeTargetMin,
            preferredStudyTime = safeTime,
            onboardingCompleted = true,
            updatedAt = ts
        )
        persistProfile(userId, updated)
        return Result.success(Unit)
    }

    override suspend fun syncUserEmail(userId: String, email: String): Result<Unit> {
        val safeEmail = email.trim().take(120)
        if (safeEmail.isBlank()) return Result.success(Unit)
        val current = loadProfile(userId) ?: return Result.success(Unit)
        if (current.email != safeEmail) {
            persistProfile(userId, current.copy(email = safeEmail, updatedAt = nowTs()))
        }
        return Result.success(Unit)
    }

    override suspend fun updateStrictMode(userId: String, enabled: Boolean): Result<Unit> {
        val current = loadProfile(userId) ?: return Result.success(Unit)
        persistProfile(userId, current.copy(strictMode = enabled, updatedAt = nowTs()))
        return Result.success(Unit)
    }

    override suspend fun selectOrUnlockTreeSpecies(
        userId: String,
        species: TreeSpecies,
        currentProfile: UserProfile,
        hasProAccess: Boolean
    ): Result<Unit> {
        val alreadyUnlocked = currentProfile.unlockedSpecies.contains(species.key) || hasProAccess
        if (!alreadyUnlocked && currentProfile.coins < species.unlockCost) {
            return Result.failure(
                IllegalStateException("Need ${species.unlockCost} Focus Coins (or FocusGrove Prime) to unlock ${species.displayName}.")
            )
        }
        val newCoins = if (alreadyUnlocked) currentProfile.coins else (currentProfile.coins - species.unlockCost).coerceAtLeast(0)
        val newUnlocked = (currentProfile.unlockedSpecies + species.key).distinct().take(10)
        persistProfile(
            userId,
            currentProfile.copy(
                coins = newCoins,
                selectedTreeSpecies = species.key,
                unlockedSpecies = newUnlocked,
                updatedAt = nowTs()
            )
        )
        return Result.success(Unit)
    }

    override suspend fun updateProfileStatsAfterSession(
        userId: String,
        profile: UserProfile,
        addedCoins: Int,
        addedFocusMinutes: Int,
        newCurrentStreak: Int,
        addedDistractionsBlocked: Int
    ): Result<Unit> {
        val nextCoins = (profile.coins + addedCoins).coerceIn(0, 1_000_000)
        val nextStreak = newCurrentStreak.coerceIn(0, 10_000)
        val nextBest = maxOf(profile.bestStreak, nextStreak).coerceIn(0, 10_000)
        val nextTotalMinutes = (profile.totalFocusMinutes + addedFocusMinutes).coerceIn(0, 10_000_000)
        val nextBlocked = (profile.distractionsBlocked + addedDistractionsBlocked).coerceIn(0, 1_000_000)
        persistProfile(
            userId,
            profile.copy(
                coins = nextCoins,
                currentStreak = nextStreak,
                bestStreak = nextBest,
                totalFocusMinutes = nextTotalMinutes,
                distractionsBlocked = nextBlocked,
                updatedAt = nowTs()
            )
        )
        return Result.success(Unit)
    }

    override suspend fun addScheduleItem(userId: String, item: StudyScheduleItem): Result<String> {
        val id = newId()
        val ts = nowTs()
        val saved = item.copy(
            id = id,
            userId = userId,
            subject = item.subject.trim().ifBlank { "Study" }.take(50),
            topic = item.topic.trim().take(120),
            dayOfWeek = item.dayOfWeek.coerceIn(1, 7),
            startMinutesOfDay = item.startMinutesOfDay.coerceIn(0, 1439),
            durationMinutes = item.durationMinutes.coerceIn(5, 480),
            colorHex = item.colorHex.take(9).ifBlank { "#34E8A3" },
            reminderOffsetMinutes = item.reminderOffsetMinutes.coerceIn(0, 60),
            notes = item.notes.trim().take(300),
            createdAt = ts,
            updatedAt = ts
        )
        persistSchedules(userId, schedulesFlow.value + saved)
        return Result.success(id)
    }

    override suspend fun toggleScheduleCompleted(userId: String, scheduleId: String, completed: Boolean): Result<Unit> {
        persistSchedules(
            userId,
            schedulesFlow.value.map {
                if (it.id == scheduleId) it.copy(completed = completed, updatedAt = nowTs()) else it
            }
        )
        return Result.success(Unit)
    }

    override suspend fun toggleScheduleReminder(
        userId: String,
        scheduleId: String,
        enabled: Boolean,
        offsetMinutes: Int
    ): Result<Unit> {
        persistSchedules(
            userId,
            schedulesFlow.value.map {
                if (it.id == scheduleId) {
                    it.copy(
                        reminderEnabled = enabled,
                        reminderOffsetMinutes = offsetMinutes.coerceIn(0, 60),
                        updatedAt = nowTs()
                    )
                } else it
            }
        )
        return Result.success(Unit)
    }

    override suspend fun deleteScheduleItem(userId: String, scheduleId: String): Result<Unit> {
        persistSchedules(userId, schedulesFlow.value.filterNot { it.id == scheduleId })
        return Result.success(Unit)
    }

    override suspend fun addGoal(userId: String, goal: StudyGoal): Result<String> {
        val id = newId()
        val ts = nowTs()
        val targetMin = goal.targetMinutes.coerceIn(15, 60_000)
        val completedMin = goal.completedMinutes.coerceIn(0, 600_000)
        val saved = goal.copy(
            id = id,
            userId = userId,
            title = goal.title.trim().ifBlank { "Study Goal" }.take(80),
            subject = goal.subject.trim().ifBlank { "General" }.take(50),
            targetMinutes = targetMin,
            completedMinutes = completedMin,
            targetSessions = goal.targetSessions.coerceIn(1, 1000),
            completedSessions = goal.completedSessions.coerceIn(0, 10_000),
            deadlineEpochMs = goal.deadlineEpochMs.coerceIn(0L, 4_102_444_800_000L),
            colorHex = goal.colorHex.take(9).ifBlank { "#34E8A3" },
            status = if (completedMin >= targetMin) "completed" else "active",
            createdAt = ts,
            updatedAt = ts
        )
        persistGoals(userId, goalsFlow.value + saved)
        return Result.success(id)
    }

    override suspend fun logGoalProgress(
        userId: String,
        goal: StudyGoal,
        addedMinutes: Int,
        addedSessions: Int
    ): Result<Unit> {
        val nextMinutes = (goal.completedMinutes + addedMinutes).coerceIn(0, 600_000)
        val nextSessions = (goal.completedSessions + addedSessions).coerceIn(0, 10_000)
        val nextStatus = if (nextMinutes >= goal.targetMinutes) "completed" else "active"
        persistGoals(
            userId,
            goalsFlow.value.map {
                if (it.id == goal.id) {
                    it.copy(
                        completedMinutes = nextMinutes,
                        completedSessions = nextSessions,
                        status = nextStatus,
                        updatedAt = nowTs()
                    )
                } else it
            }
        )
        return Result.success(Unit)
    }

    override suspend fun deleteGoal(userId: String, goalId: String): Result<Unit> {
        persistGoals(userId, goalsFlow.value.filterNot { it.id == goalId })
        return Result.success(Unit)
    }

    override suspend fun recordFocusSession(userId: String, session: FocusSession): Result<String> {
        val id = newId()
        val ts = nowTs()
        val saved = session.copy(
            id = id,
            userId = userId,
            subject = session.subject.trim().ifBlank { "Deep Study" }.take(50),
            treeSpecies = TreeSpecies.fromKey(session.treeSpecies).key,
            plannedMinutes = session.plannedMinutes.coerceIn(1, 240),
            actualMinutes = session.actualMinutes.coerceIn(0, 240),
            status = if (session.status == "withered") "withered" else "grown",
            coinsEarned = session.coinsEarned.coerceIn(0, 500),
            blockedAppsCount = session.blockedAppsCount.coerceIn(0, 100),
            createdAt = ts,
            updatedAt = ts
        )
        persistSessions(userId, listOf(saved) + sessionsFlow.value.take(200))
        return Result.success(id)
    }

    override suspend fun addBlockedAppRule(userId: String, rule: BlockedAppRule): Result<String> {
        val id = newId()
        val ts = nowTs()
        val saved = rule.copy(
            id = id,
            userId = userId,
            packageName = rule.packageName.trim().ifBlank { "app.unknown" }.take(150),
            appName = rule.appName.trim().ifBlank { "App" }.take(60),
            category = rule.category.trim().ifBlank { "Social" }.take(40),
            dailyLimitMinutes = rule.dailyLimitMinutes.coerceIn(5, 360),
            blockedCount = rule.blockedCount.coerceIn(0, 1_000_000),
            createdAt = ts,
            updatedAt = ts
        )
        persistBlockedApps(userId, blockedAppsFlow.value + saved)
        return Result.success(id)
    }

    override suspend fun updateBlockedAppRule(
        userId: String,
        ruleId: String,
        blockDuringFocus: Boolean,
        dailyLimitMinutes: Int
    ): Result<Unit> {
        persistBlockedApps(
            userId,
            blockedAppsFlow.value.map {
                if (it.id == ruleId) {
                    it.copy(
                        blockDuringFocus = blockDuringFocus,
                        dailyLimitMinutes = dailyLimitMinutes.coerceIn(5, 360),
                        updatedAt = nowTs()
                    )
                } else it
            }
        )
        return Result.success(Unit)
    }

    override suspend fun incrementAppBlockedCount(
        userId: String,
        ruleId: String,
        nextBlockedCount: Int
    ): Result<Unit> {
        persistBlockedApps(
            userId,
            blockedAppsFlow.value.map {
                if (it.id == ruleId) {
                    it.copy(
                        blockedCount = nextBlockedCount.coerceIn(0, 1_000_000),
                        updatedAt = nowTs()
                    )
                } else it
            }
        )
        return Result.success(Unit)
    }

    override suspend fun deleteBlockedAppRule(userId: String, ruleId: String): Result<Unit> {
        persistBlockedApps(userId, blockedAppsFlow.value.filterNot { it.id == ruleId })
        return Result.success(Unit)
    }

    override fun observeActiveAnnouncements(): Flow<List<Announcement>> =
        announcementsFlow.map { list -> list.filter { it.active } }

    override fun observeHasAdminRecord(userId: String): Flow<Boolean> = flowOf(false)

    override fun observeAllStudents(): Flow<List<UserProfile>> = allStudentsFlow.asStateFlow()

    override fun observeAllAnnouncements(): Flow<List<Announcement>> = announcementsFlow.asStateFlow()

    override fun observeAdminRecords(): Flow<List<AdminRecord>> = flowOf(emptyList())

    override suspend fun adminAwardStudentCoins(student: UserProfile, deltaCoins: Int): Result<Unit> {
        val targetUid = student.userId.ifBlank { student.id }
        val current = loadProfile(targetUid) ?: return Result.success(Unit)
        persistProfile(targetUid, current.copy(coins = (current.coins + deltaCoins).coerceIn(0, 1_000_000), updatedAt = nowTs()))
        return Result.success(Unit)
    }

    override suspend fun adminToggleStudentStrictMode(student: UserProfile): Result<Unit> {
        val targetUid = student.userId.ifBlank { student.id }
        val current = loadProfile(targetUid) ?: return Result.success(Unit)
        persistProfile(targetUid, current.copy(strictMode = !current.strictMode, updatedAt = nowTs()))
        return Result.success(Unit)
    }

    override suspend fun publishAnnouncement(title: String, message: String, category: String): Result<String> {
        val id = newId()
        val ts = nowTs()
        val item = Announcement(
            id = id,
            title = title.trim().ifBlank { "Announcement" }.take(80),
            message = message.trim().ifBlank { "Stay focused!" }.take(300),
            category = category,
            active = true,
            authorUid = activeUserId,
            createdAt = ts,
            updatedAt = ts
        )
        persistAnnouncements(listOf(item) + announcementsFlow.value)
        return Result.success(id)
    }

    override suspend fun toggleAnnouncementActive(announcementId: String, active: Boolean): Result<Unit> {
        persistAnnouncements(
            announcementsFlow.value.map {
                if (it.id == announcementId) it.copy(active = active, updatedAt = nowTs()) else it
            }
        )
        return Result.success(Unit)
    }

    override suspend fun deleteAnnouncement(announcementId: String): Result<Unit> {
        persistAnnouncements(announcementsFlow.value.filterNot { it.id == announcementId })
        return Result.success(Unit)
    }

    override suspend fun grantAdminRecord(targetUid: String, email: String): Result<Unit> = Result.success(Unit)
    override suspend fun revokeAdminRecord(targetUid: String): Result<Unit> = Result.success(Unit)

    override fun observeSubscriptionConfig(): Flow<SubscriptionConfig> = subscriptionConfigFlow.asStateFlow()

    override fun observeMyPaymentRequests(userId: String): Flow<List<PaymentRequest>> =
        paymentRequestsFlow.map { list -> list.filter { it.userId == userId } }

    override fun observeAllPaymentRequests(): Flow<List<PaymentRequest>> = paymentRequestsFlow.asStateFlow()

    override suspend fun submitUpiPaymentRequest(
        userId: String,
        studentName: String,
        studentEmail: String,
        planKey: String,
        durationDays: Int,
        amountInr: Int,
        utrNumber: String,
        upiIdPaidTo: String
    ): Result<String> {
        val cleanUtr = utrNumber.trim().replace(" ", "").take(40)
        if (cleanUtr.length < 6) {
            return Result.failure(IllegalArgumentException("Enter a valid UPI UTR / Reference number (at least 6 characters)."))
        }
        val cleanUpi = upiIdPaidTo.trim().take(100)
        if (cleanUpi.length < 3) {
            return Result.failure(IllegalArgumentException("Admin has not configured a UPI ID yet."))
        }
        val id = newId()
        val ts = nowTs()
        val req = PaymentRequest(
            id = id,
            userId = userId,
            studentName = studentName.trim().ifBlank { "Student" }.take(80),
            studentEmail = studentEmail.trim().take(120),
            planKey = planKey,
            durationDays = durationDays,
            amountInr = amountInr,
            utrNumber = cleanUtr,
            upiIdPaidTo = cleanUpi,
            status = "pending",
            adminNote = "",
            createdAt = ts,
            updatedAt = ts
        )
        persistPaymentRequests(listOf(req) + paymentRequestsFlow.value)
        return Result.success(id)
    }

    override suspend fun adminSaveSubscriptionConfig(config: SubscriptionConfig): Result<Unit> {
        persistSubscriptionConfig(config.copy(updatedAt = nowTs()))
        return Result.success(Unit)
    }

    override suspend fun adminApprovePaymentRequest(request: PaymentRequest): Result<Unit> {
        val expiresAtMs = System.currentTimeMillis() + request.durationDays.coerceIn(1, 3650) * 86_400_000L
        persistPaymentRequests(
            paymentRequestsFlow.value.map {
                if (it.id == request.id) {
                    it.copy(status = "approved", adminNote = "UPI payment verified · Prime unlocked", updatedAt = nowTs())
                } else it
            }
        )
        loadProfile(request.userId)?.let { targetProfile ->
            persistProfile(
                request.userId,
                targetProfile.copy(
                    subscriptionTier = "pro",
                    subscriptionPlan = request.planKey,
                    subscriptionExpiresAtMs = expiresAtMs,
                    updatedAt = nowTs()
                )
            )
        }
        return Result.success(Unit)
    }

    override suspend fun adminRejectPaymentRequest(requestId: String, reason: String): Result<Unit> {
        persistPaymentRequests(
            paymentRequestsFlow.value.map {
                if (it.id == requestId) {
                    it.copy(status = "rejected", adminNote = reason.ifBlank { "UTR could not be verified" }, updatedAt = nowTs())
                } else it
            }
        )
        return Result.success(Unit)
    }

    override suspend fun adminSetStudentSubscription(
        studentUid: String,
        tier: String,
        planKey: String,
        durationDays: Int
    ): Result<Unit> {
        val safeTier = if (tier == "pro") "pro" else "free"
        val expiresAtMs = if (safeTier == "pro") {
            System.currentTimeMillis() + durationDays.coerceIn(1, 3650) * 86_400_000L
        } else 0L
        loadProfile(studentUid)?.let { targetProfile ->
            persistProfile(
                studentUid,
                targetProfile.copy(
                    subscriptionTier = safeTier,
                    subscriptionPlan = if (safeTier == "pro") planKey else "free",
                    subscriptionExpiresAtMs = expiresAtMs,
                    updatedAt = nowTs()
                )
            )
        }
        return Result.success(Unit)
    }

    // --- JSON SERIALIZATION HELPERS ---

    private fun userKey(base: String, userId: String): String = "${base}_$userId"

    private fun registerStudentUid(userId: String) {
        val existing = prefs.getStringSet(KEY_STUDENT_UIDS, emptySet())?.toMutableSet() ?: mutableSetOf()
        if (existing.add(userId)) {
            prefs.edit().putStringSet(KEY_STUDENT_UIDS, existing).apply()
        }
    }

    private fun loadAllStudents(): List<UserProfile> {
        val uids = prefs.getStringSet(KEY_STUDENT_UIDS, emptySet()).orEmpty()
        return uids.mapNotNull { loadProfile(it) }.sortedByDescending { it.totalFocusMinutes }
    }

    private fun persistProfile(userId: String, profile: UserProfile) {
        val obj = JSONObject().apply {
            put("id", profile.id)
            put("userId", profile.userId)
            put("email", profile.email)
            put("displayName", profile.displayName)
            put("studyTrack", profile.studyTrack)
            put("dailyDistractionHours", profile.dailyDistractionHours)
            put("dailyStudyTargetMinutes", profile.dailyStudyTargetMinutes)
            put("preferredStudyTime", profile.preferredStudyTime)
            put("onboardingCompleted", profile.onboardingCompleted)
            put("coins", profile.coins)
            put("currentStreak", profile.currentStreak)
            put("bestStreak", profile.bestStreak)
            put("totalFocusMinutes", profile.totalFocusMinutes)
            put("distractionsBlocked", profile.distractionsBlocked)
            put("strictMode", profile.strictMode)
            put("selectedTreeSpecies", profile.selectedTreeSpecies)
            put("unlockedSpecies", JSONArray(profile.unlockedSpecies))
            put("subscriptionTier", profile.subscriptionTier)
            put("subscriptionPlan", profile.subscriptionPlan)
            put("subscriptionExpiresAtMs", profile.subscriptionExpiresAtMs)
        }
        prefs.edit().putString(userKey(KEY_PROFILE, userId), obj.toString()).apply()
        registerStudentUid(userId)
        if (userId == activeUserId) {
            profileFlow.value = profile
        }
        allStudentsFlow.value = loadAllStudents()
    }

    private fun loadProfile(userId: String): UserProfile? {
        val raw = prefs.getString(userKey(KEY_PROFILE, userId), null)
            ?: if (userId == LOCAL_USER_ID) prefs.getString(KEY_PROFILE, null) else null
            ?: return null
        return runCatching {
            val o = JSONObject(raw)
            val unlockedArr = o.optJSONArray("unlockedSpecies")
            val unlocked = mutableListOf<String>()
            if (unlockedArr != null) {
                for (i in 0 until unlockedArr.length()) {
                    unlocked.add(unlockedArr.optString(i))
                }
            }
            UserProfile(
                id = o.optString("id", userId),
                userId = o.optString("userId", userId),
                email = o.optString("email", ""),
                displayName = o.optString("displayName", "Student"),
                studyTrack = o.optString("studyTrack", "College"),
                dailyDistractionHours = o.optInt("dailyDistractionHours", 3),
                dailyStudyTargetMinutes = o.optInt("dailyStudyTargetMinutes", 180),
                preferredStudyTime = o.optString("preferredStudyTime", "morning"),
                onboardingCompleted = o.optBoolean("onboardingCompleted", false),
                coins = o.optInt("coins", 50),
                currentStreak = o.optInt("currentStreak", 0),
                bestStreak = o.optInt("bestStreak", 0),
                totalFocusMinutes = o.optInt("totalFocusMinutes", 0),
                distractionsBlocked = o.optInt("distractionsBlocked", 0),
                strictMode = o.optBoolean("strictMode", true),
                selectedTreeSpecies = o.optString("selectedTreeSpecies", TreeSpecies.EMERALD_PINE.key),
                unlockedSpecies = unlocked.ifEmpty {
                    listOf(TreeSpecies.EMERALD_PINE.key, TreeSpecies.GOLDEN_GINKGO.key)
                },
                subscriptionTier = o.optString("subscriptionTier", "free"),
                subscriptionPlan = o.optString("subscriptionPlan", "free"),
                subscriptionExpiresAtMs = o.optLong("subscriptionExpiresAtMs", 0L)
            )
        }.getOrNull()
    }

    private fun persistSchedules(userId: String, list: List<StudyScheduleItem>) {
        schedulesFlow.value = list
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(JSONObject().apply {
                put("id", item.id)
                put("userId", item.userId)
                put("subject", item.subject)
                put("topic", item.topic)
                put("dayOfWeek", item.dayOfWeek)
                put("startMinutesOfDay", item.startMinutesOfDay)
                put("durationMinutes", item.durationMinutes)
                put("colorHex", item.colorHex)
                put("reminderEnabled", item.reminderEnabled)
                put("reminderOffsetMinutes", item.reminderOffsetMinutes)
                put("completed", item.completed)
                put("notes", item.notes)
                put("createdSec", item.createdAt?.seconds ?: 0L)
            })
        }
        prefs.edit().putString(userKey(KEY_SCHEDULES, userId), arr.toString()).apply()
    }

    private fun loadSchedules(userId: String): List<StudyScheduleItem> {
        val raw = prefs.getString(userKey(KEY_SCHEDULES, userId), null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                val sec = o.optLong("createdSec", 0L)
                StudyScheduleItem(
                    id = o.optString("id"),
                    userId = o.optString("userId", userId),
                    subject = o.optString("subject", "Mathematics"),
                    topic = o.optString("topic"),
                    dayOfWeek = o.optInt("dayOfWeek", 1),
                    startMinutesOfDay = o.optInt("startMinutesOfDay", 480),
                    durationMinutes = o.optInt("durationMinutes", 45),
                    colorHex = o.optString("colorHex", "#34E8A3"),
                    reminderEnabled = o.optBoolean("reminderEnabled", true),
                    reminderOffsetMinutes = o.optInt("reminderOffsetMinutes", 10),
                    completed = o.optBoolean("completed", false),
                    notes = o.optString("notes"),
                    createdAt = if (sec > 0L) Timestamp(sec, 0) else null
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun persistGoals(userId: String, list: List<StudyGoal>) {
        goalsFlow.value = list
        val arr = JSONArray()
        list.forEach { g ->
            arr.put(JSONObject().apply {
                put("id", g.id)
                put("userId", g.userId)
                put("title", g.title)
                put("subject", g.subject)
                put("targetMinutes", g.targetMinutes)
                put("completedMinutes", g.completedMinutes)
                put("targetSessions", g.targetSessions)
                put("completedSessions", g.completedSessions)
                put("deadlineEpochMs", g.deadlineEpochMs)
                put("colorHex", g.colorHex)
                put("status", g.status)
                put("createdSec", g.createdAt?.seconds ?: 0L)
            })
        }
        prefs.edit().putString(userKey(KEY_GOALS, userId), arr.toString()).apply()
    }

    private fun loadGoals(userId: String): List<StudyGoal> {
        val raw = prefs.getString(userKey(KEY_GOALS, userId), null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                val sec = o.optLong("createdSec", 0L)
                StudyGoal(
                    id = o.optString("id"),
                    userId = o.optString("userId", userId),
                    title = o.optString("title"),
                    subject = o.optString("subject", "Mathematics"),
                    targetMinutes = o.optInt("targetMinutes", 300),
                    completedMinutes = o.optInt("completedMinutes", 0),
                    targetSessions = o.optInt("targetSessions", 6),
                    completedSessions = o.optInt("completedSessions", 0),
                    deadlineEpochMs = o.optLong("deadlineEpochMs", 0L),
                    colorHex = o.optString("colorHex", "#34E8A3"),
                    status = o.optString("status", "active"),
                    createdAt = if (sec > 0L) Timestamp(sec, 0) else null
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun persistSessions(userId: String, list: List<FocusSession>) {
        sessionsFlow.value = list
        val arr = JSONArray()
        list.forEach { s ->
            arr.put(JSONObject().apply {
                put("id", s.id)
                put("userId", s.userId)
                put("subject", s.subject)
                put("goalId", s.goalId ?: "")
                put("treeSpecies", s.treeSpecies)
                put("plannedMinutes", s.plannedMinutes)
                put("actualMinutes", s.actualMinutes)
                put("status", s.status)
                put("coinsEarned", s.coinsEarned)
                put("strictModeUsed", s.strictModeUsed)
                put("blockedAppsCount", s.blockedAppsCount)
                put("createdSec", s.createdAt?.seconds ?: 0L)
            })
        }
        prefs.edit().putString(userKey(KEY_SESSIONS, userId), arr.toString()).apply()
    }

    private fun loadSessions(userId: String): List<FocusSession> {
        val raw = prefs.getString(userKey(KEY_SESSIONS, userId), null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                val sec = o.optLong("createdSec", 0L)
                val goalId = o.optString("goalId").ifBlank { null }
                FocusSession(
                    id = o.optString("id"),
                    userId = o.optString("userId", userId),
                    subject = o.optString("subject", "Deep Study"),
                    goalId = goalId,
                    treeSpecies = o.optString("treeSpecies", TreeSpecies.EMERALD_PINE.key),
                    plannedMinutes = o.optInt("plannedMinutes", 25),
                    actualMinutes = o.optInt("actualMinutes", 25),
                    status = o.optString("status", "grown"),
                    coinsEarned = o.optInt("coinsEarned", 25),
                    strictModeUsed = o.optBoolean("strictModeUsed", true),
                    blockedAppsCount = o.optInt("blockedAppsCount", 0),
                    createdAt = if (sec > 0L) Timestamp(sec, 0) else null
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun persistBlockedApps(userId: String, list: List<BlockedAppRule>) {
        blockedAppsFlow.value = list
        val arr = JSONArray()
        list.forEach { b ->
            arr.put(JSONObject().apply {
                put("id", b.id)
                put("userId", b.userId)
                put("packageName", b.packageName)
                put("appName", b.appName)
                put("category", b.category)
                put("blockDuringFocus", b.blockDuringFocus)
                put("dailyLimitMinutes", b.dailyLimitMinutes)
                put("blockedCount", b.blockedCount)
            })
        }
        prefs.edit().putString(userKey(KEY_BLOCKED_APPS, userId), arr.toString()).apply()
    }

    private fun loadBlockedApps(userId: String): List<BlockedAppRule> {
        val raw = prefs.getString(userKey(KEY_BLOCKED_APPS, userId), null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                BlockedAppRule(
                    id = o.optString("id"),
                    userId = o.optString("userId", userId),
                    packageName = o.optString("packageName"),
                    appName = o.optString("appName"),
                    category = o.optString("category", "Social"),
                    blockDuringFocus = o.optBoolean("blockDuringFocus", true),
                    dailyLimitMinutes = o.optInt("dailyLimitMinutes", 30),
                    blockedCount = o.optInt("blockedCount", 0)
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun persistAnnouncements(list: List<Announcement>) {
        announcementsFlow.value = list
        val arr = JSONArray()
        list.forEach { a ->
            arr.put(JSONObject().apply {
                put("id", a.id)
                put("title", a.title)
                put("message", a.message)
                put("category", a.category)
                put("active", a.active)
                put("authorUid", a.authorUid)
                put("createdSec", a.createdAt?.seconds ?: 0L)
            })
        }
        prefs.edit().putString(KEY_ANNOUNCEMENTS, arr.toString()).apply()
    }

    private fun loadAnnouncements(): List<Announcement> {
        val raw = prefs.getString(KEY_ANNOUNCEMENTS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                val sec = o.optLong("createdSec", 0L)
                Announcement(
                    id = o.optString("id"),
                    title = o.optString("title"),
                    message = o.optString("message"),
                    category = o.optString("category", "tip"),
                    active = o.optBoolean("active", true),
                    authorUid = o.optString("authorUid"),
                    createdAt = if (sec > 0L) Timestamp(sec, 0) else null
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun persistSubscriptionConfig(config: SubscriptionConfig) {
        subscriptionConfigFlow.value = config
        val o = JSONObject().apply {
            put("upiId", config.upiId)
            put("merchantName", config.merchantName)
            put("monthlyPriceInr", config.monthlyPriceInr)
            put("quarterlyPriceInr", config.quarterlyPriceInr)
            put("yearlyPriceInr", config.yearlyPriceInr)
            put("proGatingEnabled", config.proGatingEnabled)
            put("supportNote", config.supportNote)
            put("customQrBase64", config.customQrBase64.take(150_000))
        }
        prefs.edit().putString(KEY_SUB_CONFIG, o.toString()).apply()
    }

    private fun loadSubscriptionConfig(): SubscriptionConfig {
        val raw = prefs.getString(KEY_SUB_CONFIG, null) ?: return SubscriptionConfig(proGatingEnabled = true)
        return runCatching {
            val o = JSONObject(raw)
            SubscriptionConfig(
                upiId = o.optString("upiId"),
                merchantName = o.optString("merchantName", "FocusGrove Prime"),
                monthlyPriceInr = o.optInt("monthlyPriceInr", 99),
                quarterlyPriceInr = o.optInt("quarterlyPriceInr", 249),
                yearlyPriceInr = o.optInt("yearlyPriceInr", 799),
                proGatingEnabled = o.optBoolean("proGatingEnabled", true),
                supportNote = o.optString(
                    "supportNote",
                    "Pay directly via any UPI app (GPay, PhonePe, Paytm) and submit your 12-digit UTR number."
                ),
                customQrBase64 = o.optString("customQrBase64", "")
            )
        }.getOrDefault(SubscriptionConfig(proGatingEnabled = true))
    }

    private fun persistPaymentRequests(list: List<PaymentRequest>) {
        paymentRequestsFlow.value = list
        val arr = JSONArray()
        list.forEach { r ->
            arr.put(JSONObject().apply {
                put("id", r.id)
                put("userId", r.userId)
                put("studentName", r.studentName)
                put("studentEmail", r.studentEmail)
                put("planKey", r.planKey)
                put("durationDays", r.durationDays)
                put("amountInr", r.amountInr)
                put("utrNumber", r.utrNumber)
                put("upiIdPaidTo", r.upiIdPaidTo)
                put("status", r.status)
                put("adminNote", r.adminNote)
                put("createdSec", r.createdAt?.seconds ?: 0L)
            })
        }
        prefs.edit().putString(KEY_PAYMENTS, arr.toString()).apply()
    }

    private fun loadPaymentRequests(): List<PaymentRequest> {
        val raw = prefs.getString(KEY_PAYMENTS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                val sec = o.optLong("createdSec", 0L)
                PaymentRequest(
                    id = o.optString("id"),
                    userId = o.optString("userId", activeUserId),
                    studentName = o.optString("studentName"),
                    studentEmail = o.optString("studentEmail"),
                    planKey = o.optString("planKey", "monthly"),
                    durationDays = o.optInt("durationDays", 30),
                    amountInr = o.optInt("amountInr", 99),
                    utrNumber = o.optString("utrNumber"),
                    upiIdPaidTo = o.optString("upiIdPaidTo"),
                    status = o.optString("status", "pending"),
                    adminNote = o.optString("adminNote"),
                    createdAt = if (sec > 0L) Timestamp(sec, 0) else null
                )
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        const val LOCAL_USER_ID = "local_device_user"
        private const val PREFS_NAME = "focusgrove_local_store"
        private const val KEY_STUDENT_UIDS = "registered_student_uids"
        private const val KEY_PROFILE = "profile_json"
        private const val KEY_SCHEDULES = "schedules_json"
        private const val KEY_GOALS = "goals_json"
        private const val KEY_SESSIONS = "sessions_json"
        private const val KEY_BLOCKED_APPS = "blocked_apps_json"
        private const val KEY_ANNOUNCEMENTS = "announcements_json"
        private const val KEY_SUB_CONFIG = "subscription_config_json"
        private const val KEY_PAYMENTS = "payment_requests_json"
    }
}
