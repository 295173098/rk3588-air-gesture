package com.rk3588.gesturelib

import java.util.ArrayDeque
import kotlin.math.abs

/** Demo 快摆：当前矩形左上角与时间窗口内最早的点比较，只看水平像素位移。 */
internal class HorizontalSwipeDetector(
    private val windowMs: Long,
    private val distancePx: Float
) {
    private data class Point(val x: Float, val y: Float, val timeMs: Long)
    private val points = ArrayDeque<Point>()

    /** 返回 3=左、4=右、0=未触发。触发后清空，下一帧重新累计。 */
    fun update(left: Float, top: Float, now: Long): Int {
        while (points.isNotEmpty() && now - points.first.timeMs > windowMs) {
            points.removeFirst()
        }
        val point = Point(left, top, now)
        points.addLast(point)
        val dx = point.x - points.first.x
        if (abs(dx) <= distancePx) return 0
        points.clear()
        return if (dx < 0f) 3 else 4
    }

    fun reset() = points.clear()
}
