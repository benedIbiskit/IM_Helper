package io.github.benedibiskit.imhelper

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import android.view.MotionEvent
import androidx.core.graphics.toColorInt
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import java.text.SimpleDateFormat
import java.util.Locale

class MetricHistoryChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var metric: HealthMetric = HealthMetric.PULSE
        set(value) {
            field = value
            invalidate()
        }

    var history: List<String> = emptyList()
        set(value) {
            field = value
            selectedIndex = null
            invalidate()
        }

    var historyDates: List<String> = emptyList()
        set(value) {
            field = value
            invalidate()
        }

    private var selectedIndex: Int? = null
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = "#E8E2E4".toColorInt()
        strokeWidth = dp(1f)
        style = Paint.Style.STROKE
        pathEffect = android.graphics.DashPathEffect(floatArrayOf(dp(4f), dp(4f)), 0f)
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(3f)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val pointPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val holePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = "#FFFFFF".toColorInt()
        style = Paint.Style.FILL
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = "#8A7E83".toColorInt()
        textSize = dp(11f)
    }
    private val selectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = "#CFC6C9".toColorInt()
        strokeWidth = dp(1f)
    }
    private val tooltipBackgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = "#FFFFFF".toColorInt()
    }
    private val tooltipTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = "#24191D".toColorInt()
        textSize = dp(11f)
    }
    private val emptyTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = "#8A7E83".toColorInt()
        textSize = dp(14f)
        textAlign = Paint.Align.CENTER
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width == 0 || height == 0) return
        if (history.isEmpty()) {
            canvas.drawText(
                context.getString(R.string.metric_chart_empty),
                width / 2f,
                height / 2f,
                emptyTextPaint
            )
            return
        }

        val left = dp(36f)
        val right = width - dp(8f)
        val top = dp(16f)
        val bottom = height - dp(28f)
        val plotHeight = bottom - top
        val plotWidth = right - left
        if (plotHeight <= 0f || plotWidth <= 0f) return

        val series = history.takeLast(7).map(::valuesFor)
        val allValues = if (metric == HealthMetric.PRESSURE) {
            series.flatMap { values ->
                listOf(values[0], values.getOrElse(1) { values[0] } + 45.0)
            }
        } else {
            series.flatten()
        }
        val minimum = metric.axisMinimum(allValues)
        val maximum = metric.axisMaximum(allValues)
        val range = max(maximum - minimum, 1.0)
        val gridLabels = metric.gridLabels(minimum, maximum)

        gridLabels.forEachIndexed { index, label ->
            val y = top + plotHeight * index / (gridLabels.size - 1).coerceAtLeast(1)
            canvas.drawLine(left, y, right, y, gridPaint)
            canvas.drawText(label, 0f, y + labelPaint.textSize * 0.35f, labelPaint)
        }

        val xPositions = series.indices.map { index ->
            left + if (series.size == 1) plotWidth / 2f else plotWidth * index / (series.size - 1)
        }
        val colors = if (metric == HealthMetric.PRESSURE) {
            listOf(metric.accentColor, "#C9B9BE".toColorInt())
        } else {
            listOf(metric.accentColor)
        }

        val seriesCount = if (metric == HealthMetric.PRESSURE) 2 else 1
        repeat(seriesCount) { seriesIndex ->
            val path = Path()
            series.forEachIndexed { index, values ->
                val value = values[seriesIndex.coerceAtMost(values.lastIndex)] +
                    if (metric == HealthMetric.PRESSURE && seriesIndex == 1) 45.0 else 0.0
                val y = yFor(value, minimum, range, top, plotHeight)
                if (index == 0) path.moveTo(xPositions[index], y) else path.lineTo(xPositions[index], y)
            }
            linePaint.color = colors[seriesIndex]
            canvas.drawPath(path, linePaint)
            series.forEachIndexed { index, values ->
                val value = values[seriesIndex.coerceAtMost(values.lastIndex)] +
                    if (metric == HealthMetric.PRESSURE && seriesIndex == 1) 45.0 else 0.0
                val y = yFor(value, minimum, range, top, plotHeight)
                pointPaint.color = colors[seriesIndex]
                canvas.drawCircle(xPositions[index], y, dp(4f), pointPaint)
                canvas.drawCircle(xPositions[index], y, dp(2f), holePaint)
            }
        }

        xPositions.forEachIndexed { index, x ->
            val label = dateLabel(index)
            val labelWidth = labelPaint.measureText(label)
            canvas.drawText(label, x - labelWidth / 2f, height - dp(5f), labelPaint)
        }

        selectedIndex?.takeIf { it in series.indices }?.let { index ->
            val x = xPositions[index]
            canvas.drawLine(x, top, x, bottom, selectionPaint)
            val dateLabel = dateLabel(index)
            val measurementLabel = if (metric == HealthMetric.PRESSURE) {
                "${series[index].getOrElse(0) { 0.0 }.toInt()}/${series[index].getOrElse(1) { 0.0 }.toInt()} ${context.getString(metric.unitRes)}"
            } else {
                "${history.takeLast(7)[index]} ${context.getString(metric.unitRes)}"
            }
            val textWidth = max(labelPaint.measureText(dateLabel), tooltipTextPaint.measureText(measurementLabel))
            val boxWidth = min(textWidth + dp(20f), plotWidth)
            val boxHeight = dp(46f)
            val boxLeft = (x + dp(10f)).coerceAtMost(right - boxWidth).coerceAtLeast(left)
            val boxTop = top + dp(8f)
            canvas.drawRoundRect(
                boxLeft,
                boxTop,
                boxLeft + boxWidth,
                boxTop + boxHeight,
                dp(10f),
                dp(10f),
                tooltipBackgroundPaint
            )
            canvas.drawText(dateLabel, boxLeft + dp(10f), boxTop + dp(17f), labelPaint)
            tooltipTextPaint.color = metric.accentColor
            canvas.drawText(measurementLabel, boxLeft + dp(10f), boxTop + dp(35f), tooltipTextPaint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_UP && history.size > 1) {
            val left = dp(36f)
            val right = width - dp(8f)
            val position = ((event.x - left) / (right - left) * (history.takeLast(7).size - 1))
                .roundToInt()
                .coerceIn(0, history.takeLast(7).lastIndex)
            selectedIndex = position
            performClick()
            invalidate()
            return true
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun valuesFor(value: String): List<Double> {
        val values = value.split("/", limit = 2).mapNotNull { it.toDoubleOrNull() }
        return if (metric == HealthMetric.PRESSURE && values.size > 1) values else listOf(values.firstOrNull() ?: 0.0)
    }

    private fun dateLabel(index: Int): String {
        val date = historyDates.takeLast(7).getOrNull(index)
            ?: return "—"
        val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(date) ?: return "—"
        return SimpleDateFormat("d MMM", Locale.forLanguageTag("ru")).format(parsed)
    }

    private fun yFor(value: Double, minimum: Double, range: Double, top: Float, plotHeight: Float): Float =
        top + plotHeight * (1f - ((value - minimum) / range).toFloat())

    private fun HealthMetric.axisMinimum(values: List<Double>): Double {
        val minValue = values.minOrNull() ?: 0.0
        return when (this) {
            HealthMetric.PULSE -> min(69.0, minValue - 2.0)
            HealthMetric.PRESSURE -> 77.0
            HealthMetric.GLUCOSE -> min(3.9, minValue - 0.2)
            HealthMetric.SPO2 -> min(95.0, minValue - 1.0)
        }
    }

    private fun HealthMetric.axisMaximum(values: List<Double>): Double {
        val maxValue = values.maxOrNull() ?: 100.0
        return when (this) {
            HealthMetric.PULSE -> max(80.0, maxValue + 2.0)
            HealthMetric.PRESSURE -> max(130.0, maxValue + 5.0)
            HealthMetric.GLUCOSE -> max(7.6, maxValue + 0.2)
            HealthMetric.SPO2 -> max(101.0, maxValue + 1.0)
        }
    }

    private fun HealthMetric.gridLabels(minimum: Double, maximum: Double): List<String> {
        val divisions = if (this == HealthMetric.GLUCOSE) 2 else 3
        return (0..divisions).map { index ->
            val value = maximum - (maximum - minimum) * index / divisions
            if (this == HealthMetric.GLUCOSE) {
                String.format(Locale.US, "%.1f", value)
            } else {
                value.roundToInt().toString()
            }
        }
    }

    private fun dp(value: Float): Float = value * resources.displayMetrics.density
}
