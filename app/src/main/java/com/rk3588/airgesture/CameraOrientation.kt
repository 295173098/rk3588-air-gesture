package com.rk3588.airgesture

/** Raw preview byte[] rotation. Camera1 display orientation does not rotate these bytes. */
internal fun cameraFrameRotation(sensorDegrees: Int, displayDegrees: Int, front: Boolean): Int =
    (sensorDegrees + (if (front) displayDegrees else -displayDegrees) + 360) % 360

/** Camera1 already mirrors its front preview surface; compensate only for display. */
internal fun cameraDisplayRotation(sensorDegrees: Int, displayDegrees: Int, front: Boolean): Int {
    val rotation = cameraFrameRotation(sensorDegrees, displayDegrees, front)
    return if (front) (360 - rotation) % 360 else rotation
}
