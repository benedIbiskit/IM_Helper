package io.github.benedibiskit.imhelper

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal class WaterIntakeStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES,
        Context.MODE_PRIVATE
    )

    fun today(): Int {
        val today = todayKey()
        return if (preferences.getString(KEY_DATE, null) == today) {
            preferences.getInt(KEY_GLASSES, 0)
        } else {
            0
        }
    }

    fun addGlass(): Int = update(today() + 1)

    fun removeGlass(): Int = update((today() - 1).coerceAtLeast(0))

    fun clearAll() {
        check(preferences.edit().clear().commit()) {
            "Unable to clear saved water intake."
        }
    }

    private fun update(glasses: Int): Int {
        check(
            preferences.edit()
                .putString(KEY_DATE, todayKey())
                .putInt(KEY_GLASSES, glasses)
                .commit()
        ) { "Unable to save water intake." }
        return glasses
    }

    private fun todayKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private companion object {
        const val PREFERENCES = "water_intake"
        const val KEY_DATE = "date"
        const val KEY_GLASSES = "glasses"
    }
}
