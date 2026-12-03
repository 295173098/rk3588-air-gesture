package com.rk3588.gesturelib

import org.junit.Assert.*
import org.junit.Test

/** 静态姿势必须稳定，移动时优先识别动态指令。 */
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

    private val poses = listOf(GestureId.FIST to GestureAction.CONFIRM, GestureId.VICTORY to GestureAction.BACK)

    @Test fun staticPoseRequiresBothEnoughFramesAndStableDuration() {
        for ((g, action) in poses) {
            val m = Input()
            val frames = if (g == GestureId.FIST) m.p.fistConfirmMin else m.p.victoryConfirmMin
            m.hold(g, frames, dt = 10)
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

    @Test fun allPosesCanSwipeWithoutEmittingStaticCommandsAfterStopping() {
        for (g in listOf(GestureId.PALM, GestureId.FIST, GestureId.VICTORY)) {
            for ((dx, dy, action) in listOf(
                Triple(0f, -0.05f, GestureAction.SWIPE_UP),
                Triple(0f, 0.05f, GestureAction.SWIPE_DOWN),
                Triple(-0.05f, 0f, GestureAction.SWIPE_LEFT),
                Triple(0.05f, 0f, GestureAction.SWIPE_RIGHT))) {
                val m = Input().apply {
                    frame(g)
                    repeat(6) { x += dx; y += dy; frame(g) }
                    hold(g, 60)
                }
                assertEquals("pose=$g action=$action", listOf(Event(action, GestureId.PALM, actionDir(action))), m.events)
            }
        }
    }

    @Test fun poseChangesDuringMotionDoNotInterruptTheSwipe() {
        val m = Input()
        m.frame(GestureId.PALM)
        for (g in listOf(GestureId.PALM, GestureId.FIST, GestureId.FIST,
            GestureId.VICTORY, GestureId.VICTORY, GestureId.VICTORY)) {
            m.y -= 0.05f; m.frame(g)
        }
        m.hold(GestureId.VICTORY, 60)
        assertEquals(listOf(Event(GestureAction.SWIPE_UP, GestureId.PALM, 1)), m.events)
    }

    @Test fun oscillationWithAClosedHandUsesWaveInsteadOfConfirm() {
        val m = Input()
        m.frame(GestureId.FIST)
        repeat(4) { segment ->
            val step = if (segment % 2 == 0) -0.02f else 0.02f
            repeat(4) { m.x += step; m.frame(GestureId.FIST) }
        }
        m.hold(GestureId.FIST, 60)
        assertEquals(listOf(Event(GestureAction.NONE, GestureId.WAVE, 0)), m.events)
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
        m.hold(GestureId.PALM)
        m.hold(GestureId.FIST)
        assertEquals(2, m.events.size)
    }

    @Test fun leavingAfterASwipeRearmsStaticGestureForTheNextAppearance() {
        val m = Input()
        m.frame(GestureId.FIST)
        repeat(6) { m.y -= 0.05f; m.frame(GestureId.FIST) }
        // 动态指令刚触发、轨迹已清空就离开，也必须能重新解锁同姿势。
        repeat(10) { if (m.events.isEmpty()) m.frame(GestureId.FIST) }
        assertEquals(listOf(Event(GestureAction.SWIPE_UP, GestureId.PALM, 1)), m.events)
        repeat(40) { m.frame(GestureId.NONE, valid = false) }
        m.hold(GestureId.FIST)
        assertEquals(listOf(Event(GestureAction.SWIPE_UP, GestureId.PALM, 1),
            Event(GestureAction.CONFIRM, GestureId.FIST, 0)), m.events)
    }

    @Test fun movingAfterAStaticCommandCanStillSwipeOnceCooldownEnds() {
        val m = Input()
        m.hold(GestureId.FIST, 50)
        repeat(6) { m.y -= 0.05f; m.frame(GestureId.FIST) }
        m.hold(GestureId.FIST, 60)
        assertEquals(listOf(Event(GestureAction.CONFIRM, GestureId.FIST, 0),
            Event(GestureAction.SWIPE_UP, GestureId.PALM, 1)), m.events)
    }

    private fun actionDir(action: GestureAction): Int = when (action) {
        GestureAction.SWIPE_UP -> 1
        GestureAction.SWIPE_DOWN -> 2
        GestureAction.SWIPE_LEFT -> 3
        else -> 4
    }
}
