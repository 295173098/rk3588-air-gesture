package com.rk3588.airgesture.config;

/**
 * 本应用时间、确认帧数、识别阈值及输入尺寸上限的统一调参入口。
 * 修改后重新编译并重启应用；App.onCreate 将数值注入 gesturelib 和 JNI。
 * 启动时覆盖以前保存的四项手势数值设置；运行中仍可通过引擎API调节。
 * 模型形状、关键点索引、颜色及数学换算常量不属于可调阈值。
 */
public final class AppConfig {
    private AppConfig() {
    }

    // 界面和 Camera1 输入
    /**
     * 界面预览刷新间隔，单位毫秒；约30次/秒，不代表实际识别帧率。
     */
    public static final long UI_PREVIEW_REFRESH_MS = 33L;

    /**
     * 每多少次预览刷新更新状态文字，默认约495毫秒。
     */
    public static final int UI_STATUS_REFRESH_EVERY_TICKS = 15;

    /**
     * 超过该时间未收到识别帧时显示等待状态，单位毫秒。
     */
    public static final long UI_WAITING_FRAME_TIMEOUT_MS = 1000L;

    /**
     * 界面事件日志最多保留的行数。
     */
    public static final int UI_LOG_MAX_LINES = 30;

    /**
     * 选图解码最长边的像素上限。
     */
    public static final int IMAGE_ANALYSIS_MAX_SIDE_PX = 1280;

    /**
     * 优先使用的相机预览宽度，单位像素。
     */
    public static final int CAMERA_PREFERRED_WIDTH_PX = 640;

    /**
     * 优先使用的相机预览高度，单位像素。
     */
    public static final int CAMERA_PREFERRED_HEIGHT_PX = 480;

    /**
     * 相机备选预览尺寸的宽度上限，单位像素。
     */
    public static final int CAMERA_FALLBACK_MAX_WIDTH_PX = 1280;

    /**
     * 相机备选预览尺寸的高度上限，单位像素。
     */
    public static final int CAMERA_FALLBACK_MAX_HEIGHT_PX = 720;

    /**
     * Camera1 复用回调缓冲数量；增大会占用更多内存。
     */
    public static final int CAMERA_CALLBACK_BUFFER_COUNT = 3;


    // 手势时序：确认、冷却、方向滑动和挥手
    /**
     * 普通静态手势连续确认帧数；增大更稳定，响应也更慢。
     */
    public static final int CONFIRM_FRAMES = 3;

    /**
     * 拳头最少连续确认帧数，用于抑制误触确定。
     */
    public static final int FIST_CONFIRM_MIN_FRAMES = 6;

    /**
     * 剪刀手最少连续确认帧数，用于过滤握拳过渡姿势。
     */
    public static final int VICTORY_CONFIRM_MIN_FRAMES = 9;

    /**
     * 同类普通动作冷却时间，单位毫秒。
     */
    public static final int ACTION_COOLDOWN_MS = 900;

    /**
     * 任意两次动作的最小间隔，单位毫秒；增大可减少连续误触。
     */
    public static final int ACTION_GAP_MS = 1000;

    /**
     * 方向滑动最小位移，占图像宽/高的比例；降低更灵敏。
     */
    public static final float SWIPE_DISPLACEMENT_THRESHOLD = 0.12f;

    /**
     * 方向位移的参考采样窗口，单位毫秒。
     */
    public static final long SWIPE_SAMPLE_WINDOW_MS = 220L;

    /**
     * 挥出后静止确认时间，单位毫秒；增大触发更晚。
     */
    public static final long SWIPE_STOP_CONFIRM_MS = 130L;

    /**
     * 回手位移达到滑动阈值的该比例时，进入回手确认。
     */
    public static final float SWIPE_REVERSAL_RATIO = 0.45f;

    /**
     * 帧间掌心位移超过该归一化比例才视为移动；需高于位置抖动。
     */
    public static final float PALM_MOVE_EPSILON = 0.012f;

    /**
     * 持续无手超过该时间才清理轨迹，单位毫秒。
     */
    public static final long HAND_ABSENT_CLEAR_MS = 200L;

    /**
     * 挥手折返轨迹保留时长，单位毫秒。
     */
    public static final long WAVE_HISTORY_WINDOW_MS = 1000L;

    /**
     * 挥手单段最小摆幅，占图像宽度的比例。
     */
    public static final float WAVE_SWING_MIN_RATIO = 0.05f;

    /**
     * 挥手所需的最少有效折返次数。
     */
    public static final int WAVE_MIN_REVERSALS = 2;

    /**
     * 挥手事件的独立冷却时间，单位毫秒。
     */
    public static final long WAVE_COOLDOWN_MS = 1500L;

    /**
     * 方向滑动挂起的最大等待时长，单位毫秒。
     */
    public static final long SWIPE_PENDING_MAX_MS = 800L;

