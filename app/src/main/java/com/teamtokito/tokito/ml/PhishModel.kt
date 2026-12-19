package com.teamtokito.tokito.ml

import android.content.Context
import org.json.JSONObject
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.channels.FileChannel

/**
 * Hashed n-gram ids, identical to ml/features.py, so the TFLite models need no vocabulary file.
 * The unit test replays ml/out/golden.json to prove the two sides agree.
 */
object PhishTokens {
    const val URL_BUCKETS = 8192
    const val URL_LEN = 200
    const val MSG_BUCKETS = 16384
    const val MSG_LEN = 128

    private val WORD = Regex("[a-z0-9\\u0900-\\u097f\\u0c00-\\u0c7f]+")
    private val SCHEME = Regex("^https?://")

    fun fnv1a(bytes: ByteArray): Long {
        var h = 0x811C9DC5L
        for (b in bytes) h = ((h xor (b.toLong() and 0xFF)) * 0x01000193L) and 0xFFFFFFFFL
        return h
    }

    private fun pad(ids: List<Int>, len: Int) = IntArray(len) { ids.getOrElse(it) { 0 } }

    fun urlIds(url: String): IntArray {
        val s = url.trim().lowercase().replace(SCHEME, "").take(URL_LEN)
        val ids = (0..maxOf(-1, s.length - 3)).map { (fnv1a(s.substring(it, it + 3).toByteArray()) % URL_BUCKETS + 1).toInt() }
        return pad(ids, URL_LEN)
    }

    fun msgIds(text: String): IntArray {
        val words = WORD.findAll(text.lowercase().take(600)).map { it.value }.toList()
        val grams = words + (0 until maxOf(0, words.size - 1)).map { words[it] + " " + words[it + 1] }
        return pad(grams.map { (fnv1a(it.toByteArray()) % MSG_BUCKETS + 1).toInt() }, MSG_LEN)
    }
}

/** The two on-device models: phishing URLs and scam messages. Both run in well under a millisecond. */
class PhishModel private constructor(private val url: Interpreter, private val msg: Interpreter, val metrics: JSONObject) {
    @Synchronized fun urlScore(u: String): Float = run(url, PhishTokens.urlIds(u))
    @Synchronized fun messageScore(t: String): Float = run(msg, PhishTokens.msgIds(t))

    private fun run(i: Interpreter, ids: IntArray): Float {
        val out = Array(1) { FloatArray(1) }
        i.run(arrayOf(ids), out)
        return out[0][0]
    }

    /** Median milliseconds per call over [n] runs, measured here on this phone. */
    fun benchmark(n: Int = 200): Pair<Double, Double> {
        fun median(f: () -> Unit): Double {
            repeat(10) { f() }
            val t = DoubleArray(n) { val s = System.nanoTime(); f(); (System.nanoTime() - s) / 1e6 }
            t.sort(); return t[n / 2]
        }
        val sampleUrl = "http://secure-login.example-bank.verify-account.xyz/signin?id=48213"
        val sampleMsg = "Dear customer your account will be blocked today. Update KYC now at bit.ly/3xKyc9"
        return median { urlScore(sampleUrl) } to median { messageScore(sampleMsg) }
    }

    val urlThreshold: Float get() = metrics.getJSONObject("url").getDouble("threshold").toFloat()
    val messageThreshold: Float get() = metrics.getJSONObject("message").getDouble("threshold").toFloat()

    companion object {
        @Volatile private var instance: PhishModel? = null
        private fun map(context: Context, path: String) = context.assets.openFd(path).use {
            FileInputStream(it.fileDescriptor).channel.map(FileChannel.MapMode.READ_ONLY, it.startOffset, it.declaredLength)
        }

        fun get(context: Context): PhishModel? = instance ?: synchronized(this) {
            instance ?: runCatching {
                val opts = { Interpreter.Options().setNumThreads(1) }
                PhishModel(
                    Interpreter(map(context, "models/phish/url.tflite"), opts()),
                    Interpreter(map(context, "models/phish/msg.tflite"), opts()),
                    JSONObject(context.assets.open("models/phish/metrics.json").bufferedReader().readText())
                )
            }.getOrNull()?.also { instance = it }
        }
    }
}
