package com.rk3588.gesturelib

/** 各层共享的不可变配置；库不依赖接入方的 app 模块。 */
data class GestureTuning(
    val stateMachine: SmParams = SmParams(),
    val npu: NpuParams = NpuParams(),
    val pipeline: PipelineParams = PipelineParams(),
    val actions: ActionParams = ActionParams()
)

/** 独立AAR兼容默认值；本应用由 AppConfig 覆盖。 */
data class NpuParams(
    /** NPU 掌检测最低置信度，范围0～1；降低增加检出，也可能增加误检。 */
    val palmScoreThreshold: Float = 0.5f,
    /** 掌检测框 NMS 重叠抑制阈值，范围0～1。 */
    val palmNmsThreshold: Float = 0.35f,
    /** 掌检测 sigmoid 输入绝对值上限，用于数值稳定。 */
    val palmScoreClip: Float = 100f,
    /** 关键点跟踪/单帧 hasHand 阈值，范围0～1；不控制手掌框提前绘制。 */
    val landmarkPresenceThreshold: Float = 0.6f,
    /** 几何手势分类所需的最低关键点置信度，范围0～1。 */
    val gestureScoreThreshold: Float = 0.65f,
    /** 跟踪连续失败达到此帧数后，重新使用掌检测区域定位。 */
    val trackingMaxMissFrames: Int = 5,
    /** 掌检测框转手部裁剪区域时的放大倍数。 */
    val palmRoiScale: Float = 2.6f,
    /** 首次裁剪区域沿局部Y轴平移的比例；负数向手指方向移动。 */
    val palmRoiShiftY: Float = -0.5f,
    /** 关键点跟踪区域的放大倍数。 */
    val trackingRoiScale: Float = 2f,
    /** 关键点跟踪区域沿局部Y轴的平移比例。 */
    val trackingRoiShiftY: Float = -0.1f,
    /** 四指伸直判定：指尖距腕长大于指间关节距腕长乘此比例（含 z 的三维距离）。 */
    val fingerExtendedRatio: Float = 1.15f,
    /** 拇指伸出判定：拇指尖距腕大于掌长乘此比例；内收扣在拳面的拇指约 0.8 倍掌长。 */
    val thumbExtendedRatio: Float = 1.05f,
    /** 剪刀手加严：卷曲手指的指尖距腕须小于指间关节距腕乘此比例。 */
    val victoryCurlRatio: Float = 0.95f,
    /** 锤子专用卷曲判定：指尖距腕小于指间关节距腕乘此比例（2D/3D 任一达标）即算卷曲；
     *  与伸直判定的"任一达标即伸直"互补，避免单根手指深度抖动否掉整个拳头。 */
    val fistCurlRatio: Float = 1.0f,
    /** 拇指内收判定：拇指尖距食指/中指根部或近节小于掌长乘此比例时视为搭在拳面上，
     *  不再仅凭"拇指尖距腕远"否掉自然握拳。 */
    val thumbFoldedRatio: Float = 0.6f,
    /** 五指张开/并拢区分：相邻指尖平均间距(食-中-无-小, 2D/3D 任一达标)大于掌长乘此比例
     *  算张开，否则算并拢 (五指并拢)。张开约 0.5 倍掌长，并拢约一指宽。 */
    val fingerSpreadRatio: Float = 0.3f,
    /** 几何分类所需的最小掌长，单位像素。 */
    val minPalmLengthPx: Float = 1f,
    /** NMS 最多保留的掌框候选数；当前使用得分最高的一只手。 */
    val maxPalmCandidates: Int = 2,
    /** 推理耗时滑动平均的新样本权重，范围0～1；越大变化越快。 */
    val timingEmaAlpha: Float = 0.1f,
    /** NPU 心跳日志间隔，单位处理帧数。 */
    val heartbeatIntervalFrames: Int = 60,
    /** 拇指尖到食指尖的距离与掌长之比，张开下限和捏合上限之间留空。 */
    val zoomOpenMinRatio: Float = 1.10f,
    val zoomPinchMaxRatio: Float = 0.30f
)

