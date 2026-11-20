package com.teamtokito.tokito.cactus

import android.content.Context
import com.teamtokito.tokito.models.ModelCatalog
import java.io.File

/**
 * On-Device Cactus Compute Engine runtime manager for Mirage and Whistle models.
 * Manages native model file resolution and air-gapped lifecycle.
 */
object CactusEngine {
    private const val TAG = "CactusEngine"

    fun isMirageAvailable(context: Context): Boolean =
        ModelCatalog.isInstalled(context, ModelCatalog.ID_MIRAGE_VLM)

    fun isWhistleAvailable(context: Context): Boolean =
        ModelCatalog.isInstalled(context, ModelCatalog.ID_WHISTLE_STT)

    fun isMirageAvailable(modelDir: File): Boolean {
        val file = File(modelDir, "mirage.cact")
        return file.exists() && file.length() > 15_000_000L
    }

    fun isWhistleAvailable(modelDir: File): Boolean {
        val file = File(modelDir, "whistle.cact")
        return file.exists() && file.length() > 10_000_000L
    }

    fun getMirageModelFile(context: Context): File =
        ModelCatalog.getModelFile(context, ModelCatalog.ID_MIRAGE_VLM)

    fun getWhistleModelFile(context: Context): File =
        ModelCatalog.getModelFile(context, ModelCatalog.ID_WHISTLE_STT)
}
