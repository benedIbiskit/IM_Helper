package io.github.benedibiskit.imhelper

import android.os.Bundle
import androidx.fragment.app.Fragment
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.android.material.button.MaterialButton

// TODO: Rename parameter arguments, choose names that match
// the fragment initialization parameters, e.g. ARG_ITEM_NUMBER
private const val ARG_PARAM1 = "param1"
private const val ARG_PARAM2 = "param2"

/**
 * A simple [Fragment] subclass.
 * Use the [LoginFragment.newInstance] factory method to
 * create an instance of this fragment.
 */
class LoginFragment : Fragment() {
    // TODO: Rename and change types of parameters
    private var param1: String? = null
    private var param2: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let {
            param1 = it.getString(ARG_PARAM1)
            param2 = it.getString(ARG_PARAM2)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        // Inflate the layout for this fragment
        return inflater.inflate(R.layout.fragment_login, container, false)
    }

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
                LocalAuthStore(requireContext()).authenticate(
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

    companion object {
        /**
         * Use this factory method to create a new instance of
         * this fragment using the provided parameters.
         *
         * @param param1 Parameter 1.
         * @param param2 Parameter 2.
         * @return A new instance of fragment LoginFragment.
         */
        // TODO: Rename and change types and number of parameters
        @JvmStatic
        fun newInstance(param1: String, param2: String) =
            LoginFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_PARAM1, param1)
                    putString(ARG_PARAM2, param2)
                }
            }
    }
}