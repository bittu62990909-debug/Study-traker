package com.example.system

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

data class ActiveStudyBlockSnapshot(
    val isActive: Boolean = false,
    val sessionStartedAtMs: Long = 0L,
    val sessionEndEpochMs: Long = 0L,
    val totalDurationSeconds: Int = 0,
    val subject: String = "Study",
    val speciesKey: String = "emerald_pine",
    val hardLockEnabled: Boolean = false,
    val blockedPackages: Set<String> = emptySet(),
    val blockedAppNames: Map<String, String> = emptyMap(),
    val sessionBlockAttempts: Int = 0,
    val lastBlockedPackage: String? = null,
    val lastBlockedAppName: String? = null,
    val lastBlockedAtMs: Long = 0L
) {
    fun remainingSeconds(nowMs: Long = System.currentTimeMillis()): Int {
        if (!isActive || sessionEndEpochMs <= 0L) return 0
        return ((sessionEndEpochMs - nowMs + 999L) / 1000L).toInt().coerceAtLeast(0)
    }

    fun isStillLocked(nowMs: Long = System.currentTimeMillis()): Boolean {
        return isActive && nowMs < sessionEndEpochMs
    }
}

/**
 * Shared persistent + reactive state bridge between FocusGrove UI, AppBlockMonitorService,
 * and BlockedAppLockActivity so app blocking continues reliably even when the UI is backgrounded.
 */
object StudyBlockStateStore {
    private const val PREFS_NAME = "focusgrove_study_block_state"
    private const val KEY_ACTIVE = "is_active"
    private const val KEY_STARTED_MS = "started_ms"
    private const val KEY_END_MS = "end_ms"
    private const val KEY_TOTAL_SECS = "total_secs"
    private const val KEY_SUBJECT = "subject"
    private const val KEY_SPECIES = "species"
    private const val KEY_HARD_LOCK = "hard_lock"
    private const val KEY_BLOCKED_MAP_JSON = "blocked_map_json"
    private const val KEY_ATTEMPTS = "session_attempts"
    private const val KEY_LAST_PKG = "last_blocked_pkg"
    private const val KEY_LAST_NAME = "last_blocked_name"
    private const val KEY_LAST_AT_MS = "last_blocked_at_ms"
    private const val KEY_PENDING_COUNTS_JSON = "pending_counts_json"

    private val _snapshot = MutableStateFlow(ActiveStudyBlockSnapshot())
    val snapshot: StateFlow<ActiveStudyBlockSnapshot> = _snapshot.asStateFlow()

    @Volatile
    private var hydrated = false

    @Synchronized
    fun ensureLoaded(context: Context): ActiveStudyBlockSnapshot {
        if (hydrated) return _snapshot.value
        val loaded = readFromPrefs(context)
        _snapshot.value = loaded
        hydrated = true
        return loaded
    }

    @Synchronized
    fun startSession(
        context: Context,
        sessionStartedAtMs: Long,
        sessionEndEpochMs: Long,
        totalDurationSeconds: Int,
        subject: String,
        speciesKey: String,
        hardLockEnabled: Boolean,
        blockedAppNames: Map<String, String>
    ) {
        val snap = ActiveStudyBlockSnapshot(
            isActive = true,
            sessionStartedAtMs = sessionStartedAtMs,
            sessionEndEpochMs = sessionEndEpochMs,
            totalDurationSeconds = totalDurationSeconds,
            subject = subject,
            speciesKey = speciesKey,
            hardLockEnabled = hardLockEnabled,
            blockedPackages = blockedAppNames.keys.toSet(),
            blockedAppNames = blockedAppNames,
            sessionBlockAttempts = 0,
            lastBlockedPackage = null,
            lastBlockedAppName = null,
            lastBlockedAtMs = 0L
        )
        _snapshot.value = snap
        hydrated = true
        writeToPrefs(context, snap)
    }

    @Synchronized
    fun updateBlockedApps(context: Context, blockedAppNames: Map<String, String>) {
        val current = ensureLoaded(context)
        if (!current.isActive) return
        val updated = current.copy(
            blockedPackages = blockedAppNames.keys.toSet(),
            blockedAppNames = blockedAppNames
        )
        _snapshot.value = updated
        writeToPrefs(context, updated)
    }

