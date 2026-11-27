package com.example.ui.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Forest
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.StudyCatalog
import com.example.data.model.formatDurationShort
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.BotanicalGlassBackdrop
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.GlassBorderHighlight
import com.example.ui.theme.GlassCard
import com.example.ui.theme.GlassPillChip
import com.example.ui.theme.GlassPrimaryButton
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.TealCrystal
import com.example.ui.theme.TextOnPrimary
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.glassTextFieldColors
import kotlin.math.roundToInt

/**
 * Regain-inspired 5-step interactive student onboarding questionnaire:
 * 1) Meet Sprout & pick academic study track
 * 2) Daily screen-time distraction check + live yearly reclaimed hours calculation
 * 3) Select top distracting apps to block during focus sessions
 * 4) Daily study target & peak focus rhythm
 * 5) Personalized FocusGrove plan & projected figures
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    initialName: String,
    isSaving: Boolean,
    onComplete: (
        displayName: String,
        studyTrack: String,
        dailyDistractionHours: Int,
        dailyStudyTargetMinutes: Int,
        preferredStudyTime: String,
        selectedDistractingPackages: Set<String>
    ) -> Unit
) {
    var step by remember { mutableIntStateOf(0) }
    val totalSteps = 5

    var displayName by remember { mutableStateOf(initialName.ifBlank { "" }) }
    var studyTrack by remember { mutableStateOf(StudyCatalog.studyTracks.first()) }
    var distractionHours by remember { mutableFloatStateOf(4f) }
    var selectedApps by remember {
        mutableStateOf(
            setOf(
                "com.instagram.android",
                "com.google.android.youtube",
                "com.zhiliaoapp.musically",
                "com.snapchat.android"
            )
        )
    }
    var dailyTargetHours by remember { mutableFloatStateOf(3f) }
    var preferredTime by remember { mutableStateOf("morning") }

    val yearlyReclaimedHours = (distractionHours.roundToInt() * 0.65f * 365).roundToInt()
    val yearlyReclaimedDays = (yearlyReclaimedHours / 24).coerceAtLeast(1)
    val monthlyProjectedTrees = ((dailyTargetHours * 60 / 45f) * 26).roundToInt()

    BotanicalGlassBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(modifier = Modifier.widthIn(max = 560.dp).fillMaxSize()) {
                // Top step progress header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (step > 0) {
                        IconButton(
                            onClick = { step -= 1 },
                            modifier = Modifier.testTag("onboarding_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Previous question",
                                tint = TextPrimary
                            )
                        }
                    } else {
                        Spacer(Modifier.width(48.dp))
                    }

                    // Segmented Glass Progress Bar
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        repeat(totalSteps) { index ->
                            val filled = index <= step
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(6.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (filled) Brush.horizontalGradient(listOf(EmeraldMint, TealCrystal))
                                        else Brush.horizontalGradient(
                                            listOf(
                                                Color.White.copy(alpha = 0.14f),
                                                Color.White.copy(alpha = 0.08f)
                                            )
                                        )
                                    )
                            )
                        }
                    }

                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "${step + 1}/$totalSteps",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldMint
                    )
                }

                Spacer(Modifier.height(14.dp))

                // Main Question Body
                AnimatedContent(
                    targetState = step,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    modifier = Modifier.weight(1f),
                    label = "onboarding_step"
                ) { currentStep ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        when (currentStep) {
                            0 -> {
                                // Step 1: Meet Guardian + Name + Study Track
                                Box(
                                    modifier = Modifier
                                        .size(132.dp)
                                        .clip(CircleShape)
                                        .border(2.dp, EmeraldMint.copy(alpha = 0.55f), CircleShape)
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.img_focus_guardian_1795577511008),
                                        contentDescription = "Sprout focus guardian mascot",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Spacer(Modifier.height(16.dp))
                                Text(
                                    text = "Hi! I'm Sprout, your Focus Guardian",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = TextPrimary,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Answer 4 quick questions so we can tailor your study schedule, app blocker, and virtual forest.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(20.dp))

                                GlassCard(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = "What should we call you?",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    OutlinedTextField(
                                        value = displayName,
                                        onValueChange = { displayName = it.take(40) },
                                        placeholder = { Text("Your name (e.g., Aarav)", color = TextSecondary) },
                                        singleLine = true,
                                        colors = glassTextFieldColors(),
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("onboarding_name_input")
                                    )
                                    Spacer(Modifier.height(18.dp))
                                    Text(
                                        text = "Select your Class / Study Level",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        StudyCatalog.studyTracks.forEach { track ->
                                            val selected = track == studyTrack
                                            SelectableOptionRow(
                                                title = track,
                                                selected = selected,
                                                onClick = { studyTrack = track }
                                            )
                                        }
                                    }
                                }
                            }

                            1 -> {
                                // Step 2: Daily Distraction Hours + Reclaimed Time Projection
                                Text(
                                    text = "How much time do distracting apps steal each day?",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = TextPrimary
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Be honest — Regain-style focus shields work best when calibrated to your real habits.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
                                Spacer(Modifier.height(20.dp))

                                GlassCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    tintColor = AmberGlow.copy(alpha = 0.14f)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.Bottom
                                    ) {
                                        Text(
                                            text = "Daily Distraction Time",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = TextSecondary
                                        )
                                        Text(
                                            text = "${distractionHours.roundToInt()} hrs / day",
                                            style = MaterialTheme.typography.headlineMedium.copy(
                                                fontFamily = JetBrainsMonoFamily
                                            ),
                                            color = AmberGlow
                                        )
                                    }
                                    Spacer(Modifier.height(12.dp))
                                    Slider(
                                        value = distractionHours,
                                        onValueChange = { distractionHours = it },
                                        valueRange = 1f..10f,
                                        steps = 8,
                                        colors = SliderDefaults.colors(
                                            thumbColor = AmberGlow,
                                            activeTrackColor = AmberGlow,
                                            inactiveTrackColor = Color.White.copy(alpha = 0.16f)
                                        ),
                                        modifier = Modifier.testTag("onboarding_distraction_slider")
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("1h", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                        Text("5h", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                        Text("10h+", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                    }
                                }

                                Spacer(Modifier.height(16.dp))

                                // Live Reclaimed Figure Card
                                GlassCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    tintColor = EmeraldMint.copy(alpha = 0.16f)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Rounded.AutoAwesome,
                                            contentDescription = null,
                                            tint = EmeraldMint,
                                            modifier = Modifier.size(24.dp)
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            text = "YOUR RECLAIMABLE STUDY TIME",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = EmeraldMint
                                        )
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Text(
                                        text = "$yearlyReclaimedHours+ Hours / Year",
                                        style = MaterialTheme.typography.displayMedium,
                                        color = TextPrimary
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "That's $yearlyReclaimedDays full days you can win back for deep studying and exam mastery!",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary
                                    )
                                }
                            }

                            2 -> {
                                // Step 3: Select Distracting Apps to Block
                                Text(
                                    text = "Which apps distract you the most while studying?",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = TextPrimary
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Select apps to place inside your Deep Focus Shield. You can add any installed phone app later too.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
                                Spacer(Modifier.height(18.dp))

                                GlassCard(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Shielded Apps",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = TextPrimary
                                        )
                                        Text(
                                            text = "${selectedApps.size} selected",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = EmeraldMint
                                        )
                                    }
                                    Spacer(Modifier.height(12.dp))
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        StudyCatalog.popularDistractingApps.forEach { preset ->
                                            val isSelected = preset.packageName in selectedApps
                                            GlassPillChip(
                                                label = preset.appName,
                                                selected = isSelected,
                                                icon = if (isSelected) Icons.Rounded.Shield else null,
                                                accentColor = TealCrystal,
                                                onClick = {
                                                    selectedApps = if (isSelected) {
                                                        selectedApps - preset.packageName
                                                    } else {
                                                        selectedApps + preset.packageName
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            3 -> {
                                // Step 4: Daily Study Target & Peak Focus Rhythm
                                Text(
                                    text = "Set your daily study goal & peak window",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = TextPrimary
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Your daily focus ring and tree streak will track progress against this target.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
                                Spacer(Modifier.height(18.dp))

                                GlassCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    tintColor = EmeraldMint.copy(alpha = 0.12f)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.Bottom
                                    ) {
                                        Text(
                                            text = "Daily Focus Goal",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = TextSecondary
                                        )
                                        Text(
                                            text = formatDurationShort((dailyTargetHours * 60).roundToInt()),
                                            style = MaterialTheme.typography.headlineMedium.copy(
                                                fontFamily = JetBrainsMonoFamily
                                            ),
                                            color = EmeraldMint
                                        )
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Slider(
                                        value = dailyTargetHours,
                                        onValueChange = { dailyTargetHours = it },
                                        valueRange = 1f..10f,
                                        steps = 17,
                                        colors = SliderDefaults.colors(
                                            thumbColor = EmeraldMint,
                                            activeTrackColor = EmeraldMint,
                                            inactiveTrackColor = Color.White.copy(alpha = 0.16f)
                                        )
                                    )
                                }

                                Spacer(Modifier.height(16.dp))

                                GlassCard(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = "When do you focus best?",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        StudyCatalog.preferredTimes.forEach { (key, label) ->
                                            SelectableOptionRow(
                                                title = label,
                                                selected = preferredTime == key,
                                                onClick = { preferredTime = key }
                                            )
                                        }
                                    }
                                }
                            }

                            else -> {
                                // Step 5: Personalized Plan & Figures Summary
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(150.dp)
                                        .clip(RoundedCornerShape(24.dp))
                                        .border(1.dp, GlassBorderHighlight.copy(alpha = 0.4f), RoundedCornerShape(24.dp))
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.img_lush_sanctuary_1795577506080),
                                        contentDescription = "Your future virtual forest sanctuary",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Spacer(Modifier.height(16.dp))
                                Text(
                                    text = "Your Personal FocusGrove Plan",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = TextPrimary,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Tailored for ${displayName.ifBlank { "you" }} · $studyTrack",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = EmeraldMint
                                )
                                Spacer(Modifier.height(16.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    PlanFigureTile(
                                        modifier = Modifier.weight(1f),
                                        value = "$monthlyProjectedTrees",
                                        label = "Trees / Month",
                                        accent = EmeraldMint,
                                        icon = Icons.Rounded.Forest
                                    )
                                    PlanFigureTile(
                                        modifier = Modifier.weight(1f),
                                        value = "${selectedApps.size}",
                                        label = "Apps Shielded",
                                        accent = TealCrystal,
                                        icon = Icons.Rounded.Shield
                                    )
                                    PlanFigureTile(
                                        modifier = Modifier.weight(1f),
                                        value = "${yearlyReclaimedDays}d",
                                        label = "Time Saved/Yr",
                                        accent = AmberGlow,
                                        icon = Icons.Rounded.Schedule
                                    )
                                }

                                Spacer(Modifier.height(14.dp))

                                GlassCard(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = "Included Starter Setup",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = "• 50 Bonus Focus Coins + 2 Free Tree Species\n" +
                                            "• Deep Focus Strict Shield armed for ${selectedApps.size} distracting apps\n" +
                                            "• Daily goal set to ${formatDurationShort((dailyTargetHours * 60).roundToInt())} & starter weekly milestone ready",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(20.dp))
                    }
                }

                // Bottom Navigation CTA
                if (step < totalSteps - 1) {
                    GlassPrimaryButton(
                        text = "Continue",
                        icon = Icons.AutoMirrored.Rounded.ArrowForward,
                        onClick = { step += 1 },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onboarding_next_button")
                    )
                } else {
                    GlassPrimaryButton(
                        text = if (isSaving) "Creating Your Grove..." else "Enter FocusGrove",
                        icon = if (isSaving) null else Icons.Rounded.Forest,
                        enabled = !isSaving,
                        onClick = {
                            onComplete(
                                displayName.ifBlank { "Student" },
                                studyTrack,
                                distractionHours.roundToInt(),
                                (dailyTargetHours * 60).roundToInt(),
                                preferredTime,
                                selectedApps
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onboarding_finish_button")
                    )
                    if (isSaving) {
                        Spacer(Modifier.height(8.dp))
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = EmeraldMint,
                                strokeWidth = 2.dp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectableOptionRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                if (selected) EmeraldMint.copy(alpha = 0.18f)
                else Color.White.copy(alpha = 0.05f)
            )
            .border(
                width = 1.dp,
                color = if (selected) EmeraldMint else Color.White.copy(alpha = 0.14f),
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = if (selected) TextPrimary else TextSecondary,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = "Selected",
                tint = EmeraldMint,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun PlanFigureTile(
    modifier: Modifier = Modifier,
    value: String,
    label: String,
    accent: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    GlassCard(
        modifier = modifier,
        cornerRadius = 20.dp,
        tintColor = accent.copy(alpha = 0.12f),
        contentPadding = PaddingValues(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall.copy(fontFamily = JetBrainsMonoFamily),
            color = TextPrimary,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
    }
}
