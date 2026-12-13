package com.teamtokito.tokito.security

import android.graphics.Bitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer

sealed interface ScanClassification {
    data class ValidUpi(val payment: UpiPayment) : ScanClassification
    data class InvalidUpi(val reason: String) : ScanClassification
    data class WebOrDeepLink(val url: String, val localVerdict: LinkScanner.LinkVerdict) : ScanClassification
    data class PlainText(val text: String) : ScanClassification
}

/**
 * Decodes QR/2D barcodes from camera YUV frames, bitmaps, or pixel arrays via ZXing,
 * then classifies the payload into UPI, Web/DeepLink, or plain text.
 */
object QrCodeDecoder {

    private val HINTS = mapOf(
        DecodeHintType.POSSIBLE_FORMATS to listOf(
            BarcodeFormat.QR_CODE,
            BarcodeFormat.AZTEC,
            BarcodeFormat.DATA_MATRIX
        ),
        DecodeHintType.TRY_HARDER to true
    )

    private val DANGEROUS_PREFIXES = listOf("http://", "https://", "www.", "javascript:", "vbscript:", "data:", "intent:", "file:")
    private val BARE_DOMAIN_REGEX = Regex("^[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+([/?#].*)?$")

    fun decodeYuv(yuvBytes: ByteArray, width: Int, height: Int): String? {
        if (width <= 0 || height <= 0 || yuvBytes.size < width * height) return null
        return runCatching {
            val source = PlanarYUVLuminanceSource(yuvBytes, width, height, 0, 0, width, height, false)
            val bitmap = BinaryBitmap(HybridBinarizer(source))
            MultiFormatReader().apply { setHints(HINTS) }.decodeWithState(bitmap).text
        }.getOrNull()
    }

    fun decodeBitmap(bitmap: Bitmap): String? {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return null
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        return decodePixels(pixels, w, h)
    }

    fun decodePixels(pixels: IntArray, width: Int, height: Int): String? {
        if (width <= 0 || height <= 0 || pixels.size < width * height) return null
        return runCatching {
            val source = RGBLuminanceSource(width, height, pixels)
            val bitmap = BinaryBitmap(HybridBinarizer(source))
            MultiFormatReader().apply { setHints(HINTS) }.decodeWithState(bitmap).text
        }.getOrNull()
    }

    fun classifyPayload(raw: String): ScanClassification {
        val trimmed = raw.trim()
        when (val upi = UpiQrParser.parse(trimmed)) {
            is UpiParseResult.Valid -> return ScanClassification.ValidUpi(upi.payment)
            is UpiParseResult.Invalid -> return ScanClassification.InvalidUpi(upi.reason)
            UpiParseResult.NotUpi -> Unit
        }

        val lower = trimmed.lowercase()
        val isUrlLike = DANGEROUS_PREFIXES.any { lower.startsWith(it) } || BARE_DOMAIN_REGEX.matches(trimmed)
        if (isUrlLike) {
            val normalized = if (lower.startsWith("www.") || BARE_DOMAIN_REGEX.matches(trimmed)) {
                "https://$trimmed"
            } else {
                trimmed
            }
            return ScanClassification.WebOrDeepLink(normalized, LinkScanner.scan(normalized))
        }

        return ScanClassification.PlainText(trimmed)
    }
}
