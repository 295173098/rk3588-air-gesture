#pragma once

#include <cmath>
#include "npu_tuning.h"

// 手势枚举 (与 Kotlin GestureId 一致)
// WAVE(挥动手臂) 是时序动作, 由 Kotlin 状态机检测, 不在此分类; id 4 为其预留
// G_FLAT(五指并拢): 四指伸直且相邻指尖间距小 (张开/并拢由 fingerSpreadRatio 区分),
// 该姿势下由状态机做方向滑动/挥手检测
enum Gesture {
    G_NONE = 0, G_PALM = 1, G_FIST = 2, G_VICTORY = 3, G_FLAT = 5,
    G_ZOOM_IN = 6, G_ZOOM_OUT = 7
};

// MediaPipe 21 关键点索引
static constexpr int L_WRIST = 0;
static constexpr int L_THUMB_TIP = 4;
static constexpr int L_INDEX_MCP = 5, L_INDEX_PIP = 6, L_INDEX_TIP = 8;
static constexpr int L_MID_MCP = 9, L_MID_PIP = 10, L_MID_TIP = 12;
static constexpr int L_RING_MCP = 13, L_RING_PIP = 14, L_RING_TIP = 16;
static constexpr int L_PINKY_MCP = 17, L_PINKY_PIP = 18, L_PINKY_TIP = 20;

