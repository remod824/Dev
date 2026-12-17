package com.fieldvision

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Bitmap
import android.graphics.Canvas
import android.app.AlertDialog
import android.widget.ImageView
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Preview
import androidx.camera.core.CameraSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity(), SensorEventListener {
    private lateinit var previewView: PreviewView
    private lateinit var overlay: FieldOverlayView
    private lateinit var sensorManager: SensorManager
    private lateinit var wifiManager: WifiManager
    private lateinit var signalValue: TextView
    private lateinit var frequencyValue: TextView
    private lateinit var networkCount: TextView
    private lateinit var networkList: LinearLayout
    private lateinit var aiStatus: TextView
    private var magnetic = 0f
    private var wifiDbm = -100
    private var frequencyMhz = 0
    private var networks: List<ScanResult> = emptyList()
    private var receiverRegistered = false
    @Volatile private var aiEnhancer: LocalAiEnhancer? = null
    @Volatile private var aiLoading = false

    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (it[Manifest.permission.CAMERA] == true) startCamera()
        refreshWifi()
    }
    private val wifiReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: android.content.Intent?) { refreshWifi() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(5, 9, 20)
        window.navigationBarColor = Color.rgb(5, 9, 20)
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        wifiManager = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        buildUi()
        ContextCompat.registerReceiver(this, wifiReceiver, IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION), ContextCompat.RECEIVER_NOT_EXPORTED)
        receiverRegistered = true
        requestPermissions()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(5, 9, 20))
            setPadding(16, 8, 16, 10)
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        header.addView(TextView(this).apply {
            text = "FIELD / VISION"; setTextColor(Color.WHITE); textSize = 21f
            typeface = android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.BOLD)
            letterSpacing = 0.08f
        }, LinearLayout.LayoutParams(0, 54, 1f))
        header.addView(TextView(this).apply {
            text = "RF LAB  •  BETA"; setTextColor(Color.rgb(91, 207, 255)); textSize = 10f
            setPadding(10, 7, 10, 7); setBackgroundColor(Color.rgb(13, 37, 57))
        })
        root.addView(header)

        val hero = android.widget.FrameLayout(this).apply {
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(7, 24, 46), Color.rgb(3, 10, 23))
            ).apply { cornerRadius = 24f }
            clipToOutline = true
        }
        previewView = PreviewView(this).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.PERFORMANCE
        }
        overlay = FieldOverlayView(this)
        hero.addView(previewView, android.widget.FrameLayout.LayoutParams(-1, -1))
        hero.addView(overlay, android.widget.FrameLayout.LayoutParams(-1, -1))
        root.addView(hero, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = 8; bottomMargin = 12 })

        root.addView(TextView(this).apply {
            text = "LIVE RF MEASUREMENTS"; setTextColor(Color.rgb(119, 190, 225))
            textSize = 11f; letterSpacing = 0.12f
        })
        val metrics = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        signalValue = metricCard("SIGNAL LEVEL", "Waiting…")
        frequencyValue = metricCard("CENTER FREQUENCY", "— MHz")
        networkCount = metricCard("ACCESS POINTS", "0 found")
        metrics.addView(signalValue, LinearLayout.LayoutParams(0, 76, 1f).apply { rightMargin = 5; topMargin = 8 })
        metrics.addView(frequencyValue, LinearLayout.LayoutParams(0, 76, 1f).apply { leftMargin = 5; rightMargin = 5; topMargin = 8 })
        metrics.addView(networkCount, LinearLayout.LayoutParams(0, 76, 1f).apply { leftMargin = 5; topMargin = 8 })
        root.addView(metrics)

        val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        controls.addView(action("SCAN WI-FI") { scanWifi() }, LinearLayout.LayoutParams(0, 48, 1f).apply { rightMargin = 5; topMargin = 10 })
        controls.addView(action("LOCAL AI") { runLocalAiStatus() }, LinearLayout.LayoutParams(0, 48, 1f).apply { leftMargin = 5; rightMargin = 5; topMargin = 10 })
        controls.addView(action("CAMERA") { startCamera() }, LinearLayout.LayoutParams(0, 48, 1f).apply { leftMargin = 5; topMargin = 10 })
        root.addView(controls)

        aiStatus = TextView(this).apply {
            text = "LOCAL AI: checking model…"; setTextColor(Color.rgb(139, 158, 181))
            textSize = 11f; setPadding(2, 8, 2, 4)
        }
        root.addView(aiStatus)
        root.addView(TextView(this).apply {
            text = "DETECTED NETWORKS"; setTextColor(Color.rgb(119, 190, 225))
            textSize = 11f; letterSpacing = 0.12f; setPadding(0, 8, 0, 5)
        })
        networkList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(networkList, LinearLayout.LayoutParams(-1, 100))
        setContentView(root)
    }

    private fun metricCard(label: String, value: String) = TextView(this).apply {
        text = label + "\n" + value; setTextColor(Color.WHITE); textSize = 12f
        setLineSpacing(5f, 1f); setPadding(10, 9, 6, 8)
        background = android.graphics.drawable.GradientDrawable().apply {
            setColor(Color.rgb(13, 24, 42)); cornerRadius = 14f
            setStroke(1, Color.rgb(27, 55, 78))
        }
    }
    private fun action(label: String, tap: () -> Unit) = Button(this).apply {
        text = label; textSize = 10f; isAllCaps = false; setTextColor(Color.WHITE)
        backgroundTintList = android.content.res.ColorStateList.valueOf(Color.rgb(13, 87, 125))
        setOnClickListener { tap() }
    }

    private fun requestPermissions() {
        val missing = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) missing.add(Manifest.permission.CAMERA)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) missing.add(Manifest.permission.ACCESS_FINE_LOCATION)
        if (missing.isNotEmpty()) permissions.launch(missing.toTypedArray()) else { startCamera(); refreshWifi() }
    }
    private fun startCamera() {
        if (!::previewView.isInitialized || ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            try {
                val provider = future.get()
                val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
                provider.unbindAll()
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview)
            } catch (e: Exception) { Toast.makeText(this, "Camera error: " + e.localizedMessage, Toast.LENGTH_LONG).show() }
        }, ContextCompat.getMainExecutor(this))
    }
    private fun scanWifi() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Grant location permission to read Wi-Fi scan results", Toast.LENGTH_LONG).show(); return
        }
        try {
            val started = wifiManager.startScan()
            if (!started) refreshWifi()
            Toast.makeText(this, if (started) "Wi-Fi scan requested" else "Showing latest Android-allowed scan results", Toast.LENGTH_SHORT).show()
        } catch (_: SecurityException) { Toast.makeText(this, "Wi-Fi scan permission unavailable", Toast.LENGTH_SHORT).show() }
    }
    private fun refreshWifi() {
        try {
            networks = wifiManager.scanResults.sortedByDescending { it.level }
            val strongest = networks.firstOrNull()
            wifiDbm = strongest?.level ?: -100
            frequencyMhz = strongest?.frequency ?: 0
        } catch (_: SecurityException) { networks = emptyList(); wifiDbm = -100; frequencyMhz = 0 }
        updateMetrics()
        renderNetworks()
    }
    private fun updateMetrics() {
        if (!::signalValue.isInitialized) return
        signalValue.text = "SIGNAL LEVEL\n" + if (wifiDbm > -100) "$wifiDbm dBm" else "No scan data"
        frequencyValue.text = "CENTER FREQUENCY\n" + if (frequencyMhz > 0) "$frequencyMhz MHz" else "— MHz"
        networkCount.text = "ACCESS POINTS\n" + networks.size + " found"
        if (::overlay.isInitialized) overlay.updateReadings(magnetic, wifiDbm, frequencyMhz)
    }
    private fun renderNetworks() {
        if (!::networkList.isInitialized) return
        networkList.removeAllViews()
        if (networks.isEmpty()) {
            networkList.addView(TextView(this).apply {
                text = "No scan results yet. Tap SCAN WI-FI. Android may throttle scans."
                setTextColor(Color.rgb(150, 164, 183)); textSize = 11f; setPadding(2, 8, 2, 4)
            }); return
        }
        networks.take(3).forEach { ap ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            row.addView(TextView(this).apply {
                text = ap.SSID.ifBlank { "Hidden network" }; setTextColor(Color.WHITE); textSize = 12f
            }, LinearLayout.LayoutParams(0, 28, 1f))
            row.addView(TextView(this).apply {
                text = ap.frequency.toString() + " MHz  •  " + ap.level + " dBm"
                setTextColor(Color.rgb(104, 199, 240)); textSize = 11f
            })
            networkList.addView(row)
        }
    }
    private fun runLocalAiStatus() {
        if (aiLoading) return
        if (!::overlay.isInitialized || overlay.width <= 0 || overlay.height <= 0) {
            Toast.makeText(this, "Wave view is not ready", Toast.LENGTH_SHORT).show()
            return
        }
        aiLoading = true
        aiStatus.text = "LOCAL AI: running offline enhancement…"
        Thread {
            val result = try {
                val engine = aiEnhancer ?: LocalAiEnhancer(this).also { aiEnhancer = it }
                if (!engine.isReady()) null else {
                    val source = Bitmap.createBitmap(overlay.width, overlay.height, Bitmap.Config.ARGB_8888)
                    overlay.draw(Canvas(source))
                    engine.enhance(source)
                }
            } catch (e: Exception) { null }
            runOnUiThread {
                aiLoading = false
                if (result == null) {
                    aiStatus.text = "LOCAL AI: model unavailable or incompatible"
                    Toast.makeText(this, "Offline model could not enhance this frame", Toast.LENGTH_LONG).show()
                } else {
                    aiStatus.text = "LOCAL AI: enhanced locally • original sensor values unchanged"
                    val image = ImageView(this).apply {
                        setImageBitmap(result)
                        adjustViewBounds = true
                        scaleType = ImageView.ScaleType.FIT_CENTER
                    }
                    AlertDialog.Builder(this)
                        .setTitle("FIELD VISION • LOCAL AI")
                        .setMessage("Offline super-resolution of the rendered visualization. This does not add or infer RF measurements.")
                        .setView(image)
                        .setPositiveButton("CLOSE", null)
                        .show()
                }
            }
        }.start()
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type == Sensor.TYPE_MAGNETIC_FIELD) {
            magnetic = FieldMath.magnitude(event.values[0], event.values[1], event.values[2])
            updateMetrics()
        }
    }
    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    override fun onResume() {
        super.onResume()
        sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
    }
    override fun onPause() { sensorManager.unregisterListener(this); super.onPause() }
    override fun onDestroy() {
        if (receiverRegistered) unregisterReceiver(wifiReceiver)
        aiEnhancer?.close()
        super.onDestroy()
    }
}
