package io.github.benedibiskit.imhelper

import android.os.Bundle
import androidx.fragment.app.Fragment
import android.view.View
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.android.material.button.MaterialButton

class LoginFragment : Fragment(R.layout.fragment_login) {
    private val model by lazy { androidx.lifecycle.ViewModelProvider(this)[LoginViewModel::class.java] }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val email = view.findViewById<TextInputEditText>(R.id.etEmail)
        val password = view.findViewById<TextInputEditText>(R.id.etPassword)
        val emailLayout = view.findViewById<TextInputLayout>(R.id.tilLoginEmail)
        val passwordLayout = view.findViewById<TextInputLayout>(R.id.tilLoginPassword)

        view.findViewById<MaterialButton>(R.id.btnLogin).setOnClickListener {
            emailLayout.error = null
            passwordLayout.error = null
            when (
                model.authenticate(
                    email.text?.toString().orEmpty(),
                    password.text?.toString().orEmpty()
                )
            ) {
                LocalAuthStore.LoginResult.SUCCESS ->
                    (activity as? MainActivity)?.showAuthenticatedProfile()

                LocalAuthStore.LoginResult.ACCOUNT_NOT_FOUND ->
                    emailLayout.error = getString(R.string.auth_account_not_found)

                LocalAuthStore.LoginResult.INVALID_CREDENTIALS ->
                    passwordLayout.error = getString(R.string.auth_invalid_credentials)
            }
        }

        view.findViewById<MaterialButton>(R.id.btnCreateAccount).setOnClickListener {
            parentFragmentManager.beginTransaction()
                .replace(R.id.fragmentContainer, RegisterFragment())
                .addToBackStack(null)
                .commit()
        }
    }
}
