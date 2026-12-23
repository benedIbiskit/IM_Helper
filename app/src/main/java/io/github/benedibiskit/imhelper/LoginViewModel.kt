package io.github.benedibiskit.imhelper

import android.app.Application
import androidx.lifecycle.AndroidViewModel

internal class LoginViewModel(application: Application) : AndroidViewModel(application) {
    private val accounts = LocalAuthStore(application)

    fun authenticate(email: String, password: String) = accounts.authenticate(email, password)
}
