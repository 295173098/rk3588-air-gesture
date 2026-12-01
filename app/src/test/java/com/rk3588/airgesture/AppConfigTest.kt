package com.rk3588.airgesture

import com.rk3588.airgesture.config.AppConfig
import com.rk3588.airgesture.config.createAppGestureTuning
import org.junit.Assert.*
import org.junit.Test

class AppConfigTest {
    @Test fun applicationConfigurationReachesAllLibraryLayers() {
        val tuning = createAppGestureTuning()
        assertEquals(AppConfig.PALM_DETECTION_SCORE_THRESHOLD, tuning.npu.palmScoreThreshold, 0f)
        assertEquals(AppConfig.SWIPE_PENDING_MAX_MS, tuning.stateMachine.swipePendingMaxMs)
        assertEquals(AppConfig.FRAME_INPUT_RESET_GAP_MS, tuning.pipeline.resetGapMs)
        assertEquals(AppConfig.ROOT_COMMAND_TIMEOUT_MS, tuning.actions.rootCommandTimeoutMs)
    }

    @Test fun applicationKeepsEarlyPalmBoxDrawingEnabled() {
        val tuning = createAppGestureTuning()
        assertEquals(0f, tuning.pipeline.boxLandmarkScoreThreshold, 0f)
        assertTrue(tuning.npu.gestureScoreThreshold > tuning.pipeline.boxLandmarkScoreThreshold)
    }
}
