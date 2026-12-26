package com.example.obdpulse.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.obdpulse.obd.ConnectionState
import com.example.obdpulse.obd.DtcDatabase
import com.example.obdpulse.obd.MaintenanceRecord
import com.example.obdpulse.obd.MonitorStatus
import com.example.obdpulse.obd.ObdTelemetry
import com.example.obdpulse.obd.ObdUiState
import com.example.obdpulse.obd.Readiness
import com.example.obdpulse.obd.TripStats
import com.example.obdpulse.obd.UnitSystem
import androidx.compose.runtime.Composable
import java.io.File
import java.io.FileOutputStream
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h1500dp-xhdpi")
class ScreenshotRenderTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File = File("../screenshots").apply { mkdirs() }

    private fun sampleState(): ObdUiState {
        val now = System.currentTimeMillis()
        val day = 86_400_000L
        return ObdUiState(
        connectionState = ConnectionState.CONNECTED,
        statusMessage = "Connected · OBD adapter v1.5",
        telemetry = ObdTelemetry(
            rpm = 1840,
            speedKmh = 54,
            coolantTempC = 89,
            throttlePercent = 21,
            batteryVoltage = 13.9,
            engineLoadPercent = 32,
            fuelLph = 6.4,
            consumptionL100 = 7.8,
            gear = 4,
            transTempC = 82
        ),
        odometerKm = 84213.5,
        dtcs = listOf("P0301", "P0420"),
        pendingDtcs = listOf("P0455"),
        permanentDtcs = listOf("P0301", "P0430"),
        acknowledgedCodes = setOf("P0430"),
        readiness = Readiness(
            milOn = true,
            dtcCount = 2,
            monitors = listOf(
                MonitorStatus("Misfire", true),
                MonitorStatus("Fuel system", true),
                MonitorStatus("Catalyst", false),
                MonitorStatus("O2 sensor", true)
            )
        ),
        units = UnitSystem.METRIC,
        chartPoints = listOf(900f, 1200f, 1500f, 1400f, 1800f, 2100f, 1900f, 1700f, 2000f, 2300f, 2000f, 1840f),
        tripStats = TripStats(
            distanceKm = 12.4,
            liters = 0.97,
            avgL100Km = 7.8,
            maxSpeedKmh = 96,
            avgSpeedKmh = 53,
            durationSec = 840,
            samples = 140
        ),
        maintenance = mapOf(
            "oil" to MaintenanceRecord(lastKm = 80_000.0, lastMs = now - 100 * day, marked = true),
            "tires" to MaintenanceRecord(lastKm = 84_213.5, lastMs = now - 20 * day, marked = false),
            "air_filter" to MaintenanceRecord(lastKm = 70_000.0, lastMs = now - 500 * day, marked = true),
            "brakes" to MaintenanceRecord(lastKm = 70_000.0, lastMs = now - 400 * day, marked = true),
            "coolant" to MaintenanceRecord(lastKm = 84_213.5, lastMs = now - 5 * day, marked = true)
        )
        )
    }

    private fun save(name: String) {
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        FileOutputStream(File(outDir, name)).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
    }

    @Composable
    private fun TestDashboard(state: ObdUiState, darkTheme: Boolean = true) {
        MaterialTheme(
            colorScheme = darkColorScheme(
                primary = Color(0xFF7DD3FC),
                background = Color(0xFF0A131A),
                surface = Color(0xFF15232D)
            )
        ) {
            DashboardScreen(
                state = state,
                darkTheme = darkTheme,
                onRefreshDevices = {},
                onScanBle = {},
                onConnectDevice = {},
                onDisconnect = {},
                onScanDtcs = {},
                onClearDtcs = {},
                onToggleRecording = {},
                onSetTheme = {},
                onSetBackground = {},
                onSetBackgroundScrim = {},
                onImportBackgroundPhoto = {},
                onRemoveBackgroundPhoto = {},
                onToggleAcknowledge = {},
                onToggleShowAcknowledged = {},
                onMarkMaintenanceDone = {},
                onSetMaintenanceInterval = { _, _, _ -> },
                onSetOdometer = {},
                onSetOdometerManual = {},
                onToggleMock = {},
                onToggleAlerts = {},
                onToggleUnits = {},
                onSelectMetric = {},
                onShareCsv = {},
                onShareReport = {},
                onShareConsumed = {},
                onClearHistory = {},
                onToggleDetailMetric = {},
                onSetFuelPrice = {},
                onSetCurrency = {},
                onResetTrip = {},
                onRunBatteryTest = {},
                onArmAccelTest = {},
                onCancelAccelTest = {},
                onLock = {}
            )
        }
    }

    @Test
    fun renderScreens() {
        DtcDatabase.initialize(RuntimeEnvironment.getApplication())
        val state = sampleState()
        rule.setContent { TestDashboard(state) }
        save("overview.png")
        rule.onNodeWithContentDescription("Diagnostics").performClick()
        save("diagnostics.png")
        rule.onNodeWithContentDescription("Service").performClick()
        save("service.png")
        rule.onNodeWithContentDescription("Tools").performClick()
        save("tools.png")
        rule.onNodeWithContentDescription("Trips").performClick()
        save("trips.png")
        rule.onNodeWithContentDescription("Settings").performClick()
        save("settings.png")
    }

    @Test
    fun renderHud() {
        DtcDatabase.initialize(RuntimeEnvironment.getApplication())
        rule.setContent { TestDashboard(sampleState()) }
        rule.onNodeWithContentDescription("Open HUD").performClick()
        save("hud.png")
        rule.onNodeWithText("TAP TO EXIT").performClick()
        save("overview_after_hud.png")
    }

    @Test
    fun renderKeyScreen() {
        rule.setContent { KeySwitchScreen(onUnlock = {}) }
        save("key_switch.png")
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-xhdpi")
    fun renderLandscape() {
        DtcDatabase.initialize(RuntimeEnvironment.getApplication())
        rule.setContent { TestDashboard(sampleState(), darkTheme = false) }
        save("overview_landscape.png")
        rule.onNodeWithContentDescription("Diagnostics").performClick()
        save("diagnostics_landscape.png")
        rule.onNodeWithContentDescription("Service").performClick()
        save("service_landscape.png")
        rule.onNodeWithContentDescription("Tools").performClick()
        save("tools_landscape.png")
        rule.onNodeWithContentDescription("Trips").performClick()
        save("trips_landscape.png")
        rule.onNodeWithContentDescription("Settings").performClick()
        save("settings_landscape.png")
        rule.onNodeWithContentDescription("Overview").performClick()
        save("overview_landscape_back.png")
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-xhdpi")
    fun renderKeyScreenLandscape() {
        rule.setContent { KeySwitchScreen(onUnlock = {}) }
        save("key_switch_landscape.png")
    }

    @Test
    fun keyClickPlaysStartAnimationThenUnlocks() {
        var unlocked = false
        rule.mainClock.autoAdvance = false
        rule.setContent { KeySwitchScreen(onUnlock = { unlocked = true }) }
        rule.mainClock.advanceTimeBy(100)
        rule.onNodeWithContentDescription("Start button").performClick()
        rule.mainClock.advanceTimeBy(350)
        save("key_switch_clicked.png")
        org.junit.Assert.assertFalse("unlock waits for the starter animation", unlocked)
        rule.mainClock.advanceTimeBy(1200)
        save("key_switch_unlocked.png")
        org.junit.Assert.assertTrue("unlock runs after the animation", unlocked)
    }
}
