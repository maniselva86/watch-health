package com.example.watchhealth

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.TextView
import androidx.health.services.client.HealthServices
import androidx.health.services.client.data.PassiveListenerConfig
import androidx.health.services.client.data.DataType

class MainActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        setContentView(TextView(this).apply {
            text = "WatchHealth\nrecording in background"; textSize = 15f; gravity = Gravity.CENTER
        })
        requestPermissions(arrayOf(Manifest.permission.BODY_SENSORS, Manifest.permission.ACTIVITY_RECOGNITION, Manifest.permission.POST_NOTIFICATIONS), 1)
    }

    override fun onRequestPermissionsResult(c: Int, p: Array<out String>, r: IntArray) {
        if (c == 1) requestPermissions(arrayOf(Manifest.permission.BODY_SENSORS_BACKGROUND), 2)
        else {
            startForegroundService(Intent(this, SensorService::class.java))
            try {
                HealthServices.getClient(this).passiveMonitoringClient.setPassiveListenerServiceAsync(
                    PassiveService::class.java,
                    PassiveListenerConfig.builder().setDataTypes(setOf<DataType<*, *>>(
                        DataType.STEPS_DAILY, DataType.CALORIES_DAILY,
                        DataType.DISTANCE_DAILY, DataType.FLOORS_DAILY)).build())
            } catch (_: Exception) {}
        }
    }
}
