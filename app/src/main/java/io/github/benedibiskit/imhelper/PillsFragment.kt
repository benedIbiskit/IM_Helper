package io.github.benedibiskit.imhelper

import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.ViewModelProvider
import com.google.android.material.materialswitch.MaterialSwitch
import java.time.LocalDate
import java.time.ZonedDateTime
import android.os.Bundle
import android.os.LocaleList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.core.widget.doAfterTextChanged
import android.widget.ArrayAdapter
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import java.util.Calendar
import java.util.Locale

class PillsFragment : Fragment() {

    private val model by lazy { ViewModelProvider(this)[PillsViewModel::class.java] }
    private val medicines get() = model.medicines
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        view?.let { renderMedicines() }
    }
    private var editDialog: androidx.appcompat.app.AlertDialog? = null
    private val nextDay = Runnable { refreshDay() }

    override fun onResume() {
        super.onResume()
        refreshDay()
    }

    private fun refreshDay() {
        model.refresh()
        renderMedicines()
        updateProgress()
        val now = ZonedDateTime.now()
        val tomorrow = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
        counter.removeCallbacks(nextDay)
        counter.postDelayed(nextDay, java.time.Duration.between(now, tomorrow).toMillis() + 100)
    }

    override fun onPause() {
        counter.removeCallbacks(nextDay)
        super.onPause()
    }

    override fun onDestroyView() {
        editDialog?.dismiss()
        editDialog = null
        super.onDestroyView()
    }
    private lateinit var medicineAdapter: MedicineAdapter
    private lateinit var counter: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var percent: TextView

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_pills, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        counter = view.findViewById(R.id.tvCounter)
        progressBar = view.findViewById(R.id.progressBar)
        percent = view.findViewById(R.id.tvPercent)
        medicineAdapter = MedicineAdapter(
            onTakenChanged = ::setMedicineTaken,
            onEdit = ::showMedicineDialog,
            onDelete = ::confirmDeleteMedicine
        )

        view.findViewById<RecyclerView>(R.id.rvMedicines).apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = medicineAdapter
        }
        val search = view.findViewById<android.widget.EditText>(R.id.medicineSearch)
        search.setText(model.query)
        search.doAfterTextChanged {
            model.query = it?.toString().orEmpty()
            renderMedicines()
        }
        view.findViewById<View>(R.id.reminderSettings).setOnClickListener {
            startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, requireContext().packageName))
        }

        view.findViewById<MaterialButton>(R.id.btnAdd).setOnClickListener {
            showMedicineDialog(null)
        }
    }

    private fun showMedicineDialog(medicine: Medicine?) {
        val content = layoutInflater.inflate(R.layout.dialog_medicine, null, false)
        content.isFocusableInTouchMode = true
        content.requestFocus()
        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setView(content)
            .create()

        content.findViewById<TextView>(R.id.tvMedicineDialogTitle).setText(
            if (medicine == null) R.string.medicine_add_title else R.string.medicine_edit_title
        )
        editDialog = dialog
        val name = content.findViewById<TextInputEditText>(R.id.etMedicineName)
        val purpose = content.findViewById<TextInputEditText>(R.id.etMedicinePurpose)
        val course = content.findViewById<TextInputEditText>(R.id.etMedicineCourse)
        val remaining = content.findViewById<TextInputEditText>(R.id.etMedicineRemaining)
        val instructions = content.findViewById<TextInputEditText>(R.id.etMedicineInstructions)
        val reactions = content.findViewById<TextInputEditText>(R.id.etMedicineReactions)
        val dosage = content.findViewById<TextInputEditText>(R.id.etMedicineDosage)
        val frequency = content.findViewById<MaterialAutoCompleteTextView>(R.id.actMedicineFrequency)
        val time = content.findViewById<TextInputEditText>(R.id.etMedicineTime)
        val frequencyLayout = content.findViewById<TextInputLayout>(R.id.tilMedicineFrequency)
        val nameLayout = content.findViewById<TextInputLayout>(R.id.tilMedicineName)
        val dosageLayout = content.findViewById<TextInputLayout>(R.id.tilMedicineDosage)

        listOf(name, purpose, instructions, reactions, dosage).forEach {
            it.setImeHintLocales(LocaleList.forLanguageTags("ru"))
        }

        val frequencyOptions = resources.getStringArray(R.array.medicine_frequencies)
        frequency.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, frequencyOptions)
        )
        medicine?.let {
            name.setText(it.name)
            purpose.setText(it.purpose)
            course.setText(it.courseDays.toString())
            remaining.setText(it.remainingDays.toString())
            instructions.setText(it.instructions)
            reactions.setText(it.reactions)
            dosage.setText(it.dosage)
            frequency.setText(it.frequency, false)
            time.setText(it.time)
        }

        val reminder = content.findViewById<MaterialSwitch>(R.id.dailyReminder)
        val hint = content.findViewById<TextView>(R.id.reminderHint)
        reminder.isChecked = medicine?.reminder == true && medicine.remainingDays > 0
        fun syncReminder() {
            val daily = frequency.text.toString() == getString(R.string.medicine_frequency_daily)
            reminder.isEnabled = daily
            if (!daily) reminder.isChecked = false
            hint.setText(if (daily) R.string.reminder_hint else R.string.reminder_daily_only)
        }
        frequency.doAfterTextChanged { syncReminder() }
        syncReminder()
        val openedOn = LocalDate.now()

        fun openTimePicker() {
            val now = Calendar.getInstance()
            val selected = runCatching { java.time.LocalTime.parse(time.text.toString()) }.getOrNull()
            TimePickerDialog(
                requireContext(),
                { _, hour, minute ->
                    time.setText(String.format(Locale.US, "%02d:%02d", hour, minute))
                },
                selected?.hour ?: now.get(Calendar.HOUR_OF_DAY),
                selected?.minute ?: now.get(Calendar.MINUTE),
                true
            ).show()
        }
        time.setOnClickListener { openTimePicker() }
        content.findViewById<TextInputLayout>(R.id.tilMedicineTime)
            .setEndIconOnClickListener { openTimePicker() }
        content.findViewById<ImageButton>(R.id.btnCloseMedicineDialog).setOnClickListener {
            dialog.dismiss()
        }

        content.findViewById<MaterialButton>(R.id.btnSaveMedicine).setOnClickListener {
            val cleanName = name.text?.toString()?.trim().orEmpty()
            val cleanDosage = dosage.text?.toString()?.trim().orEmpty()
            val courseDays = course.text?.toString()?.toIntOrNull()
            val remainingDays = remaining.text?.toString()?.toIntOrNull()
            val cleanFrequency = frequency.text?.toString()?.trim().orEmpty()
            val cleanTime = time.text?.toString()?.trim().orEmpty()

            nameLayout.error = null
            dosageLayout.error = null
            content.findViewById<TextInputLayout>(R.id.tilMedicineCourse).error = null
            content.findViewById<TextInputLayout>(R.id.tilMedicineRemaining).error = null
            content.findViewById<TextInputLayout>(R.id.tilMedicineTime).error = null
            frequencyLayout.error = null

            var isValid = true
            if (cleanName.isEmpty()) {
                nameLayout.error = getString(R.string.medicine_name_required)
                isValid = false
            }
            if (cleanDosage.isEmpty()) {
                dosageLayout.error = getString(R.string.medicine_dosage_required)
                isValid = false
            }
            if (courseDays == null || courseDays <= 0) {
                content.findViewById<TextInputLayout>(R.id.tilMedicineCourse).error =
                    getString(R.string.medicine_course_invalid)
                isValid = false
            }
            if (remainingDays == null || courseDays == null ||
                remainingDays < 0 || remainingDays > courseDays
            ) {
                content.findViewById<TextInputLayout>(R.id.tilMedicineRemaining).error =
                    getString(R.string.medicine_remaining_invalid)
                isValid = false
            }
            if (cleanTime.isEmpty()) {
                content.findViewById<TextInputLayout>(R.id.tilMedicineTime).error =
                    getString(R.string.medicine_time_required)
                isValid = false
            }
            if (cleanFrequency !in frequencyOptions) {
                frequencyLayout.error = getString(R.string.medicine_frequency_required)
                isValid = false
            }
            if (!isValid) return@setOnClickListener

            val today = LocalDate.now()
            val updated = Medicine(
                id = medicine?.id ?: java.util.UUID.randomUUID().toString(),
                name = cleanName,
                purpose = purpose.text?.toString()?.trim().orEmpty(),
                courseDays = courseDays!!,
                remainingDays = remainingDays!!,
                instructions = instructions.text?.toString()?.trim().orEmpty(),
                reactions = reactions.text?.toString()?.trim().orEmpty(),
                dosage = cleanDosage,
                frequency = cleanFrequency,
                time = cleanTime,
                takenToday = medicine?.takenToday == true && medicine.recordedOn == today,
                reminder = reminder.isChecked && remainingDays > 0,
                recordedOn = openedOn
            )
            val current = updated.onDay(today)
            model.update(current)
            renderMedicines()
            updateProgress()
            if (current.reminder && current.remainingDays > 0 && Build.VERSION.SDK_INT >= 33 &&
                requireContext().checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
                    android.content.pm.PackageManager.PERMISSION_GRANTED) {
                permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            dialog.dismiss()
        }

        dialog.setOnShowListener {
            val display = resources.displayMetrics
            dialog.window?.apply {
                setBackgroundDrawableResource(android.R.color.transparent)
                setLayout(
                    (display.widthPixels * 0.96f).toInt(),
                    (display.heightPixels * 0.85f).toInt()
                )
                setSoftInputMode(
                    WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN or
                        WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                )
            }
        }
        dialog.show()
    }

    private fun setMedicineTaken(medicine: Medicine, taken: Boolean) {
        model.setTaken(medicine.id, taken)
        renderMedicines()
        updateProgress()
    }

    private fun confirmDeleteMedicine(medicine: Medicine) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.medicine_delete_title)
            .setMessage(getString(R.string.medicine_delete_message, medicine.name))
            .setNegativeButton(R.string.medicine_cancel, null)
            .setPositiveButton(R.string.medicine_delete_confirm) { _, _ ->
                model.update(medicine, remove = true)
                renderMedicines()
                updateProgress()
            }
            .show()
    }

    private fun renderMedicines() {
        val visible = medicines.matchingName(model.query).byIntakeTime()
        medicineAdapter.submitList(visible)
        view?.findViewById<TextView>(R.id.noMatches)?.apply {
            setText(if (model.query.isBlank()) R.string.medicine_empty else R.string.medicine_no_matches)
            visibility = if (visible.isEmpty()) View.VISIBLE else View.GONE
        }
        val blocked = medicines.any { it.reminder && it.remainingDays > 0 } &&
            !MedicineReminders(requireContext()).available()
        view?.findViewById<View>(R.id.reminderSettings)?.visibility =
            if (blocked) View.VISIBLE else View.GONE
    }

    private fun updateProgress() {
        val active = medicines.filter { it.remainingDays > 0 }
        val takenCount = active.count { it.takenToday }
        val totalCount = active.size
        val percentComplete = if (totalCount == 0) 0 else takenCount * 100 / totalCount
        counter.text = getString(R.string.medicines_counter, takenCount, totalCount)
        progressBar.progress = percentComplete
        percent.text = getString(R.string.medicines_progress_percent, percentComplete)
    }
}
