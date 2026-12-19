package com.rk3588.gesturelib

import org.junit.Assert.*
import org.junit.Test

/**
 * ✋ 五指张开 / ✊ 锤子 / ✌️ 剪刀手 / 张开放大 / 捏合缩小 只做静态姿势检测,
 * 🖐 五指并拢 时才做挥动检测 (方向滑动/挥手); 切换姿势需连续多帧生效。
 */
class StaticMotionArbitrationTest {
    private data class Event(val action: GestureAction, val gesture: Int, val dir: Int)

    private class Input(val p: SmParams = SmParams()) {
        val events = mutableListOf<Event>()
        val sm = GestureStateMachine({ a, g, d -> events.add(Event(a, g, d)) }) { p }
        var now = 0L
        var x = 0.5f
        var y = 0.7f
        fun frame(g: Int, valid: Boolean = true, dt: Long = 33) {
            sm.update(g, valid, x, y, now)
            now += dt
        }
        fun hold(g: Int, frames: Int = 20, dt: Long = 33) { repeat(frames) { frame(g, dt = dt) } }
    }

    /** 静态姿势 → 触发动作 (五指张开只回调 NONE) */
    private val poses = listOf(
        GestureId.PALM to GestureAction.NONE,
        GestureId.FIST to GestureAction.CONFIRM,
        GestureId.VICTORY to GestureAction.BACK,
        GestureId.ZOOM_IN to GestureAction.ZOOM_IN,
        GestureId.ZOOM_OUT to GestureAction.ZOOM_OUT,
    )

    private fun minFrames(p: SmParams, g: Int) = when (g) {
        GestureId.FIST -> p.fistConfirmMin
        GestureId.VICTORY -> p.victoryConfirmMin
        else -> p.confirmFrames
    }

    @Test fun eitherZoomPoseWorksFirstAndHoldingDoesNotRepeat() {
        val m = Input()
        m.sm.detectMotion = false
        m.hold(GestureId.ZOOM_OUT, 80)
        m.hold(GestureId.ZOOM_IN, 80)
        m.hold(GestureId.ZOOM_OUT, 80)
        assertEquals(listOf(
            Event(GestureAction.ZOOM_OUT, GestureId.ZOOM_OUT, 0),
            Event(GestureAction.ZOOM_IN, GestureId.ZOOM_IN, 0),
            Event(GestureAction.ZOOM_OUT, GestureId.ZOOM_OUT, 0)
        ), m.events)
    }

    @Test fun staticPoseRequiresBothEnoughFramesAndStableDuration() {
        for ((g, action) in poses) {
            val m = Input()
            m.hold(g, minFrames(m.p, g), dt = 10)
            assertTrue("Enough frames but not enough stable time: $g", m.events.isEmpty())
            m.hold(g, 30, dt = 10)
            assertEquals(listOf(Event(action, g, 0)), m.events)
        }
        val m = Input()
        m.hold(GestureId.VICTORY, 4, dt = 100)
        assertTrue("Enough stable time but not enough frames", m.events.isEmpty())
        m.hold(GestureId.VICTORY, 5, dt = 100)
        assertEquals(listOf(Event(GestureAction.BACK, GestureId.VICTORY, 0)), m.events)
    }

    @Test fun smallPositionJitterIsAllowedForStaticGestures() {
        for ((g, action) in poses) {
            val m = Input()
            repeat(60) { i ->
                m.x = 0.5f + if (i % 2 == 0) 0.005f else -0.005f
                m.y = 0.5f + if (i % 3 == 0) 0.004f else -0.004f
                m.frame(g)
            }
            assertEquals(listOf(Event(action, g, 0)), m.events)
        }
    }

    @Test fun slowCumulativeMovementPreventsStaticActionUntilHandSettles() {
        for ((g, action) in poses) {
            val m = Input()
            repeat(50) { m.y -= 0.006f; m.frame(g) }
            assertTrue("Moving $g must not emit a static action: ${m.events}", m.events.isEmpty())
            m.hold(g)
            assertEquals(listOf(Event(action, g, 0)), m.events)
        }
    }

