package com.rk3588.gesturelib

import org.junit.Assert.*
import org.junit.Test

class FrameLayoutTest {
    @Test fun packedSizesAndInvalidDimensions() {
        for (format in listOf(FrameFormat.NV21, FrameFormat.NV12, FrameFormat.I420)) {
            assertEquals(460800, FrameLayout.requiredBytes(640, 480, format))
            assertNull(FrameLayout.requiredBytes(641, 480, format))
            assertNull(FrameLayout.requiredBytes(640, 481, format))
        }
        assertEquals(18, FrameLayout.requiredBytes(3, 2, FrameFormat.RGB888))
        assertEquals(24, FrameLayout.requiredBytes(3, 2, FrameFormat.RGBA8888))
        for (format in FrameFormat.values()) {
            assertNull(FrameLayout.requiredBytes(0, 480, format))
            assertNull(FrameLayout.requiredBytes(-1, 480, format))
            assertNull(FrameLayout.requiredBytes(Int.MAX_VALUE, Int.MAX_VALUE, format))
        }
    }

    @Test fun paddedAndInterleavedPlanesMayEndWithoutRowPadding() {
        assertEquals(14, FrameLayout.planeBytes(2, 6, 8, 1))
        assertEquals(7, FrameLayout.planeBytes(2, 2, 4, 2))
        assertEquals(3, FrameLayout.planeBytes(1, 2, 4, 2))
        assertNull(FrameLayout.planeBytes(2, 3, 4, 2))
        assertNull(FrameLayout.planeBytes(2, 2, 0, 1))
        assertNull(FrameLayout.planeBytes(Int.MAX_VALUE, 2, Int.MAX_VALUE, 2))
    }

    @Test fun onlyRightAngleRotationsAreAccepted() {
        listOf(0, 90, 180, 270).forEach { assertTrue(FrameLayout.validRotation(it)) }
        listOf(-90, 45, 360).forEach { assertFalse(FrameLayout.validRotation(it)) }
    }
}
