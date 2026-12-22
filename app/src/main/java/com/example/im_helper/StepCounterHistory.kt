package io.github.benedibiskit.imhelper

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import androidx.core.graphics.toColorInt
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class DailyStepCount(val date: String, val steps: Int)

internal class StepCounterHistory(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES,
        Context.MODE_PRIVATE
    )
    private var activeDate: String? = null
    private var activeBaseline = 0L
    private var activeSteps = 0
    private var lastPersistedSteps = -1
    private var lastPersistedAt = 0L

    fun today(): Int {
        val today = todayKey()
        if (activeDate == today) return activeSteps
        return history().lastOrNull { it.date == today }?.steps ?: 0
    }

    fun history(): List<DailyStepCount> {
        val saved = preferences.getString(KEY_HISTORY, null) ?: return emptyList()
        return try {
            val array = JSONArray(saved)
            (0 until array.length()).map { index ->
                val item = array.getJSONObject(index)
                DailyStepCount(item.getString("date"), item.getInt("steps"))
            }.filter { it.date >= firstDateInWindow() }
                .sortedBy(DailyStepCount::date)
                .takeLast(MAX_DAILY_READINGS)
        } catch (error: JSONException) {
            android.util.Log.w(TAG, "Unable to read step history.", error)
            emptyList()
        }
    }

    fun recordSensorTotal(totalSteps: Long): Int {
        val today = todayKey()
        if (today != activeDate) {
            val savedDate = preferences.getString(KEY_BASELINE_DATE, null)
            val savedBaseline = preferences.getLong(KEY_BASELINE, -1L)
            activeBaseline = if (savedDate == today && savedBaseline in 0..totalSteps) {
                savedBaseline
            } else {
                totalSteps
            }
            activeDate = today
            activeSteps = history().lastOrNull { it.date == today }?.steps ?: 0
            lastPersistedSteps = if (savedDate == today) activeSteps else -1
        } else if (totalSteps < activeBaseline) {
            activeBaseline = totalSteps
            lastPersistedSteps = -1
        }
        activeSteps = (totalSteps - activeBaseline)
            .coerceAtLeast(0L)
            .coerceAtMost(Int.MAX_VALUE.toLong())
            .toInt()
        val now = SystemClock.elapsedRealtime()
        if (lastPersistedSteps < 0 ||
            activeSteps - lastPersistedSteps >= PERSIST_STEP_INTERVAL ||
            now - lastPersistedAt >= PERSIST_INTERVAL_MILLIS
        ) {
            persistCurrent()
        }
        return activeSteps
    }

    fun persistCurrent() {
        val today = activeDate ?: return
        if (activeSteps == lastPersistedSteps) return
        val records = history()
            .filterNot { it.date == today }
            .plus(DailyStepCount(today, activeSteps))
            .filter { it.date >= firstDateInWindow() }
            .sortedBy(DailyStepCount::date)
            .takeLast(MAX_DAILY_READINGS)
        val serialized = JSONArray().apply {
            records.forEach { record ->
                put(JSONObject().put("date", record.date).put("steps", record.steps))
            }
        }
        preferences.edit()
            .putString(KEY_BASELINE_DATE, today)
            .putLong(KEY_BASELINE, activeBaseline)
            .putString(KEY_HISTORY, serialized.toString())
            .apply()
        lastPersistedSteps = activeSteps
        lastPersistedAt = SystemClock.elapsedRealtime()
    }

    fun clearAll() {
        check(preferences.edit().clear().commit()) {
            "Unable to clear saved step history."
        }
        activeDate = null
        lastPersistedSteps = -1
        activeSteps = 0
        activeBaseline = 0L
        lastPersistedAt = 0L
    }

    private fun todayKey(): String = SimpleDateFormat(DATE_FORMAT, Locale.US).format(Date())

    private fun firstDateInWindow(): String {
        val date = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, -(MAX_DAILY_READINGS - 1))
        }.time
        return SimpleDateFormat(DATE_FORMAT, Locale.US).format(date)
    }

    private companion object {
        const val PREFERENCES = "step_counter_history"
        const val KEY_BASELINE_DATE = "baseline_date"
        const val KEY_BASELINE = "baseline"
        const val KEY_HISTORY = "history"
        const val DATE_FORMAT = "yyyy-MM-dd"
        const val MAX_DAILY_READINGS = 7
        const val PERSIST_STEP_INTERVAL = 100
        const val PERSIST_INTERVAL_MILLIS = 60_000L
        const val TAG = "StepCounterHistory"
    }
}

class StepHistoryChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {
    var history: List<DailyStepCount> = emptyList()
        set(value) {
            field = value
            invalidate()
        }

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = "#E8E2E4".toColorInt()
        strokeWidth = dp(1f)
        style = Paint.Style.STROKE
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ACCENT
        strokeWidth = dp(3f)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        style = Paint.Style.STROKE
    }
    private val pointPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ACCENT
        style = Paint.Style.FILL
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = "#8A7E83".toColorInt()
        textSize = dp(11f)
    }
    private val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = "#8A7E83".toColorInt()
        textSize = dp(14f)
        textAlign = Paint.Align.CENTER
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width == 0 || height == 0) return
        if (history.isEmpty()) {
            canvas.drawText(
                context.getString(R.string.steps_history_empty),
                width / 2f,
                height / 2f,
                emptyPaint
            )
            return
        }

        val left = dp(54f)
        val right = width - dp(8f)
        val top = dp(18f)
        val bottom = height - dp(30f)
        val plotHeight = bottom - top
        val plotWidth = right - left
        if (plotHeight <= 0f || plotWidth <= 0f) return

        val values = history.map { it.steps }
        val roundedMaximum = (((values.maxOrNull() ?: 0).toLong() + 4999) / 5000 * 5000)
            .coerceAtLeast(5000L)
        val labels = listOf(roundedMaximum, roundedMaximum / 2, 0L)
        labels.forEachIndexed { index, value ->
            val y = top + plotHeight * index / (labels.lastIndex)
            canvas.drawLine(left, y, right, y, gridPaint)
            canvas.drawText(value.toString(), 0f, y + labelPaint.textSize * 0.35f, labelPaint)
        }

        val xPositions = history.indices.map { index ->
            left + if (history.size == 1) plotWidth / 2f else plotWidth * index / history.lastIndex
        }
        val path = Path()
        history.forEachIndexed { index, record ->
            val y = bottom - record.steps.toFloat() / roundedMaximum.toFloat() * plotHeight
            if (index == 0) path.moveTo(xPositions[index], y) else path.lineTo(xPositions[index], y)
            canvas.drawCircle(xPositions[index], y, dp(4f), pointPaint)
            val date = SimpleDateFormat("dd.MM", Locale.US)
                .format(SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(record.date) ?: Date())
            canvas.drawText(date, xPositions[index] - labelPaint.measureText(date) / 2f, height - dp(5f), labelPaint)
        }
        canvas.drawPath(path, linePaint)
    }

    private fun dp(value: Float): Float = value * resources.displayMetrics.density

    private companion object {
        val ACCENT = "#199D78".toColorInt()
    }
}
