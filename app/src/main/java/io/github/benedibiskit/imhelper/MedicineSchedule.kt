package io.github.benedibiskit.imhelper

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

internal fun Medicine.onDay(day: LocalDate): Medicine {
    if (day == recordedOn) return this
    val elapsed = ChronoUnit.DAYS.between(recordedOn, day).coerceAtLeast(0)
    return copy(
        remainingDays = (remainingDays - elapsed).coerceAtLeast(0).toInt(),
        takenToday = false,
        recordedOn = day
    )
}

internal fun Medicine.nextReminder(now: ZonedDateTime): ZonedDateTime? {
    if (!reminder) return null
    val today = onDay(now.toLocalDate())
    if (today.remainingDays <= 0) return null
    val clock = runCatching { LocalTime.parse(time) }.getOrNull() ?: return null
    val candidate = now.toLocalDate().atTime(clock).atZone(now.zone)
    if (!today.takenToday && candidate.isAfter(now)) return candidate
    if (today.remainingDays == 1) return null
    return now.toLocalDate().plusDays(1).atTime(clock).atZone(now.zone)
}
