package io.github.benedibiskit.imhelper

import java.util.Locale

internal fun validateInput(metric: HealthMetric, input: String): String? {
    val normalized = input.trim().replace(',', '.')
    return when (metric) {
        HealthMetric.PULSE -> normalized.toIntOrNull()
            ?.takeIf { it in 30..220 }?.toString()
        HealthMetric.SPO2 -> normalized.toIntOrNull()
            ?.takeIf { it in 50..100 }?.toString()
        HealthMetric.GLUCOSE -> normalized.toDoubleOrNull()
            ?.takeIf { it in 0.1..50.0 }
            ?.let { String.format(Locale.US, "%.1f", it) }
        HealthMetric.PRESSURE -> {
            val match = Regex("^(\\d{2,3})\\s*/\\s*(\\d{2,3})$").matchEntire(normalized)
                ?: return null
            val systolic = match.groupValues[1].toIntOrNull() ?: return null
            val diastolic = match.groupValues[2].toIntOrNull() ?: return null
            if (systolic !in 50..250 || diastolic !in 30..150) null else "$systolic/$diastolic"
        }
    }
}
