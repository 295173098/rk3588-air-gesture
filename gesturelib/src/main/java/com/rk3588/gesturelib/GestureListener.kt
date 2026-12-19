package com.rk3588.gesturelib

/** 手势 Id (与 RknnBridge/分类器一致) */
object GestureId {
    const val NONE = 0
    const val PALM = 1      // ✋ 五指张开 (静态姿势)
    const val FIST = 2      // ✊ 锤子 = 确定 (静态姿势)
    const val VICTORY = 3   // ✌️ 剪刀手 = 返回 (静态姿势)
    const val WAVE = 4      // 👋 挥动手臂 (五指并拢左右往复摆动, 时序检测)
    const val FLAT = 5      // 🖐 五指并拢 (该姿势下检测挥动: 方向滑动/挥手)

    const val ZOOM_IN = 6   // 四指靠拢，拇指外展
    const val ZOOM_OUT = 7  // 拇指和食指指尖捏合

    val names = arrayOf("无", "✋ 五指张开", "✊ 锤子", "✌️ 剪刀手", "👋 挥手", "🖐 五指并拢",
        "张开放大", "捏合缩小")
    val dirNames = arrayOf("", "上", "下", "左", "右")
}

/** 每帧识别结果 (实时回调) */
class FrameResult(
    val gesture: Int,       // GestureId
    val score: Float,       // landmark presence 置信度
    val palmValid: Boolean, // 本帧掌框是否有效
    val palmX: Float, val palmY: Float,   // 掌心 (图像归一化)
    val palmW: Float, val palmH: Float,   // 掌框宽高
    val landmarks: FloatArray,            // 21*3 (x,y 图像归一化 + z)
    val frameMs: Float,     // 单帧推理耗时
    val imageWidth: Int = 0, val imageHeight: Int = 0, // 旋转后的图像尺寸
    val timestampMs: Long = 0L // 接收帧时的 uptimeMillis
)

/** 实时手势识别回调接口 */
interface GestureListener {
    /** 同一手势连续3帧后回调一次，保持时不重复；使用第3帧的数据（后台线程，UI需切主线程）。 */
    fun onFrame(result: FrameResult) {}

    /** 静态手势稳定后单次回调，缩放由宿主处理。
     *  @param dir 静态动作 0，滑动方向 1上 2下 3左 4右 */
    fun onGestureTriggered(gesture: Int, dir: Int, defaultAction: GestureAction) {}
}

/**
 * 动作处理器: 设置后由外部完全接管动作执行 (库不再执行内置动作)。
 * 返回 true 表示已处理。
 */
fun interface ActionHandler {
    fun handle(action: GestureAction, gesture: Int, dir: Int): Boolean
}

