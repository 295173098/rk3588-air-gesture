package com.rk3588.airgesture.util

import android.graphics.Bitmap
import android.graphics.Matrix

/** Camera1 NV21 单帧转 Bitmap，色彩换算与 gesturelib 的 full-range 路径一致。 */
internal object CameraFrameBitmap {
    fun fromNv21(data: ByteArray, width: Int, height: Int, rotation: Int, mirror: Boolean): Bitmap {
        val pixels = IntArray(width * height)
        val uvOffset = width * height
        for (y in 0 until height) {
            for (x in 0 until width) {
                val index = y * width + x
                val uv = uvOffset + (y / 2) * width + (x / 2) * 2
                val luminance = data[index].toInt() and 255
                val v = (data[uv].toInt() and 255) - 128
                val u = (data[uv + 1].toInt() and 255) - 128
                val r = (luminance + 1.402f * v).toInt().coerceIn(0, 255)
                val g = (luminance - 0.344136f * u - 0.714136f * v).toInt().coerceIn(0, 255)
                val b = (luminance + 1.772f * u).toInt().coerceIn(0, 255)
                pixels[index] = (255 shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        val bitmap = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
        if (rotation == 0 && !mirror) return bitmap
        val matrix = Matrix().apply {
            postRotate(rotation.toFloat())
            if (mirror) postScale(-1f, 1f)
        }
        return try {
            Bitmap.createBitmap(bitmap, 0, 0, width, height, matrix, true)
        } finally {
            bitmap.recycle()
        }
    }
}
