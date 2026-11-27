package com.example.ui.goals

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlusOne
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.StudyCatalog
import com.example.data.model.StudyGoal
import com.example.data.model.formatDurationShort
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.ForestDeep
import com.example.ui.theme.GlassCard
import com.example.ui.theme.GlassPillChip
import com.example.ui.theme.GlassPrimaryButton
import com.example.ui.theme.GlassSectionHeader
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.TealCrystal
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.glassTextFieldColors
import com.example.ui.theme.parseHexColorSafe
import kotlin.math.roundToInt

@Composable
fun GoalsScreen(
    goals: List<StudyGoal>,
    onAddGoal: (
        title: String,
        subject: String,
        targetMinutes: Int,
        targetSessions: Int,
        daysUntilDeadline: Int,
        colorHex: String
    ) -> Unit,
    onLogQuickProgress: (StudyGoal) -> Unit,
    onFocusOnGoal: (StudyGoal) -> Unit,
    onDeleteGoal: (String) -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }

    val completedCount = remember(goals) { goals.count { it.status == "completed" } }
    val totalTargetMins = remember(goals) { goals.sumOf { it.targetMinutes }.coerceAtLeast(1) }
    val totalLoggedMins = remember(goals) { goals.sumOf { it.completedMinutes } }
    val overallProgress = (totalLoggedMins.toFloat() / totalTargetMins.toFloat()).coerceIn(0f, 1f)

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                GlassSectionHeader(
                    title = "Study Goals",
                    subtitle = "Set exam milestones & auto-track via Focus Mode",
                    trailing = {
                        GlassPrimaryButton(
                            text = "New Goal",
                            icon = Icons.Rounded.Add,
                            onClick = { showAddDialog = true },
                            modifier = Modifier.testTag("add_goal_button")
                        )
                    }
                )
            }

            // Hero Overall Goal Progress Glass Ring
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    tintColor = EmeraldMint.copy(alpha = 0.12f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.size(86.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val stroke = 10.dp.toPx()
                                drawArc(
                                    color = Color.White.copy(alpha = 0.12f),
                                    startAngle = -90f,
                                    sweepAngle = 360f,
                                    useCenter = false,
                                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                                )
                                drawArc(
                                    brush = Brush.sweepGradient(listOf(EmeraldMint, TealCrystal, AmberGlow)),
                                    startAngle = -90f,
                                    sweepAngle = overallProgress * 360f,
                                    useCenter = false,
                                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                                )
                            }
                            Text(
                                text = "${(overallProgress * 100).roundToInt()}%",
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Spacer(Modifier.width(16.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "GOAL MOMENTUM",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldMint
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "$completedCount of ${goals.size} Goals Completed",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "${formatDurationShort(totalLoggedMins)} focused across active milestones",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }

            if (goals.isEmpty()) {
                item {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(24.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Flag,
                                contentDescription = null,
                                tint = AmberGlow,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "No Study Goals Yet",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Create your first exam or chapter target and watch FocusGrove fill it automatically.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Spacer(Modifier.height(16.dp))
                            GlassPrimaryButton(
                                text = "Create First Goal",
                                icon = Icons.Rounded.Add,
                                onClick = { showAddDialog = true }
                            )
                        }
                    }
                }
            } else {
                items(goals, key = { it.id }) { goal ->
                    StudyGoalGlassCard(
                        goal = goal,
                        onQuickLog = { onLogQuickProgress(goal) },
                        onFocusNow = { onFocusOnGoal(goal) },
                        onDelete = { onDeleteGoal(goal.id) }
                    )
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (showAddDialog) {
        AddGoalDialog(
            onDismiss = { showAddDialog = false },
            onSave = { title, subject, targetMin, targetSess, days, colorHex ->
                showAddDialog = false
                onAddGoal(title, subject, targetMin, targetSess, days, colorHex)
            }
        )
    }
}

@Composable
private fun StudyGoalGlassCard(
    goal: StudyGoal,
    onQuickLog: () -> Unit,
    onFocusNow: () -> Unit,
    onDelete: () -> Unit
) {
    val accent = parseHexColorSafe(goal.colorHex, EmeraldMint)
    val ratio = (goal.completedMinutes.toFloat() / goal.targetMinutes.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    val isDone = goal.status == "completed" || ratio >= 1f
    val daysLeft = ((goal.deadlineEpochMs - System.currentTimeMillis()) / 86_400_000L).toInt().coerceAtLeast(0)

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        borderAccent = if (isDone) AmberGlow.copy(alpha = 0.6f) else accent.copy(alpha = 0.45f),
        tintColor = if (isDone) AmberGlow.copy(alpha = 0.08f) else Color.Transparent
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (isDone) Icons.Rounded.EmojiEvents else Icons.Rounded.Flag,
                    contentDescription = null,
                    tint = if (isDone) AmberGlow else accent,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = goal.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "${goal.subject} · ${if (isDone) "Completed!" else "$daysLeft days left"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isDone) AmberGlow else TextSecondary
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete goal",
                    tint = CoralAlert.copy(alpha = 0.8f)
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        // Glowing Glass Progress Bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.10f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(ratio.coerceAtLeast(0.03f))
                    .height(10.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.horizontalGradient(
                            if (isDone) listOf(AmberGlow, EmeraldMint) else listOf(accent, TealCrystal)
                        )
                    )
            )
        }

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${formatDurationShort(goal.completedMinutes)} / ${formatDurationShort(goal.targetMinutes)}",
                style = MaterialTheme.typography.labelSmall,
                color = TextPrimary
            )
            Text(
                text = "${goal.completedSessions}/${goal.targetSessions} sessions · ${(ratio * 100).roundToInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = accent
            )
        }

        if (!isDone) {
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GlassPillChip(
                    label = "Focus Now",
                    selected = true,
                    icon = Icons.Rounded.PlayArrow,
                    accentColor = EmeraldMint,
                    onClick = onFocusNow,
                    modifier = Modifier.weight(1f)
                )
                GlassPillChip(
                    label = "+25m Log",
                    selected = false,
                    icon = Icons.Rounded.PlusOne,
                    accentColor = AmberGlow,
                    onClick = onQuickLog,
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Goal achieved",
                    tint = AmberGlow,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Milestone achieved!",
                    style = MaterialTheme.typography.labelMedium,
                    color = AmberGlow
                )
            }
        }
    }
}

