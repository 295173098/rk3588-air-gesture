package com.rk3588.gesturelib

import org.junit.Assert.assertEquals
import org.junit.Test

class HorizontalSwipeDetectorTest {
    @Test fun triggersImmediatelyInBothDirectionsAndClearsConsumedPoints() {
        val detector = HorizontalSwipeDetector(300L, 250f)
        assertEquals(0, detector.update(400f, 100f, 0))
        assertEquals(0, detector.update(150f, 100f, 100))
        assertEquals(3, detector.update(149f, 100f, 200))
        assertEquals(0, detector.update(149f, 100f, 210))
        assertEquals(4, detector.update(400f, 100f, 220))
    }

    @Test fun comparesWithOldestPointInsideInclusive300msWindow() {
        val detector = HorizontalSwipeDetector(300L, 250f)
        detector.update(0f, 100f, 0)
        detector.update(100f, 100f, 100)
        assertEquals(0, detector.update(260f, 100f, 301))
        assertEquals(4, detector.update(351f, 100f, 400))
    }

    @Test fun verticalMovementAndResetDoNotProduceHorizontalSwipe() {
        val detector = HorizontalSwipeDetector(300L, 250f)
        detector.update(100f, 0f, 0)
        assertEquals(0, detector.update(100f, 500f, 100))
        detector.reset()
        assertEquals(0, detector.update(500f, 500f, 200))
    }
}
