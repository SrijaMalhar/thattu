package com.srijamalhar.thattu.platform.camera

import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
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
 * Live back-camera preview that also hands every analysis frame to [onFrame] as a [GrayImage].
 * The camera is bound to this composable's lifecycle, so it closes the moment the screen does.
 */
@Composable
fun CameraFrames(modifier: Modifier = Modifier, maxWidth: Int = 480, onFrame: (GrayImage) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestOnFrame = rememberUpdatedState(onFrame)
    val executor = remember { Executors.newSingleThreadExecutor() }
    val providerFuture = remember { ProcessCameraProvider.getInstance(context) }

    DisposableEffect(Unit) {
        onDispose {
            if (providerFuture.isDone) providerFuture.get().unbindAll()
            executor.shutdown()
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            val view = PreviewView(ctx)
            providerFuture.addListener({
                val provider = providerFuture.get()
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
                provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            }, ContextCompat.getMainExecutor(ctx))
            view
        },
    )
}
