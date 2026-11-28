package com.example.ui.subscription

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import androidx.core.content.FileProvider
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

data class KnownUpiApp(
    val label: String,
    val packageName: String
)

data class UpiIntentOutcome(
    val status: String, // "SUCCESS", "SUBMITTED", "FAILURE", "CANCELLED"
    val utrOrRef: String?,
    val rawMessage: String
)

data class ParsedUpiQr(
    val upiId: String,
    val merchantName: String,
    val merchantCode: String,
    val mode: String,
    val purpose: String,
    val orgId: String,
    val sign: String,
    val rawPayload: String
) {
    val isBusinessMerchantQr: Boolean
        get() = merchantCode.isNotBlank() && merchantCode != "0000"
}

data class ProcessedQrUpload(
    val base64: String,
    val parsedQr: ParsedUpiQr?
)

object UpiPaymentHelper {

    val popularUpiApps = listOf(
        KnownUpiApp("PhonePe", "com.phonepe.app"),
        KnownUpiApp("GPay", "com.google.android.apps.nbu.paisa.user"),
        KnownUpiApp("Paytm", "net.one97.paytm"),
        KnownUpiApp("BHIM", "in.org.npci.upiapp"),
        KnownUpiApp("FamPay", "com.fampay.in"),
        KnownUpiApp("Amazon Pay", "in.amazon.mShop.android.shopping")
    )

    private fun sanitizeUpiText(raw: String, fallback: String): String {
        val cleaned = raw
            .replace(Regex("[^A-Za-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(32)
        return cleaned.ifBlank { fallback }
    }

    /**
     * Builds a clean NPCI-compliant upi://pay URI.
     *
     * CRITICAL INDIA UPI RULES:
     * - NEVER attach a fabricated `tr=` (Transaction Reference ID) without a registered gateway
     *   merchant code + bank signature — fake `tr=` causes PhonePe/GPay/Paytm to immediately
     *   reject payments with "Transaction declined for security reasons".
     * - If Admin uploaded a PhonePe Business / Merchant QR (`parsedQr` with valid `mc`),
     *   preserve its authentic `pa`, `pn`, `mc`, `mode`, `purpose`, `orgid` so merchant UPI
     *   payments succeed directly inside PhonePe/GPay/Paytm!
     */
    fun buildUpiUri(
        upiId: String,
        merchantName: String,
        amountInr: Int,
        note: String,
        includeAmount: Boolean = true,
        parsedQr: ParsedUpiQr? = null
    ): Uri {
        val effectivePa = upiId.trim().ifBlank { parsedQr?.upiId.orEmpty() }
        val effectivePn = parsedQr?.merchantName?.takeIf { it.isNotBlank() }
            ?: sanitizeUpiText(merchantName, "FocusGrove Prime")

        val builder = Uri.Builder()
            .scheme("upi")
            .authority("pay")
            .appendQueryParameter("pa", effectivePa)
            .appendQueryParameter("pn", effectivePn)
            .appendQueryParameter("cu", "INR")

        if (parsedQr != null && parsedQr.isBusinessMerchantQr) {
            builder.appendQueryParameter("mc", parsedQr.merchantCode)
            if (parsedQr.mode.isNotBlank()) builder.appendQueryParameter("mode", parsedQr.mode)
            if (parsedQr.purpose.isNotBlank()) builder.appendQueryParameter("purpose", parsedQr.purpose)
            if (parsedQr.orgId.isNotBlank()) builder.appendQueryParameter("orgid", parsedQr.orgId)
        }

        if (includeAmount && amountInr > 0) {
            builder.appendQueryParameter("am", "$amountInr")
        }

        val cleanNote = sanitizeUpiText(note, "FocusGrove Prime")
        if (cleanNote.isNotBlank()) {
            builder.appendQueryParameter("tn", cleanNote)
        }

        return builder.build()
    }

    /**
     * Dynamically discovers ALL installed UPI apps on the phone (PhonePe, GPay, Paytm, BHIM,
     * FamPay, Amazon Pay, CRED, Super.money, etc.) using both `upi://pay` intent resolution
     * and explicit package visibility queries.
     */
    fun discoverInstalledUpiApps(context: Context): List<KnownUpiApp> {
        val pm = context.packageManager
        val discovered = LinkedHashMap<String, KnownUpiApp>()

        // 1. Add known popular UPI apps in priority order if installed
        for (app in popularUpiApps) {
            if (isPackageInstalled(context, app.packageName)) {
                discovered[app.packageName] = app
            }
        }

        // 2. Discover any additional installed UPI handlers (e.g., CRED, Navi, Slice, Bank UPIs)
        val probe = Intent(Intent.ACTION_VIEW, Uri.parse("upi://pay"))
        val resolved = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(probe, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(probe, PackageManager.MATCH_DEFAULT_ONLY)
            }
        }.getOrDefault(emptyList())

        for (info in resolved) {
            val pkg = info.activityInfo?.packageName ?: continue
            if (pkg !in discovered) {
                val label = runCatching { info.loadLabel(pm).toString().trim() }
                    .getOrNull()
                    ?.takeIf { it.isNotBlank() }
                    ?: pkg
                discovered[pkg] = KnownUpiApp(label = label, packageName = pkg)
            }
        }
        return discovered.values.toList()
    }

    /**
     * Builds a direct UPI Intent targeting a specific UPI app package (preferred on ColorOS/MIUI/
     * Android 13-16 because Intent.createChooser often breaks startActivityForResult callbacks on
     * PhonePe & GPay!). Never adds FLAG_ACTIVITY_NEW_TASK so callingActivity stays non-null.
     */
    fun buildDirectUpiIntent(
        context: Context,
        upiUri: Uri,
        amountInr: Int,
        targetPackage: String? = null
    ): Intent? {
        val baseIntent = Intent(Intent.ACTION_VIEW, upiUri).apply {
            if (targetPackage != null) {
                setPackage(targetPackage)
            }
        }
        val handlers = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.queryIntentActivities(
                    baseIntent,
                    PackageManager.ResolveInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.queryIntentActivities(baseIntent, 0)
            }
        }.getOrDefault(emptyList())

        if (handlers.isEmpty()) return null

        return if (targetPackage != null || handlers.size == 1) {
            if (targetPackage == null && handlers.size == 1) {
                baseIntent.setPackage(handlers.first().activityInfo.packageName)
            }
            baseIntent
        } else {
            Intent.createChooser(baseIntent, "Pay ₹$amountInr via UPI")
        }
    }

