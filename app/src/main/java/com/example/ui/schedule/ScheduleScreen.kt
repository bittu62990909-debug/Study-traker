package com.example.ui.schedule

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.data.model.StudyCatalog
import com.example.data.model.StudyScheduleItem
import com.example.data.model.formatDurationShort
import com.example.data.model.formatMinutesOfDay
import com.example.system.ReminderScheduler
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.ForestDeep
import com.example.ui.theme.GlassCard
import com.example.ui.theme.GlassOutlinedButton
import com.example.ui.theme.GlassPillChip
import com.example.ui.theme.GlassPrimaryButton
import com.example.ui.theme.GlassSectionHeader
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.TealCrystal
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.glassTextFieldColors
import com.example.ui.theme.parseHexColorSafe
import java.util.Calendar
import kotlin.math.roundToInt

@Composable
fun ScheduleScreen(
    schedules: List<StudyScheduleItem>,
    onAddSchedule: (
        subject: String,
        topic: String,
        dayOfWeek: Int,
        startMinutesOfDay: Int,
        durationMinutes: Int,
        colorHex: String,
        reminderEnabled: Boolean,
        reminderOffsetMinutes: Int,
        notes: String,
        onCreated: (String) -> Unit
    ) -> Unit,
    onToggleCompleted: (StudyScheduleItem) -> Unit,
    onToggleReminder: (StudyScheduleItem, (Boolean) -> Unit) -> Unit,
    onDeleteSchedule: (String, () -> Unit) -> Unit,
    onStartFocusFromSchedule: (StudyScheduleItem) -> Unit,
    onNotifyUser: (String) -> Unit
) {
    val context = LocalContext.current
    val todayIso = remember {
        val calDay = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)
        if (calDay == Calendar.SUNDAY) 7 else calDay - 1
    }
    var selectedDay by remember { mutableIntStateOf(todayIso) }
    var showAddDialog by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            ReminderScheduler.sendImmediateReminderPreview(
                context,
                "Study Reminder Ready",
                "FocusGrove will alert you before every scheduled study block."
            )
            onNotifyUser("Study reminders enabled!")
        } else {
            onNotifyUser("Notification permission denied — enable it in Settings to get study alerts.")
        }
    }

    val daySchedules = remember(schedules, selectedDay) {
        schedules.filter { it.dayOfWeek == selectedDay }
    }
    val totalDayMinutes = remember(daySchedules) { daySchedules.sumOf { it.durationMinutes } }
    val completedDayCount = remember(daySchedules) { daySchedules.count { it.completed } }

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
                    title = "Study Schedule",
                    subtitle = "Plan daily blocks with smart study reminders",
                    trailing = {
                        GlassPrimaryButton(
                            text = "Add",
                            icon = Icons.Rounded.Add,
                            onClick = { showAddDialog = true },
                            modifier = Modifier.testTag("add_schedule_button")
                        )
                    }
                )
            }

            // Weekly Day Selector Ribbon
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StudyCatalog.dayLabels.forEach { (dayNum, label) ->
                        val count = schedules.count { it.dayOfWeek == dayNum }
                        val isSelected = selectedDay == dayNum
                        val isToday = dayNum == todayIso
                        Column(
                            modifier = Modifier
                                .width(56.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(
                                    if (isSelected) EmeraldMint.copy(alpha = 0.24f)
                                    else Color.White.copy(alpha = 0.06f)
                                )
                                .border(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) EmeraldMint
                                    else if (isToday) AmberGlow.copy(alpha = 0.5f)
                                    else Color.White.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(18.dp)
                                )
                                .clickable { selectedDay = dayNum }
                                .padding(vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isSelected) TextPrimary else TextSecondary
                            )
                            Spacer(Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (count > 0) EmeraldMint.copy(alpha = 0.22f)
                                        else Color.White.copy(alpha = 0.06f)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "$count",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (count > 0) EmeraldMint else TextSecondary
                                )
                            }
                        }
                    }
                }
            }

            // Daily Summary + Reminder Test Card
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    tintColor = TealCrystal.copy(alpha = 0.10f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "${StudyCatalog.dayLabels.first { it.first == selectedDay }.second} Study Load",
                                style = MaterialTheme.typography.labelMedium,
                                color = TealCrystal
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "${formatDurationShort(totalDayMinutes)} · $completedDayCount/${daySchedules.size} done",
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
                                color = TextPrimary
                            )
                        }
                        GlassOutlinedButton(
                            text = "Test Alert",
                            icon = Icons.Rounded.NotificationsActive,
                            accentColor = AmberGlow,
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    ReminderScheduler.sendImmediateReminderPreview(
                                        context,
                                        daySchedules.firstOrNull()?.subject ?: "Study Session",
                                        "Your scheduled study reminder is active!"
                                    )
                                    onNotifyUser("Test reminder notification sent!")
                                }
                            },
                            modifier = Modifier.testTag("test_reminder_button")
                        )
                    }
                }
            }

            if (daySchedules.isEmpty()) {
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
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = EmeraldMint,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "No study blocks for ${StudyCatalog.dayLabels.first { it.first == selectedDay }.second}",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Add your subjects and enable reminders so you never miss a study session.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Spacer(Modifier.height(16.dp))
                            GlassPrimaryButton(
                                text = "Schedule First Study Block",
                                icon = Icons.Rounded.Add,
                                onClick = { showAddDialog = true }
                            )
                        }
                    }
                }
            } else {
                items(daySchedules, key = { it.id }) { item ->
                    ScheduleItemGlassCard(
                        item = item,
                        onToggleCompleted = { onToggleCompleted(item) },
                        onToggleReminder = {
                            onToggleReminder(item) { nowEnabled ->
                                if (nowEnabled) {
                                    ReminderScheduler.scheduleStudyReminder(
                                        context = context,
                                        scheduleId = item.id,
                                        subject = item.subject,
                                        topic = item.topic,
                                        dayOfWeek = item.dayOfWeek,
                                        startMinutesOfDay = item.startMinutesOfDay,
                                        offsetMinutes = item.reminderOffsetMinutes
                                    )
                                } else {
                                    ReminderScheduler.cancelStudyReminder(context, item.id)
                                }
                            }
                        },
                        onStartFocus = { onStartFocusFromSchedule(item) },
                        onDelete = {
                            onDeleteSchedule(item.id) {
                                ReminderScheduler.cancelStudyReminder(context, item.id)
                            }
                        }
                    )
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (showAddDialog) {
        AddScheduleDialog(
            initialDay = selectedDay,
            onDismiss = { showAddDialog = false },
            onSave = { subject, topic, day, startMin, duration, colorHex, reminderOn, offsetMin, notes ->
                showAddDialog = false
                onAddSchedule(
                    subject,
                    topic,
                    day,
                    startMin,
                    duration,
                    colorHex,
                    reminderOn,
                    offsetMin,
                    notes
                ) { createdId ->
                    if (reminderOn) {
                        ReminderScheduler.scheduleStudyReminder(
                            context = context,
                            scheduleId = createdId,
                            subject = subject,
                            topic = topic,
                            dayOfWeek = day,
                            startMinutesOfDay = startMin,
                            offsetMinutes = offsetMin
                        )
                    }
                }
                selectedDay = day
            }
        )
    }
}

@Composable
private fun ScheduleItemGlassCard(
    item: StudyScheduleItem,
    onToggleCompleted: () -> Unit,
    onToggleReminder: () -> Unit,
    onStartFocus: () -> Unit,
    onDelete: () -> Unit
) {
    val accent = parseHexColorSafe(item.colorHex, EmeraldMint)
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        borderAccent = accent.copy(alpha = 0.45f),
        contentPadding = PaddingValues(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            IconButton(
                onClick = onToggleCompleted,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = if (item.completed) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = if (item.completed) "Mark incomplete" else "Mark completed",
                    tint = if (item.completed) EmeraldMint else TextSecondary
                )
            }

            Spacer(Modifier.width(6.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                    Text(
                        text = item.subject,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (item.completed) TextSecondary else TextPrimary,
                        textDecoration = if (item.completed) TextDecoration.LineThrough else TextDecoration.None
                    )
                }

                if (item.topic.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = item.topic,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }

                Spacer(Modifier.height(8.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "${formatMinutesOfDay(item.startMinutesOfDay)} · ${formatDurationShort(item.durationMinutes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent
                    )
                    if (item.reminderEnabled) {
                        Text(
                            text = "Bell ${item.reminderOffsetMinutes}m before",
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberGlow
                        )
                    }
                }

                if (item.notes.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = item.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GlassPillChip(
                        label = "Start Focus",
                        selected = true,
                        icon = Icons.Rounded.PlayArrow,
                        accentColor = EmeraldMint,
                        onClick = onStartFocus
                    )

                    Row {
                        IconButton(onClick = onToggleReminder) {
                            Icon(
                                imageVector = if (item.reminderEnabled) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                                contentDescription = "Toggle reminder",
                                tint = if (item.reminderEnabled) AmberGlow else TextSecondary
                            )
                        }
                        IconButton(onClick = onDelete) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete study block",
                                tint = CoralAlert.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddScheduleDialog(
    initialDay: Int,
    onDismiss: () -> Unit,
    onSave: (
        subject: String,
        topic: String,
        day: Int,
        startMin: Int,
        duration: Int,
        colorHex: String,
        reminderOn: Boolean,
        offsetMin: Int,
        notes: String
    ) -> Unit
) {
    var selectedSubject by remember { mutableStateOf(StudyCatalog.subjects.first()) }
    var topic by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var dayOfWeek by remember { mutableIntStateOf(initialDay) }
    var startHourFloat by remember { mutableFloatStateOf(9f) }
    var durationMinutes by remember { mutableIntStateOf(45) }
    var reminderEnabled by remember { mutableStateOf(true) }
    var reminderOffset by remember { mutableIntStateOf(10) }

    val startMinutes = (startHourFloat * 2).roundToInt() * 30 // 30-minute increments

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ForestDeep,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        title = { Text("New Study Block") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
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

                OutlinedTextField(
                    value = topic,
                    onValueChange = { topic = it.take(100) },
                    label = { Text("Chapter or Topic") },
                    placeholder = { Text("e.g., Integration by Parts") },
                    singleLine = true,
                    colors = glassTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Day of Week", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StudyCatalog.dayLabels.forEach { (num, label) ->
                        GlassPillChip(
                            label = label,
                            selected = dayOfWeek == num,
                            onClick = { dayOfWeek = num }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Start Time", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                    Text(
                        text = formatMinutesOfDay(startMinutes),
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily),
                        color = EmeraldMint
                    )
                }
                Slider(
                    value = startHourFloat,
                    onValueChange = { startHourFloat = it },
                    valueRange = 5f..23f,
                    colors = SliderDefaults.colors(
                        thumbColor = EmeraldMint,
                        activeTrackColor = EmeraldMint
                    )
                )

                Text("Duration", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(25, 45, 60, 90, 120).forEach { mins ->
                        GlassPillChip(
                            label = "${mins}m",
                            selected = durationMinutes == mins,
                            onClick = { durationMinutes = mins }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Study Reminder Alert", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                    Switch(
                        checked = reminderEnabled,
                        onCheckedChange = { reminderEnabled = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = ForestDeep,
                            checkedTrackColor = AmberGlow
                        )
                    )
                }

                if (reminderEnabled) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(5, 10, 15, 30).forEach { offset ->
                            GlassPillChip(
                                label = "${offset}m before",
                                selected = reminderOffset == offset,
                                accentColor = AmberGlow,
                                onClick = { reminderOffset = offset }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it.take(240) },
                    label = { Text("Quick Checklist / Notes (optional)") },
                    colors = glassTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        selectedSubject.name,
                        topic,
                        dayOfWeek,
                        startMinutes,
                        durationMinutes,
                        selectedSubject.colorHex,
                        reminderEnabled,
                        reminderOffset,
                        notes
                    )
                },
                modifier = Modifier.testTag("save_schedule_button")
            ) {
                Text("Save Block", color = EmeraldMint, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        }
    )
}
