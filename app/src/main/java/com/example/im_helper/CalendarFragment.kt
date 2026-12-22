package io.github.benedibiskit.imhelper

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.os.LocaleList
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

private const val TAG = "CalendarFragment"

private data class Appointment(
    val doctor: String,
    val specialty: String,
    val date: String,
    val time: String,
    val place: String,
    val notes: String
)

class CalendarFragment : Fragment() {

    private lateinit var appointmentsContainer: LinearLayout
    private lateinit var upcomingCount: TextView
    private lateinit var emptyState: View
    private lateinit var appointments: List<Appointment>

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_calendar, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        appointmentsContainer = view.findViewById(R.id.upcomingAppointmentsContainer)
        upcomingCount = view.findViewById(R.id.tvUpcomingAppointmentsCount)
        emptyState = view.findViewById(R.id.tvAppointmentsEmpty)
        appointments = loadAppointments()

        renderAppointments()

        view.findViewById<MaterialButton>(R.id.btnBookAppointment).setOnClickListener {
            showAppointmentDialog()
        }
    }

    private fun showAppointmentDialog() {
        val content = layoutInflater.inflate(R.layout.dialog_appointment, null, false)
        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setView(content)
            .create()

        val doctor = content.findViewById<TextInputEditText>(R.id.etAppointmentDoctor)
        val specialty = content.findViewById<TextInputEditText>(R.id.etAppointmentSpecialty)
        val date = content.findViewById<TextInputEditText>(R.id.etAppointmentDate)
        val time = content.findViewById<TextInputEditText>(R.id.etAppointmentTime)
        val place = content.findViewById<TextInputEditText>(R.id.etAppointmentPlace)
        val notes = content.findViewById<TextInputEditText>(R.id.etAppointmentNotes)
        val doctorLayout = content.findViewById<TextInputLayout>(R.id.tilAppointmentDoctor)
        val specialtyLayout = content.findViewById<TextInputLayout>(R.id.tilAppointmentSpecialty)
        val dateLayout = content.findViewById<TextInputLayout>(R.id.tilAppointmentDate)
        val timeLayout = content.findViewById<TextInputLayout>(R.id.tilAppointmentTime)

        listOf(doctor, specialty, place, notes).forEach {
            it.setImeHintLocales(LocaleList.forLanguageTags("ru"))
        }

        fun openDatePicker() {
            val today = Calendar.getInstance()
            DatePickerDialog(
                requireContext(),
                { _, year, month, day ->
                    date.setText(String.format(Locale.getDefault(), "%02d.%02d.%04d", day, month + 1, year))
                },
                today.get(Calendar.YEAR),
                today.get(Calendar.MONTH),
                today.get(Calendar.DAY_OF_MONTH)
            ).show()
        }

        fun openTimePicker() {
            val now = Calendar.getInstance()
            TimePickerDialog(
                requireContext(),
                { _, hour, minute ->
                    time.setText(String.format(Locale.getDefault(), "%02d:%02d", hour, minute))
                },
                now.get(Calendar.HOUR_OF_DAY),
                now.get(Calendar.MINUTE),
                true
            ).show()
        }

        date.setOnClickListener { openDatePicker() }
        dateLayout.setEndIconOnClickListener { openDatePicker() }
        time.setOnClickListener { openTimePicker() }
        timeLayout.setEndIconOnClickListener { openTimePicker() }
        content.findViewById<View>(R.id.btnCloseAppointmentDialog).setOnClickListener {
            dialog.dismiss()
        }

        content.findViewById<MaterialButton>(R.id.btnSaveAppointment).setOnClickListener {
            val doctorName = doctor.text?.toString()?.trim().orEmpty()
            val doctorSpecialty = specialty.text?.toString()?.trim().orEmpty()
            val appointmentDate = date.text?.toString()?.trim().orEmpty()
            val appointmentTime = time.text?.toString()?.trim().orEmpty()

            doctorLayout.error = null
            specialtyLayout.error = null
            dateLayout.error = null
            timeLayout.error = null
            var isValid = true
            if (doctorName.isEmpty()) {
                doctorLayout.error = getString(R.string.appointment_doctor_required)
                isValid = false
            }
            if (doctorSpecialty.isEmpty()) {
                specialtyLayout.error = getString(R.string.appointment_specialty_required)
                isValid = false
            }
            if (appointmentDate.isEmpty()) {
                dateLayout.error = getString(R.string.appointment_date_required)
                isValid = false
            }
            if (appointmentTime.isEmpty()) {
                timeLayout.error = getString(R.string.appointment_time_required)
                isValid = false
            }
            if (!isValid) return@setOnClickListener

            val appointment = Appointment(
                doctor = doctorName,
                specialty = doctorSpecialty,
                date = appointmentDate,
                time = appointmentTime,
                place = place.text?.toString()?.trim().orEmpty(),
                notes = notes.text?.toString()?.trim().orEmpty()
            )
            appointments = appointments + appointment
            saveAppointments()
            renderAppointments()
            dialog.dismiss()
        }

        dialog.setOnShowListener {
            val display = resources.displayMetrics
            dialog.window?.apply {
                setBackgroundDrawableResource(android.R.color.transparent)
                setLayout(
                    (display.widthPixels * 0.96f).toInt(),
                    (display.heightPixels * 0.90f).toInt()
                )
                setSoftInputMode(
                    WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN or
                        WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                )
            }
        }
        dialog.show()
    }

    private fun renderAppointments() {
        appointmentsContainer.removeAllViews()
        appointments.asReversed().forEach(::addAppointmentCard)
        upcomingCount.text = getString(
            R.string.appointments_upcoming_count,
            appointments.size
        )
        emptyState.visibility = if (appointments.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun addAppointmentCard(appointment: Appointment) {
        val card = layoutInflater.inflate(R.layout.item_appointment, appointmentsContainer, false)
        card.findViewById<TextView>(R.id.tvAppointmentSpecialty).text = appointment.specialty
        card.findViewById<TextView>(R.id.tvAppointmentDoctor).text =
            getString(R.string.appointment_doctor_format, appointment.doctor)
        card.findViewById<TextView>(R.id.tvAppointmentDateTime).text =
            getString(R.string.appointment_date_time_format, appointment.date, appointment.time)
        card.findViewById<TextView>(R.id.tvAppointmentPlace).apply {
            text = appointment.place
            visibility = if (appointment.place.isEmpty()) View.GONE else View.VISIBLE
        }
        card.findViewById<TextView>(R.id.tvAppointmentNotes).apply {
            text = appointment.notes
            visibility = if (appointment.notes.isEmpty()) View.GONE else View.VISIBLE
        }
        appointmentsContainer.addView(card)
    }

    private fun saveAppointments() {
        val values = JSONArray()
        appointments.forEach { appointment ->
            values.put(
                JSONObject()
                    .put("doctor", appointment.doctor)
                    .put("specialty", appointment.specialty)
                    .put("date", appointment.date)
                    .put("time", appointment.time)
                    .put("place", appointment.place)
                    .put("notes", appointment.notes)
            )
        }
        requireContext().getSharedPreferences(APPOINTMENTS_PREFERENCES, 0)
            .edit()
            .putString(APPOINTMENTS_KEY, values.toString())
            .apply()
    }

    private fun loadAppointments(): List<Appointment> {
        val stored = requireContext()
            .getSharedPreferences(APPOINTMENTS_PREFERENCES, 0)
            .getString(APPOINTMENTS_KEY, null) ?: return emptyList()

        return try {
            val values = JSONArray(stored)
            (0 until values.length()).map { index ->
                val value = values.getJSONObject(index)
                Appointment(
                    doctor = value.getString("doctor"),
                    specialty = value.getString("specialty"),
                    date = value.getString("date"),
                    time = value.getString("time"),
                    place = value.optString("place"),
                    notes = value.optString("notes")
                )
            }
        } catch (error: JSONException) {
            Log.e(TAG, "Unable to load saved appointments", error)
            emptyList()
        }
    }
}
