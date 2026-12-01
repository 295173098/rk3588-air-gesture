package com.rk3588.airgesture

import android.Manifest
import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.Image
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import androidx.annotation.RequiresPermission
import java.util.concurrent.atomic.AtomicBoolean

/** Activity-owned frame source. It does not start or stop GestureEngine. */
internal class UiCameraController(
    context: Context,
    private val frontCamera: Boolean,
    private val displayDegrees: () -> Int,
    private val onOpened: (String) -> Unit,
    private val onError: (String) -> Unit,
    private val onFrame: (Image, Int, Boolean) -> Unit
) {
    private val manager = context.applicationContext.getSystemService(CameraManager::class.java)
    private val closed = AtomicBoolean(false)
    private val thread = HandlerThread("demo-camera").apply { start() }
    private val handler = Handler(thread.looper)
    // Camera resources are accessed only on the camera thread.
    private var device: CameraDevice? = null
    private var session: CameraCaptureSession? = null
    private var reader: ImageReader? = null

    @RequiresPermission(Manifest.permission.CAMERA)
    fun open() {
        handler.post {
            if (closed.get()) return@post
            try {
                val wanted = if (frontCamera) CameraCharacteristics.LENS_FACING_FRONT
                    else CameraCharacteristics.LENS_FACING_BACK
                val id = manager.cameraIdList.firstOrNull {
                    manager.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == wanted
                } ?: manager.cameraIdList.firstOrNull()
                    ?: throw IllegalStateException("未找到可用摄像头")
                val info = manager.getCameraCharacteristics(id)
                val front = info.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_FRONT
                val sensor = info.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 0
                val sizes = info.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                    ?.getOutputSizes(ImageFormat.YUV_420_888)
                    ?.filter { it.width % 2 == 0 && it.height % 2 == 0 }
                    .orEmpty()
                val size = sizes.firstOrNull { it.width == 640 && it.height == 480 }
                    ?: sizes.filter { it.width <= 1280 && it.height <= 720 }
                        .maxByOrNull { it.width.toLong() * it.height }
                    ?: sizes.minByOrNull { it.width.toLong() * it.height }
                    ?: throw IllegalStateException("摄像头不支持 YUV_420_888 输出")
                val imageReader = ImageReader.newInstance(size.width, size.height, ImageFormat.YUV_420_888, 2)
                reader = imageReader
                imageReader.setOnImageAvailableListener({ source ->
                    if (closed.get()) return@setOnImageAvailableListener
                    try {
                        source.acquireLatestImage()?.use { image ->
                            if (!closed.get()) onFrame(image,
                                cameraFrameRotation(sensor, displayDegrees(), front), front)
                        }
                    } catch (e: Exception) {
                        fail("相机帧处理失败", e)
                    }
                }, handler)
                manager.openCamera(id, object : CameraDevice.StateCallback() {
                    override fun onOpened(camera: CameraDevice) {
                        if (closed.get()) { camera.close(); return }
                        device = camera
                        try {
                            @Suppress("DEPRECATION")
                            camera.createCaptureSession(listOf(imageReader.surface),
                                object : CameraCaptureSession.StateCallback() {
                                    override fun onConfigured(configured: CameraCaptureSession) {
                                        if (closed.get()) { configured.close(); return }
                                        session = configured
                                        try {
                                            val request = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                                                addTarget(imageReader.surface)
                                                val afModes = info.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES)
                                                if (afModes?.contains(CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO) == true) {
                                                    set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO)
                                                }
                                            }
                                            configured.setRepeatingRequest(request.build(), null, handler)
                                            onOpened("摄像头 $id · ${size.width}×${size.height}")
                                        } catch (e: Exception) { fail("启动相机采集失败", e) }
                                    }

                                    override fun onConfigureFailed(configured: CameraCaptureSession) {
                                        configured.close()
                                        fail("相机采集会话配置失败")
                                    }
                                }, handler)
                        } catch (e: Exception) { fail("创建相机采集会话失败", e) }
                    }

                    override fun onDisconnected(camera: CameraDevice) {
                        camera.close()
                        fail("摄像头已断开")
                    }

                    override fun onError(camera: CameraDevice, error: Int) {
                        camera.close()
                        fail("打开摄像头失败，错误码 $error")
                    }
                }, handler)
            } catch (e: SecurityException) {
                fail("相机权限不可用，请重新启动应用并在启动页完成授权", e)
            } catch (e: Exception) { fail("无法打开摄像头", e) }
        }
    }

    /** Mark closed immediately; serialize resource release with frame callbacks. */
    fun close() {
        if (closed.compareAndSet(false, true)) handler.post { release() }
    }

    private fun fail(message: String, error: Exception? = null) {
        if (!closed.compareAndSet(false, true)) return
        Log.e("DemoCamera", message, error)
        release()
        onError(if (error?.message.isNullOrBlank()) message else "$message：${error?.message}")
    }

    private fun release() {
        try { session?.close() } catch (_: Exception) {}
        try { device?.close() } catch (_: Exception) {}
        try { reader?.close() } catch (_: Exception) {}
        session = null
        device = null
        reader = null
        thread.quitSafely()
    }
}

/** Clockwise raw-frame rotation; front preview mirroring is applied separately. */
internal fun cameraFrameRotation(sensorDegrees: Int, displayDegrees: Int, front: Boolean): Int =
    (sensorDegrees + (if (front) displayDegrees else -displayDegrees) + 360) % 360
