package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val displayName: String = "Student",
    val studyTrack: String = "College",
    val dailyDistractionHours: Int = 3,
    val dailyStudyTargetMinutes: Int = 180,
    val preferredStudyTime: String = "morning",
    val onboardingCompleted: Boolean = false,
    val coins: Int = 50,
    val currentStreak: Int = 0,
    val bestStreak: Int = 0,
    val totalFocusMinutes: Int = 0,
    val distractionsBlocked: Int = 0,
    val strictMode: Boolean = true,
    val selectedTreeSpecies: String = TreeSpecies.EMERALD_PINE.key,
    val unlockedSpecies: List<String> = listOf(
        TreeSpecies.EMERALD_PINE.key,
        TreeSpecies.GOLDEN_GINKGO.key
    ),
    val subscriptionTier: String = "free", // "free" | "pro"
    val subscriptionPlan: String = "free", // "free" | "monthly" | "quarterly" | "yearly"
    val subscriptionExpiresAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isProActive(nowMs: Long = System.currentTimeMillis()): Boolean =
        subscriptionTier == "pro" && subscriptionExpiresAtMs > nowMs

    fun proDaysRemaining(nowMs: Long = System.currentTimeMillis()): Int {
        if (!isProActive(nowMs)) return 0
        return (((subscriptionExpiresAtMs - nowMs) + 86_399_999L) / 86_400_000L).toInt().coerceAtLeast(1)
    }
}