    @Synchronized
    fun recordBlockedAttempt(
        context: Context,
        packageName: String,
        appName: String
    ): ActiveStudyBlockSnapshot {
        val current = ensureLoaded(context)
        val now = System.currentTimeMillis()
        val updated = current.copy(
            sessionBlockAttempts = current.sessionBlockAttempts + 1,
            lastBlockedPackage = packageName,
            lastBlockedAppName = appName,
            lastBlockedAtMs = now
        )
        _snapshot.value = updated
        writeToPrefs(context, updated)

        // Accumulate per-package attempt count for Firestore sync when MainActivity resumes
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val pendingJson = prefs.getString(KEY_PENDING_COUNTS_JSON, "{}") ?: "{}"
        val obj = try {
            JSONObject(pendingJson)
        } catch (_: Exception) {
            JSONObject()
        }
        val prev = obj.optInt(packageName, 0)
        obj.put(packageName, prev + 1)
        prefs.edit().putString(KEY_PENDING_COUNTS_JSON, obj.toString()).apply()

        return updated
    }

    @Synchronized
    fun consumePendingBlockedCounts(context: Context): Map<String, Int> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val pendingJson = prefs.getString(KEY_PENDING_COUNTS_JSON, null) ?: return emptyMap()
        val result = mutableMapOf<String, Int>()
        try {
            val obj = JSONObject(pendingJson)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val pkg = keys.next()
                val count = obj.optInt(pkg, 0)
                if (count > 0) result[pkg] = count
            }
        } catch (_: Exception) {
            // Ignore malformed JSON
        }
        prefs.edit().remove(KEY_PENDING_COUNTS_JSON).apply()
        return result
    }

    @Synchronized
    fun clearSession(context: Context) {
        val cleared = ActiveStudyBlockSnapshot(isActive = false)
        _snapshot.value = cleared
        hydrated = true
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean(KEY_ACTIVE, false)
            .putLong(KEY_END_MS, 0L)
            .putInt(KEY_ATTEMPTS, 0)
            .apply()
    }

    private fun readFromPrefs(context: Context): ActiveStudyBlockSnapshot {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val active = prefs.getBoolean(KEY_ACTIVE, false)
        val endMs = prefs.getLong(KEY_END_MS, 0L)
        if (!active || endMs <= System.currentTimeMillis()) {
            return ActiveStudyBlockSnapshot(isActive = false)
        }
        val mapJson = prefs.getString(KEY_BLOCKED_MAP_JSON, "{}") ?: "{}"
        val map = mutableMapOf<String, String>()
        try {
            val obj = JSONObject(mapJson)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val pkg = keys.next()
                map[pkg] = obj.optString(pkg, pkg)
            }
        } catch (_: Exception) {
            // Ignore
        }
        return ActiveStudyBlockSnapshot(
            isActive = true,
            sessionStartedAtMs = prefs.getLong(KEY_STARTED_MS, 0L),
            sessionEndEpochMs = endMs,
            totalDurationSeconds = prefs.getInt(KEY_TOTAL_SECS, 0),
            subject = prefs.getString(KEY_SUBJECT, "Study") ?: "Study",
            speciesKey = prefs.getString(KEY_SPECIES, "emerald_pine") ?: "emerald_pine",
            hardLockEnabled = prefs.getBoolean(KEY_HARD_LOCK, false),
            blockedPackages = map.keys.toSet(),
            blockedAppNames = map,
            sessionBlockAttempts = prefs.getInt(KEY_ATTEMPTS, 0),
            lastBlockedPackage = prefs.getString(KEY_LAST_PKG, null),
            lastBlockedAppName = prefs.getString(KEY_LAST_NAME, null),
            lastBlockedAtMs = prefs.getLong(KEY_LAST_AT_MS, 0L)
        )
    }

    private fun writeToPrefs(context: Context, snap: ActiveStudyBlockSnapshot) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val mapObj = JSONObject()
        snap.blockedAppNames.forEach { (pkg, name) ->
            mapObj.put(pkg, name)
        }
        prefs.edit()
            .putBoolean(KEY_ACTIVE, snap.isActive)
            .putLong(KEY_STARTED_MS, snap.sessionStartedAtMs)
            .putLong(KEY_END_MS, snap.sessionEndEpochMs)
            .putInt(KEY_TOTAL_SECS, snap.totalDurationSeconds)
            .putString(KEY_SUBJECT, snap.subject)
            .putString(KEY_SPECIES, snap.speciesKey)
            .putBoolean(KEY_HARD_LOCK, snap.hardLockEnabled)
            .putString(KEY_BLOCKED_MAP_JSON, mapObj.toString())
            .putInt(KEY_ATTEMPTS, snap.sessionBlockAttempts)
            .putString(KEY_LAST_PKG, snap.lastBlockedPackage)
            .putString(KEY_LAST_NAME, snap.lastBlockedAppName)
            .putLong(KEY_LAST_AT_MS, snap.lastBlockedAtMs)
            .apply()
    }
}
