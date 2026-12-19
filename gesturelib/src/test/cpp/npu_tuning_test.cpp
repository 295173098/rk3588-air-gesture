#include "../../main/jni/npu_tuning.h"

extern "C" int run_npu_tuning_tests() {
    float values[] = {0.3f, 0.4f, 80.f, 0.45f, 0.55f, 7.f, 2.4f, -0.4f,
                      1.8f, -0.2f, 1.2f, 0.7f, 0.9f, 2.f, 3.f, 0.2f, 30.f, 0.3f,
                      1.0f, 0.6f, 1.10f, 0.30f};
    constexpr size_t count = sizeof(values) / sizeof(values[0]);
    static_assert(count == NPU_TUNING_COUNT, "wrong tuning size");
    NpuTuning tuning;
    if (!read_npu_tuning(values, count, tuning)) return 1;
    if (tuning.palmScoreThreshold != values[0]) return 2;
    if (tuning.palmNmsThreshold != values[1]) return 3;
    if (tuning.palmScoreClip != values[2]) return 4;
    if (tuning.landmarkPresenceThreshold != values[3]) return 5;
    if (tuning.gestureScoreThreshold != values[4]) return 6;
    if (tuning.trackingMaxMissFrames != values[5]) return 7;
    if (tuning.palmRoiScale != values[6]) return 8;
    if (tuning.palmRoiShiftY != values[7]) return 9;
    if (tuning.trackingRoiScale != values[8]) return 10;
    if (tuning.trackingRoiShiftY != values[9]) return 11;
    if (tuning.fingerExtendedRatio != values[10]) return 12;
    if (tuning.thumbExtendedRatio != values[11]) return 13;
    if (tuning.victoryCurlRatio != values[12]) return 18;
    if (tuning.minPalmLengthPx != values[13]) return 14;
    if (tuning.maxPalmCandidates != values[14]) return 15;
    if (tuning.timingEmaAlpha != values[15]) return 16;
    if (tuning.heartbeatIntervalFrames != values[16]) return 17;
    if (tuning.fingerSpreadRatio != values[17]) return 19;
    if (tuning.fistCurlRatio != values[18]) return 31;
    if (tuning.thumbFoldedRatio != values[19]) return 32;
    if (read_npu_tuning(values, 20, tuning) || read_npu_tuning(nullptr, count, tuning)) return 20;
    if (tuning.zoomOpenMinRatio != values[20] || tuning.zoomPinchMaxRatio != values[21]) return 37;
    values[21] = values[20];
    if (read_npu_tuning(values, count, tuning)) return 38;
    values[21] = 0.f;
    if (read_npu_tuning(values, count, tuning)) return 39;
    values[21] = 0.30f;
    values[0] = -0.1f;
    if (read_npu_tuning(values, count, tuning)) return 21;
    values[0] = 0.f; // A zero threshold is legal for debugging.
    if (!read_npu_tuning(values, count, tuning)) return 22;
    values[5] = 0.f;
    if (read_npu_tuning(values, count, tuning)) return 23;
    values[5] = 2.5f;
    if (read_npu_tuning(values, count, tuning)) return 24;
    values[5] = 7.f;
    values[12] = 0.f; // victoryCurlRatio must be a positive probability
    if (read_npu_tuning(values, count, tuning)) return 25;
    values[12] = 1.5f;
    if (read_npu_tuning(values, count, tuning)) return 26;
    values[12] = 0.9f;
    values[15] = 0.f;
    if (read_npu_tuning(values, count, tuning)) return 27;
    values[15] = 0.2f;
    values[17] = 0.f; // fingerSpreadRatio must be a positive probability
    if (read_npu_tuning(values, count, tuning)) return 28;
    values[17] = 1.5f;
    if (read_npu_tuning(values, count, tuning)) return 29;
    values[17] = 0.3f;
    values[18] = 0.f; // fistCurlRatio must be positive
    if (read_npu_tuning(values, count, tuning)) return 33;
    values[18] = 2.5f; // fistCurlRatio must stay in (0,2]
    if (read_npu_tuning(values, count, tuning)) return 34;
    values[18] = 1.0f;
    values[19] = 0.f; // thumbFoldedRatio must be a positive probability
    if (read_npu_tuning(values, count, tuning)) return 35;
    values[19] = 1.5f;
    if (read_npu_tuning(values, count, tuning)) return 36;
    values[19] = 0.6f;
    if (!read_npu_tuning(values, count, tuning)) return 30;
    return 0;
}
