package com.rk3588.airgesture

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.content.ActivityNotFoundException
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.ImageFormat
import android.hardware.Camera
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.Surface
import android.view.SurfaceHolder
import android.view.View
import android.widget.FrameLayout
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.hjq.toast.Toaster
import com.rk3588.airgesture.config.AppConfig
import com.rk3588.airgesture.databinding.ActivityMainBinding
import com.rk3588.airgesture.dialog.CameraSnapshotDialog
import com.rk3588.airgesture.dialog.StandardDialog
import com.rk3588.airgesture.listener.DialogClickListener
import com.rk3588.airgesture.util.CameraFrameBitmap
import com.rk3588.airgesture.util.TimeUtils
import com.rk3588.gesturelib.FrameDetection
import com.rk3588.gesturelib.FrameFormat
import com.rk3588.gesturelib.FrameResult
import com.rk3588.gesturelib.GestureAction
import com.rk3588.gesturelib.GestureConfig
import com.rk3588.gesturelib.GestureEngine
import com.rk3588.gesturelib.GestureId
import com.rk3588.gesturelib.GestureListener
import com.rk3588.gesturelib.RecognitionState
import com.rk3588.gesturelib.RknnBridge
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Demo: 在应用内展示外部帧与识别结果。
 *  2. 开始/关闭识别            engine.startRecognition / stopRecognition
 *  3. 实时手势识别回调          engine.setOnGestureListener
 *  4. 手势→动作映射            engine.setAction / setGestureEnabled / setActionHandler
 *  5. 算法帧输入               engine.analyzeImage (图片 → NPU → 回调)
 *
 * Demo 使用静态手势控制快照、对话框和图片缩放，水平挥动翻页。
 */
