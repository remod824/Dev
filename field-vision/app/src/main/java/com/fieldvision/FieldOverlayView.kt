package com.fieldvision

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

class FieldOverlayView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.4f; color = Color.rgb(0, 174, 255) }
    private val grid = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 0.7f; color = Color.argb(75, 110, 190, 255) }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 12f * resources.displayMetrics.density; setShadowLayer(5f, 0f, 1f, Color.BLACK) }
    @Volatile private var magnetic = 0f
    @Volatile private var wifi = -100
    @Volatile private var enhanced = true
    private var phase = 0f

    fun updateReadings(m: Float, w: Int) { magnetic = m; wifi = w; postInvalidateOnAnimation() }
    fun setEnhanced(value: Boolean) { enhanced = value; invalidate() }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat(); val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        phase += 0.012f
        val d = resources.displayMetrics.density
        val strength = ((magnetic - 25f) / 75f).coerceIn(0f, 1f)
        val cx = w * (0.50f + 0.13f * sin(phase * 0.7f))
        val cy = h * (0.43f + 0.08f * cos(phase * 0.5f))
        line.alpha = if (enhanced) (170 + strength * 75).toInt() else 100
        var gx = 0f
        while (gx <= w) { canvas.drawLine(gx, 0f, gx, h, grid); gx += 34f * d }
        var gy = 0f
        while (gy <= h) { canvas.drawLine(0f, gy, w, gy, grid); gy += 34f * d }
        val count = if (enhanced) 34 else 20
        val maxRadius = w.coerceAtLeast(h) * 0.72f
        for (i in 0 until count) {
            val radius = 22f * d + i * (maxRadius / count)
            val path = Path()
            for (p in 0..180) {
                val angle = (p.toFloat() / 180f) * (Math.PI * 2.0).toFloat()
                val r = radius * (1f + 0.035f * sin(angle * 5f + i * 0.34f + phase))
                val px = cx + cos(angle) * r
                val py = cy + sin(angle) * r * 0.72f
                if (p == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            path.close()
            canvas.drawPath(path, line)
        }
        for (i in 0..9) canvas.drawCircle(w * 0.78f, h * 0.66f, (14f + i * 9f) * d, line)
        label.textSize = 11f * d
        canvas.drawText("FIELD VISION  •  SENSOR MAP", 16f * d, 24f * d, label)
        canvas.drawText("MAGNETIC FIELD  " + String.format(java.util.Locale.US, "%.1f µT", magnetic), 16f * d, 44f * d, label)
        canvas.drawText("WI-FI  " + if (wifi <= -100) "NO DATA" else "$wifi dBm", 16f * d, 64f * d, label)
        canvas.drawText("VISUALIZATION — NOT A DIRECT RADIO-WAVE IMAGE", 16f * d, h - 16f * d, label)
        postInvalidateOnAnimation()
    }
}
