package com.rk3588.airgesture.config

import com.rk3588.gesturelib.ActionParams
import com.rk3588.gesturelib.GestureTuning
import com.rk3588.gesturelib.NpuParams
import com.rk3588.gesturelib.PipelineParams
import com.rk3588.gesturelib.SmParams
import com.rk3588.gesturelib.validate

/** 将 AppConfig 常量映射为库配置；本应用调参只修改 AppConfig。 */
internal fun createAppGestureTuning(): GestureTuning {
    require(AppConfig.UI_PREVIEW_REFRESH_MS > 0 && AppConfig.UI_STATUS_REFRESH_EVERY_TICKS > 0)
    require(AppConfig.UI_WAITING_FRAME_TIMEOUT_MS > 0 && AppConfig.UI_LOG_MAX_LINES > 0)
    require(AppConfig.IMAGE_ANALYSIS_MAX_SIDE_PX > 0 && AppConfig.CAMERA_CALLBACK_BUFFER_COUNT > 0)
    require(AppConfig.CAMERA_PREFERRED_WIDTH_PX > 0 && AppConfig.CAMERA_PREFERRED_WIDTH_PX % 2 == 0)
    require(AppConfig.CAMERA_PREFERRED_HEIGHT_PX > 0 && AppConfig.CAMERA_PREFERRED_HEIGHT_PX % 2 == 0)
    require(AppConfig.CAMERA_FALLBACK_MAX_WIDTH_PX > 0 && AppConfig.CAMERA_FALLBACK_MAX_HEIGHT_PX > 0)
    return GestureTuning(
        stateMachine = SmParams(
            confirmFrames = AppConfig.CONFIRM_FRAMES,
            fistConfirmMin = AppConfig.FIST_CONFIRM_MIN_FRAMES,
            victoryConfirmMin = AppConfig.VICTORY_CONFIRM_MIN_FRAMES,
            poseSwitchMinFrames = AppConfig.POSE_SWITCH_MIN_FRAMES,
            cooldownMs = AppConfig.ACTION_COOLDOWN_MS,
            actionGapMs = AppConfig.ACTION_GAP_MS,
            swipeThreshold = AppConfig.SWIPE_DISPLACEMENT_THRESHOLD,
            swipeWindowMs = AppConfig.SWIPE_SAMPLE_WINDOW_MS,
            swipeStopConfirmMs = AppConfig.SWIPE_STOP_CONFIRM_MS,
            swipeReversalRatio = AppConfig.SWIPE_REVERSAL_RATIO,
            moveEps = AppConfig.PALM_MOVE_EPSILON,
            absentClearMs = AppConfig.HAND_ABSENT_CLEAR_MS,
            waveWindowMs = AppConfig.WAVE_HISTORY_WINDOW_MS,
            waveSwingMin = AppConfig.WAVE_SWING_MIN_RATIO,
            waveMinSwings = AppConfig.WAVE_MIN_REVERSALS,
            waveCooldownMs = AppConfig.WAVE_COOLDOWN_MS,
            swipePendingMaxMs = AppConfig.SWIPE_PENDING_MAX_MS,
            swipeRefractoryMs = AppConfig.SWIPE_REFRACTORY_MS,
            trajectoryStaleMs = AppConfig.PALM_TRAJECTORY_STALE_MS,
            swipeMinSpeed = AppConfig.SWIPE_MIN_SPEED_RATIO_PER_SECOND,
            swipeMinDurationMs = AppConfig.SWIPE_MIN_SAMPLE_DURATION_MS,
            swipeMinMoveIntervals = AppConfig.SWIPE_MIN_MOVE_INTERVALS,
            swipeDirectionConsistency = AppConfig.SWIPE_DIRECTION_CONSISTENCY,
            staticStableMinMs = AppConfig.STATIC_GESTURE_STABLE_MIN_MS,
            staticMaxDisplacement = AppConfig.STATIC_GESTURE_MAX_DISPLACEMENT_RATIO,
            staticFlickerMaxFrames = AppConfig.STATIC_GESTURE_FLICKER_MAX_FRAMES
        ),
        npu = NpuParams(
            palmScoreThreshold = AppConfig.PALM_DETECTION_SCORE_THRESHOLD,
            palmNmsThreshold = AppConfig.PALM_NMS_IOU_THRESHOLD,
            palmScoreClip = AppConfig.PALM_SCORE_CLIP,
            landmarkPresenceThreshold = AppConfig.LANDMARK_PRESENCE_THRESHOLD,
            gestureScoreThreshold = AppConfig.GESTURE_CLASSIFY_SCORE_THRESHOLD,
            trackingMaxMissFrames = AppConfig.TRACKING_MAX_MISSED_FRAMES,
            palmRoiScale = AppConfig.PALM_ROI_SCALE,
            palmRoiShiftY = AppConfig.PALM_ROI_SHIFT_Y,
            trackingRoiScale = AppConfig.TRACKING_ROI_SCALE,
            trackingRoiShiftY = AppConfig.TRACKING_ROI_SHIFT_Y,
            fingerExtendedRatio = AppConfig.FINGER_EXTENDED_RATIO,
            thumbExtendedRatio = AppConfig.THUMB_EXTENDED_RATIO,
            victoryCurlRatio = AppConfig.VICTORY_CURL_RATIO,
            fistCurlRatio = AppConfig.FIST_CURL_RATIO,
            thumbFoldedRatio = AppConfig.THUMB_FOLDED_RATIO,
            fingerSpreadRatio = AppConfig.FINGER_SPREAD_RATIO,
            zoomOpenMinRatio = AppConfig.ZOOM_OPEN_MIN_RATIO,
            zoomPinchMaxRatio = AppConfig.ZOOM_PINCH_MAX_RATIO,
            minPalmLengthPx = AppConfig.MIN_CLASSIFY_PALM_LENGTH_PX,
            maxPalmCandidates = AppConfig.PALM_NMS_MAX_CANDIDATES,
            timingEmaAlpha = AppConfig.INFERENCE_TIME_EMA_ALPHA,
            heartbeatIntervalFrames = AppConfig.NPU_HEARTBEAT_INTERVAL_FRAMES
        ),
        pipeline = PipelineParams(
            resetGapMs = AppConfig.FRAME_INPUT_RESET_GAP_MS,
            minPalmBoxWidth = AppConfig.PALM_BOX_MIN_WIDTH_RATIO,
            boxLandmarkScoreThreshold = AppConfig.PALM_BOX_LANDMARK_SCORE_THRESHOLD,
            horizontalSwipeWindowMs = AppConfig.HORIZONTAL_SWIPE_WINDOW_MS,
            horizontalSwipeDistancePx = AppConfig.HORIZONTAL_SWIPE_DISTANCE_PX
        ),
        actions = ActionParams(
            swipeFromRatio = AppConfig.INJECT_SWIPE_FROM_RATIO,
            swipeToRatio = AppConfig.INJECT_SWIPE_TO_RATIO,
            accessibilitySwipeDurationMs = AppConfig.ACCESSIBILITY_SWIPE_DURATION_MS,
            rootSwipeDurationMs = AppConfig.ROOT_SWIPE_DURATION_MS,
            rootProbeTimeoutMs = AppConfig.ROOT_PROBE_TIMEOUT_MS,
            rootCommandTimeoutMs = AppConfig.ROOT_COMMAND_TIMEOUT_MS,
            accessibilityEventTimeoutMs = AppConfig.ACCESSIBILITY_EVENT_TIMEOUT_MS
        )
    ).also { it.validate() }
}
