package io.github.benedibiskit.imhelper

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.ImageButton
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class MedicineAdapter(
    private val onTakenChanged: (Medicine, Boolean) -> Unit,
    private val onEdit: (Medicine) -> Unit,
    private val onDelete: (Medicine) -> Unit
) : RecyclerView.Adapter<MedicineAdapter.MedicineViewHolder>() {

    private val medicines = mutableListOf<Medicine>()

    fun submitList(items: List<Medicine>) {
        medicines.clear()
        medicines.addAll(items)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MedicineViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_medicine, parent, false)
        return MedicineViewHolder(view)
    }

    override fun onBindViewHolder(holder: MedicineViewHolder, position: Int) {
        holder.bind(medicines[position])
    }

    override fun getItemCount(): Int = medicines.size

    inner class MedicineViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val name: TextView = itemView.findViewById(R.id.tvName)
        private val dosage: TextView = itemView.findViewById(R.id.tvDosage)
        private val time: TextView = itemView.findViewById(R.id.tvTime)
        private val taken: CheckBox = itemView.findViewById(R.id.cbTaken)
        private val edit: ImageButton = itemView.findViewById(R.id.btnEdit)
        private val delete: ImageButton = itemView.findViewById(R.id.btnDelete)

        fun bind(medicine: Medicine) {
            name.text = medicine.name
            dosage.text = itemView.context.getString(
                R.string.medicine_card_dosage,
                medicine.dosage,
                medicine.frequency
            )
            time.text = when {
                medicine.remainingDays == 0 -> itemView.context.getString(R.string.reminder_expired)
                medicine.reminder -> itemView.context.getString(R.string.reminder_enabled, medicine.time)
                else -> medicine.time
            }
            taken.isEnabled = medicine.remainingDays > 0
            taken.setOnCheckedChangeListener(null)
            taken.isChecked = medicine.takenToday
            taken.setOnClickListener {
                onTakenChanged(medicine, taken.isChecked)
            }
            edit.setOnClickListener { onEdit(medicine) }
            delete.setOnClickListener { onDelete(medicine) }
        }
    }
}
