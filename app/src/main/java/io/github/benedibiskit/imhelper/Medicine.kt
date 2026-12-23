package io.github.benedibiskit.imhelper

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.time.LocalDate

data class Medicine(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val purpose: String,
    val courseDays: Int,
    val remainingDays: Int,
    val instructions: String,
    val reactions: String,
    val dosage: String,
    val frequency: String,
    val time: String,
    val takenToday: Boolean = false,
    val reminder: Boolean = false,
    val recordedOn: LocalDate = LocalDate.now()
)

class MedicineStore(context: Context) {
    private val preferences = context.securePreferences("local_medicines")
    private val reminders by lazy { MedicineReminders(context.applicationContext) }
    private val storageKey = "medicines"

    fun clearAll() {
        getAll().filter { it.reminder }.forEach { reminders.cancel(it.id) }
        check(preferences.edit().remove(storageKey).commit()) {
            "Unable to clear saved medicines."
        }
    }

    fun getAll(): List<Medicine> {
        val saved = preferences.getString(storageKey, null) ?: return emptyList()
        val array = JSONArray(saved)
        val today = LocalDate.now()
        var migrated = false
        val medicines = List(array.length()) { index ->
            val item = array.getJSONObject(index)
            val date = item.optString("recordedOn").takeIf { it.isNotBlank() }?.let(LocalDate::parse)
            if (date == null) migrated = true
            Medicine(
                id = item.getString("id"),
                name = item.getString("name"),
                purpose = item.optString("purpose"),
                courseDays = item.optInt("courseDays"),
                remainingDays = item.optInt("remainingDays"),
                instructions = item.optString("instructions"),
                reactions = item.optString("reactions"),
                dosage = item.getString("dosage"),
                frequency = item.getString("frequency"),
                time = item.getString("time"),
                takenToday = date != null && item.optBoolean("takenToday"),
                reminder = item.optBoolean("reminder"),
                recordedOn = date ?: today
            ).onDay(today)
        }
        // Undated legacy flags cannot establish that a dose was taken today.
        if (migrated) saveAll(medicines)
        return medicines
    }

    fun saveAll(medicines: List<Medicine>) {
        val array = JSONArray()
        medicines.forEach { medicine ->
            array.put(
                JSONObject()
                    .put("id", medicine.id)
                    .put("name", medicine.name)
                    .put("purpose", medicine.purpose)
                    .put("courseDays", medicine.courseDays)
                    .put("remainingDays", medicine.remainingDays)
                    .put("instructions", medicine.instructions)
                    .put("reactions", medicine.reactions)
                    .put("dosage", medicine.dosage)
                    .put("frequency", medicine.frequency)
                    .put("time", medicine.time)
                    .put("takenToday", medicine.takenToday)
                    .put("recordedOn", medicine.recordedOn.toString())
                    .put("reminder", medicine.reminder)
            )
        }
        preferences.edit().putString(storageKey, array.toString()).apply()
    }
}
