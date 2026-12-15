package com.srijamalhar.thattu.ui.components

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.srijamalhar.thattu.core.vision.GrayImage
import com.srijamalhar.thattu.core.vision.Mask

/** Grey frame as a displayable bitmap. */
fun GrayImage.toImageBitmap(): ImageBitmap {
    val argb = IntArray(width * height) { i ->
        val v = pixels[i].toInt() and 0xFF
        (0xFF shl 24) or (v shl 16) or (v shl 8) or v
    }
    return Bitmap.createBitmap(argb, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()
}

/** Mask as a translucent overlay in [argb] colour; everything else transparent. */
fun Mask.toOverlay(argb: Int): ImageBitmap {
    val px = IntArray(width * height) { if (bits[it]) argb else 0 }
    return Bitmap.createBitmap(px, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()
}
