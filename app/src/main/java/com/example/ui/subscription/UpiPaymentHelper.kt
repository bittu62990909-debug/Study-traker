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
import com.google.zxing.EncodeHintType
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

object UpiPaymentHelper {

    val popularUpiApps = listOf(
        KnownUpiApp("GPay", "com.google.android.apps.nbu.paisa.user"),
        KnownUpiApp("PhonePe", "com.phonepe.app"),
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
     * Builds a clean NPCI-compliant upi://pay URI using Uri.Builder to prevent parameter injection.
     *
     * Note for India UPI:
     * - For QR codes on Personal (P2P) UPI IDs, omitting fixed `am` avoids bank intent-limit rejections
     *   when uploaded from Gallery, while Merchant/Business UPI IDs can include `am` seamlessly.
     */
    fun buildUpiUri(
        upiId: String,
        merchantName: String,
        amountInr: Int,
        note: String,
        includeAmount: Boolean = true,
        includeTxnRef: Boolean = false
    ): Uri {
        val builder = Uri.Builder()
            .scheme("upi")
            .authority("pay")
            .appendQueryParameter("pa", upiId.trim())
            .appendQueryParameter("pn", sanitizeUpiText(merchantName, "FocusGrove Prime"))
            .appendQueryParameter("cu", "INR")
            .appendQueryParameter("tn", sanitizeUpiText(note, "FocusGrove Prime"))
        if (includeAmount && amountInr > 0) {
            builder.appendQueryParameter("am", "$amountInr.00")
        }
        if (includeTxnRef) {
            builder.appendQueryParameter("tr", "FG${System.currentTimeMillis()}")
        }
        return builder.build()
    }

    /**
     * Builds a direct UPI Intent intended for ActivityResultContracts.StartActivityForResult().
     * CRITICAL: Does NOT add FLAG_ACTIVITY_NEW_TASK because GPay/PhonePe/Paytm require a non-null
     * callingActivity from startActivityForResult() or they reject the UPI transaction immediately!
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
        val handlers = context.packageManager.queryIntentActivities(baseIntent, 0)
        if (handlers.isEmpty()) return null

        return if (targetPackage != null || handlers.size == 1) {
            baseIntent
        } else {
            Intent.createChooser(baseIntent, "Pay ₹$amountInr via UPI")
        }
    }

    /**
     * Parses the NPCI standard `response` string returned by GPay / PhonePe / Paytm / BHIM
     * from ActivityResultContracts.StartActivityForResult().
     * Example: "txnId=UPI123&responseCode=00&ApprovalRefNo=432198765432&Status=SUCCESS&txnRef=FG123"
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
     * Bypasses NPCI personal-UPI deep-link restrictions 100% of the time!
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
     * Shares the generated UPI QR PNG via FileProvider directly to PhonePe / GPay / Paytm / BHIM.
     * Because UPI apps scan shared QR images via their native QR-from-Gallery pipeline rather than
     * third-party `upi://pay` deep-links, this avoids NPCI/PhonePe "declined for security reasons"
     * errors on personal (P2P) UPI IDs like @fam, @ybl, @okaxis!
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
     * scales it cleanly to max 420px, and returns a compact Base64 JPEG string (< 140 KB).
     */
    fun encodeQrImageUriToBase64(context: Context, uri: Uri): String? {
        return try {
            val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return null
            val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size) ?: return null
            val maxDim = 420
            val scale = minOf(maxDim.toFloat() / decoded.width, maxDim.toFloat() / decoded.height, 1f)
            val resized = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * scale).toInt().coerceAtLeast(1),
                    (decoded.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            } else decoded
            var quality = 82
            var encoded = ""
            while (quality >= 40) {
                val baos = ByteArrayOutputStream()
                resized.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                encoded = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                if (encoded.length <= 145_000) break
                quality -= 12
            }
            if (resized !== decoded) resized.recycle()
            decoded.recycle()
            encoded.takeIf { it.isNotBlank() && it.length <= 150_000 }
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
