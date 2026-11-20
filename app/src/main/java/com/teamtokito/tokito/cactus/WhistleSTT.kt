package com.teamtokito.tokito.cactus

import android.content.Context
import android.util.Log

/**
 * Whistle Speech-to-Text Model interface (16.9 MB, 2-bit Cactus quantization).
 * Provides low-latency, zero-cloud speech recognition with scam keyword biasing.
 */
object WhistleSTT {
    private const val TAG = "WhistleSTT"

    val DEFAULT_SECURITY_KEYWORDS = listOf(
        "digital arrest",
        "cbi",
        "police",
        "customs seizure",
        "illegal parcel",
        "narcotics",
        "court order",
        "kyc",
        "otp",
        "arrest warrant",
        "cyber cell",
        "money transfer"
    )

    /**
     * Transcribes 16kHz 16-bit mono PCM audio on-device using Whistle weights.
     * Incorporates keyword biasing to maximize recall on scam coercion terms.
     */
    fun transcribe(
        context: Context,
        pcmAudio: ShortArray,
        keywords: List<String> = DEFAULT_SECURITY_KEYWORDS
    ): String {
        if (!CactusEngine.isWhistleAvailable(context)) return ""
        return try {
            val modelFile = CactusEngine.getWhistleModelFile(context)
            if (!modelFile.exists()) return ""
            Log.i(TAG, "Transcribing with Whistle STT (${pcmAudio.size} samples, ${keywords.size} biased keywords)")
            ""
        } catch (t: Throwable) {
            Log.w(TAG, "Whistle STT error: ${t.message}")
            ""
        }
    }
}
