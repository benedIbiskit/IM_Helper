package io.github.benedibiskit.imhelper

import android.Manifest
import android.app.Dialog
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.LocaleList
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.core.graphics.toColorInt
import com.google.android.material.card.MaterialCardView
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Calendar
import java.util.Locale

class HomeFragment : Fragment() {

    private lateinit var historyStore: MetricHistoryStore
    private lateinit var waterIntakeStore: WaterIntakeStore
    private lateinit var stepCounterHistory: StepCounterHistory
    private var sensorManager: SensorManager? = null
    private var stepCounterSensor: Sensor? = null
    private val dateHandler = Handler(Looper.getMainLooper())
    private val dateRefresh = object : Runnable {
        override fun run() {
            stepCounterHistory.persistCurrent()
            updateTodayDate()
            scheduleDateRefresh()
        }
    }
    private var metricDialog: Dialog? = null
    private var metricDialogContent: View? = null
    private var metricDialogMetric: HealthMetric? = null
    private var bluetoothManager: MedicalBluetoothManager? = null
    private var bluetoothDialogContent: View? = null
    private var recommendationsDialogContent: View? = null
    private val connectedBluetoothDevices = mutableSetOf<String>()
    private val stepPermissionRequest =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                startStepCounter()
            } else {
                updateStepCounterStatus(R.string.steps_permission_denied)
            }
        }
    private val stepCounterListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val totalSteps = event.values.firstOrNull()?.toLong() ?: return
            val todaySteps = stepCounterHistory.recordSensorTotal(totalSteps)
            view?.let { renderStepCounter(it, todaySteps) }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }
    private val bluetoothPermissionRequest =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            if (bluetoothDialogContent != null && result.isNotEmpty() && result.values.all { it }) {
                bluetoothManager?.startScan()
            } else if (bluetoothDialogContent != null) {
                bluetoothDialogContent?.findViewById<TextView>(R.id.tvBluetoothDialogStatus)?.text =
                    getString(R.string.bluetooth_scan_permission_denied)
            }
        }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.fragment_home, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        historyStore = MetricHistoryStore(requireContext())
        waterIntakeStore = WaterIntakeStore(requireContext())
        stepCounterHistory = StepCounterHistory(requireContext())

        bindMetricCard(view, HealthMetric.PULSE, R.id.cardPulse, R.id.tvPulseValue)
        bindMetricCard(view, HealthMetric.PRESSURE, R.id.cardPressure, R.id.tvPressureValue)
        bindMetricCard(view, HealthMetric.GLUCOSE, R.id.cardGlucose, R.id.tvGlucoseValue)
        bindMetricCard(view, HealthMetric.SPO2, R.id.cardSpo2, R.id.tvSpo2Value)
        bindHomeRecommendation(view)
        bindWaterCounter(view)
        bindStepCounter(view)

        view.findViewById<View>(R.id.cardRecommendations).setOnClickListener {
            showRecommendations()
        }
        view.findViewById<View>(R.id.cardBluetooth).setOnClickListener {
            showBluetoothDevices()
        }
        view.findViewById<View>(R.id.btnFindBluetooth).setOnClickListener {
            showBluetoothDevices()
        }
    }

    override fun onDestroyView() {
        dateHandler.removeCallbacks(dateRefresh)
        sensorManager?.unregisterListener(stepCounterListener)
        bluetoothManager?.close()
        bluetoothManager = null
        bluetoothDialogContent = null
        recommendationsDialogContent = null
        metricDialog = null
        metricDialogContent = null
        metricDialogMetric = null
        super.onDestroyView()
    }

    override fun onResume() {
        super.onResume()
        updateTodayDate()
        scheduleDateRefresh()
        view?.let {
            renderWaterCounter(it)
            startStepCounter()
        }
    }

    override fun onPause() {
        dateHandler.removeCallbacks(dateRefresh)
        if (::stepCounterHistory.isInitialized) {
            stepCounterHistory.persistCurrent()
        }
        sensorManager?.unregisterListener(stepCounterListener)
        super.onPause()
    }

    private fun updateTodayDate() {
        view?.findViewById<TextView>(R.id.tvDate)?.text =
            SimpleDateFormat("EEEE, d MMMM", Locale.forLanguageTag("ru"))
                .format(Date())
                .replaceFirstChar { character ->
                    if (character.isLowerCase()) character.titlecase(Locale.forLanguageTag("ru"))
                    else character.toString()
                }
    }

    private fun scheduleDateRefresh() {
        dateHandler.removeCallbacks(dateRefresh)
        val nextDay = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 1)
            set(Calendar.MILLISECOND, 0)
        }
        dateHandler.postDelayed(
            dateRefresh,
            (nextDay.timeInMillis - System.currentTimeMillis()).coerceAtLeast(1_000L)
        )
    }

    private fun bindWaterCounter(root: View) {
        root.findViewById<View>(R.id.btnWaterPlusHome).setOnClickListener {
            saveWaterIntake(waterIntakeStore.addGlass())
        }
        root.findViewById<View>(R.id.btnWaterMinusHome).setOnClickListener {
            saveWaterIntake(waterIntakeStore.removeGlass())
        }
        renderWaterCounter(root)
    }

    private fun saveWaterIntake(glasses: Int) {
        view?.let(::renderWaterCounter)
        recommendationsDialogContent?.let(::renderWaterCounter)
        val message = if (glasses == WATER_GOAL) {
            getString(R.string.water_goal_completed)
        } else {
            getString(R.string.water_progress_saved, glasses)
        }
        Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
    }

    private fun renderWaterCounter(root: View) {
        val glasses = waterIntakeStore.today()
        root.findViewById<TextView>(R.id.tvWaterProgressHome)?.text =
            getString(R.string.recommendation_water_progress, glasses)
        root.findViewById<TextView>(R.id.tvWaterProgress)?.text =
            getString(R.string.recommendation_water_progress, glasses)
    }

    private fun bindStepCounter(root: View) {
        val sensorService = requireContext().getSystemService(Context.SENSOR_SERVICE) as SensorManager
        sensorManager = sensorService
        stepCounterSensor = sensorService.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        root.findViewById<View>(R.id.cardSteps).setOnClickListener { showStepHistory() }
        root.findViewById<View>(R.id.btnEnableStepCounter).setOnClickListener {
            requestStepCounterPermission()
        }
        renderStepCounter(root, stepCounterHistory.today())
        if (stepCounterSensor == null) {
            updateStepCounterStatus(R.string.steps_sensor_unavailable)
            root.findViewById<View>(R.id.btnEnableStepCounter).visibility = View.GONE
        }
    }

    private fun requestStepCounterPermission() {
        if (stepCounterSensor == null) {
            updateStepCounterStatus(R.string.steps_sensor_unavailable)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.ACTIVITY_RECOGNITION
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            stepPermissionRequest.launch(Manifest.permission.ACTIVITY_RECOGNITION)
        } else {
            startStepCounter()
        }
    }

    private fun startStepCounter() {
        val sensor = stepCounterSensor ?: run {
            updateStepCounterStatus(R.string.steps_sensor_unavailable)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.ACTIVITY_RECOGNITION
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            updateStepCounterStatus(R.string.steps_permission_required)
            view?.findViewById<View>(R.id.btnEnableStepCounter)?.visibility = View.VISIBLE
            return
        }
        sensorManager?.registerListener(stepCounterListener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        updateStepCounterStatus(R.string.steps_sensor_active)
        view?.findViewById<View>(R.id.btnEnableStepCounter)?.visibility = View.GONE
    }

    private fun renderStepCounter(root: View, steps: Int) {
        root.findViewById<TextView>(R.id.tvStepsCount).text =
            resources.getQuantityString(R.plurals.steps_count, steps, steps)
        root.findViewById<ProgressBar>(R.id.progressSteps).progress =
            steps.coerceAtMost(STEPS_DAILY_GOAL)
        val status = when {
            stepCounterSensor == null -> R.string.steps_sensor_unavailable
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                ContextCompat.checkSelfPermission(
                    requireContext(),
                    Manifest.permission.ACTIVITY_RECOGNITION
                ) != PackageManager.PERMISSION_GRANTED -> R.string.steps_permission_required
            else -> R.string.steps_goal_progress
        }
        root.findViewById<TextView>(R.id.tvStepsStatus).text = if (status == R.string.steps_goal_progress) {
            getString(status, steps.coerceAtMost(STEPS_DAILY_GOAL), STEPS_DAILY_GOAL)
        } else {
            getString(status)
        }
        root.findViewById<View>(R.id.btnEnableStepCounter)?.visibility =
            if (status == R.string.steps_permission_required) View.VISIBLE else View.GONE
    }

    private fun updateStepCounterStatus(statusRes: Int) {
        view?.findViewById<TextView>(R.id.tvStepsStatus)?.setText(statusRes)
        if (statusRes == R.string.steps_permission_denied) {
            view?.findViewById<View>(R.id.btnEnableStepCounter)?.visibility = View.VISIBLE
        }
    }

    private fun showStepHistory() {
        stepCounterHistory.persistCurrent()
        val content = layoutInflater.inflate(R.layout.dialog_steps_history, null, false)
        val history = stepCounterHistory.history()
        val todaySteps = stepCounterHistory.today()
        content.findViewById<TextView>(R.id.tvStepsTodayDetails).text =
            resources.getQuantityString(R.plurals.steps_count, todaySteps, todaySteps)
        content.findViewById<StepHistoryChartView>(R.id.stepsHistoryChart).history = history
        val values = history.map(DailyStepCount::steps)
        content.findViewById<TextView>(R.id.tvStepsAverage).text = getString(
            R.string.steps_average,
            values.takeIf { it.isNotEmpty() }?.average()?.toInt() ?: 0
        )
        content.findViewById<TextView>(R.id.tvStepsBest).text = getString(
            R.string.steps_best,
            values.maxOrNull() ?: 0
        )
        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setView(content)
            .create()
        content.findViewById<MaterialButton>(R.id.btnCloseStepsHistory).setOnClickListener {
            dialog.dismiss()
        }
        configureContentDialog(dialog, 0.96f, 0.9f)
    }

    private fun bindMetricCard(root: View, metric: HealthMetric, cardId: Int, valueId: Int) {
        val card = root.findViewById<View>(cardId)
        val value = root.findViewById<TextView>(valueId)
        value.text = metric.formattedValue(historyStore.current(metric))
        card.setOnClickListener { showMetricDetails(metric) }
        card.contentDescription = getString(R.string.metric_card_content_description, getString(metric.titleRes))
    }

    private fun bindHomeRecommendation(root: View) {
        val orderedMetrics = HealthMetric.values().toList()
        val priorityMetric = orderedMetrics.firstOrNull { metric ->
            historyStore.hasMeasurements(metric) &&
                metric.status(requireContext(), historyStore.current(metric)) ==
                getString(R.string.metric_status_check)
        } ?: orderedMetrics.firstOrNull { !historyStore.hasMeasurements(it) }
            ?: orderedMetrics.first()
        val hasMeasurement = historyStore.hasMeasurements(priorityMetric)
        root.findViewById<TextView>(R.id.textView).text =
            getString(R.string.home_recommendation_title, getString(priorityMetric.titleRes))
        root.findViewById<TextView>(R.id.textView2).text =
            priorityMetric.recommendation(
                requireContext(),
                historyStore.current(priorityMetric),
                hasMeasurement
            )
    }

    private fun showMetricDetails(metric: HealthMetric) {
        val content = layoutInflater.inflate(R.layout.dialog_metric_details, null, false)
        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setView(content)
            .create()
        metricDialog = dialog
        metricDialogContent = content
        metricDialogMetric = metric

        bindMetricDetails(content, metric)
        content.findViewById<ImageButton>(R.id.btnCloseMetric).setOnClickListener { dialog.dismiss() }
        content.findViewById<MaterialButton>(R.id.btnEditMetric).setOnClickListener {
            showEditMetric(metric)
        }

        dialog.setOnShowListener {
            val display = resources.displayMetrics
            dialog.window?.apply {
                setBackgroundDrawableResource(android.R.color.transparent)
                setLayout((display.widthPixels * 0.96f).toInt(), (display.heightPixels * 0.92f).toInt())
                setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
            }
        }
        dialog.setOnDismissListener {
            metricDialog = null
            metricDialogContent = null
            metricDialogMetric = null
        }
        dialog.show()
    }

    private fun bindMetricDetails(content: View, metric: HealthMetric) {
        val current = historyStore.current(metric)
        val series = historyStore.history(metric)
        val dates = historyStore.historyDates(metric)
        val hasMeasurements = historyStore.hasMeasurements(metric)
        val previous = historyStore.previous(metric)
        val time = historyStore.timestamp(metric)
        val date = historyStore.date(metric)
        val accent = metric.accentColor
        val soft = metric.softColor

        content.findViewById<View>(R.id.metricIconBackground).background = roundedBackground(soft, 28f)
        content.findViewById<ImageView>(R.id.ivMetricIcon).apply {
            setImageResource(metric.iconRes)
            setColorFilter(accent)
        }
        content.findViewById<TextView>(R.id.tvMetricTitle).setText(metric.titleRes)
        content.findViewById<View>(R.id.latestMeasurement).background =
            roundedBackground(accent, 26f)
        content.findViewById<TextView>(R.id.tvMetricStatus).apply {
            text = metric.status(requireContext(), current, hasMeasurements)
        }
        content.findViewById<TextView>(R.id.tvLatestValue).text = current
        content.findViewById<TextView>(R.id.tvMetricUnit).setText(metric.unitRes)
        content.findViewById<TextView>(R.id.tvMetricTimestamp).text = if (!hasMeasurements) {
            getString(R.string.metric_no_measurement_timestamp)
        } else {
            val dateLabel = SimpleDateFormat("d MMM yyyy", Locale.forLanguageTag("ru"))
                .format(SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(date) ?: Date())
            val trend = if (series.size > 1) metric.trend(previous, current)
            else getString(R.string.metric_first_measurement)
            getString(R.string.metric_timestamp_format, dateLabel, time, trend)
        }

        val chart = content.findViewById<MetricHistoryChartView>(R.id.metricChart)
        chart.metric = metric
        chart.history = series
        chart.historyDates = dates
        content.findViewById<ImageView>(R.id.metricChartIcon).setColorFilter(accent)
        content.findViewById<View>(R.id.pressureLegend).visibility =
            if (metric == HealthMetric.PRESSURE) View.VISIBLE else View.GONE

        val numbers = series.mapNotNull { it.substringBefore('/').toDoubleOrNull() }
        val format = if (metric == HealthMetric.GLUCOSE) {
            DecimalFormat("0.#", DecimalFormatSymbols(Locale.US))
        } else {
            DecimalFormat("0")
        }
        val minValue = numbers.minOrNull()
        val maxValue = numbers.maxOrNull()
        val average = numbers.takeIf { it.isNotEmpty() }?.average()
        setStatistic(content, R.id.statMinimum, R.string.metric_minimum, minValue?.let(format::format) ?: "—", accent)
        setStatistic(content, R.id.statAverage, R.string.metric_average, average?.let(format::format) ?: "—", accent)
        setStatistic(content, R.id.statMaximum, R.string.metric_maximum, maxValue?.let(format::format) ?: "—", accent)

        content.findViewById<View>(R.id.targetPanel).background = roundedBackground(soft, 20f)
        content.findViewById<TextView>(R.id.tvTargetLabel).setTextColor(accent)
        content.findViewById<TextView>(R.id.tvMetricTarget).apply {
            setText(metric.targetRes)
            setTextColor(accent)
        }
        content.findViewById<TextView>(R.id.tvMetricDescription).setText(metric.descriptionRes)
        content.findViewById<TextView>(R.id.tvMetricAdvice).apply {
            text = metric.recommendation(requireContext(), current, hasMeasurements)
            setTextColor(accent)
        }
        content.findViewById<MaterialButton>(R.id.btnEditMetric).backgroundTintList =
            android.content.res.ColorStateList.valueOf(accent)
    }

    private fun setStatistic(
        content: View,
        containerId: Int,
        labelRes: Int,
        value: String,
        @androidx.annotation.ColorInt accent: Int
    ) {
        val container = content.findViewById<View>(containerId)
        container.findViewById<TextView>(R.id.tvStatLabel).setText(labelRes)
        container.findViewById<TextView>(R.id.tvStatValue).apply {
            text = value
            setTextColor(accent)
        }
    }

    private fun showEditMetric(metric: HealthMetric) {
        val content = layoutInflater.inflate(R.layout.dialog_metric_edit, null, false)
        val editDialog = MaterialAlertDialogBuilder(requireContext())
            .setView(content)
            .create()
        val input = content.findViewById<TextInputEditText>(R.id.etMetricValue)
        val inputLayout = content.findViewById<TextInputLayout>(R.id.tilMetricValue)

        content.findViewById<TextView>(R.id.tvEditMetricTitle).text =
            getString(R.string.metric_edit_title, getString(metric.titleRes))
        content.findViewById<TextView>(R.id.tvEditMetricLabel).text =
            getString(R.string.metric_value_label, getString(metric.unitRes))
        input.setText(historyStore.current(metric))
        input.inputType = when (metric) {
            HealthMetric.PRESSURE -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            HealthMetric.GLUCOSE -> InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            else -> InputType.TYPE_CLASS_NUMBER
        }
        if (metric == HealthMetric.PRESSURE) {
            input.setImeHintLocales(LocaleList.forLanguageTags("ru"))
        }

        content.findViewById<ImageButton>(R.id.btnCloseEditMetric).setOnClickListener { editDialog.dismiss() }
        content.findViewById<MaterialButton>(R.id.btnSaveMetric).apply {
            backgroundTintList = android.content.res.ColorStateList.valueOf(metric.accentColor)
            setOnClickListener {
                val value = validateInput(metric, input.text?.toString().orEmpty())
                if (value == null) {
                    inputLayout.error = getString(R.string.metric_save_error)
                    return@setOnClickListener
                }

                inputLayout.error = null
                val timestamp = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
                historyStore.save(metric, value, timestamp)
                refreshCard(metric)
                bindHomeRecommendation(requireView())
                metricDialogContent?.let { bindMetricDetails(it, metric) }
                editDialog.dismiss()
            }
        }

        editDialog.setOnShowListener {
            val display = resources.displayMetrics
            editDialog.window?.apply {
                setBackgroundDrawableResource(android.R.color.transparent)
                setLayout((display.widthPixels * 0.92f).toInt(), WindowManager.LayoutParams.WRAP_CONTENT)
                setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
            }
        }
        editDialog.show()
    }

    private fun validateInput(metric: HealthMetric, input: String): String? {
        val normalized = input.trim().replace(',', '.')
        return when (metric) {
            HealthMetric.PULSE -> normalized.toIntOrNull()
                ?.takeIf { it in 30..220 }?.toString()
            HealthMetric.SPO2 -> normalized.toIntOrNull()
                ?.takeIf { it in 50..100 }?.toString()
            HealthMetric.GLUCOSE -> normalized.toDoubleOrNull()
                ?.takeIf { it in 0.1..50.0 }
                ?.let { String.format(Locale.US, "%.1f", it) }
            HealthMetric.PRESSURE -> {
                val match = Regex("^(\\d{2,3})\\s*/\\s*(\\d{2,3})$").matchEntire(normalized)
                    ?: return null
                val systolic = match.groupValues[1].toIntOrNull() ?: return null
                val diastolic = match.groupValues[2].toIntOrNull() ?: return null
                if (systolic !in 50..250 || diastolic !in 30..150) null else "$systolic/$diastolic"
            }
        }
    }

    private fun refreshCard(metric: HealthMetric) {
        val valueId = when (metric) {
            HealthMetric.PULSE -> R.id.tvPulseValue
            HealthMetric.PRESSURE -> R.id.tvPressureValue
            HealthMetric.GLUCOSE -> R.id.tvGlucoseValue
            HealthMetric.SPO2 -> R.id.tvSpo2Value
        }
        view?.findViewById<TextView>(valueId)?.text =
            metric.formattedValue(historyStore.current(metric))
    }

    private fun roundedBackground(color: Int, radiusDp: Float): android.graphics.drawable.GradientDrawable =
        android.graphics.drawable.GradientDrawable().apply {
            setColor(color)
            cornerRadius = radiusDp * resources.displayMetrics.density
        }

    private fun showRecommendations() {
        val content = layoutInflater.inflate(R.layout.dialog_recommendations, null, false)
        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setView(content)
            .create()
        recommendationsDialogContent = content
        bindMetricRecommendations(content)
        renderWaterCounter(content)
        dialog.setOnDismissListener { recommendationsDialogContent = null }
        content.findViewById<View>(R.id.recommendationWaterCard).apply {
            visibility = View.VISIBLE
            setOnClickListener {
                saveWaterIntake(waterIntakeStore.addGlass())
            }
        }
        content.findViewById<View>(R.id.btnWaterPlusDialog).setOnClickListener {
            saveWaterIntake(waterIntakeStore.addGlass())
        }
        content.findViewById<View>(R.id.btnWaterMinusDialog).setOnClickListener {
            saveWaterIntake(waterIntakeStore.removeGlass())
        }
        content.findViewById<View>(R.id.recommendationWalkCard).visibility = View.VISIBLE
        content.findViewById<View>(R.id.recommendationSleepCard).visibility = View.VISIBLE
        content.findViewById<ImageButton>(R.id.btnCloseRecommendations).setOnClickListener {
            dialog.dismiss()
        }
        configureContentDialog(dialog, 0.96f, 0.92f)
    }

    private fun bindMetricRecommendations(content: View) {
        val recommendations = content.findViewById<LinearLayout>(R.id.metricRecommendationList)
        recommendations.removeAllViews()
        HealthMetric.values().forEach { metric ->
            val hasMeasurement = historyStore.hasMeasurements(metric)
            recommendations.addView(
                createMetricRecommendationCard(
                    metric,
                    historyStore.current(metric),
                    hasMeasurement
                )
            )
        }
    }

    private fun createMetricRecommendationCard(
        metric: HealthMetric,
        value: String,
        hasMeasurement: Boolean
    ): View {
        val card = MaterialCardView(requireContext()).apply {
            radius = dp(18f)
            cardElevation = 0f
            setCardBackgroundColor(android.graphics.Color.WHITE)
            strokeColor = "#EEE3E7".toColorInt()
            strokeWidth = dp(1f).toInt()
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(10f).toInt()
            }
        }
        val content = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            val padding = dp(16f).toInt()
            setPadding(padding, padding, padding, padding)
        }
        val title = TextView(requireContext()).apply {
            setText(metric.titleRes)
            setTextColor(metric.accentColor)
            textSize = 16f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        val description = TextView(requireContext()).apply {
            text = metric.recommendation(requireContext(), value, hasMeasurement)
            setTextColor("#6C6065".toColorInt())
            textSize = 14f
            setPadding(0, dp(7f).toInt(), 0, 0)
        }
        val status = TextView(requireContext()).apply {
            text = if (hasMeasurement) {
                getString(
                    R.string.metric_recommendation_value,
                    metric.formattedValue(value),
                    metric.status(requireContext(), value)
                )
            } else {
                getString(R.string.metric_recommendation_no_value)
            }
            setTextColor("#8A7E83".toColorInt())
            textSize = 12f
            setPadding(0, dp(8f).toInt(), 0, 0)
        }
        content.addView(title)
        content.addView(description)
        content.addView(status)
        card.addView(content)
        return card
    }

    private fun showBluetoothDevices() {
        val content = layoutInflater.inflate(R.layout.dialog_bluetooth_devices, null, false)
        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setView(content)
            .create()
        bluetoothDialogContent = content

        content.findViewById<View>(R.id.bluetoothExampleBand).visibility = View.GONE
        content.findViewById<View>(R.id.bluetoothExamplePressure).visibility = View.GONE
        content.findViewById<View>(R.id.bluetoothExampleSensor).visibility = View.GONE
        content.findViewById<TextView>(R.id.tvBluetoothEmpty).visibility = View.VISIBLE
        content.findViewById<LinearLayout>(R.id.bluetoothDeviceList).removeAllViews()

        content.findViewById<ImageButton>(R.id.btnCloseBluetooth).setOnClickListener {
            dialog.dismiss()
        }
        content.findViewById<ImageButton>(R.id.btnRefreshBluetooth).setOnClickListener {
            requestBluetoothScan()
        }
        dialog.setOnDismissListener {
            bluetoothManager?.stopScan()
            bluetoothDialogContent = null
        }
        ensureBluetoothManager()
        configureContentDialog(dialog, 0.96f, 0.92f)
        requestBluetoothScan()
    }

    private fun ensureBluetoothManager() {
        if (bluetoothManager != null) return
        bluetoothManager = MedicalBluetoothManager(requireContext(), object : MedicalBluetoothManager.Listener {
            override fun onDevicesChanged(devices: List<NearbyBluetoothDevice>) {
                renderBluetoothDevices(devices)
            }

            override fun onStatusChanged(message: String) {
                bluetoothDialogContent?.findViewById<TextView>(R.id.tvBluetoothDialogStatus)?.text = message
                bluetoothDialogContent?.let { content ->
                    val empty = content.findViewById<TextView>(R.id.tvBluetoothEmpty)
                    if (content.findViewById<LinearLayout>(R.id.bluetoothDeviceList).childCount == 0) {
                        empty.text = message
                    }
                }
                view?.findViewById<TextView>(R.id.tvBluetoothStatus)?.text = message
            }

            override fun onDeviceConnectionChanged(address: String, connected: Boolean) {
                if (connected) connectedBluetoothDevices.add(address)
                else connectedBluetoothDevices.remove(address)
                bluetoothManager?.let { renderBluetoothDevices(it.discoveredDevices()) }
            }

            override fun onMeasurement(metric: HealthMetric, value: String, measuredAtMillis: Long?) {
                val measuredAt = measuredAtMillis?.let(::Date) ?: Date()
                val timestamp = SimpleDateFormat("HH:mm", Locale.getDefault()).format(measuredAt)
                val validValue = validateInput(metric, value)
                if (validValue == null) {
                    if (isAdded) {
                        Toast.makeText(
                            requireContext(),
                            R.string.bluetooth_invalid_measurement,
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    return
                }
                if (!isAdded || view == null) return
                historyStore.save(metric, validValue, timestamp, measuredAt)
                refreshCard(metric)
                bindHomeRecommendation(requireView())
                if (metricDialogMetric == metric) {
                    metricDialogContent?.let { bindMetricDetails(it, metric) }
                }
                recommendationsDialogContent?.let(::bindMetricRecommendations)
                Toast.makeText(
                    requireContext(),
                    getString(R.string.bluetooth_measurement_received, getString(metric.titleRes), validValue),
                    Toast.LENGTH_SHORT
                ).show()
            }

            override fun onUnsupportedDevice(name: String) {
                Toast.makeText(
                    requireContext(),
                    getString(R.string.bluetooth_unsupported_device, name),
                    Toast.LENGTH_LONG
                ).show()
            }
        })
    }

    private fun requestBluetoothScan() {
        val adapter = BluetoothAdapter.getDefaultAdapter()
        if (adapter == null) {
            bluetoothDialogContent?.findViewById<TextView>(R.id.tvBluetoothDialogStatus)?.setText(
                R.string.bluetooth_no_adapter
            )
            return
        }
        val permissions = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        val missing = permissions.filter {
            ContextCompat.checkSelfPermission(requireContext(), it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            bluetoothPermissionRequest.launch(missing.toTypedArray())
        } else {
            if (!adapter.isEnabled) {
                bluetoothDialogContent?.findViewById<TextView>(R.id.tvBluetoothDialogStatus)?.setText(
                    R.string.bluetooth_enable_in_settings
                )
                Toast.makeText(requireContext(), R.string.bluetooth_enable_in_settings, Toast.LENGTH_SHORT).show()
                return
            }
            bluetoothManager?.startScan()
        }
    }

    private fun renderBluetoothDevices(devices: List<NearbyBluetoothDevice>) {
        val content = bluetoothDialogContent ?: return
        val list = content.findViewById<LinearLayout>(R.id.bluetoothDeviceList)
        val empty = content.findViewById<TextView>(R.id.tvBluetoothEmpty)
        list.removeAllViews()
        empty.visibility = if (devices.isEmpty()) View.VISIBLE else View.GONE
        if (devices.isEmpty()) {
            empty.setText(R.string.bluetooth_press_search)
            return
        }
        devices.forEach { device ->
            list.addView(createBluetoothDeviceRow(device))
        }
    }

    private fun createBluetoothDeviceRow(device: NearbyBluetoothDevice): View {
        val supported = device.isMedical
        val row = MaterialCardView(requireContext()).apply {
            radius = dp(18f)
            cardElevation = 0f
            setCardBackgroundColor(android.graphics.Color.WHITE)
            strokeColor = "#EEE3E7".toColorInt()
            strokeWidth = dp(1f).toInt()
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(10f).toInt()
            }
        }
        val line = LinearLayout(requireContext()).apply {
            gravity = android.view.Gravity.CENTER_VERTICAL
            orientation = LinearLayout.HORIZONTAL
            val padding = dp(14f).toInt()
            setPadding(padding, padding, padding, padding)
        }
        val labels = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val name = TextView(requireContext()).apply {
            text = device.name
            setTextColor("#24191D".toColorInt())
            textSize = 15f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        val description = TextView(requireContext()).apply {
            text = if (supported) {
                getString(
                    R.string.bluetooth_device_types,
                    device.medicalTypes.joinToString(),
                    getString(R.string.bluetooth_ble_profile)
                )
            } else {
                getString(R.string.bluetooth_not_medical)
            }
            setTextColor("#8A7E83".toColorInt())
            textSize = 12f
            setPadding(0, dp(4f).toInt(), 0, 0)
        }
        labels.addView(name)
        labels.addView(description)
        val button = MaterialButton(requireContext()).apply {
            text = when {
                !supported -> getString(R.string.bluetooth_device_unsupported)
                device.address in connectedBluetoothDevices -> getString(R.string.bluetooth_connected)
                else -> getString(R.string.bluetooth_device_connect)
            }
            isEnabled = supported && device.address !in connectedBluetoothDevices
            setAllCaps(false)
            if (supported) {
                setOnClickListener { bluetoothManager?.connect(device.address) }
            } else {
                isEnabled = true
                setOnClickListener { bluetoothManager?.connect(device.address) }
            }
        }
        line.addView(labels)
        line.addView(button)
        row.addView(line)
        row.setOnClickListener {
            if (!supported) bluetoothManager?.connect(device.address)
        }
        return row
    }

    private fun configureContentDialog(dialog: Dialog, widthFraction: Float, heightFraction: Float) {
        dialog.setOnShowListener {
            val display = resources.displayMetrics
            dialog.window?.apply {
                setBackgroundDrawableResource(android.R.color.transparent)
                setLayout(
                    (display.widthPixels * widthFraction).toInt(),
                    (display.heightPixels * heightFraction).toInt()
                )
                setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
            }
        }
        dialog.show()
    }

    private fun dp(value: Float): Float = value * resources.displayMetrics.density

    private companion object {
        const val WATER_GOAL = 8
        const val STEPS_DAILY_GOAL = 10_000
    }
}
