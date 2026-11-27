package com.example.data.local

import android.content.Context
import java.util.Locale

data class LocalAuthSession(
    val userId: String,
    val displayName: String,
    val email: String
)

/**
 * Persistent on-device sign-in session store used when an APK is built without
 * bundled Firebase config (app/google-services.json), so Sign In, Sign Out,
 * and account switching work reliably across app restarts.
 */
class LocalAuthSessionStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun currentSession(): LocalAuthSession? {
        if (!prefs.getBoolean(KEY_SIGNED_IN, false)) return null
        val uid = prefs.getString(KEY_UID, null)?.takeIf { it.isNotBlank() } ?: return null
        val name = prefs.getString(KEY_NAME, "Student").orEmpty().ifBlank { "Student" }
        val email = prefs.getString(KEY_EMAIL, "").orEmpty()
        return LocalAuthSession(userId = uid, displayName = name, email = email)
    }

    fun lastEmail(): String = prefs.getString(KEY_LAST_EMAIL, "").orEmpty()
    fun lastName(): String = prefs.getString(KEY_LAST_NAME, "").orEmpty()

    fun signIn(displayName: String, email: String): LocalAuthSession {
        val cleanEmail = email.trim().lowercase(Locale.US)
        val cleanName = displayName.trim().ifBlank {
            cleanEmail.substringBefore("@").replaceFirstChar { it.uppercase() }.ifBlank { "Student" }
        }.take(60)
        val uid = buildUserId(cleanEmail)
        prefs.edit()
            .putBoolean(KEY_SIGNED_IN, true)
            .putString(KEY_UID, uid)
            .putString(KEY_NAME, cleanName)
            .putString(KEY_EMAIL, cleanEmail)
            .putString(KEY_LAST_NAME, cleanName)
            .putString(KEY_LAST_EMAIL, cleanEmail)
            .apply()
        return LocalAuthSession(userId = uid, displayName = cleanName, email = cleanEmail)
    }

    fun signOut() {
        prefs.edit()
            .putBoolean(KEY_SIGNED_IN, false)
            .remove(KEY_UID)
            .remove(KEY_NAME)
            .remove(KEY_EMAIL)
            .apply()
    }

    private fun buildUserId(normalizedEmail: String): String {
        val slug = normalizedEmail.replace(Regex("[^a-z0-9]"), "_").take(36)
        return if (slug.isBlank()) LocalFocusGroveRepository.LOCAL_USER_ID else "local_$slug"
    }

    companion object {
        private const val PREFS_NAME = "focusgrove_local_auth"
        private const val KEY_SIGNED_IN = "is_signed_in"
        private const val KEY_UID = "uid"
        private const val KEY_NAME = "display_name"
        private const val KEY_EMAIL = "email"
        private const val KEY_LAST_NAME = "last_display_name"
        private const val KEY_LAST_EMAIL = "last_email"
    }
}
