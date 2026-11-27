package com.example.system

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.ui.shield.BlockedAppLockActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground Service that monitors foreground apps via UsageStatsManager while Study Mode
 * is active. Whenever the student attempts to open any selected blocked app before their
 * study session completes, this service immediately launches BlockedAppLockActivity ("APP BLOCKED").
 */
class AppBlockMonitorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var monitorJob: Job? = null

    private var lastKnownForegroundPkg: String? = null
    private var lastInterceptPkg: String? = null
    private var lastInterceptAtMs: Long = 0L
    private var lastNotifUpdateMs: Long = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_BLOCKING) {
            stopMonitoringAndSelf()
            return START_NOT_STICKY
        }

        ensureChannels()
        val snap = StudyBlockStateStore.ensureLoaded(this)
        if (!snap.isStillLocked()) {
            stopMonitoringAndSelf()
            return START_NOT_STICKY
        }

        startForegroundCompat(buildOngoingNotification(snap))
        startMonitoringLoop()
        return START_STICKY
    }

    private fun startForegroundCompat(notification: Notification) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    ONGOING_NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(ONGOING_NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to promote AppBlockMonitorService to foreground", e)
            stopSelf()
        }
    }

    private fun startMonitoringLoop() {
        monitorJob?.cancel()
        monitorJob = serviceScope.launch {
            while (isActive) {
                val snap = StudyBlockStateStore.ensureLoaded(this@AppBlockMonitorService)
                val now = System.currentTimeMillis()

                if (!snap.isStillLocked(now)) {
                    // Study timer finished! Automatically unlock all selected apps.
                    StudyBlockStateStore.clearSession(this@AppBlockMonitorService)
                    stopMonitoringAndSelf()
                    break
                }

                // Update ongoing notification countdown every 5 seconds
                if (now - lastNotifUpdateMs >= 5_000L) {
                    lastNotifUpdateMs = now
                    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    nm.notify(ONGOING_NOTIFICATION_ID, buildOngoingNotification(snap))
                }

                // Check foreground app when Usage Access is granted and blocked apps are selected
                if (snap.blockedPackages.isNotEmpty() &&
                    DistractionShieldManager.hasUsageStatsPermission(this@AppBlockMonitorService)
                ) {
                    val currentPkg = detectCurrentForegroundPackage(now)
                    if (currentPkg != null) {
                        lastKnownForegroundPkg = currentPkg
                    }

                    val activePkg = lastKnownForegroundPkg
                    if (activePkg != null &&
                        activePkg != packageName &&
                        activePkg in snap.blockedPackages
                    ) {
                        val isDebounced = activePkg == lastInterceptPkg &&
                            (now - lastInterceptAtMs) < INTERCEPT_DEBOUNCE_MS
                        if (!isDebounced) {
                            lastInterceptPkg = activePkg
                            lastInterceptAtMs = now
                            val appName = snap.blockedAppNames[activePkg] ?: resolveAppLabel(activePkg)
                            StudyBlockStateStore.recordBlockedAttempt(
                                context = this@AppBlockMonitorService,
                                packageName = activePkg,
                                appName = appName
                            )
                            launchAppBlockedScreen(
                                blockedPackage = activePkg,
                                blockedAppName = appName,
                                remainingSeconds = snap.remainingSeconds(now)
                            )
                            // Reset foreground tracking so re-opening the same app triggers again immediately
                            lastKnownForegroundPkg = packageName
                        }
                    }
                }

                delay(POLL_INTERVAL_MS)
            }
        }
    }

    private fun detectCurrentForegroundPackage(nowMs: Long): String? {
        return try {
            val usageStatsManager =
                getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val events = usageStatsManager.queryEvents(nowMs - 6_000L, nowMs)
            val event = UsageEvents.Event()
            var latestPkg: String? = null
            var latestTime = 0L
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                val isForeground = event.eventType == UsageEvents.Event.ACTIVITY_RESUMED ||
                    @Suppress("DEPRECATION")
                    (event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND)
                if (isForeground && event.timeStamp >= latestTime && !event.packageName.isNullOrBlank()) {
                    latestTime = event.timeStamp
                    latestPkg = event.packageName
                }
            }
            latestPkg
        } catch (e: Exception) {
            Log.w(TAG, "UsageEvents query failed", e)
            null
        }
    }

    private fun launchAppBlockedScreen(
        blockedPackage: String,
        blockedAppName: String,
        remainingSeconds: Int
    ) {
        val lockIntent = Intent(this, BlockedAppLockActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
            )
            putExtra(BlockedAppLockActivity.EXTRA_BLOCKED_PACKAGE, blockedPackage)
            putExtra(BlockedAppLockActivity.EXTRA_BLOCKED_APP_NAME, blockedAppName)
            putExtra(BlockedAppLockActivity.EXTRA_PREVIEW_MODE, false)
        }

        if (DistractionShieldManager.hasOverlayPermission(this)) {
            try {
                startActivity(lockIntent)
                return
            } catch (e: Exception) {
                Log.w(TAG, "Direct launch of BlockedAppLockActivity failed, falling back to alert", e)
            }
        }

        // Fallback if overlay permission isn't granted yet: high-priority heads-up / full-screen alert
        val pendingIntent = PendingIntent.getActivity(
            this,
            blockedPackage.hashCode(),
            lockIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val mins = remainingSeconds / 60
        val secs = remainingSeconds % 60
        val clock = String.format("%02d:%02d", mins, secs)

        val alertNotif = NotificationCompat.Builder(this, CHANNEL_BLOCK_ALERT)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("APP BLOCKED · $blockedAppName")
            .setContentText("Study Mode active ($clock left). Finish your study session to unlock $blockedAppName.")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setFullScreenIntent(pendingIntent, true)
            .build()

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(BLOCK_ALERT_NOTIFICATION_ID, alertNotif)
    }

    private fun resolveAppLabel(pkg: String): String {
        return try {
            val appInfo = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(appInfo)?.toString()?.takeIf { it.isNotBlank() } ?: pkg
        } catch (_: Exception) {
            pkg
        }
    }

    private fun buildOngoingNotification(snap: ActiveStudyBlockSnapshot): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val rem = snap.remainingSeconds()
        val clock = String.format("%02d:%02d", rem / 60, rem % 60)
        val appCount = snap.blockedPackages.size

        return NotificationCompat.Builder(this, CHANNEL_SHIELD_ACTIVE)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Study Mode Active · $clock left")
            .setContentText("Blocking $appCount selected app${if (appCount == 1) "" else "s"} · ${snap.subject}")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(contentPending)
            .build()
    }

    private fun ensureChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ongoing = NotificationChannel(
                CHANNEL_SHIELD_ACTIVE,
                "Study Mode App Blocker",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows remaining study timer while selected apps are blocked"
            }
            val blockAlert = NotificationChannel(
                CHANNEL_BLOCK_ALERT,
                "Blocked App Intercepts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alerts immediately when a blocked app is opened during Study Mode"
            }
            nm.createNotificationChannel(ongoing)
            nm.createNotificationChannel(blockAlert)
        }
    }

    private fun stopMonitoringAndSelf() {
        monitorJob?.cancel()
        monitorJob = null
        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } catch (_: Exception) {
            // Ignore if not in foreground
        }
        stopSelf()
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "AppBlockMonitorSvc"
        private const val POLL_INTERVAL_MS = 400L
        private const val INTERCEPT_DEBOUNCE_MS = 950L
        private const val ONGOING_NOTIFICATION_ID = 7101
        private const val BLOCK_ALERT_NOTIFICATION_ID = 7102
        private const val CHANNEL_SHIELD_ACTIVE = "focusgrove_blocker_active"
        private const val CHANNEL_BLOCK_ALERT = "focusgrove_blocker_alert"
        const val ACTION_START_BLOCKING = "com.example.action.START_STUDY_BLOCKING"
        const val ACTION_STOP_BLOCKING = "com.example.action.STOP_STUDY_BLOCKING"

        fun startStudyBlock(
            context: Context,
            sessionStartedAtMs: Long,
            sessionEndEpochMs: Long,
            totalDurationSeconds: Int,
            subject: String,
            speciesKey: String,
            hardLockEnabled: Boolean,
            blockedAppNames: Map<String, String>
        ) {
            StudyBlockStateStore.startSession(
                context = context,
                sessionStartedAtMs = sessionStartedAtMs,
                sessionEndEpochMs = sessionEndEpochMs,
                totalDurationSeconds = totalDurationSeconds,
                subject = subject,
                speciesKey = speciesKey,
                hardLockEnabled = hardLockEnabled,
                blockedAppNames = blockedAppNames
            )
            val intent = Intent(context, AppBlockMonitorService::class.java).apply {
                action = ACTION_START_BLOCKING
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (e: Exception) {
                Log.e(TAG, "Unable to start AppBlockMonitorService", e)
            }
        }

        fun stopStudyBlock(context: Context) {
            StudyBlockStateStore.clearSession(context)
            val intent = Intent(context, AppBlockMonitorService::class.java).apply {
                action = ACTION_STOP_BLOCKING
            }
            try {
                context.stopService(intent)
            } catch (_: Exception) {
                // Ignore if already stopped
            }
        }
    }
}
