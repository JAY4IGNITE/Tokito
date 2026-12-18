package com.teamtokito.tokito.models

import android.content.Context
import android.util.Log
import java.io.File

/**
 * Copies the language model that is packed inside the APK to private storage (the inference runtime
 * needs a real file), once. Safe to call on every start: it returns at once when the copy is complete,
 * and a copy interrupted by a kill is discarded and redone, never used half-written.
 */
object BundledModel {

    private const val TAG = "BundledModel"
    private val lock = Any()

    /** True when the model is ready to load. Blocking: call from a background thread. */
    fun ensureInstalled(context: Context): Boolean = synchronized(lock) {
        val id = ModelCatalog.ID_QWEN
        val target = ModelCatalog.getModelFile(context, id)
        val expected = ModelCatalog.getModelById(id)!!.sizeBytes
        if (target.exists() && target.length() == expected) return true

        // Room for the copy plus slack; the APK itself already holds the original.
        if (target.parentFile!!.usableSpace < expected + 64L * 1024 * 1024) {
            Log.w(TAG, "Not enough free space to prepare the language model")
            return false
        }
        val partial = File(target.path + ".partial").apply { delete() }
        return try {
            context.assets.open(ModelCatalog.ASSET_PATH).use { input ->
                partial.outputStream().use { out -> input.copyTo(out, 1 shl 20) }
            }
            if (partial.length() != expected) {
                Log.e(TAG, "Bundled model is ${partial.length()} bytes, expected $expected")
                partial.delete()
                return false
            }
            target.delete()
            if (!partial.renameTo(target)) { partial.delete(); return false }
            ModelCatalog.invalidateCache()
            true
        } catch (e: java.io.FileNotFoundException) {
            Log.w(TAG, "This build has no bundled language model; running in Instant Mode")
            false
        } catch (e: java.io.IOException) {
            Log.e(TAG, "Could not copy the bundled model: ${e.message}")
            partial.delete()
            false
        }
    }
}
