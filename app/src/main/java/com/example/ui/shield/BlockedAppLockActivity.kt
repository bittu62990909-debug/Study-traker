package com.example.ui.shield

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Forest
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MainActivity
import com.example.R
import com.example.system.StudyBlockStateStore
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.BotanicalGlassBackdrop
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.FocusGroveTheme
import com.example.ui.theme.GlassCard
import com.example.ui.theme.GlassOutlinedButton
import com.example.ui.theme.GlassPrimaryButton
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.TealCrystal
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay

/**
 * Full-screen Glass "APP BLOCKED" lock screen shown immediately whenever the student
 * tries to open any selected blocked app while Study Mode is active.
 */
class BlockedAppLockActivity : ComponentActivity() {

    private val blockedAppNameState = mutableStateOf("Distracting App")
    private val previewModeState = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        readIntentExtras(intent)
        StudyBlockStateStore.ensureLoaded(this)

        setContent {
            FocusGroveTheme {
                BlockedAppLockScreen(
                    blockedAppName = blockedAppNameState.value,
                    isPreviewMode = previewModeState.value,
                    onReturnToStudy = {
                        if (previewModeState.value) {
                            finish()
                        } else {
                            val mainIntent = Intent(this, MainActivity::class.java).apply {
                                addFlags(
                                    Intent.FLAG_ACTIVITY_NEW_TASK or
                                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                                )
                            }
                            startActivity(mainIntent)
                            finish()
                        }
                    },
                    onGoHome = {
                        if (previewModeState.value) {
                            finish()
                        } else {
                            val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                                addCategory(Intent.CATEGORY_HOME)
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                            }
                            startActivity(homeIntent)
                            finish()
                        }
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readIntentExtras(intent)
    }

    private fun readIntentExtras(intent: Intent?) {
        val name = intent?.getStringExtra(EXTRA_BLOCKED_APP_NAME)
        if (!name.isNullOrBlank()) {
            blockedAppNameState.value = name
        }
        previewModeState.value = intent?.getBooleanExtra(EXTRA_PREVIEW_MODE, false) ?: false
    }

    companion object {
        const val EXTRA_BLOCKED_PACKAGE = "extra_blocked_package"
        const val EXTRA_BLOCKED_APP_NAME = "extra_blocked_app_name"
        const val EXTRA_PREVIEW_MODE = "extra_preview_mode"

        fun launchPreview(context: Context, appName: String) {
            val intent = Intent(context, BlockedAppLockActivity::class.java).apply {
                putExtra(EXTRA_BLOCKED_APP_NAME, appName)
                putExtra(EXTRA_PREVIEW_MODE, true)
            }
            context.startActivity(intent)
        }
    }
}

@Composable
private fun BlockedAppLockScreen(
    blockedAppName: String,
    isPreviewMode: Boolean,
    onReturnToStudy: () -> Unit,
    onGoHome: () -> Unit
) {
    val snapshot by StudyBlockStateStore.snapshot.collectAsStateWithLifecycle()
    var remainingSeconds by remember(snapshot, isPreviewMode) {
        mutableIntStateOf(
            if (isPreviewMode && !snapshot.isStillLocked()) 24 * 60 + 35
            else snapshot.remainingSeconds()
        )
    }

    // Live 1-second countdown while blocked screen is visible
    LaunchedEffect(snapshot.sessionEndEpochMs, snapshot.isActive, isPreviewMode) {
        if (isPreviewMode && !snapshot.isStillLocked()) {
            while (remainingSeconds > 0) {
                delay(1000L)
                remainingSeconds = (remainingSeconds - 1).coerceAtLeast(0)
            }
        } else {
            while (true) {
                val rem = snapshot.remainingSeconds()
                remainingSeconds = rem
                if (rem <= 0) break
                delay(500L)
            }
        }
    }

    val isUnlockedNow = !isPreviewMode && (!snapshot.isActive || remainingSeconds <= 0)

    // Prevent Back button from revealing the blocked app behind this lock screen!
    BackHandler(enabled = !isPreviewMode && !isUnlockedNow) {
        // Intentionally blocked until Study Mode finishes; student must return to Study Mode or Home.
    }

    val pulseTransition = rememberInfiniteTransition(label = "lock_pulse")
    val shieldScale by pulseTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400),
            repeatMode = RepeatMode.Reverse
        ),
        label = "shield_scale"
    )

    val mins = remainingSeconds / 60
    val secs = remainingSeconds % 60
    val clockText = String.format("%02d:%02d", mins, secs)
    val totalSecs = if (snapshot.totalDurationSeconds > 0) snapshot.totalDurationSeconds else 25 * 60
    val progress = ((totalSecs - remainingSeconds).toFloat() / totalSecs.toFloat()).coerceIn(0f, 1f)

    BotanicalGlassBackdrop {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            GlassCard(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .testTag("app_blocked_lock_card"),
                cornerRadius = 32.dp,
                tintColor = if (isUnlockedNow) EmeraldMint.copy(alpha = 0.16f) else CoralAlert.copy(alpha = 0.14f),
                borderAccent = if (isUnlockedNow) EmeraldMint.copy(alpha = 0.65f) else CoralAlert.copy(alpha = 0.65f),
                contentPadding = PaddingValues(24.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Prominent Status Pill
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(
                                if (isUnlockedNow) EmeraldMint.copy(alpha = 0.22f)
                                else CoralAlert.copy(alpha = 0.24f)
                            )
                            .border(
                                1.dp,
                                if (isUnlockedNow) EmeraldMint.copy(alpha = 0.6f)
                                else CoralAlert.copy(alpha = 0.7f),
                                CircleShape
                            )
                            .padding(horizontal = 16.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isUnlockedNow) Icons.Rounded.CheckCircle else Icons.Rounded.Block,
                            contentDescription = null,
                            tint = if (isUnlockedNow) EmeraldMint else CoralAlert,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isUnlockedNow) "STUDY COMPLETE · UNLOCKED" else "APP BLOCKED",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isUnlockedNow) EmeraldMint else CoralAlert,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    Spacer(Modifier.height(20.dp))

                    // Guardian Seal with Lock Overlay
                    Box(
                        modifier = Modifier
                            .size(116.dp)
                            .scale(if (isUnlockedNow) 1f else shieldScale),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(116.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.radialGradient(
                                        listOf(
                                            (if (isUnlockedNow) EmeraldMint else CoralAlert).copy(alpha = 0.35f),
                                            Color.Transparent
                                        )
                                    )
                                )
                        )
                        Image(
                            painter = painterResource(id = R.drawable.img_focus_guardian_1795577511008),
                            contentDescription = "FocusGrove Shield Guardian",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(94.dp)
                                .clip(CircleShape)
                                .border(
                                    2.dp,
                                    if (isUnlockedNow) EmeraldMint else CoralAlert,
                                    CircleShape
                                )
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(if (isUnlockedNow) EmeraldMint else CoralAlert),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isUnlockedNow) Icons.Rounded.CheckCircle else Icons.Rounded.Lock,
                                contentDescription = "Lock Status",
                                tint = Color(0xFF071512),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(18.dp))

                    Text(
                        text = if (isUnlockedNow) {
                            "$blockedAppName is Now Unlocked"
                        } else {
                            "$blockedAppName is Blocked"
                        },
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("blocked_app_title")
                    )

                    Spacer(Modifier.height(8.dp))

                    Text(
                        text = if (isUnlockedNow) {
                            "Great discipline! Your study session finished and your virtual tree is safely planted."
                        } else {
                            "Study Mode is running. You cannot open $blockedAppName until your study timer finishes."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        textAlign = TextAlign.Center
                    )

                    if (!isUnlockedNow) {
                        Spacer(Modifier.height(20.dp))

                        // Live Remaining Countdown Panel
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(22.dp))
                                .background(Color.White.copy(alpha = 0.06f))
                                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(22.dp))
                                .padding(horizontal = 18.dp, vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "UNLOCKS IN",
                                style = MaterialTheme.typography.labelSmall,
                                color = AmberGlow
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = clockText,
                                style = MaterialTheme.typography.displayMedium.copy(
                                    fontFamily = JetBrainsMonoFamily
                                ),
                                color = TextPrimary,
                                modifier = Modifier.testTag("blocked_remaining_clock")
                            )
                            Spacer(Modifier.height(10.dp))
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(CircleShape),
                                color = EmeraldMint,
                                trackColor = Color.White.copy(alpha = 0.14f)
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.Forest,
                                        contentDescription = null,
                                        tint = EmeraldMint,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = snapshot.subject.ifBlank { "Study Mode" },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TextSecondary
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.Shield,
                                        contentDescription = null,
                                        tint = TealCrystal,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = if (isPreviewMode) "Live Preview"
                                        else "Blocked #${snapshot.sessionBlockAttempts.coerceAtLeast(1)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TealCrystal
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(22.dp))

                    GlassPrimaryButton(
                        text = if (isPreviewMode) "Close Preview" else "Return to Study Mode",
                        icon = Icons.Rounded.Forest,
                        onClick = onReturnToStudy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("return_to_study_button")
                    )

                    if (!isPreviewMode && !isUnlockedNow) {
                        Spacer(Modifier.height(10.dp))
                        GlassOutlinedButton(
                            text = "Exit to Home Screen",
                            icon = Icons.Rounded.Home,
                            accentColor = TextSecondary,
                            onClick = onGoHome,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("exit_to_home_button")
                        )
                    }
                }
            }
        }
    }
}