    /**
     * Parses the NPCI standard `response` string returned by GPay / PhonePe / Paytm / BHIM
     * from ActivityResultContracts.StartActivityForResult().
     */
    fun parseUpiActivityResult(data: Intent?): UpiIntentOutcome {
        val raw = data?.getStringExtra("response")?.trim().orEmpty()
        if (raw.isBlank()) {
            return UpiIntentOutcome(
                status = "CANCELLED",
                utrOrRef = null,
                rawMessage = "No response from UPI app."
            )
        }
        val params = mutableMapOf<String, String>()
        raw.split("&").forEach { pair ->
            val idx = pair.indexOf('=')
            if (idx > 0) {
                val key = pair.substring(0, idx).lowercase(Locale.US)
                val value = pair.substring(idx + 1).trim()
                params[key] = value
            }
        }
        val statusRaw = (params["status"] ?: "").uppercase(Locale.US)
        val normalizedStatus = when {
            statusRaw == "SUCCESS" || statusRaw == "COMPLETED" -> "SUCCESS"
            statusRaw == "SUBMITTED" || statusRaw == "PENDING" -> "SUBMITTED"
            statusRaw.contains("FAIL") || statusRaw.contains("DECLIN") -> "FAILURE"
            else -> "CANCELLED"
        }
        val ref = params["approvalrefno"]
            ?.takeIf { it.isNotBlank() && it.lowercase(Locale.US) != "null" }
            ?: params["txnid"]?.takeIf { it.isNotBlank() && it.lowercase(Locale.US) != "null" }
            ?: params["txnref"]?.takeIf { it.isNotBlank() && it.lowercase(Locale.US) != "null" }

        return UpiIntentOutcome(
            status = normalizedStatus,
            utrOrRef = ref,
            rawMessage = raw
        )
    }

    /**
     * Decodes a QR code string from any Bitmap (such as an Admin-uploaded PhonePe QR screenshot)
     * using ZXing MultiFormatReader.
     */
    fun decodeQrFromBitmap(bitmap: Bitmap): String? {
        return try {
            val w = bitmap.width
            val h = bitmap.height
            if (w <= 0 || h <= 0) return null
            // Limit decode resolution to <= 1200px to avoid OOM on 4K phone screenshots
            val maxDecode = 1200
            val scale = minOf(maxDecode.toFloat() / w, maxDecode.toFloat() / h, 1f)
            val working = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    bitmap,
                    (w * scale).toInt().coerceAtLeast(1),
                    (h * scale).toInt().coerceAtLeast(1),
                    true
                )
            } else bitmap

            val pixels = IntArray(working.width * working.height)
            working.getPixels(pixels, 0, working.width, 0, 0, working.width, working.height)
            if (working !== bitmap) working.recycle()

