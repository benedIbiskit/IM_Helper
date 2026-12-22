package io.github.benedibiskit.imhelper

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.util.ArrayDeque
import java.util.Calendar
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.pow

internal data class NearbyBluetoothDevice(
    val address: String,
    val name: String,
    val services: Set<UUID>
) {
    val isMedical: Boolean
        get() = services.any { it in MEDICAL_SERVICES }

    val medicalTypes: List<String>
        get() = services.mapNotNull { MEDICAL_SERVICES[it]?.title }.distinct()

    companion object {
        val MEDICAL_SERVICES = mapOf(
            uuid(0x180D) to MedicalService("Пульс", uuid(0x2A37)),
            uuid(0x1810) to MedicalService("Давление", uuid(0x2A35)),
            uuid(0x1808) to MedicalService("Глюкоза", uuid(0x2A18)),
            uuid(0x1822) to MedicalService("Пульсоксиметр", uuid(0x2A5F))
        )

        private fun uuid(short: Int): UUID =
            UUID.fromString("0000%04x-0000-1000-8000-00805f9b34fb".format(short))
    }
}

internal data class MedicalService(
    val title: String,
    val measurementCharacteristic: UUID
)

internal class MedicalBluetoothManager(
    context: Context,
    private val listener: Listener
) {
    interface Listener {
        fun onDevicesChanged(devices: List<NearbyBluetoothDevice>)
        fun onStatusChanged(message: String)
        fun onDeviceConnectionChanged(address: String, connected: Boolean)
        fun onMeasurement(metric: HealthMetric, value: String, measuredAtMillis: Long?)
        fun onUnsupportedDevice(name: String)
    }

    private val appContext = context.applicationContext
    private val adapter = BluetoothAdapter.getDefaultAdapter()
    private val handler = Handler(Looper.getMainLooper())
    private val devices = LinkedHashMap<String, NearbyBluetoothDevice>()
    private val connections = ConcurrentHashMap<String, BluetoothGatt>()
    private val pendingDescriptors = ConcurrentHashMap<BluetoothGatt, ArrayDeque<BluetoothGattDescriptor>>()
    private var scanner: BluetoothLeScanner? = null
    private var isScanning = false
    private var isClosed = false

    private val stopScanRunnable = Runnable { stopScan() }

    fun discoveredDevices(): List<NearbyBluetoothDevice> = devices.values.toList()

    @SuppressLint("MissingPermission")
    fun startScan() {
        if (isClosed) return
        val bluetoothAdapter = adapter
        if (bluetoothAdapter == null) {
            listener.onStatusChanged("Bluetooth не поддерживается этим устройством.")
            return
        }
        if (!bluetoothAdapter.isEnabled) {
            listener.onStatusChanged("Включите Bluetooth в настройках телефона.")
            return
        }
        if (android.os.Build.VERSION.SDK_INT <= android.os.Build.VERSION_CODES.R && !isLocationEnabled()) {
            listener.onStatusChanged(appContext.getString(R.string.bluetooth_enable_location))
            return
        }
        val leScanner = bluetoothAdapter.bluetoothLeScanner
        if (leScanner == null) {
            listener.onStatusChanged("BLE-сканирование недоступно.")
            return
        }

        stopScan()
        devices.clear()
        scanner = leScanner
        isScanning = true
        listener.onDevicesChanged(emptyList())
        listener.onStatusChanged(appContext.getString(R.string.bluetooth_scanning))
        try {
            leScanner.startScan(
                null,
                ScanSettings.Builder()
                    .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                    .build(),
                scanCallback
            )
            handler.postDelayed(stopScanRunnable, SCAN_DURATION_MS)
        } catch (error: SecurityException) {
            isScanning = false
            listener.onStatusChanged("Нет разрешения на поиск Bluetooth-устройств.")
            Log.w(TAG, "Bluetooth scan permission was not granted", error)
        } catch (error: IllegalStateException) {
            isScanning = false
            listener.onStatusChanged("Не удалось запустить поиск Bluetooth-устройств.")
            Log.e(TAG, "Unable to start Bluetooth scan", error)
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        handler.removeCallbacks(stopScanRunnable)
        if (!isScanning) return
        isScanning = false
        try {
            scanner?.stopScan(scanCallback)
        } catch (error: SecurityException) {
            Log.w(TAG, "Unable to stop Bluetooth scan without permission", error)
        }
        scanner = null
        listener.onStatusChanged(
            if (devices.values.none { it.isMedical }) {
                appContext.getString(R.string.bluetooth_no_medical_devices)
            } else {
                appContext.getString(
                    R.string.bluetooth_medical_devices_found,
                    devices.values.count { it.isMedical }
                )
            }
        )
    }

    @SuppressLint("MissingPermission")
    fun connect(address: String) {
        if (isClosed) return
        val nearbyDevice = devices[address] ?: return
        if (!nearbyDevice.isMedical) {
            listener.onUnsupportedDevice(nearbyDevice.name)
            return
        }
        if (connections.containsKey(address)) {
            listener.onStatusChanged("${nearbyDevice.name}: уже подключено.")
            return
        }
        val bluetoothDevice = try {
            adapter?.getRemoteDevice(address)
        } catch (error: IllegalArgumentException) {
            Log.w(TAG, "Invalid BLE device address", error)
            null
        }
        if (bluetoothDevice == null) {
            listener.onStatusChanged("Устройство больше недоступно.")
            return
        }
        listener.onStatusChanged("Подключение к ${nearbyDevice.name}…")
        try {
            val gatt = bluetoothDevice.connectGatt(
                appContext,
                false,
                gattCallback,
                BluetoothDevice.TRANSPORT_LE
            )
            if (gatt == null) {
                listener.onStatusChanged("Не удалось начать подключение.")
            } else {
                connections[address] = gatt
            }
        } catch (error: SecurityException) {
            listener.onStatusChanged("Нет разрешения на подключение к Bluetooth-устройству.")
            Log.w(TAG, "Bluetooth connect permission was not granted", error)
        }
    }

    fun close() {
        isClosed = true
        stopScan()
        connections.values.forEach { gatt ->
            try {
                gatt.disconnect()
            } catch (error: SecurityException) {
                Log.w(TAG, "Unable to disconnect Bluetooth GATT connection", error)
            }
            try {
                gatt.close()
            } catch (error: SecurityException) {
                Log.w(TAG, "Unable to close Bluetooth GATT connection", error)
            }
        }
        connections.clear()
        pendingDescriptors.clear()
    }

    private fun isLocationEnabled(): Boolean {
        val locationManager = appContext.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            locationManager.isLocationEnabled
        } else {
            locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            handler.post {
                if (isClosed || !isScanning) return@post
                val address = result.device.address ?: return@post
                val advertisedServices = result.scanRecord?.serviceUuids
                    ?.mapTo(linkedSetOf()) { it.uuid }
                    .orEmpty()
                val serviceData = result.scanRecord?.serviceData?.keys
                    ?.mapTo(linkedSetOf()) { it.uuid }
                    .orEmpty()
                val services = advertisedServices + serviceData
                val name = result.scanRecord?.deviceName
                    ?: try { result.device.name } catch (_: SecurityException) { null }
                    ?: "Bluetooth ${address.takeLast(5)}"
                val candidate = NearbyBluetoothDevice(address, name, services)
                if (devices[address] != candidate) {
                    devices[address] = candidate
                    listener.onDevicesChanged(devices.values.toList())
                }
            }
        }

        override fun onScanFailed(errorCode: Int) {
            handler.post {
                if (isClosed || !isScanning) return@post
                isScanning = false
                handler.removeCallbacks(stopScanRunnable)
                listener.onStatusChanged("Поиск завершился с ошибкой ($errorCode).")
                Log.e(TAG, "Bluetooth LE scan failed with code $errorCode")
            }
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (isClosed) {
                closeConnection(gatt)
                return
            }
            if (status != BluetoothGatt.GATT_SUCCESS) {
                closeConnection(gatt)
                listener.onStatusChanged("Ошибка подключения к ${deviceName(gatt)} ($status).")
                return
            }
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    listener.onDeviceConnectionChanged(gatt.device.address, true)
                    listener.onStatusChanged("Подключено к ${deviceName(gatt)}. Настройка измерений…")
                    try {
                        if (!gatt.discoverServices()) {
                            closeConnection(gatt)
                            listener.onStatusChanged("Не удалось получить службы медицинского устройства.")
                        }
                    } catch (error: SecurityException) {
                        closeConnection(gatt)
                        listener.onStatusChanged("Нет разрешения для чтения служб устройства.")
                        Log.w(TAG, "Bluetooth connect permission was revoked", error)
                    }
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    closeConnection(gatt)
                    listener.onStatusChanged("Соединение с ${deviceName(gatt)} завершено.")
                }
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (isClosed) return
            if (status != BluetoothGatt.GATT_SUCCESS) {
                closeConnection(gatt)
                listener.onStatusChanged("Не удалось прочитать службы устройства.")
                return
            }
            val descriptors = ArrayDeque<BluetoothGattDescriptor>()
            var measurementCount = 0
            gatt.services.forEach { service ->
                val recognized = NearbyBluetoothDevice.MEDICAL_SERVICES[service.uuid] ?: return@forEach
                val characteristic = service.getCharacteristic(recognized.measurementCharacteristic)
                    ?: (if (service.uuid == PULSE_OXIMETER_SERVICE_UUID) {
                        service.getCharacteristic(PULSE_OXIMETER_SPOT_CHECK_UUID)
                    } else {
                        null
                    })
                    ?: return@forEach
                measurementCount++
                val subscribed = try {
                    gatt.setCharacteristicNotification(characteristic, true)
                } catch (_: SecurityException) {
                    false
                }
                if (!subscribed) {
                    measurementCount--
                    Log.w(TAG, "Unable to enable updates for ${characteristic.uuid}")
                    return@forEach
                }
                val descriptor = characteristic.getDescriptor(CLIENT_CHARACTERISTIC_CONFIGURATION)
                if (
                    descriptor == null ||
                    characteristic.properties and (
                        BluetoothGattCharacteristic.PROPERTY_NOTIFY or
                            BluetoothGattCharacteristic.PROPERTY_INDICATE
                        ) == 0
                ) {
                    measurementCount--
                    Log.w(TAG, "No supported measurement subscription for ${characteristic.uuid}")
                    return@forEach
                }
                descriptor.value = if (
                    characteristic.properties and BluetoothGattCharacteristic.PROPERTY_INDICATE != 0
                ) BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
                else BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                descriptors.add(descriptor)
                if (service.uuid == GLUCOSE_SERVICE_UUID) {
                    val accessControlPoint = service.getCharacteristic(GLUCOSE_RACP_UUID)
                    if (accessControlPoint != null) {
                        val racpDescriptor =
                            accessControlPoint.getDescriptor(CLIENT_CHARACTERISTIC_CONFIGURATION)
                        if (racpDescriptor != null) {
                            racpDescriptor.value = BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
                            descriptors.add(racpDescriptor)
                        }
                    }
                }
            }
            if (measurementCount == 0) {
                closeConnection(gatt)
                listener.onStatusChanged("Устройство не предоставляет поддерживаемые медицинские измерения.")
                return
            }
            pendingDescriptors[gatt] = descriptors
            writeNextDescriptor(gatt)
        }

        @Deprecated("Deprecated in Android 13; kept for devices before API 33")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            parseMeasurement(characteristic.uuid, characteristic.value)
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            parseMeasurement(characteristic.uuid, value)
        }

        override fun onDescriptorWrite(
            gatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int
        ) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                Log.w(TAG, "Unable to subscribe to ${descriptor.characteristic.uuid}")
            }
            writeNextDescriptor(gatt)
        }

        override fun onCharacteristicWrite(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            if (characteristic.uuid == GLUCOSE_RACP_UUID) {
                listener.onStatusChanged(
                    if (status == BluetoothGatt.GATT_SUCCESS) {
                        "${deviceName(gatt)} подключено. Ожидание измерений."
                    } else {
                        "Глюкометр подключён, но не удалось запросить записи."
                    }
                )
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun writeNextDescriptor(gatt: BluetoothGatt) {
        val next = pendingDescriptors[gatt]?.pollFirst()
        if (next == null) {
            pendingDescriptors.remove(gatt)
            val glucoseRacp = gatt.getService(GLUCOSE_SERVICE_UUID)
                ?.getCharacteristic(GLUCOSE_RACP_UUID)
            if (glucoseRacp != null) {
                if (glucoseRacp.properties and BluetoothGattCharacteristic.PROPERTY_WRITE != 0) {
                    glucoseRacp.value = byteArrayOf(0x01, 0x01)
                    if (gatt.writeCharacteristic(glucoseRacp)) return
                }
            }
            listener.onStatusChanged("${deviceName(gatt)} подключено. Ожидание измерений.")
            return
        }
        if (!gatt.writeDescriptor(next)) {
            Log.w(TAG, "Unable to write Bluetooth descriptor ${next.uuid}")
            handler.post { writeNextDescriptor(gatt) }
        }
    }

    private fun parseMeasurement(characteristic: UUID, bytes: ByteArray) {
        if (bytes.isEmpty()) return
        val value = when (characteristic) {
            HEART_RATE_MEASUREMENT_UUID -> {
                if (bytes.size < 2) return
                if (bytes[0].toInt() and 0x01 != 0 && bytes.size < 3) return
                val bpm = if (bytes[0].toInt() and 0x01 != 0 && bytes.size >= 3) {
                    unsignedShort(bytes, 1)
                } else {
                    unsignedByte(bytes, 1)
                }
                ParsedMeasurement(HealthMetric.PULSE, bpm.toString())
            }
            BLOOD_PRESSURE_MEASUREMENT_UUID -> {
                if (bytes.size < 7) return
                val flags = unsignedByte(bytes, 0)
                val multiplier = if (flags and 0x01 != 0) 7.50062 else 1.0
                val systolic = decodeSfloat(bytes, 1) * multiplier
                val diastolic = decodeSfloat(bytes, 3) * multiplier
                ParsedMeasurement(
                    HealthMetric.PRESSURE,
                    "${systolic.toInt()}/${diastolic.toInt()}"
                )
            }
            GLUCOSE_MEASUREMENT_UUID -> parseGlucose(bytes) ?: return
            PULSE_OXIMETER_MEASUREMENT_UUID,
            PULSE_OXIMETER_SPOT_CHECK_UUID -> parsePulseOximetry(bytes) ?: return
            else -> return
        }
        listener.onMeasurement(value.metric, value.value, value.measuredAtMillis)
    }

    private fun parseGlucose(bytes: ByteArray): ParsedMeasurement? {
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
        val measurementTime = glucoseMeasurementTime(bytes, hasTimeOffset) ?: return null
        return ParsedMeasurement(
            HealthMetric.GLUCOSE,
            String.format(Locale.US, "%.1f", mmolPerLiter),
            measurementTime
        )
    }

    private fun glucoseMeasurementTime(bytes: ByteArray, hasTimeOffset: Boolean): Long? {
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
                it >= System.currentTimeMillis() - MAX_HISTORY_AGE_MS &&
                    it <= System.currentTimeMillis() + DAY_MS
            }
        } catch (_: IllegalArgumentException) {
            Log.w(TAG, "Ignoring glucose measurement with invalid base time.")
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

    private data class ParsedMeasurement(
        val metric: HealthMetric,
        val value: String,
        val measuredAtMillis: Long? = null
    )

    @SuppressLint("MissingPermission")
    private fun deviceName(gatt: BluetoothGatt): String =
        devices[gatt.device.address]?.name ?: "устройство"

    @SuppressLint("MissingPermission")
    private fun closeConnection(gatt: BluetoothGatt) {
        connections.remove(gatt.device.address)
        listener.onDeviceConnectionChanged(gatt.device.address, false)
        pendingDescriptors.remove(gatt)
        try {
            gatt.close()
        } catch (error: SecurityException) {
            Log.w(TAG, "Unable to release GATT connection", error)
        }
    }

    private companion object {
        const val TAG = "MedicalBluetooth"
        const val SCAN_DURATION_MS = 15_000L
        const val MAX_HISTORY_AGE_MS = 7L * 24 * 60 * 60 * 1000
        const val DAY_MS = 24L * 60 * 60 * 1000
        val CLIENT_CHARACTERISTIC_CONFIGURATION: UUID =
            UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        val HEART_RATE_MEASUREMENT_UUID: UUID =
            UUID.fromString("00002a37-0000-1000-8000-00805f9b34fb")
        val BLOOD_PRESSURE_MEASUREMENT_UUID: UUID =
            UUID.fromString("00002a35-0000-1000-8000-00805f9b34fb")
        val GLUCOSE_SERVICE_UUID: UUID =
            UUID.fromString("00001808-0000-1000-8000-00805f9b34fb")
        val PULSE_OXIMETER_SERVICE_UUID: UUID =
            UUID.fromString("00001822-0000-1000-8000-00805f9b34fb")
        val GLUCOSE_MEASUREMENT_UUID: UUID =
            UUID.fromString("00002a18-0000-1000-8000-00805f9b34fb")
        val GLUCOSE_RACP_UUID: UUID =
            UUID.fromString("00002a52-0000-1000-8000-00805f9b34fb")
        val PULSE_OXIMETER_MEASUREMENT_UUID: UUID =
            UUID.fromString("00002a5f-0000-1000-8000-00805f9b34fb")
        val PULSE_OXIMETER_SPOT_CHECK_UUID: UUID =
            UUID.fromString("00002a5e-0000-1000-8000-00805f9b34fb")
    }
}
