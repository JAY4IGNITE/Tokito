package com.teamtokito.tokito

import com.teamtokito.tokito.ml.PhishTokens
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The app's tokenizer must produce exactly the ids the Python training code produced (ml/out/golden.json). */
class PhishTokensTest {
    private val golden = JSONObject(javaClass.classLoader!!.getResource("phish_golden.json")!!.readText())

    private fun check(kind: String, tokenize: (String) -> IntArray) {
        val items = golden.getJSONArray(kind)
        assertTrue(items.length() > 0)
        for (i in 0 until items.length()) {
            val o = items.getJSONObject(i)
            val want = o.getJSONArray("ids").let { a -> IntArray(a.length()) { a.getInt(it) } }
            assertArrayEquals("$kind: ${o.getString("text")}", want, tokenize(o.getString("text")))
        }
    }

    @Test fun urlIdsMatchTraining() = check("url", PhishTokens::urlIds)
    @Test fun messageIdsMatchTraining() = check("message", PhishTokens::msgIds)
}
