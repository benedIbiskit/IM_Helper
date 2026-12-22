package io.github.benedibiskit.imhelper

import android.os.Bundle
import android.os.LocaleList
import android.util.Patterns
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout

class RegisterFragment : Fragment() {

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_register, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val fullName = view.findViewById<TextInputEditText>(R.id.etRegisterName)
        val email = view.findViewById<TextInputEditText>(R.id.etRegisterEmail)
        val phone = view.findViewById<TextInputEditText>(R.id.etRegisterPhone)
        val password = view.findViewById<TextInputEditText>(R.id.etRegisterPassword)
        val repeatedPassword = view.findViewById<TextInputEditText>(R.id.etRegisterPasswordRepeat)
        val nameLayout = view.findViewById<TextInputLayout>(R.id.tilRegisterName)
        val emailLayout = view.findViewById<TextInputLayout>(R.id.tilRegisterEmail)
        val passwordLayout = view.findViewById<TextInputLayout>(R.id.tilRegisterPassword)
        val repeatPasswordLayout = view.findViewById<TextInputLayout>(R.id.tilRegisterPasswordRepeat)

        listOf(fullName, phone).forEach {
            it.setImeHintLocales(LocaleList.forLanguageTags("ru"))
        }

        view.findViewById<MaterialButton>(R.id.btnRegisterNext).setOnClickListener {
            val nameValue = fullName.text?.toString()?.trim().orEmpty()
            val emailValue = email.text?.toString()?.trim().orEmpty()
            val passwordValue = password.text?.toString().orEmpty()
            val repeatPasswordValue = repeatedPassword.text?.toString().orEmpty()

            nameLayout.error = null
            emailLayout.error = null
            passwordLayout.error = null
            repeatPasswordLayout.error = null
            var isValid = true
            if (nameValue.isEmpty()) {
                nameLayout.error = getString(R.string.register_name_required)
                isValid = false
            }
            if (!Patterns.EMAIL_ADDRESS.matcher(emailValue).matches()) {
                emailLayout.error = getString(R.string.register_email_invalid)
                isValid = false
            }
            if (passwordValue.length < 8) {
                passwordLayout.error = getString(R.string.register_password_short)
                isValid = false
            }
            if (passwordValue != repeatPasswordValue) {
                repeatPasswordLayout.error = getString(R.string.register_password_mismatch)
                isValid = false
            }
            if (!isValid) return@setOnClickListener

            when (
                LocalAuthStore(requireContext()).beginRegistration(
                    name = nameValue,
                    email = emailValue,
                    phone = phone.text?.toString().orEmpty(),
                    password = passwordValue
                )
            ) {
                LocalAuthStore.RegistrationResult.ACCOUNT_ALREADY_EXISTS -> {
                    emailLayout.error = getString(R.string.auth_account_already_registered)
                    return@setOnClickListener
                }

                LocalAuthStore.RegistrationResult.STARTED -> Unit
            }

            parentFragmentManager.beginTransaction()
                .replace(
                    R.id.fragmentContainer,
                    FragmentRegisterStepSecond()
                )
                .addToBackStack(null)
                .commit()
        }

        view.findViewById<ImageButton>(R.id.btnRegisterBack).setOnClickListener {
            parentFragmentManager.popBackStack()
        }
        view.findViewById<TextView>(R.id.btnRegisterLogin).setOnClickListener {
            parentFragmentManager.popBackStack()
        }
    }

}
