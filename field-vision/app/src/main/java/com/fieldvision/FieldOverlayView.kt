package com.fieldvision

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import kotlin.math.PI
import kotlin.math.sin

/**
 * Animated RF field concept view. It uses measured Wi-Fi channel frequency and
 * RSSI to parameterize a simplified propagation illustration. It does not
 * measure RF phase, direction, or spatial field strength.
 */
class FieldOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {
    private val wave = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textSize = 12f * resources.displayMetrics.density
        setShadowLayer(5f, 0f, 1f, Color.BLACK)
    }
    @Volatile private var magnetic = 0f
    @Volatile private var rssi = -100
    @Volatile private var frequency = 0
    private val start = SystemClock.elapsedRealtime()

    fun updateReadings(magnetic: Float, wifi: Int, frequencyMhz: Int) {
        this.magnetic = magnetic
        rssi = wifi
        frequency = frequencyMhz
        postInvalidateOnAnimation()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val d = resources.displayMetrics.density
        val t = (SystemClock.elapsedRealtime() - start) / 1000f
        val hasReading = rssi > -100 && frequency > 0
        val strength = if (hasReading) ((rssi + 95f) / 60f).coerceIn(0.08f, 1f) else 0.12f
        val freqGHz = if (frequency > 0) frequency / 1000f else 2.4f
        val wavelengthMeters = 299.792458f / frequency.coerceAtLeast(1)
        val cycles = (2.1f + freqGHz * 0.65f).coerceIn(2.5f, 6f)
        val cx = w * 0.5f
        val cy = h * 0.67f

        // Dark navy backdrop and central source glow.
        canvas.drawColor(Color.rgb(3, 10, 23))
        fill.shader = RadialGradient(
            cx, cy, h * 0.48f,
            intArrayOf(Color.argb(110, 22, 107, 173), Color.argb(42, 8, 48, 96), Color.TRANSPARENT),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, fill)
        fill.shader = null

        // Elliptical expanding wavefronts; RSSI controls visual intensity,
        // measured center frequency controls the illustrative spatial period.
        val rings = 15
        val cycle = (t * (0.18f + strength * 0.22f) * cycles) % 1f
        for (i in 0 until rings) {
            val p = (cycle + i.toFloat() / rings) % 1f
            val rx = w * (0.055f + p * 0.91f)
            val ry = h * (0.025f + p * 0.47f)
            val modulation = 1f + 0.035f * sin(t * 1.2f + i * 0.4f)
            val oval = android.graphics.RectF(cx - rx, cy - ry * modulation, cx + rx, cy + ry * modulation)
            val alpha = (30 + (1f - p) * (80f + strength * 125f)).toInt().coerceIn(25, 220)
            glow.color = Color.argb(alpha / 2, 45, 164, 255)
            glow.strokeWidth = (7f + (1f - p) * 13f) * d
            glow.setShadowLayer((8f + (1f - p) * 16f) * d, 0f, 0f, Color.rgb(64, 180, 255))
            canvas.drawOval(oval, glow)
            wave.color = Color.argb(alpha, 190, 239, 255)
            wave.strokeWidth = (0.8f + (1f - p) * 2.5f) * d
            wave.setShadowLayer((3f + (1f - p) * 8f) * d, 0f, 0f, Color.rgb(110, 215, 255))
            canvas.drawOval(oval, wave)
        }
        wave.clearShadowLayer()
        glow.clearShadowLayer()

        // Subtle wave-interference contour.
        for (band in 0..3) {
            val path = Path()
            val p = (t * 0.13f + band * 0.22f) % 1f
            val rx = w * (0.06f + p * 0.86f)
            val ry = h * (0.02f + p * 0.40f)
            for (step in 0..180) {
                val a = step / 180f * 2f * PI.toFloat()
                val ripple = 1f + 0.018f * sin(a * cycles + t * 2f)
                val x = cx + kotlin.math.cos(a) * rx * ripple
                val y = cy + sin(a) * ry * ripple
                if (step == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            wave.color = Color.argb(65, 75, 186, 255)
            wave.strokeWidth = 1.1f * d
            canvas.drawPath(path, wave)
        }

        fill.color = Color.rgb(173, 235, 255)
        canvas.drawCircle(cx, cy, 3.2f * d, fill)
        label.textSize = 10f * d
        canvas.drawText("RF PROPAGATION MODEL", 14f * d, 22f * d, label)
        canvas.drawText(
            if (hasReading) "MEASURED INPUT  •  " + frequency + " MHz  •  " + rssi + " dBm" else "WAITING FOR WI-FI SCAN",
            14f * d, 41f * d, label
        )
        canvas.drawText(
            String.format(java.util.Locale.US, "λ FREE SPACE ≈ %.3f m   |   B FIELD %.1f µT", wavelengthMeters, magnetic),
            14f * d, 60f * d, label
        )
        canvas.drawText("MODELLED WAVEFRONTS — NOT DIRECT RF IMAGING", 14f * d, h - 14f * d, label)
        postInvalidateOnAnimation()
    }
}
