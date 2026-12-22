package io.github.benedibiskit.imhelper

import android.content.Context
import android.util.Log
import androidx.annotation.ColorInt
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.graphics.toColorInt
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class HealthMetric(
    val key: String,
    @StringRes val titleRes: Int,
    @StringRes val unitRes: Int,
    @DrawableRes val iconRes: Int,
    @ColorInt val accentColor: Int,
    @ColorInt val softColor: Int,
    val initialValue: String,
    @StringRes val targetRes: Int,
    @StringRes val descriptionRes: Int,
    @StringRes val adviceRes: Int
) {
    PULSE(
        "pulse", R.string.metric_pulse, R.string.pulse_unit, R.drawable.pulse_image,
        "#8D1F3D".toColorInt(), "#F5E6EA".toColorInt(), "0",
        R.string.pulse_target, R.string.pulse_description, R.string.pulse_advice
    ),
    PRESSURE(
        "pressure", R.string.metric_pressure, R.string.pressure_unit, R.drawable.pressure_image,
        "#3686C9".toColorInt(), "#EAF3FB".toColorInt(), "0/0",
        R.string.pressure_target, R.string.pressure_description, R.string.pressure_advice
    ),
    GLUCOSE(
        "glucose", R.string.metric_glucose, R.string.glucose_unit, R.drawable.glucose_image,
        "#8060A8".toColorInt(), "#F2ECF8".toColorInt(), "0.0",
        R.string.glucose_target, R.string.glucose_description, R.string.glucose_advice
    ),
    SPO2(
        "spo2", R.string.metric_spo2, R.string.spo2_unit, R.drawable.oxygen_pressure,
        "#199D78".toColorInt(), "#E5F5F0".toColorInt(), "0",
        R.string.spo2_target, R.string.spo2_description, R.string.spo2_advice
    );

    fun formattedValue(raw: String): String = if (this == SPO2) "$raw%" else raw

    fun status(context: Context, raw: String, hasMeasurement: Boolean = true): String {
        if (!hasMeasurement) return context.getString(R.string.metric_status_unknown)
        val values = raw.split("/", limit = 2)
        val primary = values.first().toDoubleOrNull() ?: return context.getString(R.string.metric_status_unknown)
        val inRange = when (this) {
            PULSE -> primary in 60.0..100.0
            PRESSURE -> {
                val diastolic = values.getOrNull(1)?.toDoubleOrNull() ?: return context.getString(R.string.metric_status_unknown)
                primary in 90.0..139.0 && diastolic in 60.0..89.0
            }
            GLUCOSE -> primary in 3.9..5.5
            SPO2 -> primary in 95.0..100.0
        }
        val goodStatus = if (this == PULSE) R.string.pulse_status else R.string.metric_status_good
        return context.getString(if (inRange) goodStatus else R.string.metric_status_check)
    }

    fun recommendation(context: Context, raw: String, hasMeasurement: Boolean): String =
        when {
            !hasMeasurement -> context.getString(R.string.metric_no_measurement_advice)
            status(context, raw) == context.getString(R.string.metric_status_check) ->
                context.getString(R.string.metric_out_of_range_advice)
            else -> context.getString(adviceRes)
        }

    fun trend(previous: String, current: String): String {
        val oldValue = previous.substringBefore('/').replace(',', '.').toDoubleOrNull() ?: return "—"
        val newValue = current.substringBefore('/').replace(',', '.').toDoubleOrNull() ?: return "—"
        val difference = newValue - oldValue
        if (difference == 0.0) return "—  без изменений"
        val amount = if (difference % 1.0 == 0.0) {
            difference.toInt().toString()
        } else {
            String.format(java.util.Locale.getDefault(), "%.1f", difference)
        }
        val arrow = if (difference > 0) "↗" else "↘"
        return "$arrow  ${if (difference > 0) "+" else ""}$amount"
    }
}

class MetricHistoryStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "health_metric_history",
        Context.MODE_PRIVATE
    )

    fun current(metric: HealthMetric): String =
        readRecords(metric).lastOrNull()?.value ?: metric.initialValue

    fun history(metric: HealthMetric): List<String> = readRecords(metric).map { it.value }

    fun historyDates(metric: HealthMetric): List<String> = readRecords(metric).map { it.date }

    fun hasMeasurements(metric: HealthMetric): Boolean = readRecords(metric).isNotEmpty()

    fun previous(metric: HealthMetric): String {
        val records = readRecords(metric)
        return records.getOrNull(records.lastIndex - 1)?.value ?: records.lastOrNull()?.value
            ?: metric.initialValue
    }

    fun timestamp(metric: HealthMetric): String = readRecords(metric).lastOrNull()?.time.orEmpty()

    fun date(metric: HealthMetric): String = readRecords(metric).lastOrNull()?.date.orEmpty()

    fun save(
        metric: HealthMetric,
        value: String,
        timestamp: String,
        measuredAt: Date = Date()
    ) {
        val date = SimpleDateFormat(DATE_FORMAT, Locale.US).format(measuredAt)
        val updatedRecords = readRecords(metric)
            .filterNot { it.date == date }
            .plus(MetricReading(value, date, timestamp))
            .filter { it.date >= firstDateInWindow() }
            .sortedBy { it.date }
            .takeLast(MAX_DAILY_READINGS)
        val serialized = JSONArray().apply {
            updatedRecords.forEach { record ->
                put(
                    JSONObject()
                        .put("value", record.value)
                        .put("date", record.date)
                        .put("time", record.time)
                )
            }
        }
        preferences.edit()
            .putString(historyKey(metric), serialized.toString())
            .remove("${metric.key}_current")
            .remove("${metric.key}_previous")
            .remove("${metric.key}_time")
            .apply()
    }

    fun clearAll() {
        check(preferences.edit().clear().commit()) {
            "Unable to clear saved health metric history."
        }
    }

    private fun readRecords(metric: HealthMetric): List<MetricReading> {
        val saved = preferences.getString(historyKey(metric), null) ?: return legacyReading(metric)
        return try {
            val array = JSONArray(saved)
            (0 until array.length()).map { index ->
                val item = array.getJSONObject(index)
                MetricReading(
                    value = item.getString("value"),
                    date = item.getString("date"),
                    time = item.getString("time")
                )
            }.filter { it.date >= firstDateInWindow() }
                .sortedBy { it.date }
                .takeLast(MAX_DAILY_READINGS)
        } catch (error: JSONException) {
            Log.w(TAG, "Migrating legacy metric history for ${metric.key}", error)
            legacyReading(metric)
        }
    }

    private fun legacyReading(metric: HealthMetric): List<MetricReading> {
        val value = legacyCurrent(metric) ?: return emptyList()
        val time = preferences.getString("${metric.key}_time", null) ?: return emptyList()
        val date = SimpleDateFormat(DATE_FORMAT, Locale.US).format(Date())
        return listOf(MetricReading(value, date, time))
    }

    private fun legacyCurrent(metric: HealthMetric): String? =
        preferences.getString("${metric.key}_current", null)

    private fun historyKey(metric: HealthMetric): String = "${metric.key}_history"

    private fun firstDateInWindow(): String {
        val date = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, -(MAX_DAILY_READINGS - 1))
        }.time
        return SimpleDateFormat(DATE_FORMAT, Locale.US).format(date)
    }

    private data class MetricReading(
        val value: String,
        val date: String,
        val time: String
    )

    private companion object {
        const val MAX_DAILY_READINGS = 7
        const val DATE_FORMAT = "yyyy-MM-dd"
        const val TAG = "MetricHistoryStore"
    }
}
