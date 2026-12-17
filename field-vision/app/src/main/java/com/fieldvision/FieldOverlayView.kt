package com.fieldvision

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.os.SystemClock
import kotlin.math.PI
import kotlin.math.sin

/**
 * Camera overlay styled after a scientific radio-transmitter illustration:
 * glowing, expanding ellipsoidal wavefronts around a visual source point.
 *
 * The animation is illustrative. Phone Wi-Fi RSSI only modulates its appearance;
 * Android phones do not expose RF phase or a spatial radio-wave image.
 */
class FieldOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val particlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 11f * resources.displayMetrics.density
        setShadowLayer(5f, 0f, 1f, Color.BLACK)
    }

    @Volatile private var magneticMicroTesla = 0f
    @Volatile private var wifiRssiDbm = -100
    @Volatile private var enhanced = true
    private val startTimeMs = SystemClock.elapsedRealtime()

    init {
        // Needed for soft luminous strokes on devices where hardware shadow layers differ.
        setLayerType(LAYER_TYPE_SOFTWARE, null)
    }

    fun updateReadings(magnetic: Float, wifi: Int) {
        magneticMicroTesla = magnetic
        wifiRssiDbm = wifi
        postInvalidateOnAnimation()
    }

    fun setEnhanced(value: Boolean) {
        enhanced = value
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val d = resources.displayMetrics.density
        val elapsed = (SystemClock.elapsedRealtime() - startTimeMs) / 1000f
        val hasWifi = wifiRssiDbm > -100
        val signal = if (hasWifi) ((wifiRssiDbm + 95f) / 60f).coerceIn(0.08f, 1f) else 0.18f
        val magFactor = ((magneticMicroTesla - 45f) / 120f).coerceIn(-0.2f, 0.35f)
        val cx = w * 0.5f
        val cy = h * 0.66f
        val cycle = (elapsed * (0.20f + signal * 0.13f)) % 1f
        val rings = if (enhanced) 12 else 7

        // Soft blue aura around the apparent transmitter/source point.
        val auraRadius = h * 0.23f
        particlePaint.shader = RadialGradient(
            cx, cy, auraRadius,
            intArrayOf(Color.argb(95, 70, 190, 255), Color.argb(25, 30, 115, 230), Color.TRANSPARENT),
            floatArrayOf(0f, 0.48f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, auraRadius, particlePaint)
        particlePaint.shader = null

        // Multiple expanding elliptical wavefronts, matching the reference image's
        // broad horizontal lobes and bright nested arcs.
        for (i in 0 until rings) {
            val phase = (cycle + i.toFloat() / rings) % 1f
            val rx = w * (0.08f + phase * 0.91f)
            val ry = h * (0.025f + phase * 0.43f)
            val modulation = 1f + magFactor * 0.16f * sin(phase * PI.toFloat() * 2f)
            val oval = android.graphics.RectF(
                cx - rx, cy - ry * modulation,
                cx + rx, cy + ry * modulation
            )
            val alpha = (35 + (1f - phase) * if (enhanced) 175 else 120).toInt().coerceIn(20, 220)
            glowPaint.color = Color.argb(alpha / 2, 105, 205, 255)
            glowPaint.strokeWidth = (7f + (1f - phase) * 13f) * d
            glowPaint.setShadowLayer((8f + (1f - phase) * 17f) * d, 0f, 0f, Color.rgb(115, 210, 255))
            canvas.drawOval(oval, glowPaint)

            wavePaint.color = Color.argb(alpha, 185, 235, 255)
            wavePaint.strokeWidth = (0.9f + (1f - phase) * 2.3f) * d
            wavePaint.setShadowLayer((3f + (1f - phase) * 8f) * d, 0f, 0f, Color.rgb(120, 215, 255))
            canvas.drawOval(oval, wavePaint)
        }
        glowPaint.clearShadowLayer()
        wavePaint.clearShadowLayer()

        // Fine interference-like ripples, animated outward from the source.
        for (band in 0..3) {
            val path = Path()
            val radius = (elapsed * (0.12f + signal * 0.06f) + band * 0.23f) % 1f
            val rx = w * (0.04f + radius * 0.88f)
            val ry = h * (0.02f + radius * 0.39f)
            for (step in 0..180) {
                val angle = step / 180f * 2f * PI.toFloat()
                val ripple = 1f + 0.025f * sin(angle * 5f + elapsed * 2f + band)
                val x = cx + kotlin.math.cos(angle) * rx * ripple
                val y = cy + sin(angle) * ry * ripple
                if (step == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            wavePaint.color = Color.argb(75, 100, 205, 255)
            wavePaint.strokeWidth = 1.1f * d
            canvas.drawPath(path, wavePaint)
        }

        // Tiny floating particles add depth; decorative only.
        for (i in 0 until 95) {
            val x = ((i * 73f + elapsed * (8f + i % 7)) % w)
            val y = ((i * 131f + elapsed * (4f + i % 5)) % h)
            particlePaint.color = Color.argb(35 + (i % 5) * 13, 150, 215, 255)
            canvas.drawCircle(x, y, (0.5f + (i % 3) * 0.35f) * d, particlePaint)
        }

        // Mark the illustrative source location; this is not a detected transmitter position.
        particlePaint.color = Color.argb(220, 160, 235, 255)
        canvas.drawCircle(cx, cy, 3.2f * d, particlePaint)

        textPaint.textSize = 10f * d
        canvas.drawText("FIELD VISION  •  WAVE PROPAGATION VIEW", 12f * d, 20f * d, textPaint)
        canvas.drawText(
            "WI-FI RSSI  " + if (hasWifi) "$wifiRssiDbm dBm" else "NO SCAN DATA",
            12f * d, 38f * d, textPaint
        )
        canvas.drawText(
            String.format(java.util.Locale.US, "MAGNETIC FIELD  %.1f µT", magneticMicroTesla),
            12f * d, 56f * d, textPaint
        )
        canvas.drawText("ILLUSTRATIVE WAVES • NOT DIRECT RF IMAGING", 12f * d, h - 12f * d, textPaint)
        postInvalidateOnAnimation()
    }
}
