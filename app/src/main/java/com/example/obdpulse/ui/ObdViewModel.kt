package com.example.obdpulse.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.obdpulse.BuildConfig
import com.example.obdpulse.obd.AccelTestState
import com.example.obdpulse.obd.AdapterInfo
import com.example.obdpulse.obd.BatteryTestResult
import com.example.obdpulse.obd.ChartMetric
import com.example.obdpulse.obd.ConnectionState
import com.example.obdpulse.obd.DashboardBackground
import com.example.obdpulse.obd.DetailMetric
import com.example.obdpulse.obd.Diagnostics
import com.example.obdpulse.obd.DtcDatabase
import com.example.obdpulse.obd.DtcHistoryEntry
import com.example.obdpulse.obd.Elm327Client
import com.example.obdpulse.obd.EngineLimits
import com.example.obdpulse.obd.FreezeFrame
import com.example.obdpulse.obd.GearEstimator
import com.example.obdpulse.obd.Maintenance
import com.example.obdpulse.obd.MaintenanceRecord
import com.example.obdpulse.obd.MonitorStatus
import com.example.obdpulse.obd.ObdTelemetry
import com.example.obdpulse.obd.ObdUiState
import com.example.obdpulse.obd.PairedDevice
import com.example.obdpulse.obd.Readiness
import com.example.obdpulse.obd.ThemeMode
import com.example.obdpulse.obd.TripStats
import com.example.obdpulse.obd.UnitSystem
import com.example.obdpulse.obd.VehicleInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.BufferedWriter
import java.io.File
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.sin
import kotlin.coroutines.coroutineContext

class ObdViewModel(application: Application) : AndroidViewModel(application) {
    private val btManager = application.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private val adapter: BluetoothAdapter? = btManager.adapter
    private val client = Elm327Client(adapter, application)
    private val prefs = application.getSharedPreferences("obd_pulse_prefs", Context.MODE_PRIVATE)
    private val historyFile = File(application.filesDir, "dtc_history.txt")
    private val backgroundPhotoFile = File(application.filesDir, "dashboard_background.jpg")
    private var pollJob: Job? = null
    private var connectJob: Job? = null
    private var bleScanJob: Job? = null
    private var bleScanner: BluetoothLeScanner? = null
    private var bleCallback: ScanCallback? = null
    private var tripWriter: BufferedWriter? = null
    private var batteryJob: Job? = null
    private var accelJob: Job? = null
    private var mockStartMs: Long = 0L
    private var autoConnectTried = false
    private var pendingAutoConnect = false
    private var lastAlertKey: String? = null
    private var lastBeepAt: Long = 0L
    private var toneGenerator: ToneGenerator? = null
    private var lastStoredCodes: Set<String> = emptySet()
    private var lastPendingCodes: Set<String> = emptySet()
    private val chartSamples = ArrayDeque<Pair<Long, Float>>()
    private var tripStartMs: Long = 0L
    private var lastSampleMs: Long = 0L
    private var tripDistanceKm = 0.0
    private var tripLiters = 0.0
    private var tripMaxSpeed = 0
    private var tripSampleCount = 0
    private var lastTripMs = 0L
    private var lastTransTempC: Int? = null
    private var lastTransPollMs = 0L
    // Odometer shown on the dashboard: distance driven while this app is connected,
    // or a value the user enters in manual mode.
    private var odometerKm = prefs.getFloat(
        KEY_ODOMETER,
        if (BuildConfig.MOCK_ONLY) MOCK_ODOMETER_KM.toFloat() else 0f
    ).toDouble()
    private var lastOdoSampleMs = 0L
    private var lastOdoSaveMs = 0L
    @Volatile
    private var appInForeground = true

    private val _uiState = MutableStateFlow(ObdUiState())
    val uiState: StateFlow<ObdUiState> = _uiState

    init {
        val theme = runCatching {
            ThemeMode.valueOf(prefs.getString(KEY_THEME, ThemeMode.AUTO.name) ?: ThemeMode.AUTO.name)
        }.getOrDefault(ThemeMode.AUTO)
        val units = runCatching {
            UnitSystem.valueOf(prefs.getString(KEY_UNITS, UnitSystem.METRIC.name) ?: UnitSystem.METRIC.name)
        }.getOrDefault(UnitSystem.METRIC)
        val alerts = prefs.getBoolean(KEY_ALERTS, true)
        val fuelPrice = prefs.getFloat(KEY_FUEL_PRICE, 1.70f).toDouble()
        val currency = prefs.getString(KEY_CURRENCY, "$") ?: "$"
        val savedBackground = runCatching {
            DashboardBackground.valueOf(prefs.getString(KEY_BACKGROUND, DashboardBackground.DEFAULT.name) ?: DashboardBackground.DEFAULT.name)
        }.getOrDefault(DashboardBackground.DEFAULT)
        val backgroundPhotoPath = backgroundPhotoFile.takeIf { it.exists() }?.absolutePath
        val background = if (savedBackground == DashboardBackground.PHOTO && backgroundPhotoPath == null) {
            DashboardBackground.DEFAULT
        } else {
            savedBackground
        }
        val scrim = prefs.getFloat(KEY_BACKGROUND_SCRIM, 0.55f)
        val acknowledged = prefs.getStringSet(KEY_ACK_CODES, emptySet()).orEmpty()
        val savedMaintenance = prefs.getStringSet(KEY_MAINTENANCE, emptySet()).orEmpty().mapNotNull { item ->
            val parts = item.split("|")
            val id = parts.getOrNull(0) ?: return@mapNotNull null
            val km = parts.getOrNull(1)?.toDoubleOrNull() ?: return@mapNotNull null
            val time = parts.getOrNull(2)?.toLongOrNull() ?: return@mapNotNull null
            id to MaintenanceRecord(
                km,
                time,
                marked = parts.getOrNull(3) == "1",
                customIntervalKm = parts.getOrNull(4)?.toIntOrNull(),
                customIntervalDays = parts.getOrNull(5)?.toIntOrNull()
            )
        }.toMap()
        val odometerManual = prefs.getBoolean(KEY_ODOMETER_MANUAL, false)
        val defaults = Maintenance.initialRecords(odometerKm, System.currentTimeMillis())
        val maintenance = Maintenance.items.associate { item ->
            item.id to (savedMaintenance[item.id] ?: defaults.getValue(item.id))
        }
        if (maintenance != savedMaintenance) {
            prefs.edit().putStringSet(KEY_MAINTENANCE, encodeMaintenance(maintenance)).apply()
        }
        val savedDetails = prefs.getStringSet(KEY_DETAILS, null)?.mapNotNull { name ->
            runCatching { DetailMetric.valueOf(name) }.getOrNull()
        }?.sortedBy { it.ordinal }
        _uiState.update {
            it.copy(
                themeMode = theme,
                units = units,
                alertsEnabled = alerts,
                dtcHistory = loadHistory(),
                background = background,
                backgroundPhotoPath = backgroundPhotoPath,
                backgroundScrim = scrim,
                acknowledgedCodes = acknowledged,
                maintenance = maintenance,
                dashboardDetails = savedDetails ?: it.dashboardDetails,
                odometerKm = odometerKm,
                odometerManual = odometerManual,
                fuelPricePerL = fuelPrice,
                currencySymbol = currency,
                mockMode = BuildConfig.MOCK_ONLY
            )
        }
        viewModelScope.launch(Dispatchers.IO) { DtcDatabase.initialize(application) }
    }

