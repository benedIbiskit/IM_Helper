package io.github.benedibiskit.imhelper

internal fun List<Medicine>.matchingName(query: String): List<Medicine> {
    val term = query.trim()
    return if (term.isEmpty()) this else filter { it.name.contains(term, ignoreCase = true) }
}

// The picker stores local time as HH:mm. Keep equal times in insertion order.
internal fun List<Medicine>.byIntakeTime(): List<Medicine> = sortedBy { medicine ->
    val parts = medicine.time.split(':')
    val hour = parts.getOrNull(0)?.toIntOrNull()
    val minute = parts.getOrNull(1)?.toIntOrNull()
    if (parts.size == 2 && hour != null && hour in 0..23 && minute != null && minute in 0..59) {
        hour * 60 + minute
    } else {
        Int.MAX_VALUE
    }
}
