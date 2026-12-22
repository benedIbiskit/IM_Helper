package io.github.benedibiskit.imhelper

import android.app.Application
import androidx.lifecycle.AndroidViewModel

internal class HomeViewModel(application: Application) : AndroidViewModel(application) {
    val historyStore = MetricHistoryStore(application)
    val waterIntakeStore = WaterIntakeStore(application)
    val stepCounterHistory = StepCounterHistory(application)

    fun normalizeMeasurement(metric: HealthMetric, input: String) =
        validateInput(metric, input)

    fun priorityMetric(): HealthMetric {
        val orderedMetrics = HealthMetric.values().toList()
        return orderedMetrics.firstOrNull { metric ->
            historyStore.hasMeasurements(metric) &&
                metric.status(getApplication<Application>(), historyStore.current(metric)) ==
                getApplication<Application>().getString(R.string.metric_status_check)
        } ?: orderedMetrics.firstOrNull { !historyStore.hasMeasurements(it) }
            ?: orderedMetrics.first()
    }
}
