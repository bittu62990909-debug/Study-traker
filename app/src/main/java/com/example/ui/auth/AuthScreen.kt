package com.example.ui.auth

import android.accounts.AccountManager
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Forest
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.BotanicalGlassBackdrop
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.ForestObsidian
import com.example.ui.theme.GlassBorderHighlight
import com.example.ui.theme.GlassCard
import com.example.ui.theme.TealCrystal
import com.example.ui.theme.TextOnPrimary
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.glassTextFieldColors
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun resolveDefaultWebClientId(context: Context): String? {
    val resId = context.resources.getIdentifier(
        "default_web_client_id",
        "string",
        context.packageName
    )
    if (resId == 0) return null
    return try {
        context.getString(resId).takeIf { it.isNotBlank() }
    } catch (_: Exception) {
        null
    }
}

/**
 * 1. Silent Auto-Sign-In on Startup (single GetGoogleIdOption per request).
 */
fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager?,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    try {
        if (Firebase.auth.currentUser != null) {
            onAuthSuccess()
            return
        }
    } catch (_: Throwable) {
        onUnauthenticated()
        return
    }
    if (credentialManager == null) {
        onUnauthenticated()
        return
    }
    val activity = context.findActivity()
    if (activity == null) {
        onUnauthenticated()
        return
    }
    val clientId = resolveDefaultWebClientId(context)
    if (clientId == null) {
        onUnauthenticated()
        return
    }
    val request = try {
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()
        GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()
    } catch (_: Throwable) {
        onUnauthenticated()
        return
    }
    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                try {
                    Firebase.auth.currentUser?.getIdToken(false)?.await()
                } catch (_: Exception) {
                    // Best-effort token warm-up
                }
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            onUnauthenticated()
        }
    }
}

/**
 * 2. Interactive Google Sign-In using GetSignInWithGoogleOption (one option per request).
 */
fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager?,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {}
) {
    if (credentialManager == null) {
        onAuthError("Google Sign-In is unavailable on this device. Please update Google Play Services.")
        return
    }
    val clientId = resolveDefaultWebClientId(context)
    if (clientId == null) {
        onAuthError("Google Sign-In configuration missing: default_web_client_id not found")
        return
    }
    val request = try {
        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()
    } catch (t: Throwable) {
        onAuthError(t.localizedMessage ?: "Invalid Google Sign-In configuration")
        return
    }
    scope.launch {
        try {
            val activity = context.findActivity()
                ?: run {
                    onAuthError("Unable to launch sign-in from non-Activity context")
                    return@launch
                }
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                try {
                    // Force a fresh Firebase Auth ID token so Firestore streams authorize cleanly on re-login
                    Firebase.auth.currentUser?.getIdToken(true)?.await()
                } catch (e: Exception) {
                    Log.w("Auth", "ID token refresh skipped: ${e.message}")
                }
                onAuthSuccess()
            } else {
                onAuthError("Unexpected credential type received")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            onAuthCancelled()
        } catch (e: NoCredentialException) {
            Log.w("Auth", "No Google account available: ${e.message}", e)
            onAuthError("No Google account found on this device. Please sign in to Google in Phone Settings and try again.")
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.e("Auth", "Google Sign-In failed", t)
            onAuthError(t.localizedMessage ?: "Sign in failed. Please try again.")
        }
    }
}

/**
 * 3. Safe NonCancellable Sign-Out tearing down CredentialManager state before Firebase signOut.
 */
fun signOut(
    credentialManager: CredentialManager?,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager?.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                try {
                    Firebase.auth.signOut()
                } catch (_: Throwable) {
                    // Ignore if Firebase is unavailable
                }
                onSignOutComplete()
            }
        }
    }
}

