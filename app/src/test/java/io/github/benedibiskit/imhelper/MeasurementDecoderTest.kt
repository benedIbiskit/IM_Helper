package io.github.benedibiskit.imhelper

import io.github.benedibiskit.imhelper.MeasurementDecoder.ParsedMeasurement
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test

class MeasurementDecoderTest {
    private val now = LocalDateTime.of(2026, 1, 15, 12, 0)
        .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun decode(id: String, vararg data: Int) = MeasurementDecoder.parse(
        UUID.fromString("0000$id-0000-1000-8000-00805f9b34fb"),
        ByteArray(data.size) { data[it].toByte() }, now
    )

    // Flags, sequence number, local date/time, optional signed offset and SFLOAT.
    private fun glucose(flags: Int, vararg fields: Int, day: Int = 15, month: Int = 1) =
        decode("2a18", flags, 1, 0, 0xea, 7, month, day, 12, 0, 0, *fields)

    @Test fun ignoresUnknownCharacteristic() {
        assertNull(decode("ffff", 0, 70))
    }

    @Test fun truncatedFramesDoNotYieldMeasurements() {
        for (id in listOf("2a37", "2a35", "2a18", "2a5f", "2a5e")) {
            assertNull(id, decode(id))
            assertNull(id, decode(id, 0))
        }
        assertNull(decode("2a37", 1, 10))
        assertNull(decode("2a35", 0, 120, 0, 80, 0, 0))
        assertNull(glucose(3, 0, 0, 1))
    }

    @Test fun bytePulseIsUnsigned() {
        assertEquals(ParsedMeasurement(HealthMetric.PULSE, "180"), decode("2a37", 0, 180))
    }

    @Test fun widePulseUsesBothBytesInLittleEndianOrder() {
        assertEquals("258", decode("2a37", 1, 2, 1)?.value)
    }

    @Test fun pressureUsesFirstTwoValues() {
        assertEquals(ParsedMeasurement(HealthMetric.PRESSURE, "120/80"),
            decode("2a35", 0, 120, 0, 80, 0, 93, 0))
    }

    @Test fun pressureConversionDependsOnUnitFlag() {
        assertEquals("120/75", decode("2a35", 1, 16, 0, 10, 0, 12, 0)?.value)
    }

    @Test fun bothOximeterCharacteristicsReportSaturation() {
        for (id in listOf("2a5e", "2a5f")) {
            assertEquals(ParsedMeasurement(HealthMetric.SPO2, "98"), decode(id, 0, 98, 0, 70, 0))
        }
    }

    @Test fun rejectsInvalidSaturation() {
        assertNull(decode("2a5e", 0, 101, 0, 70, 0))
        assertNull(decode("2a5e", 0, 255, 15, 70, 0))
    }

    @Test fun glucoseRequiresConcentrationFlag() {
        assertNull(glucose(0, 52, 0xc0, 1))
    }

    @Test fun glucoseUsesSignedDecimalExponentAndLocalTimestamp() {
        assertEquals(ParsedMeasurement(HealthMetric.GLUCOSE, "5.2", now), glucose(6, 52, 0xc0, 1))
    }

    @Test fun glucoseWithNegativeOffsetUsesEarlierTime() {
        assertEquals(now - 30 * 60000L, glucose(7, 0xe2, 0xff, 52, 0xc0, 1)?.measuredAtMillis)
    }

    @Test fun glucoseMassUnitsAndPositiveOffset() {
        assertEquals(ParsedMeasurement(HealthMetric.GLUCOSE, "5.0", now + 60000L),
            glucose(3, 1, 0, 9, 0xc0, 1))
    }

    @Test fun rejectsImpossibleCalendarDates() {
        assertNull(glucose(6, 52, 0xc0, 1, day = 31, month = 2))
        assertNull(glucose(6, 52, 0xc0, 1, month = 13))
    }

    @Test fun historyLimitIncludesExactlySevenDays() {
        assertNotNull(glucose(6, 52, 0xc0, 1, day = 8))
        assertNull(glucose(6, 52, 0xc0, 1, day = 7))
    }

    @Test fun rejectsFutureTimestampBeyondOneDay() {
        assertNull(glucose(7, 1, 0, 52, 0xc0, 1, day = 16))
    }
}
