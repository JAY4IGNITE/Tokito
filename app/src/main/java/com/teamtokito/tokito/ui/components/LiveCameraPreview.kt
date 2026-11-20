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

    DisposableEffect(lensFacing, lifecycleOwner) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        val executor = ContextCompat.getMainExecutor(context)

        cameraProviderFuture.addListener({
            try {
                val cameraProvider = cameraProviderFuture.get()
                cameraProvider.unbindAll()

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
                Log.e(TAG, "Failed to bind camera use cases", e)
            }
        }, executor)

        onDispose {
            try {
                if (cameraProviderFuture.isDone) {
                    cameraProviderFuture.get().unbindAll()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error unbinding camera on dispose", e)
            }
        }
    }

    AndroidView(
        factory = { previewView },
        modifier = modifier
    )
}
