package io.github.benedibiskit.imhelper

import java.util.Calendar
import java.util.Locale
import java.util.UUID
import kotlin.math.pow

internal object MeasurementDecoder {
    private const val MAX_HISTORY_AGE_MS = 7L * 24 * 60 * 60 * 1000
    private const val DAY_MS = 24L * 60 * 60 * 1000
    private val HEART_RATE_MEASUREMENT_UUID: UUID =
        UUID.fromString("00002a37-0000-1000-8000-00805f9b34fb")
    private val BLOOD_PRESSURE_MEASUREMENT_UUID: UUID =
        UUID.fromString("00002a35-0000-1000-8000-00805f9b34fb")
    private val GLUCOSE_MEASUREMENT_UUID: UUID =
        UUID.fromString("00002a18-0000-1000-8000-00805f9b34fb")
    private val PULSE_OXIMETER_MEASUREMENT_UUID: UUID =
        UUID.fromString("00002a5f-0000-1000-8000-00805f9b34fb")
    val PULSE_OXIMETER_SPOT_CHECK_UUID: UUID =
        UUID.fromString("00002a5e-0000-1000-8000-00805f9b34fb")

    fun parse(characteristic: UUID, bytes: ByteArray, now: Long = System.currentTimeMillis()): ParsedMeasurement? {
        if (bytes.isEmpty()) return null
        return when (characteristic) {
            HEART_RATE_MEASUREMENT_UUID -> {
                if (bytes.size < 2) return null
                if (bytes[0].toInt() and 0x01 != 0 && bytes.size < 3) return null
                val bpm = if (bytes[0].toInt() and 0x01 != 0 && bytes.size >= 3) {
                    unsignedShort(bytes, 1)
                } else {
                    unsignedByte(bytes, 1)
                }
                ParsedMeasurement(HealthMetric.PULSE, bpm.toString())
            }
            BLOOD_PRESSURE_MEASUREMENT_UUID -> {
                if (bytes.size < 7) return null
                val flags = unsignedByte(bytes, 0)
                val multiplier = if (flags and 0x01 != 0) 7.50062 else 1.0
                val systolic = decodeSfloat(bytes, 1) * multiplier
                val diastolic = decodeSfloat(bytes, 3) * multiplier
                ParsedMeasurement(
                    HealthMetric.PRESSURE,
                    "${systolic.toInt()}/${diastolic.toInt()}"
                )
            }
            GLUCOSE_MEASUREMENT_UUID -> parseGlucose(bytes, now)
            PULSE_OXIMETER_MEASUREMENT_UUID,
            PULSE_OXIMETER_SPOT_CHECK_UUID -> parsePulseOximetry(bytes)
            else -> null
        }
    }

    private fun parseGlucose(bytes: ByteArray, now: Long): ParsedMeasurement? {
        val flags = unsignedByte(bytes, 0)
        if (flags and 0x02 == 0) return null
        var offset = 10
        val hasTimeOffset = flags and 0x01 != 0
        if (hasTimeOffset) offset += 2
        if (bytes.size < offset + 2) return null
        val concentration = decodeSfloat(bytes, offset)
        val mmolPerLiter = if (flags and 0x04 != 0) {
            concentration * 1000.0
        } else {
            concentration * 5550.0
        }
        val measurementTime = glucoseMeasurementTime(bytes, hasTimeOffset, now) ?: return null
        return ParsedMeasurement(
            HealthMetric.GLUCOSE,
            String.format(Locale.US, "%.1f", mmolPerLiter),
            measurementTime
        )
    }

    private fun glucoseMeasurementTime(bytes: ByteArray, hasTimeOffset: Boolean, now: Long): Long? {
        val year = unsignedShort(bytes, 3)
        val month = unsignedByte(bytes, 5)
        val day = unsignedByte(bytes, 6)
        val hour = unsignedByte(bytes, 7)
        val minute = unsignedByte(bytes, 8)
        val second = unsignedByte(bytes, 9)
        if (year !in 1900..9999 || month !in 1..12 || day !in 1..31 ||
            hour !in 0..23 || minute !in 0..59 || second !in 0..59
        ) return null
        return try {
            val calendar = Calendar.getInstance().apply {
                isLenient = false
                set(year, month - 1, day, hour, minute, second)
                set(Calendar.MILLISECOND, 0)
                if (hasTimeOffset) {
                    val offset = unsignedShort(bytes, 10)
                    val signedOffset = if (offset >= 0x8000) offset - 0x10000 else offset
                    add(Calendar.MINUTE, signedOffset)
                }
            }
            calendar.timeInMillis.takeIf {
                it >= now - MAX_HISTORY_AGE_MS &&
                    it <= now + DAY_MS
            }
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun parsePulseOximetry(bytes: ByteArray): ParsedMeasurement? {
        var offset = 1
        val flags = unsignedByte(bytes, 0)
        if (flags and 0x01 != 0) offset += 7
        if (bytes.size < offset + 2) return null
        val saturation = decodeSfloat(bytes, offset)
        if (!saturation.isFinite() || saturation !in 0.0..100.0) return null
        return ParsedMeasurement(HealthMetric.SPO2, saturation.toInt().toString())
    }

    private fun decodeSfloat(bytes: ByteArray, offset: Int): Double {
        val raw = unsignedShort(bytes, offset)
        var mantissa = raw and 0x0FFF
        if (mantissa >= 0x0800) mantissa -= 0x1000
        var exponent = (raw shr 12) and 0x0F
        if (exponent >= 0x08) exponent -= 0x10
        return mantissa * 10.0.pow(exponent)
    }

    private fun unsignedByte(bytes: ByteArray, offset: Int): Int = bytes[offset].toInt() and 0xFF

    private fun unsignedShort(bytes: ByteArray, offset: Int): Int =
        unsignedByte(bytes, offset) or (unsignedByte(bytes, offset + 1) shl 8)

    data class ParsedMeasurement(
        val metric: HealthMetric,
        val value: String,
        val measuredAtMillis: Long? = null
    )
}
