package com.example.watchhealth

import androidx.health.services.client.PassiveListenerService
import androidx.health.services.client.data.DataPointContainer
import androidx.health.services.client.data.DataType
import org.json.JSONObject
import java.io.File
import java.time.Instant

// Receives Samsung/Wear OS daily totals (steps, calories, distance, floors)
// and adds them to the same upload queue as the sensor readings.
class PassiveService : PassiveListenerService() {
    override fun onNewDataPointsReceived(dataPoints: DataPointContainer) {
        val names = mapOf<DataType<*, *>, String>(
            DataType.STEPS_DAILY to "steps_day",
            DataType.CALORIES_DAILY to "calories_day",
            DataType.DISTANCE_DAILY to "distance_day",
            DataType.FLOORS_DAILY to "floors_day"
        )
        val ts = Instant.now().toString()
        val out = StringBuilder()
        for (p in dataPoints.intervalDataPoints) {
            val m = names[p.dataType] ?: continue
            val v = (p.value as? Number)?.toDouble() ?: continue
            out.append(JSONObject().put("metric", m).put("value", v).put("ts", ts)).append("\n")
        }
        if (out.isNotEmpty()) synchronized(Store.lock) {
            File(filesDir, "pending.jsonl").appendText(out.toString())
        }
    }
}
