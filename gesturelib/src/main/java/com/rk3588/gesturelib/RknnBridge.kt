package com.rk3588.gesturelib

import android.content.res.AssetManager

/**
 * JNI 桥接：RK3588 NPU 手势推理
 *
 * 输出数组布局 (74 floats):
 *  [0] 单帧总耗时 ms
 *  [1] 手势 id: 0无 1五指张开 2锤子 3剪刀手 5五指并拢 6放大 7缩小 (挥手=4 由状态机检测)
 *  [2] landmark presence 分数
 *  [3] 左右手分数
 *  [4] 本帧 palm 检测是否有效 (1/0)
 *  [5][6] palm 中心 (图像归一化)
 *  [7][8] palm 宽高 (图像归一化)
 *  [9..71] 21 关键点 x,y (图像归一化) + z
 */
object RknnBridge {
    init {
        System.loadLibrary("gesture_npu")
    }

    const val G_NONE = 0
    const val G_PALM = 1
    const val G_FIST = 2
    const val G_VICTORY = 3
    const val G_FLAT = 5
    const val G_ZOOM_IN = GestureId.ZOOM_IN
    const val G_ZOOM_OUT = GestureId.ZOOM_OUT

    // 输出数组偏移 (与 gesture_npu.cpp 中 OUT_* 一致)
    const val OUT_MS = 0
    const val OUT_GESTURE = 1
    const val OUT_SCORE = 2
    const val OUT_HAND = 3
    const val OUT_PALM_VALID = 4
    const val OUT_PALM_X = 5
    const val OUT_PALM_Y = 6
    const val OUT_PALM_W = 7
    const val OUT_PALM_H = 8
    const val OUT_LM = 9
    const val OUT_DIR = 72      // 保留偏移 (恒 0, 滑动方向由状态机计算)
    const val OUT_OPEN = 73     // 张开度: 伸直手指数 (含拇指) 0..5

    /** 滑动方向名 (状态机触发方向滑动时上报 1..4) */
    val dirNames = arrayOf("", "上", "下", "左", "右")

    val gestureNames = GestureId.names.copyOf()

    /** NPU 模型是否已加载 (init 成功且未 deinit) */
    @Volatile
    var ready = false
        private set

    @Synchronized
    fun init(am: AssetManager): Int {
        val configured = nativeConfigure(GestureRuntime.tuning.npu.toNativeArray())
        if (configured != 0) return configured
        val rc = nativeInit(am)
        ready = rc == 0
        return rc
    }

    fun deinit() {
        nativeDeinit()
        ready = false
    }

    fun allocOut(): FloatArray = nativeAllocOut()

    fun process(
        y: java.nio.ByteBuffer, u: java.nio.ByteBuffer, v: java.nio.ByteBuffer,
        width: Int, height: Int,
        yStride: Int, uStride: Int, vStride: Int,
        uPixStride: Int, vPixStride: Int,
        out: FloatArray, rotation: Int = 0, mirror: Boolean = GestureConfig.flipH
    ): Int = nativeProcessFrame(y, u, v, width, height, yStride, uStride, vStride,
        uPixStride, vPixStride, rotation, mirror, out)

    /**
     * 算法帧推理: Bitmap (ARGB_8888) → NPU → out。
     * @param resetTrack true = 独立单图分析，不改写连续帧跟踪和预览
     * @return 0 成功; 负数为错误码 (-40 未初始化 / -42 位图不可读 / -43 非 RGBA_8888)
     */
    fun processBitmap(bitmap: android.graphics.Bitmap, resetTrack: Boolean, out: FloatArray,
                      rotation: Int = 0, mirror: Boolean = GestureConfig.flipH): Int =
        nativeProcessBitmap(bitmap, resetTrack, rotation, mirror, out)

    fun processBytes(data: ByteArray, width: Int, height: Int, format: FrameFormat,
                     rotation: Int, mirror: Boolean, out: FloatArray): Int =
        nativeProcessBytes(data, width, height, format.nativeId, rotation, mirror, out)

    fun resetTracking() = nativeResetTracking()

    fun setFlipH(v: Boolean) { GestureConfig.flipH = v }

    /** 注册预览双缓冲位图：推理线程写后台缓冲后原子切换 */
    fun setPreviewBitmaps(a: android.graphics.Bitmap, b: android.graphics.Bitmap) =
        nativeSetPreviewBitmaps(a, b)

    fun clearPreviewBitmaps() = nativeSetPreviewBitmaps(null, null)

    /** UI 线程调用：把当前帧快照拷入绘制用位图（锁内，无撕裂） */
    fun copyPreview(dst: android.graphics.Bitmap): Boolean = nativeCopyPreview(dst)

    fun fps(): Float = nativeFps()

    private external fun nativeInit(assetManager: AssetManager): Int
    private external fun nativeConfigure(values: FloatArray): Int
    private external fun nativeDeinit()
    private external fun nativeAllocOut(): FloatArray
    private external fun nativeProcessFrame(
        y: java.nio.ByteBuffer, u: java.nio.ByteBuffer, v: java.nio.ByteBuffer,
        width: Int, height: Int,
        yStride: Int, uStride: Int, vStride: Int,
        uPixStride: Int, vPixStride: Int,
        rotation: Int, mirror: Boolean, out: FloatArray
    ): Int
    private external fun nativeProcessBitmap(
        bitmap: android.graphics.Bitmap, resetTrack: Boolean, rotation: Int, mirror: Boolean, out: FloatArray
    ): Int
    private external fun nativeProcessBytes(data: ByteArray, width: Int, height: Int, format: Int,
                                            rotation: Int, mirror: Boolean, out: FloatArray): Int
    private external fun nativeResetTracking()
    private external fun nativeSetPreviewBitmaps(a: android.graphics.Bitmap?, b: android.graphics.Bitmap?)
    private external fun nativeCopyPreview(dst: android.graphics.Bitmap): Boolean
    private external fun nativeFps(): Float
}
