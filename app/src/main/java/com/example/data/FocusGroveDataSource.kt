package com.example.data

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
import kotlinx.coroutines.flow.Flow

interface FocusGroveDataSource {
    fun observeUserProfile(userId: String): Flow<UserProfile?>
    fun observeSchedules(userId: String): Flow<List<StudyScheduleItem>>
    fun observeGoals(userId: String): Flow<List<StudyGoal>>
    fun observeFocusSessions(userId: String): Flow<List<FocusSession>>
    fun observeBlockedApps(userId: String): Flow<List<BlockedAppRule>>

    suspend fun saveOnboardingProfile(
        userId: String,
        email: String = "",
        displayName: String,
        studyTrack: String,
        dailyDistractionHours: Int,
        dailyStudyTargetMinutes: Int,
        preferredStudyTime: String,
        existingProfile: UserProfile?
    ): Result<Unit>

    suspend fun syncUserEmail(userId: String, email: String): Result<Unit>

    suspend fun updateStrictMode(userId: String, enabled: Boolean): Result<Unit>

    suspend fun selectOrUnlockTreeSpecies(
        userId: String,
        species: TreeSpecies,
        currentProfile: UserProfile,
        hasProAccess: Boolean = false
    ): Result<Unit>

    suspend fun updateProfileStatsAfterSession(
        userId: String,
        profile: UserProfile,
        addedCoins: Int,
        addedFocusMinutes: Int,
        newCurrentStreak: Int,
        addedDistractionsBlocked: Int
    ): Result<Unit>

    suspend fun addScheduleItem(userId: String, item: StudyScheduleItem): Result<String>
    suspend fun toggleScheduleCompleted(userId: String, scheduleId: String, completed: Boolean): Result<Unit>
    suspend fun toggleScheduleReminder(
        userId: String,
        scheduleId: String,
        enabled: Boolean,
        offsetMinutes: Int
    ): Result<Unit>
    suspend fun deleteScheduleItem(userId: String, scheduleId: String): Result<Unit>

    suspend fun addGoal(userId: String, goal: StudyGoal): Result<String>
    suspend fun logGoalProgress(
        userId: String,
        goal: StudyGoal,
        addedMinutes: Int,
        addedSessions: Int = 1
    ): Result<Unit>
    suspend fun deleteGoal(userId: String, goalId: String): Result<Unit>

    suspend fun recordFocusSession(userId: String, session: FocusSession): Result<String>

    suspend fun addBlockedAppRule(userId: String, rule: BlockedAppRule): Result<String>
    suspend fun updateBlockedAppRule(
        userId: String,
        ruleId: String,
        blockDuringFocus: Boolean,
        dailyLimitMinutes: Int
    ): Result<Unit>
    suspend fun incrementAppBlockedCount(
        userId: String,
        ruleId: String,
        nextBlockedCount: Int
    ): Result<Unit>
    suspend fun deleteBlockedAppRule(userId: String, ruleId: String): Result<Unit>

    fun observeActiveAnnouncements(): Flow<List<Announcement>>
    fun observeHasAdminRecord(userId: String): Flow<Boolean>
    fun observeAllStudents(): Flow<List<UserProfile>>
    fun observeAllAnnouncements(): Flow<List<Announcement>>
    fun observeAdminRecords(): Flow<List<AdminRecord>>

    suspend fun adminAwardStudentCoins(student: UserProfile, deltaCoins: Int): Result<Unit>
    suspend fun adminToggleStudentStrictMode(student: UserProfile): Result<Unit>
    suspend fun publishAnnouncement(title: String, message: String, category: String): Result<String>
    suspend fun toggleAnnouncementActive(announcementId: String, active: Boolean): Result<Unit>
    suspend fun deleteAnnouncement(announcementId: String): Result<Unit>
    suspend fun grantAdminRecord(targetUid: String, email: String): Result<Unit>
    suspend fun revokeAdminRecord(targetUid: String): Result<Unit>

    fun observeSubscriptionConfig(): Flow<SubscriptionConfig>
    fun observeMyPaymentRequests(userId: String): Flow<List<PaymentRequest>>
    fun observeAllPaymentRequests(): Flow<List<PaymentRequest>>

    suspend fun submitUpiPaymentRequest(
        userId: String,
        studentName: String,
        studentEmail: String,
        planKey: String,
        durationDays: Int,
        amountInr: Int,
        utrNumber: String,
        upiIdPaidTo: String
    ): Result<String>

    suspend fun adminSaveSubscriptionConfig(config: SubscriptionConfig): Result<Unit>
    suspend fun adminApprovePaymentRequest(request: PaymentRequest): Result<Unit>
    suspend fun adminRejectPaymentRequest(requestId: String, reason: String): Result<Unit>
    suspend fun adminSetStudentSubscription(
        studentUid: String,
        tier: String,
        planKey: String,
        durationDays: Int
    ): Result<Unit>
}
