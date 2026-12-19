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
        assertEquals(AppConfig.SWIPE_MIN_SPEED_RATIO_PER_SECOND, tuning.stateMachine.swipeMinSpeed, 0f)
        assertEquals(AppConfig.SWIPE_SAMPLE_WINDOW_MS, tuning.stateMachine.swipeWindowMs)
        assertEquals(AppConfig.SWIPE_MIN_SAMPLE_DURATION_MS, tuning.stateMachine.swipeMinDurationMs)
        assertEquals(AppConfig.SWIPE_MIN_MOVE_INTERVALS, tuning.stateMachine.swipeMinMoveIntervals)
        assertEquals(AppConfig.SWIPE_DIRECTION_CONSISTENCY, tuning.stateMachine.swipeDirectionConsistency, 0f)
        assertEquals(AppConfig.STATIC_GESTURE_STABLE_MIN_MS, tuning.stateMachine.staticStableMinMs)
        assertEquals(AppConfig.STATIC_GESTURE_MAX_DISPLACEMENT_RATIO, tuning.stateMachine.staticMaxDisplacement, 0f)
        assertEquals(AppConfig.STATIC_GESTURE_FLICKER_MAX_FRAMES, tuning.stateMachine.staticFlickerMaxFrames)
        assertEquals(AppConfig.VICTORY_CURL_RATIO, tuning.npu.victoryCurlRatio, 0f)
        assertEquals(AppConfig.THUMB_EXTENDED_RATIO, tuning.npu.thumbExtendedRatio, 0f)
        assertEquals(AppConfig.FIST_CURL_RATIO, tuning.npu.fistCurlRatio, 0f)
        assertEquals(AppConfig.THUMB_FOLDED_RATIO, tuning.npu.thumbFoldedRatio, 0f)
        assertEquals(AppConfig.FINGER_SPREAD_RATIO, tuning.npu.fingerSpreadRatio, 0f)
        assertEquals(AppConfig.ZOOM_OPEN_MIN_RATIO, tuning.npu.zoomOpenMinRatio, 0f)
        assertEquals(AppConfig.ZOOM_PINCH_MAX_RATIO, tuning.npu.zoomPinchMaxRatio, 0f)
        assertEquals(AppConfig.POSE_SWITCH_MIN_FRAMES, tuning.stateMachine.poseSwitchMinFrames)
        assertEquals(AppConfig.FRAME_INPUT_RESET_GAP_MS, tuning.pipeline.resetGapMs)
        assertEquals(AppConfig.HORIZONTAL_SWIPE_WINDOW_MS, tuning.pipeline.horizontalSwipeWindowMs)
        assertEquals(AppConfig.HORIZONTAL_SWIPE_DISTANCE_PX, tuning.pipeline.horizontalSwipeDistancePx, 0f)
        assertEquals(AppConfig.ROOT_COMMAND_TIMEOUT_MS, tuning.actions.rootCommandTimeoutMs)
    }

    @Test fun applicationKeepsEarlyPalmBoxDrawingEnabled() {
        val tuning = createAppGestureTuning()
        assertEquals(0f, tuning.pipeline.boxLandmarkScoreThreshold, 0f)
        assertTrue(tuning.npu.gestureScoreThreshold > tuning.pipeline.boxLandmarkScoreThreshold)
    }
}
