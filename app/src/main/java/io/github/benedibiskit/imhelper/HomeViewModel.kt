package io.github.benedibiskit.imhelper

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal class HomeViewModel(application: Application) : AndroidViewModel(application) {
    private val historyStore = MetricHistoryStore(application)
    val waterIntakeStore = WaterIntakeStore(application)
    val stepCounterHistory = StepCounterHistory(application)

    fun snapshot(metric: HealthMetric) = historyStore.snapshot(metric)

    fun recordMeasurement(metric: HealthMetric, input: String, measuredAtMillis: Long? = null): String? {
        val value = validateInput(metric, input) ?: return null
        val measuredAt = measuredAtMillis?.let(::Date) ?: Date()
        val timestamp = SimpleDateFormat("HH:mm", Locale.getDefault()).format(measuredAt)
        historyStore.save(metric, value, timestamp, measuredAt)
        return value
    }

    fun priorityMetric(): MetricSnapshot {
        val app = getApplication<Application>()
        val check = app.getString(R.string.metric_status_check)
        val readings = HealthMetric.values().map(::snapshot)
        return readings.firstOrNull { it.hasMeasurements && it.metric.status(app, it.current) == check }
            ?: readings.firstOrNull { !it.hasMeasurements }
            ?: readings.first()
    }
}
