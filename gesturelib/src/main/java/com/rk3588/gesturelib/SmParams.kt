package com.rk3588.gesturelib

/**
 * 库独立接入及离线仿真的兼容默认参数。
 * 本应用启动时由 AppConfig 注入完整参数；日常调参只修改 AppConfig。
 * 生产状态机通过 fromConfig 读取注入参数及四项运行时覆盖值。
 */
data class SmParams(
    // ---- 确认/冷却 ----
    /** 静态姿势确认帧数 */
    val confirmFrames: Int = 3,
    /** 锤子(确定)最少确认帧 (易误触, 单独加严) */
    val fistConfirmMin: Int = 6,
    /** 剪刀手(返回)最少确认帧: 过渡期误判已由分类器的 victoryCurlRatio 加严根治,
     *  这里只需与拳头同级的常规防误触强度 */
    val victoryConfirmMin: Int = 6,
    /** 真实姿势切换所需连续帧数: 挥动期间分类器零星跳到其它姿势按闪断容忍,
     *  不打断五指并拢下的轨迹检测; 连续达标才切换并取消挂起中的方向滑动 */
    val poseSwitchMinFrames: Int = 3,
    /** 普通动作冷却 ms */
    val cooldownMs: Int = 900,
    /** 全局动作间隔 ms (任一动作后, 间隔内不再触发)。真机实测 3000 吞手势, 见 GestureConfig.actionGapMs */
    val actionGapMs: Int = 1000,

    // ---- 方向滑动 ----
    /** 触发位移阈值 (归一化画面比例, 越小越灵敏; 真机调参 0.16→0.12) */
    val swipeThreshold: Float = 0.12f,
    /** 速度与位移计算的最大回看窗口 ms，不再使用更早的累计位移；
     *  180ms 使慢速挥手 (≤2Hz) 无法在窗内凑满位移阈值 */
    val swipeWindowMs: Long = 180L,
    /** 停止确认时长 ms (位移超阈值后需停住这么久才触发, 区分滑动与持续挥动) */
    val swipeStopConfirmMs: Long = 130L,
    /** 从挥出最远点回移超过 阈值×该比例 → 确认挥出方向 */
    val swipeReversalRatio: Float = 0.45f,
    /** 帧间位移超过该值(归一化)才算"移动中" (须高于掌心框抖动幅度) */
    val moveEps: Float = 0.012f,
    /** 连续无掌心框超过该时长才判定"手已离开"并清轨迹 (容忍偶发丢帧) */
    val absentClearMs: Long = 200L,

    // ---- 挥手 (X 轴往复摆动) ----
    /** 摆动历史窗口 ms */
    val waveWindowMs: Long = 1000L,
    /** 单段摆幅阈值 (图像宽度比例) */
    val waveSwingMin: Float = 0.05f,
    /** 折返次数阈值 (一次完整往返 = 2 次折返) */
    val waveMinSwings: Int = 2,
    /** 挥手触发最小间隔 ms */
    val waveCooldownMs: Long = 1500L,
    /** 滑动挂起最大时长，毫秒。 */
    val swipePendingMaxMs: Long = 800L,
    /** 滑动触发后忽略回手的时长，毫秒。 */
    val swipeRefractoryMs: Long = 300L,
    /** 运动轨迹失效间隔，毫秒。 */
    val trajectoryStaleMs: Long = 300L,
    /** 主轴平均速度下限，单位：画面宽/高比例每秒；与位移同时达标。
     *  1.3 只放行快速摆手；慢速/大摆幅挥手 (≤2.2Hz) 窗内均速 ≤1.2，不再误触发方向 */
    val swipeMinSpeed: Float = 1.3f,
    /** 测速至少覆盖这么多毫秒，避免极短间隔放大坐标噪声 */
    val swipeMinDurationMs: Long = 60L,
    /** 至少有这么多个显著移动区间（需要区间数+1个坐标），排除单帧跳点 */
    val swipeMinMoveIntervals: Int = 2,
    /** 主轴净位移/主轴路径长度下限，过滤往返抖动累计出的速度 */
    val swipeDirectionConsistency: Float = 0.8f,
    /** 静态姿势必须连续稳定这么久（毫秒），并同时达到各自确认帧数 */
    val staticStableMinMs: Long = 200L,
    /** 静态确认期间掌心横/纵坐标最大跨度，占画面宽/高比例；允许轻微抖动 */
    val staticMaxDisplacement: Float = 0.025f,
    /** 静态确认期间允许连续多少帧未识别到目标姿势 (分类闪断) 而不重计；
     *  坐标无效或超限仍立即重计 */
    val staticFlickerMaxFrames: Int = 2,
) {
    companion object {
        /** 生产环境：读取注入配置，同时保留四项运行时调节接口 */
        fun fromConfig() = GestureRuntime.tuning.stateMachine.copy(
            confirmFrames = GestureConfig.confirmFrames,
            cooldownMs = GestureConfig.cooldownMs,
            actionGapMs = GestureConfig.actionGapMs,
            swipeThreshold = GestureConfig.swipeThreshold,
        )
    }
}
