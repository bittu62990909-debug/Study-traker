package com.example.ui.subscription

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.PaymentRequest
import com.example.data.model.SubscriptionConfig
import com.example.data.model.UserProfile
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.BotanicalGlassBackdrop
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.ForestObsidian
import com.example.ui.theme.GlassBorderHighlight
import com.example.ui.theme.GlassCard
import com.example.ui.theme.GlassOutlinedButton
import com.example.ui.theme.GlassPrimaryButton
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.TealCrystal
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.glassTextFieldColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class UpiPlanOption(
    val key: String,
    val title: String,
    val subtitle: String,
    val durationDays: Int,
    val priceInr: Int,
    val badge: String? = null
)

private data class PlanComparisonRow(
    val feature: String,
    val freeLabel: String,
    val primeLabel: String,
    val freeHasAny: Boolean
)

private data class PrimeMilestone(
    val title: String,
    val rewardText: String,
    val current: Int,
    val target: Int,
    val icon: ImageVector,
    val accent: Color
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SubscriptionScreen(
    profile: UserProfile?,
    config: SubscriptionConfig,
    myRequests: List<PaymentRequest>,
    isAdmin: Boolean,
    showBackButton: Boolean = true,
    onBack: () -> Unit,
    onSubmitUpiPayment: (planKey: String, durationDays: Int, amountInr: Int, utrNumber: String, upiId: String) -> Unit,
    onNotifyUser: (String) -> Unit
) {
    val context = LocalContext.current
    val isProActive = isAdmin || (profile?.isProActive() == true)
    val daysLeft = profile?.proDaysRemaining() ?: 0

    val plans = remember(config) {
        val monthlyRef = config.monthlyPriceInr.coerceAtLeast(1)
        val qSavePct = (((monthlyRef * 3 - config.quarterlyPriceInr) * 100) / (monthlyRef * 3)).coerceIn(0, 90)
        val ySavePct = (((monthlyRef * 12 - config.yearlyPriceInr) * 100) / (monthlyRef * 12)).coerceIn(0, 95)
        listOf(
            UpiPlanOption(
                key = "monthly",
                title = "Monthly Prime",
                subtitle = "30 days · Full Prime & Rewards",
                durationDays = 30,
                priceInr = config.monthlyPriceInr
            ),
            UpiPlanOption(
                key = "quarterly",
                title = "3-Month Prime",
                subtitle = "90 days · Exam Prep bestseller",
                durationDays = 90,
                priceInr = config.quarterlyPriceInr,
                badge = if (qSavePct >= 5) "SAVE $qSavePct%" else "POPULAR"
            ),
            UpiPlanOption(
                key = "yearly",
                title = "Yearly Prime",
                subtitle = "365 days · Topper annual pass",
                durationDays = 365,
                priceInr = config.yearlyPriceInr,
                badge = if (ySavePct >= 10) "SAVE $ySavePct%" else "BEST VALUE"
            )
        )
    }

    val comparisonRows = remember {
        listOf(
            PlanComparisonRow("Distracting App Blocker", "Max 2 apps", "Unlimited + Hard Lock", true),
            PlanComparisonRow("Focus Soundscapes (Rain/Noise)", "Locked", "All 4 Soundscapes", false),
            PlanComparisonRow("Sunlight Coin Rewards", "1× Base", "2× Coins + 25 Daily", true),
            PlanComparisonRow("Exam Marathon Timer", "Max 45 min", "Up to 120 min", true),
            PlanComparisonRow("Study Schedule & Reminders", "Max 2 blocks", "Unlimited", true),
            PlanComparisonRow("Study Goals Tracker", "Max 1 goal", "Unlimited Goals", true),
            PlanComparisonRow("7-Day Charts & Analytics", "Locked", "Full Analytics", false),
            PlanComparisonRow("Virtual Tree Species", "2 Starter", "All 5 Trees Unlocked", true)
        )
    }

    val totalMinutes = profile?.totalFocusMinutes ?: 0
    val bestStreak = profile?.bestStreak ?: 0
    val scholarRank = remember(totalMinutes) {
        when {
            totalMinutes >= 1800 -> "Grove Grandmaster"
            totalMinutes >= 900 -> "Exam Topper"
            totalMinutes >= 300 -> "Deep Scholar"
            totalMinutes >= 60 -> "Focused Sapling"
            else -> "Rising Seedling"
        }
    }

    val milestones = remember(totalMinutes, bestStreak) {
        listOf(
            PrimeMilestone(
                title = "5-Hour Deep Focus Trophy",
                rewardText = "+100 Bonus Rank XP · Deep Scholar",
                current = totalMinutes.coerceAtMost(300),
                target = 300,
                icon = Icons.Rounded.EmojiEvents,
                accent = AmberGlow
            ),
            PrimeMilestone(
                title = "15-Hour Exam Topper Crown",
                rewardText = "Exam Topper Badge · 2× Coin Boost",
                current = totalMinutes.coerceAtMost(900),
                target = 900,
                icon = Icons.Rounded.WorkspacePremium,
                accent = EmeraldMint
            ),
            PrimeMilestone(
                title = "7-Day Unbroken Streak Shield",
                rewardText = "+25 Daily Prime Streak Bonus Coins",
                current = bestStreak.coerceAtMost(7),
                target = 7,
                icon = Icons.Rounded.LocalFireDepartment,
                accent = TealCrystal
            )
        )
    }

    var selectedPlanKey by remember { mutableStateOf("quarterly") }
    var utrInput by remember { mutableStateOf("") }
    var adminPreviewCheckout by remember { mutableStateOf(false) }
    var lockAmountInQr by remember { mutableStateOf(false) }
    var upiIntentHint by remember { mutableStateOf<String?>(null) }

    val selectedPlan = plans.firstOrNull { it.key == selectedPlanKey } ?: plans.first()
    val hasConfiguredUpi = config.upiId.isNotBlank() && config.upiId.contains("@")
    val showCheckoutSection = !isAdmin || adminPreviewCheckout

    // QR URI: defaults to clean P2P QR (no fixed `am`) so GPay/PhonePe/Paytm Gallery-Scan works 100% on Personal UPI IDs!
    val qrUri = remember(config.upiId, config.merchantName, selectedPlan, lockAmountInQr) {
        if (hasConfiguredUpi) {
            UpiPaymentHelper.buildUpiUri(
                upiId = config.upiId,
                merchantName = config.merchantName,
                amountInr = selectedPlan.priceInr,
                note = "FocusGrove ${selectedPlan.title}",
                includeAmount = lockAmountInQr,
                includeTxnRef = false
            )
        } else null
    }

    val customQrBitmap = remember(config.customQrBase64) {
        UpiPaymentHelper.decodeBase64ToBitmap(config.customQrBase64)
    }

    val generatedQrBitmap = remember(qrUri) {
        qrUri?.let { UpiPaymentHelper.generateQrBitmap(it.toString(), sizePx = 560) }
    }

    val displayQrBitmap = customQrBitmap ?: generatedQrBitmap

    val installedUpiApps = remember(context) {
        UpiPaymentHelper.popularUpiApps.filter { app ->
            UpiPaymentHelper.isPackageInstalled(context, app.packageName)
        }
    }

    val upiPaymentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val outcome = UpiPaymentHelper.parseUpiActivityResult(result.data)
        when (outcome.status) {
            "SUCCESS", "SUBMITTED" -> {
                if (!outcome.utrOrRef.isNullOrBlank()) {
                    utrInput = outcome.utrOrRef.take(40)
                    upiIntentHint = "Payment received! Ref ${outcome.utrOrRef} auto-filled below — tap Submit Proof to unlock Prime."
                    onNotifyUser("Payment ref ${outcome.utrOrRef} captured! Tap Submit Proof below.")
                } else {
                    upiIntentHint = "Payment completed! Paste your 12-digit UTR from your UPI app below to unlock Prime."
                    onNotifyUser("Payment completed! Enter your 12-digit UTR below.")
                }
            }

            "FAILURE" -> {
                upiIntentHint = "If your UPI app declined the direct link, scan or save the PhonePe QR above, or tap a UPI app chip below (UPI ID is already copied)."
                onNotifyUser("Direct UPI link declined — scan/save the QR above or paste the copied UPI ID!")
            }

            else -> {
                upiIntentHint = "After completing ₹${selectedPlan.priceInr} payment, enter your 12-digit UTR number below to unlock Prime."
            }
        }
    }

    BotanicalGlassBackdrop(accentOrbColor = AmberGlow) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (showBackButton) Modifier.safeDrawingPadding() else Modifier),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (showBackButton) {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier.testTag("subscription_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back",
                                    tint = TextPrimary
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "FOCUSGROVE PRIME",
                                style = MaterialTheme.typography.labelSmall,
                                color = AmberGlow
                            )
                            Text(
                                text = if (isProActive) "Prime Membership Active" else "Upgrade to FocusGrove Prime",
                                style = MaterialTheme.typography.headlineSmall,
                                color = TextPrimary
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(AmberGlow.copy(alpha = 0.18f))
                                .border(1.dp, AmberGlow.copy(alpha = 0.6f), CircleShape)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.WorkspacePremium,
                                    contentDescription = "Prime Crown",
                                    tint = AmberGlow,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (isProActive) "ACTIVE" else "PRIME",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AmberGlow,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Luxury Botanical-Gold Hero Banner
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(176.dp)
                            .clip(RoundedCornerShape(26.dp))
                            .border(
                                1.dp,
                                if (isProActive) EmeraldMint.copy(alpha = 0.65f) else AmberGlow.copy(alpha = 0.6f),
                                RoundedCornerShape(26.dp)
                            )
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_lush_sanctuary_1795577506080),
                            contentDescription = "FocusGrove Prime sanctuary banner",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            ForestObsidian.copy(alpha = 0.92f),
                                            ForestObsidian.copy(alpha = 0.68f),
                                            AmberGlow.copy(alpha = 0.22f)
                                        )
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(
                                        if (isProActive) EmeraldMint.copy(alpha = 0.22f)
                                        else AmberGlow.copy(alpha = 0.24f)
                                    )
                                    .border(
                                        1.dp,
                                        if (isProActive) EmeraldMint else AmberGlow,
                                        CircleShape
                                    )
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (isProActive) Icons.Rounded.CheckCircle else Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = if (isProActive) EmeraldMint else AmberGlow,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = when {
                                        isAdmin -> "ADMIN FULL ACCESS"
                                        isProActive -> "PRIME ACTIVE · $daysLeft DAYS LEFT"
                                        else -> "2× COINS · UNLIMITED LOCK · SOUNDSCAPES"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isProActive) EmeraldMint else AmberGlow,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Column {
                                Text(
                                    text = if (isProActive) {
                                        "Every Prime Power Is Unlocked!"
                                    } else {
                                        "Study Like a Topper.\nZero Distractions."
                                    },
                                    style = MaterialTheme.typography.titleLarge,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(4.dp))
                                val subtitleText = if (!isAdmin && isProActive && (profile?.subscriptionExpiresAtMs ?: 0L) > 0L) {
                                    val fmt = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
                                    "Valid until ${fmt.format(Date(profile!!.subscriptionExpiresAtMs))} · 2× Coins & All Soundscapes ON"
                                } else {
                                    "Unlock Hard App Lock, Focus Soundscapes, 2× Coin Rewards, Marathon Timer & Full Charts."
                                }
                                Text(
                                    text = subtitleText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }

                // 3 Highlight Prime Power Pills
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PrimeHighlightTile(
                            icon = Icons.Rounded.MonetizationOn,
                            title = "2× Coins",
                            subtitle = "+25 Daily Bonus",
                            accent = AmberGlow,
                            modifier = Modifier.weight(1f)
                        )
                        PrimeHighlightTile(
                            icon = Icons.Rounded.MusicNote,
                            title = "4 Sounds",
                            subtitle = "Rain & 40Hz",
                            accent = TealCrystal,
                            modifier = Modifier.weight(1f)
                        )
                        PrimeHighlightTile(
                            icon = Icons.Rounded.Shield,
                            title = "Hard Lock",
                            subtitle = "Unlimited Apps",
                            accent = EmeraldMint,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // CLEAR FREE vs PRIME FEATURE COMPARISON MENU
                item {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        tintColor = EmeraldMint.copy(alpha = 0.08f),
                        borderAccent = GlassBorderHighlight.copy(alpha = 0.4f),
                        contentPadding = PaddingValues(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = null,
                                tint = AmberGlow,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "Free vs Prime — Feature Menu",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "See exactly what you unlock in Prime vs Free",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }

                        Spacer(Modifier.height(12.dp))

                        // Table Header
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White.copy(alpha = 0.06f))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Feature",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1.35f)
                            )
                            Text(
                                text = "FREE",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(0.85f)
                            )
                            Text(
                                text = "PRIME",
                                style = MaterialTheme.typography.labelSmall,
                                color = AmberGlow,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(1.1f)
                            )
                        }

                        Spacer(Modifier.height(6.dp))

                        comparisonRows.forEachIndexed { index, row ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = row.feature,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextPrimary,
                                    modifier = Modifier.weight(1.35f)
                                )
                                Row(
                                    modifier = Modifier.weight(0.85f),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (!row.freeHasAny) {
                                        Icon(
                                            imageVector = Icons.Rounded.Cancel,
                                            contentDescription = "Not in Free",
                                            tint = CoralAlert.copy(alpha = 0.85f),
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(Modifier.width(3.dp))
                                    }
                                    Text(
                                        text = row.freeLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (row.freeHasAny) TextSecondary else CoralAlert.copy(alpha = 0.9f),
                                        textAlign = TextAlign.Center
                                    )
                                }
                                Row(
                                    modifier = Modifier.weight(1.1f),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "Included in Prime",
                                        tint = EmeraldMint,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = row.primeLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EmeraldMint,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = TextAlign.End
                                    )
                                }
                            }
                            if (index < comparisonRows.lastIndex) {
                                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                            }
                        }

                        if (isAdmin) {
                            Spacer(Modifier.height(12.dp))
                            GlassOutlinedButton(
                                text = if (adminPreviewCheckout) "Hide Student UPI Checkout Preview" else "Preview Student UPI Checkout & QR",
                                icon = Icons.Rounded.Visibility,
                                accentColor = TealCrystal,
                                onClick = { adminPreviewCheckout = !adminPreviewCheckout },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("admin_preview_upi_checkout_button")
                            )
                        }
                    }
                }

                // PRIME REWARDS & SCHOLAR TROPHY TRACK
                item {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        tintColor = AmberGlow.copy(alpha = 0.10f),
                        borderAccent = AmberGlow.copy(alpha = 0.45f),
                        contentPadding = PaddingValues(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.EmojiEvents,
                                    contentDescription = "Prime Rewards",
                                    tint = AmberGlow,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "Prime Rewards & Rank",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Rank: $scholarRank · ${profile?.coins ?: 0} Coins",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = AmberGlow
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(
                                        if (isProActive) EmeraldMint.copy(alpha = 0.2f)
                                        else Color.White.copy(alpha = 0.08f)
                                    )
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = if (isProActive) "2× BOOST ON" else "1× FREE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isProActive) EmeraldMint else TextSecondary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Spacer(Modifier.height(12.dp))

                        milestones.forEach { milestone ->
                            val frac = (milestone.current.toFloat() / milestone.target.toFloat()).coerceIn(0f, 1f)
                            val done = milestone.current >= milestone.target
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 5.dp)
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
                                            imageVector = milestone.icon,
                                            contentDescription = null,
                                            tint = milestone.accent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = milestone.title,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = TextPrimary
                                        )
                                    }
                                    Text(
                                        text = if (done) "UNLOCKED" else "${milestone.current}/${milestone.target}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                        color = if (done) EmeraldMint else TextSecondary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = milestone.rewardText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                                Spacer(Modifier.height(5.dp))
                                LinearProgressIndicator(
                                    progress = { frac },
                                    color = if (done) EmeraldMint else milestone.accent,
                                    trackColor = Color.White.copy(alpha = 0.12f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(CircleShape)
                                )
                            }
                        }
                    }
                }

                // Plan Selector + Fixed Direct UPI Checkout
                if (showCheckoutSection) {
                    item {
                        Text(
                            text = if (isProActive && !isAdmin) "Extend Your Prime Plan" else "1. Choose Your Prime Plan",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }

                    items(plans, key = { it.key }) { plan ->
                        val selected = plan.key == selectedPlanKey
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedPlanKey = plan.key }
                                .testTag("plan_card_${plan.key}"),
                            tintColor = if (selected) AmberGlow.copy(alpha = 0.18f) else Color.Transparent,
                            borderAccent = if (selected) AmberGlow.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.14f),
                            contentPadding = PaddingValues(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = plan.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = TextPrimary
                                        )
                                        if (plan.badge != null) {
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = plan.badge,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(0xFF071512),
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(AmberGlow)
                                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = plan.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                                Text(
                                    text = "₹${plan.priceInr}",
                                    style = MaterialTheme.typography.headlineSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = if (selected) AmberGlow else TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    // Step 2: Direct UPI QR + Fixed ActivityResult UPI Launcher
                    item {
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            tintColor = TealCrystal.copy(alpha = 0.10f)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.AccountBalanceWallet,
                                    contentDescription = null,
                                    tint = TealCrystal,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "2. Pay ₹${selectedPlan.priceInr} Directly via UPI",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                            }
                            Spacer(Modifier.height(10.dp))

                            if (!hasConfiguredUpi && displayQrBitmap == null) {
                                Text(
                                    text = "Admin has not added a UPI ID or PhonePe QR yet. Open Admin Panel → UPI & Plans and save your UPI ID or upload your PhonePe QR.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AmberGlow
                                )
                            } else {
                                // PhonePe / UPI QR Code
                                if (displayQrBitmap != null) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(20.dp))
                                                .background(Color.White)
                                                .padding(12.dp)
                                                .testTag("upi_qr_code_image"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Image(
                                                bitmap = displayQrBitmap.asImageBitmap(),
                                                contentDescription = "Scan UPI QR code to pay ₹${selectedPlan.priceInr}",
                                                contentScale = ContentScale.Fit,
                                                modifier = Modifier.size(196.dp)
                                            )
                                        }
                                        Spacer(Modifier.height(8.dp))
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Rounded.QrCode2,
                                                contentDescription = null,
                                                tint = EmeraldMint,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = "Scan QR or Save to Gallery → Pay ₹${selectedPlan.priceInr} in PhonePe / GPay / Paytm",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextSecondary,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                        if (customQrBitmap == null) {
                                            Spacer(Modifier.height(6.dp))
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = "Pre-fill ₹${selectedPlan.priceInr} in QR (Business UPI)",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = TextSecondary
                                                )
                                                Switch(
                                                    checked = lockAmountInQr,
                                                    onCheckedChange = { lockAmountInQr = it },
                                                    colors = SwitchDefaults.colors(
                                                        checkedThumbColor = ForestObsidian,
                                                        checkedTrackColor = EmeraldMint
                                                    )
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        GlassOutlinedButton(
                                            text = "Save QR to Gallery",
                                            icon = Icons.Rounded.Download,
                                            accentColor = EmeraldMint,
                                            onClick = {
                                                val saved = UpiPaymentHelper.saveQrToGallery(
                                                    context = context,
                                                    bitmap = displayQrBitmap,
                                                    fileName = "FocusGrove_UPI_${selectedPlan.priceInr}_${System.currentTimeMillis() / 1000}"
                                                )
                                                if (saved) {
                                                    onNotifyUser("QR saved to Gallery! Open PhonePe/GPay/Paytm → Scan QR → Upload from Gallery & pay ₹${selectedPlan.priceInr}.")
                                                } else {
                                                    onNotifyUser("Could not save QR automatically. Take a screenshot or copy the UPI ID below.")
                                                }
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("save_upi_qr_button")
                                        )
                                    }
                                    Spacer(Modifier.height(12.dp))
                                }

                                // Copyable UPI ID Box
                                if (hasConfiguredUpi) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(Color.White.copy(alpha = 0.06f))
                                            .border(1.dp, TealCrystal.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = config.merchantName,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextSecondary
                                            )
                                            Text(
                                                text = config.upiId,
                                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily),
                                                color = EmeraldMint
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                UpiPaymentHelper.copyToClipboard(context, "UPI ID", config.upiId)
                                                onNotifyUser("Copied UPI ID: ${config.upiId}")
                                            },
                                            modifier = Modifier.testTag("copy_upi_id_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ContentCopy,
                                                contentDescription = "Copy UPI ID",
                                                tint = TealCrystal
                                            )
                                        }
                                    }
                                }

                                if (config.supportNote.isNotBlank()) {
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = config.supportNote,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }

                                Spacer(Modifier.height(12.dp))

                                // Direct Pay with UPI App Button
                                if (hasConfiguredUpi) {
                                    GlassPrimaryButton(
                                        text = "Pay ₹${selectedPlan.priceInr} with UPI App",
                                        icon = Icons.Rounded.OpenInNew,
                                        containerColor = EmeraldMint,
                                        onClick = {
                                            UpiPaymentHelper.copyToClipboard(context, "UPI ID", config.upiId)
                                            upiIntentHint = null
                                            val directUri = UpiPaymentHelper.buildUpiUri(
                                                upiId = config.upiId,
                                                merchantName = config.merchantName,
                                                amountInr = selectedPlan.priceInr,
                                                note = "FocusGrove ${selectedPlan.title}",
                                                includeAmount = true,
                                                includeTxnRef = true
                                            )
                                            val intent = UpiPaymentHelper.buildDirectUpiIntent(
                                                context = context,
                                                upiUri = directUri,
                                                amountInr = selectedPlan.priceInr
                                            )
                                            if (intent != null) {
                                                try {
                                                    upiPaymentLauncher.launch(intent)
                                                } catch (_: Exception) {
                                                    upiIntentHint = "Could not launch UPI app directly. UPI ID copied — scan/save QR or tap your UPI app below."
                                                    onNotifyUser("UPI ID copied — scan/save QR or open PhonePe/GPay/Paytm below.")
                                                }
                                            } else {
                                                upiIntentHint = "No UPI app detected on this phone. Copy the UPI ID or scan the QR from another phone."
                                                onNotifyUser("No UPI app detected. Copy UPI ID or scan QR from another phone.")
                                            }
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("pay_via_upi_app_button")
                                    )
                                }

                                // Quick Installed UPI App Chips (Auto-copies UPI ID + Saves QR + Opens App directly!)
                                if (installedUpiApps.isNotEmpty()) {
                                    Spacer(Modifier.height(10.dp))
                                    Text(
                                        text = "Or Open UPI App Directly (Copies UPI ID + Saves QR):",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        installedUpiApps.forEach { app ->
                                            Row(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(Color.White.copy(alpha = 0.08f))
                                                    .border(
                                                        1.dp,
                                                        TealCrystal.copy(alpha = 0.45f),
                                                        CircleShape
                                                    )
                                                    .clickable {
                                                        if (hasConfiguredUpi) {
                                                            UpiPaymentHelper.copyToClipboard(context, "UPI ID", config.upiId)
                                                        }
                                                        if (displayQrBitmap != null) {
                                                            UpiPaymentHelper.saveQrToGallery(
                                                                context = context,
                                                                bitmap = displayQrBitmap,
                                                                fileName = "FocusGrove_UPI_${selectedPlan.priceInr}_${System.currentTimeMillis() / 1000}"
                                                            )
                                                        }
                                                        val opened = UpiPaymentHelper.openUpiAppDirectly(
                                                            context = context,
                                                            packageName = app.packageName
                                                        )
                                                        if (opened) {
                                                            upiIntentHint = "Opened ${app.label}! UPI ID copied & QR saved in Gallery — pay ₹${selectedPlan.priceInr} and submit UTR below."
                                                            onNotifyUser("Opened ${app.label}! QR saved & UPI ID copied.")
                                                        } else {
                                                            onNotifyUser("Could not open ${app.label}. UPI ID is copied to clipboard.")
                                                        }
                                                    }
                                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                                                    .testTag("open_upi_${app.label.lowercase()}"),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = app.label,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = TextPrimary,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }
                                }

                                if (upiIntentHint != null) {
                                    Spacer(Modifier.height(10.dp))
                                    Text(
                                        text = upiIntentHint!!,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = AmberGlow
                                    )
                                }

                                Spacer(Modifier.height(16.dp))

                                Text(
                                    text = "3. Enter 12-Digit UPI UTR / Transaction Ref ID",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                                Spacer(Modifier.height(6.dp))
                                OutlinedTextField(
                                    value = utrInput,
                                    onValueChange = { utrInput = it.take(40) },
                                    label = { Text("12-digit UTR / UPI Ref Number") },
                                    placeholder = { Text("e.g., 432198765432") },
                                    singleLine = true,
                                    colors = glassTextFieldColors(),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("upi_utr_input")
                                )
                                Spacer(Modifier.height(10.dp))
                                GlassOutlinedButton(
                                    text = "Submit Proof & Unlock All Prime Features",
                                    icon = Icons.Rounded.Send,
                                    accentColor = AmberGlow,
                                    onClick = {
                                        val clean = utrInput.trim().replace(" ", "")
                                        if (clean.length < 6) {
                                            onNotifyUser("Please enter a valid UPI UTR / Ref ID (at least 6 characters).")
                                        } else {
                                            onSubmitUpiPayment(
                                                selectedPlan.key,
                                                selectedPlan.durationDays,
                                                selectedPlan.priceInr,
                                                clean,
                                                config.upiId.ifBlank { "PhonePe QR" }
                                            )
                                            utrInput = ""
                                            upiIntentHint = null
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("submit_upi_proof_button")
                                )
                            }
                        }
                    }
                }

                // Live Payment Request Status History
                if (myRequests.isNotEmpty()) {
                    item {
                        Text(
                            text = "Your UPI Payment Requests",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }
                    items(myRequests, key = { it.id }) { req ->
                        val (statusColor, statusLabel) = when (req.status) {
                            "approved" -> EmeraldMint to "APPROVED · PRIME UNLOCKED"
                            "rejected" -> CoralAlert to "REJECTED"
                            else -> AmberGlow to "PENDING ADMIN VERIFICATION"
                        }
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            borderAccent = statusColor.copy(alpha = 0.5f),
                            contentPadding = PaddingValues(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (req.status == "approved") Icons.Rounded.CheckCircle else Icons.Rounded.HourglassTop,
                                        contentDescription = null,
                                        tint = statusColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = statusLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = statusColor,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = "₹${req.amountInr}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = TextPrimary
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Plan: ${req.planKey.replaceFirstChar { it.uppercase() }} (${req.durationDays}d) · UTR: ${req.utrNumber}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            if (req.adminNote.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Admin: ${req.adminNote}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = statusColor
                                )
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(22.dp)) }
            }
        }
    }
}

@Composable
private fun PrimeHighlightTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    GlassCard(
        modifier = modifier,
        tintColor = accent.copy(alpha = 0.12f),
        borderAccent = accent.copy(alpha = 0.45f),
        contentPadding = PaddingValues(12.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = accent,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                textAlign = TextAlign.Center
            )
        }
    }
}
