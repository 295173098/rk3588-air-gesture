package com.rk3588.gesturelib

import org.junit.Assert.*
import org.junit.Test

/** 直接注入掌心轨迹，隔离分类器误差，验证速度和距离联合判定。 */
class SwipeMotionTest {
    private class Motion(val p: SmParams = SmParams()) {
        val events = mutableListOf<GestureAction>()
        val traces = mutableListOf<String>()
        val sm = GestureStateMachine({ action, _, _ -> events.add(action) }) { p }.also {
            it.debugTrace = { message -> traces.add(message) }
        }
        var t = 0L
        var x = 0.5f
        var y = 0.5f
        fun frame(dt: Long = 33L, valid: Boolean = true, gesture: Int = GestureId.FLAT) {
            sm.update(gesture, valid, x, y, t)
            t += dt
        }
        fun hold(ms: Long = 400L, dt: Long = 33L) { repeat((ms / dt).toInt()) { frame(dt) } }
        fun move(dx: Float, dy: Float, frames: Int, dt: Long = 33L) {
            val fromX = x; val fromY = y
            repeat(frames) { i ->
                x = fromX + dx * (i + 1) / frames
                y = fromY + dy * (i + 1) / frames
                frame(dt)
            }
        }
    }

    @Test fun sameDistanceOnlyFastMotionTriggersInAllFourDirections() {
        val directions = listOf(
            Triple(0f, -0.28f, GestureAction.SWIPE_UP),
            Triple(0f, 0.28f, GestureAction.SWIPE_DOWN),
            Triple(-0.28f, 0f, GestureAction.SWIPE_LEFT),
            Triple(0.28f, 0f, GestureAction.SWIPE_RIGHT))
        for ((dx, dy, action) in directions) {
            val fast = Motion().apply { hold(); move(dx, dy, 6); hold() }
            assertEquals(listOf(action), fast.events)
            // 0.28 / 1.32s，距离足够但速度太慢；停住后也不补触发。
            val slow = Motion().apply { hold(); move(dx, dy, 40); hold(1600) }
            assertTrue("slow $action: ${slow.events}", slow.events.isEmpty())
        }
    }

    @Test fun speedThresholdIsIndependentFromDistanceThreshold() {
        // 相同轨迹在不同速度阈值下，只有门槛较低的实例触发。
        val allow = Motion(SmParams(swipeMinSpeed = 0.6f)).apply {
            hold(); move(0f, -0.28f, 10); hold()
        }
        val deny = Motion(SmParams(swipeMinSpeed = 1.3f)).apply {
            hold(); move(0f, -0.28f, 10); hold()
        }
        assertEquals(listOf(GestureAction.SWIPE_UP), allow.events)
        assertTrue(deny.events.isEmpty())
    }

    @Test fun fastButShortMovementDoesNotTrigger() {
        val m = Motion().apply { hold(); move(0f, -0.10f, 2); hold(1400) }
        assertTrue(m.events.isEmpty())
    }

    @Test fun isolatedCoordinateJumpDoesNotBecomeAFastStroke() {
        val m = Motion().apply {
            hold(); y -= 0.3f; frame(); hold(1600)
        }
        assertTrue(m.events.isEmpty())
        assertFalse(m.traces.any { "pending dir=" in it })
    }

    @Test fun smallPositionJitterDoesNotAccumulateDistance() {
        val m = Motion().apply {
            hold()
            repeat(120) { i -> y = 0.5f + if (i % 2 == 0) 0.015f else -0.015f; frame() }
            hold()
        }
        assertTrue(m.events.isEmpty())
    }

