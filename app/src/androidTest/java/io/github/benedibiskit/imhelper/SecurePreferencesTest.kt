package io.github.benedibiskit.imhelper

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

class SecurePreferencesTest {
    @Test fun rawValuesAreEncryptedAndCanBeCleared() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "test_secure_profile"
        val store = context.securePreferences(name)
        try {
            assertTrue(store.edit().putString("diagnosis", "fictional-test-data").commit())
            assertEquals("fictional-test-data", store.getString("diagnosis", null))
            val raw = context.getSharedPreferences(name, 0).all
            assertFalse(raw.containsKey("diagnosis"))
            assertFalse(raw.values.any { it.toString().contains("fictional-test-data") })
        } finally {
            assertTrue(store.edit().clear().commit())
        }
        assertFalse(store.contains("diagnosis"))
    }
}
