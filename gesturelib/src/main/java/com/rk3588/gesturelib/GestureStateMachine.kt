package com.rk3588.gesturelib

import android.util.Log
import kotlin.math.abs

/**
 * 时序状态机：把每帧的原始手势变成经过防抖/冷却的动作事件。
 * 只负责"何时触发"，动作是否执行由 GestureEngine 的映射决策决定
 * (这样"只识别不动作"模式下 onGestureTriggered 回调依然生效)。
 *
 * 手势集:
 *  - 拇指外展 / 指尖捏合 → 静态放大 / 缩小，保持时不重复
 *  - ✋ 五指张开 / ✊ 锤子 / ✌️ 剪刀手 → 仅静态姿势检测 (连续确认后单次回调):
 *    锤子 = 确定 (CONFIRM), 剪刀手 = 返回 (BACK), 五指张开 = 只回调 (NONE)
 *  - 🖐 五指并拢 → 挥动检测 (仅此姿势做动态判定):
 *    - 手部快摆 → 4 方向滑动 (速度、位移同时达标 + 停住/回手确认)
 *    - 👋 手部 X 轴往复摆动 (折返 ≥2 次), 默认只回调不动作
 *
 * 规则:
 *  - 静态姿势需连续确认且掌心位置稳定（容忍少量分类闪断帧）；动态动作优先，不混发静态指令
 *  - 挥动只在五指并拢姿势下检测; 切到任一静态姿势 (连续 poseSwitchMinFrames 帧)
 *    立即取消挂起中的方向滑动, 轨迹不跨姿势混用
 *  - 方向滑动 = 短窗口内足够快且足够远的同向移动 (停住或回手确认);
 *    挥手 = 低于滑动阈值的小幅 X 轴往复 (真机用户"挥完即回手", 方向优先)
 *  - 任一动作触发后 actionGapMs 内不再触发 (全局动作间隔)
 *
 * 调参: 所有阈值集中在 [SmParams], 生产走 GestureConfig,
 * 离线仿真直接注入固定参数扫描最优组合。
 */
