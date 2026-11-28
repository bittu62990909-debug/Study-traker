package com.example.ui.focus

import android.app.Activity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Forest
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.Announcement
import com.example.data.model.BlockedAppRule
import com.example.data.model.StudyCatalog
import com.example.data.model.StudyGoal
import com.example.data.model.TreeSpecies
import com.example.data.model.UserProfile
import com.example.system.DistractionShieldManager
import com.example.system.FocusSoundscape
import com.example.system.InstalledAppInfo
import com.example.system.ReminderScheduler
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.ForestDeep
import com.example.ui.theme.GlassBorderHighlight
import com.example.ui.theme.GlassCard
import com.example.ui.theme.GlassOutlinedButton
import com.example.ui.theme.GlassPillChip
import com.example.ui.theme.GlassPrimaryButton
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.TealCrystal
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WitheredAsh
import com.example.ui.theme.parseHexColorSafe
import com.example.viewmodel.FocusPhase
import com.example.viewmodel.FocusTimerUiState
import kotlin.math.roundToInt

@Composable
fun FocusTimerScreen(
    profile: UserProfile?,
    timerState: FocusTimerUiState,
    goals: List<StudyGoal>,
    blockedApps: List<BlockedAppRule>,
    announcements: List<Announcement>,
    isAdmin: Boolean,
    hasProAccess: Boolean,
    onSelectMinutes: (Int) -> Unit,
    onSelectSubject: (String) -> Unit,
    onSelectGoal: (String?) -> Unit,
    onSelectSpecies: (TreeSpecies) -> Unit,
    onSelectSoundscape: (FocusSoundscape) -> Unit,
    onToggleSoundPlayback: () -> Unit,
    onChangeSoundVolume: (Float) -> Unit,
    onToggleHardLock: (Boolean) -> Unit,
    onToggleOrAddBlockedApp: (packageName: String, appName: String, category: String, limitMins: Int) -> Unit,
    onStartFocus: () -> Unit,
    onGiveUp: () -> Unit,
    onResetToIdle: () -> Unit,
    onOpenShieldTab: () -> Unit,
    onOpenSubscription: () -> Unit,
    onOpenAdminPanel: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    var showGiveUpDialog by remember { mutableStateOf(false) }
    var showAppPickerDialog by remember { mutableStateOf(false) }
    var installedApps by remember { mutableStateOf<List<InstalledAppInfo>>(emptyList()) }
    var appSearchQuery by remember { mutableStateOf("") }
    var systemStatus by remember { mutableStateOf(DistractionShieldManager.getSystemStatus(context)) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                systemStatus = DistractionShieldManager.getSystemStatus(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val activeBlockedApps = remember(blockedApps) { blockedApps.filter { it.blockDuringFocus } }
    val blockedPackagesMap = remember(blockedApps) { blockedApps.associateBy { it.packageName } }
    val activeGoals = remember(goals) { goals.filter { it.status == "active" } }
    val unlockedSpecies = profile?.unlockedSpecies ?: listOf(
        TreeSpecies.EMERALD_PINE.key,
        TreeSpecies.GOLDEN_GINKGO.key
    )

    val mins = timerState.remainingSeconds / 60
    val secs = timerState.remainingSeconds % 60
    val formattedClock = String.format("%02d:%02d", mins, secs)

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Status Ribbon: Greeting + Coins + Streak
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "FOCUS SANCTUARY",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldMint
                    )
                    Text(
                        text = "Hi, ${profile?.displayName?.ifBlank { "Student" } ?: "Student"}",
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isAdmin) {
                        IconButton(
                            onClick = onOpenAdminPanel,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(AmberGlow.copy(alpha = 0.18f))
                                .border(1.dp, AmberGlow.copy(alpha = 0.5f), CircleShape)
                                .testTag("header_admin_panel_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AdminPanelSettings,
                                contentDescription = "Open Admin Panel",
                                tint = AmberGlow,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (hasProAccess) EmeraldMint.copy(alpha = 0.18f) else AmberGlow.copy(alpha = 0.20f))
                            .border(
                                1.dp,
                                if (hasProAccess) EmeraldMint.copy(alpha = 0.55f) else AmberGlow.copy(alpha = 0.65f),
                                CircleShape
                            )
                            .clickable(onClick = onOpenSubscription)
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("header_pro_badge"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WorkspacePremium,
                            contentDescription = "Subscription",
                            tint = if (hasProAccess) EmeraldMint else AmberGlow,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (hasProAccess) "PRO" else "Go Pro",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (hasProAccess) EmeraldMint else AmberGlow,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    MetricPillBadge(
                        icon = Icons.Rounded.LocalFireDepartment,
                        value = "${profile?.currentStreak ?: 0}d",
                        accent = AmberGlow
                    )
                    MetricPillBadge(
                        icon = Icons.Rounded.MonetizationOn,
                        value = "${profile?.coins ?: 50}",
                        accent = EmeraldMint
                    )
                }
            }

            val topAnnouncement = announcements.firstOrNull()
            if (topAnnouncement != null && timerState.phase == FocusPhase.IDLE) {
                Spacer(Modifier.height(12.dp))
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 18.dp,
                    tintColor = AmberGlow.copy(alpha = 0.14f),
                    borderAccent = AmberGlow.copy(alpha = 0.5f),
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            imageVector = Icons.Rounded.Campaign,
                            contentDescription = "Announcement",
                            tint = AmberGlow,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = topAnnouncement.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            Text(
                                text = topAnnouncement.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Centerpiece Glass Terrarium Dome + Virtual Tree
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 30.dp,
                tintColor = when (timerState.phase) {
                    FocusPhase.WITHERED_ALERT -> CoralAlert.copy(alpha = 0.14f)
                    FocusPhase.GROWN_CELEBRATION -> AmberGlow.copy(alpha = 0.14f)
                    FocusPhase.RUNNING -> EmeraldMint.copy(alpha = 0.12f)
                    FocusPhase.IDLE -> Color.Transparent
                },
                contentPadding = PaddingValues(18.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Growth Stage Status Pill
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(1.dp, GlassBorderHighlight.copy(alpha = 0.25f), CircleShape)
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = when (timerState.phase) {
                                FocusPhase.WITHERED_ALERT -> Icons.Rounded.WarningAmber
                                FocusPhase.GROWN_CELEBRATION -> Icons.Rounded.AutoAwesome
                                else -> Icons.Rounded.Forest
                            },
                            contentDescription = null,
                            tint = when (timerState.phase) {
                                FocusPhase.WITHERED_ALERT -> CoralAlert
                                FocusPhase.GROWN_CELEBRATION -> AmberGlow
                                else -> EmeraldMint
                            },
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = timerState.growthStageLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = TextPrimary
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    // Animated Virtual Tree Canvas Dome
                    Box(
                        modifier = Modifier
                            .size(236.dp)
                            .testTag("virtual_tree_terrarium"),
                        contentAlignment = Alignment.Center
                    ) {
                        VirtualTreeTerrariumCanvas(
                            progress = timerState.progress,
                            species = timerState.selectedSpecies,
                            isRunning = timerState.phase == FocusPhase.RUNNING,
                            isWithered = timerState.phase == FocusPhase.WITHERED_ALERT,
                            isCompleted = timerState.phase == FocusPhase.GROWN_CELEBRATION
                        )
                    }

                    Spacer(Modifier.height(8.dp))

                    // Precision Countdown Clock
                    Text(
                        text = formattedClock,
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontFamily = JetBrainsMonoFamily
                        ),
                        color = when (timerState.phase) {
                            FocusPhase.WITHERED_ALERT -> WitheredAsh
                            FocusPhase.GROWN_CELEBRATION -> AmberGlow
                            else -> TextPrimary
                        },
                        modifier = Modifier.testTag("focus_timer_clock")
                    )

                    Text(
                        text = "${timerState.selectedSpecies.displayName} · ${timerState.subject}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )

                    Spacer(Modifier.height(16.dp))

                    // Phase-specific Primary Action Controls
                    when (timerState.phase) {
                        FocusPhase.IDLE -> {
                            GlassPrimaryButton(
                                text = "Plant Tree & Start Focus",
                                icon = Icons.Rounded.PlayArrow,
                                onClick = {
                                    if (timerState.strictModeEnabled && timerState.pinScreenOnFocus) {
                                        DistractionShieldManager.tryStartAppPinning(activity)
                                    }
                                    if (timerState.strictModeEnabled) {
                                        DistractionShieldManager.setFocusDndEnabled(context, true)
                                    }
                                    onStartFocus()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("start_focus_button")
                            )
                        }

                        FocusPhase.RUNNING -> {
                            // Active App Blocker Banner
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(EmeraldMint.copy(alpha = 0.12f))
                                    .border(1.dp, EmeraldMint.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (activeBlockedApps.isNotEmpty()) Icons.Rounded.Block else Icons.Rounded.Shield,
                                    contentDescription = "App Blocker Active",
                                    tint = EmeraldMint,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (activeBlockedApps.isNotEmpty()) {
                                            "APP BLOCKER ACTIVE · ${activeBlockedApps.size} apps locked"
                                        } else if (timerState.strictModeEnabled) {
                                            "Deep Focus Shield Active"
                                        } else {
                                            "Gentle Focus Mode Active"
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = when {
                                            timerState.sessionBlockedAttempts > 0 ->
                                                "Blocked ${timerState.sessionBlockedAttempts}x (${timerState.lastBlockedAppName ?: "App"}) · Locked until 00:00"
                                            activeBlockedApps.isNotEmpty() ->
                                                "Opening any selected app will show APP BLOCKED until study ends."
                                            else ->
                                                "Stay focused to grow your ${timerState.selectedSpecies.displayName}."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }

                            Spacer(Modifier.height(12.dp))

                            // Live Focus Soundscape Mixer Bar (switch sounds, mute/play & adjust volume mid-session!)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(TealCrystal.copy(alpha = 0.10f))
                                    .border(1.dp, TealCrystal.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = if (timerState.isSoundPlaying) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                                            contentDescription = "Focus Sound",
                                            tint = if (timerState.isSoundPlaying) EmeraldMint else TextSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Column {
                                            Text(
                                                text = if (timerState.isSoundPlaying) {
                                                    "Playing · ${timerState.selectedSoundscape.label}"
                                                } else {
                                                    "Focus Sound · ${timerState.selectedSoundscape.label}"
                                                },
                                                style = MaterialTheme.typography.labelLarge,
                                                color = TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "Tap any sound below or adjust volume live",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextSecondary
                                            )
                                        }
                                    }
                                    GlassPillChip(
                                        label = if (timerState.isSoundPlaying) "Mute" else "Play",
                                        selected = timerState.isSoundPlaying,
                                        icon = if (timerState.isSoundPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                        accentColor = if (timerState.isSoundPlaying) EmeraldMint else TealCrystal,
                                        onClick = onToggleSoundPlayback,
                                        modifier = Modifier.testTag("running_sound_toggle_button")
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    FocusSoundscape.entries.forEach { sound ->
                                        val locked = sound.isPrimeOnly && !hasProAccess
                                        GlassPillChip(
                                            label = if (locked) "${sound.label} ★" else sound.label,
                                            selected = timerState.selectedSoundscape == sound && (sound == FocusSoundscape.SILENT || timerState.isSoundPlaying),
                                            onClick = {
                                                if (locked) onOpenSubscription() else onSelectSoundscape(sound)
                                            },
                                            accentColor = if (locked) AmberGlow else TealCrystal
                                        )
                                    }
                                }
                                if (timerState.selectedSoundscape != FocusSoundscape.SILENT) {
                                    Spacer(Modifier.height(4.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.VolumeUp,
                                            contentDescription = "Sound volume",
                                            tint = TealCrystal,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Slider(
                                            value = timerState.soundscapeVolume,
                                            onValueChange = onChangeSoundVolume,
                                            valueRange = 0.05f..1.0f,
                                            colors = SliderDefaults.colors(
                                                thumbColor = TealCrystal,
                                                activeTrackColor = TealCrystal,
                                                inactiveTrackColor = Color.White.copy(alpha = 0.16f)
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("running_sound_volume_slider")
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "${(timerState.soundscapeVolume * 100).roundToInt()}%",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                            color = TealCrystal
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(14.dp))

                            if (timerState.hardLockEnabled && hasProAccess) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(CoralAlert.copy(alpha = 0.14f))
                                        .border(1.dp, CoralAlert.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                                        .padding(horizontal = 16.dp, vertical = 13.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = "Hard Study Lock",
                                        tint = CoralAlert,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "Hard Lock ON · Apps unlock at 00:00",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = CoralAlert,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            } else {
                                GlassOutlinedButton(
                                    text = "Give Up (Tree Will Wither)",
                                    icon = Icons.Rounded.WarningAmber,
                                    accentColor = CoralAlert,
                                    onClick = { showGiveUpDialog = true },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("give_up_focus_button")
                                )
                            }
                        }

                        FocusPhase.GROWN_CELEBRATION -> {
                            Text(
                                text = "Incredible focus! Your ${timerState.selectedSpecies.displayName} is now planted in your virtual forest.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                MetricPillBadge(
                                    icon = Icons.Rounded.MonetizationOn,
                                    value = if (timerState.lastPrimeBonusCoins > 0) {
                                        "+${timerState.lastCoinsEarned} Coins · 2× PRIME"
                                    } else {
                                        "+${timerState.lastCoinsEarned} Coins"
                                    },
                                    accent = AmberGlow
                                )
                                MetricPillBadge(
                                    icon = Icons.Rounded.Forest,
                                    value = "${timerState.lastFocusedMinutes}m Grown",
                                    accent = EmeraldMint
                                )
                            }
                            Spacer(Modifier.height(16.dp))
                            GlassPrimaryButton(
                                text = "Plant Another Tree",
                                icon = Icons.Rounded.Refresh,
                                onClick = {
                                    DistractionShieldManager.tryStopAppPinning(activity)
                                    DistractionShieldManager.setFocusDndEnabled(context, false)
                                    onResetToIdle()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("plant_another_tree_button")
                            )
                        }

                        FocusPhase.WITHERED_ALERT -> {
                            Text(
                                text = timerState.witherReason
                                    ?: "Your virtual tree withered because the focus session ended early.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = CoralAlert,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "A withered tree has been logged in your forest. Take a breath and plant a fresh seed!",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(16.dp))
                            GlassPrimaryButton(
                                text = "Plant Fresh Seed",
                                icon = Icons.Rounded.Refresh,
                                onClick = {
                                    DistractionShieldManager.tryStopAppPinning(activity)
                                    DistractionShieldManager.setFocusDndEnabled(context, false)
                                    onResetToIdle()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("retry_focus_button")
                            )
                        }
                    }
                }
            }

            // Idle Configuration Controls (hidden while actively focusing for distraction-free minimalism!)
            AnimatedVisibility(visible = timerState.phase == FocusPhase.IDLE) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(Modifier.height(16.dp))

                    // Study Timer Duration Card
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Study Duration",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            Text(
                                text = "${timerState.plannedMinutes} minutes",
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = EmeraldMint
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Slider(
                            value = timerState.plannedMinutes.toFloat().coerceIn(5f, if (hasProAccess) 120f else 45f),
                            onValueChange = { onSelectMinutes(it.roundToInt()) },
                            valueRange = 5f..(if (hasProAccess) 120f else 45f),
                            colors = SliderDefaults.colors(
                                thumbColor = EmeraldMint,
                                activeTrackColor = EmeraldMint,
                                inactiveTrackColor = Color.White.copy(alpha = 0.16f)
                            ),
                            modifier = Modifier.testTag("duration_slider")
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                Triple(1, "1m Demo", false),
                                Triple(15, "15m", false),
                                Triple(25, "25m", false),
                                Triple(45, "45m", false),
                                Triple(60, if (hasProAccess) "60m" else "60m ★", true),
                                Triple(90, if (hasProAccess) "90m" else "90m ★", true),
                                Triple(120, if (hasProAccess) "120m" else "120m ★", true)
                            ).forEach { (minsPreset, label, isPrimeDuration) ->
                                GlassPillChip(
                                    label = label,
                                    selected = timerState.plannedMinutes == minsPreset,
                                    onClick = {
                                        if (isPrimeDuration && !hasProAccess) {
                                            onOpenSubscription()
                                        } else {
                                            onSelectMinutes(minsPreset)
                                        }
                                    },
                                    accentColor = if (minsPreset == 1 || (isPrimeDuration && !hasProAccess)) AmberGlow else EmeraldMint
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    // Ambient Focus Soundscapes Card (Live Preview + Volume Control)
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        tintColor = if (timerState.isSoundPlaying) EmeraldMint.copy(alpha = 0.10f) else TealCrystal.copy(alpha = 0.08f),
                        borderAccent = if (timerState.isSoundPlaying) EmeraldMint.copy(alpha = 0.55f) else GlassBorderHighlight.copy(alpha = 0.35f)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = if (timerState.isSoundPlaying) Icons.Rounded.VolumeUp else Icons.Rounded.MusicNote,
                                    contentDescription = "Focus Soundscapes",
                                    tint = if (timerState.isSoundPlaying) EmeraldMint else TealCrystal,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "Focus Soundscape",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = TextPrimary
                                        )
                                        if (timerState.isSoundPlaying) {
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = "PLAYING",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(0xFF071512),
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(EmeraldMint)
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = timerState.selectedSoundscape.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            GlassPillChip(
                                label = if (timerState.isSoundPlaying) "Stop" else "Test",
                                selected = timerState.isSoundPlaying,
                                icon = if (timerState.isSoundPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                accentColor = if (timerState.isSoundPlaying) EmeraldMint else TealCrystal,
                                onClick = onToggleSoundPlayback,
                                modifier = Modifier.testTag("idle_sound_preview_button")
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FocusSoundscape.entries.forEach { sound ->
                                val locked = sound.isPrimeOnly && !hasProAccess
                                val isSelected = timerState.selectedSoundscape == sound
                                GlassPillChip(
                                    label = if (locked) "${sound.label} ★" else sound.label,
                                    selected = isSelected,
                                    onClick = {
                                        if (locked) onOpenSubscription() else onSelectSoundscape(sound)
                                    },
                                    accentColor = when {
                                        locked -> AmberGlow
                                        isSelected && timerState.isSoundPlaying -> EmeraldMint
                                        else -> TealCrystal
                                    }
                                )
                            }
                        }
                        if (timerState.selectedSoundscape != FocusSoundscape.SILENT) {
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.VolumeUp,
                                    contentDescription = "Soundscape Volume",
                                    tint = TealCrystal,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Slider(
                                    value = timerState.soundscapeVolume,
                                    onValueChange = onChangeSoundVolume,
                                    valueRange = 0.05f..1.0f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = EmeraldMint,
                                        activeTrackColor = EmeraldMint,
                                        inactiveTrackColor = Color.White.copy(alpha = 0.16f)
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("idle_sound_volume_slider")
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "${(timerState.soundscapeVolume * 100).roundToInt()}%",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = EmeraldMint
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    // Subject & Linked Goal Card
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Studying Subject",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StudyCatalog.subjects.forEach { preset ->
                                GlassPillChip(
                                    label = preset.name,
                                    selected = timerState.subject == preset.name,
                                    accentColor = parseHexColorSafe(preset.colorHex, EmeraldMint),
                                    onClick = { onSelectSubject(preset.name) }
                                )
                            }
                        }

                        if (activeGoals.isNotEmpty()) {
                            Spacer(Modifier.height(14.dp))
                            Text(
                                text = "Link to Study Goal (auto-logs minutes)",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                GlassPillChip(
                                    label = "None",
                                    selected = timerState.linkedGoalId == null,
                                    onClick = { onSelectGoal(null) }
                                )
                                activeGoals.forEach { goal ->
                                    GlassPillChip(
                                        label = goal.title.take(22),
                                        selected = timerState.linkedGoalId == goal.id,
                                        icon = Icons.Rounded.Flag,
                                        accentColor = AmberGlow,
                                        onClick = { onSelectGoal(goal.id) }
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    // Distraction App Blocker & Study Lock Card
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        tintColor = TealCrystal.copy(alpha = 0.08f)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Block,
                                    contentDescription = null,
                                    tint = CoralAlert,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "Study Mode App Blocker",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = "${activeBlockedApps.size} apps will show APP BLOCKED until 00:00",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                            GlassPillChip(
                                label = "Pick Apps",
                                selected = true,
                                icon = Icons.Rounded.Add,
                                accentColor = TealCrystal,
                                onClick = {
                                    installedApps = DistractionShieldManager.queryInstalledLauncherApps(context)
                                    appSearchQuery = ""
                                    showAppPickerDialog = true
                                },
                                modifier = Modifier.testTag("focus_pick_apps_button")
                            )
                        }

                        // Quick Selected Blocked Apps Chips Row
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (activeBlockedApps.isEmpty()) {
                                StudyCatalog.popularDistractingApps.take(4).forEach { preset ->
                                    GlassPillChip(
                                        label = preset.appName,
                                        selected = false,
                                        icon = Icons.Rounded.Add,
                                        accentColor = CoralAlert,
                                        onClick = {
                                            onToggleOrAddBlockedApp(
                                                preset.packageName,
                                                preset.appName,
                                                preset.category,
                                                preset.defaultLimitMinutes
                                            )
                                        }
                                    )
                                }
                            } else {
                                activeBlockedApps.forEach { rule ->
                                    GlassPillChip(
                                        label = rule.appName,
                                        selected = true,
                                        icon = Icons.Rounded.Block,
                                        accentColor = CoralAlert,
                                        onClick = {
                                            onToggleOrAddBlockedApp(
                                                rule.packageName,
                                                rule.appName,
                                                rule.category,
                                                rule.dailyLimitMinutes
                                            )
                                        }
                                    )
                                }
                            }
                        }

                        // Blocker Permissions Readiness Banner (Usage Access + Display Over Other Apps)
                        if (!systemStatus.instantAppBlockerReady) {
                            Spacer(Modifier.height(12.dp))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(AmberGlow.copy(alpha = 0.12f))
                                    .border(1.dp, AmberGlow.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                                    .padding(12.dp)
                            ) {
                                Text(
                                    text = "Enable Instant App Blocking on Android",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = AmberGlow
                                )
                                Text(
                                    text = "Allow both permissions so selected apps immediately show APP BLOCKED when opened:",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    GlassPillChip(
                                        label = if (systemStatus.usageAccessGranted) "Usage ✓" else "1. Usage Access",
                                        selected = systemStatus.usageAccessGranted,
                                        icon = if (systemStatus.usageAccessGranted) Icons.Rounded.CheckCircle else Icons.Rounded.Apps,
                                        accentColor = if (systemStatus.usageAccessGranted) EmeraldMint else AmberGlow,
                                        onClick = { DistractionShieldManager.openUsageAccessSettings(context) },
                                        modifier = Modifier.testTag("enable_usage_access_chip")
                                    )
                                    GlassPillChip(
                                        label = if (systemStatus.overlayAccessGranted) "Overlay ✓" else "2. Block Screen",
                                        selected = systemStatus.overlayAccessGranted,
                                        icon = if (systemStatus.overlayAccessGranted) Icons.Rounded.CheckCircle else Icons.Rounded.Layers,
                                        accentColor = if (systemStatus.overlayAccessGranted) EmeraldMint else AmberGlow,
                                        onClick = { DistractionShieldManager.openOverlayPermissionSettings(context) },
                                        modifier = Modifier.testTag("enable_overlay_chip")
                                    )
                                }
                            }
                        } else {
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(EmeraldMint.copy(alpha = 0.12f))
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = EmeraldMint,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Instant APP BLOCKED Shield Ready",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = EmeraldMint
                                )
                            }
                        }

                        Spacer(Modifier.height(12.dp))

                        // Hard Study Lock Switch (No early exit until study finishes!)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = CoralAlert,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = if (hasProAccess) "Hard Study Lock (No Early Unlock)" else "Hard Study Lock (Pro)",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = "Blocked apps stay locked until study timer hits 00:00",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                            Switch(
                                checked = timerState.hardLockEnabled && hasProAccess,
                                onCheckedChange = { enabled ->
                                    if (!hasProAccess && enabled) {
                                        onOpenSubscription()
                                    } else {
                                        onToggleHardLock(enabled)
                                    }
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = ForestDeep,
                                    checkedTrackColor = CoralAlert
                                ),
                                modifier = Modifier.testTag("hard_lock_switch")
                            )
                        }

                        Spacer(Modifier.height(6.dp))
                        TextButton(
                            onClick = onOpenShieldTab,
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Text(
                                text = "Manage Blocked Apps & Test 'APP BLOCKED' Screen →",
                                style = MaterialTheme.typography.labelLarge,
                                color = TealCrystal
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    // Virtual Tree Species Picker (Forest Reward System)
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Choose Virtual Tree",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            Text(
                                text = if (hasProAccess) "All 5 Pro Unlocked" else "${unlockedSpecies.size}/${TreeSpecies.entries.size} Unlocked",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (hasProAccess) AmberGlow else EmeraldMint
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            TreeSpecies.entries.forEach { species ->
                                val isUnlocked = hasProAccess || species.key in unlockedSpecies || species.unlockCost == 0
                                val isSelected = timerState.selectedSpecies == species
                                val speciesAccent = parseHexColorSafe(species.canopyPrimaryHex, EmeraldMint)
                                Column(
                                    modifier = Modifier
                                        .width(114.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(
                                            if (isSelected) speciesAccent.copy(alpha = 0.22f)
                                            else Color.White.copy(alpha = 0.05f)
                                        )
                                        .border(
                                            width = if (isSelected) 1.5.dp else 1.dp,
                                            color = if (isSelected) speciesAccent else Color.White.copy(alpha = 0.14f),
                                            shape = RoundedCornerShape(18.dp)
                                        )
                                        .clickable { onSelectSpecies(species) }
                                        .padding(10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    MiniTreeIconCanvas(
                                        species = species,
                                        isWithered = false,
                                        modifier = Modifier.size(54.dp)
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = species.displayName,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = if (isUnlocked) {
                                            if (isSelected) "Selected" else if (hasProAccess) "Pro Free" else "Owned"
                                        } else {
                                            "${species.unlockCost} Coins"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isUnlocked) EmeraldMint else AmberGlow
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    if (showAppPickerDialog) {
        val filteredInstalled = remember(installedApps, appSearchQuery) {
            val q = appSearchQuery.trim()
            if (q.isBlank()) installedApps
            else installedApps.filter {
                it.appName.contains(q, ignoreCase = true) || it.packageName.contains(q, ignoreCase = true)
            }
        }
        AlertDialog(
            onDismissRequest = { showAppPickerDialog = false },
            containerColor = ForestDeep,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Select Apps to Block in Study Mode") },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = appSearchQuery,
                        onValueChange = { appSearchQuery = it },
                        placeholder = { Text("Search installed apps...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = EmeraldMint,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    if (filteredInstalled.isEmpty()) {
                        Text(
                            text = "No matching apps found on device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.height(310.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(filteredInstalled, key = { it.packageName }) { app ->
                                val isSelected = blockedPackagesMap[app.packageName]?.blockDuringFocus == true
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            if (isSelected) CoralAlert.copy(alpha = 0.16f)
                                            else Color.White.copy(alpha = 0.06f)
                                        )
                                        .border(
                                            1.dp,
                                            if (isSelected) CoralAlert.copy(alpha = 0.5f)
                                            else Color.White.copy(alpha = 0.10f),
                                            RoundedCornerShape(14.dp)
                                        )
                                        .clickable {
                                            onToggleOrAddBlockedApp(app.packageName, app.appName, "Phone App", 30)
                                        }
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = app.appName,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (app.todayUsageMinutes > 0) "${app.todayUsageMinutes}m used today" else app.packageName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Icon(
                                        imageVector = if (isSelected) Icons.Rounded.Block else Icons.Rounded.Add,
                                        contentDescription = "Toggle block",
                                        tint = if (isSelected) CoralAlert else EmeraldMint
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAppPickerDialog = false }) {
                    Text("Done (${activeBlockedApps.size} Blocked)", color = EmeraldMint, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showGiveUpDialog) {
        AlertDialog(
            onDismissRequest = { showGiveUpDialog = false },
            containerColor = ForestDeep,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = CoralAlert
                )
            },
            title = { Text("Exit Focus Session Early?") },
            text = {
                Text(
                    "Your ${timerState.selectedSpecies.displayName} is still growing! Ending now will wither the tree permanently in your virtual forest and award 0 Focus Coins."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showGiveUpDialog = false
                        DistractionShieldManager.tryStopAppPinning(activity)
                        DistractionShieldManager.setFocusDndEnabled(context, false)
                        onGiveUp()
                    },
                    modifier = Modifier.testTag("confirm_give_up_button")
                ) {
                    Text("Wither Tree & Exit", color = CoralAlert, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showGiveUpDialog = false }) {
                    Text("Keep Focusing", color = EmeraldMint, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }
}

@Composable
private fun MetricPillBadge(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    value: String,
    accent: Color
) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(accent.copy(alpha = 0.16f))
            .border(1.dp, accent.copy(alpha = 0.42f), CircleShape)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
            color = TextPrimary,
            fontWeight = FontWeight.SemiBold
        )
    }
}
