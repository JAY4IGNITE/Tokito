package com.teamtokito.tokito.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Speaks with the bundled neural voices, entirely on the phone. One voice is kept loaded at a time;
 * audio is played as it is generated, so the first words come out before the sentence is finished.
 */
class NeuralTts(context: Context) {
    private val app = context.applicationContext
    private var loaded: Pair<NeuralVoice, OfflineTts>? = null
    private val lock = Any()
    @Volatile private var stopRequested = false
    @Volatile private var track: AudioTrack? = null

    /** True when the voice files shipped in this build (a build made with -PskipVoices has none). */
    fun available(voice: NeuralVoice): Boolean =
        runCatching { app.assets.list("voices/${voice.dir}")?.contains("model.onnx") == true }.getOrDefault(false)

    private fun espeakData(): File {
        val dir = File(app.filesDir, "voices/espeak-ng-data")
        val marker = File(dir, ".copied")
        if (!marker.exists()) {
            dir.deleteRecursively()
            copyAssets("voices/espeak-ng-data", dir)
            marker.writeText("1")
        }
        return dir
    }

    private fun copyAssets(path: String, to: File) {
        val children = app.assets.list(path).orEmpty()
        if (children.isEmpty()) {
            to.parentFile?.mkdirs()
            app.assets.open(path).use { i -> to.outputStream().use { o -> i.copyTo(o, 1 shl 16) } }
        } else {
            to.mkdirs()
            for (c in children) copyAssets("$path/$c", File(to, c))
        }
    }

    private fun engineFor(voice: NeuralVoice): OfflineTts = synchronized(lock) {
        loaded?.takeIf { it.first == voice }?.let { return it.second }
        loaded?.second?.release()
        loaded = null
        val config = OfflineTtsConfig(
            model = OfflineTtsModelConfig(
                vits = OfflineTtsVitsModelConfig(
                    model = "voices/${voice.dir}/model.onnx",
                    tokens = "voices/${voice.dir}/tokens.txt",
                    dataDir = espeakData().absolutePath
                ),
                numThreads = 2,
                debug = false,
                provider = "cpu"
            ),
            maxNumSentences = 1
        )
        OfflineTts(app.assets, config).also { loaded = voice to it }
    }

    /** Reads [text] aloud and returns when it has finished playing or [stop] was called. */
    suspend fun speak(text: String, voice: NeuralVoice, speed: Float = 1.0f) = withContext(Dispatchers.Default) {
        stopRequested = false
        // Held for the whole generation: release() or a voice switch must never free the native engine mid-callback.
        synchronized(lock) { speakLocked(text, voice, speed) }
    }

    private fun speakLocked(text: String, voice: NeuralVoice, speed: Float) {
        val tts = engineFor(voice)
        val rate = tts.sampleRate()
        val minBuf = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT)
        val t = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(maxOf(minBuf, rate * 4))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        track = t
        var frames = 0L
        try {
            t.play()
            // A named class, not a lambda: the engine's JNI code looks up invoke([F)Ljava/lang/Integer; by name,
            // which a desugared lambda does not have.
            val sink = object : Function1<FloatArray, Int> {
                override fun invoke(samples: FloatArray): Int {
                    if (stopRequested) return 0
                    t.write(samples, 0, samples.size, AudioTrack.WRITE_BLOCKING)
                    frames += samples.size
                    return 1
                }
            }
            tts.generateWithCallback(text, 0, speed, sink)
            // Let what was queued finish playing.
            while (!stopRequested && t.playbackHeadPosition < frames) Thread.sleep(25)
        } catch (e: Throwable) {
            Log.w("NeuralTts", "speech failed", e)
        } finally {
            runCatching { t.stop() }
            t.release()
            if (track === t) track = null
        }
    }

    fun stop() {
        stopRequested = true
        runCatching { track?.pause(); track?.flush() }
    }

    /** Frees the loaded voice (about 100 MB of memory). */
    fun release() {
        stop()
        // Off the caller's thread: it may be the UI thread, and this waits for any speech still generating.
        Thread { synchronized(lock) { loaded?.second?.release(); loaded = null } }.start()
    }
}
