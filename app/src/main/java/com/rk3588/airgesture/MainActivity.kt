package com.rk3588.airgesture

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.hardware.Camera
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.rk3588.gesturelib.FrameDetection
import com.rk3588.gesturelib.FrameFormat
import com.rk3588.gesturelib.FrameResult
import com.rk3588.gesturelib.GestureAction
import com.rk3588.gesturelib.GestureConfig
import com.rk3588.gesturelib.GestureEngine
import com.rk3588.gesturelib.GestureId
import com.rk3588.gesturelib.GestureListener
import com.rk3588.gesturelib.OverlayView
import com.rk3588.gesturelib.RknnBridge
import com.rk3588.gesturelib.RecognitionState
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * Demo: 在应用内展示外部帧与识别结果。
 *  2. 开始/关闭识别            engine.startRecognition / stopRecognition
 *  3. 实时手势识别回调          engine.setOnGestureListener
 *  4. 手势→动作映射            engine.setAction / setGestureEnabled / setActionHandler
 *  5. 算法帧输入               engine.analyzeImage (图片 → NPU → 回调)
 *
 * 手势集: ✋ 张掌挥动 = 方向滑动 · ✊ 拳头 = 确定 · ✌️ 剪刀手 = 返回 · 👋 挥手 = 只回调
 */
@Suppress("DEPRECATION") // Demo deliberately uses android.hardware.Camera / PreviewCallback byte[].
class MainActivity : AppCompatActivity() {

    private val ui = Handler(Looper.getMainLooper())
    private val engineWorker = Executors.newSingleThreadExecutor()

    @Volatile
    private var destroyed = false
    private var changingEngine = false
    private var screenResumed = false
    private val cameraThread = HandlerThread("camera1-preview").apply { start() }
    private val cameraHandler = Handler(cameraThread.looper)
    private val cameraGeneration = AtomicInteger()
    private var camera: Camera? = null // Camera thread only.
    private var cameraRequested = false // Main thread only.
    private var cameraOpening = false
    private var cameraSurfaceReady = false
    private lateinit var cameraPreview: SurfaceView
    private var previewWidth = 640
    private var previewHeight = 480
    private var sensorOrientation = 0
    private var frontCamera = false
    private var cameraStreaming = false
    private var cameraDescription = ""
    private var cameraError: String? = null

    @Volatile
    private var displayDegrees = 0

    // ---- 预览 ----
    private lateinit var previewFrame: FrameLayout
    private lateinit var previewImage: ImageView
    private lateinit var overlay: OverlayView
    private val uiBitmap = Bitmap.createBitmap(
        GestureEngine.PREVIEW_WIDTH,
        GestureEngine.PREVIEW_HEIGHT,
        Bitmap.Config.ARGB_8888
    )

    // ---- 状态 ----
    @Volatile
    private var lastGestureName = "无"

    @Volatile
    private var lastFrameMs = 0f
    private val logLines = ArrayDeque<String>()

    private lateinit var tvStatus: TextView
    private lateinit var tvLive: TextView
    private lateinit var tvLog: TextView
    private lateinit var btnToggle: Button
    private lateinit var btnOpenCamera: Button
    private lateinit var tvCameraStatus: TextView
    private lateinit var ivFrame: ImageView
    private lateinit var tvFrameResult: TextView

