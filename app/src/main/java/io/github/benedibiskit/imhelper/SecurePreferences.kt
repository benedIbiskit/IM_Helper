package io.github.benedibiskit.imhelper

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

private val stores = mutableMapOf<String, SharedPreferences>()

// One handle per file. Never fall back to plaintext on key or I/O errors.
@Suppress("DEPRECATION")
internal fun Context.securePreferences(name: String): SharedPreferences = synchronized(stores) {
    stores.getOrPut(name) {
        val app = applicationContext
        val key = MasterKey.Builder(app)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            app, name, key,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }
}
