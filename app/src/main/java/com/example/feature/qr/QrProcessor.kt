package com.example.feature.qr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class QrContentType(val label: String) {
    TEXT("Text"),
    URL("Website URL"),
    WIFI("Wi-Fi"),
    CONTACT("Contact"),
    EMAIL("Email"),
}

enum class WifiSecurity(val label: String, val qrCodeValue: String) {
    WPA("WPA/WPA2", "WPA"),
    WEP("WEP", "WEP"),
    NONE("No password", "nopass"),
}

data class DecodedQrInfo(
    val rawText: String,
    val detectedKind: String,
    val safeDetails: List<Pair<String, String>>,
    val isWebUrl: Boolean,
)

class QrProcessor(private val context: Context) {

    fun buildPayload(
        type: QrContentType,
        plainText: String = "",
        url: String = "",
        wifiSsid: String = "",
        wifiPassword: String = "",
        wifiSecurity: WifiSecurity = WifiSecurity.WPA,
        contactName: String = "",
        contactPhone: String = "",
        contactEmail: String = "",
        emailTo: String = "",
        emailSubject: String = "",
        emailBody: String = "",
    ): String {
        return when (type) {
            QrContentType.TEXT -> plainText.trim()
            QrContentType.URL -> {
                val trimmed = url.trim()
                if (trimmed.isNotEmpty() && !trimmed.contains("://")) "https://$trimmed" else trimmed
            }
            QrContentType.WIFI -> {
                val escapedSsid = escapeWifi(wifiSsid.trim())
                val escapedPass = escapeWifi(wifiPassword)
                if (wifiSecurity == WifiSecurity.NONE) {
                    "WIFI:T:nopass;S:$escapedSsid;;"
                } else {
                    "WIFI:T:${wifiSecurity.qrCodeValue};S:$escapedSsid;P:$escapedPass;;"
                }
            }
            QrContentType.CONTACT -> buildString {
                appendLine("BEGIN:VCARD")
                appendLine("VERSION:3.0")
                appendLine("FN:${contactName.trim()}")
                if (contactPhone.isNotBlank()) appendLine("TEL:${contactPhone.trim()}")
                if (contactEmail.isNotBlank()) appendLine("EMAIL:${contactEmail.trim()}")
                append("END:VCARD")
            }
            QrContentType.EMAIL -> {
                val to = emailTo.trim()
                val params = buildList {
                    if (emailSubject.isNotBlank()) add("subject=${Uri.encode(emailSubject.trim())}")
                    if (emailBody.isNotBlank()) add("body=${Uri.encode(emailBody.trim())}")
                }
                if (params.isEmpty()) "mailto:$to" else "mailto:$to?${params.joinToString("&")}"
            }
        }
    }

    suspend fun generateQrBitmap(
        payload: String,
        sizePx: Int,
        foregroundColor: Int,
        backgroundColor: Int,
    ): Bitmap = withContext(Dispatchers.Default) {
        if (payload.isBlank()) error("Enter content to generate a QR code")
        val hints = mapOf(
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 2,
        )
        val matrix = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val w = matrix.width
        val h = matrix.height
        val pixels = IntArray(w * h)
        for (y in 0 until h) {
            val offset = y * w
            for (x in 0 until w) {
                pixels[offset + x] = if (matrix.get(x, y)) foregroundColor else backgroundColor
            }
        }
        Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    suspend fun decodeFromUri(uri: Uri): DecodedQrInfo? = withContext(Dispatchers.IO) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        var sample = 1
        while (bounds.outWidth / sample > 1400 || bounds.outHeight / sample > 1400) {
            sample *= 2
        }
        val bmp = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: error("Unable to open image")
        try {
            decodeFromBitmap(bmp)
        } finally {
            bmp.recycle()
        }
    }

    fun decodeFromBitmap(bitmap: Bitmap): DecodedQrInfo? {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        return decodeFromLuminanceSource(RGBLuminanceSource(w, h, pixels))
    }

