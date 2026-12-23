package io.github.benedibiskit.imhelper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MetricInputTest {
    @Test fun pulseBounds() {
        assertEquals("30", validateInput(HealthMetric.PULSE, " 30 "))
        assertEquals("220", validateInput(HealthMetric.PULSE, "220"))
        assertNull(validateInput(HealthMetric.PULSE, "221"))
    }

    @Test fun saturationRejectsFractionsAndOverflow() {
        assertNull(validateInput(HealthMetric.SPO2, "98.1"))
        assertNull(validateInput(HealthMetric.SPO2, "101"))
        assertEquals("100", validateInput(HealthMetric.SPO2, "100"))
    }

    @Test fun glucoseHandlesDecimalComma() {
        assertEquals("5.2", validateInput(HealthMetric.GLUCOSE, "5,2"))
        assertNull(validateInput(HealthMetric.GLUCOSE, "NaN"))
    }

    @Test fun pressureRequiresBothParts() {
        assertEquals("120/80", validateInput(HealthMetric.PRESSURE, "120 / 80"))
        assertNull(validateInput(HealthMetric.PRESSURE, "120"))
        assertNull(validateInput(HealthMetric.PRESSURE, "120/151"))
    }
}
