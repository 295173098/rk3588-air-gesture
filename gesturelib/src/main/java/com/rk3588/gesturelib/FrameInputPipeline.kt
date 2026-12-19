package com.rk3588.gesturelib

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.os.SystemClock
import android.util.Log
import java.nio.ByteBuffer
import java.util.concurrent.Executors

/** The sole continuous recognition pipeline. The caller owns the camera. */
internal object FrameInputPipeline {
    private const val TAG = "GestureFrameInput"
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "gesture-frame-input").apply { isDaemon = true }
    }
    private val session = FrameSession()
    val active: Boolean get() = session.active
    private val out = FloatArray(74)
    private var sm: GestureStateMachine? = null
    private var horizontalSwipe: HorizontalSwipeDetector? = null
    private var currentLease: FrameSession.Lease? = null
    private var ownedBitmap: Bitmap? = null
    private var bytes = ByteArray(0)
    private val planes = arrayOfNulls<ByteBuffer>(3)
    private var lastGeometry: List<Any>? = null
    private var lastTimestamp = 0L

    /** Blocking initialization; call from a worker thread. Idempotent while running. */
    fun start(ctx: Context): Boolean = session.start initialize@{
        if (!ensureInit(ctx)) return@initialize false
        RecognitionPreview.start()
        RecognitionState.clear()
        GestureEngine.resetFrameConfirmation()
        lastGeometry = null
        lastTimestamp = 0L
        true
    }

    /** Waits for in-flight work, invalidates queued frames and releases the NPU. */
    fun stop() = session.stop {
        sm = null
        horizontalSwipe = null
        currentLease = null
        lastGeometry = null
        RecognitionState.clear()
        GestureEngine.resetFrameConfirmation()
        RecognitionPreview.stop()
        if (RknnBridge.ready) RknnBridge.deinit()
    }

    fun pushBitmap(bitmap: Bitmap, rotation: Int, mirror: Boolean): Boolean {
        if (bitmap.isRecycled || !FrameLayout.validRotation(rotation) ||
            FrameLayout.requiredBytes(bitmap.width, bitmap.height, FrameFormat.RGBA8888) == null) return false
        return submit(bitmap.width, bitmap.height, rotation, mirror,
            capture = {
                val source = if (bitmap.config == Bitmap.Config.HARDWARE)
                    bitmap.copy(Bitmap.Config.ARGB_8888, false) else bitmap
                try {
                    val owned = ownedBitmap?.takeIf { it.width == bitmap.width && it.height == bitmap.height }
                        ?: Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888).also {
                            ownedBitmap?.recycle()
                            ownedBitmap = it
                        }
                    owned.eraseColor(Color.TRANSPARENT)
                    Canvas(owned).drawBitmap(checkNotNull(source), null,
                        Rect(0, 0, owned.width, owned.height), null)
                } finally {
                    if (source !== bitmap) source?.recycle()
                }
            },
            infer = { RknnBridge.processBitmap(ownedBitmap!!, false, out, rotation, mirror) })
    }

    fun pushBytes(data: ByteArray, width: Int, height: Int, format: FrameFormat,
                  rotation: Int, mirror: Boolean): Boolean {
        val size = FrameLayout.requiredBytes(width, height, format) ?: return false
        if (data.size < size || !FrameLayout.validRotation(rotation)) return false
        return submit(width, height, rotation, mirror,
            capture = {
                if (bytes.size != size) bytes = ByteArray(size)
                data.copyInto(bytes, endIndex = size)
            },
            infer = { RknnBridge.processBytes(bytes, width, height, format, rotation, mirror, out) })
    }

    fun pushYuv(y: ByteBuffer, u: ByteBuffer, v: ByteBuffer, width: Int, height: Int,
                yStride: Int, uStride: Int, vStride: Int, uPixelStride: Int, vPixelStride: Int,
                rotation: Int, mirror: Boolean): Boolean {
        if (FrameLayout.requiredBytes(width, height, FrameFormat.I420) == null ||
            !FrameLayout.validRotation(rotation)) return false
        val sizes = intArrayOf(
            FrameLayout.planeBytes(height, width, yStride, 1) ?: return false,
            FrameLayout.planeBytes(height / 2, width / 2, uStride, uPixelStride) ?: return false,
            FrameLayout.planeBytes(height / 2, width / 2, vStride, vPixelStride) ?: return false)
        val sources = arrayOf(y, u, v)
        if (sources.indices.any { sources[it].remaining() < sizes[it] }) return false
        return submit(width, height, rotation, mirror,
            capture = {
                sources.indices.forEach { i ->
                    val dst = planes[i]?.takeIf { it.capacity() >= sizes[i] }
                        ?: ByteBuffer.allocateDirect(sizes[i]).also { planes[i] = it }
                    dst.clear()
                    val src = sources[i].duplicate()
                    src.limit(src.position() + sizes[i])
                    dst.put(src).flip()
                }
            },
            infer = { RknnBridge.process(planes[0]!!, planes[1]!!, planes[2]!!,
                width, height, yStride, uStride, vStride, uPixelStride, vPixelStride,
                out, rotation, mirror) })
    }

    /** Copy before returning so the caller may immediately reuse/recycle its frame. */
    private fun submit(width: Int, height: Int, rotation: Int, mirror: Boolean,
                       capture: () -> Unit, infer: () -> Int): Boolean {
        val lease = session.acquire() ?: return false
        val timestamp = SystemClock.uptimeMillis()
        try {
            capture()
            executor.execute {
                try {
                    session.run(lease) {
                        val geometry = listOf(width, height, rotation, mirror)
                        currentLease = lease
                        val reset = sm == null || geometry != lastGeometry ||
                            timestamp - lastTimestamp > GestureRuntime.tuning.pipeline.resetGapMs
                        if (reset) {
                            GestureEngine.resetFrameConfirmation()
                            RknnBridge.resetTracking()
                            val settings = GestureRuntime.tuning.pipeline
                            horizontalSwipe = HorizontalSwipeDetector(
                                settings.horizontalSwipeWindowMs, settings.horizontalSwipeDistancePx)
                            sm = GestureStateMachine({ action, gesture, dir ->
                                currentLease?.let { token ->
                                    GestureEngine.dispatchAction(action, gesture, dir) { session.isCurrent(token) }
                                }
                            }).apply {
                                detectMotion = false
                                debugTrace = { Log.d("GestureSM", it) }
                            }
                        }
                        lastGeometry = geometry
                        lastTimestamp = timestamp
                        val rc = infer()
                        if (rc != 0) {
                            Log.e(TAG, "frame inference failed rc=$rc")
                            return@run
                        }
                        val rotated = rotation == 90 || rotation == 270
                        val imageWidth = if (rotated) height else width
                        val imageHeight = if (rotated) width else height
                        val gesture = out[RknnBridge.OUT_GESTURE].toInt()
                        val palmValid = out[RknnBridge.OUT_PALM_VALID] > 0.5f
                        val boxWidth = out[RknnBridge.OUT_PALM_W]
                        val boxHeight = out[RknnBridge.OUT_PALM_H]
                        // 张合拇指会改变掌框边缘，不能让缩放样本参与左右翻页。
                        if (gesture == GestureId.ZOOM_IN || gesture == GestureId.ZOOM_OUT) {
                            horizontalSwipe?.reset()
                        } else if (palmValid && boxWidth > 0f && boxHeight > 0f) {
                            val left = (out[RknnBridge.OUT_PALM_X] - boxWidth / 2f) * imageWidth
                            val top = (out[RknnBridge.OUT_PALM_Y] - boxHeight / 2f) * imageHeight
                            val dir = horizontalSwipe?.update(left, top, timestamp) ?: 0
                            if (dir != 0) {
                                val action = if (dir == 3) GestureAction.SWIPE_LEFT else GestureAction.SWIPE_RIGHT
                                Log.d(TAG, "horizontal swipe dir=$dir left=$left top=$top")
                                GestureEngine.dispatchAction(action, gesture, dir) { session.isCurrent(lease) }
                            }
                        }
                        if (!session.isCurrent(lease)) return@run
                        sm?.update(gesture, palmValid, out[RknnBridge.OUT_PALM_X],
                            out[RknnBridge.OUT_PALM_Y], timestamp)
                        if (!session.isCurrent(lease)) return@run
                        GestureEngine.notifyFrame(out, imageWidth, imageHeight, timestamp)
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "frame processing failed", e)
                } finally {
                    session.finish(lease)
                }
            }
            return true
        } catch (e: Exception) {
            session.finish(lease)
            Log.e(TAG, "frame capture failed", e)
            return false
        }
    }

    /** Single-image analysis is separate; it cannot reset an active stream's tracking. */
    fun analyzeBlocking(ctx: Context, bitmap: Bitmap): FrameDetection? = session.exclusive {
        // init 会重新注入参数并重置跟踪。实时会话已持有模型，直接复用。
        if (bitmap.isRecycled || (!active && !ensureInit(ctx))) return@exclusive null
        val source = if (bitmap.config == Bitmap.Config.ARGB_8888) bitmap
            else bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: return@exclusive null
        try {
            val result = FloatArray(74)
            if (RknnBridge.processBitmap(source, true, result, mirror = false) == 0)
                FrameDetection.from(result) else null
        } finally {
            if (source !== bitmap) source.recycle()
        }
    }

    fun analyzeAsync(ctx: Context, bitmap: Bitmap, callback: FrameAnalyzer) {
        // Capture synchronously: callers may release their source after this method returns.
        val copy = try { bitmap.copy(Bitmap.Config.ARGB_8888, false) } catch (_: Exception) { null }
        executor.execute {
            val result = try {
                copy?.let { analyzeBlocking(ctx, it) }
            } catch (e: Exception) {
                Log.e(TAG, "image analysis failed", e)
                null
            } finally {
                copy?.recycle()
            }
            callback.onResult(result)
        }
    }

    private fun ensureInit(ctx: Context): Boolean {
        val rc = RknnBridge.init(ctx.assets)
        if (rc != 0) {
            Log.e(TAG, "NPU initialization failed rc=$rc")
            RknnBridge.deinit()
        }
        return rc == 0
    }
}