    /**
     * 滑动触发后忽略回手位移的时长，单位毫秒。
     */
    public static final long SWIPE_REFRACTORY_MS = 300L;

    /**
     * 掌心轨迹间隔超过该时间即失效，单位毫秒。
     */
    public static final long PALM_TRAJECTORY_STALE_MS = 300L;

    // NPU：掌检测、关键点、手部裁剪和几何分类
    /**
     * NPU 掌检测最低置信度，范围0～1；降低增加检出，也可能增加误检。
     */
    public static final float PALM_DETECTION_SCORE_THRESHOLD = 0.5f;

    /**
     * 掌检测框 NMS 重叠抑制阈值，范围0～1。
     */
    public static final float PALM_NMS_IOU_THRESHOLD = 0.35f;

    /**
     * 掌检测 sigmoid 输入绝对值上限，用于数值稳定。
     */
    public static final float PALM_SCORE_CLIP = 100.0f;

    /**
     * 关键点跟踪/单帧 hasHand 阈值，范围0～1；不控制手掌框提前绘制。
     */
    public static final float LANDMARK_PRESENCE_THRESHOLD = 0.6f;

    /**
     * 几何手势分类所需的最低关键点置信度，范围0～1。
     */
    public static final float GESTURE_CLASSIFY_SCORE_THRESHOLD = 0.65f;

    /**
     * 跟踪连续失败达到此帧数后，重新使用掌检测区域定位。
     */
    public static final int TRACKING_MAX_MISSED_FRAMES = 5;

    /**
     * 掌检测框转手部裁剪区域时的放大倍数。
     */
    public static final float PALM_ROI_SCALE = 2.6f;

    /**
     * 首次裁剪区域沿局部Y轴平移的比例；负数向手指方向移动。
     */
    public static final float PALM_ROI_SHIFT_Y = -0.5f;

    /**
     * 关键点跟踪区域的放大倍数。
     */
    public static final float TRACKING_ROI_SCALE = 2.0f;

    /**
     * 关键点跟踪区域沿局部Y轴的平移比例。
     */
    public static final float TRACKING_ROI_SHIFT_Y = -0.1f;

    /**
     * 四指伸直判定：指尖距腕长大于指间关节距腕长乘此比例。
     */
    public static final float FINGER_EXTENDED_RATIO = 1.15f;

    /**
     * 拇指伸出判定：拇指尖到小指根部距离大于掌长乘此比例。
     */
    public static final float THUMB_EXTENDED_RATIO = 0.65f;

    /**
     * 几何分类所需的最小掌长，单位像素。
     */
    public static final float MIN_CLASSIFY_PALM_LENGTH_PX = 1.0f;

    /**
     * NMS 最多保留的掌框候选数；当前使用得分最高的一只手。
     */
    public static final int PALM_NMS_MAX_CANDIDATES = 2;

    /**
     * 推理耗时滑动平均的新样本权重，范围0～1；越大变化越快。
     */
    public static final float INFERENCE_TIME_EMA_ALPHA = 0.1f;

    /**
     * NPU 心跳日志间隔，单位处理帧数。
     */
    public static final int NPU_HEARTBEAT_INTERVAL_FRAMES = 60;

    // 外部帧中断与手掌框绘制
    /**
     * 输入帧中断超过该时间时重置跟踪及状态机，单位毫秒。
     */
    public static final long FRAME_INPUT_RESET_GAP_MS = 300L;

    /**
     * 绘制手掌框的最小有效宽度，占图像宽度的比例。
     */
    public static final float PALM_BOX_MIN_WIDTH_RATIO = 0.01f;

    /**
     * 绘框的关键点置信度下限；0表示先画有效掌框，不等待关键点可靠。
     */
    public static final float PALM_BOX_LANDMARK_SCORE_THRESHOLD = 0.0f;

    // 系统动作注入与命令等待
    /**
     * 注入滑动的较大端点，占屏幕宽/高的比例。
     */
    public static final float INJECT_SWIPE_FROM_RATIO = 0.72f;

    /**
     * 注入滑动的较小端点，占屏幕宽/高的比例。
     */
    public static final float INJECT_SWIPE_TO_RATIO = 0.28f;

    /**
     * 无障碍注入滑动的持续时间，单位毫秒。
     */
    public static final long ACCESSIBILITY_SWIPE_DURATION_MS = 220L;

    /**
     * root input swipe 持续时间，单位毫秒。
     */
    public static final long ROOT_SWIPE_DURATION_MS = 200L;

    /**
     * root 探测命令最长等待时间，单位毫秒。
     */
    public static final long ROOT_PROBE_TIMEOUT_MS = 3000L;

    /**
     * 普通 root 命令最长等待时间，单位毫秒。
     */
    public static final long ROOT_COMMAND_TIMEOUT_MS = 8000L;

    /**
     * 无障碍事件合并/通知间隔，单位毫秒。
     */
    public static final long ACCESSIBILITY_EVENT_TIMEOUT_MS = 100L;
}
