package com.teamtokito.tokito

import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.teamtokito.tokito.security.LinkScanner
import com.teamtokito.tokito.security.QrCodeDecoder
import com.teamtokito.tokito.security.ScanClassification
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QrCodeDecoderTest {

    @Test
    fun decodesGeneratedQrPixelMatrixAndClassifiesUpi() {
        val payload = "upi://pay?pa=shop@okicici&pn=CornerStore&am=45.00&cu=INR"
        val matrix = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, 200, 200)
        val pixels = IntArray(200 * 200) { idx ->
            val x = idx % 200
            val y = idx / 200
            if (matrix.get(x, y)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
        }
        val decoded = QrCodeDecoder.decodePixels(pixels, 200, 200)
        assertEquals(payload, decoded)

        val classified = QrCodeDecoder.classifyPayload(decoded!!)
        assertTrue(classified is ScanClassification.ValidUpi)
        assertEquals("shop@okicici", (classified as ScanClassification.ValidUpi).payment.vpa)
    }

    @Test
    fun classifiesMaliciousUrlAndPlainTextAccurately() {
        val danger = QrCodeDecoder.classifyPayload("http://paytrn-kyc-update.xyz/login.apk")
        assertTrue(danger is ScanClassification.WebOrDeepLink)
        assertEquals(LinkScanner.RiskLevel.DANGER, (danger as ScanClassification.WebOrDeepLink).localVerdict.level)

        val plain = QrCodeDecoder.classifyPayload("WIFI:T:WPA;S:Guest;P:pass123;;")
        assertTrue(plain is ScanClassification.PlainText)
    }
}
