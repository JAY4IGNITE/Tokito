package com.teamtokito.tokito.vision

import android.graphics.Bitmap
import android.util.Log
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

object VisualContextExtractor {
    private const val TAG = "VisualContextExtractor"

    /**
     * Extracts all readable text from a camera snapshot using on-device MLKit Text Recognition.
     */
    suspend fun extractVisualText(bitmap: Bitmap): String = suspendCancellableCoroutine { cont ->
        try {
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            val image = InputImage.fromBitmap(bitmap, 0)
            recognizer.process(image)
                .addOnSuccessListener { visionText ->
                    cont.resume(visionText.text.trim())
                }
                .addOnFailureListener { error ->
                    Log.w(TAG, "MLKit TextRecognition failed", error)
                    cont.resume("")
                }
                .addOnCompleteListener {
                    recognizer.close()
                }
        } catch (e: Exception) {
            Log.e(TAG, "Error during OCR processing", e)
            cont.resume("")
        }
    }

    /**
     * Extracts object/scene labels from a camera snapshot using on-device ML Kit Image Labeling.
     */
    suspend fun extractVisualLabels(bitmap: Bitmap): List<String> = suspendCancellableCoroutine { cont ->
        try {
            val options = ImageLabelerOptions.Builder()
                .setConfidenceThreshold(0.55f)
                .build()
            val labeler = ImageLabeling.getClient(options)
            val image = InputImage.fromBitmap(bitmap, 0)
            labeler.process(image)
                .addOnSuccessListener { labels ->
                    val top = labels
                        .sortedByDescending { it.confidence }
                        .take(5)
                        .map { it.text.trim() }
                        .filter { it.isNotEmpty() }
                    cont.resume(top)
                }
                .addOnFailureListener { error ->
                    Log.w(TAG, "MLKit ImageLabeling failed", error)
                    cont.resume(emptyList())
                }
                .addOnCompleteListener {
                    labeler.close()
                }
        } catch (e: Exception) {
            Log.e(TAG, "Error during image labeling", e)
            cont.resume(emptyList())
        }
    }

    /**
     * Synthesizes a crisp, natural spoken response from extracted visual text and detected labels.
     * Functions both as a zero-download fast path and when no offline LLM is installed.
     */
    fun synthesizeVisualResponse(
        query: String,
        extractedText: String,
        visualLabels: List<String> = emptyList()
    ): String {
        val cleanText = extractedText.trim()
        val labelsText = visualLabels.distinct().joinToString(", ")
        if (cleanText.isEmpty()) {
            if (labelsText.isNotEmpty()) {
                return "I see $labelsText."
            }
            return "I couldn't detect any clear text or identifiable objects in the camera view. Try adjusting your angle, lighting, or moving a little closer."
        }

        val q = query.lowercase().trim()

        // 1. Expiration / validity date intent
        if (q.contains("expire") || q.contains("expiry") || q.contains("valid") || q.contains("use by") || q.contains("best before")) {
            val expiryRegex = Regex("""(?i)(?:exp|expiry|best before|valid(?: until)?|use by|mfg|pkd|date)[:\s]*([0-9]{1,2}[./-][0-9]{1,2}[./-][0-9]{2,4}|[A-Za-z]{3,9}\s+[0-9]{4}|[0-9]{1,2}\s+[A-Za-z]{3,9}\s+[0-9]{2,4})""")
            val match = expiryRegex.find(cleanText)
            if (match != null) {
                val dateFound = match.groupValues[1]
                return "Based on what I see, the expiry date is $dateFound."
            }
            val generalDateRegex = Regex("""\b([0-9]{1,2}[./-][0-9]{1,2}[./-][0-9]{2,4})\b""")
            val generalMatch = generalDateRegex.find(cleanText)
            if (generalMatch != null) {
                return "I found an expiry date marked: ${generalMatch.value}."
            }
            return "I couldn't locate an explicit expiration date on this item. Here is what is visible: ${cleanText.take(120)}."
        }

        // 2. Price / total / amount intent
        if (q.contains("total") || q.contains("price") || q.contains("cost") || q.contains("how much") || q.contains("amount") || q.contains("bill")) {
            val totalRegex = Regex("""(?i)(?:total|amount|grand total|net amount|balance)[:\s]*([₹$€£]?\s*[\d,]+(?:\.\d{2})?)""")
            val match = totalRegex.find(cleanText)
            if (match != null) {
                return "The total amount visible is ${match.groupValues[1].trim()}."
            }
            val priceRegex = Regex("""([₹$€£]\s*[\d,]+(?:\.\d{2})?)""")
            val priceMatch = priceRegex.find(cleanText)
            if (priceMatch != null) {
                return "I found a price of ${priceMatch.value}."
            }
        }

        // 3. Name / person / identity intent
        if (q.contains("who") || q.contains("name") || q.contains("whose")) {
            val nameRegex = Regex("""(?i)(?:name|holder|issued to)[:\s]*([A-Za-z\s]{3,30})""")
            val match = nameRegex.find(cleanText)
            if (match != null) {
                return "The name on this item is ${match.groupValues[1].trim()}."
            }
        }

        // 4. Summarize / read / what does it say
        val lines = cleanText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val textSummary = if (lines.size <= 3) lines.joinToString(", ") else lines.take(4).joinToString(", ")
        return if (labelsText.isNotEmpty()) {
            "I see $labelsText, with text reading: $textSummary."
        } else {
            "I see: $textSummary."
        }
    }
}
