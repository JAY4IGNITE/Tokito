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

    // Unavailable until a supported engine has been initialized.
    fun transcribe(context: Context, pcmAudio: ShortArray, keywords: List<String> = DEFAULT_SECURITY_KEYWORDS): String? = null
}
