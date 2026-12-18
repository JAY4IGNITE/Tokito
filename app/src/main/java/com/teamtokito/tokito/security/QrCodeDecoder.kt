package com.teamtokito.tokito.security

import android.graphics.Bitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader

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

    private val FAST_QR_HINTS = mapOf(
        DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE)
    )

    private val THOROUGH_HINTS = mapOf(
        DecodeHintType.POSSIBLE_FORMATS to listOf(
            BarcodeFormat.QR_CODE,
            BarcodeFormat.AZTEC,
            BarcodeFormat.DATA_MATRIX
        ),
        DecodeHintType.TRY_HARDER to true
    )

    private val qrReader = ThreadLocal.withInitial { QRCodeReader() }
    private val multiReader = ThreadLocal.withInitial {
        MultiFormatReader().apply { setHints(THOROUGH_HINTS) }
    }

    private val DANGEROUS_PREFIXES = listOf(
        "http://", "https://", "www.", "javascript:", "vbscript:", "data:", "intent:", "file:", "content:", "market:",
        "android-app:", "ftp:", "ms-", "tg:", "whatsapp:"
    )
    private val BARE_DOMAIN_REGEX = Regex("^[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+([/?#].*)?$")

    fun decodeYuv(yuvBytes: ByteArray, width: Int, height: Int): String? {
        if (width <= 0 || height <= 0 || yuvBytes.size < width * height) return null
        // Only the middle of the frame counts, so a second code at the edge cannot win over the one aimed at.
        val side = (minOf(width, height) * 0.7f).toInt()
        val source = PlanarYUVLuminanceSource(yuvBytes, width, height, (width - side) / 2, (height - side) / 2, side, side, false)
        return decodeFast(source)
    }

    private fun decodeFast(source: LuminanceSource): String? {
        val reader = qrReader.get() ?: return null
        // 1. Fast pass: HybridBinarizer (standard lighting)
        runCatching {
            val result = reader.decode(BinaryBitmap(HybridBinarizer(source)), FAST_QR_HINTS)
            reader.reset()
            return result.text
        }
        reader.reset()

        // 2. Fast fallback: GlobalHistogramBinarizer (handles screen glare / low contrast)
        runCatching {
            val result = reader.decode(BinaryBitmap(GlobalHistogramBinarizer(source)), FAST_QR_HINTS)
            reader.reset()
            return result.text
        }
        reader.reset()

        // 3. Inverted QR fallback (white QR on dark background)
        runCatching {
            val result = reader.decode(BinaryBitmap(GlobalHistogramBinarizer(source.invert())), FAST_QR_HINTS)
            reader.reset()
            return result.text
        }
        reader.reset()
        return null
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
        val source = RGBLuminanceSource(width, height, pixels)
        decodeFast(source)?.let { return it }
        val multi = multiReader.get() ?: return null
        return runCatching {
            multi.decodeWithState(BinaryBitmap(HybridBinarizer(source))).text
        }.also {
            multi.reset()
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

        // Text that carries a link ("Pay now at http://..."): judge the link, not the sentence around it.
        LinkScanner.extractUrls(trimmed).firstOrNull()?.let { url ->
            return ScanClassification.WebOrDeepLink(url, LinkScanner.scan(url))
        }

        return ScanClassification.PlainText(trimmed)
    }
}