/** 独立AAR兼容默认值；本应用由 AppConfig 覆盖。 */
data class PipelineParams(
    /** 输入帧中断超过该时间时重置跟踪及状态机，单位毫秒。 */
    val resetGapMs: Long = 300L,
    /** 绘制手掌框的最小有效宽度，占图像宽度的比例。 */
    val minPalmBoxWidth: Float = 0.01f,
    /** 绘框的关键点置信度下限；0表示先画有效掌框，不等待关键点可靠。 */
    val boxLandmarkScoreThreshold: Float = 0f,
    /** Demo 左右快摆的点集合时间窗口，单位毫秒。 */
    val horizontalSwipeWindowMs: Long = 300L,
    /** 矩形左上角的水平位移须严格大于此像素值，立即触发。 */
    val horizontalSwipeDistancePx: Float = 250f
)

/** 独立AAR兼容默认值；本应用由 AppConfig 覆盖。 */
data class ActionParams(
    /** 注入滑动的较大端点，占屏幕宽/高的比例。 */
    val swipeFromRatio: Float = 0.72f,
    /** 注入滑动的较小端点，占屏幕宽/高的比例。 */
    val swipeToRatio: Float = 0.28f,
    /** 无障碍注入滑动的持续时间，单位毫秒。 */
    val accessibilitySwipeDurationMs: Long = 220L,
    /** root input swipe 持续时间，单位毫秒。 */
    val rootSwipeDurationMs: Long = 200L,
    /** root 探测命令最长等待时间，单位毫秒。 */
    val rootProbeTimeoutMs: Long = 3000L,
    /** 普通 root 命令最长等待时间，单位毫秒。 */
    val rootCommandTimeoutMs: Long = 8000L,
    /** 无障碍事件合并/通知间隔，单位毫秒。 */
    val accessibilityEventTimeoutMs: Long = 100L
)

internal object GestureRuntime {
    @Volatile var tuning: GestureTuning = GestureTuning()
        private set

    fun configure(value: GestureTuning) {
        value.validate()
        tuning = value
    }
}

