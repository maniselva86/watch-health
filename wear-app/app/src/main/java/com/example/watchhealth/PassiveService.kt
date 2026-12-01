package com.example.watchhealth

import android.os.SystemClock
import androidx.health.services.client.PassiveListenerService
import androidx.health.services.client.data.DataPointContainer
import androidx.health.services.client.data.DataType
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

// Receives Wear OS daily totals (steps, calories, distance, floors) and adds
// them to the upload queue. Each point is stamped with the time it was
// measured, and points that belong to an earlier day are dropped, so a stale
// total from yesterday is never saved as today's.
class PassiveService : PassiveListenerService() {
    override fun onNewDataPointsReceived(dataPoints: DataPointContainer) {
        val names = mapOf<DataType<*, *>, String>(
            DataType.STEPS_DAILY to "steps_day",
            DataType.CALORIES_DAILY to "calories_day",
            DataType.DISTANCE_DAILY to "distance_day",
            DataType.FLOORS_DAILY to "floors_day"
        )
        val now = Instant.now()
        val boot = Instant.ofEpochMilli(System.currentTimeMillis() - SystemClock.elapsedRealtime())
        val midnight = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant()
        val out = StringBuilder()
        for (p in dataPoints.intervalDataPoints) {
            val m = names[p.dataType] ?: continue
            val v = (p.value as? Number)?.toDouble() ?: continue
            val start = boot.plus(p.startDurationFromBoot)
            var end = boot.plus(p.endDurationFromBoot)
            if (start.isBefore(midnight.minusSeconds(60))) continue // yesterday's total
            if (end.isAfter(now)) end = now
            out.append(JSONObject().put("metric", m).put("value", v).put("ts", end.toString())).append("\n")
        }
        if (out.isNotEmpty()) synchronized(Store.lock) {
            File(filesDir, "pending.jsonl").appendText(out.toString())
        }
    }
}