// 使用图像归一化的 21×3 关键点。先换回像素坐标，竖图、横图和镜像共用判定。
inline int classify_gesture(const float* lm, float roi_w, int image_w, int image_h,
                            const NpuTuning& tuning, int* openCnt) {
    auto px = [&](int i) { return lm[3 * i + 0] * image_w; };
    auto dist = [&](int a, int b) {
        float dx = px(a) - px(b);
        float dy = lm[3 * a + 1] * image_h - lm[3 * b + 1] * image_h;
        return std::sqrt(dx * dx + dy * dy);
    };
    // 手指指向镜头时 2D 投影被压缩, 伸直判定必须带上 z (z 为 ROI 归一化单位, 与 x 同尺度换算成像素)
    auto dist3 = [&](int a, int b) {
        float dz = (lm[3 * a + 2] - lm[3 * b + 2]) * roi_w * image_w;
        float d = dist(a, b);
        return std::sqrt(d * d + dz * dz);
    };
    // 掌长 (腕→中指 MCP) 基本共面, 保持 2D 更稳
    float palm = dist(L_WRIST, L_MID_MCP);
    if (palm < tuning.minPalmLengthPx) return G_NONE;

    // 四指伸直判定: tip 离腕明显比 pip 远; 2D/3D 任一达标即算伸直。
    // 真机 z 噪声偏大时单用 3D 会漏掉张掌 (布不识别), 2D 兜底保证不劣于旧版;
    // 手向镜头倾斜时 2D 被压缩, 由 3D 分支补上。
    auto extended = [&](int pip, int tip) {
        return dist(L_WRIST, tip) > dist(L_WRIST, pip) * tuning.fingerExtendedRatio ||
            dist3(L_WRIST, tip) > dist3(L_WRIST, pip) * tuning.fingerExtendedRatio;
    };
    // 剪刀手加严: 卷曲手指的 tip 必须明确比 pip 更靠近腕,
    // 否则 张掌→握拳 过渡期 (半卷曲) 会被误判成剪刀手
    auto curled = [&](int pip, int tip) {
        return dist3(L_WRIST, tip) < dist3(L_WRIST, pip) * tuning.victoryCurlRatio;
    };
    bool idx = extended(L_INDEX_PIP, L_INDEX_TIP);
    bool mid = extended(L_MID_PIP, L_MID_TIP);
    bool rng = extended(L_RING_PIP, L_RING_TIP);
    bool pky = extended(L_PINKY_PIP, L_PINKY_TIP);

    // 拳头专用卷曲判定: 2D/3D 任一显示指尖比 PIP 更靠近腕即算卷曲。
    // 上面的 extended 采用"2D/3D 任一达标即伸直", 取反后要求两者同时卷曲,
    // 单根手指的深度抖动就会把 four 抬到 1, 真机表现为锤子要反复晃才识别。
    auto fistCurled = [&](int pip, int tip) {
        return dist(L_WRIST, tip) < dist(L_WRIST, pip) * tuning.fistCurlRatio ||
               dist3(L_WRIST, tip) < dist3(L_WRIST, pip) * tuning.fistCurlRatio;
    };
    bool fistPose = fistCurled(L_INDEX_PIP, L_INDEX_TIP) &&
                    fistCurled(L_MID_PIP, L_MID_TIP) &&
                    fistCurled(L_RING_PIP, L_RING_TIP) &&
                    fistCurled(L_PINKY_PIP, L_PINKY_TIP);

    // 拇指外张: 只有既远离腕部、又明显离开食指/中指链才算外张。
    // 自然握拳时拇指常搭在食指/中指上, 指尖距腕可超过 1 倍掌长;
    // 旧版只看距腕会把这类拳头判成"非锤子" (真机锤子识别率低的主因)。
    auto thumbNear = [&](int fingerPoint) {
        return dist(L_THUMB_TIP, fingerPoint) < palm * tuning.thumbFoldedRatio;
    };
    bool thumbFolded = thumbNear(L_INDEX_MCP) || thumbNear(L_INDEX_PIP) ||
                       thumbNear(L_MID_MCP) || thumbNear(L_MID_PIP);
    bool thm = dist3(L_WRIST, L_THUMB_TIP) > palm * tuning.thumbExtendedRatio && !thumbFolded;

    int four = (idx ? 1 : 0) + (mid ? 1 : 0) + (rng ? 1 : 0) + (pky ? 1 : 0);
    if (openCnt) *openCnt = four + (thm ? 1 : 0);

    // 单张图即可判定。按掌长归一化，两个阈值之间不发缩放指令。
    const float pinch = dist(L_THUMB_TIP, L_INDEX_TIP);
    const float gap2 = (dist(L_INDEX_TIP, L_MID_TIP) + dist(L_MID_TIP, L_RING_TIP) +
                        dist(L_RING_TIP, L_PINKY_TIP)) / 3.f;

    // 捏合时两指尖在掌外相遇。握拳时指尖卷入掌内，即使投影重合也不算捏合。
    if (pinch <= palm * tuning.zoomPinchMaxRatio &&
        dist(L_WRIST, L_INDEX_TIP) > palm && dist(L_WRIST, L_THUMB_TIP) > palm &&
        dist(L_INDEX_MCP, L_INDEX_TIP) > palm * 0.35f && !(fistPose && thumbFolded)) {
        return G_ZOOM_OUT;
    }

    // 侧面四指伸直靠拢，拇指单独外展。用平面间距排除扇形张开的“布”；
    // 允许侧面遮挡一根手指，剪刀手仅伸出两指不会进入此分支。
    if (idx && mid && four >= 3 && gap2 <= palm * tuning.fingerSpreadRatio &&
        !thumbFolded && dist(L_THUMB_TIP, L_INDEX_MCP) > palm * 0.75f &&
        pinch >= palm * tuning.zoomOpenMinRatio) {
        return G_ZOOM_IN;
    }

    if (four == 4) {
        // 五指张开 vs 五指并拢: 相邻指尖 (食-中-无-小) 平均间距相对掌长。
        // 张开约 0.5 倍掌长, 并拢约一指宽 (≤0.2); 与伸直判定同策略,
        // 2D/3D 任一达到张开标准即算张开, 都不达标则按并拢处理。
        float gap3 = (dist3(L_INDEX_TIP, L_MID_TIP) + dist3(L_MID_TIP, L_RING_TIP) +
                      dist3(L_RING_TIP, L_PINKY_TIP)) / 3.f;
        bool spread = gap2 > palm * tuning.fingerSpreadRatio ||
                      gap3 > palm * tuning.fingerSpreadRatio;
        return spread ? G_PALM : G_FLAT;
    }
    if (fistPose && !thm) return G_FIST;
    if (idx && mid && !rng && !pky &&
        curled(L_RING_PIP, L_RING_TIP) && curled(L_PINKY_PIP, L_PINKY_TIP)) {
        return G_VICTORY;
    }
    return G_NONE;
}
