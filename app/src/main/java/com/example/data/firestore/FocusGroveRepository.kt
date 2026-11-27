package com.example.data.firestore

import android.content.Context
import com.example.R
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
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FocusGroveRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) : FocusGroveDataSource {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUserId: String? = null): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        if (expectedUserId != null) {
            check(uid == expectedUserId) { "Signed-in user changed; refusing cross-user operation." }
        }
        return uid
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    // --- REALTIME SNAPSHOT OBSERVERS ---

    override fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid"
        emitAll(
            userDoc(uid)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.GET, path)
                    throw error
                }
        )
    }

    override fun observeSchedules(userId: String): Flow<List<StudyScheduleItem>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/study_schedules"
        emitAll(
            userDoc(uid).collection("study_schedules")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        StudyScheduleItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(compareBy({ it.dayOfWeek }, { it.startMinutesOfDay }))
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    override fun observeGoals(userId: String): Flow<List<StudyGoal>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/study_goals"
        emitAll(
            userDoc(uid).collection("study_goals")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        StudyGoal::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    override fun observeFocusSessions(userId: String): Flow<List<FocusSession>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/focus_sessions"
        emitAll(
            userDoc(uid).collection("focus_sessions")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FocusSession::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    override fun observeBlockedApps(userId: String): Flow<List<BlockedAppRule>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/blocked_apps"
        emitAll(
            userDoc(uid).collection("blocked_apps")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        BlockedAppRule::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(compareByDescending<BlockedAppRule> { it.blockDuringFocus }.thenBy { it.appName })
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    private fun logStreamErrorIfActive(
        uid: String,
        error: Throwable,
        operationType: OperationType,
        path: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }

    // --- USER PROFILE & ONBOARDING MUTATIONS ---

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
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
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

            if (existingProfile == null) {
                val payload = mapOf(
                    "userId" to uid,
                    "email" to safeEmail,
                    "displayName" to safeName,
                    "studyTrack" to safeTrack,
                    "dailyDistractionHours" to safeDistraction,
                    "dailyStudyTargetMinutes" to safeTargetMin,
                    "preferredStudyTime" to safeTime,
                    "onboardingCompleted" to true,
                    "coins" to 50,
                    "currentStreak" to 0,
                    "bestStreak" to 0,
                    "totalFocusMinutes" to 0,
                    "distractionsBlocked" to 0,
                    "strictMode" to true,
                    "selectedTreeSpecies" to TreeSpecies.EMERALD_PINE.key,
                    "unlockedSpecies" to listOf(
                        TreeSpecies.EMERALD_PINE.key,
                        TreeSpecies.GOLDEN_GINKGO.key
                    ),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                userDoc(uid).set(payload).await()
            } else {
                val updateMap = mutableMapOf<String, Any>(
                    "displayName" to safeName,
                    "studyTrack" to safeTrack,
                    "dailyDistractionHours" to safeDistraction,
                    "dailyStudyTargetMinutes" to safeTargetMin,
                    "preferredStudyTime" to safeTime,
                    "onboardingCompleted" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safeEmail.isNotBlank()) {
                    updateMap["email"] = safeEmail
                }
                userDoc(uid).update(updateMap).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun syncUserEmail(userId: String, email: String): Result<Unit> {
        val safeEmail = email.trim().take(120)
        if (safeEmail.isBlank()) return Result.success(Unit)
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            userDoc(uid).update(
                mapOf(
                    "email" to safeEmail,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun updateStrictMode(userId: String, enabled: Boolean): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            userDoc(uid).update(
                mapOf(
                    "strictMode" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun selectOrUnlockTreeSpecies(
        userId: String,
        species: TreeSpecies,
        currentProfile: UserProfile,
        hasProAccess: Boolean
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            val alreadyUnlocked = currentProfile.unlockedSpecies.contains(species.key) || hasProAccess
            if (!alreadyUnlocked && currentProfile.coins < species.unlockCost) {
                return Result.failure(IllegalStateException("Need ${species.unlockCost} Focus Coins (or FocusGrove Pro) to unlock ${species.displayName}."))
            }
            val newCoins = if (alreadyUnlocked) currentProfile.coins else (currentProfile.coins - species.unlockCost).coerceAtLeast(0)
            val newUnlocked = (currentProfile.unlockedSpecies + species.key).distinct().take(10)
            userDoc(uid).update(
                mapOf(
                    "coins" to newCoins,
                    "selectedTreeSpecies" to species.key,
                    "unlockedSpecies" to newUnlocked,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun updateProfileStatsAfterSession(
        userId: String,
        profile: UserProfile,
        addedCoins: Int,
        addedFocusMinutes: Int,
        newCurrentStreak: Int,
        addedDistractionsBlocked: Int
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            val nextCoins = (profile.coins + addedCoins).coerceIn(0, 1_000_000)
            val nextStreak = newCurrentStreak.coerceIn(0, 10_000)
            val nextBest = maxOf(profile.bestStreak, nextStreak).coerceIn(0, 10_000)
            val nextTotalMinutes = (profile.totalFocusMinutes + addedFocusMinutes).coerceIn(0, 10_000_000)
            val nextBlocked = (profile.distractionsBlocked + addedDistractionsBlocked).coerceIn(0, 1_000_000)
            userDoc(uid).update(
                mapOf(
                    "coins" to nextCoins,
                    "currentStreak" to nextStreak,
                    "bestStreak" to nextBest,
                    "totalFocusMinutes" to nextTotalMinutes,
                    "distractionsBlocked" to nextBlocked,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- STUDY SCHEDULE MUTATIONS ---

    override suspend fun addScheduleItem(userId: String, item: StudyScheduleItem): Result<String> {
        var docPath = "users/$userId/study_schedules"
        return try {
            val uid = requireUserId(userId)
            val docRef = userDoc(uid).collection("study_schedules").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "subject" to item.subject.trim().ifBlank { "Study" }.take(50),
                "topic" to item.topic.trim().take(120),
                "dayOfWeek" to item.dayOfWeek.coerceIn(1, 7),
                "startMinutesOfDay" to item.startMinutesOfDay.coerceIn(0, 1439),
                "durationMinutes" to item.durationMinutes.coerceIn(5, 480),
                "colorHex" to item.colorHex.take(9).ifBlank { "#34E8A3" },
                "reminderEnabled" to item.reminderEnabled,
                "reminderOffsetMinutes" to item.reminderOffsetMinutes.coerceIn(0, 60),
                "completed" to item.completed,
                "notes" to item.notes.trim().take(300),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun toggleScheduleCompleted(userId: String, scheduleId: String, completed: Boolean): Result<Unit> {
        val docPath = "users/$userId/study_schedules/$scheduleId"
        return try {
            val uid = requireUserId(userId)
            require(scheduleId.isNotBlank()) { "Schedule ID must not be blank" }
            userDoc(uid).collection("study_schedules").document(scheduleId)
                .update(
                    mapOf(
                        "completed" to completed,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun toggleScheduleReminder(
        userId: String,
        scheduleId: String,
        enabled: Boolean,
        offsetMinutes: Int
    ): Result<Unit> {
        val docPath = "users/$userId/study_schedules/$scheduleId"
        return try {
            val uid = requireUserId(userId)
            require(scheduleId.isNotBlank()) { "Schedule ID must not be blank" }
            userDoc(uid).collection("study_schedules").document(scheduleId)
                .update(
                    mapOf(
                        "reminderEnabled" to enabled,
                        "reminderOffsetMinutes" to offsetMinutes.coerceIn(0, 60),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteScheduleItem(userId: String, scheduleId: String): Result<Unit> {
        val docPath = "users/$userId/study_schedules/$scheduleId"
        return try {
            val uid = requireUserId(userId)
            require(scheduleId.isNotBlank()) { "Schedule ID must not be blank" }
            userDoc(uid).collection("study_schedules").document(scheduleId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- STUDY GOALS MUTATIONS ---

    override suspend fun addGoal(userId: String, goal: StudyGoal): Result<String> {
        var docPath = "users/$userId/study_goals"
        return try {
            val uid = requireUserId(userId)
            val docRef = userDoc(uid).collection("study_goals").document()
            docPath = docRef.path
            val targetMin = goal.targetMinutes.coerceIn(15, 60_000)
            val completedMin = goal.completedMinutes.coerceIn(0, 600_000)
            val status = if (completedMin >= targetMin) "completed" else "active"
            val payload = mapOf(
                "userId" to uid,
                "title" to goal.title.trim().ifBlank { "Study Goal" }.take(80),
                "subject" to goal.subject.trim().ifBlank { "General" }.take(50),
                "targetMinutes" to targetMin,
                "completedMinutes" to completedMin,
                "targetSessions" to goal.targetSessions.coerceIn(1, 1000),
                "completedSessions" to goal.completedSessions.coerceIn(0, 10_000),
                "deadlineEpochMs" to goal.deadlineEpochMs.coerceIn(0L, 4_102_444_800_000L),
                "colorHex" to goal.colorHex.take(9).ifBlank { "#34E8A3" },
                "status" to status,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun logGoalProgress(
        userId: String,
        goal: StudyGoal,
        addedMinutes: Int,
        addedSessions: Int
    ): Result<Unit> {
        val docPath = "users/$userId/study_goals/${goal.id}"
        return try {
            val uid = requireUserId(userId)
            require(goal.id.isNotBlank()) { "Goal ID must not be blank" }
            val nextMinutes = (goal.completedMinutes + addedMinutes).coerceIn(0, 600_000)
            val nextSessions = (goal.completedSessions + addedSessions).coerceIn(0, 10_000)
            val nextStatus = if (nextMinutes >= goal.targetMinutes) "completed" else "active"
            userDoc(uid).collection("study_goals").document(goal.id)
                .update(
                    mapOf(
                        "completedMinutes" to nextMinutes,
                        "completedSessions" to nextSessions,
                        "status" to nextStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteGoal(userId: String, goalId: String): Result<Unit> {
        val docPath = "users/$userId/study_goals/$goalId"
        return try {
            val uid = requireUserId(userId)
            require(goalId.isNotBlank()) { "Goal ID must not be blank" }
            userDoc(uid).collection("study_goals").document(goalId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- FOCUS SESSION (VIRTUAL FOREST) MUTATIONS ---

    override suspend fun recordFocusSession(userId: String, session: FocusSession): Result<String> {
        var docPath = "users/$userId/focus_sessions"
        return try {
            val uid = requireUserId(userId)
            val docRef = userDoc(uid).collection("focus_sessions").document()
            docPath = docRef.path
            val safeStatus = if (session.status == "withered") "withered" else "grown"
            val validGoalId = session.goalId?.takeIf { it.isNotBlank() }?.take(128)
            val rawMap = mapOf<String, Any?>(
                "userId" to uid,
                "subject" to session.subject.trim().ifBlank { "Deep Study" }.take(50),
                "goalId" to validGoalId,
                "treeSpecies" to TreeSpecies.fromKey(session.treeSpecies).key,
                "plannedMinutes" to session.plannedMinutes.coerceIn(1, 240),
                "actualMinutes" to session.actualMinutes.coerceIn(0, 240),
                "status" to safeStatus,
                "coinsEarned" to session.coinsEarned.coerceIn(0, 500),
                "strictModeUsed" to session.strictModeUsed,
                "blockedAppsCount" to session.blockedAppsCount.coerceIn(0, 100),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            // Filter out null optional keys (like goalId) to match firestore.rules `!('goalId' in data) || ...`
            @Suppress("UNCHECKED_CAST")
            val payload = rawMap.filterValues { it != null } as Map<String, Any>
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    // --- BLOCKED APP SHIELD RULES MUTATIONS ---

    override suspend fun addBlockedAppRule(userId: String, rule: BlockedAppRule): Result<String> {
        var docPath = "users/$userId/blocked_apps"
        return try {
            val uid = requireUserId(userId)
            val docRef = userDoc(uid).collection("blocked_apps").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "packageName" to rule.packageName.trim().ifBlank { "app.unknown" }.take(150),
                "appName" to rule.appName.trim().ifBlank { "App" }.take(60),
                "category" to rule.category.trim().ifBlank { "Social" }.take(40),
                "blockDuringFocus" to rule.blockDuringFocus,
                "dailyLimitMinutes" to rule.dailyLimitMinutes.coerceIn(5, 360),
                "blockedCount" to rule.blockedCount.coerceIn(0, 1_000_000),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun updateBlockedAppRule(
        userId: String,
        ruleId: String,
        blockDuringFocus: Boolean,
        dailyLimitMinutes: Int
    ): Result<Unit> {
        val docPath = "users/$userId/blocked_apps/$ruleId"
        return try {
            val uid = requireUserId(userId)
            require(ruleId.isNotBlank()) { "Rule ID must not be blank" }
            userDoc(uid).collection("blocked_apps").document(ruleId)
                .update(
                    mapOf(
                        "blockDuringFocus" to blockDuringFocus,
                        "dailyLimitMinutes" to dailyLimitMinutes.coerceIn(5, 360),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun incrementAppBlockedCount(
        userId: String,
        ruleId: String,
        nextBlockedCount: Int
    ): Result<Unit> {
        val docPath = "users/$userId/blocked_apps/$ruleId"
        return try {
            val uid = requireUserId(userId)
            require(ruleId.isNotBlank()) { "Rule ID must not be blank" }
            userDoc(uid).collection("blocked_apps").document(ruleId)
                .update(
                    mapOf(
                        "blockedCount" to nextBlockedCount.coerceIn(0, 1_000_000),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteBlockedAppRule(userId: String, ruleId: String): Result<Unit> {
        val docPath = "users/$userId/blocked_apps/$ruleId"
        return try {
            val uid = requireUserId(userId)
            require(ruleId.isNotBlank()) { "Rule ID must not be blank" }
            userDoc(uid).collection("blocked_apps").document(ruleId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- STUDENT ANNOUNCEMENTS & ADMIN PANEL OPERATIONS ---

    override fun observeActiveAnnouncements(): Flow<List<Announcement>> = flow {
        val uid = requireUserId()
        val path = "announcements"
        emitAll(
            db.collection("announcements")
                .whereEqualTo("active", true)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Announcement::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    override fun observeHasAdminRecord(userId: String): Flow<Boolean> = flow {
        val uid = requireUserId(userId)
        val path = "admins/$uid"
        emitAll(
            db.collection("admins").document(uid)
                .snapshots()
                .map { snapshot -> snapshot.exists() }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.GET, path)
                    emit(false)
                }
        )
    }

    override fun observeAllStudents(): Flow<List<UserProfile>> = flow {
        val uid = requireUserId()
        val path = "users"
        emitAll(
            db.collection("users")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.totalFocusMinutes }
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    override fun observeAllAnnouncements(): Flow<List<Announcement>> = flow {
        val uid = requireUserId()
        val path = "announcements"
        emitAll(
            db.collection("announcements")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Announcement::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    override fun observeAdminRecords(): Flow<List<AdminRecord>> = flow {
        val uid = requireUserId()
        val path = "admins"
        emitAll(
            db.collection("admins")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AdminRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    override suspend fun adminAwardStudentCoins(student: UserProfile, deltaCoins: Int): Result<Unit> {
        val targetUid = student.userId.ifBlank { student.id }
        val docPath = "users/$targetUid"
        return try {
            requireUserId()
            require(targetUid.isNotBlank()) { "Student UID must not be blank" }
            val nextCoins = (student.coins + deltaCoins).coerceIn(0, 1_000_000)
            db.collection("users").document(targetUid).update(
                mapOf(
                    "coins" to nextCoins,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun adminToggleStudentStrictMode(student: UserProfile): Result<Unit> {
        val targetUid = student.userId.ifBlank { student.id }
        val docPath = "users/$targetUid"
        return try {
            requireUserId()
            require(targetUid.isNotBlank()) { "Student UID must not be blank" }
            db.collection("users").document(targetUid).update(
                mapOf(
                    "strictMode" to !student.strictMode,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun publishAnnouncement(title: String, message: String, category: String): Result<String> {
        var docPath = "announcements"
        return try {
            val uid = requireUserId()
            val safeCategory = if (category in setOf("tip", "challenge", "exam", "update")) category else "tip"
            val docRef = db.collection("announcements").document()
            docPath = docRef.path
            val payload = mapOf(
                "title" to title.trim().ifBlank { "Announcement" }.take(80),
                "message" to message.trim().ifBlank { "Stay focused!" }.take(300),
                "category" to safeCategory,
                "active" to true,
                "authorUid" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun toggleAnnouncementActive(announcementId: String, active: Boolean): Result<Unit> {
        val docPath = "announcements/$announcementId"
        return try {
            requireUserId()
            require(announcementId.isNotBlank()) { "Announcement ID must not be blank" }
            db.collection("announcements").document(announcementId).update(
                mapOf(
                    "active" to active,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteAnnouncement(announcementId: String): Result<Unit> {
        val docPath = "announcements/$announcementId"
        return try {
            requireUserId()
            require(announcementId.isNotBlank()) { "Announcement ID must not be blank" }
            db.collection("announcements").document(announcementId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun grantAdminRecord(targetUid: String, email: String): Result<Unit> {
        val docPath = "admins/$targetUid"
        return try {
            requireUserId()
            require(targetUid.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) { "Invalid UID format" }
            val payload = mapOf(
                "email" to email.trim().take(120),
                "role" to "admin",
                "createdAt" to FieldValue.serverTimestamp()
            )
            db.collection("admins").document(targetUid).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun revokeAdminRecord(targetUid: String): Result<Unit> {
        val docPath = "admins/$targetUid"
        return try {
            requireUserId()
            require(targetUid.isNotBlank()) { "Target UID must not be blank" }
            db.collection("admins").document(targetUid).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- DIRECT UPI SUBSCRIPTION & ADMIN PAYMENT MANAGEMENT ---

    override fun observeSubscriptionConfig(): Flow<SubscriptionConfig> = flow {
        val uid = requireUserId()
        val path = "app_config/subscription"
        emitAll(
            db.collection("app_config").document("subscription")
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) SubscriptionConfig()
                    else snapshot.toObject(
                        SubscriptionConfig::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: SubscriptionConfig()
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.GET, path)
                    emit(SubscriptionConfig())
                }
        )
    }

    override fun observeMyPaymentRequests(userId: String): Flow<List<PaymentRequest>> = flow {
        val uid = requireUserId(userId)
        val path = "payment_requests"
        emitAll(
            db.collection("payment_requests")
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        PaymentRequest::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    override fun observeAllPaymentRequests(): Flow<List<PaymentRequest>> = flow {
        val uid = requireUserId()
        val path = "payment_requests"
        emitAll(
            db.collection("payment_requests")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        PaymentRequest::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareBy<PaymentRequest> {
                            when (it.status) {
                                "pending" -> 0
                                "approved" -> 1
                                else -> 2
                            }
                        }.thenByDescending { it.createdAt?.seconds ?: 0L }
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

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
        var docPath = "payment_requests"
        return try {
            val uid = requireUserId(userId)
            val safePlan = if (planKey in setOf("monthly", "quarterly", "yearly")) planKey else "monthly"
            val safeDays = when (safePlan) {
                "yearly" -> 365
                "quarterly" -> 90
                else -> 30
            }
            val cleanUtr = utrNumber.trim().replace(" ", "").take(40)
            require(cleanUtr.length >= 6) { "Enter a valid UPI UTR / Reference number (at least 6 characters)." }
            val cleanUpi = upiIdPaidTo.trim().take(100)
            require(cleanUpi.length >= 3) { "Admin has not configured a UPI ID yet." }

            val docRef = db.collection("payment_requests").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "studentName" to studentName.trim().ifBlank { "Student" }.take(80),
                "studentEmail" to studentEmail.trim().take(120),
                "planKey" to safePlan,
                "durationDays" to safeDays,
                "amountInr" to amountInr.coerceIn(1, 250_000),
                "utrNumber" to cleanUtr,
                "upiIdPaidTo" to cleanUpi,
                "status" to "pending",
                "adminNote" to "",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun adminSaveSubscriptionConfig(config: SubscriptionConfig): Result<Unit> {
        val docPath = "app_config/subscription"
        return try {
            requireUserId()
            val payload = mapOf(
                "upiId" to config.upiId.trim().take(100),
                "merchantName" to config.merchantName.trim().ifBlank { "FocusGrove Pro" }.take(80),
                "monthlyPriceInr" to config.monthlyPriceInr.coerceIn(1, 50_000),
                "quarterlyPriceInr" to config.quarterlyPriceInr.coerceIn(1, 100_000),
                "yearlyPriceInr" to config.yearlyPriceInr.coerceIn(1, 250_000),
                "proGatingEnabled" to config.proGatingEnabled,
                "supportNote" to config.supportNote.trim().take(240),
                "customQrBase64" to config.customQrBase64.take(150_000),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("app_config").document("subscription").set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    /**
     * Atomically approves a student's UPI payment request AND activates their Pro subscription
     * so all Pro sections unlock directly in real time.
     */
    override suspend fun adminApprovePaymentRequest(request: PaymentRequest): Result<Unit> {
        val docPath = "payment_requests/${request.id}"
        return try {
            requireUserId()
            require(request.id.isNotBlank() && request.userId.isNotBlank()) { "Invalid payment request" }
            val expiresAtMs = System.currentTimeMillis() + request.durationDays.coerceIn(1, 3650) * 86_400_000L
            val batch = db.batch()
            val reqRef = db.collection("payment_requests").document(request.id)
            val studentRef = db.collection("users").document(request.userId)
            batch.update(
                reqRef,
                mapOf(
                    "status" to "approved",
                    "adminNote" to "UPI payment verified · Pro unlocked",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                studentRef,
                mapOf(
                    "subscriptionTier" to "pro",
                    "subscriptionPlan" to request.planKey,
                    "subscriptionExpiresAtMs" to expiresAtMs,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun adminRejectPaymentRequest(requestId: String, reason: String): Result<Unit> {
        val docPath = "payment_requests/$requestId"
        return try {
            requireUserId()
            require(requestId.isNotBlank()) { "Invalid payment request ID" }
            db.collection("payment_requests").document(requestId).update(
                mapOf(
                    "status" to "rejected",
                    "adminNote" to reason.trim().ifBlank { "UTR could not be verified" }.take(200),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun adminSetStudentSubscription(
        studentUid: String,
        tier: String,
        planKey: String,
        durationDays: Int
    ): Result<Unit> {
        val docPath = "users/$studentUid"
        return try {
            requireUserId()
            require(studentUid.isNotBlank()) { "Student UID must not be blank" }
            val safeTier = if (tier == "pro") "pro" else "free"
            val expiresAtMs = if (safeTier == "pro") {
                System.currentTimeMillis() + durationDays.coerceIn(1, 3650) * 86_400_000L
            } else {
                0L
            }
            val safePlan = if (safeTier == "pro") planKey.take(30) else "free"
            db.collection("users").document(studentUid).update(
                mapOf(
                    "subscriptionTier" to safeTier,
                    "subscriptionPlan" to safePlan,
                    "subscriptionExpiresAtMs" to expiresAtMs,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }
}
