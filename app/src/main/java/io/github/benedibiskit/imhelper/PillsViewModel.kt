package io.github.benedibiskit.imhelper

import android.app.Application
import androidx.lifecycle.AndroidViewModel

internal class PillsViewModel(application: Application) : AndroidViewModel(application) {
    private val store = MedicineStore(application)
    private val reminders = MedicineReminders(application)
    var query = ""
    var medicines = store.getAll()
        private set

    fun refresh() {
        medicines = store.getAll()
    }

    fun update(item: Medicine, remove: Boolean = false) {
        refresh()
        val previous = medicines.find { it.id == item.id }
        medicines = when {
            remove -> medicines.filterNot { it.id == item.id }
            previous == null -> medicines + item
            else -> medicines.map { if (it.id == item.id) item else it }
        }
        store.saveAll(medicines)
        if (previous?.reminder == true) reminders.cancel(item.id)
        if (!remove && item.reminder) reminders.schedule(item)
    }

    fun setTaken(id: String, taken: Boolean) {
        refresh()
        val current = medicines.find { it.id == id } ?: return
        if (current.remainingDays > 0) update(current.copy(takenToday = taken))
    }
}
