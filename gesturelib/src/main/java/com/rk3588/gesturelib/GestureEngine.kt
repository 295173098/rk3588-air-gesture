package com.rk3588.gesturelib

import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean

/**
 * NPU 手势识别引擎 (单例) —— 库的公开入口。
 *
 * 用法:
 * ```kotlin
 * val engine = GestureEngine
 * engine.init(context)
 * engine.setActionHandler { action, g, dir -> true }   // 可选: 接管动作
 * engine.setOnGestureListener(listener)                // 可选: 实时回调
 * engine.showOverlay(true)                             // 1. 开启悬浮识别框
 * engine.startRecognition()                            // 2. 启动引擎，等待外部帧
 * engine.stopRecognition()                             //    关闭识别
 * engine.setAction(GestureId.WAVE, null)               // 4. 该手势只识别不动作
 * engine.setAction(GestureId.FIST, GestureAction.BACK) // 4. 重映射动作
 *
 * engine.analyzeImage(bitmap) { r -> }                 // 5. 图片 → NPU → 回调
 * engine.startFrameInput()                             // 5. 外部帧流模式
 * engine.pushFrame(bitmap)                             //    送入一帧
 * ```
 *
 * 手势集: ✋ 张掌挥动 = 4 方向滑动 · ✊ 拳头 = 确定 · ✌️ 剪刀手 = 返回 · 👋 挥手 = 只回调
 */
object GestureEngine {
    private const val TAG = "GestureEngine"
    const val PREVIEW_WIDTH = RecognitionPreview.WIDTH
    const val PREVIEW_HEIGHT = RecognitionPreview.HEIGHT

    private var appContext: Context? = null
    private var executor: ActionExecutor? = null

    @Volatile
    var listener: GestureListener? = null
        private set

    @Volatile
    var actionHandler: ActionHandler? = null
        private set

    // 手势→动作映射: 缺省(键不存在)=使用内置默认动作; 值=null=只识别不动作
    private val gestureActions = HashMap<Int, GestureAction?>()

    // 悬浮识别框期望状态 (服务未运行时先记住)
    @Volatile
    internal var overlayWanted = false
    @Volatile
    internal var overlayShowPreview = true

    val isRunning: Boolean get() = FrameInputPipeline.active
    /** Query on the main thread alongside other view state. */
    val isOverlayShown: Boolean get() = overlay?.isShown == true
    private val main by lazy { Handler(Looper.getMainLooper()) }
    private var overlay: RecognitionOverlay? = null // Main thread only.
    private val overlayRefreshPending = AtomicBoolean(false)

    // ------------------------------------------------------------------
    // 生命周期
    // ------------------------------------------------------------------

    /** 初始化 (幂等, 在 startRecognition 前任意时机调用) */
    @Synchronized
    fun init(context: Context) {
        if (appContext == null) {
            appContext = context.applicationContext
            GestureConfig.init(appContext!!)
            executor = ActionExecutor(appContext!!)
        }
    }

    /** 启动 NPU 和状态机，不打开相机。阻塞初始化，应在后台线程调用；成功后可送帧。 */
    fun startRecognition(): Boolean {
        val ctx = appContext ?: throw IllegalStateException("先调用 GestureEngine.init(context)")
        val started = FrameInputPipeline.start(ctx)
        applyOverlay()
        return started
    }

    /** 2. 关闭识别 */
    fun stopRecognition() {
        if (appContext == null) return
        FrameInputPipeline.stop()
        applyOverlay()
    }

    // ------------------------------------------------------------------
    // 1. 悬浮识别框
    // ------------------------------------------------------------------

    /** 开启悬浮识别框 (showPreview=true 时附带实时预览画面+骨架) */
    fun showOverlay(showPreview: Boolean) {
        overlayWanted = true
        overlayShowPreview = showPreview
        applyOverlay()
    }

    /** 关闭悬浮识别框 */
    fun hideOverlay() {
        overlayWanted = false
        applyOverlay()
    }

    // ------------------------------------------------------------------
    // 5. 算法帧输入 (图片 / 外部帧 → NPU → 回调)
    // ------------------------------------------------------------------

    /** 是否处于外部帧模式 */
    val isFrameInputActive: Boolean get() = FrameInputPipeline.active