class GestureStateMachine(
    private val listener: (action: GestureAction, gesture: Int, dir: Int) -> Unit,
    private val params: () -> SmParams = { SmParams.fromConfig() }
) {

    companion object {
        private const val TAG = "GestureSM"
    }

    /** 调试钩子: 仿真/排查时注入, 生产置 null (内部状态流转逐条上报) */
    internal var debugTrace: ((String) -> Unit)? = null
    /** 连续帧 Demo 改用左上角位移检测；关闭旧动态逻辑，保留静态确认。 */
    internal var detectMotion = true
    private fun trace(msg: String) { debugTrace?.invoke(msg) }

    // 确认状态
    private var lastRealGesture = 0                // 最近一个非 NONE 手势 (区分抖动与真实切换)
    private var poseRunGesture = GestureId.NONE    // 正在累计的新姿势 (需连续多帧才切换 lastRealGesture)
    private var poseRunFrames = 0
    private var absentSince: Long? = null          // 连续无掌心框起始时刻 (手离开去抖)
    private var stableGesture = GestureId.NONE
    private var stableFrames = 0
    private var stableMiss = 0                    // 确认窗口内累计的分类闪断帧数
    private var stableSince = 0L
    private var stableLastT = 0L                   // 最近一个计入稳定窗口的帧时刻
    private var stableMinX = 0f
    private var stableMaxX = 0f
    private var stableMinY = 0f
    private var stableMaxY = 0f

    // 冷却 (null = 尚未触发过任何动作; 修复启动初期 uptimeMillis 接近 0 时被全局间隔误拦)
    private var lastActionTime = mutableMapOf<String, Long>()
    private var lastAnyAction: Long? = null
    private var lastTriggerGesture = 0             // 已触发过的手势 (单次触发用)

    // 手部运动轨迹 (t, (x, y)) 图像归一化，不因手指姿势变化而清理
    private val palmHistory = mutableListOf<Pair<Long, Pair<Float, Float>>>()
    private var lastX = 0f
    private var lastY = 0f
    private var hasLastPos = false
    private var lastMoveT = 0L                     // 最近一次显著移动时间 (停止确认)

    // 滑动挂起 (速度、位移同时达标后等待停止/回手确认)
    private var pendingAxis = 0                    // 0无 1横 2纵
    private var pendingDir = 0                     // 1上 2下 3左 4右
    private var pendingCrossT = 0L
    private var pendingX = 0f
    private var pendingY = 0f
    private var swipeRefractoryUntil = 0L          // 触发后不应期: 回手位移不得再算一次反向滑动
    private var swipeHistorySince = 0L             // 冷却期间的旧位移不得用于下一次方向指令
    private var lastUpdateT: Long? = null

    fun reset() {
        resetStaticStability()
        lastRealGesture = 0
        poseRunGesture = GestureId.NONE
        poseRunFrames = 0
        absentSince = null
        lastActionTime.clear()
        lastAnyAction = null
        lastTriggerGesture = 0
        palmHistory.clear()
        hasLastPos = false
        lastMoveT = 0L
        pendingAxis = 0
        pendingDir = 0
        swipeRefractoryUntil = 0L
        swipeHistorySince = 0L
        lastUpdateT = null
    }

    /** 每帧调用: gesture=识别结果, palmValid/palmX/palmY=掌心框 (图像归一化) */
    fun update(gesture: Int, palmValid: Boolean, palmX: Float, palmY: Float, now: Long) {
        // 只消费单调递增的帧时间；重复/乱序帧不能贡献确认次数或制造虚假的高速。
        if (lastUpdateT?.let { now <= it } == true) return
        lastUpdateT = now
        val p = params()
        val validPosition = palmValid && palmX.isFinite() && palmY.isFinite()

        val knownPose = gesture == GestureId.PALM || gesture == GestureId.FIST ||
            gesture == GestureId.VICTORY || gesture == GestureId.FLAT ||
            gesture == GestureId.ZOOM_IN || gesture == GestureId.ZOOM_OUT
        if (knownPose) updateRealPose(gesture, p)

        // 手离开去抖: 连续 absentClearMs 无掌心框才判定真离开并清轨迹;
        // 偶发丢帧 (1~5 帧) 冻结轨迹原地等待, 手一回来滑动/挥手继续
        if (validPosition) {
            absentSince = null
        } else {
            val a = absentSince ?: now.also { absentSince = it }
            if (now - a >= p.absentClearMs) {
                if (palmHistory.isNotEmpty() || pendingAxis != 0 || hasLastPos) {
                    trace("t=$now absent-clear (hand gone ${now - a}ms)")
                }
                palmHistory.clear()
                pendingAxis = 0
                hasLastPos = false
                lastRealGesture = GestureId.NONE
                poseRunGesture = GestureId.NONE
                poseRunFrames = 0
                lastTriggerGesture = GestureId.NONE
            }
        }

        // 静态确认必须连续得到有效坐标；动态轨迹仍容忍短暂丢帧。
        if (!validPosition) {
            resetStaticStability()
            return
        }
        val lastT = palmHistory.lastOrNull()?.first
        if (lastT != null && now - lastT > p.trajectoryStaleMs) {
            trace("t=$now stale-clear (trajectory idle ${now - lastT}ms)")
            palmHistory.clear()
            pendingAxis = 0
            hasLastPos = false
            resetStaticStability()
        }

        // 先看运动：挥动 (方向滑动/挥手) 只在五指并拢姿势下检测；
        // 分类器短暂 NONE 仍沿用已知姿势，挥动轨迹不中断。
        if (detectMotion && lastRealGesture == GestureId.FLAT) {
            trackPalmMotion(palmX, palmY, now, lastRealGesture, p)
        }
        if (pendingAxis != 0 || lastAnyAction == now) {
            resetStaticStability()
            return
        }

        if (!knownPose) {
            // 分类闪断 (置信度短暂低于阈值): 连续少量 NONE 帧不清零确认计数,
            // 否则真机上每闪一帧就要从头数 6~9 帧, 静态手势迟迟不触发。
            // 坐标无效、闪断超限或换成另一种已知姿势仍立即重计。
            if (stableGesture != GestureId.NONE && stableMiss < p.staticFlickerMaxFrames) {
                stableMiss++
                return
            }
            resetStaticStability()
            return
        }
        stableMiss = 0
        if (!updateStaticStability(gesture, palmX, palmY, now, p)) return
        // 只有另一种姿势也稳定确认后，才解除上次的单次触发锁；瞬时误分类不会解锁。
        if (lastTriggerGesture != gesture) lastTriggerGesture = GestureId.NONE
        when (gesture) {
            GestureId.PALM -> fireOnce(GestureAction.NONE, "palm", now, gesture, p)
            GestureId.FIST -> fireOnce(GestureAction.CONFIRM, "confirm", now, gesture, p)
            GestureId.VICTORY -> fireOnce(GestureAction.BACK, "back", now, gesture, p)
            GestureId.ZOOM_IN -> fireOnce(GestureAction.ZOOM_IN, "zoom_in", now, gesture, p)
            GestureId.ZOOM_OUT -> fireOnce(GestureAction.ZOOM_OUT, "zoom_out", now, gesture, p)
        }
    }

    /**
     * 真实姿势切换: 新姿势须连续 poseSwitchMinFrames 帧才生效。
     * 挥动过程中分类器零星误判到静态姿势按闪断容忍, 不打断五指并拢下的轨迹检测;
     * 切换生效后立即终结上一段挥动 (方向挂起作废, 轨迹清空不跨姿势混用)。
     */
    private fun updateRealPose(gesture: Int, p: SmParams) {
        if (gesture == lastRealGesture) {
            poseRunGesture = gesture
            poseRunFrames = 1
            return
        }
        if (gesture == poseRunGesture) {
            if (++poseRunFrames >= p.poseSwitchMinFrames) switchRealPose(gesture)
        } else {
            poseRunGesture = gesture
            poseRunFrames = 1
        }
    }

    private fun switchRealPose(gesture: Int) {
        if (pendingAxis != 0) trace("pose-switch $lastRealGesture->$gesture: cancel pending swipe")
        lastRealGesture = gesture
        poseRunGesture = gesture
        poseRunFrames = 1
        pendingAxis = 0
        palmHistory.clear()
        hasLastPos = false
    }

    private fun resetStaticStability() {
        stableGesture = GestureId.NONE
        stableFrames = 0
        stableMiss = 0
        stableLastT = 0L
    }

    /** 检查整个确认区间的坐标跨度，不能仅比较相邻帧（否则缓慢漂移会漏过）。
     *  帧间空档超过 trajectoryStaleMs (送帧停顿) 同样重计, 防止跨越长时间
     *  断档的旧窗口被续帧凑成"连续稳定"。 */
    private fun updateStaticStability(gesture: Int, x: Float, y: Float, now: Long, p: SmParams): Boolean {
        val minX = minOf(stableMinX, x)
        val maxX = maxOf(stableMaxX, x)
        val minY = minOf(stableMinY, y)
        val maxY = maxOf(stableMaxY, y)
        if (stableGesture != gesture || stableFrames == 0 ||
            now - stableLastT > p.trajectoryStaleMs ||
            maxX - minX > p.staticMaxDisplacement || maxY - minY > p.staticMaxDisplacement
        ) {
            stableGesture = gesture
            stableFrames = 1
            stableSince = now
            stableLastT = now
            stableMinX = x; stableMaxX = x
            stableMinY = y; stableMaxY = y
            return false
        }
        stableFrames++
        stableLastT = now
        stableMinX = minX; stableMaxX = maxX
        stableMinY = minY; stableMaxY = maxY
        return stableFrames >= effectiveThreshold(gesture, p) && now - stableSince >= p.staticStableMinMs
    }

    /** 单次触发类静态手势 (五指张开只回调/锤子确定/剪刀手返回): 手势保持期间不重复, 切换手势后才可再触发 */
    private fun fireOnce(
        action: GestureAction, key: String, now: Long, gesture: Int, p: SmParams
    ) {
        if (lastTriggerGesture != gesture &&
            canFire(key, p.cooldownMs.toLong(), now, p)
        ) {
            lastTriggerGesture = gesture
            if (action != GestureAction.NONE) {
                mark(key, now)
            } else {
                // 只回调 (无动作) 的静态事件不是"动作": 记自身冷却,
                // 但不占全局动作间隔, 否则张开→握拳快速连做时确定会被吞掉
                lastActionTime[key] = now
            }
            Log.d(TAG, "static gesture=$gesture stableFrames=$stableFrames stableMs=${now - stableSince}")
            listener(action, gesture, 0)
        }
    }

    /**
     * 手部运动分析 (仅五指并拢姿势调用；分类暂时丢失时仍利用有效掌心坐标):
     *  1. 方向滑动: 短窗口内速度、位移、同向性均达标才挂起，回手或停住后触发
     *  2. 挥手: 低于滑动阈值的小幅 X 轴往复, 窗口内折返 ≥ waveMinSwings 次 → 触发
     * 方向判定先于 WAVE: 连续往复摆手时窗内一旦出现达标快摆就先按方向处理，
     * 否则 WAVE 分支每帧截断方向判定，多轮摆手后上下左右永远轮不到触发
     * (真机反馈"多轮摆手之后不再触发上下左右")。慢挥凑不满快摆条件，
     * 不会建立方向挂起，仍只回调 WAVE、不执行方向指令。
     */
    private fun trackPalmMotion(
        x: Float, y: Float, now: Long, gesture: Int, p: SmParams
    ) {
        // 帧间移动标记 (滑动停止确认用); 阈值须高于掌心框抖动, 否则永远凑不出静止窗口
        if (hasLastPos && (abs(x - lastX) > p.moveEps || abs(y - lastY) > p.moveEps)) {
            lastMoveT = now
            trace("t=$now move (lastMoveT=$lastMoveT)")
        }
        lastX = x; lastY = y; hasLastPos = true

        palmHistory.add(now to (x to y))
        while (palmHistory.isNotEmpty() && now - palmHistory.first().first > p.waveWindowMs) {
            palmHistory.removeAt(0)
        }

        // ---- 1. 方向滑动 (方向优先: 窗内出现达标快摆先按方向处理, 不被 WAVE 抢走) ----
        if (pendingAxis == 0) {
            if (now < swipeRefractoryUntil || !canFire("swipe", p.cooldownMs.toLong(), now, p)) {
                // 仅限制方向参考点，不清理独立 WAVE 检测需要的往复历史。
                swipeHistorySince = now
            } else {
                val stroke = findFastStroke(x, y, now, p)
                if (stroke != null) {
                    pendingAxis = stroke.axis
                    pendingDir = when {
                        pendingAxis == 1 && stroke.delta < 0 -> 3
                        pendingAxis == 1 -> 4
                        stroke.delta < 0 -> 1
                        else -> 2
                    }
                    pendingCrossT = now
                    pendingX = x; pendingY = y
                    Log.d(TAG, "swipe candidate dir=$pendingDir distance=${abs(stroke.delta)} speed=${stroke.speed}ratio/s duration=${stroke.durationMs}ms")
                    trace("t=$now pending dir=$pendingDir distance=${abs(stroke.delta)} speed=${stroke.speed} ratio/s duration=${stroke.durationMs}ms")
                    return
                }
            }
        }

        // ---- 2. 挥手检测 (X 轴往复): 挂起中的方向不抢; 慢挥到不了快摆门槛, 走到这里 ----
        if (pendingAxis == 0 && countXSwings(p) >= p.waveMinSwings) {
            if (canFire("wave", p.waveCooldownMs, now, p)) {
                palmHistory.clear()
                pendingAxis = 0
                hasLastPos = false
                mark("wave", now)
                lastTriggerGesture = gesture
                Log.i(TAG, "WAVE (x-axis oscillation)")
                trace("t=$now WAVE FIRE")
                listener(GestureAction.NONE, GestureId.WAVE, 0)
            } else {
                // 被间隔挡住: 保留轨迹与挂起中的滑动 (真机日志显示旧版在这里
                // 清掉 pendingAxis, 把用户同时做出的方向滑动一并吞掉)
                trace("t=$now WAVE WAIT (action gap/cooldown, 本次摆动被吞)")
            }
            return
        }

        // 本帧既没建立方向挂起也不在挂起中: 不进入下面的挂起确认段。
        if (pendingAxis == 0) return

        // 挂起中: 反向位移 = "挥完即回手" (真机最常见的方向手势)。
        // 挥出位移在挂起建立时已达标, 回手即按挥出方向触发, 不再要求停住;
        // 速度只在挥出阶段计算，停止确认时速度自然为零，不再重新要求高速。
        val reversed = (pendingDir == 3 || pendingDir == 1)  // 挥出方向为左/上
        val dirSign = if (reversed) -1f else 1f
        // 持续更新最远点；回手确认基于峰值，避免越阈值后继续挥出却要回到旧点才触发。
        val forward = if (pendingAxis == 1) x - pendingX else y - pendingY
        if (forward * dirSign > 0f) { pendingX = x; pendingY = y }
        val back = if (pendingAxis == 1) x - pendingX else y - pendingY
        val backAmt = if (reversed) back else -back          // 回手时为正
        val reversal = backAmt > p.swipeThreshold * p.swipeReversalRatio
        val stopped = now - lastMoveT >= p.swipeStopConfirmMs
        // 挂起时间从首次达标开始计算，回手不能无限续期。
        if (now - pendingCrossT > p.swipePendingMaxMs) {
            trace("t=$now pending TIMEOUT")
            pendingAxis = 0
            palmHistory.clear()
            return
        }
        if (!reversal && !stopped) return
        if (!canFire("swipe", p.cooldownMs.toLong(), now, p)) {
            trace("t=$now swipe DROP (action gap/cooldown)")
            pendingAxis = 0
            palmHistory.clear()
        } else {
            lastTriggerGesture = gesture
            mark("swipe", now)
            swipeRefractoryUntil = now + p.swipeRefractoryMs
            palmHistory.clear()
            val action = when (pendingDir) {
                1 -> GestureAction.SWIPE_UP
                2 -> GestureAction.SWIPE_DOWN
                3 -> GestureAction.SWIPE_LEFT
                else -> GestureAction.SWIPE_RIGHT
            }
            val via = if (reversal) "reversal" else "stop"
            Log.i(TAG, "swipe dir=$pendingDir $via")
            trace("t=$now swipe FIRE dir=$pendingDir $via")
            // 方向事件在五指并拢姿势下触发，gesture 即 FLAT；单次触发锁记实际姿势。
            listener(action, GestureId.FLAT, pendingDir)
            pendingAxis = 0
            hasLastPos = false
        }
    }

    private data class Stroke(
        val axis: Int, val delta: Float, val speed: Float, val durationMs: Long
    )

    /** 对最近的连续轨迹从近往远回看；使用实际帧时间，不受送帧频率变化影响。 */
    private fun findFastStroke(x: Float, y: Float, now: Long, p: SmParams): Stroke? {
        var pathX = 0f
        var pathY = 0f
        var movesX = 0
        var movesY = 0
        for (i in palmHistory.lastIndex - 1 downTo 0) {
            val ref = palmHistory[i]
            val duration = now - ref.first
            if (duration > p.swipeWindowMs || ref.first < swipeHistorySince) break
            val next = palmHistory[i + 1].second
            val stepX = abs(next.first - ref.second.first)
            val stepY = abs(next.second - ref.second.second)
            pathX += stepX; pathY += stepY
            if (stepX > p.moveEps) movesX++
            if (stepY > p.moveEps) movesY++
            if (duration < p.swipeMinDurationMs) continue
            val dx = x - ref.second.first
            val dy = y - ref.second.second
            val axis = if (abs(dx) > abs(dy)) 1 else 2
            val delta = if (axis == 1) dx else dy
            val distance = abs(delta)
            val path = if (axis == 1) pathX else pathY
            val moves = if (axis == 1) movesX else movesY
            if (distance < p.swipeThreshold || moves < p.swipeMinMoveIntervals) continue
            val speed = distance * 1000f / duration
            if (speed < p.swipeMinSpeed || distance < path * p.swipeDirectionConsistency) continue
            return Stroke(axis, delta, speed, duration)
        }
        return null
    }

    /** X 轴摆动折返计数: 位移方向反转且单段摆幅 ≥ waveSwingMin 算一次折返 */
    private fun countXSwings(p: SmParams): Int {
        if (palmHistory.size < 3) return 0
        var swings = 0
        var dir = 0                                  // 0未定向 1右 -1左
        var pivot = palmHistory.first().second.first // 当前方向的极值点
        for ((_, pos) in palmHistory) {
            val x = pos.first
            when (dir) {
                0 -> when {
                    x - pivot >= p.waveSwingMin -> { dir = 1; pivot = x }
                    pivot - x >= p.waveSwingMin -> { dir = -1; pivot = x }
                }
                1 -> when {
                    x >= pivot -> pivot = x
                    pivot - x >= p.waveSwingMin -> { swings++; dir = -1; pivot = x }
                }
                else -> when {
                    x <= pivot -> pivot = x
                    x - pivot >= p.waveSwingMin -> { swings++; dir = 1; pivot = x }
                }
            }
        }
        return swings
    }

    /** 锤子/剪刀手是易误触动作, 需要更长的持续确认 */
    private fun effectiveThreshold(gesture: Int, p: SmParams): Int = when (gesture) {
        GestureId.FIST -> maxOf(p.confirmFrames, p.fistConfirmMin)
        GestureId.VICTORY -> maxOf(p.confirmFrames, p.victoryConfirmMin)
        else -> p.confirmFrames
    }

    private fun canFire(key: String, interval: Long, now: Long, p: SmParams): Boolean {
        // 全局动作间隔: 上一个动作触发后 actionGapMs 内一律不再触发
        val any = lastAnyAction
        if (any != null && now - any < p.actionGapMs) return false
        val last = lastActionTime[key] ?: return true
        return now - last >= interval
    }

    private fun mark(key: String, now: Long) {
        lastActionTime[key] = now
        lastAnyAction = now
    }
}