    @Test fun directionConsistencyRejectsFastZigzagEvenWithEnoughNetDistance() {
        // 本用例考察同向性, 与测速窗口取值无关, 沿用旧窗口参数
        fun zigzag(consistency: Float) = Motion(SmParams(
            swipeWindowMs = 220L, swipeMinDurationMs = 180L,
            swipeDirectionConsistency = consistency
        )).apply {
            hold()
            // 总净位移0.30/198ms，速度和距离足够，但运动中大幅往返。
            for (position in listOf(0.52f, 0.34f, 0.46f, 0.3f, 0.44f, 0.28f, 0.22f)) {
                y = position; frame()
            }
            hold()
        }
        assertTrue(zigzag(0.8f).events.isEmpty())
        assertEquals(listOf(GestureAction.SWIPE_UP), zigzag(0.3f).events)
    }

    @Test fun transientClassifierDropoutStillTracksTheFastStroke() {
        val m = Motion().apply {
            hold()
            repeat(6) { y -= 0.05f; frame(gesture = GestureId.NONE) }
            hold()
        }
        assertEquals(listOf(GestureAction.SWIPE_UP), m.events)
    }

    @Test fun irregularFrameTimesStillMeasureRealSpeed() {
        for (dt in listOf(16L, 33L, 66L)) {
            val m = Motion().apply {
                hold()
                // 同样在约200ms内移动0.28，模拟15/30/60fps。
                move(0f, -0.28f, (200 / dt).toInt(), dt)
                hold()
            }
            assertEquals("dt=$dt", listOf(GestureAction.SWIPE_UP), m.events)
        }
        val m = Motion().apply {
            hold()
            val startT = t
            val startY = y
            for (dt in listOf(20L, 50L, 25L, 45L, 35L, 25L)) {
                t += dt
                y = startY - 0.28f * (t - startT) / 200f
                sm.update(GestureId.FLAT, true, x, y, t)
            }
            t += 33
            hold()
        }
        assertEquals(listOf(GestureAction.SWIPE_UP), m.events)
    }

    @Test fun duplicateAndOutOfOrderFramesCannotContributeMotionSamples() {
        val m = Motion().apply {
            hold()
            sm.update(GestureId.FLAT, true, x, 0.35f, t - 33)
            sm.update(GestureId.FLAT, true, x, 0.20f, t - 66)
            hold(1400)
        }
        assertTrue(m.events.isEmpty())
    }

    @Test fun longTrackingGapDoesNotConnectUnrelatedPositions() {
        val m = Motion().apply {
            hold()
            repeat(12) { frame(valid = false) }
            y = 0.2f
            hold(1600)
        }
        assertTrue(m.events.isEmpty())
    }

    @Test fun quickReturnConfirmsOriginalDirectionOnlyOnce() {
        val m = Motion().apply {
            hold(); move(0f, -0.28f, 6)
            // 第一帧回手即返回起点；已验证的快摆仍应触发挥出方向。
            y = 0.5f; frame(); hold(1600)
        }
        assertEquals(listOf(GestureAction.SWIPE_UP), m.events)
    }

    @Test fun movementDuringCooldownIsDiscardedRatherThanReplayed() {
        val m = Motion().apply {
            hold(); move(0f, -0.28f, 6); hold(200)
            move(0f, 0.28f, 6)
            hold(1600)
        }
        assertEquals(listOf(GestureAction.SWIPE_UP), m.events)
        m.move(0f, 0.28f, 6); m.hold()
        assertEquals(listOf(GestureAction.SWIPE_UP, GestureAction.SWIPE_DOWN), m.events)
    }

    @Test fun slowApproachDoesNotDiluteAFollowingFastStroke() {
        val m = Motion().apply {
            hold(); move(0f, -0.12f, 25)
            move(0f, -0.28f, 6); hold()
        }
        assertEquals(listOf(GestureAction.SWIPE_UP), m.events)
    }

    @Test fun pendingMotionExpiresWithoutExtendingDeadlineOnReturn() {
        val m = Motion(SmParams(swipePendingMaxMs = 100L)).apply {
            hold(); move(0f, -0.28f, 6); hold(1600)
        }
        assertTrue(m.events.isEmpty())
        assertTrue(m.traces.any { "pending TIMEOUT" in it })
    }
}