    fun decodeFromYuvByteArray(nv21OrYPlane: ByteArray, width: Int, height: Int): DecodedQrInfo? {
        val pixels = IntArray(width * height)
        for (i in pixels.indices) {
            val y = nv21OrYPlane[i].toInt() and 0xFF
            pixels[i] = Color.rgb(y, y, y)
        }
        return decodeFromLuminanceSource(RGBLuminanceSource(width, height, pixels))
    }

    private fun decodeFromLuminanceSource(source: RGBLuminanceSource): DecodedQrInfo? {
        val binary = BinaryBitmap(HybridBinarizer(source))
        val hints = mapOf(
            DecodeHintType.TRY_HARDER to true,
            DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
        )
        val raw = runCatching { MultiFormatReader().decode(binary, hints).text }.getOrNull() ?: return null
        return parseDecodedPayload(raw)
    }

    companion object {
        fun parseDecodedPayload(raw: String): DecodedQrInfo {
            val trimmed = raw.trim()
            val lower = trimmed.lowercase()
            return when {
                lower.startsWith("http://") || lower.startsWith("https://") -> {
                    val host = runCatching { java.net.URI(trimmed).host }.getOrNull()
                        ?: runCatching { Uri.parse(trimmed).host }.getOrNull().orEmpty()
                    DecodedQrInfo(
                        rawText = trimmed,
                        detectedKind = "Website URL",
                        safeDetails = listOf("Domain" to host.ifBlank { "Unknown" }, "Scheme" to if (lower.startsWith("https")) "HTTPS" else "HTTP (unencrypted)"),
                        isWebUrl = true,
                    )
                }
                trimmed.startsWith("WIFI:", ignoreCase = true) -> {
                    val ssid = Regex("S:([^;]+)").find(trimmed)?.groupValues?.getOrNull(1).orEmpty()
                    val auth = Regex("T:([^;]+)").find(trimmed)?.groupValues?.getOrNull(1).orEmpty()
                    val pass = Regex("P:([^;]+)").find(trimmed)?.groupValues?.getOrNull(1).orEmpty()
                    DecodedQrInfo(
                        rawText = trimmed,
                        detectedKind = "Wi-Fi Network",
                        safeDetails = buildList {
                            add("Network (SSID)" to ssid)
                            if (auth.isNotBlank()) add("Security" to auth)
                            if (pass.isNotBlank()) add("Password" to pass)
                        },
                        isWebUrl = false,
                    )
                }
                trimmed.startsWith("BEGIN:VCARD", ignoreCase = true) -> {
                    val fn = Regex("FN:(.+)").find(trimmed)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                    val tel = Regex("TEL[^:]*:(.+)").find(trimmed)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                    val email = Regex("EMAIL[^:]*:(.+)").find(trimmed)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                    DecodedQrInfo(
                        rawText = trimmed,
                        detectedKind = "Contact (vCard)",
                        safeDetails = buildList {
                            if (fn.isNotBlank()) add("Name" to fn)
                            if (tel.isNotBlank()) add("Phone" to tel)
                            if (email.isNotBlank()) add("Email" to email)
                        },
                        isWebUrl = false,
                    )
                }
                lower.startsWith("mailto:") -> {
                    DecodedQrInfo(
                        rawText = trimmed,
                        detectedKind = "Email",
                        safeDetails = listOf("Address" to trimmed.removePrefix("mailto:").substringBefore('?')),
                        isWebUrl = false,
                    )
                }
                else -> DecodedQrInfo(
                    rawText = trimmed,
                    detectedKind = "Plain Text",
                    safeDetails = listOf("Length" to "${trimmed.length} characters"),
                    isWebUrl = false,
                )
            }
        }

        private fun escapeWifi(value: String): String =
            value.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace(":", "\\:")
    }
}
