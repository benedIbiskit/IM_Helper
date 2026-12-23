package io.github.benedibiskit.imhelper

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.ImageButton
import androidx.fragment.app.Fragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import java.util.Calendar

class FragmentRegisterStepSecond : Fragment() {

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_register_step_second, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val birthYear = view.findViewById<TextInputEditText>(R.id.etRegisterBirthYear)
        val birthYearLayout = view.findViewById<TextInputLayout>(R.id.tilRegisterBirthYear)
        val gender = view.findViewById<MaterialAutoCompleteTextView>(R.id.actRegisterGender)
        val bloodType = view.findViewById<MaterialAutoCompleteTextView>(R.id.actRegisterBloodType)
        val genderLayout = view.findViewById<TextInputLayout>(R.id.tilRegisterGender)
        val bloodTypeLayout = view.findViewById<TextInputLayout>(R.id.tilRegisterBloodType)

        gender.setAdapter(
            ArrayAdapter(
                requireContext(),
                android.R.layout.simple_list_item_1,
                resources.getStringArray(R.array.register_gender_options)
            )
        )
        bloodType.setAdapter(
            ArrayAdapter(
                requireContext(),
                android.R.layout.simple_list_item_1,
                resources.getStringArray(R.array.register_blood_type_options)
            )
        )

        view.findViewById<ImageButton>(R.id.btnRegisterStepSecondBack).setOnClickListener {
            parentFragmentManager.popBackStack()
        }
        view.findViewById<MaterialButton>(R.id.btnCreateMedicalCard).setOnClickListener {
            val year = birthYear.text?.toString()?.toIntOrNull()
            val currentYear = Calendar.getInstance().get(Calendar.YEAR)
            val genderValue = gender.text?.toString()?.trim().orEmpty()
            val bloodTypeValue = bloodType.text?.toString()?.trim().orEmpty()
            val genderOptions = resources.getStringArray(R.array.register_gender_options)
            val bloodTypeOptions = resources.getStringArray(R.array.register_blood_type_options)

            birthYearLayout.error = null
            genderLayout.error = null
            bloodTypeLayout.error = null
            var isValid = true
            if (year == null || year !in 1900..currentYear) {
                birthYearLayout.error = getString(R.string.register_birth_year_invalid)
                isValid = false
            }
            if (genderValue !in genderOptions) {
                genderLayout.error = getString(R.string.register_gender_required)
                isValid = false
            }
            if (bloodTypeValue !in bloodTypeOptions) {
                bloodTypeLayout.error = getString(R.string.register_blood_type_required)
                isValid = false
            }
            if (!isValid) return@setOnClickListener

            val validYear = year ?: return@setOnClickListener
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.register_confirm_title)
                .setMessage(R.string.register_guest_data_warning)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.register_confirm_action) { _, _ ->
                    LocalAuthStore(requireContext()).completeRegistration(
                        birthYear = validYear,
                        gender = genderValue,
                        bloodType = bloodTypeValue
                    )
                    (activity as? MainActivity)?.showAuthenticatedProfile()
                }
                .show()
        }
    }
}
