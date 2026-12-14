package com.teamtokito.tokito.ui.components

import android.graphics.Bitmap
import android.util.Log
import android.view.ViewGroup
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat

private const val TAG = "LiveCameraPreview"
private const val MAX_FRAME_DIMENSION = 640

/**
 * Embedded CameraX live preview composable.
 * Displays live camera stream in a surface and exposes an ephemeral frame snapshot lambda.
 */
@Composable
fun LiveCameraPreview(
    modifier: Modifier = Modifier,
    lensFacing: Int = CameraSelector.LENS_FACING_BACK,
    onFrameProviderReady: (() -> Bitmap?) -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val previewView = remember {
        PreviewView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    val retry = remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val failed = remember { androidx.compose.runtime.mutableStateOf(false) }
    DisposableEffect(lensFacing, lifecycleOwner, retry.intValue) {
        var disposed = false
        var bound: Preview? = null
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        val executor = ContextCompat.getMainExecutor(context)

        cameraProviderFuture.addListener({
            if (disposed) return@addListener
            try {
                val cameraProvider = cameraProviderFuture.get()


                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }

                val cameraSelector = CameraSelector.Builder()
                    .requireLensFacing(lensFacing)
                    .build()

                cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    cameraSelector,
                    preview
                )

                bound = preview
                onFrameProviderReady {
                    try {
                        val rawBitmap = previewView.bitmap ?: return@onFrameProviderReady null
                        val width = rawBitmap.width
                        val height = rawBitmap.height

                        if (width <= MAX_FRAME_DIMENSION && height <= MAX_FRAME_DIMENSION) {
                            rawBitmap
                        } else {
                            val scale = MAX_FRAME_DIMENSION.toFloat() / maxOf(width, height)
                            val scaledW = (width * scale).toInt().coerceAtLeast(1)
                            val scaledH = (height * scale).toInt().coerceAtLeast(1)
                            val scaled = Bitmap.createScaledBitmap(rawBitmap, scaledW, scaledH, true)
                            if (scaled != rawBitmap) {
                                rawBitmap.recycle()
                            }
                            scaled
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Error capturing preview frame", e)
                        null
                    }
                }
            } catch (e: Exception) {
                failed.value = true
                Log.e(TAG, "Failed to bind camera use cases", e)
            }
        }, executor)

        onDispose {
            disposed = true
            onFrameProviderReady { null }
            try {
                if (cameraProviderFuture.isDone) {
                    bound?.let { cameraProviderFuture.get().unbind(it) }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error unbinding camera on dispose", e)
            }
        }
    }

    if (failed.value) {
        androidx.compose.foundation.layout.Box(modifier, contentAlignment = androidx.compose.ui.Alignment.Center) {
            androidx.compose.material3.Button(onClick = { failed.value = false; retry.intValue++ }) {
                androidx.compose.material3.Text("Camera unavailable. Retry")
            }
        }
        return
    }
    AndroidView(
        factory = { previewView },
        modifier = modifier
    )
}
