package com.rk3588.airgesture

import org.junit.Assert.assertEquals
import org.junit.Test

class CameraFrameRotationTest {
    @Test fun backCameraCompensatesDisplayRotation() {
        val displays = listOf(0, 90, 180, 270)
        val expected = listOf(90, 0, 270, 180)
        displays.forEachIndexed { i, display ->
            assertEquals(expected[i], cameraFrameRotation(90, display, false))
        }
    }

    @Test fun frontCameraKeepsMirroringSeparateFromRawRotation() {
        val displays = listOf(0, 90, 180, 270)
        val expected = listOf(270, 0, 90, 180)
        displays.forEachIndexed { i, display ->
            assertEquals(expected[i], cameraFrameRotation(270, display, true))
        }
    }

    @Test fun externalCameraWithZeroSensorOrientationUsesDisplayCompensation() {
        assertEquals(0, cameraFrameRotation(0, 0, false))
        assertEquals(270, cameraFrameRotation(0, 90, false))
        assertEquals(180, cameraFrameRotation(0, 180, false))
        assertEquals(90, cameraFrameRotation(0, 270, false))
    }
}