@Suppress("DEPRECATION") // Demo deliberately uses android.hardware.Camera / PreviewCallback byte[].
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    private val ui = Handler(Looper.getMainLooper())
    private val engineWorker = Executors.newSingleThreadExecutor()
    private val engineGeneration = AtomicInteger()
    private var engineStopQueued = false // Main thread only; avoid a second stop onDestroy.


    private var imageRequest = 0 // 仅主线程更新，丢弃已关闭或已离开页面的结果。
    private var resumeAfterPick = false
    private val pickImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            checkImage(expected = null) {
                val source = ImageDecoder.createSource(contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val side = maxOf(info.size.width, info.size.height)
                    val limit = AppConfig.IMAGE_ANALYSIS_MAX_SIDE_PX
                    if (side > limit) {
                        val scale = limit.toFloat() / side
                        decoder.setTargetSize(
                            (info.size.width * scale).toInt().coerceAtLeast(1),
                            (info.size.height * scale).toInt().coerceAtLeast(1)
                        )
                    }
                }
            }
        }
    }

    private var changingEngine = false
    private val cameraThread = HandlerThread("camera1-preview").apply { start() }
    private val cameraHandler = Handler(cameraThread.looper)
    private val cameraGeneration = AtomicInteger()
    private val snapshotWorker = Executors.newSingleThreadExecutor()
    private val snapshotRequested = AtomicBoolean()
    private var snapshotInProgress = false // Main thread only.
    private var snapshotDialog: CameraSnapshotDialog? = null
    private var camera: Camera? = null // Camera thread only.
    private var cameraRequested = false // Main thread only.
    private var cameraOpening = false
    private var cameraSurfaceReady = false
    private var previewWidth = AppConfig.CAMERA_PREFERRED_WIDTH_PX
    private var previewHeight = AppConfig.CAMERA_PREFERRED_HEIGHT_PX
    private var sensorOrientation = 0
    private var frontCamera = false
    private var cameraStreaming = false
    private var cameraDescription = ""
    private var cameraError: String? = null

    // 运行时相机错误自动重开 (真机反馈"识别过程中自动停止了"): 错误回调/送帧异常/帧中断
    // 不再永久停止识别, 而是延迟重开, 连续失败达到上限才放弃并提示。
    private var cameraRetryAttempts = 0 // Main thread only.
    private val cameraRetryDelayMs = 1200L
    private val cameraRetryMax = 3
    private val cameraStableResetMs = 5000L   // 连续送帧超过该时长才清零重试计数
    private val cameraFrameStallMs = 3000L    // 预览帧中断超过该时长视为相机假死

    @Volatile
    private var lastPreviewFrameAt = 0L        // 相机线程写, UI 线程读
    private var lastStallRecoveryAt = 0L       // Main thread only.
    private var cameraOpenedAt = 0L            // Main thread only.


    @Volatile
    private var displayDegrees = 0

    // ---- 预览 ----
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


    // ---- 3. 实时手势识别回调 ----
    private val listener = object : GestureListener {

        override fun onFrame(result: FrameResult) {
            lastGestureName = GestureId.names.getOrElse(result.gesture) { "?" }
            lastFrameMs = result.frameMs

            if (lastGestureName.equals("无")) {
                return
            }
            Log.d("cdlLog", "识别结果回来了->" + lastGestureName + ", lastFrameMs=" + lastFrameMs)
            ui.post {
                if (isFinishing || isDestroyed || !GestureEngine.isRunning) return@post
                if (result.gesture == GestureId.VICTORY) {
                    Log.d("cdlLog", "识别结果回来了->剪刀手")
                    toggleCameraSnapshot()
                    showTips("超级无敌剪刀手")
                } else if (result.gesture == GestureId.FIST) {
                    Log.d("cdlLog", "识别结果回来了->拳头")
                    showDeleteMaterialDialog()
                    showTips("一拳超人")
                } else if (result.gesture == GestureId.PALM) {
                    Log.d("cdlLog", "识别结果回来了->手掌")
                    dismissMaterialDialog()
                    showTips("如来神掌")
                } // 缩放只消费 onGestureTriggered 的稳定事件，避免和 onFrame 重复执行。
            }
        }

        override fun onGestureTriggered(gesture: Int, dir: Int, defaultAction: GestureAction) {
            Log.d("cdlLog", "手势识别回来了->" + defaultAction.displayName)
            ui.post {
                if (isFinishing || isDestroyed || !GestureEngine.isRunning) return@post
                appendLog("触发 ${defaultAction.displayName} 时间=${TimeUtils.getCurrentTime()}")
                if (defaultAction == GestureAction.ZOOM_IN || defaultAction == GestureAction.ZOOM_OUT) {
                    val adapter = binding.viewPager.adapter as? RawImagePagerAdapter ?: return@post
                    val percent = adapter.zoom(defaultAction == GestureAction.ZOOM_IN) ?: return@post
                    showTips("${defaultAction.displayName} $percent%")
                } else if (defaultAction == GestureAction.SWIPE_LEFT) {
                    showAdjacentImage(1)  // 左摆：下一张
                    showTips("下一张")
                } else if (defaultAction == GestureAction.SWIPE_RIGHT) {
                    showAdjacentImage(-1)  // 右摆：上一张
                    showTips("上一张")
                } else if (defaultAction == GestureAction.SWIPE_UP) {
                    showTips("向上")
                } else if (defaultAction == GestureAction.SWIPE_DOWN) {
                    showTips("向下")
                }
            }
        }
    }

    fun showTips(desc: String) {
        binding.tvAction.text = desc
        handler.removeCallbacks(runnableDis)
        handler.postDelayed(runnableDis, 2000L)
    }

    private val handler: Handler = Handler();

    private val runnableDis = Runnable() {
        binding.tvAction.text = ""
    }

    /** 与触摸翻页方向一致：左摆下一张、右摆上一张；到首尾后停留在当前页。 */
    private fun showAdjacentImage(offset: Int) {
        val pager = binding.viewPager
        val pageCount = pager.adapter?.count ?: return
        if (pageCount == 0) {
            return
        }
        val target = (pager.currentItem + offset).coerceIn(0, pageCount - 1)
        if (target != pager.currentItem) {
            pager.setCurrentItem(target, true)
        }
    }

    private var statusCounter = 0

    private val tick = object : Runnable {
        override fun run() {
            updateDisplayRotation()
            val now = SystemClock.uptimeMillis()
            // 相机稳定送帧一段时间后才清零重试计数: 避免"打开→立刻出错→再打开"无限重试。
            if (cameraStreaming && cameraOpenedAt != 0L && now - cameraOpenedAt >= cameraStableResetMs) {
                cameraRetryAttempts = 0
            }
            // 相机 HAL 偶发假死 (无错误回调但不再送帧): 识别会一直"运行中"却无结果,
            // 超过阈值主动重开一次相机。
            if (GestureEngine.isRunning && cameraStreaming && !cameraOpening &&
                lastPreviewFrameAt != 0L && now - lastPreviewFrameAt > cameraFrameStallMs &&
                now - lastStallRecoveryAt > cameraFrameStallMs
            ) {
                lastStallRecoveryAt = now
                val generation = cameraGeneration.get()
                appendLog("相机预览帧中断，自动重开")
                cameraHandler.post {
                    if (generation != cameraGeneration.get()) return@post
                    reportCameraError(generation, "相机预览帧中断", autoRetry = true)
                }
            }
            val rawPreview = cameraStreaming && !GestureEngine.isRunning
            binding.overlayView.visibility = if (rawPreview) View.INVISIBLE else View.VISIBLE
            if (RecognitionState.latest == null) uiBitmap.eraseColor(android.graphics.Color.BLACK)
            else RknnBridge.copyPreview(uiBitmap)
            binding.overlayView.onFrameTick()
            // 按 AppConfig 指定的预览次数降频刷新状态文字。
            if (++statusCounter % AppConfig.UI_STATUS_REFRESH_EVERY_TICKS == 0) {
                refreshStatus("定时刷新")
            }
            ui.postDelayed(this, AppConfig.UI_PREVIEW_REFRESH_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        initViewPager()
        initClickListener()

        binding.cameraPreview.holder.addCallback(object : SurfaceHolder.Callback {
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
                // Surface may be recreated while the activity remains resumed.
                // Keep the open request so surfaceCreated can restart preview.
                closeCamera(preserveRequest = true)
            }
        })

        binding.previewFrame.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> layoutCameraPreview() }
        GestureEngine.setOnGestureListener(listener)


    }

    private fun initClickListener() {
        binding.btnTuiZi.setOnClickListener { checkSample(R.mipmap.icon_chuizi, GestureId.FIST) }
        binding.btnYe.setOnClickListener { checkSample(R.mipmap.icon_jiandao, GestureId.VICTORY) }
        binding.btnBu.setOnClickListener { checkSample(R.mipmap.icon_bu, GestureId.PALM) }
        binding.btnCloseResult.setOnClickListener { clearImageResult() }
        binding.btnPickImage.setOnClickListener {
            if (changingEngine) return@setOnClickListener
            resumeAfterPick = GestureEngine.isRunning
            try {
                pickImage.launch("image/*")
            } catch (_: ActivityNotFoundException) {
                resumeAfterPick = false
                Toaster.show("设备没有可用的图片选择器")
            }
        }
        binding.btnToggle.setOnClickListener {
            if (!changingEngine) changeRecognition(!GestureEngine.isRunning)
        }
    }

    private fun checkSample(resId: Int, expected: Int) {
        checkImage(expected) {
            BitmapFactory.decodeResource(resources, resId, BitmapFactory.Options().apply {
                inScaled = false
                inPreferredConfig = Bitmap.Config.ARGB_8888
            })
        }
    }

    /** 与引擎启停共用队列。单图只展示实际结果，不模拟摄像头动作。 */
    private fun checkImage(expected: Int?, decode: () -> Bitmap?) {
        val request = ++imageRequest
        binding.imageResult.visibility = View.VISIBLE
        binding.imageThumbnail.setImageDrawable(null)
        binding.imageSummary.text = "正在识别单张图片…"
        setImageButtonsEnabled(false)
        engineWorker.execute {
            var bitmap: Bitmap? = null
            val result = try {
                bitmap = decode()
                bitmap?.let { GestureEngine.analyzeImage(it) }
            } catch (e: Exception) {
                Log.e("GestureDemo", "单图读取或识别失败", e)
                null
            } catch (e: LinkageError) {
                Log.e("GestureDemo", "无法加载 NPU 库", e)
                null
            }
            ui.post {
                if (request != imageRequest || isFinishing || isDestroyed) {
                    bitmap?.recycle()
                    return@post
                }
                setImageButtonsEnabled(true)
                binding.imageThumbnail.setImageBitmap(bitmap)
                binding.imageSummary.text = bitmap?.let { imageReport(result, expected, it) }
                    ?: "图片读取失败，请更换图片"
                Log.d("GestureDemo", binding.imageSummary.text.toString())
            }
        }
    }

    private fun imageReport(result: FrameDetection?, expected: Int?, image: Bitmap): String {
        if (result == null) return "推理失败，请检查 NPU 驱动和模型"
        val actual = when {
            !result.hasHand -> "未检测到手"
            result.gesture == GestureId.NONE -> "检测到手，手势未识别"
            else -> result.gestureName
        }
        val verdict = when {
            expected == null -> "单图结果"
            result.hasHand && result.gesture == expected -> "验证通过"
            else -> "未通过，预期 ${GestureId.names[expected]}"
        }
        val score = (result.score * 100).toInt()
        val ratio = if (result.score > AppConfig.GESTURE_CLASSIFY_SCORE_THRESHOLD) {
            result.thumbIndexRatio(image.width, image.height)?.let {
                String.format(java.util.Locale.ROOT, "\n指距 / 掌长  %.2f", it)
            }
        } else null
        return "$verdict\n识别结果  $actual\n关键点置信度 $score%  ·  ${result.inferenceMs.toInt()} ms" +
            ratio.orEmpty()
    }

    private fun setImageButtonsEnabled(enabled: Boolean) {
        binding.btnYe.isEnabled = enabled
        binding.btnTuiZi.isEnabled = enabled
        binding.btnBu.isEnabled = enabled
        binding.btnPickImage.isEnabled = enabled
    }

    private fun clearImageResult() {
        imageRequest++
        binding.imageThumbnail.setImageDrawable(null)
        binding.imageResult.visibility = View.GONE
        setImageButtonsEnabled(true)
    }

    private fun changeRecognition(start: Boolean) {
        Log.d(
            "cdlLog",
            "点击${if (start) "开始" else "停止"}识别, isRunning=${GestureEngine.isRunning}"
        )
        val generation = engineGeneration.incrementAndGet()
        engineStopQueued = false
        changingEngine = true
        binding.btnToggle.isEnabled = false
        binding.tvStatus.text =
            if (start) "正在启动引擎…" else "正在停止引擎…"
        engineWorker.execute {
            // A queued start must not run after the screen has been left.
            if (generation != engineGeneration.get()) {
                return@execute
            }
            val success = try {
                if (!start) {
                    GestureEngine.stopRecognition()
                    true
                } else GestureEngine.startRecognition()
            } catch (_: Exception) {
                false
            } catch (_: LinkageError) {
                false
            }
            ui.post {
                if (generation == engineGeneration.get()) {
                    changingEngine = false
                    binding.btnToggle.isEnabled = true
                    refreshStatus("启动识别引擎")
                    if (!success) {
                        Toaster.show("引擎启动失败，请检查 NPU 驱动和模型")
                    }
                }
            }
        }
    }

    private fun initViewPager() {
        binding.viewPager.adapter = RawImagePagerAdapter(
            intArrayOf(R.raw.aaa, R.raw.bbb, R.raw.ccc, R.raw.ddd, R.raw.eee, R.raw.fff, R.raw.ggg)
        )
    }


    override fun onResume() {
        super.onResume()
        GestureEngine.init(applicationContext)
        GestureEngine.setOnGestureListener(listener)
        // 本 Demo 通过 onFrame/onGestureTriggered 自行处理手势动作。
        // 若不禁用内置动作, 拳头("确定")会注入 input keyevent 23,
        // 可能点到当前聚焦的"开始/停止识别"按钮, 造成识别无故停止。
        GestureEngine.setActionHandler { _, _, _ -> true }
        engineStopQueued = false
        updateDisplayRotation()
        openCamera()
        // 系统选图会触发 onPause；恢复进入选择器前的识别状态。
        if (resumeAfterPick) {
            resumeAfterPick = false
            changeRecognition(true)
        }
        ui.post(tick)
    }

    override fun onPause() {
        clearImageResult()
        handler.removeCallbacks(runnableDis)
        binding.tvAction.text = ""
        snapshotDialog?.dismiss()
        snapshotDialog = null
        closeCamera()
        GestureEngine.setOnGestureListener(null)
        stopEngineForExit()
        ui.removeCallbacks(tick)
        super.onPause()
    }

    override fun onDestroy() {
        snapshotDialog?.dismiss()
        snapshotDialog = null
        closeCamera()
        cameraHandler.post {
            // Wait until camera callbacks have finished submitting their snapshot work.
            snapshotWorker.shutdown()
            cameraThread.quitSafely()
        }
        GestureEngine.setOnGestureListener(null)
        // Usually queued by onPause; keep a fallback for destruction without it.
        stopEngineForExit()
        // shutdown lets the final stop finish; shutdownNow could cancel NPU cleanup.
        engineWorker.shutdown()
        super.onDestroy()
    }

    /** Serializes cleanup after any in-flight start/stop, without blocking the UI. */
    private fun stopEngineForExit() {
        if (engineStopQueued) return
        engineStopQueued = true
        val generation = engineGeneration.incrementAndGet()
        changingEngine = true
        binding.btnToggle.isEnabled = false
        engineWorker.execute {
            try {
                // Also releases models loaded by single-image analysis while isRunning=false.
                GestureEngine.stopRecognition()
            } catch (e: Exception) {
                Log.e("cdlLog", "离开界面时停止识别失败", e)
            } catch (e: LinkageError) {
                Log.e("cdlLog", "离开界面时释放 NPU 失败", e)
            } finally {
                ui.post {
                    if (generation == engineGeneration.get()) {
                        changingEngine = false
                        binding.btnToggle.isEnabled = true
                        lastGestureName = "无"
                        lastFrameMs = 0f
                        refreshStatus("退出停止殷勤")
                    }
                }
            }
        }
    }

    private fun openCamera() {
        cameraRequested = true
        cameraError = null
        updateDisplayRotation()
        updateCameraStatus()
        if (cameraSurfaceReady) {
            startCameraPreview(binding.cameraPreview.holder)
        }
    }

    // Camera permission is granted in StartActivity, never requested in this screen.
    @SuppressLint("MissingPermission")
    private fun startCameraPreview(holder: SurfaceHolder) {
        if (cameraOpening || cameraStreaming || !cameraRequested) {
            return
        }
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
                val size =
                    sizes.firstOrNull { it.width == AppConfig.CAMERA_PREFERRED_WIDTH_PX && it.height == AppConfig.CAMERA_PREFERRED_HEIGHT_PX }
                        ?: sizes.filter { it.width <= AppConfig.CAMERA_FALLBACK_MAX_WIDTH_PX && it.height <= AppConfig.CAMERA_FALLBACK_MAX_HEIGHT_PX }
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
                        reportCameraError(generation, "摄像头错误，错误码 $error", autoRetry = true)
                    }
                }
                // Native Camera.PreviewCallback: data is the original NV21 byte[] from Android.
                source.setPreviewCallbackWithBuffer { data, callbackCamera ->
                    if (generation != cameraGeneration.get() || camera !== callbackCamera) return@setPreviewCallbackWithBuffer
                    if (data != null) lastPreviewFrameAt = SystemClock.uptimeMillis()
                    try {
                        if (data != null && snapshotRequested.getAndSet(false)) {
                            captureCameraSnapshot(
                                data, width, height,
                                cameraFrameRotation(info.orientation, displayDegrees, front),
                                front != GestureEngine.flipH, generation
                            )
                        }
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
                        reportCameraError(generation, "相机回调送帧失败", e, autoRetry = true)
                    } finally {
                        // pushFrame copies accepted bytes before returning, so Android may reuse this array.
                        if (data != null && generation == cameraGeneration.get() && camera === callbackCamera) {
                            try {
                                callbackCamera.addCallbackBuffer(data)
                            } catch (e: RuntimeException) {
                                reportCameraError(generation, "回收相机帧失败", e, autoRetry = true)
                            }
                        }
                    }
                }
                val bufferSize =
                    width.toLong() * height * ImageFormat.getBitsPerPixel(ImageFormat.NV21) / 8
                if (bufferSize <= 0 || bufferSize > Int.MAX_VALUE) throw IllegalStateException("相机预览尺寸过大")
                repeat(AppConfig.CAMERA_CALLBACK_BUFFER_COUNT) {
                    source.addCallbackBuffer(
                        ByteArray(
                            bufferSize.toInt()
                        )
                    )
                }
                if (generation != cameraGeneration.get()) {
                    releaseCamera()
                    return@post
                }
                source.startPreview()
                ui.post {
                    if (cameraRequested && generation == cameraGeneration.get()) {
                        cameraOpening = false
                        cameraStreaming = true
                        cameraOpenedAt = SystemClock.uptimeMillis()
                        lastPreviewFrameAt = cameraOpenedAt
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
    // autoRetry=true 用于运行时错误 (错误回调/送帧异常): 延迟自动重开而不是永久停止识别。
    private fun reportCameraError(
        generation: Int,
        message: String,
        error: Exception? = null,
        autoRetry: Boolean = false,
    ) {
        if (generation != cameraGeneration.get()) return
        releaseCamera()
        lastPreviewFrameAt = 0L
        Log.e("DemoCamera1", message, error)
        ui.post {
            // 先确认错误仍属于当前相机会话, 再作废它。注意顺序:
            // incrementAndGet() 之后 generation 必然不再相等, 不能把后续处理放在该判断里,
            // 否则自动重开与错误弹窗永远不会执行 (旧版"识别无故停止"的根因)。
            if (generation != cameraGeneration.get()) return@post
            cameraGeneration.incrementAndGet()
            cameraOpening = false
            cameraStreaming = false
            cameraOpenedAt = 0L
            cameraError = message
            if (isFinishing || isDestroyed) return@post
            if (autoRetry && cameraRequested && cameraRetryAttempts < cameraRetryMax) {
                cameraRetryAttempts += 1
                appendLog("$message, 自动重开摄像头 (第 $cameraRetryAttempts 次)")
                updateCameraStatus()
                val nextGeneration = cameraGeneration.incrementAndGet()
                ui.postDelayed({
                    if (isFinishing || isDestroyed) return@postDelayed
                    if (cameraGeneration.get() != nextGeneration) return@postDelayed
                    openCamera()
                }, cameraRetryDelayMs)
                return@post
            }
            cameraRequested = false
            updateCameraStatus()
            appendLog(message)
            showErrorDialog()
        }
    }

    private fun closeCamera(preserveRequest: Boolean = false) {
        cameraGeneration.incrementAndGet()
        snapshotRequested.set(false)
        snapshotInProgress = false
        cameraRequested = preserveRequest && cameraRequested
        cameraOpening = false
        cameraStreaming = false
        cameraError = null
        cameraRetryAttempts = 0
        cameraOpenedAt = 0L
        lastPreviewFrameAt = 0L
        cameraHandler.post { releaseCamera() }
        if (::binding.isInitialized) updateCameraStatus()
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
        val showInfo = when {
            cameraError != null -> cameraError
            !cameraRequested -> "摄像头未开启"
            !cameraStreaming -> "正在打开摄像头…"
            GestureEngine.isRunning -> "$cameraDescription · 正在向引擎送帧"
            else -> "$cameraDescription · 请点击开始识别"
        }
        Log.d("cdlLog", "摄像头状态=$showInfo")
    }

    private fun layoutCameraPreview() {
        val width = binding.previewFrame.width
        val height = binding.previewFrame.height
        if (width <= 0 || height <= 0) return
        val rotation = cameraFrameRotation(sensorOrientation, displayDegrees, frontCamera)
        val sourceWidth = if (rotation == 90 || rotation == 270) previewHeight else previewWidth
        val sourceHeight = if (rotation == 90 || rotation == 270) previewWidth else previewHeight
        val scale = minOf(width.toFloat() / sourceWidth, height.toFloat() / sourceHeight)
        val w = (sourceWidth * scale).toInt().coerceAtLeast(1)
        val h = (sourceHeight * scale).toInt().coerceAtLeast(1)
        if (binding.cameraPreview.layoutParams.width != w || binding.cameraPreview.layoutParams.height != h) {
            binding.cameraPreview.layoutParams = FrameLayout.LayoutParams(w, h, Gravity.CENTER)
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

    private fun appendLog(line: String) {
        Log.d("cdlLog", "触发事件-> $line")
    }

    private fun refreshStatus(desc: String) {
        updateCameraStatus()
        if (changingEngine) return
        val running = GestureEngine.isRunning
        val frame = RecognitionState.latest
        val waiting =
            frame == null || SystemClock.uptimeMillis() - frame.timestampMs > AppConfig.UI_WAITING_FRAME_TIMEOUT_MS
        binding.tvStatus.text = when {
            !running -> "识别已停止"
            waiting -> "引擎已启动，等待图像帧"
            else -> "识别运行中"
        }
        binding.tvStatus.setTextColor(if (running) 0xFF4CAF50.toInt() else 0xFFE53935.toInt())
        binding.btnToggle.text = if (running) "停止识别" else "开始识别"

        if (!running || waiting) {
            appendLog("等待外部图像帧")
        }
    }


    /** 首次手掌截取下一帧；快照弹窗显示时再次触发手掌只关闭弹窗。 */
    private fun toggleCameraSnapshot() {
        if (snapshotDialog?.isShow() == true) {
            snapshotDialog?.dismiss()
            snapshotDialog = null
            return
        }
        if (snapshotInProgress || isFinishing || isDestroyed) {
            return
        }
        snapshotInProgress = true
        snapshotRequested.set(true)
    }

    /** Called by Camera1 before returning its reusable NV21 buffer. */
    private fun captureCameraSnapshot(
        data: ByteArray, width: Int, height: Int,
        rotation: Int, mirror: Boolean, generation: Int
    ) {
        val captured = data.copyOf()
        snapshotWorker.execute {
            val bitmap = try {
                CameraFrameBitmap.fromNv21(captured, width, height, rotation, mirror)
            } catch (e: Exception) {
                Log.e("cdlLog", "摄像头快照转换失败", e)
                null
            }
            ui.post {
                if (generation != cameraGeneration.get() || isFinishing || isDestroyed) {
                    bitmap?.recycle()
                    return@post
                }
                snapshotInProgress = false
                if (bitmap == null) {
                    Toaster.show(getString(R.string.camera_snapshot_failed))
                } else {
                    snapshotDialog = CameraSnapshotDialog(this).also {
                        it.show(bitmap)
                        handler.postDelayed({ it.dismiss() }, 3000L)
                    }
                }
            }
        }
    }

    private var deleteMaterialDialog: StandardDialog? = null
    private var cameraErrorDialog: StandardDialog? = null


    /** 只确认提示，两个按钮均由 StandardDialog 自动关闭弹窗，不删除素材。 */
    private fun showDeleteMaterialDialog() {
        Log.d("cdlLog", "显示对话框==")
        if (deleteMaterialDialog != null && deleteMaterialDialog?.isShow() == true) {
            return
        }
        deleteMaterialDialog = StandardDialog(this)
        deleteMaterialDialog?.show(
            "一拳超人",
            "这一拳将要捅破天，是否继续？\n 继续请出《布》",
            "继续",
            "取消"
        )
    }

    private fun dismissMaterialDialog() {
        Toaster.show("恭喜您，天还在，女娲不用来补天了")
        if (deleteMaterialDialog == null) {
            return
        }
        if (deleteMaterialDialog?.isShow() == true) {
            deleteMaterialDialog?.dismiss()
        }
    }


    private fun showErrorDialog() {
        if (cameraErrorDialog?.isShow() == true) {
            return
        }
        cameraErrorDialog = StandardDialog(this)
        cameraErrorDialog?.setOnDialogClickListener(object : DialogClickListener {
            override fun onClickSubmit() {
                finish()
            }

            override fun onClickCancel() {
                finish()
            }

        })
        cameraErrorDialog?.show("警告", "打开摄像头失败，请检查")
    }


}
