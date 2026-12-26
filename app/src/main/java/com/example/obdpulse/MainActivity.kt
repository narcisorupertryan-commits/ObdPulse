package com.example.obdpulse

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider
import com.example.obdpulse.obd.ConnectionState
import com.example.obdpulse.obd.ThemeMode
import com.example.obdpulse.ui.DashboardScreen
import com.example.obdpulse.ui.KeySwitchScreen
import com.example.obdpulse.ui.ObdViewModel

class MainActivity : ComponentActivity() {
    private lateinit var viewModel: ObdViewModel

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        viewModel.onPermissionResult(result.values.all { it })
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        viewModel = ViewModelProvider(this)[ObdViewModel::class.java]

        setContent {
            val state by viewModel.uiState.collectAsState()
            val darkTheme = when (state.themeMode) {
                ThemeMode.AUTO -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            LaunchedEffect(state.unlocked) {
                applyFullScreen(state.unlocked)
                if (state.unlocked && !BuildConfig.MOCK_ONLY) requestBluetoothPermissions()
            }

            val keepScreenOn = state.connectionState == ConnectionState.CONNECTED ||
                state.connectionState == ConnectionState.RECONNECTING
            LaunchedEffect(keepScreenOn) {
                if (keepScreenOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_RESUME -> {
                            viewModel.setAppForeground(true)
                            applyFullScreen(viewModel.uiState.value.unlocked)
                        }
                        Lifecycle.Event.ON_PAUSE -> viewModel.setAppForeground(false)
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            val scheme = if (darkTheme) {
                darkColorScheme(
                    primary = Color(0xFF7DD3FC),
                    background = Color(0xFF0A131A),
                    surface = Color(0xFF15232D)
                )
            } else {
                lightColorScheme(
                    primary = Color(0xFF0369A1),
                    background = Color(0xFFEEF3F7),
                    surface = Color.White
                )
            }

            MaterialTheme(colorScheme = scheme) {
                if (!state.unlocked) {
                    KeySwitchScreen(onUnlock = { viewModel.unlockApp() })
                } else {
                    DashboardScreen(
                        state = state,
                        darkTheme = darkTheme,
                        onRefreshDevices = { viewModel.loadPairedDevices() },
                        onScanBle = { viewModel.startBleScan() },
                        onConnectDevice = { viewModel.connect(it) },
                        onDisconnect = { viewModel.disconnect() },
                        onScanDtcs = { viewModel.scanDtcs() },
                        onClearDtcs = { viewModel.clearDtcs() },
                        onToggleRecording = { viewModel.toggleRecording() },
                        onSetTheme = { viewModel.setThemeMode(it) },
                        onSetBackground = { viewModel.setDashboardBackground(it) },
                        onSetBackgroundScrim = { viewModel.setBackgroundScrim(it) },
                        onImportBackgroundPhoto = { viewModel.importBackgroundPhoto(it) },
                        onRemoveBackgroundPhoto = { viewModel.removeBackgroundPhoto() },
                        onToggleAcknowledge = { viewModel.toggleAcknowledge(it) },
                        onToggleShowAcknowledged = { viewModel.toggleShowAcknowledged() },
                        onMarkMaintenanceDone = { viewModel.markMaintenanceDone(it) },
                        onSetMaintenanceInterval = { id, km, days -> viewModel.setMaintenanceInterval(id, km, days) },
                        onSetOdometer = { viewModel.setOdometer(it) },
                        onSetOdometerManual = { viewModel.setOdometerManual(it) },
                        onToggleMock = { viewModel.toggleMockMode() },
                        onToggleAlerts = { viewModel.toggleAlerts() },
                        onToggleUnits = { viewModel.toggleUnits() },
                        onSelectMetric = { viewModel.selectChartMetric(it) },
                        onShareCsv = { viewModel.prepareShareCsv() },
                        onShareReport = { viewModel.prepareShareReport() },
                        onShareConsumed = { viewModel.consumeShareRequest() },
                        onClearHistory = { viewModel.clearHistory() },
                        onToggleDetailMetric = { viewModel.toggleDetailMetric(it) },
                        onSetFuelPrice = { viewModel.setFuelPrice(it) },
                        onSetCurrency = { viewModel.setCurrency(it) },
                        onResetTrip = { viewModel.resetTrip() },
                        onRunBatteryTest = { viewModel.runBatteryTest() },
                        onArmAccelTest = { viewModel.armAccelTest() },
                        onCancelAccelTest = { viewModel.cancelAccelTest() },
                        onLock = { viewModel.lockApp() }
                    )
                }
            }
        }
    }

    /** Hide the status and navigation bars on the dashboard, show them on the start screen. */
    private fun applyFullScreen(fullScreen: Boolean) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (fullScreen) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    private fun requestBluetoothPermissions() {
        val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        val missing = permissions.filter {
            checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            viewModel.loadPairedDevices()
        } else {
            permissionLauncher.launch(missing.toTypedArray())
        }
    }
}