@Composable
private fun AddGoalDialog(
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        subject: String,
        targetMinutes: Int,
        targetSessions: Int,
        daysUntilDeadline: Int,
        colorHex: String
    ) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var selectedSubject by remember { mutableStateOf(StudyCatalog.subjects.first()) }
    var targetHours by remember { mutableFloatStateOf(5f) }
    var deadlineDays by remember { mutableIntStateOf(7) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ForestDeep,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        title = { Text("Create Study Goal") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(75) },
                    label = { Text("Goal Title") },
                    placeholder = { Text("e.g., Finish Calculus Unit 3") },
                    singleLine = true,
                    colors = glassTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("goal_title_input")
                )

                Text("Subject", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StudyCatalog.subjects.forEach { preset ->
                        GlassPillChip(
                            label = preset.name,
                            selected = selectedSubject.name == preset.name,
                            accentColor = parseHexColorSafe(preset.colorHex, EmeraldMint),
                            onClick = { selectedSubject = preset }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Target Study Hours", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                    Text(
                        text = "${targetHours.roundToInt()} hrs",
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily),
                        color = EmeraldMint
                    )
                }
                Slider(
                    value = targetHours,
                    onValueChange = { targetHours = it },
                    valueRange = 1f..40f,
                    colors = SliderDefaults.colors(
                        thumbColor = EmeraldMint,
                        activeTrackColor = EmeraldMint
                    )
                )

                Text("Target Deadline", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(3 to "3 Days", 7 to "1 Week", 14 to "2 Weeks", 30 to "1 Month").forEach { (days, label) ->
                        GlassPillChip(
                            label = label,
                            selected = deadlineDays == days,
                            accentColor = AmberGlow,
                            onClick = { deadlineDays = days }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val mins = (targetHours.roundToInt() * 60).coerceAtLeast(30)
                    val sessions = (mins / 25).coerceAtLeast(1)
                    onSave(
                        title.ifBlank { "${selectedSubject.name} Mastery" },
                        selectedSubject.name,
                        mins,
                        sessions,
                        deadlineDays,
                        selectedSubject.colorHex
                    )
                },
                modifier = Modifier.testTag("save_goal_button")
            ) {
                Text("Create Goal", color = EmeraldMint, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        }
    )
}
