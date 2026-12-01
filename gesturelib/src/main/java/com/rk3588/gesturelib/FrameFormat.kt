package com.rk3588.gesturelib

/** 紧密排列的原始像素数据；不接受 JPEG，也不猜测 byte[] 的格式。 */
enum class FrameFormat(internal val nativeId: Int) {
    NV21(0), NV12(1), I420(2), RGB888(3), RGBA8888(4)
}

internal object FrameLayout {
    fun validRotation(rotation: Int) = rotation in listOf(0, 90, 180, 270)

    fun requiredBytes(width: Int, height: Int, format: FrameFormat): Int? {
        if (width <= 0 || height <= 0) return null
        val pixels = width.toLong() * height
        // Bound native RGB/rotation allocations as well as the input array.
        if (pixels > Int.MAX_VALUE / 4) return null
        val size = when (format) {
            FrameFormat.NV21, FrameFormat.NV12, FrameFormat.I420 -> {
                if (width % 2 != 0 || height % 2 != 0) return null
                pixels * 3 / 2
            }
            FrameFormat.RGB888 -> pixels * 3
            FrameFormat.RGBA8888 -> pixels * 4
        }
        return size.toInt()
    }

    /** 最后一行可以没有尾部 padding；与 Camera2 的 plane buffer 长度一致。 */
    fun planeBytes(rows: Int, columns: Int, rowStride: Int, pixelStride: Int): Int? {
        if (rows <= 0 || columns <= 0 || rowStride <= 0 || pixelStride <= 0) return null
        val row = (columns - 1L) * pixelStride + 1
        val size = (rows - 1L) * rowStride + row
        return if (row <= rowStride && size <= Int.MAX_VALUE) size.toInt() else null
    }
}