    /** 挥动 (4 方向) 只在五指并拢姿势下检测 */
    @Test fun flatPoseProducesDirectionalSwipes() {
        for ((dx, dy, action) in listOf(
            Triple(0f, -0.05f, GestureAction.SWIPE_UP),
            Triple(0f, 0.05f, GestureAction.SWIPE_DOWN),
            Triple(-0.05f, 0f, GestureAction.SWIPE_LEFT),
            Triple(0.05f, 0f, GestureAction.SWIPE_RIGHT))) {
            val m = Input().apply {
                hold(GestureId.FLAT, 5)
                repeat(6) { x += dx; y += dy; frame(GestureId.FLAT) }
                hold(GestureId.FLAT, 60)
            }
            assertEquals("action=$action", listOf(Event(action, GestureId.FLAT, actionDir(action))), m.events)
        }
    }

    /** 静态姿势移动时: 不得产生方向滑动/挥手, 停稳后只发一次静态指令 */
    @Test fun staticPosesNeverProduceMotionEvents() {
        for ((g, action) in poses) {
            val m = Input().apply {
                hold(g, 5)
                repeat(6) { x -= 0.05f; frame(g) }   // 快速横摆 + 停住
                hold(g, 60)
            }
            assertEquals("pose=$g 不应有挥动事件: ${m.events}",
                listOf(Event(action, g, 0)), m.events)
        }
    }

    /** 挥动过程中的零星误分类 (未到 poseSwitchMinFrames) 按闪断容忍, 不打断轨迹 */
    @Test fun briefMisclassificationDuringWaveDoesNotInterruptTheSwipe() {
        val m = Input()
        m.hold(GestureId.FLAT, 4)
        repeat(6) { m.y -= 0.05f; m.frame(if (it == 2) GestureId.FIST else GestureId.FLAT) }
        m.hold(GestureId.FLAT, 60)
        assertEquals(listOf(Event(GestureAction.SWIPE_UP, GestureId.FLAT, 1)), m.events)
    }

    /** 连续达到 poseSwitchMinFrames 帧切到静态姿势: 取消挂起中的方向滑动 */
    @Test fun switchingToStaticPoseCancelsThePendingSwipe() {
        val m = Input()
        m.hold(GestureId.FLAT, 4)
        repeat(6) { m.y -= 0.05f; m.frame(GestureId.FLAT) }      // 建立方向挂起 (仍在挥出)
        repeat(3) { m.y -= 0.05f; m.frame(GestureId.FIST) }      // 连续锤子帧 → 切换并取消挂起
        m.hold(GestureId.FIST, 40)                               // 停稳只触发确定
        assertEquals(listOf(Event(GestureAction.CONFIRM, GestureId.FIST, 0)), m.events)
    }

    /** 五指并拢小幅往复 → 挥手事件 */
    @Test fun oscillationInFlatPoseFiresWave() {
        val m = Input()
        m.hold(GestureId.FLAT, 4)
        repeat(4) { segment ->
            val step = if (segment % 2 == 0) -0.02f else 0.02f
            repeat(4) { m.x += step; m.frame(GestureId.FLAT) }
        }
        m.hold(GestureId.FLAT, 60)
        assertEquals(listOf(Event(GestureAction.NONE, GestureId.WAVE, 0)), m.events)
    }

    /** 锤子小幅往复摆动: 不再当挥手, 停稳后只发一次确定 */
    @Test fun fistOscillationProducesNeitherWaveNorSwipe() {
        val m = Input()
        m.hold(GestureId.FIST, 4)
        repeat(4) { segment ->
            val step = if (segment % 2 == 0) -0.02f else 0.02f
            repeat(4) { m.x += step; m.frame(GestureId.FIST) }
        }
        m.hold(GestureId.FIST, 60)
        assertEquals(listOf(Event(GestureAction.CONFIRM, GestureId.FIST, 0)), m.events)
    }

    @Test fun classifierFlickerKeepsStaticConfirmation() {
        // 分类闪断 (NONE) 不超过容忍帧数时计数保留, 帧数+时长同时满足即触发
        val m = Input()
        m.hold(GestureId.FIST, 6) // 165ms, 尚未达到200ms稳定时长
        m.frame(GestureId.NONE)
        m.hold(GestureId.FIST, 2)
        assertEquals(listOf(Event(GestureAction.CONFIRM, GestureId.FIST, 0)), m.events)
    }

    @Test fun flickerBeyondBudgetRestartsStaticConfirmation() {
        val m = Input()
        m.hold(GestureId.FIST, 6)
        repeat(3) { m.frame(GestureId.NONE) } // 超过 staticFlickerMaxFrames=2
        m.hold(GestureId.FIST, 6)
        assertTrue(m.events.isEmpty())
        m.hold(GestureId.FIST, 3)
        assertEquals(listOf(Event(GestureAction.CONFIRM, GestureId.FIST, 0)), m.events)
    }

