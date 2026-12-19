#include "../../main/jni/static_gesture.h"

// 只填分类器使用的二维关节。侧面轮廓按两种示例姿势手工近似，非 NPU 实测结果。
namespace {
struct Hand {
    float points[63]{};
    void set(int i, float x, float y) {
        points[i * 3] = x / 810.f;
        points[i * 3 + 1] = y / 1440.f;
    }
    int classify(const NpuTuning& p) const {
        return classify_gesture(points, 1.f, 810, 1440, p, nullptr);
    }
};
}

extern "C" int run_static_gesture_tests() {
    NpuTuning p;
    p.minPalmLengthPx = 1.f;
    p.thumbExtendedRatio = 1.05f;
    p.fingerExtendedRatio = 1.15f;
    p.victoryCurlRatio = 0.95f;
    p.fistCurlRatio = 1.f;
    p.thumbFoldedRatio = 0.6f;
    p.fingerSpreadRatio = 0.30f;
    p.zoomOpenMinRatio = 1.10f;
    p.zoomPinchMaxRatio = 0.30f;

    Hand hand;
    if (hand.classify(p) != G_NONE) return 1;
    hand.set(0, 645, 980);
    hand.set(4, 195, 978);
    for (int i = 0; i < 4; ++i) {
        hand.set(5 + i * 4, 425 + i * 22, 615 + i * 13);
        hand.set(6 + i * 4, 375 + i * 20, 515 + i * 14);
        hand.set(8 + i * 4, 337 + i * 18, 409 + i * 16);
    }
    if (hand.classify(p) != G_ZOOM_IN) return 2;
    hand.set(4, 412, 668);
    if (hand.classify(p) != G_FLAT) return 3;
    hand.set(4, 195, 978);
    for (int i = 0; i < 4; ++i) hand.set(8 + i * 4, 220 + i * 170, 335);
    if (hand.classify(p) != G_PALM) return 4;

    hand.set(0, 595, 963);
    hand.set(4, 255, 734);
    for (int i = 0; i < 4; ++i) {
        hand.set(5 + i * 4, 414 + i * 25, 631 + i * 10);
        hand.set(6 + i * 4, 337 + i * 19, 654 + i * 12);
        hand.set(8 + i * 4, 258 + i * 19, 703 + i * 10);
    }
    if (hand.classify(p) != G_ZOOM_OUT) return 5;
    for (int i = 0; i < 21; ++i) hand.points[3 * i] = 1.f - hand.points[3 * i];
    if (hand.classify(p) != G_ZOOM_OUT) return 6;

    // 指尖在掌内接近，仍应为锤子。只伸食指和中指仍应为剪刀手。
    hand.set(0, 400, 900);
    hand.set(4, 355, 705);
    for (int i = 0; i < 4; ++i) {
        hand.set(5 + i * 4, 350 + i * 50, 650);
        hand.set(6 + i * 4, 350 + i * 50, 590);
        hand.set(8 + i * 4, 350 + i * 50, 720);
    }
    if (hand.classify(p) != G_FIST) return 7;
    hand.set(8, 262, 400);
    hand.set(12, 432, 380);
    if (hand.classify(p) != G_VICTORY) return 8;
    return 0;
}

#ifdef STATIC_GESTURE_TEST_MAIN
int main() { return run_static_gesture_tests(); }
#endif