    /**
     * 单帧分析: 一张图片 → NPU → 回调 (异步, 回调在后台线程)。
     * 不经过时序状态机, 不触发任何动作; NPU 模型按需加载, 无需先 startRecognition()。
     *
     * @param callback result = null 表示推理失败 (模型缺失 / 位图格式不支持)
     */
    fun analyzeImage(bitmap: Bitmap, callback: FrameAnalyzer) {
        val ctx = appContext ?: throw IllegalStateException("先调用 GestureEngine.init(context)")
        FrameInputPipeline.analyzeAsync(ctx, bitmap, callback)
    }

    /**
     * 单帧分析 (阻塞版)。**勿在主线程调用**。
     * @return null = 推理失败
     */
    fun analyzeImage(bitmap: Bitmap): FrameDetection? {
        val ctx = appContext ?: throw IllegalStateException("先调用 GestureEngine.init(context)")
        return FrameInputPipeline.analyzeBlocking(ctx, bitmap)
    }

    /**
     * 兼容入口，等价于 startRecognition()；所有连续识别均由外部送帧。
     *
     * @return true = 已就绪 (NPU 初始化成功)
     */
    fun startFrameInput(): Boolean = startRecognition()

    /** 退出外部帧模式 */
    fun stopFrameInput() = stopRecognition()

    /**
     * 送入一帧 Bitmap (异步推理; 上一帧未处理完时自动丢帧)。
     * 连续帧模式复用完整时序状态机: [GestureListener.onFrame] / [GestureListener.onGestureTriggered]
     * 照常回调, 手势→动作映射同样生效。
     *
     * 接收成功时已复制像素，方法返回后可复用或 recycle 原 bitmap。
     * rotation 为顺时针 0/90/180/270 度；mirror 在旋转后水平镜像。
     * @return true = 已接收; false = 未启用外部帧模式或本帧被丢弃
     */
    @JvmOverloads
    fun pushFrame(bitmap: Bitmap, rotation: Int = 0, mirror: Boolean = GestureConfig.flipH): Boolean =
        FrameInputPipeline.pushBitmap(bitmap, rotation, mirror)

    /** 紧密排列的原始帧；YUV 要求偶数宽高。忙时返回 false，成功接收时已复制数据。 */
    @JvmOverloads
    fun pushFrame(data: ByteArray, width: Int, height: Int, format: FrameFormat,
                  rotation: Int = 0, mirror: Boolean = GestureConfig.flipH): Boolean =
        FrameInputPipeline.pushBytes(data, width, height, format, rotation, mirror)

    /**
     * 送入一帧原始 YUV420_888 (异步推理; 忙时丢帧)。
     * 从各 buffer 的 position 开始复制，支持 heap/direct buffer，不修改 position。
     * 返回后即可关闭原 Image 或复用缓冲区。
     *
     * @return true = 已接收; false = 未启用外部帧模式或本帧被丢弃
     */
    @JvmOverloads
    fun pushYuvFrame(
        y: ByteBuffer, u: ByteBuffer, v: ByteBuffer,
        width: Int, height: Int,
        yStride: Int, uStride: Int, vStride: Int,
        uPixelStride: Int, vPixelStride: Int,
        rotation: Int = 0, mirror: Boolean = GestureConfig.flipH
    ): Boolean {
        return FrameInputPipeline.pushYuv(
            y, u, v, width, height,
            yStride, uStride, vStride, uPixelStride, vPixelStride, rotation, mirror
        )
    }

    // ------------------------------------------------------------------
    // 3. 实时回调
    // ------------------------------------------------------------------

    fun setOnGestureListener(l: GestureListener?) {
        listener = l
    }

    // ------------------------------------------------------------------
    // 4. 手势→动作映射
    // ------------------------------------------------------------------

    /**
     * 设置手势对应的功能。
     * @param action 映射的动作; 传 null = 只识别不动作; 不设置 = 内置默认功能
     */
    @Synchronized
    fun setAction(gesture: Int, action: GestureAction?) {
        gestureActions[gesture] = action
    }

    /** 恢复全部默认映射 */
    @Synchronized
    fun resetActions() {
        gestureActions.clear()
    }

    /** 便捷: 启用/禁用手势动作 (等价 setAction(g, null / 默认)) */
    fun setGestureEnabled(gesture: Int, enabled: Boolean) {
        if (enabled) {
            synchronized(this) { gestureActions.remove(gesture) }
            GestureConfig.setEnabled(gesture, true)
        } else {
            setAction(gesture, null)
            GestureConfig.setEnabled(gesture, false)
        }
    }

