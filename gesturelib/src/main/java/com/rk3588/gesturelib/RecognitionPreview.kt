package com.rk3588.gesturelib

import android.graphics.Bitmap

/** Shared letterboxed preview, independent of the camera and floating window. */
internal object RecognitionPreview {
    const val WIDTH = 640
    const val HEIGHT = 480
    private var buffers: Array<Bitmap>? = null

    fun start() {
        val pair = buffers ?: Array(2) {
            Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        }.also { buffers = it }
        pair.forEach { it.eraseColor(android.graphics.Color.BLACK) }
        RknnBridge.setPreviewBitmaps(pair[0], pair[1])
    }

    fun stop() {
        RknnBridge.clearPreviewBitmaps()
        // Retain two small buffers for the next start, no per-frame allocation.
    }
}
