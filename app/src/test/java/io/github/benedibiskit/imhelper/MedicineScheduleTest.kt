package io.github.benedibiskit.imhelper

import java.time.ZonedDateTime
import org.junit.Assert.*
import org.junit.Test

class MedicineScheduleTest {
    private val now = ZonedDateTime.parse("2026-12-23T09:00:00+03:00")
    private val daily = Medicine("test", "Тест", "", 4, 3, "", "", "", "Ежедневно",
        "10:00", reminder = true, recordedOn = now.toLocalDate())

    @Test fun sameDayDoesNotLoseMark() {
        val taken = daily.copy(takenToday = true)
        assertEquals(taken, taken.onDay(now.toLocalDate()))
        assertEquals(now.plusDays(1).plusHours(1), taken.nextReminder(now))
    }

    @Test fun newDayResetsMarkAndAdvancesCourseOnce() {
        val day = now.toLocalDate().plusDays(2)
        val current = daily.copy(takenToday = true).onDay(day)
        assertFalse(current.takenToday)
        assertEquals(1, current.onDay(day).remainingDays)
    }

    @Test fun expiredAndDisabledCoursesHaveNoReminder() {
        assertNull(daily.nextReminder(now.plusDays(3)))
        assertNull(daily.copy(reminder = false).nextReminder(now))
        assertNull(daily.copy(time = "25:61").nextReminder(now))
    }

    @Test fun noRepeatAfterFinalTime() {
        assertNull(daily.copy(remainingDays = 1).nextReminder(now.plusHours(1)))
        assertEquals(now.plusHours(1), daily.nextReminder(now))
        assertEquals(now.plusDays(1).plusHours(1), daily.nextReminder(now.plusHours(2)))
    }

    @Test fun nextDayKeepsLocalTimeAcrossClockChange() {
        val local = ZonedDateTime.parse("2026-03-28T15:00:00+01:00[Europe/Berlin]")
        val next = daily.copy(recordedOn = local.toLocalDate()).nextReminder(local)!!
        assertEquals(10, next.hour)
        assertEquals(7200, next.offset.totalSeconds)
    }
}
