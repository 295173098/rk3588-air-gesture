package com.rk3588.gesturelib.sim

import com.rk3588.gesturelib.GestureId
import com.rk3588.gesturelib.GestureRuntime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot
import kotlin.random.Random

/**
 * 锤子(拳头)分类回归: 真机反馈"剪刀/布手指形状对就能识别, 锤子要晃几下"。
 * 根因是拇指尖距腕常超过 1 倍掌长 (拇指搭在食指/中指上), 旧判定据此认为外张。
 */
class FistClassifierTest {
    private val imgW = 640
    private val imgH = 480

    @Test
    fun fistWithThumbRestingOnFingersIsRecognized() {
        val hand = SimHand(imgW, imgH)
        val wristX = 320f
        val wristY = 360f
        val palmLen = 90f
        val lm = hand.landmarks(
            SimHand.Pose(wristX, wristY, -90f, palmLen).fist(),
            Random(7), sigmaPx = 0f
        )
        // 覆盖拇指链 (1=CMC 2=MCP 3=IP 4=TIP): 拇指横搭在食指/中指近节,
        // 指尖约在腕上方 1.3 倍掌长处 —— 旧判定会认为拇指外张而否掉拳头。
        fun setPoint(i: Int, x: Float, y: Float) {
            lm[3 * i] = x / imgW
            lm[3 * i + 1] = y / imgH
            lm[3 * i + 2] = 0f
        }
        setPoint(1, 310f, 305f)
        setPoint(2, 305f, 280f)
        setPoint(3, 300f, 260f)
        setPoint(4, 297f, 246f)

        val palm = hypot(lm[3 * 9] * imgW - wristX, lm[3 * 9 + 1] * imgH - wristY)
        val thumbReach = hypot(297f - wristX, 246f - wristY)
        assertTrue(
            "测试姿势的拇指尖应超过旧判定阈值 (reach=$thumbReach palm=$palm)",
            thumbReach > palm * GestureRuntime.tuning.npu.thumbExtendedRatio
        )

        assertEquals(GestureId.FIST, SimClassifier.classify(lm, imgW, imgH))
    }

    @Test
    fun otherPosesAreNotClassifiedAsFist() {
        val hand = SimHand(imgW, imgH)
        val rnd = Random(11)
        val base = SimHand.Pose(320f, 360f, -90f, 90f)
        assertEquals(GestureId.PALM,
            SimClassifier.classify(hand.landmarks(base.palm(), rnd, 0f), imgW, imgH))
        assertEquals(GestureId.VICTORY,
            SimClassifier.classify(hand.landmarks(base.victory(), rnd, 0f), imgW, imgH))
        assertEquals(GestureId.FLAT,
            SimClassifier.classify(hand.landmarks(base.flat(), rnd, 0f), imgW, imgH))
    }
}
