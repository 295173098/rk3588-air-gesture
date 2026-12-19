package com.rk3588.gesturelib

import org.junit.Assert.*
import org.junit.Test

class GestureTuningTest {
    @Test fun confidenceConfigurationChangesSingleFrameHandPresence() {
        val original = GestureRuntime.tuning
        val frame = FloatArray(74).apply { this[RknnBridge.OUT_SCORE] = 0.5f }
        try {
            GestureRuntime.configure(original.copy(npu = original.npu.copy(landmarkPresenceThreshold = 0.7f)))
            assertFalse(FrameDetection.from(frame).hasHand)
            GestureRuntime.configure(original.copy(npu = original.npu.copy(landmarkPresenceThreshold = 0.4f)))
            assertTrue(FrameDetection.from(frame).hasHand)
        } finally { GestureRuntime.configure(original) }
    }

    @Test fun invalidSettingsDoNotReplaceCurrentConfiguration() {
        val original = GestureRuntime.tuning
        for (invalid in listOf(
            original.copy(npu = original.npu.copy(heartbeatIntervalFrames = 0)),
            original.copy(npu = original.npu.copy(palmScoreThreshold = Float.NaN)),
            original.copy(npu = original.npu.copy(palmScoreThreshold = 1.1f)),
            original.copy(pipeline = original.pipeline.copy(resetGapMs = 0)),
            original.copy(stateMachine = original.stateMachine.copy(confirmFrames = 0)),
            original.copy(stateMachine = original.stateMachine.copy(swipeMinSpeed = Float.NaN)),
            original.copy(stateMachine = original.stateMachine.copy(swipeMinSpeed = 0f)),
            original.copy(stateMachine = original.stateMachine.copy(swipeMinDurationMs = 0)),
            original.copy(stateMachine = original.stateMachine.copy(swipeMinDurationMs = 181)),
            original.copy(stateMachine = original.stateMachine.copy(swipeMinMoveIntervals = 1)),
            original.copy(stateMachine = original.stateMachine.copy(swipeDirectionConsistency = 1.1f)),
            original.copy(stateMachine = original.stateMachine.copy(staticStableMinMs = 0)),
            original.copy(stateMachine = original.stateMachine.copy(staticMaxDisplacement = 0f)),
            original.copy(stateMachine = original.stateMachine.copy(staticMaxDisplacement = Float.NaN)),
            original.copy(stateMachine = original.stateMachine.copy(staticMaxDisplacement = 1.1f)),
            original.copy(stateMachine = original.stateMachine.copy(staticFlickerMaxFrames = -1)),
            original.copy(npu = original.npu.copy(victoryCurlRatio = 0f)),
            original.copy(npu = original.npu.copy(victoryCurlRatio = 1.1f)),
            original.copy(npu = original.npu.copy(fistCurlRatio = 0f)),
            original.copy(npu = original.npu.copy(fistCurlRatio = 2.5f)),
            original.copy(npu = original.npu.copy(thumbFoldedRatio = 0f)),
            original.copy(npu = original.npu.copy(thumbFoldedRatio = 1.1f)),
            original.copy(npu = original.npu.copy(zoomPinchMaxRatio = 0f)),
            original.copy(npu = original.npu.copy(zoomOpenMinRatio = 0.3f)),
            original.copy(npu = original.npu.copy(zoomOpenMinRatio = Float.NaN)),
            original.copy(actions = original.actions.copy(rootCommandTimeoutMs = 0))
        )) {
            try {
                GestureRuntime.configure(invalid)
                fail("Invalid configuration must be rejected")
            } catch (_: IllegalArgumentException) {}
            assertSame(original, GestureRuntime.tuning)
        }
    }

    /** 调参数组长度必须与 native NPU_TUNING_COUNT 一致, 否则 nativeConfigure 返回 -50。 */
    @Test fun nativeTuningArrayMatchesProtocolLength() {
        val tuning = NpuParams(zoomOpenMinRatio = 1.25f, zoomPinchMaxRatio = 0.21f)
        val values = tuning.toNativeArray()
        assertEquals(NPU_TUNING_COUNT, values.size)
        assertEquals(tuning.zoomOpenMinRatio, values[20], 0f)
        assertEquals(tuning.zoomPinchMaxRatio, values[21], 0f)
    }

    @Test fun earlyPalmDrawingAndClassificationUseIndependentThresholds() {
        val tuning = GestureTuning().copy(
            npu = NpuParams(gestureScoreThreshold = 0.8f),
            pipeline = PipelineParams(boxLandmarkScoreThreshold = 0f))
        tuning.validate()
        assertEquals(0f, tuning.pipeline.boxLandmarkScoreThreshold, 0f)
        assertEquals(0.8f, tuning.npu.gestureScoreThreshold, 0f)
    }
}
