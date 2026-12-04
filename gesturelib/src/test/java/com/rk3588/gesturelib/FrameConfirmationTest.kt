package com.rk3588.gesturelib

import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class FrameConfirmationTest {
    private val frames = mutableListOf<FrameResult>()
    private val listener = object : GestureListener {
        override fun onFrame(result: FrameResult) { frames.add(result) }
    }
    private var time = 0L

    @Before fun setup() { GestureEngine.setOnGestureListener(listener) }
    @After fun cleanup() {
        GestureEngine.setOnGestureListener(null)
        RecognitionState.clear()
    }

    private fun frame(gesture: Int) {
        val out = FloatArray(74)
        out[RknnBridge.OUT_GESTURE] = gesture.toFloat()
        out[RknnBridge.OUT_SCORE] = 0.9f
        out[RknnBridge.OUT_LM] = time.toFloat()
        GestureEngine.notifyFrame(out, 640, 480, time++)
    }

    @Test fun waitsForThreeFramesAndUsesLatestDataWithoutRepeating() {
        repeat(2) { frame(GestureId.PALM) }
        assertTrue(frames.isEmpty())
        assertEquals(1L, RecognitionState.latest!!.timestampMs)
        frame(GestureId.PALM)
        assertEquals(1, frames.size)
        assertEquals(2L, frames.single().timestampMs)
        assertEquals(2f, frames.single().landmarks[0], 0f)
        repeat(20) { frame(GestureId.PALM) }
        assertEquals(1, frames.size)
    }

    @Test fun flickerRestartsCountingAndDoesNotRepeatConfirmedPose() {
        repeat(3) { frame(GestureId.PALM) }
        repeat(2) { frame(GestureId.FIST) }
        repeat(3) { frame(GestureId.PALM) }
        assertEquals(listOf(GestureId.PALM), frames.map { it.gesture })
        repeat(2) { frame(GestureId.FIST) }
        assertEquals(1, frames.size)
        frame(GestureId.FIST)
        repeat(3) { frame(GestureId.NONE) }
        assertEquals(listOf(GestureId.PALM, GestureId.FIST, GestureId.NONE), frames.map { it.gesture })
    }

    @Test fun sessionResetAndListenerReplacementRequireFreshConfirmation() {
        repeat(2) { frame(GestureId.PALM) }
        GestureEngine.resetFrameConfirmation()
        repeat(2) { frame(GestureId.PALM) }
        assertTrue(frames.isEmpty())
        frame(GestureId.PALM)
        GestureEngine.setOnGestureListener(listener)
        repeat(2) { frame(GestureId.PALM) }
        assertEquals(1, frames.size)
        frame(GestureId.PALM)
        assertEquals(2, frames.size)
    }
}
