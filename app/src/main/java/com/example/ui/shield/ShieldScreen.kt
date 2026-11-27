package com.example.ui.shield

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.RemoveRedEye
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.BlockedAppRule
import com.example.data.model.StudyCatalog
import com.example.data.model.UserProfile
import com.example.system.DistractionShieldManager
import com.example.system.InstalledAppInfo
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.ForestDeep
import com.example.ui.theme.GlassCard
import com.example.ui.theme.GlassOutlinedButton
import com.example.ui.theme.GlassPillChip
import com.example.ui.theme.GlassSectionHeader
import com.example.ui.theme.TealCrystal
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Streamlined Study Mode App Blocker & Android Permission Setup screen.
 */
@Composable
fun ShieldScreen(
    profile: UserProfile?,
    blockedApps: List<BlockedAppRule>,
    hasProAccess: Boolean,
    onToggleOrAddApp: (packageName: String, appName: String, category: String, limitMins: Int) -> Unit,
    onOpenSubscription: () -> Unit,
    onNotifyUser: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var systemStatus by remember { mutableStateOf(DistractionShieldManager.getSystemStatus(context)) }
    var usageByPackage by remember { mutableStateOf(DistractionShieldManager.getTodayUsageMinutesByPackage(context)) }
    var showInstalledAppsPicker by remember { mutableStateOf(false) }
    var installedApps by remember { mutableStateOf<List<InstalledAppInfo>>(emptyList()) }
    var pickerSearchQuery by remember { mutableStateOf("") }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        systemStatus = DistractionShieldManager.getSystemStatus(context)
        if (granted) onNotifyUser("Study blocker notifications enabled!")
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                systemStatus = DistractionShieldManager.getSystemStatus(context)
                usageByPackage = DistractionShieldManager.getTodayUsageMinutesByPackage(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val activeBlockedCount = remember(blockedApps) { blockedApps.count { it.blockDuringFocus } }
    val blockedPackagesMap = remember(blockedApps) { blockedApps.associateBy { it.packageName } }

    fun handleToggleApp(pkg: String, name: String, category: String, limit: Int) {
        val currentlyBlocked = blockedPackagesMap[pkg]?.blockDuringFocus == true
        if (!currentlyBlocked && !hasProAccess && activeBlockedCount >= FREE_MAX_BLOCKED_APPS) {
            onNotifyUser("Free plan blocks up to $FREE_MAX_BLOCKED_APPS apps. Unlock Pro via UPI for unlimited apps!")
            onOpenSubscription()
            return
        }
        onToggleOrAddApp(pkg, name, category, limit)
    }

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
                    title = "App Blocker",
                    subtitle = "Selected apps show APP BLOCKED until Study Mode ends",
                    trailing = {
                        GlassPillChip(
                            label = "Phone Apps",
                            selected = true,
                            icon = Icons.Rounded.Add,
                            accentColor = TealCrystal,
                            onClick = {
                                installedApps = DistractionShieldManager.queryInstalledLauncherApps(context)
                                pickerSearchQuery = ""
                                showInstalledAppsPicker = true
                            },
                            modifier = Modifier.testTag("add_device_app_button")
                        )
                    }
                )
            }

            // Blocker Hero Card
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    tintColor = TealCrystal.copy(alpha = 0.14f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (hasProAccess) "PRO UNLIMITED APP BLOCKER" else "FREE PLAN · MAX $FREE_MAX_BLOCKED_APPS APPS",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (hasProAccess) EmeraldMint else AmberGlow
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "$activeBlockedCount Apps Selected",
                                style = MaterialTheme.typography.headlineSmall,
                                color = TextPrimary
                            )
                            Text(
                                text = "${profile?.distractionsBlocked ?: 0} total distractions blocked",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        if (!hasProAccess) {
                            GlassPillChip(
                                label = "Unlock All",
                                selected = true,
                                icon = Icons.Rounded.WorkspacePremium,
                                accentColor = AmberGlow,
                                onClick = onOpenSubscription
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    val sampleRule = blockedApps.firstOrNull { it.blockDuringFocus }
                    GlassOutlinedButton(
                        text = "Test Full-Screen 'APP BLOCKED' Lock",
                        icon = Icons.Rounded.RemoveRedEye,
                        accentColor = TealCrystal,
                        onClick = {
                            val appName = sampleRule?.appName ?: "Instagram"
                            BlockedAppLockActivity.launchPreview(context, appName)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("preview_block_shield_button")
                    )
                }
            }

            // Streamlined Essential Android Permissions Card
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Required Android Permissions",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Enable these so selected apps immediately show APP BLOCKED whenever opened during Study Mode.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Spacer(Modifier.height(12.dp))

                    SystemProtectionRow(
                        icon = Icons.Rounded.Apps,
                        title = "App Usage Access",
                        subtitle = "Detects immediately when a blocked app is opened",
                        granted = systemStatus.usageAccessGranted,
                        onAction = { DistractionShieldManager.openUsageAccessSettings(context) }
                    )
                    Spacer(Modifier.height(10.dp))
                    SystemProtectionRow(
                        icon = Icons.Rounded.Layers,
                        title = "Display Over Other Apps",
                        subtitle = "Displays full-screen APP BLOCKED lock immediately",
                        granted = systemStatus.overlayAccessGranted,
                        onAction = { DistractionShieldManager.openOverlayPermissionSettings(context) }
                    )
                    Spacer(Modifier.height(10.dp))
                    SystemProtectionRow(
                        icon = Icons.Rounded.NotificationsActive,
                        title = "Study Timer Alerts",
                        subtitle = "Keeps live study countdown active in background",
                        granted = systemStatus.notificationsGranted,
                        onAction = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                    )
                }
            }

            item {
                Text(
                    text = "Select Apps to Block During Study",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
            }

            val extraPresets = StudyCatalog.popularDistractingApps.filter { it.packageName !in blockedPackagesMap }

            items(blockedApps, key = { it.id }) { rule ->
                BlockedAppRuleCard(
                    appName = rule.appName,
                    category = rule.category,
                    isBlocked = rule.blockDuringFocus,
                    todayUsageMinutes = usageByPackage[rule.packageName] ?: 0,
                    blockedCount = rule.blockedCount,
                    onToggle = {
                        handleToggleApp(rule.packageName, rule.appName, rule.category, rule.dailyLimitMinutes)
                    }
                )
            }

            items(extraPresets, key = { it.packageName }) { preset ->
                BlockedAppRuleCard(
                    appName = preset.appName,
                    category = preset.category,
                    isBlocked = false,
                    todayUsageMinutes = usageByPackage[preset.packageName] ?: 0,
                    blockedCount = 0,
                    onToggle = {
                        handleToggleApp(
                            preset.packageName,
                            preset.appName,
                            preset.category,
                            preset.defaultLimitMinutes
                        )
                    }
                )
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    // Searchable Installed Apps Device Picker Dialog
    if (showInstalledAppsPicker) {
        val filteredApps = remember(installedApps, pickerSearchQuery) {
            val q = pickerSearchQuery.trim()
            if (q.isBlank()) installedApps
            else installedApps.filter {
                it.appName.contains(q, ignoreCase = true) || it.packageName.contains(q, ignoreCase = true)
            }
        }
        AlertDialog(
            onDismissRequest = { showInstalledAppsPicker = false },
            containerColor = ForestDeep,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Pick Installed Phone Apps") },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = pickerSearchQuery,
                        onValueChange = { pickerSearchQuery = it },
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
                    if (filteredApps.isEmpty()) {
                        Text("No matching apps detected on this device.")
                    } else {
                        LazyColumn(
                            modifier = Modifier.height(300.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(filteredApps, key = { it.packageName }) { app ->
                                val alreadyBlocked = blockedPackagesMap[app.packageName]?.blockDuringFocus == true
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            if (alreadyBlocked) CoralAlert.copy(alpha = 0.16f)
                                            else Color.White.copy(alpha = 0.06f)
                                        )
                                        .clickable {
                                            handleToggleApp(app.packageName, app.appName, "Phone App", 30)
                                        }
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(app.appName, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                        Text(
                                            text = if (app.todayUsageMinutes > 0) "${app.todayUsageMinutes}m used today" else app.packageName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary,
                                            maxLines = 1
                                        )
                                    }
                                    Icon(
                                        imageVector = if (alreadyBlocked) Icons.Rounded.Block else Icons.Rounded.Add,
                                        contentDescription = "Toggle app",
                                        tint = if (alreadyBlocked) CoralAlert else TealCrystal
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showInstalledAppsPicker = false }) {
                    Text("Done", color = EmeraldMint, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

private const val FREE_MAX_BLOCKED_APPS = 2

@Composable
private fun SystemProtectionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.05f))
            .border(
                1.dp,
                if (granted) EmeraldMint.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.12f),
                RoundedCornerShape(16.dp)
            )
            .clickable(enabled = !granted, onClick = onAction)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = if (granted) EmeraldMint else AmberGlow,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = if (granted) "Active" else "Enable",
            style = MaterialTheme.typography.labelMedium,
            color = if (granted) EmeraldMint else AmberGlow,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun BlockedAppRuleCard(
    appName: String,
    category: String,
    isBlocked: Boolean,
    todayUsageMinutes: Int,
    blockedCount: Int,
    onToggle: () -> Unit
) {
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        borderAccent = if (isBlocked) CoralAlert.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.12f),
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (isBlocked) CoralAlert.copy(alpha = 0.18f)
                        else Color.White.copy(alpha = 0.08f)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isBlocked) Icons.Rounded.Block else Icons.Rounded.Shield,
                    contentDescription = appName,
                    tint = if (isBlocked) CoralAlert else TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(text = appName, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(text = category, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    if (todayUsageMinutes > 0) {
                        Text(
                            text = "${todayUsageMinutes}m today",
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberGlow
                        )
                    }
                    if (blockedCount > 0) {
                        Text(
                            text = "${blockedCount}x blocked",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldMint
                        )
                    }
                }
            }

            Switch(
                checked = isBlocked,
                onCheckedChange = { onToggle() },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = ForestDeep,
                    checkedTrackColor = CoralAlert
                )
            )
        }
    }
}