/** 拒绝非法参数，避免除零、永不触发或 JNI 数值越界。 */
fun GestureTuning.validate() {
    fun probability(value: Float, name: String) = require(value.isFinite() && value in 0f..1f) { "$name 必须在0～1之间" }
    fun positive(value: Float, name: String) = require(value.isFinite() && value > 0f) { "$name 必须为有限正数" }
    with(stateMachine) {
        require(confirmFrames > 0 && fistConfirmMin > 0 && victoryConfirmMin > 0 && waveMinSwings > 0)
        require(poseSwitchMinFrames >= 1)
        require(cooldownMs >= 0 && actionGapMs >= 0 && swipeStopConfirmMs >= 0 && absentClearMs >= 0)
        require(swipeWindowMs > 0 && waveWindowMs >= swipeWindowMs && waveCooldownMs >= 0)
        require(swipePendingMaxMs > 0 && swipeRefractoryMs >= 0 && trajectoryStaleMs > 0)
        require(swipeMinDurationMs > 0 && swipeMinDurationMs <= swipeWindowMs)
        require(swipeMinMoveIntervals >= 2)
        positive(swipeMinSpeed, "swipeMinSpeed")
        positive(swipeDirectionConsistency, "swipeDirectionConsistency")
        probability(swipeDirectionConsistency, "swipeDirectionConsistency")
        require(staticStableMinMs > 0)
        require(staticFlickerMaxFrames >= 0)
        positive(staticMaxDisplacement, "staticMaxDisplacement")
        probability(staticMaxDisplacement, "staticMaxDisplacement")
        positive(swipeThreshold, "swipeThreshold"); probability(swipeThreshold, "swipeThreshold")
        positive(swipeReversalRatio, "swipeReversalRatio"); probability(swipeReversalRatio, "swipeReversalRatio")
        positive(moveEps, "moveEps"); probability(moveEps, "moveEps")
        positive(waveSwingMin, "waveSwingMin"); probability(waveSwingMin, "waveSwingMin")
    }
    with(npu) {
        probability(palmScoreThreshold, "palmScoreThreshold")
        probability(palmNmsThreshold, "palmNmsThreshold")
        probability(landmarkPresenceThreshold, "landmarkPresenceThreshold")
        probability(gestureScoreThreshold, "gestureScoreThreshold")
        positive(palmScoreClip, "palmScoreClip"); positive(palmRoiScale, "palmRoiScale")
        positive(trackingRoiScale, "trackingRoiScale"); positive(fingerExtendedRatio, "fingerExtendedRatio")
        positive(thumbExtendedRatio, "thumbExtendedRatio"); positive(minPalmLengthPx, "minPalmLengthPx")
        positive(victoryCurlRatio, "victoryCurlRatio"); probability(victoryCurlRatio, "victoryCurlRatio")
        positive(fistCurlRatio, "fistCurlRatio")
        require(fistCurlRatio <= 2f) { "fistCurlRatio 必须在 (0,2] 之间" }
        positive(thumbFoldedRatio, "thumbFoldedRatio"); probability(thumbFoldedRatio, "thumbFoldedRatio")
        positive(fingerSpreadRatio, "fingerSpreadRatio"); probability(fingerSpreadRatio, "fingerSpreadRatio")
        positive(zoomOpenMinRatio, "zoomOpenMinRatio")
        positive(zoomPinchMaxRatio, "zoomPinchMaxRatio")
        require(zoomPinchMaxRatio < zoomOpenMinRatio) { "捏合上限必须小于张开下限" }
        require(palmRoiShiftY.isFinite() && trackingRoiShiftY.isFinite())
        require(trackingMaxMissFrames in 1..1_000_000 && maxPalmCandidates in 1..1_000_000 && heartbeatIntervalFrames in 1..1_000_000)
        positive(timingEmaAlpha, "timingEmaAlpha"); probability(timingEmaAlpha, "timingEmaAlpha")
    }
    with(pipeline) {
        require(resetGapMs > 0)
        require(horizontalSwipeWindowMs > 0)
        positive(horizontalSwipeDistancePx, "horizontalSwipeDistancePx")
        probability(minPalmBoxWidth, "minPalmBoxWidth")
        probability(boxLandmarkScoreThreshold, "boxLandmarkScoreThreshold")
    }
    with(actions) {
        probability(swipeFromRatio, "swipeFromRatio"); probability(swipeToRatio, "swipeToRatio")
        require(swipeFromRatio > swipeToRatio)
        require(accessibilitySwipeDurationMs > 0 && rootSwipeDurationMs > 0)
        require(rootProbeTimeoutMs > 0 && rootCommandTimeoutMs > 0 && accessibilityEventTimeoutMs >= 0)
    }
}

/** 与 npu_tuning.h 的配置协议顺序一致，不属于模型输出数组。 */
internal fun NpuParams.toNativeArray() = floatArrayOf(
    palmScoreThreshold,
    palmNmsThreshold,
    palmScoreClip,
    landmarkPresenceThreshold,
    gestureScoreThreshold,
    trackingMaxMissFrames.toFloat(),
    palmRoiScale,
    palmRoiShiftY,
    trackingRoiScale,
    trackingRoiShiftY,
    fingerExtendedRatio,
    thumbExtendedRatio,
    victoryCurlRatio,
    minPalmLengthPx,
    maxPalmCandidates.toFloat(),
    timingEmaAlpha,
    heartbeatIntervalFrames.toFloat(),
    fingerSpreadRatio,
    fistCurlRatio,
    thumbFoldedRatio,
    zoomOpenMinRatio,
    zoomPinchMaxRatio
).also {
    check(it.size == NPU_TUNING_COUNT) { "NPU 调参数组长度与 NPU_TUNING_COUNT 不一致" }
}

/** 与 npu_tuning.h 的 NPU_TUNING_COUNT 一致; 协议增删字段时两处必须同步。 */
internal const val NPU_TUNING_COUNT = 22
