package com.example.ui.admin

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CurrencyRupee
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AdminRecord
import com.example.data.model.Announcement
import com.example.data.model.PaymentRequest
import com.example.data.model.SubscriptionConfig
import com.example.data.model.UserProfile
import com.example.data.model.formatDurationShort
import com.example.ui.subscription.UpiPaymentHelper
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.BotanicalGlassBackdrop
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.ForestDeep
import com.example.ui.theme.GlassCard
import com.example.ui.theme.GlassOutlinedButton
import com.example.ui.theme.GlassPillChip
import com.example.ui.theme.GlassPrimaryButton
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.TealCrystal
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.glassTextFieldColors

@Composable
fun AdminPanelScreen(
    students: List<UserProfile>,
    announcements: List<Announcement>,
    admins: List<AdminRecord>,
    subscriptionConfig: SubscriptionConfig,
    paymentRequests: List<PaymentRequest>,
    onBack: () -> Unit,
    onSaveSubscriptionConfig: (SubscriptionConfig) -> Unit,
    onApprovePayment: (PaymentRequest) -> Unit,
    onRejectPayment: (PaymentRequest, String) -> Unit,
    onGrantPro: (student: UserProfile, planKey: String, durationDays: Int) -> Unit,
    onRevokePro: (student: UserProfile) -> Unit,
    onAwardCoins: (UserProfile, Int) -> Unit,
    onPublishAnnouncement: (title: String, message: String, category: String) -> Unit,
    onToggleAnnouncementActive: (Announcement) -> Unit,
    onDeleteAnnouncement: (String) -> Unit,
    onGrantAdmin: (uid: String, email: String) -> Unit,
    onRevokeAdmin: (uid: String) -> Unit
) {
    var activeSection by remember { mutableStateOf("payments") } // "payments" | "upi" | "students" | "notices"
    var showAnnouncementDialog by remember { mutableStateOf(false) }
    var showGrantAdminDialog by remember { mutableStateOf(false) }

    // Editable UPI & Pricing form state synced from Firestore
    val context = LocalContext.current
    var upiIdInput by remember { mutableStateOf(subscriptionConfig.upiId) }
    var merchantNameInput by remember { mutableStateOf(subscriptionConfig.merchantName) }
    var monthlyPriceInput by remember { mutableStateOf(subscriptionConfig.monthlyPriceInr.toString()) }
    var quarterlyPriceInput by remember { mutableStateOf(subscriptionConfig.quarterlyPriceInr.toString()) }
    var yearlyPriceInput by remember { mutableStateOf(subscriptionConfig.yearlyPriceInr.toString()) }
    var supportNoteInput by remember { mutableStateOf(subscriptionConfig.supportNote) }
    var proGatingInput by remember { mutableStateOf(subscriptionConfig.proGatingEnabled) }
    var customQrBase64Input by remember { mutableStateOf(subscriptionConfig.customQrBase64) }
    var detectedQrStatus by remember { mutableStateOf<String?>(null) }

    val qrPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val processed = UpiPaymentHelper.processUploadedQrImage(context, uri)
            if (processed != null) {
                customQrBase64Input = processed.base64
                val parsed = processed.parsedQr
                if (parsed != null) {
                    upiIdInput = parsed.upiId
                    if (parsed.merchantName.isNotBlank() &&
                        (merchantNameInput.isBlank() || merchantNameInput == "FocusGrove Pro" || merchantNameInput == "FocusGrove Prime")
                    ) {
                        merchantNameInput = parsed.merchantName
                    }
                    val qrKind = if (parsed.isBusinessMerchantQr) "Business QR" else "Personal UPI QR"
                    detectedQrStatus = "Detected $qrKind (${parsed.upiId}) — tap Save below!"
                } else {
                    detectedQrStatus = "QR image loaded! Make sure your UPI ID above is filled, then tap Save."
                }
            }
        }
    }

    val customQrPreviewBitmap = remember(customQrBase64Input) {
        UpiPaymentHelper.decodeBase64ToBitmap(customQrBase64Input)
    }

    LaunchedEffect(subscriptionConfig) {
        upiIdInput = subscriptionConfig.upiId
        merchantNameInput = subscriptionConfig.merchantName
        monthlyPriceInput = subscriptionConfig.monthlyPriceInr.toString()
        quarterlyPriceInput = subscriptionConfig.quarterlyPriceInr.toString()
        yearlyPriceInput = subscriptionConfig.yearlyPriceInr.toString()
        supportNoteInput = subscriptionConfig.supportNote
        proGatingInput = subscriptionConfig.proGatingEnabled
        customQrBase64Input = subscriptionConfig.customQrBase64
    }

    val pendingCount = remember(paymentRequests) { paymentRequests.count { it.status == "pending" } }
    val approvedRevenueInr = remember(paymentRequests) {
        paymentRequests.filter { it.status == "approved" }.sumOf { it.amountInr }
    }
    val proStudentsCount = remember(students) { students.count { it.isProActive() } }

    BotanicalGlassBackdrop(accentOrbColor = AmberGlow) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header Bar
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("admin_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back to FocusGrove",
                                tint = TextPrimary
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ADMIN CONSOLE",
                                style = MaterialTheme.typography.labelSmall,
                                color = AmberGlow
                            )
                            Text(
                                text = "UPI Subscriptions & Control",
                                style = MaterialTheme.typography.headlineSmall,
                                color = TextPrimary
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(AmberGlow.copy(alpha = 0.18f))
                                .border(1.dp, AmberGlow.copy(alpha = 0.5f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AdminPanelSettings,
                                contentDescription = "Admin verified",
                                tint = AmberGlow,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                // Live Platform & Revenue Metrics (2x2 KPI Grid)
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AdminStatTile(
                                modifier = Modifier.weight(1f),
                                icon = Icons.Rounded.CurrencyRupee,
                                accent = EmeraldMint,
                                value = "₹$approvedRevenueInr",
                                label = "UPI Revenue"
                            )
                            AdminStatTile(
                                modifier = Modifier.weight(1f),
                                icon = Icons.Rounded.AccountBalanceWallet,
                                accent = if (pendingCount > 0) CoralAlert else TealCrystal,
                                value = "$pendingCount",
                                label = "Pending Approvals"
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AdminStatTile(
                                modifier = Modifier.weight(1f),
                                icon = Icons.Rounded.WorkspacePremium,
                                accent = AmberGlow,
                                value = "$proStudentsCount",
                                label = "Active Pro Users"
                            )
                            AdminStatTile(
                                modifier = Modifier.weight(1f),
                                icon = Icons.Rounded.Group,
                                accent = TealCrystal,
                                value = "${students.size}",
                                label = "Total Students"
                            )
                        }
                    }
                }

                // Section Switcher Pills
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GlassPillChip(
                            label = if (pendingCount > 0) "Payments ($pendingCount)" else "Payments",
                            selected = activeSection == "payments",
                            icon = Icons.Rounded.CurrencyRupee,
                            accentColor = if (pendingCount > 0) CoralAlert else EmeraldMint,
                            onClick = { activeSection = "payments" },
                            modifier = Modifier.testTag("admin_tab_payments")
                        )
                        GlassPillChip(
                            label = "UPI & Plans",
                            selected = activeSection == "upi",
                            icon = Icons.Rounded.AccountBalanceWallet,
                            accentColor = AmberGlow,
                            onClick = { activeSection = "upi" },
                            modifier = Modifier.testTag("admin_tab_upi")
                        )
                        GlassPillChip(
                            label = "Students (${students.size})",
                            selected = activeSection == "students",
                            icon = Icons.Rounded.Group,
                            accentColor = EmeraldMint,
                            onClick = { activeSection = "students" },
                            modifier = Modifier.testTag("admin_tab_students")
                        )
                        GlassPillChip(
                            label = "Notices & Admins",
                            selected = activeSection == "notices",
                            icon = Icons.Rounded.Campaign,
                            accentColor = TealCrystal,
                            onClick = { activeSection = "notices" },
                            modifier = Modifier.testTag("admin_tab_notices")
                        )
                    }
                }

                when (activeSection) {
                    "payments" -> {
                        if (subscriptionConfig.upiId.isBlank()) {
                            item {
                                GlassCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    tintColor = AmberGlow.copy(alpha = 0.12f),
                                    borderAccent = AmberGlow.copy(alpha = 0.5f)
                                ) {
                                    Text(
                                        text = "Set Your Direct UPI ID First",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = AmberGlow
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "Open the 'UPI & Plans' tab to enter your UPI ID (e.g., name@okaxis) and ₹ plan prices so students can pay you directly.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    GlassPrimaryButton(
                                        text = "Configure UPI ID Now",
                                        icon = Icons.Rounded.AccountBalanceWallet,
                                        containerColor = AmberGlow,
                                        onClick = { activeSection = "upi" },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }

                        if (paymentRequests.isEmpty()) {
                            item {
                                GlassCard(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = "No UPI payment requests yet. When students pay to your UPI ID and submit their UTR number, they will appear here for 1-tap approval.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        } else {
                            items(paymentRequests, key = { it.id }) { req ->
                                AdminPaymentRequestCard(
                                    request = req,
                                    onApprove = { onApprovePayment(req) },
                                    onReject = { onRejectPayment(req, "UTR not received in UPI account") }
                                )
                            }
                        }
                    }

                    "upi" -> {
                        item {
                            GlassCard(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "Direct UPI Payment Settings",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Students pay directly to your UPI ID via GPay, PhonePe, Paytm, or BHIM.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                                Spacer(Modifier.height(14.dp))

                                OutlinedTextField(
                                    value = upiIdInput,
                                    onValueChange = { upiIdInput = it.trim().take(100) },
                                    label = { Text("Your UPI ID (VPA)") },
                                    placeholder = { Text("e.g., yourname@okaxis or 9876543210@ybl") },
                                    singleLine = true,
                                    colors = glassTextFieldColors(),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("admin_upi_id_input")
                                )
                                Spacer(Modifier.height(10.dp))

                                OutlinedTextField(
                                    value = merchantNameInput,
                                    onValueChange = { merchantNameInput = it.take(80) },
                                    label = { Text("Receiver / Brand Name") },
                                    placeholder = { Text("e.g., FocusGrove Pro") },
                                    singleLine = true,
                                    colors = glassTextFieldColors(),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(Modifier.height(12.dp))

                                Text(
                                    text = "Subscription Plan Prices (₹ INR)",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = AmberGlow
                                )
                                Spacer(Modifier.height(8.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = monthlyPriceInput,
                                        onValueChange = { monthlyPriceInput = it.filter(Char::isDigit).take(5) },
                                        label = { Text("30d (₹)") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        colors = glassTextFieldColors(),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = quarterlyPriceInput,
                                        onValueChange = { quarterlyPriceInput = it.filter(Char::isDigit).take(5) },
                                        label = { Text("90d (₹)") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        colors = glassTextFieldColors(),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = yearlyPriceInput,
                                        onValueChange = { yearlyPriceInput = it.filter(Char::isDigit).take(6) },
                                        label = { Text("1Yr (₹)") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        colors = glassTextFieldColors(),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                Spacer(Modifier.height(10.dp))

                                OutlinedTextField(
                                    value = supportNoteInput,
                                    onValueChange = { supportNoteInput = it.take(240) },
                                    label = { Text("Payment Instruction / Note") },
                                    colors = glassTextFieldColors(),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Spacer(Modifier.height(12.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Require Pro Subscription for Full Sections",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = TextPrimary
                                        )
                                        Text(
                                            text = "When ON, Pro unlocks unlimited apps, Hard Lock, Schedule, Goals & Analytics.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary
                                        )
                                    }
                                    Switch(
                                        checked = proGatingInput,
                                        onCheckedChange = { proGatingInput = it },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = ForestDeep,
                                            checkedTrackColor = AmberGlow
                                        )
                                    )
                                }

                                Spacer(Modifier.height(14.dp))

                                Text(
                                    text = "Custom PhonePe / Merchant QR Photo (Optional)",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = TealCrystal
                                )
                                Text(
                                    text = "Upload your PhonePe QR photo from Gallery so students scan your exact QR.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                                Spacer(Modifier.height(8.dp))

                                if (customQrPreviewBitmap != null) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.CenterHorizontally)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(Color.White)
                                            .padding(8.dp)
                                    ) {
                                        Image(
                                            bitmap = customQrPreviewBitmap.asImageBitmap(),
                                            contentDescription = "Uploaded PhonePe QR preview",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier.size(164.dp)
                                        )
                                    }
                                    Spacer(Modifier.height(8.dp))
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    GlassOutlinedButton(
                                        text = if (customQrPreviewBitmap != null) "Change QR Photo" else "Upload PhonePe QR",
                                        icon = Icons.Rounded.QrCode2,
                                        accentColor = TealCrystal,
                                        onClick = {
                                            qrPhotoPicker.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("admin_upload_qr_button")
                                    )
                                    if (customQrPreviewBitmap != null) {
                                        GlassOutlinedButton(
                                            text = "Remove",
                                            icon = Icons.Rounded.Close,
                                            accentColor = CoralAlert,
                                            onClick = {
                                                customQrBase64Input = ""
                                                detectedQrStatus = null
                                            },
                                            modifier = Modifier.testTag("admin_remove_qr_button")
                                        )
                                    }
                                }

                                if (detectedQrStatus != null) {
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = detectedQrStatus!!,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EmeraldMint,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                Spacer(Modifier.height(16.dp))

                                GlassPrimaryButton(
                                    text = "Save UPI & Subscription Settings",
                                    icon = Icons.Rounded.Save,
                                    containerColor = EmeraldMint,
                                    onClick = {
                                        onSaveSubscriptionConfig(
                                            SubscriptionConfig(
                                                upiId = upiIdInput.trim(),
                                                merchantName = merchantNameInput.trim().ifBlank { "FocusGrove Pro" },
                                                monthlyPriceInr = (monthlyPriceInput.toIntOrNull() ?: 99).coerceIn(1, 50_000),
                                                quarterlyPriceInr = (quarterlyPriceInput.toIntOrNull() ?: 249).coerceIn(1, 100_000),
                                                yearlyPriceInr = (yearlyPriceInput.toIntOrNull() ?: 799).coerceIn(1, 250_000),
                                                proGatingEnabled = proGatingInput,
                                                supportNote = supportNoteInput.trim(),
                                                customQrBase64 = customQrBase64Input
                                            )
                                        )
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("admin_save_upi_button")
                                )
                            }
                        }
                    }

                    "students" -> {
                        if (students.isEmpty()) {
                            item {
                                GlassCard(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = "No students registered yet.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary
                                    )
                                }
                            }
                        } else {
                            items(students, key = { it.userId.ifBlank { it.id } }) { student ->
                                AdminStudentCard(
                                    student = student,
                                    onGrant30dPro = { onGrantPro(student, "monthly", 30) },
                                    onGrant1YrPro = { onGrantPro(student, "yearly", 365) },
                                    onRevokePro = { onRevokePro(student) },
                                    onAward50Coins = { onAwardCoins(student, 50) }
                                )
                            }
                        }
                    }

                    else -> {
                        item {
                            GlassPrimaryButton(
                                text = "Publish Study Announcement",
                                icon = Icons.Rounded.Add,
                                containerColor = AmberGlow,
                                onClick = { showAnnouncementDialog = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("admin_new_announcement_button")
                            )
                        }

                        items(announcements, key = { it.id }) { ann ->
                            AdminAnnouncementCard(
                                announcement = ann,
                                onToggleActive = { onToggleAnnouncementActive(ann) },
                                onDelete = { onDeleteAnnouncement(ann.id) }
                            )
                        }

                        item {
                            Spacer(Modifier.height(6.dp))
                            GlassOutlinedButton(
                                text = "Add Another Admin by UID",
                                icon = Icons.Rounded.PersonAdd,
                                accentColor = TealCrystal,
                                onClick = { showGrantAdminDialog = true },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        item {
                            GlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                tintColor = AmberGlow.copy(alpha = 0.08f)
                            ) {
                                Text(
                                    text = "Owner Admin: chhayad978@gmail.com",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = AmberGlow
                                )
                                Text(
                                    text = "${admins.size} additional admin record(s)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }

                        items(admins, key = { it.id }) { record ->
                            GlassCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(record.email, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                        Text(
                                            text = "UID: ${record.id}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(onClick = { onRevokeAdmin(record.id) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Revoke admin",
                                            tint = CoralAlert
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(20.dp)) }
            }
        }
    }

    if (showAnnouncementDialog) {
        PublishAnnouncementDialog(
            onDismiss = { showAnnouncementDialog = false },
            onPublish = { title, msg, category ->
                showAnnouncementDialog = false
                onPublishAnnouncement(title, msg, category)
            }
        )
    }

    if (showGrantAdminDialog) {
        GrantAdminDialog(
            onDismiss = { showGrantAdminDialog = false },
            onGrant = { uid, email ->
                showGrantAdminDialog = false
                onGrantAdmin(uid, email)
            }
        )
    }
}

@Composable
private fun AdminPaymentRequestCard(
    request: PaymentRequest,
    onApprove: () -> Unit,
    onReject: () -> Unit
) {
    val isPending = request.status == "pending"
    val statusColor = when (request.status) {
        "approved" -> EmeraldMint
        "rejected" -> CoralAlert
        else -> AmberGlow
    }

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        borderAccent = statusColor.copy(alpha = 0.55f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = request.status.uppercase() + " · ${request.planKey.uppercase()} (${request.durationDays}d)",
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = request.studentName,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                if (request.studentEmail.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Email,
                            contentDescription = "Student email",
                            tint = TealCrystal,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = request.studentEmail,
                            style = MaterialTheme.typography.bodySmall,
                            color = TealCrystal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Text(
                text = "₹${request.amountInr}",
                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = JetBrainsMonoFamily),
                color = EmeraldMint,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(Modifier.height(8.dp))
        Text(
            text = "UTR / Ref ID: ${request.utrNumber}",
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
            color = AmberGlow
        )
        Text(
            text = "Paid to: ${request.upiIdPaidTo}",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary
        )

        if (isPending) {
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassPrimaryButton(
                    text = "Approve & Unlock",
                    icon = Icons.Rounded.CheckCircle,
                    containerColor = EmeraldMint,
                    onClick = onApprove,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("approve_payment_${request.id}")
                )
                GlassOutlinedButton(
                    text = "Reject",
                    icon = Icons.Rounded.Close,
                    accentColor = CoralAlert,
                    onClick = onReject,
                    modifier = Modifier.testTag("reject_payment_${request.id}")
                )
            }
        }
    }
}

@Composable
private fun AdminStatTile(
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
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.height(6.dp))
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

@Composable
private fun AdminStudentCard(
    student: UserProfile,
    onGrant30dPro: () -> Unit,
    onGrant1YrPro: () -> Unit,
    onRevokePro: () -> Unit,
    onAward50Coins: () -> Unit
) {
    val isPro = student.isProActive()
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        borderAccent = if (isPro) AmberGlow.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.14f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = student.displayName.ifBlank { "Student" },
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isPro) "PRO · ${student.proDaysRemaining()}d" else "FREE",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isPro) Color(0xFF071512) else TextSecondary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (isPro) AmberGlow else Color.White.copy(alpha = 0.10f))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
                if (student.email.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Email,
                            contentDescription = "Student email",
                            tint = TealCrystal,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = student.email,
                            style = MaterialTheme.typography.bodySmall,
                            color = TealCrystal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${student.studyTrack} · Focused ${formatDurationShort(student.totalFocusMinutes)} · ${student.distractionsBlocked} blocked",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.LocalFireDepartment,
                    contentDescription = null,
                    tint = EmeraldMint,
                    modifier = Modifier.size(16.dp)
                )
                Text("${student.currentStreak}d", style = MaterialTheme.typography.labelSmall, color = TextPrimary)
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GlassPillChip(
                label = "Unlock 30d Pro",
                selected = isPro,
                icon = Icons.Rounded.WorkspacePremium,
                accentColor = AmberGlow,
                onClick = onGrant30dPro
            )
            GlassPillChip(
                label = "Unlock 1Yr Pro",
                selected = false,
                icon = Icons.Rounded.WorkspacePremium,
                accentColor = EmeraldMint,
                onClick = onGrant1YrPro
            )
            if (isPro) {
                GlassPillChip(
                    label = "Revoke Pro",
                    selected = false,
                    icon = Icons.Rounded.Close,
                    accentColor = CoralAlert,
                    onClick = onRevokePro
                )
            }
            GlassPillChip(
                label = "+50 Coins",
                selected = false,
                icon = Icons.Rounded.MonetizationOn,
                accentColor = TealCrystal,
                onClick = onAward50Coins
            )
        }
    }
}

@Composable
private fun AdminAnnouncementCard(
    announcement: Announcement,
    onToggleActive: () -> Unit,
    onDelete: () -> Unit
) {
    val accent = when (announcement.category) {
        "challenge" -> EmeraldMint
        "exam" -> CoralAlert
        "update" -> TealCrystal
        else -> AmberGlow
    }
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        borderAccent = if (announcement.active) accent.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.12f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = announcement.category.uppercase() + if (announcement.active) " · LIVE" else " · PAUSED",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (announcement.active) accent else TextSecondary
                )
                Spacer(Modifier.height(4.dp))
                Text(announcement.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Spacer(Modifier.height(4.dp))
                Text(announcement.message, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete announcement",
                    tint = CoralAlert
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Visible on student Focus screen", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
            Switch(
                checked = announcement.active,
                onCheckedChange = { onToggleActive() },
                colors = SwitchDefaults.colors(checkedThumbColor = ForestDeep, checkedTrackColor = accent)
            )
        }
    }
}

@Composable
private fun PublishAnnouncementDialog(
    onDismiss: () -> Unit,
    onPublish: (title: String, message: String, category: String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("challenge") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ForestDeep,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        title = { Text("Publish Announcement") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "challenge" to "Challenge",
                        "exam" to "Exam Alert",
                        "tip" to "Study Tip",
                        "update" to "Update"
                    ).forEach { (key, label) ->
                        GlassPillChip(
                            label = label,
                            selected = category == key,
                            accentColor = AmberGlow,
                            onClick = { category = key }
                        )
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(75) },
                    label = { Text("Headline") },
                    singleLine = true,
                    colors = glassTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it.take(280) },
                    label = { Text("Message for Students") },
                    colors = glassTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (title.isNotBlank() && message.isNotBlank()) onPublish(title.trim(), message.trim(), category) },
                enabled = title.isNotBlank() && message.isNotBlank()
            ) {
                Text("Publish Live", color = AmberGlow, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) }
        }
    )
}

@Composable
private fun GrantAdminDialog(
    onDismiss: () -> Unit,
    onGrant: (uid: String, email: String) -> Unit
) {
    var uid by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ForestDeep,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        title = { Text("Add Administrator") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = uid,
                    onValueChange = { uid = it.trim().take(120) },
                    label = { Text("Firebase User UID") },
                    singleLine = true,
                    colors = glassTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it.trim().take(110) },
                    label = { Text("Admin Email") },
                    singleLine = true,
                    colors = glassTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (uid.matches(Regex("^[a-zA-Z0-9_\\-]+$")) && email.contains("@")) {
                        onGrant(uid, email)
                    }
                },
                enabled = uid.matches(Regex("^[a-zA-Z0-9_\\-]+$")) && email.contains("@")
            ) {
                Text("Grant Admin", color = TealCrystal, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) }
        }
    )
}