    // ---- 5. 算法帧输入: 系统图片选择器 → Bitmap → NPU → 回调 ----
    private val pickImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { analyzePickedImage(it) }
    }

    // ---- 3. 实时手势识别回调 ----
    private val listener = object : GestureListener {
        override fun onFrame(result: FrameResult) {
            lastGestureName = GestureId.names.getOrElse(result.gesture) { "?" }
            lastFrameMs = result.frameMs
        }

        override fun onGestureTriggered(gesture: Int, dir: Int, defaultAction: GestureAction) {
            ui.post {
                val name = GestureId.names.getOrElse(gesture) { "?" } +
                        if (dir > 0) "·" + GestureId.dirNames.getOrElse(dir) { "" } else ""
                val mapped = when {
                    !GestureEngine.isGestureEnabled(gesture) -> "只识别"
                    defaultAction == GestureAction.NONE -> "只回调"
                    else -> defaultAction.name
                }
                appendLog("触发 $name → $mapped")
            }
        }

        override fun onActionExecuted(action: GestureAction) {
            ui.post { appendLog("执行 ✓ $action") }
        }
    }

    private var statusCounter = 0

    private val tick = object : Runnable {
        override fun run() {
            updateDisplayRotation()
            val rawPreview = cameraStreaming && !GestureEngine.isRunning
            previewImage.visibility = if (rawPreview) View.INVISIBLE else View.VISIBLE
            overlay.visibility = if (rawPreview) View.INVISIBLE else View.VISIBLE
            if (RecognitionState.latest == null) uiBitmap.eraseColor(android.graphics.Color.BLACK)
            else RknnBridge.copyPreview(uiBitmap)
            previewImage.invalidate()
            overlay.onFrameTick()
            // 状态文字降频 (每 ~500ms)
            if (++statusCounter % 15 == 0) refreshStatus()
            ui.postDelayed(this, 33)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        previewFrame = findViewById(R.id.preview_frame)
        cameraPreview = findViewById(R.id.camera_preview)
        previewImage = findViewById(R.id.preview_image)
        overlay = findViewById(R.id.overlay_view)
        tvStatus = findViewById(R.id.tv_status)
        tvLive = findViewById(R.id.tv_live)
        tvLog = findViewById(R.id.tv_log)
        btnToggle = findViewById(R.id.btn_toggle)
        btnOpenCamera = findViewById(R.id.btnOpenCamera)
        tvCameraStatus = findViewById(R.id.tv_camera_status)
        ivFrame = findViewById(R.id.iv_frame)
        tvFrameResult = findViewById(R.id.tv_frame_result)

        btnOpenCamera.setOnClickListener {
            if (cameraRequested) closeCamera() else openCamera()
        }

        cameraPreview.holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) {
                cameraSurfaceReady = true
                if (cameraRequested) startCameraPreview(holder)
            }

            override fun surfaceChanged(
                holder: SurfaceHolder,
                format: Int,
                width: Int,
                height: Int
            ) = Unit

            override fun surfaceDestroyed(holder: SurfaceHolder) {
                cameraSurfaceReady = false
                closeCamera()
            }
        })

        // ---- 5. 算法帧输入: 选一张图片 → NPU 推理 → 回调展示 ----
        findViewById<Button>(R.id.btn_pick_image).setOnClickListener {
            pickImage.launch("image/*")
        }

        // 预览: 库内双缓冲 → 快照 → 软件层显示
        previewImage.setImageBitmap(uiBitmap)
        previewImage.setLayerType(View.LAYER_TYPE_SOFTWARE, null)
        previewFrame.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> layoutCameraPreview() }

        // ---- 3. 注册实时回调 ----
        GestureEngine.setOnGestureListener(listener)

        // ---- 2. 开始/关闭识别 ----
        btnToggle.setOnClickListener {
            changingEngine = true
            btnToggle.isEnabled = false
            tvStatus.text = if (GestureEngine.isRunning) "正在停止引擎…" else "正在启动引擎…"
            engineWorker.execute {
                val success = try {
                    if (GestureEngine.isRunning) {
                        GestureEngine.stopRecognition()
                        true
                    } else GestureEngine.startRecognition()
                } catch (_: Exception) {
                    false
                } catch (_: LinkageError) {
                    false
                }
                ui.post {
                    if (!destroyed) {
                        changingEngine = false
                        btnToggle.isEnabled = true
                        refreshStatus()
                        if (!success) Toast.makeText(
                            this,
                            "引擎启动失败，请检查 NPU 驱动和模型",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        }

    }

    override fun onResume() {
        super.onResume()
        GestureEngine.init(applicationContext)
        screenResumed = true
        updateDisplayRotation()
        ui.post(tick)
    }

    override fun onPause() {
        screenResumed = false
        closeCamera()
        ui.removeCallbacks(tick)
        super.onPause()
    }

    override fun onDestroy() {
        destroyed = true
        closeCamera()
        cameraHandler.post { cameraThread.quitSafely() }
        GestureEngine.setOnGestureListener(null)
        engineWorker.shutdown()
        super.onDestroy()
    }

    private fun openCamera() {
        if (!screenResumed || destroyed || cameraRequested) return
        cameraRequested = true
        cameraError = null
        updateDisplayRotation()
        updateCameraStatus()
        if (cameraSurfaceReady) {
            startCameraPreview(cameraPreview.holder)
        }
    }

    // Camera permission is granted in StartActivity, never requested in this screen.
    @SuppressLint("MissingPermission")
    private fun startCameraPreview(holder: SurfaceHolder) {
        if (cameraOpening || cameraStreaming || !cameraRequested || !screenResumed) return
        cameraOpening = true
        val generation = cameraGeneration.incrementAndGet()
        val preferFront = GestureConfig.useFrontCamera
        cameraHandler.post {
            if (generation != cameraGeneration.get()) {
                return@post
            }
            try {
                val count = Camera.getNumberOfCameras()
                if (count == 0) {
                    throw IllegalStateException("未找到可用摄像头")
                }
                val wantedFacing = if (preferFront) Camera.CameraInfo.CAMERA_FACING_FRONT
                else Camera.CameraInfo.CAMERA_FACING_BACK
                val id = (0 until count).firstOrNull { index ->
                    val info = Camera.CameraInfo()
                    Camera.getCameraInfo(index, info)
                    info.facing == wantedFacing
                } ?: 0
                val info = Camera.CameraInfo().also { Camera.getCameraInfo(id, it) }
                val front = info.facing == Camera.CameraInfo.CAMERA_FACING_FRONT
                val source = Camera.open(id) ?: throw IllegalStateException("无法打开摄像头")
                camera = source
                if (generation != cameraGeneration.get() || !holder.surface.isValid) {
                    releaseCamera()
                    return@post
                }
                val parameters = source.parameters
                if (parameters.supportedPreviewFormats?.contains(ImageFormat.NV21) != true) {
                    throw IllegalStateException("摄像头不支持 NV21 预览回调")
                }
                val sizes = parameters.supportedPreviewSizes.orEmpty()
                    .filter { it.width % 2 == 0 && it.height % 2 == 0 }
                val size = sizes.firstOrNull { it.width == 640 && it.height == 480 }
                    ?: sizes.filter { it.width <= 1280 && it.height <= 720 }
                        .maxByOrNull { it.width.toLong() * it.height }
                    ?: sizes.minByOrNull { it.width.toLong() * it.height }
                    ?: throw IllegalStateException("摄像头没有可用的预览尺寸")
                parameters.setPreviewSize(size.width, size.height)
                parameters.previewFormat = ImageFormat.NV21
                if (parameters.supportedFocusModes?.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO) == true) {
                    parameters.focusMode = Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO
                }
                source.parameters = parameters
                // Read back the actual HAL configuration used by the callback.
                val actual = source.parameters
                val width = actual.previewSize.width
                val height = actual.previewSize.height
                if (actual.previewFormat != ImageFormat.NV21 || width % 2 != 0 || height % 2 != 0) {
                    throw IllegalStateException("摄像头未使用有效的 NV21 预览配置")
                }
                source.setDisplayOrientation(
                    cameraDisplayRotation(
                        info.orientation,
                        displayDegrees,
                        front
                    )
                )
                source.setPreviewDisplay(holder)
                source.setErrorCallback { error, failedCamera ->
                    if (generation == cameraGeneration.get() && camera === failedCamera) {
                        reportCameraError(generation, "摄像头错误，错误码 $error")
                    }
                }
                // Native Camera.PreviewCallback: data is the original NV21 byte[] from Android.
                source.setPreviewCallbackWithBuffer { data, callbackCamera ->
                    if (generation != cameraGeneration.get() || camera !== callbackCamera) return@setPreviewCallbackWithBuffer
                    try {
                        if (data != null && GestureEngine.isRunning) {
                            GestureEngine.pushFrame(
                                data, width, height, FrameFormat.NV21,
                                rotation = cameraFrameRotation(
                                    info.orientation,
                                    displayDegrees,
                                    front
                                ),
                                mirror = front != GestureEngine.flipH
                            )
                        }
                    } catch (e: Exception) {
                        reportCameraError(generation, "相机回调送帧失败", e)
                    } finally {
                        // pushFrame copies accepted bytes before returning, so Android may reuse this array.
                        if (data != null && generation == cameraGeneration.get() && camera === callbackCamera) {
                            try {
                                callbackCamera.addCallbackBuffer(data)
                            } catch (e: RuntimeException) {
                                reportCameraError(generation, "回收相机帧失败", e)
                            }
                        }
                    }
                }
                val bufferSize =
                    width.toLong() * height * ImageFormat.getBitsPerPixel(ImageFormat.NV21) / 8
                if (bufferSize <= 0 || bufferSize > Int.MAX_VALUE) throw IllegalStateException("相机预览尺寸过大")
                repeat(3) { source.addCallbackBuffer(ByteArray(bufferSize.toInt())) }
                if (generation != cameraGeneration.get()) {
                    releaseCamera()
                    return@post
                }
                source.startPreview()
                ui.post {
                    if (!destroyed && cameraRequested && generation == cameraGeneration.get()) {
                        cameraOpening = false
                        cameraStreaming = true
                        previewWidth = width
                        previewHeight = height
                        sensorOrientation = info.orientation
                        frontCamera = front
                        cameraDescription = "Camera $id · ${width}×${height} · NV21"
                        layoutCameraPreview()
                        updateCameraStatus()
                        appendLog("$cameraDescription 已开启")
                    }
                }
            } catch (e: SecurityException) {
                reportCameraError(generation, "相机权限不可用，请重新启动应用并在启动页完成授权", e)
            } catch (e: Exception) {
                reportCameraError(generation, "无法打开摄像头", e)
            }
        }
    }

    // Called on the camera thread; stale errors cannot close a newer camera session.
    private fun reportCameraError(generation: Int, message: String, error: Exception? = null) {
        if (generation != cameraGeneration.get()) return
        releaseCamera()
        Log.e("DemoCamera1", message, error)
        ui.post {
            if (!destroyed && generation == cameraGeneration.get()) {
                cameraGeneration.incrementAndGet()
                cameraRequested = false
                cameraOpening = false
                cameraStreaming = false
                cameraError = message
                updateCameraStatus()
                appendLog(message)
                Toast.makeText(this, message, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun closeCamera() {
        cameraGeneration.incrementAndGet()
        cameraRequested = false
        cameraOpening = false
        cameraStreaming = false
        cameraError = null
        cameraHandler.post { releaseCamera() }
        if (::btnOpenCamera.isInitialized) updateCameraStatus()
    }

    // All Camera methods, including release, run on the same HandlerThread.
    private fun releaseCamera() {
        val previous = camera
        camera = null
        try {
            previous?.setPreviewCallbackWithBuffer(null)
        } catch (_: RuntimeException) {
        }
        try {
            previous?.setErrorCallback(null)
        } catch (_: RuntimeException) {
        }
        try {
            previous?.stopPreview()
        } catch (_: RuntimeException) {
        }
        try {
            previous?.release()
        } catch (_: RuntimeException) {
        }
    }

    private fun updateCameraStatus() {
        btnOpenCamera.text = if (cameraRequested) "关闭摄像头" else "打开摄像头"
        tvCameraStatus.text = when {
            cameraError != null -> cameraError
            !cameraRequested -> "摄像头未开启"
            !cameraStreaming -> "正在打开摄像头…"
            GestureEngine.isRunning -> "$cameraDescription · 正在向引擎送帧"
            else -> "$cameraDescription · 请点击开始识别"
        }
    }

    private fun layoutCameraPreview() {
        val width = previewFrame.width
        val height = previewFrame.height
        if (width <= 0 || height <= 0) return
        val rotation = cameraFrameRotation(sensorOrientation, displayDegrees, frontCamera)
        val sourceWidth = if (rotation == 90 || rotation == 270) previewHeight else previewWidth
        val sourceHeight = if (rotation == 90 || rotation == 270) previewWidth else previewHeight
        val scale = minOf(width.toFloat() / sourceWidth, height.toFloat() / sourceHeight)
        val w = (sourceWidth * scale).toInt().coerceAtLeast(1)
        val h = (sourceHeight * scale).toInt().coerceAtLeast(1)
        if (cameraPreview.layoutParams.width != w || cameraPreview.layoutParams.height != h) {
            cameraPreview.layoutParams = FrameLayout.LayoutParams(w, h, Gravity.CENTER)
        }
    }

    private fun updateDisplayRotation() {
        val degrees = when (windowManager.defaultDisplay.rotation) {
            Surface.ROTATION_90 -> 90
            Surface.ROTATION_180 -> 180
            Surface.ROTATION_270 -> 270
            else -> 0
        }
        if (degrees == displayDegrees) return
        displayDegrees = degrees
        if (cameraStreaming) {
            layoutCameraPreview()
            val generation = cameraGeneration.get()
            cameraHandler.post {
                if (generation == cameraGeneration.get()) {
                    try {
                        camera?.setDisplayOrientation(
                            cameraDisplayRotation(
                                sensorOrientation,
                                degrees,
                                frontCamera
                            )
                        )
                    } catch (e: RuntimeException) {
                        reportCameraError(generation, "更新相机方向失败", e)
                    }
                }
            }
        }
    }

    private fun bindSwitch(id: Int, gesture: Int, label: String) {
        val sw = findViewById<Switch>(id)
        sw.text = label
        sw.isChecked = GestureEngine.isGestureEnabled(gesture)
        sw.setOnCheckedChangeListener { _, checked ->
            // 4. 手势→动作映射: 关 = 只识别不动作
            GestureEngine.setGestureEnabled(gesture, checked)
            appendLog("$label ${if (checked) "→ 默认动作" else "→ 只识别不动作"}")
        }
    }

    private fun appendLog(line: String) {
        logLines.addLast(line)
        while (logLines.size > 6) logLines.removeFirst()
        tvLog.text = logLines.joinToString("\n")
    }

    // ---- 5. 算法帧输入 ----

    /** 选图 → 解码 (限制最长边 1280, 避免大图占内存) → 异步 NPU 推理 → 回调展示 */
    private fun analyzePickedImage(uri: Uri) {
        val bitmap = decodeSampled(uri, 1280)
        if (bitmap == null) {
            Toast.makeText(this, "图片解码失败", Toast.LENGTH_SHORT).show()
            return
        }
        ivFrame.setImageBitmap(bitmap)
        if (GestureEngine.isRunning) {
            tvFrameResult.text = if (GestureEngine.pushFrame(bitmap))
                "已送入识别引擎，结果见实时状态" else "引擎忙，本帧未接收"
            return
        }
        tvFrameResult.text = "NPU 推理中…"
        GestureEngine.analyzeImage(bitmap) { r ->
            ui.post {
                if (r == null) {
                    tvFrameResult.text = "推理失败（检查 NPU 驱动 / 模型）"
                } else {
                    showFrameResult(r)
                }
            }
        }
    }

    private fun showFrameResult(r: FrameDetection) {
        tvFrameResult.text = if (!r.hasHand) {
            String.format("未检测到手 · 置信度 %.2f · %.0f ms", r.score, r.inferenceMs)
        } else {
            String.format(
                "手势: %s · 置信度 %.2f · %.0f ms\n掌框 (%.2f, %.2f) %.2fx%.2f · 张开手指 %d",
                r.gestureName, r.score, r.inferenceMs,
                r.palmX, r.palmY, r.palmW, r.palmH, r.openFingers
            )
        }
        appendLog("图片识别: ${r.gestureName} ${String.format("%.0f", r.inferenceMs)}ms")
    }

    private fun decodeSampled(uri: Uri, maxSide: Int): Bitmap? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / sample > maxSide || bounds.outHeight / sample > maxSide) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    } catch (e: Exception) {
        null
    }

    private fun refreshStatus() {
        updateCameraStatus()
        if (changingEngine) return
        val running = GestureEngine.isRunning
        val frame = RecognitionState.latest
        val waiting = frame == null || SystemClock.uptimeMillis() - frame.timestampMs > 1000
        tvStatus.text = when {
            !running -> "识别已停止"
            waiting -> "引擎已启动，等待图像帧"
            else -> "识别运行中"
        }
        tvStatus.setTextColor(if (running) 0xFF4CAF50.toInt() else 0xFFE53935.toInt())
        btnToggle.text = if (running) "停止识别" else "开始识别"

        tvLive.text = if (!running || waiting) "等待外部图像帧" else String.format(
            "手势: %s   %.0f ms   %.1f fps",
            lastGestureName, lastFrameMs, if (lastFrameMs > 0) 1000f / lastFrameMs else 0f
        )
    }
}