            val source = RGBLuminanceSource(working.width, working.height, pixels)
            val binaryBitmap = BinaryBitmap(HybridBinarizer(source))
            val hints = mapOf(
                DecodeHintType.TRY_HARDER to true,
                DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE)
            )
            MultiFormatReader().decode(binaryBitmap, hints)?.text?.trim()?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Parses a decoded PhonePe / GPay / Paytm / BharatPe QR payload (`upi://pay?pa=...&pn=...&mc=...`).
     */
    fun parseUpiQrPayload(rawPayload: String?): ParsedUpiQr? {
        if (rawPayload.isNullOrBlank()) return null
        val trimmed = rawPayload.trim()
        if (!trimmed.startsWith("upi://", ignoreCase = true)) return null
        return try {
            val uri = Uri.parse(trimmed)
            val pa = uri.getQueryParameter("pa")?.trim().orEmpty()
            if (pa.isBlank() || !pa.contains("@")) return null
            ParsedUpiQr(
                upiId = pa,
                merchantName = uri.getQueryParameter("pn")?.trim().orEmpty(),
                merchantCode = uri.getQueryParameter("mc")?.trim().orEmpty(),
                mode = uri.getQueryParameter("mode")?.trim().orEmpty(),
                purpose = uri.getQueryParameter("purpose")?.trim().orEmpty(),
                orgId = uri.getQueryParameter("orgid")?.trim().orEmpty(),
                sign = uri.getQueryParameter("sign")?.trim().orEmpty(),
                rawPayload = trimmed
            )
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Generates a crisp black-on-white ISO-18004 QR Code Bitmap readable by GPay, PhonePe, Paytm, BHIM.
     */
    fun generateQrBitmap(content: String, sizePx: Int = 560): Bitmap? {
        return try {
            val hints = mapOf(
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                EncodeHintType.MARGIN to 2,
                EncodeHintType.CHARACTER_SET to "UTF-8"
            )
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val pixels = IntArray(sizePx * sizePx)
            for (y in 0 until sizePx) {
                val offset = y * sizePx
                for (x in 0 until sizePx) {
                    pixels[offset + x] = if (matrix[x, y]) AndroidColor.BLACK else AndroidColor.WHITE
                }
            }
            Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun copyToClipboard(context: Context, label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    fun isPackageInstalled(context: Context, packageName: String): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(packageName, 0)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Opens a specific UPI app's home screen directly after copying Admin's UPI ID / saving QR.
     */
    fun openUpiAppDirectly(context: Context, packageName: String): Boolean {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(launchIntent)
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Saves the UPI QR bitmap to the device's Pictures/FocusGrove gallery using MediaStore
     * (zero storage permissions required on Android 10+).
     */
    fun saveQrToGallery(context: Context, bitmap: Bitmap, fileName: String): Boolean {
        return try {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "$fileName.png")
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        "${Environment.DIRECTORY_PICTURES}/FocusGrove"
                    )
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
            resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            } ?: return false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Shares the UPI QR PNG via FileProvider directly to PhonePe / GPay / Paytm / BHIM.
     * UPI apps automatically scan shared QR images through their native QR pipeline,
     * bypassing NPCI personal-UPI deep-link blocks 100% of the time!
     */
    fun shareQrImageToUpiApp(
        context: Context,
        bitmap: Bitmap,
        amountInr: Int,
        upiId: String,
        targetPackage: String? = null
    ): Boolean {
        return try {
            val qrDir = File(context.cacheDir, "upi_qr").apply { mkdirs() }
            val qrFile = File(qrDir, "focusgrove_upi_qr.png")
            FileOutputStream(qrFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                qrFile
            )
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, contentUri)
                putExtra(
                    Intent.EXTRA_TEXT,
                    "Pay ₹$amountInr to $upiId for FocusGrove Prime"
                )
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (targetPackage != null) {
                    setPackage(targetPackage)
                }
            }
            val launchIntent = if (targetPackage != null) {
                sendIntent
            } else {
                Intent.createChooser(sendIntent, "Send QR to PhonePe / GPay / Paytm (Pay ₹$amountInr)")
            }
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Reads an Admin-selected PhonePe/Business QR photo from Android Photo Picker,
     * decodes its embedded UPI QR payload BEFORE resizing (for max accuracy),
     * scales crisply up to 560px, and returns both Base64 (< 145 KB) and parsed UPI details.
     */
    fun processUploadedQrImage(context: Context, uri: Uri): ProcessedQrUpload? {
        return try {
            val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return null
            val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size) ?: return null
            val parsedQr = parseUpiQrPayload(decodeQrFromBitmap(decoded))

            val maxDim = 560
            val scale = minOf(maxDim.toFloat() / decoded.width, maxDim.toFloat() / decoded.height, 1f)
            val resized = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * scale).toInt().coerceAtLeast(1),
                    (decoded.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            } else decoded
            var quality = 86
            var encoded = ""
            while (quality >= 38) {
                val baos = ByteArrayOutputStream()
                resized.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                encoded = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                if (encoded.length <= 145_000) break
                quality -= 10
            }
            if (resized !== decoded) resized.recycle()
            decoded.recycle()
            val cleanBase64 = encoded.takeIf { it.isNotBlank() && it.length <= 150_000 } ?: return null
            ProcessedQrUpload(base64 = cleanBase64, parsedQr = parsedQr)
        } catch (_: Exception) {
            null
        }
    }

    fun decodeBase64ToBitmap(base64: String): Bitmap? {
        if (base64.isBlank()) return null
        return try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }
}
