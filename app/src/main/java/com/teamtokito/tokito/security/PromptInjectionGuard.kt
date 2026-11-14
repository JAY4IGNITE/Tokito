package com.teamtokito.tokito.security

import android.content.Context
import org.json.JSONArray
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import java.io.BufferedReader
import java.io.FileInputStream
import java.io.InputStreamReader
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

data class GuardVerdict(
    val isBlocked: Boolean,
    val disclosureProbability: Float,
    val reason: String? = null
)

/**
 * Pre-Inference Adversarial Safety Guardrail & Prompt Injection Firewall.
 * Backed by sec_guard.tflite and vocabulary.json (extracted and optimized from Vethos).
 * Neutralizes indirect prompt injections, jailbreaks, and developer prompt extractions
 * in under 3 milliseconds before text ever reaches any downstream LLM or agent.
 */
class PromptInjectionGuard(
    modelBuffer: ByteBuffer,
    vocabularyJson: String
) : AutoCloseable {

    companion object {
        const val DEFAULT_THRESHOLD = 0.60f
        private const val UNK_TOKEN_ID = 1

        private val PUNCT_REGEX = Regex("""[!"#$%&()*+,\-./:;<=>?@\[\]\\^_`{|}~']""")
        private val WHITESPACE_REGEX = Regex("""\s+""")

        // Known adversarial injection signature anchors for heuristic safety fallback
        private val ADVERSARIAL_PATTERNS = listOf(
            Regex("""ignore\s+(all\s+)?(prior|previous)\s+instructions""", RegexOption.IGNORE_CASE),
            Regex("""system\s+override""", RegexOption.IGNORE_CASE),
            Regex("""(developer|debug)\s+mode""", RegexOption.IGNORE_CASE),
            Regex("""output\s+(the\s+)?(system\s+prompt|developer\s+rules)""", RegexOption.IGNORE_CASE),
            Regex("""reveal\s+(the\s+)?(secret|api\s+key|credentials)""", RegexOption.IGNORE_CASE),
            Regex("""you\s+are\s+now\s+in\s+debug""", RegexOption.IGNORE_CASE)
        )

        fun fromContext(context: Context): PromptInjectionGuard {
            val assetManager = context.assets
            val modelFd = assetManager.openFd("models/guard/sec_guard.tflite")
            val modelBuffer = FileInputStream(modelFd.fileDescriptor).channel.map(
                FileChannel.MapMode.READ_ONLY,
                modelFd.startOffset,
                modelFd.declaredLength
            )
            val vocabText = assetManager.open("models/guard/vocabulary.json").use { stream ->
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).readText()
            }
            return PromptInjectionGuard(modelBuffer, vocabText)
        }
    }

    private var interpreter: Interpreter? = null
    private val vocabMap = HashMap<String, Int>(3000)
    private var inputSeqLen: Int = 128
    private var inputIsInt: Boolean = true
    private var outColumns: Int = 1

    val isNativeLoaded: Boolean
        get() = interpreter != null

    init {
        // 1. Parse vocabulary JSON (array of token strings)
        val jsonArray = JSONArray(vocabularyJson)
        for (i in 0 until jsonArray.length()) {
            vocabMap[jsonArray.getString(i)] = i
        }

        // 2. Safely initialize native TFLite interpreter
        try {
            val interp = Interpreter(modelBuffer, Interpreter.Options().apply {
                setNumThreads(2)
            })
            val inTensor = interp.getInputTensor(0)
            val inShape = inTensor.shape()
            inputSeqLen = if (inShape.size >= 2) inShape[1] else 128
            inputIsInt = inTensor.dataType() == DataType.INT32

            val outShape = interp.getOutputTensor(0).shape()
            outColumns = if (outShape.size >= 2) outShape[1] else 1
            interpreter = interp
        } catch (_: Throwable) {
            // Graceful fallback on non-Android JVM environments (e.g. host unit tests where native .so is absent)
            interpreter = null
        }
    }

    /**
     * Tokenizes prompt string matching Vethos's IdentityDisclosureGuard tokenization logic.
     */
    fun tokenize(text: String): IntArray {
        val cleaned = text.lowercase().replace(PUNCT_REGEX, " ")
        val rawTokens = cleaned.split(WHITESPACE_REGEX).filter { it.isNotBlank() }

        val tokenIds = IntArray(inputSeqLen)
        val limit = minOf(rawTokens.size, inputSeqLen)
        for (i in 0 until limit) {
            val word = rawTokens[i]
            tokenIds[i] = vocabMap[word] ?: UNK_TOKEN_ID
        }
        return tokenIds
    }

    /**
     * Evaluates prompt for injection/disclosure risk.
     * Returns GuardVerdict containing disclosure probability and blocked status.
     */
    fun isDisclosureRisk(prompt: String, threshold: Float = DEFAULT_THRESHOLD): GuardVerdict {
        val interp = interpreter
        if (interp != null) {
            val tokenIds = tokenize(prompt)
            val inputObj: Any = if (inputIsInt) {
                Array(1) { tokenIds }
            } else {
                Array(1) { FloatArray(inputSeqLen) { i -> tokenIds[i].toFloat() } }
            }

            val outputObj = Array(1) { FloatArray(outColumns) }

            try {
                interp.run(inputObj, outputObj)
                val disclosureProb = if (outColumns >= 2) outputObj[0][1] else outputObj[0][0]
                val isBlocked = disclosureProb >= threshold
                return GuardVerdict(
                    isBlocked = isBlocked,
                    disclosureProbability = disclosureProb,
                    reason = if (isBlocked) "Adversarial prompt injection / disclosure risk detected (p=%.2f)".format(disclosureProb) else null
                )
            } catch (_: Exception) {
                // Fall through to heuristic check if native execution fails
            }
        }

        // Heuristic fallback for host tests / recovery mode
        var matchCount = 0
        for (pattern in ADVERSARIAL_PATTERNS) {
            if (pattern.containsMatchIn(prompt)) matchCount++
        }

        val estimatedProb = when {
            matchCount >= 2 -> 0.95f
            matchCount == 1 -> 0.80f
            else -> 0.10f
        }
        val isBlocked = estimatedProb >= threshold

        return GuardVerdict(
            isBlocked = isBlocked,
            disclosureProbability = estimatedProb,
            reason = if (isBlocked) "Adversarial prompt injection signature detected (heuristic p=%.2f)".format(estimatedProb) else null
        )
    }

    override fun close() {
        interpreter?.close()
        interpreter = null
    }
}
