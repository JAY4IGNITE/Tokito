package com.teamtokito.tokito.voice

import android.content.Context
import com.teamtokito.tokito.services.TtsEngine
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** Reads an alert aloud with the bundled neural voice for its language; the phone's own voice if those files are missing. */
class AlertSpeaker(private val context: Context) {
    private val neural = NeuralTts(context)
    @Volatile private var system: TtsEngine? = null

    suspend fun speak(text: String) {
        val voice = VoiceCatalog.find(VoiceCatalog.langOfText(text), VoiceCatalog.gender(context))
        if (neural.available(voice)) { neural.speak(VoiceCatalog.speakable(text), voice); return }
        suspendCancellableCoroutine<Unit> { cont ->
            val t = TtsEngine(context.applicationContext).also { system = it }
            t.speak(text, onDone = { if (cont.isActive) cont.resume(Unit) })
            cont.invokeOnCancellation { t.stop() }
        }
    }

    fun stop() { neural.stop(); system?.stop() }
    fun release() { neural.release(); system?.shutdown(); system = null }
}
