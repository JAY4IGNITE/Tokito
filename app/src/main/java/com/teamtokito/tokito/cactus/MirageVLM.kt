package com.teamtokito.tokito.cactus

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.teamtokito.tokito.documents.ExtractedFields
import com.teamtokito.tokito.documents.IdParser

/**
 * Mirage Vision-Language Model interface (~22 MB, 51.3M parameters).
 * Provides single-pass document segmentation, key-value extraction,
 * and visual scam/fraud indicator scanning.
 */
object MirageVLM {
    private const val TAG = "MirageVLM"

    data class VisualFraudReport(
        val isFraudSuspected: Boolean,
        val confidence: Float,
        val indicators: List<String>,
        val extractedUrgency: String = ""
    )

    // No compatible runtime is shipped. Null means no analysis was performed.
    fun extractDocumentFields(context: Context, bitmap: Bitmap, ocrText: String = ""): ExtractedFields? = null
    fun detectVisualFraud(context: Context, bitmap: Bitmap): VisualFraudReport? = null
}
