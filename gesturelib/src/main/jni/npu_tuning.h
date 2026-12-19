#pragma once
#include <stddef.h>
#include <float.h>

// Values arrive from AppConfig through NpuParams; no duplicate native tuning defaults.
struct NpuTuning {
    float palmScoreThreshold{};
    float palmNmsThreshold{};
    float palmScoreClip{};
    float landmarkPresenceThreshold{};
    float gestureScoreThreshold{};
    int trackingMaxMissFrames{};
    float palmRoiScale{};
    float palmRoiShiftY{};
    float trackingRoiScale{};
    float trackingRoiShiftY{};
    float fingerExtendedRatio{};
    float thumbExtendedRatio{};
    float victoryCurlRatio{};
    float fistCurlRatio{};
    float thumbFoldedRatio{};
    float fingerSpreadRatio{};
    float minPalmLengthPx{};
    int maxPalmCandidates{};
    float timingEmaAlpha{};
    int heartbeatIntervalFrames{};
    float zoomOpenMinRatio{};
    float zoomPinchMaxRatio{};
};

// 配置数组长度：必须与 GestureTuning.kt 的 NpuParams.toNativeArray() 元素数一致。
constexpr size_t NPU_TUNING_COUNT = 22u;

inline bool read_npu_tuning(const float* values, size_t size, NpuTuning& result) {
    if (!values || size != NPU_TUNING_COUNT) return false;
    for (size_t i = 0; i < size; ++i) if (!(values[i] >= -FLT_MAX && values[i] <= FLT_MAX)) return false;
    result.palmScoreThreshold = values[0];
    result.palmNmsThreshold = values[1];
    result.palmScoreClip = values[2];
    result.landmarkPresenceThreshold = values[3];
    result.gestureScoreThreshold = values[4];
    if (values[5] < 1 || values[5] > 1000000 || static_cast<float>(static_cast<int>(values[5])) != values[5]) return false;
    result.trackingMaxMissFrames = static_cast<int>(values[5]);
    result.palmRoiScale = values[6];
    result.palmRoiShiftY = values[7];
    result.trackingRoiScale = values[8];
    result.trackingRoiShiftY = values[9];
    result.fingerExtendedRatio = values[10];
    result.thumbExtendedRatio = values[11];
    result.victoryCurlRatio = values[12];
    result.minPalmLengthPx = values[13];
    if (values[14] < 1 || values[14] > 1000000 || static_cast<float>(static_cast<int>(values[14])) != values[14]) return false;
    result.maxPalmCandidates = static_cast<int>(values[14]);
    result.timingEmaAlpha = values[15];
    if (values[16] < 1 || values[16] > 1000000 || static_cast<float>(static_cast<int>(values[16])) != values[16]) return false;
    result.heartbeatIntervalFrames = static_cast<int>(values[16]);
    result.fingerSpreadRatio = values[17];
    result.fistCurlRatio = values[18];
    result.thumbFoldedRatio = values[19];
    result.zoomOpenMinRatio = values[20];
    result.zoomPinchMaxRatio = values[21];
    auto probability = [](float v) { return v >= 0.f && v <= 1.f; };
    return probability(result.palmScoreThreshold) && probability(result.palmNmsThreshold)
        && probability(result.landmarkPresenceThreshold) && probability(result.gestureScoreThreshold)
        && result.palmScoreClip > 0.f && result.palmRoiScale > 0.f && result.trackingRoiScale > 0.f
        && result.fingerExtendedRatio > 0.f && result.thumbExtendedRatio > 0.f
        && result.victoryCurlRatio > 0.f && probability(result.victoryCurlRatio)
        && result.fistCurlRatio > 0.f && result.fistCurlRatio <= 2.f
        && result.thumbFoldedRatio > 0.f && probability(result.thumbFoldedRatio)
        && result.fingerSpreadRatio > 0.f && probability(result.fingerSpreadRatio)
        && result.zoomPinchMaxRatio > 0.f && result.zoomPinchMaxRatio < result.zoomOpenMinRatio
        && result.minPalmLengthPx > 0.f && result.timingEmaAlpha > 0.f && probability(result.timingEmaAlpha);
}