@Composable
fun AuthScreen(
    skipAutoSignIn: Boolean = false,
    isCloudMode: Boolean = true,
    initialEmail: String = "",
    onAuthSuccess: () -> Unit = {},
    onLocalSignIn: (displayName: String, email: String) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context, isCloudMode) {
        if (!isCloudMode) null
        else try {
            CredentialManager.create(context)
        } catch (t: Throwable) {
            Log.w("Auth", "CredentialManager creation failed: ${t.message}")
            null
        }
    }

    var isCheckingAutoSignIn by remember(skipAutoSignIn, isCloudMode) {
        mutableStateOf(isCloudMode && !skipAutoSignIn)
    }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var localEmailInput by remember(initialEmail) { mutableStateOf(initialEmail) }
    var showManualEmailEntry by remember { mutableStateOf(false) }

    val deviceEmailPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        isLoading = false
        val chosenEmail = result.data
            ?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
            ?.trim()
            .orEmpty()
        if (result.resultCode == Activity.RESULT_OK && chosenEmail.contains("@")) {
            errorMessage = null
            onLocalSignIn("", chosenEmail)
        } else if (result.resultCode == Activity.RESULT_OK && chosenEmail.isNotBlank()) {
            errorMessage = "Please select a valid Google email account or enter your email below."
            showManualEmailEntry = true
        }
    }

    LaunchedEffect(skipAutoSignIn, isCloudMode) {
        if (!isCloudMode || skipAutoSignIn) {
            isCheckingAutoSignIn = false
            return@LaunchedEffect
        }
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = {
                isCheckingAutoSignIn = false
                onAuthSuccess()
            },
            onUnauthenticated = {
                isCheckingAutoSignIn = false
            },
            scope = scope
        )
    }

    BotanicalGlassBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.widthIn(max = 520.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(10.dp))

                // Hero Glass Sanctuary Frame
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .border(1.dp, GlassBorderHighlight.copy(alpha = 0.4f), RoundedCornerShape(28.dp))
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_glass_grove_hero_1795577505461),
                        contentDescription = "FocusGrove luminous glass forest sanctuary",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color.Transparent,
                                        ForestObsidian.copy(alpha = 0.78f)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(18.dp)
                    ) {
                        Text(
                            text = "FOCUSGROVE",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldMint
                        )
                        Text(
                            text = "Reclaim Your Focus.\nGrow Your Forest.",
                            style = MaterialTheme.typography.headlineMedium,
                            color = TextPrimary
                        )
                    }
                }

                Spacer(Modifier.height(20.dp))

                // Feature Pillars in Frosted Glass
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp)
                ) {
                    AuthFeatureRow(
                        icon = Icons.Rounded.Forest,
                        accent = EmeraldMint,
                        title = "Virtual Forest Focus Timer",
                        desc = "Plant a glowing tree during study blocks — stay focused to grow it, or exit early and it withers."
                    )
                    Spacer(Modifier.height(14.dp))
                    AuthFeatureRow(
                        icon = Icons.Rounded.Shield,
                        accent = TealCrystal,
                        title = "Distraction App Shield",
                        desc = "Restrict distracting social & video apps with Regain-style daily limits and strict lock mode."
                    )
                    Spacer(Modifier.height(14.dp))
                    AuthFeatureRow(
                        icon = Icons.Rounded.CalendarMonth,
                        accent = AmberGlow,
                        title = "Study Schedule, Reminders & Figures",
                        desc = "Organize subjects, receive smart reminders, hit goals, and inspect weekly focus analytics."
                    )
                }

                Spacer(Modifier.height(22.dp))

                // Glass Sign-In Card
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    tintColor = EmeraldMint.copy(alpha = 0.14f),
                    contentPadding = PaddingValues(20.dp)
                ) {
                        Text(
                            text = if (isCloudMode) "Sync Your Grove Across Devices" else "Sign In with Your Email",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (isCloudMode) {
                                "Sign in with Google to back up your study timetable, goals, focus streaks, and virtual trees."
                            } else {
                                "Tap below to choose any Google email from your phone and sign in instantly."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(16.dp))

                        if (isCloudMode) {
                            Button(
                                onClick = {
                                    errorMessage = null
                                    isLoading = true
                                    onGoogleSignInClicked(
                                        context = context,
                                        credentialManager = credentialManager,
                                        onAuthSuccess = {
                                            isLoading = false
                                            onAuthSuccess()
                                        },
                                        onAuthError = { msg ->
                                            isLoading = false
                                            errorMessage = msg
                                        },
                                        scope = scope,
                                        onAuthCancelled = {
                                            isLoading = false
                                        }
                                    )
                                },
                                enabled = !isLoading && !isCheckingAutoSignIn,
                                shape = RoundedCornerShape(18.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldMint,
                                    contentColor = TextOnPrimary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 54.dp)
                                    .testTag("google_sign_in_button")
                            ) {
                                if (isLoading || isCheckingAutoSignIn) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        color = TextOnPrimary,
                                        strokeWidth = 2.5.dp
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        text = if (isCheckingAutoSignIn) "Checking session..." else "Signing in...",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Email,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = "Sign in with Google",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        } else {
                            Button(
                                onClick = {
                                    errorMessage = null
                                    isLoading = true
                                    try {
                                        val pickerIntent = AccountManager.newChooseAccountIntent(
                                            null,
                                            null,
                                            arrayOf("com.google"),
                                            "Choose an email account to sign in to FocusGrove",
                                            null,
                                            null,
                                            null
                                        )
                                        deviceEmailPickerLauncher.launch(pickerIntent)
                                    } catch (e: Exception) {
                                        isLoading = false
                                        showManualEmailEntry = true
                                        errorMessage = "Could not open phone email picker. Enter your email below."
                                    }
                                },
                                enabled = !isLoading,
                                shape = RoundedCornerShape(18.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldMint,
                                    contentColor = TextOnPrimary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 54.dp)
                                    .testTag("google_sign_in_button")
                            ) {
                                if (isLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        color = TextOnPrimary,
                                        strokeWidth = 2.5.dp
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        text = "Opening phone emails...",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Email,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = "Sign in with Email",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Spacer(Modifier.height(6.dp))

                            TextButton(
                                onClick = {
                                    showManualEmailEntry = !showManualEmailEntry
                                    errorMessage = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = if (showManualEmailEntry) "Hide manual email input" else "Or enter another email manually",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TealCrystal
                                )
                            }

                            if (showManualEmailEntry) {
                                Spacer(Modifier.height(4.dp))
                                OutlinedTextField(
                                    value = localEmailInput,
                                    onValueChange = {
                                        localEmailInput = it.take(100)
                                        errorMessage = null
                                    },
                                    label = { Text("Email Address") },
                                    placeholder = { Text("e.g. student@gmail.com") },
                                    singleLine = true,
                                    colors = glassTextFieldColors(),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("local_sign_in_email_input")
                                )
                                Spacer(Modifier.height(10.dp))
                                Button(
                                    onClick = {
                                        val cleanEmail = localEmailInput.trim()
                                        if (cleanEmail.isBlank() || !cleanEmail.contains("@") || !cleanEmail.contains(".")) {
                                            errorMessage = "Please enter a valid email address to sign in."
                                        } else {
                                            errorMessage = null
                                            onLocalSignIn("", cleanEmail)
                                        }
                                    },
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = TealCrystal,
                                        contentColor = TextOnPrimary
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("local_sign_in_button")
                                ) {
                                    Text(
                                        text = "Continue with Email",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                    if (errorMessage != null) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = errorMessage!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = CoralAlert,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun AuthFeatureRow(
    icon: ImageVector,
    accent: Color,
    title: String,
    desc: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(accent.copy(alpha = 0.16f))
                .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = desc,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
    }
}
