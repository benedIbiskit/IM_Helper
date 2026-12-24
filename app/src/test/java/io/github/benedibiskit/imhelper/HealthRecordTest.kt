package io.github.benedibiskit.imhelper

import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class HealthRecordTest {
    @Test fun pulseRejectsBelowMinimumAndOverflow() {
        for (raw in listOf("29", "2147483648", "72.2", "")) {
            assertNull(raw, validateInput(HealthMetric.PULSE, raw))
        }
    }

    @Test fun saturationMinimumIsInclusive() {
        assertEquals("50", validateInput(HealthMetric.SPO2, "050"))
        assertNull(validateInput(HealthMetric.SPO2, "49"))
    }

    @Test fun glucoseLimitsApplyBeforeRounding() {
        assertNull(validateInput(HealthMetric.GLUCOSE, "0.09"))
        assertNull(validateInput(HealthMetric.GLUCOSE, "50,01"))
        assertEquals("0.1", validateInput(HealthMetric.GLUCOSE, "0,1"))
        assertEquals("50.0", validateInput(HealthMetric.GLUCOSE, "50"))
    }

    @Test fun pressureChecksBothComponentsIndependently() {
        for (raw in listOf("49/80", "251/80", "120/29", "120/80/90", "x/80")) {
            assertNull(raw, validateInput(HealthMetric.PRESSURE, raw))
        }
        assertEquals("50/30", validateInput(HealthMetric.PRESSURE, "050 / 030"))
        assertEquals("250/150", validateInput(HealthMetric.PRESSURE, "250/150"))
    }

    @Test fun onlySaturationAppendsPercentSign() {
        assertEquals("97%", HealthMetric.SPO2.formattedValue("97"))
        assertEquals("97", HealthMetric.PULSE.formattedValue("97"))
    }

    @Test fun invalidTrendInputsHaveNoDirection() {
        assertEquals("—", HealthMetric.PULSE.trend("", "70"))
        assertEquals("—", HealthMetric.PULSE.trend("70", "?"))
    }

    @Test fun equalReadingsShowNoChange() {
        assertEquals("—  без изменений", HealthMetric.GLUCOSE.trend("5,2", "5.2"))
    }

    @Test fun pressureTrendUsesSystolicChange() {
        assertEquals("↗  +5", HealthMetric.PRESSURE.trend("120/80", "125/70"))
    }

    @Test fun fractionalDecreaseUsesLocalSeparator() {
        val delta = String.format(Locale.getDefault(), "%.1f", -0.5)
        assertEquals("↘  $delta", HealthMetric.GLUCOSE.trend("5,5", "5.0"))
    }

    private val date = LocalDate.of(2028, 2, 28)
    private val dose = Medicine("a", "Тест", "", 4, 4, "", "", "", "", "00:00",
        reminder = true, recordedOn = date)

    @Test fun leapDayCountsAsCourseDay() {
        assertEquals(2, dose.onDay(LocalDate.of(2028, 3, 1)).remainingDays)
    }

    @Test fun clockRollbackCannotIncreaseRemainingDays() {
        assertEquals(4, dose.onDay(date.minusDays(1)).remainingDays)
    }

    @Test fun longAbsenceDoesNotCreateNegativeBalance() {
        assertEquals(0, dose.onDay(date.plusYears(1)).remainingDays)
    }

    @Test fun midnightReminderCrossesYearBoundary() {
        val now = ZonedDateTime.parse("2028-12-31T23:59:59Z")
        assertEquals(now.plusSeconds(1), dose.copy(recordedOn = now.toLocalDate()).nextReminder(now))
    }

    @Test fun exactAlarmTimeDoesNotRepeatImmediately() {
        val now = ZonedDateTime.parse("2028-02-28T00:00:00Z")
        assertEquals(now.plusDays(1), dose.nextReminder(now))
    }

    @Test fun searchAndSortKeepDistinctDosesOfSameMedicine() {
        val late = dose.copy(id = "b", time = "23:59", takenToday = true)
        val unrelated = dose.copy(id = "c", name = "Пример")
        val results = listOf(late, unrelated, dose).matchingName("тест").byIntakeTime()
        assertEquals(listOf(dose, late), results)
    }

    @Test fun malformedTimesRemainAfterAllScheduledEntries() {
        val invalid = listOf("24:00", "12:60", "12:30:01", "abc").map { dose.copy(id = it, time = it) }
        assertEquals(listOf(dose) + invalid, (invalid + dose).byIntakeTime())
    }
}
