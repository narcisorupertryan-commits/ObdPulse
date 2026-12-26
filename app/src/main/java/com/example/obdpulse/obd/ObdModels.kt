package com.example.obdpulse.obd

enum class ConnectionState {
    DISCONNECTED, CONNECTING, CONNECTED, RECONNECTING, ERROR
}

enum class ThemeMode {
    AUTO, LIGHT, DARK
}

/** Gradient or imported photo shown behind the dashboard. */
enum class DashboardBackground(val label: String) {
    DEFAULT("Default"),
    OCEAN("Ocean"),
    SUNSET("Sunset"),
    FOREST("Forest"),
    PHOTO("My photo")
}

enum class UnitSystem {
    METRIC, IMPERIAL
}

enum class ChartMetric {
    RPM, SPEED, COOLANT, VOLTAGE
}

enum class DetailMetric(val label: String) {
    SPEED("Speed"),
    RPM("RPM"),
    GEAR("Gear"),
    COOLANT("Coolant"),
    TRANS_TEMP("Trans temp"),
    VOLTAGE("Battery"),
    THROTTLE("Throttle"),
    ENGINE_LOAD("Engine load"),
    FUEL_FLOW("Fuel flow"),
    FUEL_USE("Fuel use")
}

/** Generic engine limits used by the gauges and alerts. */
object EngineLimits {
    const val GAUGE_MAX_RPM = 7000
    const val WARN_RPM = 6500
}

data class ObdTelemetry(
    val rpm: Int = 0,
    val speedKmh: Int = 0,
    val coolantTempC: Int = 0,
    val throttlePercent: Int = 0,
    val batteryVoltage: Double = 0.0,
    val engineLoadPercent: Int = 0,
    val fuelLph: Double = 0.0,
    val consumptionL100: Double? = null,
    // 0 = neutral or not known. Estimated from speed and RPM on generic OBD.
    val gear: Int = 0,
    // Transmission fluid temperature. Null when the car has no PID for it.
    val transTempC: Int? = null
)

data class PairedDevice(
    val name: String,
    val address: String,
    val isBle: Boolean = false
)

data class AdapterInfo(
    val name: String,
    val protocol: String,
    val isBle: Boolean
)

data class VehicleInfo(
    val vin: String = "",
    val calibrationId: String = "",
    val cvn: String = "",
    val ecuName: String = ""
)

data class MonitorStatus(
    val name: String,
    val ready: Boolean
)

data class Readiness(
    val milOn: Boolean,
    val dtcCount: Int,
    val monitors: List<MonitorStatus> = emptyList()
)

data class FreezeFrame(
    val rpm: Int = 0,
    val speedKmh: Int = 0,
    val coolantTempC: Int = 0,
    val throttlePercent: Int = 0,
    val engineLoadPercent: Int = 0
)

data class Diagnostics(
    val stored: List<String> = emptyList(),
    val pending: List<String> = emptyList(),
    val permanent: List<String> = emptyList(),
    val readiness: Readiness? = null,
    val freezeFrame: FreezeFrame? = null
)

data class BatteryTestResult(
    val avgV: Double,
    val minV: Double,
    val maxV: Double,
    val samples: Int,
    val verdict: String
)

data class AccelTestState(
    val armed: Boolean = false,
    val running: Boolean = false,
    val elapsedSec: Double = 0.0,
    val resultSec: Double? = null,
    val bestSec: Double? = null,
    val note: String = ""
)

data class TripStats(
    val distanceKm: Double = 0.0,
    val liters: Double = 0.0,
    val avgL100Km: Double? = null,
    val maxSpeedKmh: Int = 0,
    val avgSpeedKmh: Int = 0,
    val durationSec: Int = 0,
    val samples: Int = 0
)

data class DtcHistoryEntry(
    val timestampMs: Long,
    val code: String,
    val kind: String
)

data class ObdUiState(
    val connectionState: ConnectionState = ConnectionState.DISCONNECTED,
    val statusMessage: String = "Select a paired ELM327 adapter",
    val selectedDevice: PairedDevice? = null,
    val pairedDevices: List<PairedDevice> = emptyList(),
    val bleDevices: List<PairedDevice> = emptyList(),
    val isScanningBle: Boolean = false,
    val telemetry: ObdTelemetry = ObdTelemetry(),
    val odometerKm: Double = 0.0,
    val odometerManual: Boolean = false,
    val fuelPricePerL: Double = 1.70,
    val currencySymbol: String = "$",
    val lastUpdatedMs: Long = 0L,
    val dtcs: List<String> = emptyList(),
    val pendingDtcs: List<String> = emptyList(),
    val permanentDtcs: List<String> = emptyList(),
    val readiness: Readiness? = null,
    val freezeFrame: FreezeFrame? = null,
    val scanError: String? = null,
    val adapterInfo: AdapterInfo? = null,
    val vehicleInfo: VehicleInfo? = null,
    val isRecording: Boolean = false,
    val tripFilePath: String? = null,
    val tripSamples: Int = 0,
    val tripStats: TripStats? = null,
    val batteryTestRunning: Boolean = false,
    val batteryTest: BatteryTestResult? = null,
    val accelTest: AccelTestState? = null,
    val themeMode: ThemeMode = ThemeMode.AUTO,
    val background: DashboardBackground = DashboardBackground.DEFAULT,
    val backgroundPhotoPath: String? = null,
    val units: UnitSystem = UnitSystem.METRIC,
    val alertsEnabled: Boolean = true,
    val currentAlert: String? = null,
    val mockMode: Boolean = false,
    val chartMetric: ChartMetric = ChartMetric.RPM,
    val chartPoints: List<Float> = emptyList(),
    val dtcHistory: List<DtcHistoryEntry> = emptyList(),
    val shareRequest: String? = null,
    val unlocked: Boolean = false,
    val backgroundScrim: Float = 0.55f,
    val acknowledgedCodes: Set<String> = emptySet(),
    val showAcknowledged: Boolean = false,
    val maintenance: Map<String, MaintenanceRecord> = emptyMap(),
    val dashboardDetails: List<DetailMetric> = listOf(
        DetailMetric.SPEED,
        DetailMetric.RPM,
        DetailMetric.GEAR,
        DetailMetric.COOLANT,
        DetailMetric.TRANS_TEMP,
        DetailMetric.VOLTAGE,
        DetailMetric.THROTTLE,
        DetailMetric.ENGINE_LOAD
    )
)
