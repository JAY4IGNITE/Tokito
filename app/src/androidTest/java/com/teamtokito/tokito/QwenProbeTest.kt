package com.teamtokito.tokito

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.InputData
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.SessionConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import com.teamtokito.tokito.automation.ChatContextManager
import com.teamtokito.tokito.automation.ChatSettings
import com.teamtokito.tokito.models.ModelCatalog
import com.teamtokito.tokito.services.ChatOutputCleaner
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Runs the real model on the emulator and logs what Ask would show. Skipped when no model file is present. */
@RunWith(AndroidJUnit4::class)
class QwenProbeTest {

    private val questions = listOf(
        "hi",
        "what is the capital of France?",
        "give me one tip to sleep better",
        "explain a UPI collect request scam in two sentences",
        "write a polite message declining a meeting tomorrow",
        "what can you do?",
        "what is 17 times 23?",
    )

    @Test
    fun probe() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val model = ModelCatalog.getModelFile(ctx, ModelCatalog.ID_QWEN).takeIf { it.exists() } ?: File(ctx.filesDir, "probe.litertlm")
        assumeTrue("no probe model", model.exists())
        val t0 = System.currentTimeMillis()
        val engine = Engine(EngineConfig(modelPath = model.absolutePath, backend = Backend.CPU(), maxNumTokens = 3072, cacheDir = ctx.cacheDir.path))
        engine.initialize()
        Log.i("QWENPROBE", "load ms=${System.currentTimeMillis() - t0}")

        fun viaSession(prompt: String, temp: Double, topK: Int): String {
            val s = engine.createSession(SessionConfig(samplerConfig = SamplerConfig(topK, 0.9, temp, 1)))
            return try { s.generateContent(listOf(InputData.Text(prompt))) } finally { s.close() }
        }
        for (q in questions) {
            val built = ChatContextManager.buildPrompt(
                query = q, history = emptyList(), events = emptyList(), memories = emptyList(),
                modelId = ModelCatalog.ID_QWEN, settings = ChatSettings()
            ).prompt
            val raw = built + "<think>\n\n</think>\n\n"

            var t = System.currentTimeMillis()
            val conv = engine.createConversation(
                ConversationConfig(
                    systemInstruction = Contents.of("You are Tokito, a friendly and helpful assistant on the user's phone. Reply in plain, natural language and do not write code unless the user asks for code."),
                    samplerConfig = SamplerConfig(40, 0.9, 0.6, 1),
                    thinkingConfig = ThinkingConfig(false)
                )
            )
            val msg = conv.sendMessage(q)
            val convText = msg.contents.contents.filterIsInstance<Content.Text>().joinToString("") { it.text }
            conv.close()
            Log.i("QWENPROBE", "[$q] CONV(${System.currentTimeMillis() - t}ms)=${convText.take(260).replace("\n", "⏎")}")

            for ((name, temp, k) in listOf(Triple("RAW t0.6", 0.6, 40), Triple("RAW t0.3", 0.3, 20))) {
                t = System.currentTimeMillis()
                val out = viaSession(raw, temp, k)
                Log.i("QWENPROBE", "[$q] $name(${System.currentTimeMillis() - t}ms) RAW=${out.take(200).replace("\n", "⏎")} || CLEAN=${ChatOutputCleaner.clean(out).take(260).replace("\n", "⏎")}")
            }
        }
        engine.close()
    }
}
