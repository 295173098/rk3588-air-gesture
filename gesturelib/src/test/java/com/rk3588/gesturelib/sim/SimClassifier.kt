package com.rk3588.gesturelib.sim

import com.rk3588.gesturelib.GestureId
import com.rk3588.gesturelib.GestureRuntime
import kotlin.math.sqrt

/**
 * C++ classify_gesture() 的 Kotlin 镜像 (仿真用)。
 *
 * ⚠️ 必须与 gesturelib/src/main/jni/static_gesture.h 的 classify_gesture() 保持同步:
 * 修改 C++ 侧几何阈值时, 同步修改这里, 否则仿真结果与真机不符。
 *
 * 输入: 21*3 图像归一化关键点 (x,y ∈ [0,1], z 为 ROI 归一化单位), 与 RknnBridge.OUT_LM 一致。
 * 仿真手 z=0, 三维距离退化为二维; 真机侧 z 参与伸直/卷曲判定。
 * 输出: GestureId (0无 1五指张开 2锤子 3剪刀手 5五指并拢 6放大 7缩小)。
 */
object SimClassifier {

    // ---- 几何阈值 (与 C++ 一致; 扫描确认后的最优值回写 C++) ----
    /** 四指伸直判定: dist3(腕,tip) > dist3(腕,pip) × extendedRatio */
    val EXTENDED_RATIO: Float get() = GestureRuntime.tuning.npu.fingerExtendedRatio
    /** 拇指伸出判定: dist3(腕,拇指尖) > 掌长 × thumbRatio */
    val THUMB_RATIO: Float get() = GestureRuntime.tuning.npu.thumbExtendedRatio
    /**
     * 剪刀手加严: 无名指/小指需"明确卷曲" (dist3(腕,tip) < dist3(腕,pip) × victoryCurlRatio)。
     * 用于抑制 张掌→握拳 过渡期误判成剪刀手。
     */
    val VICTORY_CURL_RATIO: Float get() = GestureRuntime.tuning.npu.victoryCurlRatio
    /**
     * 锤子专用卷曲判定: 指尖距腕 < PIP距腕 × fistCurlRatio (2D/3D 任一达标) 即算卷曲,
     * 与 C++ 侧 fistCurled 一致。
     */
    val FIST_CURL_RATIO: Float get() = GestureRuntime.tuning.npu.fistCurlRatio
    /**
     * 拇指内收判定: 拇指尖距食指/中指 MCP/PIP < 掌长 × thumbFoldedRatio 时
     * 视为拇指搭在拳面上, 不再仅凭距腕远否掉自然握拳。
     */
    val THUMB_FOLDED_RATIO: Float get() = GestureRuntime.tuning.npu.thumbFoldedRatio
    /**
     * 五指张开/并拢区分: 相邻指尖 (食-中-无-小) 平均间距大于掌长 × fingerSpreadRatio
     * (2D/3D 任一达标) 算张开, 否则算并拢。
     */
    val SPREAD_RATIO: Float get() = GestureRuntime.tuning.npu.fingerSpreadRatio

    fun classify(
        lm: FloatArray,
        imgW: Int = 640,
        imgH: Int = 480,
        roiW: Float = 1f,
        extendedRatio: Float = EXTENDED_RATIO,
        thumbRatio: Float = THUMB_RATIO,
        victoryCurlRatio: Float = VICTORY_CURL_RATIO,
        fistCurlRatio: Float = FIST_CURL_RATIO,
        thumbFoldedRatio: Float = THUMB_FOLDED_RATIO,
        spreadRatio: Float = SPREAD_RATIO,
    ): Int {
        fun px(i: Int) = lm[3 * i] * imgW
        fun py(i: Int) = lm[3 * i + 1] * imgH
        fun dist(a: Int, b: Int): Float {
            val dx = px(a) - px(b)
            val dy = py(a) - py(b)
            return sqrt(dx * dx + dy * dy)
        }
        // z 与 C++ 侧同尺度换算 (ROI 归一化 × roi宽 × 图宽); 仿真 z=0 时等价于 2D
        fun dist3(a: Int, b: Int): Float {
            val dz = (lm[3 * a + 2] - lm[3 * b + 2]) * roiW * imgW
            val d = dist(a, b)
            return sqrt(d * d + dz * dz)
        }
        val palm = dist(0, 9)
        if (palm < GestureRuntime.tuning.npu.minPalmLengthPx) return GestureId.NONE

        // 2D/3D 任一达标即算伸直 (与 C++ 侧一致, 2D 兜底防 z 噪声漏判张掌)
        fun extended(pip: Int, tip: Int) =
            dist(0, tip) > dist(0, pip) * extendedRatio ||
                dist3(0, tip) > dist3(0, pip) * extendedRatio
        fun curled(pip: Int, tip: Int) = dist3(0, tip) < dist3(0, pip) * victoryCurlRatio
        // 与 C++ 侧一致: 2D/3D 任一显示指尖比 PIP 更靠近腕即算拳头卷曲
        fun fistCurled(pip: Int, tip: Int) =
            dist(0, tip) < dist(0, pip) * fistCurlRatio ||
                dist3(0, tip) < dist3(0, pip) * fistCurlRatio
        // 与 C++ 侧一致: 拇指尖靠近食指/中指 MCP/PIP 视为内收
        fun thumbNear(point: Int) = dist(4, point) < palm * thumbFoldedRatio

        val idx = extended(6, 8)
        val mid = extended(10, 12)
        val rng = extended(14, 16)
        val pky = extended(18, 20)
        val fistPose = fistCurled(6, 8) && fistCurled(10, 12) &&
                fistCurled(14, 16) && fistCurled(18, 20)
        val thumbFolded = thumbNear(5) || thumbNear(6) || thumbNear(9) || thumbNear(10)
        val thm = dist3(0, 4) > palm * thumbRatio && !thumbFolded

        val four = (if (idx) 1 else 0) + (if (mid) 1 else 0) +
                (if (rng) 1 else 0) + (if (pky) 1 else 0)
        val pinch = dist(4, 8)
        val gap2 = (dist(8, 12) + dist(12, 16) + dist(16, 20)) / 3f
        val tuning = GestureRuntime.tuning.npu
        if (pinch <= palm * tuning.zoomPinchMaxRatio &&
            dist(0, 8) > palm && dist(0, 4) > palm &&
            dist(5, 8) > palm * 0.35f && !(fistPose && thumbFolded)
        ) return GestureId.ZOOM_OUT
        if (idx && mid && four >= 3 && gap2 <= palm * spreadRatio &&
            !thumbFolded && dist(4, 5) > palm * 0.75f && pinch >= palm * tuning.zoomOpenMinRatio
        ) return GestureId.ZOOM_IN
        if (four == 4) {
            // 与 C++ 侧一致: 相邻指尖平均间距相对掌长区分张开/并拢, 2D/3D 任一达标算张开
            val gap3 = (dist3(8, 12) + dist3(12, 16) + dist3(16, 20)) / 3f
            val spread = gap2 > palm * spreadRatio || gap3 > palm * spreadRatio
            return if (spread) GestureId.PALM else GestureId.FLAT
        }
        if (fistPose && !thm) return GestureId.FIST
        // 剪刀手加严: 无名指/小指必须明确卷曲
        if (idx && mid && !rng && !pky && curled(14, 16) && curled(18, 20)) {
            return GestureId.VICTORY
        }
        return GestureId.NONE
    }
}