    fun unlockApp() {
        _uiState.update { it.copy(unlocked = true) }
        if (BuildConfig.MOCK_ONLY) connect(MOCK_DEVICE)
    }

    fun lockApp() {
        if (_uiState.value.connectionState != ConnectionState.DISCONNECTED) disconnect()
        _uiState.update { it.copy(unlocked = false) }
    }

    fun toggleDetailMetric(metric: DetailMetric) {
        val current = _uiState.value.dashboardDetails
        val next = if (metric in current) {
            current - metric
        } else {
            (current + metric).sortedBy { it.ordinal }
        }
        prefs.edit().putStringSet(KEY_DETAILS, next.map { it.name }.toSet()).apply()
        _uiState.update { it.copy(dashboardDetails = next) }
    }

    fun setAppForeground(foreground: Boolean) {
        appInForeground = foreground
        if (foreground && pendingAutoConnect) {
            pendingAutoConnect = false
            maybeAutoConnect(_uiState.value.pairedDevices)
        }
    }

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(getApplication(), permission) == PackageManager.PERMISSION_GRANTED

    private fun hasConnectPermission(): Boolean =
        hasPermission(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Manifest.permission.BLUETOOTH_CONNECT else Manifest.permission.ACCESS_FINE_LOCATION)

    private fun hasScanPermission(): Boolean =
        hasPermission(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Manifest.permission.BLUETOOTH_SCAN else Manifest.permission.ACCESS_FINE_LOCATION)

    fun onPermissionResult(allGranted: Boolean) {
        if (allGranted || hasConnectPermission()) {
            loadPairedDevices()
        } else {
            _uiState.update {
                it.copy(pairedDevices = emptyList(), statusMessage = "Bluetooth permission denied. Allow it in app settings.")
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun loadPairedDevices() {
        if (BuildConfig.MOCK_ONLY) {
            _uiState.update { it.copy(pairedDevices = listOf(MOCK_DEVICE)) }
            return
        }
        if (!hasConnectPermission()) {
            _uiState.update {
                it.copy(pairedDevices = emptyList(), statusMessage = "Bluetooth permission denied. Allow it in app settings.")
            }
            return
        }
        val bonded = runCatching {
            adapter?.bondedDevices?.map { device ->
                PairedDevice(
                    name = runCatching { device.name }.getOrNull() ?: "Unknown Device",
                    address = device.address,
                    isBle = false
                )
            }.orEmpty()
        }.getOrDefault(emptyList())

        val devices = if (_uiState.value.mockMode) {
            listOf(PairedDevice("Mock OBD adapter (demo)", "MOCK", isBle = false)) + bonded
        } else {
            bonded
        }

        _uiState.update { state ->
            val busy = state.connectionState == ConnectionState.CONNECTED ||
                state.connectionState == ConnectionState.RECONNECTING ||
                state.connectionState == ConnectionState.CONNECTING
            state.copy(
                pairedDevices = devices,
                statusMessage = when {
                    busy -> state.statusMessage
                    devices.isEmpty() -> "No paired devices. Pair the adapter in Android settings, or tap Scan BLE."
                    else -> "Tap a device to connect"
                }
            )
        }
        maybeAutoConnect(devices)
    }

    private fun maybeAutoConnect(devices: List<PairedDevice>) {
        if (autoConnectTried) return
        val state = _uiState.value
        if (state.connectionState != ConnectionState.DISCONNECTED || state.mockMode) return
        if (devices.isEmpty()) return
        val savedAddress = prefs.getString(KEY_ADAPTER_ADDRESS, null)
        if (savedAddress == null || prefs.getBoolean(KEY_ADAPTER_BLE, false)) {
            autoConnectTried = true
            return
        }
        val match = devices.firstOrNull { it.address == savedAddress && !it.isBle && it.address != "MOCK" }
        if (match == null) {
            autoConnectTried = true
            return
        }
        if (!appInForeground) {
            pendingAutoConnect = true
            return
        }
        autoConnectTried = true
        connect(match)
    }

    @SuppressLint("MissingPermission")
    fun startBleScan() {
        if (BuildConfig.MOCK_ONLY) return
        if (!hasScanPermission()) {
            _uiState.update { it.copy(statusMessage = "Bluetooth scan permission needed for BLE") }
            return
        }
        val scanner = runCatching { adapter?.bluetoothLeScanner }.getOrNull()
        if (scanner == null) {
            _uiState.update { it.copy(statusMessage = "BLE is not supported on this phone") }
            return
        }
        stopBleScan()
        val found = linkedMapOf<String, PairedDevice>()
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val name = runCatching { result.device.name ?: result.scanRecord?.deviceName }.getOrNull() ?: return
                if (!looksLikeObdAdapter(name)) return
                val device = PairedDevice(name = name, address = result.device.address, isBle = true)
                if (found.put(device.address, device) == null) {
                    _uiState.update { it.copy(bleDevices = found.values.toList()) }
                }
            }

            override fun onScanFailed(errorCode: Int) {
                _uiState.update { it.copy(isScanningBle = false, statusMessage = "BLE scan failed (code $errorCode)") }
            }
        }
        bleScanner = scanner
        bleCallback = callback
        _uiState.update { it.copy(isScanningBle = true, bleDevices = emptyList(), statusMessage = "Scanning for BLE adapters (10 s)...") }
        val started = runCatching { scanner.startScan(callback) }.isSuccess
        if (!started) {
            bleScanner = null
            bleCallback = null
            _uiState.update { it.copy(isScanningBle = false, statusMessage = "Could not start BLE scan") }
            return
        }
        bleScanJob = viewModelScope.launch {
            delay(10_000)
            stopBleScan()
            val state = _uiState.value
            if (state.connectionState != ConnectionState.CONNECTED && state.connectionState != ConnectionState.RECONNECTING) {
                _uiState.update {
                    it.copy(statusMessage = if (it.bleDevices.isEmpty()) "No BLE OBD adapters found" else "Tap a BLE adapter to connect")
                }
            }
        }
    }

    fun stopBleScan() {
        bleScanJob?.cancel()
        bleScanJob = null
        val callback = bleCallback
        val scanner = bleScanner
        bleCallback = null
        bleScanner = null
        if (callback != null && scanner != null) runCatching { scanner.stopScan(callback) }
        if (_uiState.value.isScanningBle) _uiState.update { it.copy(isScanningBle = false) }
    }

    private fun looksLikeObdAdapter(name: String): Boolean {
        val upper = name.uppercase(Locale.US)
        return listOf("OBD", "ELM", "VLINK", "V-LINK", "VEEPEAK", "KONNWEI", "CARISTA", "VINT").any { upper.contains(it) }
    }

    fun connect(device: PairedDevice) {
        pollJob?.cancel()
        connectJob?.cancel()
        stopBleScan()
        lastStoredCodes = emptySet()
        lastPendingCodes = emptySet()
        lastAlertKey = null
        chartSamples.clear()
        lastOdoSampleMs = 0L
        lastOdoSaveMs = 0L
        lastTripMs = 0L
        lastTransTempC = null
        lastTransPollMs = 0L
        batteryJob?.cancel()
        accelJob?.cancel()
        _uiState.update {
            it.copy(
                connectionState = ConnectionState.CONNECTING,
                selectedDevice = device,
                statusMessage = "Connecting to ${device.name}...",
                odometerKm = odometerKm,
                adapterInfo = null,
                vehicleInfo = null,
                currentAlert = null,
                chartPoints = emptyList(),
                dtcs = emptyList(),
                pendingDtcs = emptyList(),
                permanentDtcs = emptyList(),
                readiness = null,
                freezeFrame = null,
                scanError = null,
                tripStats = null,
                tripFilePath = null,
                batteryTest = null,
                batteryTestRunning = false,
                accelTest = null,
                showAcknowledged = false
            )
        }
        connectJob = viewModelScope.launch {
            stopRecordingInternal()
            if (_uiState.value.mockMode && device.address == "MOCK") {
                mockStartMs = System.currentTimeMillis()
                onConnected(device, AdapterInfo("Mock OBD adapter v1.5", "CAN 11-bit 500k", false))
                return@launch
            }
            val result = client.connect(device.address, device.isBle)
            val state = _uiState.value
            if (!isActive || state.selectedDevice != device || state.connectionState != ConnectionState.CONNECTING) return@launch
            result
                .onSuccess { info ->
                    prefs.edit()
                        .putString(KEY_ADAPTER_ADDRESS, device.address)
                        .putBoolean(KEY_ADAPTER_BLE, device.isBle)
                        .apply()
                    onConnected(device, info)
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(connectionState = ConnectionState.ERROR, statusMessage = err.message ?: "Connection failed")
                    }
                }
        }
    }

