package com.example.system

import android.app.Activity
import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.NotificationManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import androidx.core.content.ContextCompat

data class InstalledAppInfo(
    val packageName: String,
    val appName: String,
    val todayUsageMinutes: Int = 0
)

data class ShieldSystemStatus(
    val usageAccessGranted: Boolean,
    val overlayAccessGranted: Boolean,
    val dndAccessGranted: Boolean,
    val notificationsGranted: Boolean,
    val screenPinned: Boolean
) {
    val instantAppBlockerReady: Boolean
        get() = usageAccessGranted && overlayAccessGranted
}

object DistractionShieldManager {

    fun getSystemStatus(context: Context): ShieldSystemStatus {
        val usageGranted = hasUsageStatsPermission(context)
        val overlayGranted = hasOverlayPermission(context)
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val dndGranted = notificationManager.isNotificationPolicyAccessGranted
        val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val activityManager =
            context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val isPinned = activityManager.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE

        return ShieldSystemStatus(
            usageAccessGranted = usageGranted,
            overlayAccessGranted = overlayGranted,
            dndAccessGranted = dndGranted,
            notificationsGranted = notifGranted,
            screenPinned = isPinned
        )
    }

    fun hasOverlayPermission(context: Context): Boolean {
        return Settings.canDrawOverlays(context)
    }

    fun openOverlayPermissionSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            context.startActivity(
                Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun hasUsageStatsPermission(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun openUsageAccessSettings(context: Context) {
        val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            // Fallback to general settings if OEM lacks usage access activity
            context.startActivity(
                Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun openDndAccessSettings(context: Context) {
        val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            context.startActivity(
                Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    /**
     * Enables Android's built-in Screen Pinning (Lock Task Mode) so distracting apps
     * cannot be opened while the student's study timer is actively running.
     */
    fun tryStartAppPinning(activity: Activity?): Boolean {
        if (activity == null) return false
        return try {
            activity.startLockTask()
            true
        } catch (_: Exception) {
            false
        }
    }

    fun tryStopAppPinning(activity: Activity?) {
        if (activity == null) return
        try {
            activity.stopLockTask()
        } catch (_: Exception) {
            // Not currently pinned
        }
    }

    /**
     * Enables Do Not Disturb silence during focus sessions when user has granted DND policy access.
     */
    fun setFocusDndEnabled(context: Context, enabled: Boolean) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!manager.isNotificationPolicyAccessGranted) return
        try {
            manager.setInterruptionFilter(
                if (enabled) NotificationManager.INTERRUPTION_FILTER_PRIORITY
                else NotificationManager.INTERRUPTION_FILTER_ALL
            )
        } catch (_: SecurityException) {
            // Ignore if revoked
        }
    }

    /**
     * Queries today's real foreground app usage minutes via UsageStatsManager when permitted.
     */
    fun getTodayUsageMinutesByPackage(context: Context): Map<String, Int> {
        if (!hasUsageStatsPermission(context)) return emptyMap()
        val usageStatsManager =
            context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val cal = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val stats = usageStatsManager.queryUsageStats(
            UsageStatsManager.INTERVAL_DAILY,
            cal.timeInMillis,
            System.currentTimeMillis()
        ) ?: return emptyMap()

        val result = mutableMapOf<String, Int>()
        for (entry in stats) {
            val mins = (entry.totalTimeInForeground / 60_000L).toInt()
            if (mins > 0) {
                result[entry.packageName] = (result[entry.packageName] ?: 0) + mins
            }
        }
        return result
    }

    /**
     * Checks if any blocked package was launched during the window [sinceEpochMs..now].
     * Returns the package name of the offending distracting app, if detected.
     */
    fun detectBlockedAppOpenedSince(
        context: Context,
        blockedPackages: Set<String>,
        sinceEpochMs: Long
    ): String? {
        if (!hasUsageStatsPermission(context) || blockedPackages.isEmpty()) return null
        val usageStatsManager =
            context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val events = usageStatsManager.queryEvents(sinceEpochMs, System.currentTimeMillis())
        val event = android.app.usage.UsageEvents.Event()
        var lastOffendingPkg: String? = null
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val isResumed = event.eventType == android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED ||
                @Suppress("DEPRECATION")
                (event.eventType == android.app.usage.UsageEvents.Event.MOVE_TO_FOREGROUND)
            if (isResumed && event.packageName in blockedPackages) {
                lastOffendingPkg = event.packageName
            }
        }
        return lastOffendingPkg
    }

    /**
     * Queries installed user-launchable apps via the Play-Policy-compliant <queries> intent filter.
     */
    fun queryInstalledLauncherApps(context: Context): List<InstalledAppInfo> {
        val pm = context.packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val usageMap = getTodayUsageMinutesByPackage(context)
        val resolved = pm.queryIntentActivities(launcherIntent, 0)
        return resolved
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == context.packageName) return@mapNotNull null
                val label = info.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() } ?: pkg
                InstalledAppInfo(
                    packageName = pkg,
                    appName = label,
                    todayUsageMinutes = usageMap[pkg] ?: 0
                )
            }
            .distinctBy { it.packageName }
            .sortedWith(compareByDescending<InstalledAppInfo> { it.todayUsageMinutes }.thenBy { it.appName })
    }
}
