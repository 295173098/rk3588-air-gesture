package com.rk3588.gesturelib.sim

import com.rk3588.gesturelib.GestureId
import com.rk3588.gesturelib.GestureRuntime
import kotlin.math.sqrt

/**
 * C++ classify_gesture() 的 Kotlin 镜像 (仿真用)。
 *
 * ⚠️ 必须与 gesturelib/src/main/jni/gesture_npu.cpp 的 classify_gesture() 保持同步:
 * 修改 C++ 侧几何阈值时, 同步修改这里, 否则仿真结果与真机不符。
 *
 * 输入: 21*3 图像归一化关键点 (x,y ∈ [0,1], z 为 ROI 归一化单位), 与 RknnBridge.OUT_LM 一致。
 * 仿真手 z=0, 三维距离退化为二维; 真机侧 z 参与伸直/卷曲判定。
 * 输出: GestureId (0无 1张掌 2拳头 3剪刀手)。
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

    fun classify(
        lm: FloatArray,
        imgW: Int = 640,
        imgH: Int = 480,
        roiW: Float = 1f,
        extendedRatio: Float = EXTENDED_RATIO,
        thumbRatio: Float = THUMB_RATIO,
        victoryCurlRatio: Float = VICTORY_CURL_RATIO,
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
        // 2D/3D 任一达标即算伸直 (与 C++ 侧一致, 2D 兜底防 z 噪声漏判张掌)
        fun extended(pip: Int, tip: Int) =
            dist(0, tip) > dist(0, pip) * extendedRatio ||
                dist3(0, tip) > dist3(0, pip) * extendedRatio
        fun curled(pip: Int, tip: Int) = dist3(0, tip) < dist3(0, pip) * victoryCurlRatio

        val palm = dist(0, 9)
        if (palm < GestureRuntime.tuning.npu.minPalmLengthPx) return GestureId.NONE

        val idx = extended(6, 8)
        val mid = extended(10, 12)
        val rng = extended(14, 16)
        val pky = extended(18, 20)
        val thm = dist3(0, 4) > palm * thumbRatio

        val four = (if (idx) 1 else 0) + (if (mid) 1 else 0) +
                (if (rng) 1 else 0) + (if (pky) 1 else 0)
        if (four == 4) return GestureId.PALM
        if (four == 0 && !thm) return GestureId.FIST
        // 剪刀手加严: 无名指/小指必须明确卷曲
        if (idx && mid && !rng && !pky && curled(14, 16) && curled(18, 20)) {
            return GestureId.VICTORY
        }
        return GestureId.NONE
    }
}
