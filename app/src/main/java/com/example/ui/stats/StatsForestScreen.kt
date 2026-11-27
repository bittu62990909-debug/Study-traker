package com.example.ui.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.Forest
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.FocusSession
import com.example.data.model.StudyCatalog
import com.example.data.model.TreeSpecies
import com.example.data.model.UserProfile
import com.example.data.model.formatDurationShort
import com.example.ui.focus.MiniTreeIconCanvas
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.ForestObsidian
import com.example.ui.theme.GlassBorderHighlight
import com.example.ui.theme.GlassCard
import com.example.ui.theme.GlassOutlinedButton
import com.example.ui.theme.GlassPillChip
import com.example.ui.theme.GlassSectionHeader
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.TealCrystal
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WitheredAsh
import com.example.ui.theme.parseHexColorSafe
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatsForestScreen(
    profile: UserProfile?,
    sessions: List<FocusSession>,
    userEmail: String?,
    isAdmin: Boolean,
    hasProAccess: Boolean,
    onOpenSubscription: () -> Unit,
    onOpenAdminPanel: () -> Unit,
    onEditOnboardingPlan: () -> Unit,
    onSignOut: () -> Unit
) {
    var forestFilter by remember { mutableStateOf("all") } // "all", "grown", "withered"

    val grownSessions = remember(sessions) { sessions.filter { it.status == "grown" } }
    val witheredSessions = remember(sessions) { sessions.filter { it.status == "withered" } }
    val successRate = remember(sessions) {
        if (sessions.isEmpty()) 100
        else ((grownSessions.size.toFloat() / sessions.size.toFloat()) * 100).roundToInt()
    }
    val totalFocusedMins = remember(sessions, profile) {
        maxOf(grownSessions.sumOf { it.actualMinutes }, profile?.totalFocusMinutes ?: 0)
    }

    // Compute Today's Focus Progress vs Daily Target
    val dailyTargetMins = (profile?.dailyStudyTargetMinutes ?: 180).coerceAtLeast(15)
    val todayFocusedMins = remember(sessions) {
        val todayCal = Calendar.getInstance()
        grownSessions.filter { s ->
            val ts = s.createdAt?.toDate()?.time ?: return@filter false
            val c = Calendar.getInstance().apply { timeInMillis = ts }
            c.get(Calendar.YEAR) == todayCal.get(Calendar.YEAR) &&
                c.get(Calendar.DAY_OF_YEAR) == todayCal.get(Calendar.DAY_OF_YEAR)
        }.sumOf { it.actualMinutes }
    }
    val todayRatio = (todayFocusedMins.toFloat() / dailyTargetMins.toFloat()).coerceIn(0f, 1f)

    // Compute 7-Day Focus Bar Chart Data
    val last7DaysData = remember(sessions) {
        val dayFmt = SimpleDateFormat("EEE", Locale.getDefault())
        (6 downTo 0).map { daysAgo ->
            val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -daysAgo) }
            val mins = grownSessions.filter { s ->
                val ts = s.createdAt?.toDate()?.time ?: return@filter false
                val c = Calendar.getInstance().apply { timeInMillis = ts }
                c.get(Calendar.YEAR) == cal.get(Calendar.YEAR) &&
                    c.get(Calendar.DAY_OF_YEAR) == cal.get(Calendar.DAY_OF_YEAR)
            }.sumOf { it.actualMinutes }
            dayFmt.format(cal.time) to mins
        }
    }

    // Subject Breakdown Donut Data
    val subjectBreakdown = remember(grownSessions) {
        val grouped = grownSessions.groupBy { it.subject }
            .mapValues { (_, list) -> list.sumOf { it.actualMinutes } }
            .entries
            .sortedByDescending { it.value }
            .take(5)
        val total = grouped.sumOf { it.value }.coerceAtLeast(1)
        grouped.map { (subj, mins) ->
            val presetColor = StudyCatalog.subjects.firstOrNull { it.name == subj }?.colorHex ?: "#34E8A3"
            Triple(subj, mins, parseHexColorSafe(presetColor, EmeraldMint))
        } to total
    }

    val filteredForest = remember(sessions, forestFilter) {
        when (forestFilter) {
            "grown" -> grownSessions
            "withered" -> witheredSessions
            else -> sessions
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            GlassSectionHeader(
                title = "Forest & Figures",
                subtitle = "Your virtual grove, study trends & reclaimed focus"
            )

            // Panoramic Forest Sanctuary Banner + Today's Target Ring
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(172.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .border(1.dp, GlassBorderHighlight.copy(alpha = 0.4f), RoundedCornerShape(26.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_lush_sanctuary_1795577506080),
                    contentDescription = "Your lush glass forest sanctuary",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    ForestObsidian.copy(alpha = 0.88f),
                                    ForestObsidian.copy(alpha = 0.55f),
                                    ForestObsidian.copy(alpha = 0.25f)
                                )
                            )
                        )
                )
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "TODAY'S FOCUS RING",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldMint
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = formatDurationShort(todayFocusedMins),
                            style = MaterialTheme.typography.displayMedium.copy(fontFamily = JetBrainsMonoFamily),
                            color = TextPrimary
                        )
                        Text(
                            text = "of ${formatDurationShort(dailyTargetMins)} daily target",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "${grownSessions.size} Living · ${witheredSessions.size} Withered Trees",
                            style = MaterialTheme.typography.labelMedium,
                            color = AmberGlow
                        )
                    }

                    Box(
                        modifier = Modifier.size(92.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            if (size.width <= 1f || size.height <= 1f) return@Canvas
                            val stroke = 9.dp.toPx()
                            drawArc(
                                color = Color.White.copy(alpha = 0.16f),
                                startAngle = -90f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = Stroke(width = stroke, cap = StrokeCap.Round)
                            )
                            drawArc(
                                brush = Brush.sweepGradient(listOf(EmeraldMint, TealCrystal, AmberGlow)),
                                startAngle = -90f,
                                sweepAngle = todayRatio * 360f,
                                useCenter = false,
                                style = Stroke(width = stroke, cap = StrokeCap.Round)
                            )
                        }
                        Text(
                            text = "${(todayRatio * 100).roundToInt()}%",
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // 4 Key Analytics Figures (2x2 Grid)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FigureKpiCard(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Rounded.Schedule,
                    accent = EmeraldMint,
                    value = formatDurationShort(totalFocusedMins),
                    label = "Total Study Time"
                )
                FigureKpiCard(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Rounded.LocalFireDepartment,
                    accent = AmberGlow,
                    value = "${profile?.currentStreak ?: 0}d",
                    label = "Streak (Best ${profile?.bestStreak ?: 0}d)"
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FigureKpiCard(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Rounded.AutoGraph,
                    accent = TealCrystal,
                    value = "$successRate%",
                    label = "Focus Success Rate"
                )
                FigureKpiCard(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Rounded.Shield,
                    accent = Color(0xFFA78BFA),
                    value = "${profile?.distractionsBlocked ?: 0}",
                    label = "Distractions Blocked"
                )
            }

            // Figure 1 & 2: Weekly Focus Minutes Bar Chart & Subject Donut (Pro section!)
            if (!hasProAccess) {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    tintColor = AmberGlow.copy(alpha = 0.12f),
                    borderAccent = AmberGlow.copy(alpha = 0.55f)
                ) {
                    Text(
                        text = "FOCUSGROVE PRO FIGURES",
                        style = MaterialTheme.typography.labelSmall,
                        color = AmberGlow
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Unlock 7-Day Focus Trends & Subject Analytics",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Pay directly via UPI to unlock all Pro sections — analytics charts, unlimited app blocker, Hard Lock, schedule & goals.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Spacer(Modifier.height(12.dp))
                    com.example.ui.theme.GlassPrimaryButton(
                        text = "Unlock All Sections via UPI",
                        icon = Icons.Rounded.WorkspacePremium,
                        containerColor = AmberGlow,
                        onClick = onOpenSubscription,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("stats_unlock_pro_button")
                    )
                }
            } else {
                // Figure 1: Weekly Focus Minutes Glass Bar Chart
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "7-Day Focus Trend",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "Daily focus minutes vs your ${formatDurationShort(dailyTargetMins)} goal",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    WeeklyFocusBarChart(
                        data = last7DaysData,
                        goalMinutes = dailyTargetMins,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(164.dp)
                    )
                }

                // Figure 2: Subject Breakdown Donut Chart
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Study Time by Subject",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Spacer(Modifier.height(12.dp))
                    val (slices, totalSliceMins) = subjectBreakdown
                    if (slices.isEmpty()) {
                        Text(
                            text = "Complete your first Focus Mode tree to unlock your subject breakdown chart!",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier.size(116.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    if (size.width <= 1f || size.height <= 1f) return@Canvas
                                    val stroke = 16.dp.toPx()
                                    var startAngle = -90f
                                    slices.forEach { (_, mins, color) ->
                                        val sweep = (mins.toFloat() / totalSliceMins.toFloat()) * 360f
                                        drawArc(
                                            color = color,
                                            startAngle = startAngle,
                                            sweepAngle = (sweep - 3f).coerceAtLeast(2f),
                                            useCenter = false,
                                            style = Stroke(width = stroke, cap = StrokeCap.Butt)
                                        )
                                        startAngle += sweep
                                    }
                                }
                                Text(
                                    text = formatDurationShort(totalSliceMins),
                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily),
                                    color = TextPrimary
                                )
                            }
                            Spacer(Modifier.width(18.dp))
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                slices.forEach { (subject, mins, color) ->
                                    val pct = ((mins.toFloat() / totalSliceMins.toFloat()) * 100).roundToInt()
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                modifier = Modifier
                                                    .size(10.dp)
                                                    .clip(CircleShape)
                                                    .background(color)
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = subject,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = "${formatDurationShort(mins)} ($pct%)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = color
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Figure 3: My Virtual Forest Grove (Planted Living & Withered Trees)
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "My Virtual Forest",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "${sessions.size} Planted",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldMint
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassPillChip(
                        label = "All (${sessions.size})",
                        selected = forestFilter == "all",
                        onClick = { forestFilter = "all" }
                    )
                    GlassPillChip(
                        label = "Grown (${grownSessions.size})",
                        selected = forestFilter == "grown",
                        accentColor = EmeraldMint,
                        onClick = { forestFilter = "grown" }
                    )
                    GlassPillChip(
                        label = "Withered (${witheredSessions.size})",
                        selected = forestFilter == "withered",
                        accentColor = CoralAlert,
                        onClick = { forestFilter = "withered" }
                    )
                }
                Spacer(Modifier.height(14.dp))

                if (filteredForest.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Forest,
                            contentDescription = null,
                            tint = EmeraldMint.copy(alpha = 0.7f),
                            modifier = Modifier.size(38.dp)
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (forestFilter == "withered") "Zero withered trees — amazing discipline!"
                            else "Plant your first study tree in Focus Mode to grow your forest.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                } else {
                    val dateFmt = remember { SimpleDateFormat("MMM d", Locale.getDefault()) }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        filteredForest.take(24).forEach { session ->
                            val species = TreeSpecies.fromKey(session.treeSpecies)
                            val withered = session.status == "withered"
                            val dateLabel = session.createdAt?.toDate()?.let { dateFmt.format(it) }
                                ?: dateFmt.format(Date())
                            Column(
                                modifier = Modifier
                                    .width(98.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(
                                        if (withered) CoralAlert.copy(alpha = 0.08f)
                                        else EmeraldMint.copy(alpha = 0.08f)
                                    )
                                    .border(
                                        1.dp,
                                        if (withered) WitheredAsh.copy(alpha = 0.4f)
                                        else EmeraldMint.copy(alpha = 0.3f),
                                        RoundedCornerShape(18.dp)
                                    )
                                    .padding(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                MiniTreeIconCanvas(
                                    species = species,
                                    isWithered = withered,
                                    modifier = Modifier.size(48.dp)
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = session.subject,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (withered) "Withered · $dateLabel" else "${session.actualMinutes}m · $dateLabel",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (withered) CoralAlert else EmeraldMint,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Student Profile, Focus Plan & Sign-Out Card
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Student Account & Controls",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${profile?.displayName ?: "Student"} · ${profile?.studyTrack ?: "Student"}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = EmeraldMint
                )
                if (!userEmail.isNullOrBlank()) {
                    Text(
                        text = userEmail,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Spacer(Modifier.height(14.dp))
                com.example.ui.theme.GlassPrimaryButton(
                    text = if (profile?.isProActive() == true) {
                        "FocusGrove Pro Active (${profile.proDaysRemaining()}d left)"
                    } else if (isAdmin) {
                        "FocusGrove Pro · Admin Unlimited"
                    } else {
                        "Upgrade to FocusGrove Pro (Direct UPI)"
                    },
                    icon = Icons.Rounded.WorkspacePremium,
                    containerColor = if (hasProAccess) EmeraldMint else AmberGlow,
                    onClick = onOpenSubscription,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_subscription_button")
                )
                if (isAdmin) {
                    Spacer(Modifier.height(10.dp))
                    com.example.ui.theme.GlassPrimaryButton(
                        text = "Open Admin Panel (UPI & Controls)",
                        icon = Icons.Rounded.AdminPanelSettings,
                        containerColor = AmberGlow,
                        onClick = onOpenAdminPanel,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("open_admin_panel_button")
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GlassOutlinedButton(
                        text = "Edit Focus Plan",
                        icon = Icons.Rounded.Tune,
                        accentColor = TealCrystal,
                        onClick = onEditOnboardingPlan,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("edit_focus_plan_button")
                    )
                    GlassOutlinedButton(
                        text = "Sign Out",
                        icon = Icons.AutoMirrored.Rounded.Logout,
                        accentColor = CoralAlert,
                        onClick = onSignOut,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("sign_out_button")
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun FigureKpiCard(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    accent: Color,
    value: String,
    label: String
) {
    GlassCard(
        modifier = modifier,
        cornerRadius = 20.dp,
        tintColor = accent.copy(alpha = 0.10f),
        contentPadding = PaddingValues(14.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = accent,
            modifier = Modifier.size(22.dp)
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
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun WeeklyFocusBarChart(
    data: List<Pair<String, Int>>,
    goalMinutes: Int,
    modifier: Modifier = Modifier
) {
    val maxMinutes = maxOf(goalMinutes, data.maxOfOrNull { it.second } ?: 60, 60)

    Column(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            val w = size.width
            val h = size.height
            if (w <= 1f || h <= 1f) return@Canvas
            val slotW = w / data.size.coerceAtLeast(1)
            val barW = slotW * 0.44f

            // Dashed Daily Goal Line
            val goalY = h * (1f - (goalMinutes.toFloat() / maxMinutes.toFloat()).coerceIn(0.1f, 0.95f))
            drawLine(
                color = AmberGlow.copy(alpha = 0.55f),
                start = Offset(0f, goalY),
                end = Offset(w, goalY),
                strokeWidth = 2.5f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
            )

            data.forEachIndexed { idx, (_, mins) ->
                val x = idx * slotW + (slotW - barW) / 2f
                // Background frosted track bar
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.07f),
                    topLeft = Offset(x, 0f),
                    size = Size(barW, h),
                    cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                )
                // Active glowing emerald bar
                val ratio = (mins.toFloat() / maxMinutes.toFloat()).coerceIn(0f, 1f)
                if (ratio > 0f) {
                    val barH = (h * ratio).coerceAtLeast(barW * 0.6f)
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = if (mins >= goalMinutes) listOf(AmberGlow, EmeraldMint)
                            else listOf(EmeraldMint, TealCrystal.copy(alpha = 0.7f))
                        ),
                        topLeft = Offset(x, h - barH),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            data.forEach { (dayLabel, mins) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = dayLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                    Text(
                        text = if (mins > 0) "${mins}m" else "–",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (mins > 0) EmeraldMint else TextSecondary.copy(alpha = 0.5f)
                    )
                }
            }
        }
    }
}
