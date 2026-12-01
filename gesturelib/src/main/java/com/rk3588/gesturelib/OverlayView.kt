package com.rk3588.gesturelib

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View

/** 预览叠加层：只绘制手掌框，坐标适配旋转/镜像后的图像及预览留白。 */
class OverlayView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    private val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 5f
        color = Color.CYAN
    }

    fun onFrameTick() {
        postInvalidateOnAnimation()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val snap = RecognitionState.latest ?: return
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0 || h <= 0 || snap.imageWidth <= 0 || snap.imageHeight <= 0) return
        // Show detected palms immediately, even when landmark confidence is low.
        val settings = GestureRuntime.tuning.pipeline
        if (!snap.palmValid || snap.palmW <= settings.minPalmBoxWidth ||
            snap.score < settings.boxLandmarkScoreThreshold) return

        // Native preview letterboxes into 640x480, then ImageView applies fitCenter.
        val previewScale = minOf(w / RecognitionPreview.WIDTH, h / RecognitionPreview.HEIGHT)
        val scale = minOf(RecognitionPreview.WIDTH.toFloat() / snap.imageWidth,
            RecognitionPreview.HEIGHT.toFloat() / snap.imageHeight) * previewScale
        val cw = snap.imageWidth * scale
        val ch = snap.imageHeight * scale
        val ox = (w - cw) / 2f
        val oy = (h - ch) / 2f
        canvas.drawRect(
            ox + (snap.palmCx - snap.palmW / 2) * cw,
            oy + (snap.palmCy - snap.palmH / 2) * ch,
            ox + (snap.palmCx + snap.palmW / 2) * cw,
            oy + (snap.palmCy + snap.palmH / 2) * ch,
            boxPaint
        )
    }
}
