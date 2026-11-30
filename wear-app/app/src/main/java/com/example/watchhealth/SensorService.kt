package com.example.watchhealth

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant

// Records heart rate + steps in the background. Readings are saved to a file
// first, then uploaded in batches, so nothing is lost while offline.
class SensorService : Service(), SensorEventListener {
    private val lock = Store.lock
    private val h = Handler(Looper.getMainLooper())
    private lateinit var file: File
    private var lastHr = 0L
    private var lastSt = 0L

    override fun onBind(i: Intent?): IBinder? = null
    override fun onStartCommand(i: Intent?, f: Int, id: Int) = START_STICKY

    override fun onCreate() {
        super.onCreate()
        file = File(filesDir, "pending.jsonl")
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("rec", "Recording", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, "rec").setContentTitle("WatchHealth")
            .setContentText("Recording").setSmallIcon(android.R.drawable.ic_menu_info_details).setOngoing(true).build()
        startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH)
        val sm = getSystemService(SENSOR_SERVICE) as SensorManager
        listOf(Sensor.TYPE_HEART_RATE, Sensor.TYPE_STEP_COUNTER).forEach { t ->
            sm.getDefaultSensor(t)?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
        }
        h.postDelayed(object : Runnable {
            override fun run() { Thread { flush() }.start(); h.postDelayed(this, 60_000) }
        }, 15_000)
    }

    override fun onDestroy() {
        (getSystemService(SENSOR_SERVICE) as SensorManager).unregisterListener(this)
        super.onDestroy()
    }

    override fun onSensorChanged(e: SensorEvent) {
        val hr = e.sensor.type == Sensor.TYPE_HEART_RATE
        val v = e.values[0]
        val now = System.currentTimeMillis()
        if (hr) { if (v <= 0f || now - lastHr < 30_000) return; lastHr = now }
        else { if (now - lastSt < 30_000) return; lastSt = now }
        val o = JSONObject().put("metric", if (hr) "heart_rate" else "steps")
            .put("value", v.toDouble()).put("ts", Instant.now().toString())
        synchronized(lock) { file.appendText(o.toString() + "\n") }
    }

    override fun onAccuracyChanged(s: Sensor?, a: Int) {}

    private fun flush() {
        val batch = synchronized(lock) {
            if (file.exists()) file.readLines().filter { it.isNotBlank() }.take(500) else emptyList()
        }
        if (batch.isEmpty()) return
        try {
            val c = URL(BuildConfig.SUPA_URL + "/rest/v1/readings").openConnection() as HttpURLConnection
            c.requestMethod = "POST"; c.doOutput = true
            c.connectTimeout = 15_000; c.readTimeout = 15_000
            c.setRequestProperty("apikey", BuildConfig.SUPA_KEY)
            c.setRequestProperty("Authorization", "Bearer " + BuildConfig.SUPA_KEY)
            c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(("[" + batch.joinToString(",") + "]").toByteArray()) }
            val ok = c.responseCode in 200..299
            c.disconnect()
            if (ok) synchronized(lock) {
                val rest = file.readLines().filter { it.isNotBlank() }.drop(batch.size)
                file.writeText(rest.joinToString("") { it + "\n" })
            }
        } catch (_: Exception) { /* offline: keep file, retry next minute */ }
    }
}
