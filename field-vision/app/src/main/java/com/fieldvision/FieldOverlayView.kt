package com.fieldvision

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import android.os.SystemClock
import kotlin.math.PI
import kotlin.math.sin

/**
 * Animated, perspective wave illustration.
 *
 * The animation is driven by the latest phone readings (Wi-Fi RSSI and
 * magnetometer magnitude), but it is NOT a direct measurement of RF phase,
 * propagation direction, or a 3-D radio field.
 */
class FieldOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 2f
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f
        color = Color.argb(55, 75, 165, 255)
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 12f * resources.displayMetrics.density
        setShadowLayer(5f, 0f, 1f, Color.BLACK)
    }

    @Volatile private var magneticMicroTesla = 0f
    @Volatile private var wifiRssiDbm = -100
    @Volatile private var enhanced = true
    private var startTimeMs = SystemClock.elapsedRealtime()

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
        val widthPx = width.toFloat()
        val heightPx = height.toFloat()
        if (widthPx <= 0f || heightPx <= 0f) return

        val density = resources.displayMetrics.density
        val elapsed = (SystemClock.elapsedRealtime() - startTimeMs) / 1000f
        val hasWifi = wifiRssiDbm > -100
        val normalizedSignal = if (hasWifi) {
            ((wifiRssiDbm + 95f) / 60f).coerceIn(0.08f, 1f)
        } else 0.12f
        val magneticVariation = ((magneticMicroTesla - 45f) / 100f).coerceIn(-0.25f, 0.5f)
        val amplitude = (heightPx * (0.035f + normalizedSignal * 0.10f)) *
            if (enhanced) 1.0f else 0.65f
        val speed = 2.2f + normalizedSignal * 2.8f
        val phase = elapsed * speed

        // Subtle perspective grid: it gives the wave surface depth, not a sensor map.
        val horizon = heightPx * 0.22f
        for (i in 0..12) {
            val x = widthPx * i / 12f
            canvas.drawLine(widthPx * 0.5f, horizon, x, heightPx * 0.91f, gridPaint)
        }
        for (i in 0..8) {
            val t = i / 8f
            val y = horizon + (heightPx * 0.69f) * t * t
            canvas.drawLine(widthPx * 0.04f, y, widthPx * 0.96f, y, gridPaint)
        }

        // Traveling wave traces. Wi-Fi RSSI controls the illustrative amplitude;
        // magnetic variation adds a small secondary modulation.
        val traceCount = if (enhanced) 17 else 11
        for (row in 0 until traceCount) {
            val rowT = row / (traceCount - 1f)
            val baseY = horizon + heightPx * (0.08f + 0.60f * rowT * rowT)
            val perspective = 0.35f + rowT * 0.95f
            val path = Path()
            val samples = 180
            for (step in 0..samples) {
                val xT = step / samples.toFloat()
                val x = widthPx * (0.035f + 0.93f * xT)
                val carrier = sin(xT * 2f * PI.toFloat() * 3.2f - phase + rowT * 1.4f)
                val secondary = sin(xT * 2f * PI.toFloat() * 1.35f - phase * 0.48f + rowT)
                val y = baseY - amplitude * perspective *
                    (carrier + secondary * magneticVariation * 0.45f)
                if (step == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            wavePaint.color = if (row % 3 == 0) Color.rgb(80, 225, 255)
                else Color.rgb(25, 145, 255)
            wavePaint.alpha = (90 + rowT * 145).toInt()
            wavePaint.strokeWidth = (0.8f + rowT * 1.8f) * density
            canvas.drawPath(path, wavePaint)
        }

        // Moving crest markers make propagation direction legible.
        val crestCount = 5
        for (i in 0 until crestCount) {
            val travel = ((elapsed * (0.12f + normalizedSignal * 0.08f) + i / crestCount.toFloat()) % 1f)
            val x = widthPx * (0.06f + travel * 0.88f)
            val y = horizon + heightPx * (0.12f + 0.58f * travel)
            wavePaint.color = Color.rgb(105, 235, 255)
            wavePaint.alpha = 190
            wavePaint.strokeWidth = 1.4f * density
            canvas.drawLine(x, y - 5f * density, x, y + 5f * density, wavePaint)
        }

        textPaint.textSize = 11f * density
        canvas.drawText("FIELD VISION  •  TRAVELING-WAVE VIEW", 14f * density, 23f * density, textPaint)
        canvas.drawText(
            "WI-FI RSSI  " + if (hasWifi) "$wifiRssiDbm dBm" else "NO SCAN DATA",
            14f * density, 43f * density, textPaint
        )
        canvas.drawText(
            String.format(java.util.Locale.US, "MAGNETIC FIELD  %.1f µT", magneticMicroTesla),
            14f * density, 63f * density, textPaint
        )
        canvas.drawText(
            "ILLUSTRATIVE WAVE ANIMATION — NOT MEASURED RF PHASE",
            14f * density, heightPx - 15f * density, textPaint
        )
        postInvalidateOnAnimation()
    }
}
