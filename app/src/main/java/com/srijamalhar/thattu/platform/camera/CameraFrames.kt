package com.srijamalhar.thattu.platform.camera

import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.srijamalhar.thattu.R
import com.srijamalhar.thattu.core.vision.GrayImage
import java.util.concurrent.Executors

/** Luminance plane of a camera frame, sampled down to at most [maxWidth] and turned upright. */
fun ImageProxy.toGray(maxWidth: Int): GrayImage {
    val plane = planes[0]
    val buffer = plane.buffer
    val rowStride = plane.rowStride
    val pixelStride = plane.pixelStride
    val step = maxOf(1, width / maxWidth)
    val w = width / step
    val h = height / step
    val out = GrayImage(w, h)
    for (y in 0 until h) {
        val row = y * step * rowStride
        for (x in 0 until w) out.pixels[y * w + x] = buffer.get(row + x * step * pixelStride)
    }
    return out.rotated(imageInfo.rotationDegrees)
}

/**
 * Live camera preview that also hands every analysis frame to [onFrame] as a [GrayImage].
 * Uses the back camera, or the front one when there is no back camera, and shows an error
 * in place of the preview instead of crashing when no camera can be opened.
 * The camera is bound to this composable's lifecycle, so it closes the moment the screen does.
 */
@Composable
fun CameraFrames(modifier: Modifier = Modifier, maxWidth: Int = 480, onFrame: (GrayImage) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestOnFrame = rememberUpdatedState(onFrame)
    val executor = remember { Executors.newSingleThreadExecutor() }
    val providerFuture = remember { ProcessCameraProvider.getInstance(context) }

    var error by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { if (providerFuture.isDone) providerFuture.get().unbindAll() }
            executor.shutdown()
        }
    }

    Box(modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val view = PreviewView(ctx)
                providerFuture.addListener({
                    try {
                        val provider = providerFuture.get()
                        // Some tablets and Chromebooks have only a front camera.
                        val selector = when {
                            provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) -> CameraSelector.DEFAULT_BACK_CAMERA
                            provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) -> CameraSelector.DEFAULT_FRONT_CAMERA
                            else -> null
                        }
                        if (selector == null) {
                            error = ctx.getString(R.string.camera_none)
                            return@addListener
                        }
                        val preview = Preview.Builder().build()
                        preview.setSurfaceProvider(view.surfaceProvider)
                        val analysis = ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                        analysis.setAnalyzer(executor) { proxy ->
                            try {
                                latestOnFrame.value(proxy.toGray(maxWidth))
                            } finally {
                                proxy.close()
                            }
                        }
                        provider.unbindAll()
                        provider.bindToLifecycle(lifecycleOwner, selector, preview, analysis)
                    } catch (e: Exception) {
                        error = ctx.getString(R.string.camera_unavailable, e.message ?: e.javaClass.simpleName)
                    }
                }, ContextCompat.getMainExecutor(ctx))
                view
            },
        )
        error?.let { Text(it, Modifier.align(Alignment.Center).padding(16.dp)) }
    }
}
