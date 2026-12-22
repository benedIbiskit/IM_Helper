package io.github.benedibiskit.imhelper

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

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
    val takenToday: Boolean = false
)

class MedicineStore(context: Context) {
    private val preferences = context.getSharedPreferences("local_medicines", Context.MODE_PRIVATE)
    private val storageKey = "medicines"

    fun clearAll() {
        check(preferences.edit().remove(storageKey).commit()) {
            "Unable to clear saved medicines."
        }
    }

    fun getAll(): List<Medicine> {
        val saved = preferences.getString(storageKey, null) ?: return emptyList()
        val array = JSONArray(saved)
        return List(array.length()) { index ->
            val item = array.getJSONObject(index)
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
                takenToday = item.optBoolean("takenToday")
            )
        }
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
            )
        }
        preferences.edit().putString(storageKey, array.toString()).apply()
    }
}
