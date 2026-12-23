package io.github.benedibiskit.imhelper

import org.junit.Assert.*
import org.junit.Test

class MetricSnapshotTest {
    private val first = MetricReading("70", "2026-12-22", "23:59")
    private val next = MetricReading("75", "2026-12-23", "00:01")

    @Test fun emptyHistoryDoesNotCountInitialValueAsMeasurement() {
        val state = MetricSnapshot(HealthMetric.PRESSURE, emptyList())
        assertFalse(state.hasMeasurements)
        assertEquals("0/0", state.current)
        assertTrue(state.series.isEmpty())
        assertTrue(state.date.isEmpty())
    }

    @Test fun firstMeasurementHasNoChange() {
        val state = MetricSnapshot(HealthMetric.PULSE, listOf(first))
        assertTrue(state.hasMeasurements)
        assertEquals(first.value, state.previous)
        assertEquals(first.value, state.current)
    }

    @Test fun chartAndLatestReadingUseSameHistory() {
        val state = MetricSnapshot(HealthMetric.PULSE, listOf(first, next))
        assertEquals(first.value, state.previous)
        assertEquals(next.value, state.current)
        assertEquals(next.time, state.time)
        assertEquals(next.date, state.date)
        assertEquals(listOf(first.date, next.date), state.dates)
        assertEquals(listOf(first.value, next.value), state.series)
    }
}
