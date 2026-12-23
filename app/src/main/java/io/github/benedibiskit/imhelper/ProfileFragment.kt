package io.github.benedibiskit.imhelper

import android.os.Bundle
import android.util.Patterns
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputLayout
import java.util.Calendar

class ProfileFragment : Fragment() {
    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_profile, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val authStore = LocalAuthStore(requireContext())
        if (!authStore.isAuthenticated()) {
            (activity as? MainActivity)?.showLoginScreen()
            return
        }

        bindProfileData(view, authStore)
        view.findViewById<MaterialButton>(R.id.btnEditProfile).setOnClickListener {
            showEditProfile(authStore, view)
        }

        view.findViewById<MaterialButton>(R.id.btnLogout).setOnClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.profile_logout_confirm_title)
                .setMessage(R.string.profile_logout_confirm_message)
                .setNegativeButton(R.string.profile_cancel, null)
                .setPositiveButton(R.string.profile_logout_confirm) { _, _ ->
                    authStore.logout()
                    (activity as? MainActivity)?.showLoginScreen()
                }
                .show()
        }
    }

    private fun bindProfileData(view: View, authStore: LocalAuthStore) {
        val details = authStore.profileDetails()
        val notSet = getString(R.string.profile_value_not_set)
        view.findViewById<TextView>(R.id.tvProfileName).text = authStore.fullName()
        view.findViewById<TextView>(R.id.tvProfilePatientId).text =
            getString(R.string.profile_patient_id_format, details.patientId.ifBlank { notSet })
        val bloodType = authStore.bloodType()
        val shortBloodType = bloodType.replace(Regex("\\s*\\([^)]*\\)"), "")
        view.findViewById<TextView>(R.id.tvProfileBloodTypeTag).text =
            shortBloodType.ifBlank { notSet }
        view.findViewById<TextView>(R.id.tvProfileBloodType).text =
            shortBloodType.ifBlank { notSet }

        authStore.birthYear()?.let { birthYear ->
            val age = Calendar.getInstance().get(Calendar.YEAR) - birthYear
            view.findViewById<TextView>(R.id.tvProfileAgeTag).text =
                resources.getQuantityString(R.plurals.profile_age_years, age, age)
        } ?: run {
            view.findViewById<TextView>(R.id.tvProfileAgeTag).text = notSet
        }

        val phone = authStore.phone()
        val phoneVisibility = if (phone.isBlank()) View.GONE else View.VISIBLE
        view.findViewById<View>(R.id.profilePhoneRow).visibility = phoneVisibility
        view.findViewById<View>(R.id.profilePhoneDivider).visibility = phoneVisibility
        view.findViewById<TextView>(R.id.tvProfilePhone).text = phone
        view.findViewById<TextView>(R.id.tvProfileEmail).text = authStore.email()
        view.findViewById<TextView>(R.id.tvProfileEmergencyName).text =
            details.emergencyName.ifBlank { notSet }
        view.findViewById<TextView>(R.id.tvProfileEmergencyRelation).text =
            details.emergencyRelation.ifBlank { notSet }
        view.findViewById<TextView>(R.id.tvProfileEmergencyPhone).text =
            details.emergencyPhone.ifBlank { notSet }
        view.findViewById<TextView>(R.id.tvProfileDiagnosis).text =
            details.diagnosis.ifBlank { notSet }
        view.findViewById<TextView>(R.id.tvProfileAllergies).text =
            details.allergies.ifBlank { notSet }
        view.findViewById<TextView>(R.id.tvProfileChronicConditions).text =
            details.chronicConditions.ifBlank { notSet }
        view.findViewById<TextView>(R.id.tvProfileHeight).text =
            details.height.takeIf { it.isNotBlank() }?.let {
                getString(R.string.profile_height_format, it)
            } ?: notSet
        view.findViewById<TextView>(R.id.tvProfileWeight).text =
            details.weight.takeIf { it.isNotBlank() }?.let {
                getString(R.string.profile_weight_format, it)
            } ?: notSet
        view.findViewById<TextView>(R.id.tvProfileInsuranceTitle).text =
            details.insuranceTitle.ifBlank { notSet }
        view.findViewById<TextView>(R.id.tvProfileInsurancePolicy).text =
            getString(R.string.profile_insurance_policy, details.insurancePolicy.ifBlank { notSet })
        view.findViewById<TextView>(R.id.tvProfileInsuranceStatus).apply {
            text = details.insuranceStatus.ifBlank { notSet }
            if (details.insuranceStatus.equals(getString(R.string.profile_insurance_active), true)) {
                setBackgroundResource(R.drawable.bg_profile_active)
                setTextColor(android.graphics.Color.rgb(37, 155, 122))
            } else {
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                setTextColor(android.graphics.Color.rgb(138, 126, 131))
            }
        }
    }

    private fun showEditProfile(authStore: LocalAuthStore, profileView: View) {
        val content = layoutInflater.inflate(R.layout.dialog_profile_edit, null, false)
        val details = authStore.profileDetails()
        val name = content.findViewById<TextInputEditText>(R.id.etEditProfileName)
        val email = content.findViewById<TextInputEditText>(R.id.etEditProfileEmail)
        val phone = content.findViewById<TextInputEditText>(R.id.etEditProfilePhone)
        val birthYear = content.findViewById<TextInputEditText>(R.id.etEditProfileBirthYear)
        val gender = content.findViewById<MaterialAutoCompleteTextView>(R.id.actEditProfileGender)
        val bloodType = content.findViewById<MaterialAutoCompleteTextView>(R.id.actEditProfileBloodType)
        val patientId = content.findViewById<TextInputEditText>(R.id.etEditProfilePatientId)
        val emergencyName = content.findViewById<TextInputEditText>(R.id.etEditProfileEmergencyName)
        val emergencyRelation = content.findViewById<TextInputEditText>(R.id.etEditProfileEmergencyRelation)
        val emergencyPhone = content.findViewById<TextInputEditText>(R.id.etEditProfileEmergencyPhone)
        val diagnosis = content.findViewById<TextInputEditText>(R.id.etEditProfileDiagnosis)
        val allergies = content.findViewById<TextInputEditText>(R.id.etEditProfileAllergies)
        val chronicConditions = content.findViewById<TextInputEditText>(R.id.etEditProfileChronicConditions)
        val height = content.findViewById<TextInputEditText>(R.id.etEditProfileHeight)
        val weight = content.findViewById<TextInputEditText>(R.id.etEditProfileWeight)
        val insuranceTitle = content.findViewById<TextInputEditText>(R.id.etEditProfileInsuranceTitle)
        val insurancePolicy = content.findViewById<TextInputEditText>(R.id.etEditProfileInsurancePolicy)
        val insuranceStatus = content.findViewById<TextInputEditText>(R.id.etEditProfileInsuranceStatus)
        val nameLayout = content.findViewById<TextInputLayout>(R.id.tilEditProfileName)
        val emailLayout = content.findViewById<TextInputLayout>(R.id.tilEditProfileEmail)
        val yearLayout = content.findViewById<TextInputLayout>(R.id.tilEditProfileBirthYear)
        val genderLayout = content.findViewById<TextInputLayout>(R.id.tilEditProfileGender)
        val bloodTypeLayout = content.findViewById<TextInputLayout>(R.id.tilEditProfileBloodType)

        name.setText(authStore.fullName())
        email.setText(authStore.email())
        phone.setText(authStore.phone())
        birthYear.setText(authStore.birthYear()?.toString().orEmpty())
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
        gender.setText(authStore.gender(), false)
        bloodType.setText(authStore.bloodType(), false)
        patientId.setText(details.patientId)
        emergencyName.setText(details.emergencyName)
        emergencyRelation.setText(details.emergencyRelation)
        emergencyPhone.setText(details.emergencyPhone)
        diagnosis.setText(details.diagnosis)
        allergies.setText(details.allergies)
        chronicConditions.setText(details.chronicConditions)
        height.setText(details.height)
        weight.setText(details.weight)
        insuranceTitle.setText(details.insuranceTitle)
        insurancePolicy.setText(details.insurancePolicy)
        insuranceStatus.setText(details.insuranceStatus)

        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setView(content)
            .create()
        dialog.setOnShowListener {
            val display = resources.displayMetrics
            dialog.window?.apply {
                setLayout((display.widthPixels * 0.92f).toInt(), (display.heightPixels * 0.9f).toInt())
                setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            }
        }
        content.findViewById<MaterialButton>(R.id.btnCancelProfileEdit).setOnClickListener {
            dialog.dismiss()
        }
        content.findViewById<MaterialButton>(R.id.btnSaveProfile).setOnClickListener {
            val nameValue = name.text?.toString()?.trim().orEmpty()
            val emailValue = email.text?.toString()?.trim().orEmpty()
            val phoneValue = phone.text?.toString()?.trim().orEmpty()
            val year = birthYear.text?.toString()?.toIntOrNull()
            val genderValue = gender.text?.toString()?.trim().orEmpty()
            val bloodTypeValue = bloodType.text?.toString()?.trim().orEmpty()
            val currentYear = Calendar.getInstance().get(Calendar.YEAR)

            nameLayout.error = null
            emailLayout.error = null
            yearLayout.error = null
            genderLayout.error = null
            bloodTypeLayout.error = null
            var isValid = true
            if (nameValue.isBlank()) {
                nameLayout.error = getString(R.string.profile_name_required)
                isValid = false
            }
            if (!Patterns.EMAIL_ADDRESS.matcher(emailValue).matches()) {
                emailLayout.error = getString(R.string.profile_email_invalid)
                isValid = false
            }
            if (year == null || year !in 1900..currentYear) {
                yearLayout.error = getString(R.string.register_birth_year_invalid)
                isValid = false
            }
            if (genderValue !in resources.getStringArray(R.array.register_gender_options)) {
                genderLayout.error = getString(R.string.register_gender_required)
                isValid = false
            }
            if (bloodTypeValue !in resources.getStringArray(R.array.register_blood_type_options)) {
                bloodTypeLayout.error = getString(R.string.register_blood_type_required)
                isValid = false
            }
            if (!isValid) return@setOnClickListener

            authStore.updateProfile(
                nameValue,
                emailValue,
                phoneValue,
                year ?: return@setOnClickListener,
                genderValue,
                bloodTypeValue,
                ProfileDetails(
                    patientId = patientId.text?.toString().orEmpty(),
                    emergencyName = emergencyName.text?.toString().orEmpty(),
                    emergencyRelation = emergencyRelation.text?.toString().orEmpty(),
                    emergencyPhone = emergencyPhone.text?.toString().orEmpty(),
                    diagnosis = diagnosis.text?.toString().orEmpty(),
                    allergies = allergies.text?.toString().orEmpty(),
                    chronicConditions = chronicConditions.text?.toString().orEmpty(),
                    height = height.text?.toString().orEmpty(),
                    weight = weight.text?.toString().orEmpty(),
                    insuranceTitle = insuranceTitle.text?.toString().orEmpty(),
                    insurancePolicy = insurancePolicy.text?.toString().orEmpty(),
                    insuranceStatus = insuranceStatus.text?.toString().orEmpty()
                )
            )
            bindProfileData(profileView, authStore)
            Toast.makeText(requireContext(), R.string.profile_saved, Toast.LENGTH_SHORT).show()
            dialog.dismiss()
        }
        dialog.show()
    }
}