    @Test fun invalidPositionStillRestartsStaticConfirmation() {
        for (loss in listOf("invalid", "nan")) {
            val m = Input()
            m.hold(GestureId.FIST, 6) // 165ms, 尚未达到200ms稳定时长
            when (loss) {
                "invalid" -> m.frame(GestureId.FIST, valid = false)
                else -> { m.x = Float.NaN; m.frame(GestureId.FIST); m.x = 0.5f }
            }
            m.hold(GestureId.FIST, 6)
            assertTrue("loss=$loss", m.events.isEmpty())
            m.hold(GestureId.FIST, 3)
            assertEquals(listOf(Event(GestureAction.CONFIRM, GestureId.FIST, 0)), m.events)
        }
    }

    @Test fun missingPositionsCannotConfirmAStaticPose() {
        val m = Input()
        repeat(40) { m.frame(GestureId.FIST, valid = false) }
        assertTrue(m.events.isEmpty())
        m.hold(GestureId.FIST, 6)
        assertTrue(m.events.isEmpty())
        m.hold(GestureId.FIST, 3)
        assertEquals(listOf(Event(GestureAction.CONFIRM, GestureId.FIST, 0)), m.events)
    }

    @Test fun inputGapDoesNotCompleteAnOldStaticWindow() {
        val m = Input()
        m.hold(GestureId.FIST, 6)
        m.now += 500
        m.hold(GestureId.FIST, 6)
        assertTrue(m.events.isEmpty())
        m.hold(GestureId.FIST, 3)
        assertEquals(listOf(Event(GestureAction.CONFIRM, GestureId.FIST, 0)), m.events)
    }

    @Test fun momentaryDifferentPoseDoesNotUnlockAnAlreadyTriggeredStaticGesture() {
        val m = Input(SmParams(cooldownMs = 0, actionGapMs = 0))
        m.hold(GestureId.FIST)
        m.frame(GestureId.VICTORY)
        m.hold(GestureId.FIST)
        m.frame(GestureId.NONE)
        m.hold(GestureId.FIST)
        assertEquals(listOf(Event(GestureAction.CONFIRM, GestureId.FIST, 0)), m.events)
        // 先稳定另一种静态姿势 (五指张开只回调) 才能解锁再触发
        m.hold(GestureId.PALM)
        m.hold(GestureId.FIST)
        assertEquals(listOf(Event(GestureAction.CONFIRM, GestureId.FIST, 0),
            Event(GestureAction.NONE, GestureId.PALM, 0),
            Event(GestureAction.CONFIRM, GestureId.FIST, 0)), m.events)
    }

    @Test fun leavingAfterASwipeRearmsStaticGestureForTheNextAppearance() {
        val m = Input()
        m.hold(GestureId.FLAT, 5)
        repeat(6) { m.y -= 0.05f; m.frame(GestureId.FLAT) }
        // 动态指令刚触发、轨迹已清空就离开，也必须能重新解锁同姿势。
        repeat(10) { if (m.events.isEmpty()) m.frame(GestureId.FLAT) }
        assertEquals(listOf(Event(GestureAction.SWIPE_UP, GestureId.FLAT, 1)), m.events)
        repeat(40) { m.frame(GestureId.NONE, valid = false) }
        m.hold(GestureId.FIST)
        assertEquals(listOf(Event(GestureAction.SWIPE_UP, GestureId.FLAT, 1),
            Event(GestureAction.CONFIRM, GestureId.FIST, 0)), m.events)
    }

    @Test fun movingAfterAStaticCommandCanStillSwipeOnceCooldownEnds() {
        val m = Input()
        m.hold(GestureId.FIST, 50)                                // 锤子 → 确定
        m.hold(GestureId.FLAT, 30)                                 // 切到并拢, 等全局间隔过去
        repeat(6) { m.y -= 0.05f; m.frame(GestureId.FLAT) }        // 上挥
        m.hold(GestureId.FLAT, 60)
        assertEquals(listOf(Event(GestureAction.CONFIRM, GestureId.FIST, 0),
            Event(GestureAction.SWIPE_UP, GestureId.FLAT, 1)), m.events)
    }

    private fun actionDir(action: GestureAction): Int = when (action) {
        GestureAction.SWIPE_UP -> 1
        GestureAction.SWIPE_DOWN -> 2
        GestureAction.SWIPE_LEFT -> 3
        else -> 4
    }
}
