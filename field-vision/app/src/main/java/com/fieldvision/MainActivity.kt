package com.fieldvision

import android.Manifest
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.wifi.WifiManager
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import java.util.Locale

class MainActivity : ComponentActivity(), SensorEventListener {
    private lateinit var previewView: PreviewView
    private lateinit var overlay: FieldOverlayView
    private lateinit var sensorManager: SensorManager
    private lateinit var wifiManager: WifiManager
    private lateinit var magneticText: TextView
    private lateinit var wifiText: TextView
    private var magnetic = 0f
    private var wifiDbm = -100
    private var enhanced = true
    private var receiverRegistered = false
    @Volatile private var aiEnhancer: LocalAiEnhancer? = null
    @Volatile private var aiLoading = false

    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result[Manifest.permission.CAMERA] == true) startCamera()
        if (result[Manifest.permission.ACCESS_FINE_LOCATION] == true) scanWifi()
        updateReadings()
    }

    private val wifiReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            try {
                wifiDbm = wifiManager.scanResults.maxOfOrNull { it.level } ?: -100
            } catch (_: SecurityException) { wifiDbm = -100 }
            updateReadings()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(5, 12, 38)
        window.navigationBarColor = Color.rgb(5, 12, 38)
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        wifiManager = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        buildUi()
        ContextCompat.registerReceiver(this, wifiReceiver, IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION), ContextCompat.RECEIVER_NOT_EXPORTED)
        receiverRegistered = true
        requestPermissionsIfNeeded()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.rgb(5, 12, 38)) }
        val header = TextView(this).apply {
            text = "FIELD VISION     •     LIVE SCAN"; setTextColor(Color.WHITE); textSize = 19f
            gravity = Gravity.CENTER_VERTICAL; setPadding(18, 18, 18, 14); setBackgroundColor(Color.rgb(8, 24, 69))
        }
        root.addView(header, LinearLayout.LayoutParams(-1, 58))
        val frame = android.widget.FrameLayout(this)
        previewView = PreviewView(this).apply { scaleType = PreviewView.ScaleType.FILL_CENTER; implementationMode = PreviewView.ImplementationMode.PERFORMANCE }
        overlay = FieldOverlayView(this)
        frame.addView(previewView, android.widget.FrameLayout.LayoutParams(-1, -1))
        frame.addView(overlay, android.widget.FrameLayout.LayoutParams(-1, -1))
        root.addView(frame, LinearLayout.LayoutParams(-1, 0, 1f))

        val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(16, 12, 16, 12); setBackgroundColor(Color.rgb(9, 23, 65)) }
        panel.addView(TextView(this).apply { text = "LIVE SENSOR READINGS"; setTextColor(Color.rgb(150, 195, 255)); textSize = 12f })
        val metrics = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        magneticText = metric("MAGNETIC FIELD\nWaiting…")
        wifiText = metric("WI-FI SIGNAL\nNo data")
        metrics.addView(magneticText, LinearLayout.LayoutParams(0, 72, 1f).apply { rightMargin = 6 })
        metrics.addView(wifiText, LinearLayout.LayoutParams(0, 72, 1f).apply { leftMargin = 6 })
        panel.addView(metrics)
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        actions.addView(action("SCAN") { scanWifi() }, LinearLayout.LayoutParams(0, 48, 1f))
        actions.addView(action("AI ENHANCE") { enhanceMapWithAi() }, LinearLayout.LayoutParams(0, 48, 1f))
        actions.addView(action("SENSORS") {
            val available = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) != null
            Toast.makeText(this, if (available) "Magnetometer available" else "Magnetometer unavailable", Toast.LENGTH_SHORT).show()
        }, LinearLayout.LayoutParams(0, 48, 1f))
        panel.addView(actions)
        panel.addView(TextView(this).apply {
            text = "PHONE-ONLY PROTOTYPE • ANIMATED WAVES ARE AN ILLUSTRATION; SENSOR VALUES ARE REAL PHONE READINGS."
            setTextColor(Color.rgb(165, 185, 220)); textSize = 10f; setPadding(2, 8, 2, 0)
        })
        root.addView(panel, LinearLayout.LayoutParams(-1, -2))
        setContentView(root)
    }

    private fun enhanceMapWithAi() {
        if (aiLoading) return
        if (overlay.width <= 0 || overlay.height <= 0) {
            Toast.makeText(this, "Map is not ready yet", Toast.LENGTH_SHORT).show()
            return
        }
        aiLoading = true
        Toast.makeText(this, "Loading local AI model…", Toast.LENGTH_SHORT).show()
        Thread {
            try {
                val engine = aiEnhancer ?: LocalAiEnhancer(this).also { aiEnhancer = it }
                val inputBitmap = Bitmap.createBitmap(overlay.width, overlay.height, Bitmap.Config.ARGB_8888)
                overlay.draw(Canvas(inputBitmap))
                val output = engine.enhance(inputBitmap)
                runOnUiThread {
                    aiLoading = false
                    if (output == null) {
                        Toast.makeText(this, "AI model unavailable or incompatible", Toast.LENGTH_LONG).show()
                    } else {
                        val image = ImageView(this).apply {
                            setImageBitmap(output)
                            adjustViewBounds = true
                            scaleType = ImageView.ScaleType.FIT_CENTER
                            setPadding(8, 8, 8, 8)
                        }
                        AlertDialog.Builder(this)
                            .setTitle("FIELD VISION • LOCAL AI")
                            .setMessage("Offline ESRGAN enhancement of the rendered map. Sensor measurements remain unchanged.")
                            .setView(image)
                            .setPositiveButton("CLOSE", null)
                            .show()
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    aiLoading = false
                    Toast.makeText(this, "AI error: " + (e.localizedMessage ?: "unknown"), Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun metric(value: String) = TextView(this).apply {
        text = value; setTextColor(Color.WHITE); textSize = 14f; gravity = Gravity.CENTER_VERTICAL
        setPadding(12, 8, 8, 8); setBackgroundColor(Color.rgb(22, 43, 101))
    }

    private fun action(name: String, onTap: () -> Unit) = Button(this).apply {
        text = name; textSize = 11f; setTextColor(Color.WHITE)
        setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(17, 91, 178)))
        setOnClickListener { onTap() }
    }

    private fun requestPermissionsIfNeeded() {
        val missing = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) startCamera()
        else missing.add(Manifest.permission.CAMERA)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) scanWifi()
        else missing.add(Manifest.permission.ACCESS_FINE_LOCATION)
        if (missing.isNotEmpty()) permissionLauncher.launch(missing.toTypedArray())
    }

    private fun startCamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            try {
                val provider = future.get()
                val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
                provider.unbindAll()
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview)
            } catch (e: Exception) {
                Toast.makeText(this, "Camera unavailable: " + e.localizedMessage, Toast.LENGTH_LONG).show()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun scanWifi() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return
        try {
            if (!wifiManager.startScan()) {
                val last = wifiManager.scanResults.maxOfOrNull { it.level }
                if (last != null) wifiDbm = last
                updateReadings()
            }
        } catch (_: SecurityException) { }
    }

    private fun updateReadings() {
        runOnUiThread {
            magneticText.text = "MAGNETIC FIELD\n" + String.format(Locale.US, "%.1f µT", magnetic)
            wifiText.text = "WI-FI SIGNAL\n" + if (wifiDbm <= -100) "No data" else "$wifiDbm dBm"
            overlay.updateReadings(magnetic, wifiDbm)
        }
    }

    private fun registerMagnetometer() {
        sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        } ?: run { magneticText.text = "MAGNETIC FIELD\nUnavailable" }
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type == Sensor.TYPE_MAGNETIC_FIELD) {
            magnetic = FieldMath.magnitude(event.values[0], event.values[1], event.values[2])
            updateReadings()
        }
    }
    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    override fun onResume() { super.onResume(); registerMagnetometer() }
    override fun onPause() { sensorManager.unregisterListener(this); super.onPause() }
    override fun onDestroy() {
        if (receiverRegistered) unregisterReceiver(wifiReceiver)
        aiEnhancer?.close()
        super.onDestroy()
    }
}