    fun isGestureEnabled(gesture: Int): Boolean = GestureConfig.isEnabled(gesture)

    /** 自定义动作处理器 (设置后库不再执行内置动作, 由外部决定) */
    fun setActionHandler(h: ActionHandler?) {
        actionHandler = h
    }

    // ------------------------------------------------------------------
    // 配置代理 (常用项)
    // ------------------------------------------------------------------

    @Deprecated("摄像头由宿主管理；此配置不影响外部帧识别")
    var useFrontCamera: Boolean
        get() = GestureConfig.useFrontCamera
        set(v) = run { GestureConfig.useFrontCamera = v }
    var flipH: Boolean
        get() = GestureConfig.flipH
        set(v) = run { GestureConfig.flipH = v }
    var actionGapMs: Int
        get() = GestureConfig.actionGapMs
        set(v) = run { GestureConfig.actionGapMs = v }
    var swipeThreshold: Float
        get() = GestureConfig.swipeThreshold
        set(v) = run { GestureConfig.swipeThreshold = v }
    var confirmFrames: Int
        get() = GestureConfig.confirmFrames
        set(v) = run { GestureConfig.confirmFrames = v }
    var bootStart: Boolean
        get() = GestureConfig.bootStart
        set(v) = run { GestureConfig.bootStart = v }

    // ------------------------------------------------------------------
    // 内部: 服务回调
    // ------------------------------------------------------------------

    /** 统一帧结果出口: 更新最新快照 + 分发 onFrame (相机帧与外部帧共用) */
    internal fun notifyFrame(out: FloatArray, width: Int, height: Int, timestamp: Long) {
        RecognitionState.update(out, width, height, timestamp)
        if (overlayRefreshPending.compareAndSet(false, true)) main.post {
            overlayRefreshPending.set(false)
            if (isRunning) {
                overlay?.onFrame()
                RecognitionState.latest?.let {
                    overlay?.setStatus("${GestureId.names.getOrElse(it.gestureId) { "?" }}  %.0fms".format(it.ms))
                }
            }
        }
        val l = listener ?: return
        val lm = FloatArray(63)
        System.arraycopy(out, RknnBridge.OUT_LM, lm, 0, 63)
        l.onFrame(
            FrameResult(
                out[RknnBridge.OUT_GESTURE].toInt(),
                out[RknnBridge.OUT_SCORE],
                out[RknnBridge.OUT_PALM_VALID] > 0.5f,
                out[RknnBridge.OUT_PALM_X],
                out[RknnBridge.OUT_PALM_Y],
                out[RknnBridge.OUT_PALM_W],
                out[RknnBridge.OUT_PALM_H],
                lm,
                out[RknnBridge.OUT_MS], width, height, timestamp
            )
        )
    }

    /** 动作触发点: 回调 -> 映射决策 -> (处理器 | 内置执行) */
    internal fun dispatchAction(action: GestureAction, gesture: Int, dir: Int,
                                isCurrent: () -> Boolean = { isRunning }) {
        if (!isCurrent()) return
        listener?.onGestureTriggered(gesture, dir, action)
        if (!isCurrent()) return

        // 映射决策: 显式映射(含 null)优先, 否则用触发时的默认动作
        val mapped: GestureAction? = synchronized(this) {
            if (gestureActions.containsKey(gesture)) gestureActions[gesture] else action
        }
        if (mapped == null || mapped == GestureAction.NONE) return  // 只识别不动作

        val handler = actionHandler
        if (handler != null) {
            val handled = try {
                handler.handle(mapped, gesture, dir)
            } catch (e: Exception) {
                Log.w(TAG, "actionHandler error", e)
                false
            }
            if (!isCurrent()) return
            if (handled) {
                listener?.onActionExecuted(mapped)
                return
            }
            // 处理器未处理 -> 落回内置执行
        }
        executor?.execute(mapped)
        listener?.onActionExecuted(mapped)
    }

    internal fun requestHudFlash(text: String) {
        main.post { overlay?.setStatus(text) }
    }

    private fun applyOverlay() {
        val ctx = appContext ?: return
        main.post {
            if (overlayWanted && isRunning) {
                val view = overlay ?: RecognitionOverlay(ctx).also { overlay = it }
                view.show(overlayShowPreview)
                if (RecognitionState.latest == null) view.setStatus("引擎已启动，等待图像帧…")
            } else overlay?.hide()
        }
    }
}