@Keep
@IgnoreExtraProperties
data class StudyScheduleItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val subject: String = "Mathematics",
    val topic: String = "",
    val dayOfWeek: Int = 1, // 1=Mon .. 7=Sun
    val startMinutesOfDay: Int = 480, // 08:00 AM
    val durationMinutes: Int = 45,
    val colorHex: String = "#34E8A3",
    val reminderEnabled: Boolean = true,
    val reminderOffsetMinutes: Int = 10,
    val completed: Boolean = false,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StudyGoal(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val subject: String = "Mathematics",
    val targetMinutes: Int = 300,
    val completedMinutes: Int = 0,
    val targetSessions: Int = 6,
    val completedSessions: Int = 0,
    val deadlineEpochMs: Long = 0L,
    val colorHex: String = "#34E8A3",
    val status: String = "active", // "active" | "completed"
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FocusSession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val subject: String = "Deep Study",
    val goalId: String? = null,
    val treeSpecies: String = TreeSpecies.EMERALD_PINE.key,
    val plannedMinutes: Int = 25,
    val actualMinutes: Int = 25,
    val status: String = "grown", // "grown" | "withered"
    val coinsEarned: Int = 25,
    val strictModeUsed: Boolean = true,
    val blockedAppsCount: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BlockedAppRule(
    @DocumentId val id: String = "",
    val userId: String = "",
    val packageName: String = "",
    val appName: String = "",
    val category: String = "Social",
    val blockDuringFocus: Boolean = true,
    val dailyLimitMinutes: Int = 30,
    val blockedCount: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Announcement(
    @DocumentId val id: String = "",
    val title: String = "",
    val message: String = "",
    val category: String = "tip", // "tip" | "challenge" | "exam" | "update"
    val active: Boolean = true,
    val authorUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AdminRecord(
    @DocumentId val id: String = "",
    val email: String = "",
    val role: String = "admin",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SubscriptionConfig(
    @DocumentId val id: String = "subscription",
    val upiId: String = "",
    val merchantName: String = "FocusGrove Pro",
    val monthlyPriceInr: Int = 99,
    val quarterlyPriceInr: Int = 249,
    val yearlyPriceInr: Int = 799,
    val proGatingEnabled: Boolean = true,
    val supportNote: String = "Pay directly via any UPI app (GPay, PhonePe, Paytm) and submit your 12-digit UTR number for instant Pro activation.",
    val customQrBase64: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PaymentRequest(
    @DocumentId val id: String = "",
    val userId: String = "",
    val studentName: String = "",
    val studentEmail: String = "",
    val planKey: String = "monthly", // "monthly" | "quarterly" | "yearly"
    val durationDays: Int = 30,
    val amountInr: Int = 99,
    val utrNumber: String = "",
    val upiIdPaidTo: String = "",
    val status: String = "pending", // "pending" | "approved" | "rejected"
    val adminNote: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class TreeSpecies(
    val key: String,
    val displayName: String,
    val subtitle: String,
    val unlockCost: Int,
    val canopyPrimaryHex: String,
    val canopyHighlightHex: String,
    val trunkHex: String
) {
    EMERALD_PINE(
        key = "emerald_pine",
        displayName = "Emerald Pine",
        subtitle = "Steady Evergreen Focus",
        unlockCost = 0,
        canopyPrimaryHex = "#10B981",
        canopyHighlightHex = "#5EEAD4",
        trunkHex = "#6D4C41"
    ),
    GOLDEN_GINKGO(
        key = "golden_ginkgo",
        displayName = "Golden Ginkgo",
        subtitle = "Warm Scholar Wisdom",
        unlockCost = 0,
        canopyPrimaryHex = "#F59E0B",
        canopyHighlightHex = "#FDE68A",
        trunkHex = "#78533D"
    ),
    CRYSTAL_SAKURA(
        key = "crystal_sakura",
        displayName = "Crystal Sakura",
        subtitle = "Serene Blossom Mind",
        unlockCost = 100,
        canopyPrimaryHex = "#F472B6",
        canopyHighlightHex = "#FBCFE8",
        trunkHex = "#6B4E57"
    ),
    MOONLIGHT_WILLOW(
        key = "moonlight_willow",
        displayName = "Moonlight Willow",
        subtitle = "Night Owl Calm",
        unlockCost = 200,
        canopyPrimaryHex = "#2DD4BF",
        canopyHighlightHex = "#A7F3D0",
        trunkHex = "#4B5563"
    ),
    SOLAR_BANYAN(
        key = "solar_banyan",
        displayName = "Solar Banyan",
        subtitle = "Unbreakable Discipline",
        unlockCost = 350,
        canopyPrimaryHex = "#A78BFA",
        canopyHighlightHex = "#FDE047",
        trunkHex = "#7C5840"
    );

    companion object {
        fun fromKey(raw: String?): TreeSpecies =
            entries.firstOrNull { it.key == raw } ?: EMERALD_PINE
    }
}

data class SubjectPreset(
    val name: String,
    val colorHex: String
)

object StudyCatalog {
    val subjects = listOf(
        SubjectPreset("Mathematics", "#34E8A3"),
        SubjectPreset("Physics", "#2DD4BF"),
        SubjectPreset("Chemistry", "#F5C156"),
        SubjectPreset("Biology", "#4ADE80"),
        SubjectPreset("Computer Science", "#A78BFA"),
        SubjectPreset("English", "#F48FB1"),
        SubjectPreset("History", "#FB923C"),
        SubjectPreset("Exam Prep", "#38BDF8")
    )

    val studyTracks = listOf(
        "School (Class 1 – 8)",
        "High School (Class 9 – 12)",
        "College / University",
        "Competitive Exams (JEE / NEET)",
        "Self-Study"
    )

    val preferredTimes = listOf(
        "morning" to "Early Bird (5 AM – 11 AM)",
        "afternoon" to "Afternoon Deep Work (12 PM – 5 PM)",
        "evening" to "Evening Revision (5 PM – 9 PM)",
        "night" to "Night Owl (9 PM – 2 AM)"
    )

    data class DistractingAppPreset(
        val packageName: String,
        val appName: String,
        val category: String,
        val defaultLimitMinutes: Int = 30
    )

    val popularDistractingApps = listOf(
        DistractingAppPreset("com.instagram.android", "Instagram", "Social", 25),
        DistractingAppPreset("com.google.android.youtube", "YouTube", "Video", 35),
        DistractingAppPreset("com.zhiliaoapp.musically", "TikTok", "Video", 20),
        DistractingAppPreset("com.snapchat.android", "Snapchat", "Social", 20),
        DistractingAppPreset("com.whatsapp", "WhatsApp", "Messaging", 30),
        DistractingAppPreset("com.twitter.android", "X (Twitter)", "Social", 20),
        DistractingAppPreset("com.reddit.frontpage", "Reddit", "Social", 25),
        DistractingAppPreset("com.facebook.katana", "Facebook", "Social", 20),
        DistractingAppPreset("com.discord", "Discord", "Messaging", 30),
        DistractingAppPreset("com.netflix.mediaclient", "Netflix", "Video", 45),
        DistractingAppPreset("com.pubg.imobile", "BGMI / Games", "Games", 30),
        DistractingAppPreset("com.android.chrome", "Chrome", "Browser", 40)
    )

    val dayLabels = listOf(
        1 to "Mon",
        2 to "Tue",
        3 to "Wed",
        4 to "Thu",
        5 to "Fri",
        6 to "Sat",
        7 to "Sun"
    )
}

fun formatMinutesOfDay(minutesOfDay: Int): String {
    val clamped = minutesOfDay.coerceIn(0, 1439)
    val hour24 = clamped / 60
    val minute = clamped % 60
    val period = if (hour24 < 12) "AM" else "PM"
    val hour12 = when {
        hour24 == 0 -> 12
        hour24 > 12 -> hour24 - 12
        else -> hour24
    }
    return String.format("%02d:%02d %s", hour12, minute, period)
}

fun formatDurationShort(totalMinutes: Int): String {
    val safe = totalMinutes.coerceAtLeast(0)
    val h = safe / 60
    val m = safe % 60
    return when {
        h > 0 && m > 0 -> "${h}h ${m}m"
        h > 0 -> "${h}h"
        else -> "${m}m"
    }
}
