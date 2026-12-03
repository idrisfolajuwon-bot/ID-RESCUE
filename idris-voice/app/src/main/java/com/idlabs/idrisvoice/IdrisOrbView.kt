package com.idlabs.idrisvoice

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.SweepGradient
import android.view.View
import android.view.animation.LinearInterpolator

/**
 * Minimal Siri-inspired glass orb. Drawn locally; no image assets or network required.
 */
class IdrisOrbView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var rotation = 0f
    private val animator = ValueAnimator.ofFloat(0f, 360f).apply {
        duration = 5200L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            rotation = it.animatedValue as Float
            invalidate()
        }
    }

    init {
        setLayerType(View.LAYER_TYPE_SOFTWARE, null)
        animator.start()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val r = minOf(width, height) * 0.43f

        // Soft multicolour aura.
        paint.shader = RadialGradient(
            cx, cy, r * 1.65f,
            intArrayOf(0x6655CFFF, 0x443D72FF, 0x228F48FF, Color.TRANSPARENT),
            floatArrayOf(0f, 0.55f, 0.78f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, r * 1.65f, paint)

        // Deep glass body.
        paint.shader = RadialGradient(
            cx - r * 0.22f, cy - r * 0.30f, r * 1.35f,
            intArrayOf(0xFFB8F7FF.toInt(), 0xFF3156B8.toInt(), 0xFF11152E.toInt(), 0xFF050812.toInt()),
            floatArrayOf(0f, 0.28f, 0.72f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, r, paint)

        // Slowly moving Siri-like colour ribbon, clipped to the orb.
        val save = canvas.save()
        val path = android.graphics.Path().apply { addCircle(cx, cy, r * 0.94f, android.graphics.Path.Direction.CW) }
        canvas.clipPath(path)
        paint.shader = SweepGradient(
            cx, cy,
            intArrayOf(
                0xFF24D7FF.toInt(), 0xFF477BFF.toInt(), 0xFFB45CFF.toInt(),
                0xFFFF70C8.toInt(), 0xFF55E7C1.toInt(), 0xFF24D7FF.toInt()
            ),
            null
        )
        canvas.rotate(rotation, cx, cy)
        paint.alpha = 205
        canvas.drawCircle(cx, cy, r * 0.91f, paint)
        paint.alpha = 255
        canvas.restoreToCount(save)

        // Glass centre and top-left specular highlight.
        paint.shader = RadialGradient(
            cx - r * 0.34f, cy - r * 0.42f, r * 0.95f,
            intArrayOf(0x88FFFFFF.toInt(), 0x22FFFFFF, Color.TRANSPARENT),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, r * 0.88f, paint)

        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.2f * resources.displayMetrics.density
        paint.color = 0x99D9F7FF.toInt()
        canvas.drawCircle(cx, cy, r * 0.96f, paint)
        paint.style = Paint.Style.FILL
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }
}
