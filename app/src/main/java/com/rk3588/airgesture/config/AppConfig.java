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
    public static final int UI_LOG_MAX_LINES = 6;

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
     * 锤子(拳头)最少连续确认帧数，用于抑制误触确定。
     */
    public static final int FIST_CONFIRM_MIN_FRAMES = 6;

    /**
     * 剪刀手最少连续确认帧数，用于过滤握拳过渡姿势；
     * 过渡期误判已由 VICTORY_CURL_RATIO 在分类层根治，无需再用大帧数换稳。
     */
    public static final int VICTORY_CONFIRM_MIN_FRAMES = 6;

    /**
     * 真实姿势切换所需连续帧数：挥动(方向滑动/挥手)只在五指并拢姿势下检测，
     * 分类器零星误判到其它姿势按闪断容忍不打断轨迹；同一新姿势连续达到
     * 本帧数才认定切换，并取消挂起中的方向滑动。
     */
    public static final int POSE_SWITCH_MIN_FRAMES = 3;

    /**
     * 静态姿势连续位置稳定的最短时长，单位毫秒；同时要求达到对应确认帧数。
     * 移动明显、姿势改变或掌框无效都会重新计数（少量分类闪断帧见
     * STATIC_GESTURE_FLICKER_MAX_FRAMES），增大更稳但触发更慢。
     */
    public static final long STATIC_GESTURE_STABLE_MIN_MS = 200L;

    /**
     * 静态确认期间掌心坐标的最大跨度，占画面宽/高比例（分别检查横纵方向）。
     * 0.025允许2.5%的轻微位置变化；超过后重新等待稳定，避免小步累积漂移被当静止。
     * 只控制静态动作，动态指令仍需满足自己的速度和位移条件。
     */
    public static final float STATIC_GESTURE_MAX_DISPLACEMENT_RATIO = 0.025f;

    /**
     * 静态确认期间允许连续多少帧未识别到目标姿势（NPU 置信度闪断）而不重计。
     * 真机挥动时 score 常在门槛附近抖动，一帧闪断就从头数确认帧会明显拖慢触发；
     * 坐标无效或闪断超过该帧数仍立即重计。
     */
    public static final int STATIC_GESTURE_FLICKER_MAX_FRAMES = 2;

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
     * 方向摆手测速和位移的最大回看窗口，单位毫秒；更早的位移不参与判定。
     * 180ms：慢速挥手（≤2Hz）在窗内凑不满位移阈值，只有快速摆手能进入挂起。
     */
    public static final long SWIPE_SAMPLE_WINDOW_MS = 180L;

    /**
     * 方向摆手主轴平均速度下限，单位：画面宽/高比例每秒。
     * 1.3表示每秒移动1.3个画面宽度（横向）或高度（纵向）；慢速与大摆幅挥手
     * （≤2.2Hz）的窗内均速≤1.2，被此门槛过滤，只有快速摆手触发上下左右。
     * 必须同时满足SWIPE_DISPLACEMENT_THRESHOLD，短距离快速抖动不会触发。
     */
    public static final float SWIPE_MIN_SPEED_RATIO_PER_SECOND = 1.3f;

    /**
     * 测速样本覆盖的最短时长，单位毫秒；过短会放大坐标噪声。
     */
    public static final long SWIPE_MIN_SAMPLE_DURATION_MS = 60L;

    /**
     * 最少显著移动区间数；2表示至少3个位置、两段移动，排除单帧坐标跳变。
     * 每段移动必须超过PALM_MOVE_EPSILON；偶发丢帧按实际时间计算速度。
     */
    public static final int SWIPE_MIN_MOVE_INTERVALS = 2;

    /**
     * 主轴净位移/主轴路径长度下限，范围(0,1]；越接近1越要求同向移动。
     */
    public static final float SWIPE_DIRECTION_CONSISTENCY = 0.8f;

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
     * 四指伸直判定：指尖距腕长（含z的三维距离）大于指间关节距腕长乘此比例。
     */
    public static final float FINGER_EXTENDED_RATIO = 1.15f;

    /**
     * 拇指伸出判定：拇指尖距腕（三维）大于掌长乘此比例。
     * 拇指扣在拳面时约0.8倍掌长，外张时≥1.2倍；旧版以到小指根部的距离判定，
     * 会把扣在拳面上的拇指误判为伸出，导致拳头（石头）识别不出。
     */
    public static final float THUMB_EXTENDED_RATIO = 1.05f;

    /**
     * 剪刀手加严：卷曲手指的指尖距腕须小于指间关节距腕乘此比例，
     * 否则张掌→握拳过渡期的半卷曲手指会被误判成剪刀手（误触返回）。
     */
    public static final float VICTORY_CURL_RATIO = 0.95f;

    /**
     * 锤子（拳头）专用卷曲判定：指尖距腕小于指间关节距腕乘此比例即算卷曲，
     * 2D/3D 距离任一达标即可。伸直判定采用"任一达标即伸直"，取反后要求
     * 2D 和 3D 同时卷曲，单根手指的深度抖动就会把四指卷曲数抬上去，
     * 真机表现为锤子要反复晃才识别。此判定只用于锤子，不影响张掌/剪刀手。
     */
    public static final float FIST_CURL_RATIO = 1.0f;

    /**
     * 拇指内收判定：拇指尖距食指/中指根部或近节小于掌长乘此比例时，
     * 视为拇指搭在拳面上。自然握拳时拇指常搭在食指/中指上，其指尖距腕
     * 可超过 1 倍掌长；旧版只看距腕会把这类拳头判成"非锤子"。
     */
    public static final float THUMB_FOLDED_RATIO = 0.6f;

    /**
     * 五指张开/五指并拢区分：相邻指尖（食-中-无-小）平均间距大于掌长乘此比例
     * （2D/3D 距离任一达标）算张开，否则算并拢。四指伸直时张开约0.5倍掌长，
     * 并拢约一指宽（≤0.2倍）；调大更难触发张开，调小更难触发并拢。
     */
    public static final float FINGER_SPREAD_RATIO = 0.30f;

    /** 静态缩放用拇指尖与食指尖的平面距离除以掌长。中间区间不触发缩放。 */
    public static final float ZOOM_OPEN_MIN_RATIO = 1.10f;
    public static final float ZOOM_PINCH_MAX_RATIO = 0.30f;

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

    /** 左右快摆：只保留最近300毫秒内的矩形左上角坐标。 */
    public static final long HORIZONTAL_SWIPE_WINDOW_MS = 300L;

    /** 当前左上角与窗口内最早点的水平距离超过250像素就立即回调。 */
    public static final float HORIZONTAL_SWIPE_DISTANCE_PX = 250f;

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