    private fun onConnected(device: PairedDevice, info: AdapterInfo) {
        val mock = _uiState.value.mockMode && device.address == "MOCK"
        _uiState.update {
            it.copy(
                connectionState = ConnectionState.CONNECTED,
                adapterInfo = info,
                statusMessage = if (mock) "Mock data active (no car needed)" else "Connected to ${device.name}"
            )
        }
        startPolling(device)
        viewModelScope.launch {
            val vehicle = if (mock) {
                VehicleInfo(vin = "1HGCM82633A004352", calibrationId = "00000000", cvn = "00000000", ecuName = "ECM-ENGINE")
            } else {
                runCatching { client.readVehicleInfo() }.getOrNull() ?: VehicleInfo()
            }
            val state = _uiState.value
            if (state.selectedDevice == device &&
                (state.connectionState == ConnectionState.CONNECTED || state.connectionState == ConnectionState.RECONNECTING) &&
                (vehicle.vin.isNotEmpty() || vehicle.calibrationId.isNotEmpty() || vehicle.cvn.isNotEmpty() || vehicle.ecuName.isNotEmpty())
            ) {
                _uiState.update { it.copy(vehicleInfo = vehicle) }
            }
        }
    }

    private fun startPolling(device: PairedDevice) {
        pollJob?.cancel()
        pollJob = viewModelScope.launch {
            while (isActive) {
                if (!appInForeground) {
                    delay(250)
                    continue
                }
                val started = System.currentTimeMillis()
                val mock = _uiState.value.mockMode
                val previousGear = _uiState.value.telemetry.gear
                val data = try {
                    if (mock) {
                        mockTelemetryTick(previousGear)
                    } else {
                        if (started - lastTransPollMs >= TRANS_POLL_MS) {
                            lastTransPollMs = started
                            lastTransTempC = client.readTransmissionTemp()
                        }
                        val raw = client.pollTelemetry()
                        raw.copy(
                            gear = GearEstimator.estimate(raw.rpm, raw.speedKmh, previousGear),
                            transTempC = lastTransTempC
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    if (!reconnect(device)) return@launch
                    continue
                }
                val now = System.currentTimeMillis()
                val dtSec = if (lastOdoSampleMs > 0L) {
                    ((now - lastOdoSampleMs) / 1000.0).coerceIn(0.0, 5.0)
                } else {
                    0.0
                }
                lastOdoSampleMs = now
                if (!_uiState.value.odometerManual) {
                    odometerKm += data.speedKmh * dtSec / 3600.0
                    if (now - lastOdoSaveMs >= 10_000L) {
                        lastOdoSaveMs = now
                        prefs.edit().putFloat(KEY_ODOMETER, odometerKm.toFloat()).apply()
                    }
                }
                _uiState.update {
                    it.copy(
                        telemetry = data,
                        odometerKm = odometerKm,
                        lastUpdatedMs = now,
                        connectionState = ConnectionState.CONNECTED
                    )
                }
                evaluateAlerts(data)
                updateTripComputer(data, now)
                appendTripSample(data, now)
                val elapsed = System.currentTimeMillis() - started
                delay((150L - elapsed).coerceAtLeast(20L))
            }
        }
    }

    private suspend fun reconnect(device: PairedDevice): Boolean {
        var attempt = 0
        while (attempt < MAX_RECONNECT_ATTEMPTS) {
            if (!coroutineContext.isActive) return false
            attempt++
            _uiState.update {
                it.copy(
                    connectionState = ConnectionState.RECONNECTING,
                    statusMessage = "Link lost. Reconnecting (attempt $attempt/$MAX_RECONNECT_ATTEMPTS)..."
                )
            }
            delay(500L * attempt)
            if (!coroutineContext.isActive) return false
            val result = client.connect(device.address, device.isBle)
            if (!coroutineContext.isActive) return false
            result.onSuccess { info -> _uiState.update { it.copy(adapterInfo = info) } }
            if (result.isSuccess) {
                _uiState.update {
                    it.copy(connectionState = ConnectionState.CONNECTED, statusMessage = "Reconnected to ${device.name}")
                }
                return true
            }
        }
        _uiState.update {
            it.copy(connectionState = ConnectionState.ERROR, statusMessage = "Lost connection to ${device.name}")
        }
        return false
    }

    private fun evaluateAlerts(t: ObdTelemetry) {
        val alert = when {
            t.rpm > EngineLimits.WARN_RPM -> "High RPM"
            t.coolantTempC > 105 -> "Engine too hot"
            (t.transTempC ?: 0) > 115 -> "Transmission too hot"
            t.batteryVoltage in 1.0..12.1 -> "Battery voltage low"
            else -> null
        }
        if (alert != lastAlertKey) {
            lastAlertKey = alert
            if (alert != null && _uiState.value.alertsEnabled) notifyAlert()
        }
        if (_uiState.value.currentAlert != alert) {
            _uiState.update { it.copy(currentAlert = alert) }
        }
    }

    private fun notifyAlert() {
        val now = System.currentTimeMillis()
        if (now - lastBeepAt < 8000L) return
        lastBeepAt = now
        runCatching {
            if (toneGenerator == null) {
                toneGenerator = ToneGenerator(AudioManager.STREAM_ALARM, 80)
            }
            toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP2, 350)
        }
        runCatching {
            val app = getApplication<Application>()
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = app.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                manager.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                app.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            vibrator.vibrate(VibrationEffect.createOneShot(300, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }

    private fun sampleChart(t: ObdTelemetry) {
        val now = System.currentTimeMillis()
        val value = when (_uiState.value.chartMetric) {
            ChartMetric.RPM -> t.rpm.toFloat()
            ChartMetric.SPEED -> t.speedKmh.toFloat()
            ChartMetric.COOLANT -> t.coolantTempC.toFloat()
            ChartMetric.VOLTAGE -> t.batteryVoltage.toFloat()
        }
        chartSamples.addLast(now to value)
        while (chartSamples.isNotEmpty() && now - chartSamples.first().first > 60_000L) {
            chartSamples.removeFirst()
        }
        _uiState.update { it.copy(chartPoints = chartSamples.map { it.second }) }
    }

    fun scanDtcs() {
        if (_uiState.value.connectionState != ConnectionState.CONNECTED) return
        viewModelScope.launch {
            _uiState.update { it.copy(statusMessage = "Scanning fault codes...", scanError = null) }
            val diag = try {
                if (_uiState.value.mockMode) mockDiagnostics() else client.readDiagnostics()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                val reason = e.message ?: "No reply from the car"
                _uiState.update {
                    it.copy(
                        statusMessage = "Fault code scan failed",
                        scanError = "Scan failed: $reason. Shown codes are from the last good scan."
                    )
                }
                return@launch
            }
            applyDiagnostics(diag)
            _uiState.update {
                it.copy(
                    scanError = null,
                    statusMessage = when {
                        diag.stored.isNotEmpty() -> "Found ${diag.stored.size} stored fault code(s)"
                        diag.pending.isNotEmpty() -> "Found ${diag.pending.size} pending fault code(s)"
                        diag.permanent.isNotEmpty() -> "Found ${diag.permanent.size} permanent fault code(s)"
                        else -> "No stored, pending or permanent fault codes"
                    }
                )
            }
        }
    }

    fun clearDtcs() {
        if (_uiState.value.connectionState != ConnectionState.CONNECTED) return
        viewModelScope.launch {
            _uiState.update { it.copy(statusMessage = "Clearing fault codes...", scanError = null) }
            if (_uiState.value.mockMode) {
                val before = _uiState.value
                recordClearedHistory()
                val remainingPermanent = normalizeCodes(before.permanentDtcs)
                val readiness = before.readiness?.copy(
                    milOn = remainingPermanent.isNotEmpty(),
                    dtcCount = remainingPermanent.size
                )
                val diag = Diagnostics(
                    stored = emptyList(),
                    pending = emptyList(),
                    permanent = remainingPermanent,
                    readiness = readiness,
                    freezeFrame = null
                )
                applyDiagnostics(diag)
                _uiState.update { it.copy(statusMessage = clearSummary(diag)) }
                return@launch
            }
            val cleared = try {
                client.clearDtcs().getOrDefault(false)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                false
            }
            if (!cleared) {
                _uiState.update {
                    it.copy(
                        statusMessage = "Clear not confirmed. Codes were not changed.",
                        scanError = "The car did not confirm the clear command."
                    )
                }
                return@launch
            }
            recordClearedHistory()
            _uiState.update { it.copy(statusMessage = "Clear accepted. Reading codes to confirm...") }
            var diag: Diagnostics? = null
            for (attempt in 0 until 2) {
                delay(if (attempt == 0) 600L else 1200L)
                diag = try {
                    client.readDiagnostics()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    null
                }
                if (diag != null) break
            }
            val confirmed = diag
            if (confirmed == null) {
                _uiState.update {
                    it.copy(
                        statusMessage = "Clear accepted, but the follow-up read failed. Scan again to check.",
                        scanError = "Clear was accepted, but the car did not answer the follow-up scan."
                    )
                }
                return@launch
            }
            applyDiagnostics(confirmed)
            _uiState.update { it.copy(statusMessage = clearSummary(confirmed)) }
        }
    }

    /** Normalises a code list: uppercase, valid DTC format, no duplicates. */
    private fun normalizeCodes(codes: List<String>): List<String> =
        codes.map { it.trim().uppercase(Locale.US) }
            .filter { Elm327Client.isValidDtcFormat(it) }
            .distinct()

    private fun clearSummary(diag: Diagnostics): String {
        val stored = diag.stored.size
        val pending = diag.pending.size
        val permanent = diag.permanent.size
        return when {
            stored == 0 && pending == 0 && permanent == 0 -> "Fault codes cleared and confirmed"
            stored == 0 && pending == 0 -> "Stored and pending codes cleared. $permanent permanent code(s) remain."
            else -> "Clear accepted. ${stored + pending + permanent} code(s) are still present."
        }
    }

    private fun recordClearedHistory() {
        val now = System.currentTimeMillis()
        val entries = (_uiState.value.dtcs + _uiState.value.pendingDtcs + _uiState.value.permanentDtcs).distinct().map {
            DtcHistoryEntry(now, it, "Cleared")
        }
        appendHistory(entries)
        lastStoredCodes = emptySet()
        lastPendingCodes = emptySet()
    }

    private fun applyDiagnostics(diag: Diagnostics) {
        val stored = normalizeCodes(diag.stored)
        val pending = normalizeCodes(diag.pending)
        val permanent = normalizeCodes(diag.permanent)
        val now = System.currentTimeMillis()
        val newEntries = mutableListOf<DtcHistoryEntry>()
        stored.filter { it !in lastStoredCodes }.forEach { newEntries += DtcHistoryEntry(now, it, "Stored") }
        pending.filter { it !in lastPendingCodes }.forEach { newEntries += DtcHistoryEntry(now, it, "Pending") }
        lastStoredCodes = stored.toSet()
        lastPendingCodes = pending.toSet()
        appendHistory(newEntries)
        _uiState.update {
            it.copy(
                dtcs = stored,
                pendingDtcs = pending,
                permanentDtcs = permanent,
                readiness = diag.readiness,
                freezeFrame = diag.freezeFrame,
                scanError = null
            )
        }
    }

    private fun loadHistory(): List<DtcHistoryEntry> = runCatching {
        if (!historyFile.exists()) {
            emptyList()
        } else {
            historyFile.readLines().mapNotNull { line ->
                val parts = line.split("|")
                if (parts.size != 3) {
                    null
                } else {
                    val ts = parts[0].toLongOrNull() ?: return@mapNotNull null
                    DtcHistoryEntry(ts, parts[2], parts[1])
                }
            }.sortedBy { it.timestampMs }
        }
    }.getOrDefault(emptyList())

    private fun appendHistory(entries: List<DtcHistoryEntry>) {
        if (entries.isEmpty()) return
        val merged = (_uiState.value.dtcHistory + entries).takeLast(300)
        _uiState.update { it.copy(dtcHistory = merged) }
        runCatching {
            historyFile.writeText(merged.joinToString("\n") { "${it.timestampMs}|${it.kind}|${it.code}" })
        }
    }

    fun clearHistory() {
        _uiState.update { it.copy(dtcHistory = emptyList()) }
        runCatching { if (historyFile.exists()) historyFile.delete() }
    }

    fun toggleRecording() {
        if (_uiState.value.isRecording) {
            viewModelScope.launch { stopRecordingInternal() }
        } else {
            startRecording()
        }
    }

    private fun startRecording() {
        if (_uiState.value.connectionState != ConnectionState.CONNECTED) return
        val app = getApplication<Application>()
        val baseDir = app.getExternalFilesDir(null) ?: app.filesDir
        val dir = File(baseDir, "trips").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val file = File(dir, "trip-$stamp.csv")
        val writer = runCatching { file.bufferedWriter() }.getOrNull()
        if (writer == null) {
            _uiState.update { it.copy(statusMessage = "Could not create trip file") }
            return
        }
        tripStartMs = System.currentTimeMillis()
        lastSampleMs = 0L
        lastTripMs = 0L
        tripDistanceKm = 0.0
        tripLiters = 0.0
        tripMaxSpeed = 0
        tripSampleCount = 0
        runCatching {
            writer.write("timestamp_ms,speed_kmh,rpm,coolant_c,throttle_pct,load_pct,voltage_v,fuel_lph,l100km,gear,trans_c\n")
            writer.flush()
        }
        tripWriter = writer
        _uiState.update {
            it.copy(
                isRecording = true,
                tripFilePath = file.absolutePath,
                tripSamples = 0,
                tripStats = null,
                statusMessage = "Recording trip to ${file.name}"
            )
        }
    }

    /** Trip computer: always runs while connected, independent of CSV recording. */
    private fun updateTripComputer(t: ObdTelemetry, now: Long) {
        if (tripStartMs == 0L) {
            tripStartMs = now
            lastTripMs = 0L
            tripDistanceKm = 0.0
            tripLiters = 0.0
            tripMaxSpeed = 0
            tripSampleCount = 0
        }
        val dtSec = if (lastTripMs > 0L) ((now - lastTripMs) / 1000.0).coerceIn(0.0, 5.0) else 0.0
        lastTripMs = now
        tripDistanceKm += t.speedKmh * dtSec / 3600.0
        tripLiters += t.fuelLph * dtSec / 3600.0
        if (t.speedKmh > tripMaxSpeed) tripMaxSpeed = t.speedKmh
        tripSampleCount++
        val durationSec = ((now - tripStartMs) / 1000L).toInt().coerceAtLeast(0)
        val avgSpeed = if (durationSec > 0) (tripDistanceKm / (durationSec / 3600.0)).toInt() else 0
        val avgL100 = if (tripLiters > 0.0 && tripDistanceKm > 0.05) tripLiters * 100.0 / tripDistanceKm else null
        val stats = TripStats(
            distanceKm = tripDistanceKm,
            liters = tripLiters,
            avgL100Km = avgL100,
            maxSpeedKmh = tripMaxSpeed,
            avgSpeedKmh = avgSpeed,
            durationSec = durationSec,
            samples = tripSampleCount
        )
        _uiState.update { it.copy(tripStats = stats) }
    }

    private fun appendTripSample(t: ObdTelemetry, now: Long) {
        sampleChart(t)
        val writer = tripWriter ?: return
        val voltage = String.format(Locale.US, "%.1f", t.batteryVoltage)
        val fuel = String.format(Locale.US, "%.2f", t.fuelLph)
        val consumption = t.consumptionL100?.let { String.format(Locale.US, "%.1f", it) } ?: ""
        val trans = t.transTempC?.toString() ?: ""
        val line = "$now,${t.speedKmh},${t.rpm},${t.coolantTempC},${t.throttlePercent},${t.engineLoadPercent},$voltage,$fuel,$consumption,${t.gear},$trans\n"
        viewModelScope.launch(Dispatchers.IO) {
            val ok = runCatching {
                synchronized(writer) {
                    writer.write(line)
                    writer.flush()
                }
            }.isSuccess
            if (ok) _uiState.update { it.copy(tripSamples = it.tripSamples + 1) }
        }
    }

    fun resetTrip() {
        tripStartMs = 0L
        lastTripMs = 0L
        tripDistanceKm = 0.0
        tripLiters = 0.0
        tripMaxSpeed = 0
        tripSampleCount = 0
        _uiState.update { it.copy(tripStats = null) }
    }

    fun setFuelPrice(value: Double) {
        val clean = value.coerceIn(0.0, 100.0)
        prefs.edit().putFloat(KEY_FUEL_PRICE, clean.toFloat()).apply()
        _uiState.update { it.copy(fuelPricePerL = clean) }
    }

    fun setCurrency(symbol: String) {
        val clean = symbol.trim().take(3).ifBlank { "$" }
        prefs.edit().putString(KEY_CURRENCY, clean).apply()
        _uiState.update { it.copy(currencySymbol = clean) }
    }

    /** Samples the battery voltage for 5 seconds and gives a simple verdict. */
    fun runBatteryTest() {
        val state = _uiState.value
        if (state.connectionState != ConnectionState.CONNECTED || state.batteryTestRunning) return
        batteryJob?.cancel()
        _uiState.update { it.copy(batteryTestRunning = true, batteryTest = null) }
        batteryJob = viewModelScope.launch {
            val samples = mutableListOf<Double>()
            val started = System.currentTimeMillis()
            while (isActive && System.currentTimeMillis() - started < BATTERY_TEST_MS) {
                val volts = _uiState.value.telemetry.batteryVoltage
                if (volts > 0.0) samples += volts
                delay(250)
            }
            if (!isActive) return@launch
            if (samples.isEmpty()) {
                _uiState.update {
                    it.copy(
                        batteryTestRunning = false,
                        batteryTest = BatteryTestResult(0.0, 0.0, 0.0, 0, "No voltage reading. Check the adapter link.")
                    )
                }
                return@launch
            }
            val avg = samples.average()
            val min = samples.min()
            val max = samples.max()
            val verdict = when {
                avg >= 13.2 -> "Charging system OK"
                avg >= 12.4 -> "Battery OK, engine off"
                avg >= 12.0 -> "Battery low, charge it"
                else -> "Low voltage, check battery and alternator"
            }
            _uiState.update {
                it.copy(
                    batteryTestRunning = false,
                    batteryTest = BatteryTestResult(avg, min, max, samples.size, verdict)
                )
            }
        }
    }

    /** Arms the 0-100 km/h timer. Timing starts when the car moves faster than 3 km/h. */
    fun armAccelTest() {
        if (_uiState.value.connectionState != ConnectionState.CONNECTED) return
        accelJob?.cancel()
        val best = _uiState.value.accelTest?.bestSec
        _uiState.update {
            it.copy(accelTest = AccelTestState(armed = true, bestSec = best, note = "Waiting for the car to move..."))
        }
        accelJob = viewModelScope.launch {
            var startMs = 0L
            val armedAt = System.currentTimeMillis()
            while (isActive) {
                val speed = _uiState.value.telemetry.speedKmh
                val now = System.currentTimeMillis()
                if (startMs == 0L) {
                    when {
                        speed >= 3 -> {
                            startMs = now
                            _uiState.update {
                                it.copy(accelTest = it.accelTest?.copy(armed = false, running = true, note = "Timing 0-100 km/h..."))
                            }
                        }
                        now - armedAt > 120_000L -> {
                            _uiState.update {
                                it.copy(accelTest = it.accelTest?.copy(armed = false, note = "No launch in 2 minutes. Test cancelled."))
                            }
                            return@launch
                        }
                    }
                } else {
                    val elapsed = (now - startMs) / 1000.0
                    if (speed >= 100) {
                        val bestTime = minOf(_uiState.value.accelTest?.bestSec ?: elapsed, elapsed)
                        _uiState.update {
                            it.copy(
                                accelTest = it.accelTest?.copy(
                                    running = false,
                                    elapsedSec = elapsed,
                                    resultSec = elapsed,
                                    bestSec = bestTime,
                                    note = "Done. 0-100 km/h in " + String.format(Locale.US, "%.2f", elapsed) + " s"
                                )
                            )
                        }
                        return@launch
                    }
                    if (elapsed > 40.0) {
                        _uiState.update {
                            it.copy(accelTest = it.accelTest?.copy(running = false, note = "Too slow. Test cancelled."))
                        }
                        return@launch
                    }
                    _uiState.update {
                        it.copy(accelTest = it.accelTest?.copy(elapsedSec = elapsed))
                    }
                }
                delay(50)
            }
        }
    }

    fun cancelAccelTest() {
        accelJob?.cancel()
        accelJob = null
        _uiState.update { it.copy(accelTest = null) }
    }

    private suspend fun stopRecordingInternal() {
        val writer = tripWriter
        tripWriter = null
        if (writer != null) {
            withContext(Dispatchers.IO) {
                runCatching {
                    synchronized(writer) {
                        writer.flush()
                        writer.close()
                    }
                }
            }
        }
        if (_uiState.value.isRecording) _uiState.update { it.copy(isRecording = false) }
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME, mode.name).apply()
        _uiState.update { it.copy(themeMode = mode) }
    }

    fun setBackgroundScrim(value: Float) {
        val clean = value.coerceIn(0f, 0.9f)
        prefs.edit().putFloat(KEY_BACKGROUND_SCRIM, clean).apply()
        _uiState.update { it.copy(backgroundScrim = clean) }
    }

    /** Hides or shows one permanent code as acknowledged. */
    fun toggleAcknowledge(code: String) {
        val clean = code.uppercase(Locale.US)
        val current = _uiState.value.acknowledgedCodes
        val next = if (clean in current) current - clean else current + clean
        prefs.edit().putStringSet(KEY_ACK_CODES, next).apply()
        _uiState.update { it.copy(acknowledgedCodes = next) }
    }

    fun toggleShowAcknowledged() {
        _uiState.update { it.copy(showAcknowledged = !it.showAcknowledged) }
    }

    /** Records that a service item was done now, at the current odometer. */
    fun markMaintenanceDone(id: String) {
        val state = _uiState.value
        val old = state.maintenance[id]
        val next = state.maintenance + (id to MaintenanceRecord(
            lastKm = state.odometerKm,
            lastMs = System.currentTimeMillis(),
            marked = true,
            customIntervalKm = old?.customIntervalKm,
            customIntervalDays = old?.customIntervalDays
        ))
        prefs.edit().putStringSet(KEY_MAINTENANCE, encodeMaintenance(next)).apply()
        _uiState.update { it.copy(maintenance = next) }
    }

    /** Sets a custom replacement range for one item. Null uses the item default. */
    fun setMaintenanceInterval(id: String, intervalKm: Int?, intervalDays: Int?) {
        val state = _uiState.value
        val old = state.maintenance[id] ?: return
        val next = state.maintenance + (id to old.copy(
            customIntervalKm = intervalKm?.takeIf { it > 0 },
            customIntervalDays = intervalDays?.takeIf { it > 0 }
        ))
        prefs.edit().putStringSet(KEY_MAINTENANCE, encodeMaintenance(next)).apply()
        _uiState.update { it.copy(maintenance = next) }
    }

    /** Sets the odometer to a value the user enters. */
    fun setOdometer(km: Double) {
        val clean = km.coerceAtLeast(0.0)
        val state = _uiState.value
        val maintenance = Maintenance.rebaseUnmarked(state.maintenance, clean)
        odometerKm = clean
        lastOdoSaveMs = System.currentTimeMillis()
        prefs.edit().putFloat(KEY_ODOMETER, clean.toFloat()).apply()
        if (maintenance != state.maintenance) {
            prefs.edit().putStringSet(KEY_MAINTENANCE, encodeMaintenance(maintenance)).apply()
        }
        _uiState.update { it.copy(odometerKm = clean, maintenance = maintenance) }
    }

    /** Auto: the app adds distance while connected. Manual: the user enters the value. */
    fun setOdometerManual(manual: Boolean) {
        prefs.edit().putBoolean(KEY_ODOMETER_MANUAL, manual).apply()
        _uiState.update { it.copy(odometerManual = manual) }
    }

    private fun encodeMaintenance(records: Map<String, MaintenanceRecord>): Set<String> =
        records.map {
            "${it.key}|${it.value.lastKm}|${it.value.lastMs}|${if (it.value.marked) 1 else 0}" +
                "|${it.value.customIntervalKm ?: ""}|${it.value.customIntervalDays ?: ""}"
        }.toSet()

    fun setDashboardBackground(background: DashboardBackground) {
        if (background == DashboardBackground.PHOTO && !backgroundPhotoFile.exists()) return
        prefs.edit().putString(KEY_BACKGROUND, background.name).apply()
        _uiState.update { it.copy(background = background) }
    }

    /** Copies the picked picture into app data and shows it behind the dashboard. */
    fun importBackgroundPhoto(uri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val bitmap = decodeScaledBitmap(app.contentResolver.openInputStream(uri), BACKGROUND_PHOTO_MAX_PX)
                        ?: return@runCatching false
                    backgroundPhotoFile.outputStream().use { out ->
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 86, out)
                    }
                    bitmap.recycle()
                    true
                }.getOrDefault(false)
            }
            if (saved) {
                prefs.edit().putString(KEY_BACKGROUND, DashboardBackground.PHOTO.name).apply()
                _uiState.update {
                    it.copy(
                        background = DashboardBackground.PHOTO,
                        backgroundPhotoPath = backgroundPhotoFile.absolutePath
                    )
                }
            } else {
                _uiState.update { it.copy(statusMessage = "Could not open that photo") }
            }
        }
    }

    fun removeBackgroundPhoto() {
        backgroundPhotoFile.delete()
        val wasPhoto = _uiState.value.background == DashboardBackground.PHOTO
        if (wasPhoto) prefs.edit().putString(KEY_BACKGROUND, DashboardBackground.DEFAULT.name).apply()
        _uiState.update {
            it.copy(
                background = if (wasPhoto) DashboardBackground.DEFAULT else it.background,
                backgroundPhotoPath = null
            )
        }
    }

    private fun decodeScaledBitmap(input: InputStream?, maxSize: Int): Bitmap? {
        if (input == null) return null
        val bytes = input.use { it.readBytes() }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / sample > maxSize || bounds.outHeight / sample > maxSize) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    fun toggleAlerts() {
        val next = !_uiState.value.alertsEnabled
        prefs.edit().putBoolean(KEY_ALERTS, next).apply()
        _uiState.update { it.copy(alertsEnabled = next) }
    }

    fun toggleUnits() {
        val next = if (_uiState.value.units == UnitSystem.METRIC) UnitSystem.IMPERIAL else UnitSystem.METRIC
        prefs.edit().putString(KEY_UNITS, next.name).apply()
        _uiState.update { it.copy(units = next) }
    }

    fun selectChartMetric(metric: ChartMetric) {
        if (_uiState.value.chartMetric == metric) return
        chartSamples.clear()
        _uiState.update { it.copy(chartMetric = metric, chartPoints = emptyList()) }
    }

    fun prepareShareCsv() {
        val path = _uiState.value.tripFilePath ?: return
        if (File(path).exists()) {
            _uiState.update { it.copy(shareRequest = path) }
        } else {
            _uiState.update { it.copy(statusMessage = "Trip file not found") }
        }
    }

    fun prepareShareReport() {
        viewModelScope.launch {
            val path = runCatching { withContext(Dispatchers.IO) { writeReportFile() } }.getOrNull()
            if (path != null) {
                _uiState.update { it.copy(shareRequest = path, statusMessage = "Report ready to share") }
            } else {
                _uiState.update { it.copy(statusMessage = "Could not create report") }
            }
        }
    }

    fun consumeShareRequest() {
        _uiState.update { it.copy(shareRequest = null) }
    }

    private fun writeReportFile(): String {
        val s = _uiState.value
        val app = getApplication<Application>()
        val dir = File(app.filesDir, "exports").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val file = File(dir, "obd-pulse-report-$stamp.txt")
        val imperial = s.units == UnitSystem.IMPERIAL
        fun speed(kmh: Int): String = if (imperial) "${Math.round(kmh * 0.621371).toInt()} mph" else "$kmh km/h"
        fun temp(c: Int): String = if (imperial) "${Math.round(c * 9.0 / 5.0 + 32.0).toInt()} °F" else "$c °C"
        fun consumption(l100: Double?): String {
            if (l100 == null || l100 <= 0.0) return "n/a"
            return if (imperial) String.format(Locale.US, "%.1f mpg", 235.215 / l100) else String.format(Locale.US, "%.1f L/100 km", l100)
        }
        fun distance(km: Double): String = if (imperial) String.format(Locale.US, "%.1f mi", km * 0.621371) else String.format(Locale.US, "%.1f km", km)

        val sb = StringBuilder()
        sb.appendLine("OBD PULSE DIAGNOSTIC REPORT")
        sb.appendLine("Generated: " + SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date()))
        sb.appendLine()
        sb.appendLine("ADAPTER")
        val info = s.adapterInfo
        sb.appendLine(if (info == null) "  Not connected" else "  ${info.name} (${info.protocol}${if (info.isBle) ", BLE" else ", Classic"})")
        sb.appendLine()
        sb.appendLine("VEHICLE")
        val vi = s.vehicleInfo
        sb.appendLine("  VIN: " + (vi?.vin?.takeIf { it.isNotBlank() } ?: "not available"))
        if (!vi?.calibrationId.isNullOrBlank()) sb.appendLine("  Calibration ID: ${vi?.calibrationId}")
        if (!vi?.cvn.isNullOrBlank()) sb.appendLine("  CVN: ${vi?.cvn}")
        if (!vi?.ecuName.isNullOrBlank()) sb.appendLine("  ECU name: ${vi?.ecuName}")
        sb.appendLine()
        sb.appendLine("STORED FAULT CODES (${s.dtcs.size})")
        if (s.dtcs.isEmpty()) sb.appendLine("  None")
        s.dtcs.forEach { code ->
            val d = DtcDatabase.lookup(code)
            sb.appendLine("  $code - ${d.title}")
            if (d.causes.isNotBlank()) sb.appendLine("     Likely causes: ${d.causes}")
            if (d.symptoms.isNotBlank()) sb.appendLine("     Symptoms: ${d.symptoms}")
            if (d.action.isNotBlank()) sb.appendLine("     Check: ${d.action}")
        }
        sb.appendLine()
        sb.appendLine("PENDING FAULT CODES (${s.pendingDtcs.size})")
        if (s.pendingDtcs.isEmpty()) sb.appendLine("  None")
        s.pendingDtcs.forEach { code ->
            val d = DtcDatabase.lookup(code)
            sb.appendLine("  $code - ${d.title}")
        }
        sb.appendLine()
        sb.appendLine("PERMANENT FAULT CODES (${s.permanentDtcs.size})")
        if (s.permanentDtcs.isEmpty()) sb.appendLine("  None")
        s.permanentDtcs.forEach { code ->
            val d = DtcDatabase.lookup(code)
            sb.appendLine("  $code - ${d.title}")
        }
        sb.appendLine()
        val ff = s.freezeFrame
        sb.appendLine("FREEZE FRAME")
        if (ff == null) {
            sb.appendLine("  Not available")
        } else {
            sb.appendLine("  Speed: ${speed(ff.speedKmh)}, RPM: ${ff.rpm}, Coolant: ${temp(ff.coolantTempC)}, " +
                "Throttle: ${ff.throttlePercent}%, Load: ${ff.engineLoadPercent}%")
        }
        sb.appendLine()
        val readiness = s.readiness
        sb.appendLine("EMISSIONS READINESS")
        if (readiness == null) {
            sb.appendLine("  Not available")
        } else {
            sb.appendLine("  Check-engine light: ${if (readiness.milOn) "ON" else "OFF"}, codes reported: ${readiness.dtcCount}")
            readiness.monitors.forEach { m ->
                sb.appendLine("  ${m.name}: ${if (m.ready) "ready" else "not ready"}")
            }
        }
        sb.appendLine()
        if (s.lastUpdatedMs > 0L) {
            val t = s.telemetry
            sb.appendLine("LAST LIVE READING")
            sb.appendLine("  Speed: ${speed(t.speedKmh)}, RPM: ${t.rpm}, Coolant: ${temp(t.coolantTempC)}, " +
                "Voltage: ${String.format(Locale.US, "%.1f", t.batteryVoltage)} V, Throttle: ${t.throttlePercent}%, Load: ${t.engineLoadPercent}%")
            sb.appendLine("  Fuel flow: ${String.format(Locale.US, "%.1f", t.fuelLph)} L/h, Fuel use: ${consumption(t.consumptionL100)}")
            sb.appendLine("  Gear: ${if (t.gear <= 0) "N" else t.gear}, Transmission: ${t.transTempC?.let { temp(it) } ?: "not available"}")
            sb.appendLine()
        }
        val stats = s.tripStats
        if (stats != null) {
            sb.appendLine("TRIP SUMMARY")
            sb.appendLine("  Distance: ${distance(stats.distanceKm)}, Max speed: ${speed(stats.maxSpeedKmh)}, " +
                "Avg speed: ${speed(stats.avgSpeedKmh)}")
            val fuelUsed = if (imperial) String.format(Locale.US, "%.2f gal", stats.liters * 0.264172) else String.format(Locale.US, "%.2f L", stats.liters)
            sb.appendLine("  Fuel used: $fuelUsed, Avg fuel use: ${consumption(stats.avgL100Km)}, " +
                "Duration: ${stats.durationSec / 60}m ${stats.durationSec % 60}s")
            val price = s.fuelPricePerL
            val cost = if (imperial) stats.liters * 0.264172 * price else stats.liters * price
            sb.appendLine("  Fuel price: ${s.currencySymbol}${String.format(Locale.US, "%.2f", price)}/L, Estimated cost: ${s.currencySymbol}${String.format(Locale.US, "%.2f", cost)}")
            sb.appendLine()
        }
        file.writeText(sb.toString())
        return file.absolutePath
    }

    fun toggleMockMode() {
        if (BuildConfig.MOCK_ONLY) return
        val enabling = !_uiState.value.mockMode
        val state = _uiState.value
        if (state.connectionState == ConnectionState.CONNECTED ||
            state.connectionState == ConnectionState.RECONNECTING ||
            state.connectionState == ConnectionState.CONNECTING
        ) {
            disconnect()
        }
        _uiState.update {
            it.copy(mockMode = enabling, bleDevices = emptyList(), statusMessage = if (enabling) "Mock mode ON" else "Mock mode OFF")
        }
        loadPairedDevices()
    }

    fun disconnect() {
        val poll = pollJob
        pollJob = null
        val connecting = connectJob
        connectJob = null
        batteryJob?.cancel()
        batteryJob = null
        accelJob?.cancel()
        accelJob = null
        stopBleScan()
        viewModelScope.launch {
            stopRecordingInternal()
            poll?.cancel()
            connecting?.cancel()
            withTimeoutOrNull(2000) { poll?.join() }
            withTimeoutOrNull(3000) { connecting?.join() }
            if (!_uiState.value.mockMode) runCatching { client.disconnect() }
            _uiState.update {
                it.copy(
                    connectionState = ConnectionState.DISCONNECTED,
                    statusMessage = "Disconnected",
                    telemetry = ObdTelemetry(),
                    currentAlert = null,
                    chartPoints = emptyList(),
                    dtcs = emptyList(),
                    pendingDtcs = emptyList(),
                    permanentDtcs = emptyList(),
                    readiness = null,
                    freezeFrame = null,
                    scanError = null,
                    batteryTest = null,
                    batteryTestRunning = false,
                    accelTest = null
                )
            }
            lastAlertKey = null
            chartSamples.clear()
        }
    }

    override fun onCleared() {
        super.onCleared()
        pollJob?.cancel()
        connectJob?.cancel()
        batteryJob?.cancel()
        accelJob?.cancel()
        stopBleScan()
        val writer = tripWriter
        tripWriter = null
        runCatching { writer?.close() }
        runCatching { toneGenerator?.release() }
        toneGenerator = null
        runBlocking {
            withTimeoutOrNull(1500) {
                runCatching { client.disconnect() }
            }
        }
    }

    private fun mockTelemetryTick(previousGear: Int): ObdTelemetry {
        if (mockStartMs == 0L) mockStartMs = System.currentTimeMillis()
        val t = (System.currentTimeMillis() - mockStartMs) / 1000.0
        // Repeating drive: launch to 100 km/h, cruise, slow to a stop, idle.
        // The 0-100 km/h launch lets the acceleration test finish in mock mode.
        val cycle = (t % 100.0) / 100.0
        val rawSpeed = when {
            cycle < 0.10 -> (cycle / 0.10) * 100.0
            cycle < 0.16 -> 100.0 + ((cycle - 0.10) / 0.06) * 12.0
            cycle < 0.60 -> 112.0 + 9.0 * sin((cycle - 0.16) / 0.44 * Math.PI * 2.0)
            cycle < 0.80 -> 112.0 * (1.0 - (cycle - 0.60) / 0.20)
            else -> 0.0
        }
        val speed = rawSpeed.coerceAtLeast(0.0).toInt()
        val targetGear = when {
            speed < 5 -> 0
            speed < 22 -> 1
            speed < 40 -> 2
            speed < 60 -> 3
            speed < 82 -> 4
            speed < 104 -> 5
            else -> 6
        }
        val idle = 700 + 35 * sin(t * 2.1)
        val rpm = if (targetGear == 0) {
            idle.toInt()
        } else {
            (speed * GearEstimator.rpmPerKmh(targetGear) + 120 * sin(t * 1.3)).toInt().coerceIn(900, 6800)
        }
        val gear = GearEstimator.estimate(rpm, speed, previousGear)
        val coolant = (82 + 10 * (0.5 + 0.5 * sin(t * 0.05))).toInt()
        val trans = (74 + 16 * (0.5 + 0.5 * sin(t * 0.035 + 0.8))).toInt()
        val throttle = if (speed == 0) 14 else (24 + 26 * (0.5 + 0.5 * sin(t * 1.1))).toInt().coerceIn(0, 100)
        val load = if (speed == 0) 18 else (30 + 34 * (0.5 + 0.5 * sin(t * 1.1 + 0.3))).toInt().coerceIn(0, 100)
        val voltage = 13.9 - 0.5 * (0.5 + 0.5 * sin(t * 0.3))
        val maf = 8.5 + load * 0.30
        val fuelLph = maf * 3600.0 / (14.7 * 745.0)
        val consumption = if (speed >= 5) fuelLph * 100.0 / speed else null
        return ObdTelemetry(
            rpm = rpm,
            speedKmh = speed,
            coolantTempC = coolant,
            throttlePercent = throttle,
            batteryVoltage = Math.round(voltage * 10.0) / 10.0,
            engineLoadPercent = load,
            fuelLph = fuelLph,
            consumptionL100 = consumption,
            gear = gear,
            transTempC = trans
        )
    }

    private fun mockDiagnostics(): Diagnostics = Diagnostics(
        stored = listOf("P0301", "P0133"),
        pending = listOf("P0420"),
        permanent = listOf("P0301"),
        readiness = Readiness(
            milOn = true,
            dtcCount = 2,
            monitors = listOf(
                MonitorStatus("Misfire", ready = true),
                MonitorStatus("Fuel system", ready = true),
                MonitorStatus("Components", ready = true),
                MonitorStatus("Catalyst", ready = false),
                MonitorStatus("Evaporative system", ready = false),
                MonitorStatus("Oxygen sensor", ready = true)
            )
        ),
        freezeFrame = FreezeFrame(rpm = 2150, speedKmh = 62, coolantTempC = 88, throttlePercent = 28, engineLoadPercent = 41)
    )

    private companion object {
        const val MAX_RECONNECT_ATTEMPTS = 3
        const val BACKGROUND_PHOTO_MAX_PX = 1600
        const val TRANS_POLL_MS = 3_000L
        const val BATTERY_TEST_MS = 5_000L
        const val KEY_FUEL_PRICE = "fuel_price_per_liter"
        const val KEY_CURRENCY = "currency_symbol"
        val MOCK_DEVICE = PairedDevice("Mock OBD adapter (demo)", "MOCK", isBle = false)
        const val MOCK_ODOMETER_KM = 84213.5
        const val KEY_ODOMETER = "odometer_km"
        const val KEY_ODOMETER_MANUAL = "odometer_manual"
        const val KEY_THEME = "theme_mode"
        const val KEY_UNITS = "units"
        const val KEY_ALERTS = "alerts_enabled"
        const val KEY_ADAPTER_ADDRESS = "last_adapter_address"
        const val KEY_ADAPTER_BLE = "last_adapter_ble"
        const val KEY_BACKGROUND = "dashboard_background"
        const val KEY_BACKGROUND_SCRIM = "dashboard_background_scrim"
        const val KEY_ACK_CODES = "acknowledged_codes"
        const val KEY_MAINTENANCE = "maintenance_records"
        const val KEY_DETAILS = "dashboard_details"
    }
}
