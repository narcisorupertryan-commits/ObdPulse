@file:OptIn(ExperimentalFoundationApi::class)

package com.example.obdpulse.ui

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.example.obdpulse.BuildConfig
import com.example.obdpulse.obd.ChartMetric
import com.example.obdpulse.obd.ConnectionState
import com.example.obdpulse.obd.DashboardBackground
import com.example.obdpulse.obd.DetailMetric
import com.example.obdpulse.obd.DtcDatabase
import com.example.obdpulse.obd.EngineLimits
import com.example.obdpulse.obd.Maintenance
import com.example.obdpulse.obd.MaintenanceEntry
import com.example.obdpulse.obd.MaintenanceItem
import com.example.obdpulse.obd.MaintenanceRecord
import com.example.obdpulse.obd.MaintenanceStatus
import com.example.obdpulse.obd.ObdUiState
import com.example.obdpulse.obd.PairedDevice
import com.example.obdpulse.obd.ThemeMode
import com.example.obdpulse.obd.TripStats
import com.example.obdpulse.obd.UnitSystem
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal enum class Tab(val label: String, val icon: AppIcon) {
    OVERVIEW("Overview", AppIcon.OVERVIEW),
    DIAGNOSTICS("Diagnostics", AppIcon.DIAGNOSTICS),
    SERVICE("Service", AppIcon.SERVICE),
    TOOLS("Tools", AppIcon.TOOLS),
    TRIPS("Trips", AppIcon.TRIPS),
    SETTINGS("Settings", AppIcon.SETTINGS)
}

internal class DashActions(
    val refreshDevices: () -> Unit,
    val scanBle: () -> Unit,
    val connectDevice: (PairedDevice) -> Unit,
    val disconnect: () -> Unit,
    val scanDtcs: () -> Unit,
    val clearRequest: () -> Unit,
    val toggleRecording: () -> Unit,
    val selectMetric: (ChartMetric) -> Unit,
    val shareCsv: () -> Unit,
    val shareReport: () -> Unit,
    val clearHistory: () -> Unit,
    val resetTrip: () -> Unit,
    val setFuelPrice: (Double) -> Unit,
    val setCurrency: (String) -> Unit,
    val toggleAlerts: () -> Unit,
    val toggleUnits: () -> Unit,
    val openDisplay: () -> Unit,
    val openCustomize: () -> Unit,
    val runBatteryTest: () -> Unit,
    val armAccelTest: () -> Unit,
    val cancelAccelTest: () -> Unit,
    val openHud: () -> Unit,
    val openDiagnostics: () -> Unit,
    val toggleAcknowledge: (String) -> Unit,
    val toggleShowAcknowledged: () -> Unit,
    val markMaintenanceDone: (String) -> Unit,
    val setMaintenanceInterval: (String, Int?, Int?) -> Unit,
    val setOdometer: (Double) -> Unit,
    val setOdometerManual: (Boolean) -> Unit,
    val lock: () -> Unit
)

@Composable
fun DashboardScreen(
    state: ObdUiState,
    darkTheme: Boolean,
    onRefreshDevices: () -> Unit,
    onScanBle: () -> Unit,
    onConnectDevice: (PairedDevice) -> Unit,
    onDisconnect: () -> Unit,
    onScanDtcs: () -> Unit,
    onClearDtcs: () -> Unit,
    onToggleRecording: () -> Unit,
    onSetTheme: (ThemeMode) -> Unit,
    onSetBackground: (DashboardBackground) -> Unit,
    onSetBackgroundScrim: (Float) -> Unit,
    onImportBackgroundPhoto: (Uri) -> Unit,
    onRemoveBackgroundPhoto: () -> Unit,
    onToggleAcknowledge: (String) -> Unit,
    onToggleShowAcknowledged: () -> Unit,
    onMarkMaintenanceDone: (String) -> Unit,
    onSetMaintenanceInterval: (String, Int?, Int?) -> Unit,
    onSetOdometer: (Double) -> Unit,
    onSetOdometerManual: (Boolean) -> Unit,
    onToggleMock: () -> Unit,
    onToggleAlerts: () -> Unit,
    onToggleUnits: () -> Unit,
    onSelectMetric: (ChartMetric) -> Unit,
    onShareCsv: () -> Unit,
    onShareReport: () -> Unit,
    onShareConsumed: () -> Unit,
    onClearHistory: () -> Unit,
    onToggleDetailMetric: (DetailMetric) -> Unit,
    onSetFuelPrice: (Double) -> Unit,
    onSetCurrency: (String) -> Unit,
    onResetTrip: () -> Unit,
    onRunBatteryTest: () -> Unit,
    onArmAccelTest: () -> Unit,
    onCancelAccelTest: () -> Unit,
    onLock: () -> Unit
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val landscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val palette = if (darkTheme || landscape) DarkPalette else LightPalette
    val sessionActive = state.connectionState == ConnectionState.CONNECTED ||
        state.connectionState == ConnectionState.RECONNECTING
    val statusColor = when (state.connectionState) {
        ConnectionState.CONNECTED -> palette.green
        ConnectionState.CONNECTING, ConnectionState.RECONNECTING -> palette.amber
        ConnectionState.ERROR -> palette.red
        ConnectionState.DISCONNECTED -> palette.muted
    }

    var tabIndex by rememberSaveable { mutableIntStateOf(0) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showDisplay by remember { mutableStateOf(false) }
    var showCustomize by remember { mutableStateOf(false) }
    var showHud by rememberSaveable { mutableStateOf(false) }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImportBackgroundPhoto(uri)
    }

    val actions = DashActions(
        refreshDevices = onRefreshDevices,
        scanBle = onScanBle,
        connectDevice = onConnectDevice,
        disconnect = onDisconnect,
        scanDtcs = onScanDtcs,
        clearRequest = { showClearConfirm = true },
        toggleRecording = onToggleRecording,
        selectMetric = onSelectMetric,
        shareCsv = onShareCsv,
        shareReport = onShareReport,
        clearHistory = onClearHistory,
        resetTrip = onResetTrip,
        setFuelPrice = onSetFuelPrice,
        setCurrency = onSetCurrency,
        toggleAlerts = onToggleAlerts,
        toggleUnits = onToggleUnits,
        openDisplay = { showDisplay = true },
        openCustomize = { showCustomize = true },
        runBatteryTest = onRunBatteryTest,
        armAccelTest = onArmAccelTest,
        cancelAccelTest = onCancelAccelTest,
        openHud = { showHud = true },
        openDiagnostics = { tabIndex = Tab.DIAGNOSTICS.ordinal },
        toggleAcknowledge = onToggleAcknowledge,
        toggleShowAcknowledged = onToggleShowAcknowledged,
        markMaintenanceDone = onMarkMaintenanceDone,
        setMaintenanceInterval = onSetMaintenanceInterval,
        setOdometer = onSetOdometer,
        setOdometerManual = onSetOdometerManual,
        lock = onLock
    )

    LaunchedEffect(state.shareRequest) {
        val path = state.shareRequest
        if (path != null) {
            shareFile(context, path)
            onShareConsumed()
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Clear fault codes?") },
            text = { Text("Erases stored codes and freeze frame data. Only do this after the repair.") },
            confirmButton = {
                TextButton(onClick = {
                    showClearConfirm = false
                    onClearDtcs()
                }) {
                    Text("Clear", color = palette.red, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("Cancel") }
            }
        )
    }
    if (showDisplay) {
        DashboardDisplayDialog(
            state = state,
            palette = palette,
            onSetTheme = onSetTheme,
            onSetBackground = onSetBackground,
            onSetBackgroundScrim = onSetBackgroundScrim,
            onPickPhoto = { photoPicker.launch(arrayOf("image/*")) },
            onRemovePhoto = onRemoveBackgroundPhoto,
            onDismiss = { showDisplay = false }
        )
    }
    if (showCustomize) {
        CustomizeDetailsDialog(
            selected = state.dashboardDetails,
            palette = palette,
            onToggle = onToggleDetailMetric,
            onDismiss = { showCustomize = false }
        )
    }

    val tab = Tab.entries.getOrElse(tabIndex) { Tab.OVERVIEW }
    Box(modifier = Modifier.fillMaxSize()) {
        if (landscape) {
            DashboardLandscape(
                state = state,
                tab = tabIndex,
                onTab = { tabIndex = it },
                onRefreshDevices = onRefreshDevices,
                onScanBle = onScanBle,
                onConnectDevice = onConnectDevice,
                onDisconnect = onDisconnect,
                onScanDtcs = onScanDtcs,
                onClearRequest = { showClearConfirm = true },
                onOpenDiagnostics = actions.openDiagnostics,
                onOpenHud = actions.openHud,
                onLock = onLock
            ) {
                TabContent(tab, state, palette, actions)
            }
        } else {
            DashboardBackdrop(
                background = state.background,
                photoPath = state.backgroundPhotoPath,
                dark = darkTheme,
                scrim = state.backgroundScrim
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TopBar(
                        state = state,
                        palette = palette,
                        statusColor = statusColor,
                        onTitleLongClick = onToggleMock,
                        onLock = onLock
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Tab.entries.forEachIndexed { index, item ->
                            TabIconButton(
                                icon = item.icon,
                                label = item.label,
                                selected = tabIndex == index,
                                palette = palette
                            ) { tabIndex = index }
                        }
                    }
                    ErrorBanner(state, palette)
                    AlertBanner(state, palette)
                    AnimatedContent(
                        targetState = tab,
                        transitionSpec = {
                            fadeIn(tween(200)) togetherWith fadeOut(tween(120))
                        },
                        label = "tabContent"
                    ) { current ->
                        TabContent(current, state, palette, actions)
                    }
                }
            }
        }
        if (showHud) {
            HudScreen(state = state, onClose = { showHud = false })
        }
    }
}

@Composable
internal fun TabContent(tab: Tab, state: ObdUiState, palette: Palette, actions: DashActions) {
    when (tab) {
        Tab.OVERVIEW -> OverviewTab(state, palette, actions)
        Tab.DIAGNOSTICS -> DiagnosticsTab(state, palette, actions)
        Tab.SERVICE -> ServiceTab(state, palette, actions)
        Tab.TOOLS -> ToolsTab(state, palette, actions)
        Tab.TRIPS -> TripsTab(state, palette, actions)
        Tab.SETTINGS -> SettingsTab(state, palette, actions)
    }
}

@Composable
internal fun OverviewTab(state: ObdUiState, palette: Palette, actions: DashActions) {
    val sessionActive = state.connectionState == ConnectionState.CONNECTED ||
        state.connectionState == ConnectionState.RECONNECTING
    val connected = state.connectionState == ConnectionState.CONNECTED
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (sessionActive) {
            DriveCluster(state, palette)
        } else {
            ConnectionPanel(state, palette, actions)
        }
        SessionInfo(state, palette, sessionActive, actions.disconnect, actions.refreshDevices)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            WideIconAction(
                icon = AppIcon.SCAN,
                label = "Scan fault codes",
                tint = textOn(palette.blue),
                background = palette.blue,
                enabled = connected,
                modifier = Modifier.weight(1f),
                onClick = actions.scanDtcs
            )
            IconAction(
                icon = AppIcon.HUD,
                label = "Open HUD",
                tint = palette.green,
                background = palette.card,
                size = 46.dp,
                onClick = actions.openHud
            )
            IconAction(
                icon = AppIcon.CLEAR,
                label = "Clear fault codes",
                tint = palette.text,
                background = palette.card,
                enabled = connected && (state.dtcs.isNotEmpty() || state.pendingDtcs.isNotEmpty()),
                size = 46.dp,
                onClick = actions.clearRequest
            )
        }
        Text(
            text = "Live details",
            color = palette.text,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 2.dp)
        )
        BottomCardsRow(state, palette, actions)
        LiveDetailsSection(state, palette, actions)
    }
}

@Composable
internal fun DriveCluster(state: ObdUiState, palette: Palette) {
    val t = state.telemetry
    val units = state.units
    val charging = when {
        !state.connectionState.isActive() || t.batteryVoltage <= 0.0 -> "NO READING"
        t.batteryVoltage < 12.2 -> "LOW"
        t.batteryVoltage >= 13.2 -> "CHARGING"
        else -> "BATTERY"
    }
    val chargeColor = when (charging) {
        "CHARGING" -> palette.green
        "LOW" -> palette.red
        "NO READING" -> palette.muted
        else -> palette.amber
    }
    val rpmColor = if (t.rpm > EngineLimits.WARN_RPM) palette.red else palette.text
    val distance = if (units == UnitSystem.IMPERIAL) {
        String.format(Locale.US, "%.1f mi", state.odometerKm * 0.621371)
    } else {
        String.format(Locale.US, "%.1f km", state.odometerKm)
    }
    val speedMax = if (units == UnitSystem.IMPERIAL) 125f else 200f
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(palette.card)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ArcGauge(
                value = speedValue(t.speedKmh, units).toFloat(),
                max = speedMax,
                label = "SPEED",
                valueText = speedValue(t.speedKmh, units).toString(),
                unit = speedUnit(units),
                accent = palette.blue,
                track = palette.cardSoft,
                muted = palette.muted,
                modifier = Modifier.weight(1f).height(160.dp)
            )
            ArcGauge(
                value = t.rpm.toFloat(),
                max = EngineLimits.GAUGE_MAX_RPM.toFloat(),
                label = "RPM",
                valueText = t.rpm.toString(),
                unit = "rev/min",
                accent = rpmColor,
                track = palette.cardSoft,
                muted = palette.muted,
                warningStart = EngineLimits.WARN_RPM.toFloat(),
                warningColor = palette.red,
                modifier = Modifier.weight(1f).height(160.dp)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatusChip("GEAR", gearLabel(t.gear), if (t.gear <= 0) "neutral" else "gear", palette.blue, palette, Modifier.weight(1f))
            StatusChip(
                "CHARGE",
                if (t.batteryVoltage > 0.0) String.format(Locale.US, "%.1f V", t.batteryVoltage) else "--",
                charging,
                chargeColor,
                palette,
                Modifier.weight(1.3f)
            )
            StatusChip("COOLANT", "${tempValue(t.coolantTempC, units)} ${tempUnit(units)}", "engine", palette.green, palette, Modifier.weight(1.2f))
            StatusChip(
                "TRANS",
                transTempText(t.transTempC, units),
                "temp",
                if ((t.transTempC ?: 0) > 110) palette.red else palette.text,
                palette,
                Modifier.weight(1.2f)
            )
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            MiniStat("ODO", distance, palette, Modifier.weight(1.1f))
            MiniStat("FUEL USE", "${fuelValue(t.consumptionL100, units)} ${fuelUnit(units)}", palette, Modifier.weight(1.35f))
            MiniStat("LOAD", "${t.engineLoadPercent}%", palette, Modifier.weight(0.7f))
            MiniStat("THROTTLE", "${t.throttlePercent}%", palette, Modifier.weight(0.9f))
        }
    }
}

internal fun ConnectionState.isActive(): Boolean =
    this == ConnectionState.CONNECTED || this == ConnectionState.RECONNECTING

@Composable
internal fun TopBar(
    state: ObdUiState,
    palette: Palette,
    statusColor: Color,
    onTitleLongClick: () -> Unit,
    onLock: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .combinedClickable(onClick = {}, onLongClick = onTitleLongClick)
        ) {
            Text(
                text = "OBD PULSE",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 22.sp,
                color = palette.brand,
                letterSpacing = 0.5.sp
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(modifier = Modifier.size(8.dp).background(statusColor, CircleShape))
                Text(
                    text = state.statusMessage,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = statusColor,
                    maxLines = 1
                )
            }
            if (state.mockMode) {
                Text(
                    text = if (BuildConfig.MOCK_ONLY) "MOCK DATA" else "MOCK MODE",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.amber
                )
            }
        }
        IconAction(
            icon = AppIcon.LOCK,
            label = "Lock app",
            tint = palette.text,
            background = palette.card,
            onClick = onLock
        )
    }
}

@Composable
internal fun SessionInfo(
    state: ObdUiState,
    palette: Palette,
    sessionActive: Boolean,
    onDisconnect: () -> Unit,
    onConnectClick: () -> Unit
) {
    val adapter = state.adapterInfo
    val vin = state.vehicleInfo?.vin.orEmpty()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.card)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = adapter?.name ?: if (sessionActive) "Adapter" else "No adapter",
                color = palette.text,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            if (adapter != null) {
                Text(adapter.protocol, color = palette.muted, fontSize = 11.sp, maxLines = 1)
            }
            if (vin.isNotBlank()) {
                Text("VIN $vin", color = palette.muted, fontSize = 11.sp, maxLines = 1)
            }
        }
        if (sessionActive) {
            IconAction(
                icon = AppIcon.CLOSE,
                label = "Disconnect",
                tint = palette.red,
                background = palette.cardSoft,
                size = 40.dp,
                iconSize = 18.dp,
                onClick = onDisconnect
            )
        } else {
            IconAction(
                icon = AppIcon.PLAY,
                label = "Connect",
                tint = palette.blue,
                background = palette.cardSoft,
                size = 40.dp,
                iconSize = 18.dp,
                onClick = onConnectClick
            )
        }
    }
}

@Composable
internal fun ConnectionPanel(state: ObdUiState, palette: Palette, actions: DashActions) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Adapter",
                color = palette.text,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                modifier = Modifier.weight(1f)
            )
            if (state.isScanningBle) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(6.dp))
            }
            SoftButton(
                label = if (state.isScanningBle) "Scanning" else "Scan BLE",
                palette = palette,
                enabled = !state.isScanningBle,
                onClick = actions.scanBle
            )
            Spacer(Modifier.width(6.dp))
            IconAction(
                icon = AppIcon.SCAN,
                label = "Refresh paired devices",
                tint = palette.blue,
                background = palette.card,
                size = 40.dp,
                iconSize = 18.dp,
                onClick = actions.refreshDevices
            )
        }
        Text("Paired", fontSize = 11.sp, color = palette.muted, fontWeight = FontWeight.SemiBold)
        if (state.pairedDevices.isEmpty()) {
            Text("No paired devices", fontSize = 12.sp, color = palette.muted)
        }
        state.pairedDevices.forEach { device ->
            DeviceCard(device, palette) { actions.connectDevice(device) }
        }
        if (state.bleDevices.isNotEmpty()) {
            Text("BLE found", fontSize = 11.sp, color = palette.muted, fontWeight = FontWeight.SemiBold)
            state.bleDevices.forEach { device ->
                DeviceCard(device, palette) { actions.connectDevice(device) }
            }
        }
    }
}

@Composable
internal fun BottomCardsRow(state: ObdUiState, palette: Palette, actions: DashActions) {
    val codeCount = state.dtcs.size + state.pendingDtcs.size + state.permanentDtcs.size
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Card 1: vehicle condition.
        StudioCard(palette, Modifier.width(286.dp)) {
            Text("Vehicle", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = palette.text)
            Spacer(Modifier.height(14.dp))
            Text(
                text = when {
                    state.dtcs.isNotEmpty() -> "Fault found"
                    codeCount > 0 -> "Attention"
                    state.readiness != null -> "All clear"
                    else -> "Ready"
                },
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                color = when {
                    state.dtcs.isNotEmpty() -> palette.red
                    codeCount > 0 -> palette.amber
                    else -> palette.green
                }
            )
            Spacer(Modifier.height(12.dp))
            val points = state.chartPoints.takeLast(24)
            MiniSparkline(points, palette.blue, palette.cardSoft)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                MiniStat("Coolant", "${tempValue(state.telemetry.coolantTempC, state.units)} ${tempUnit(state.units)}", palette)
                MiniStat("Battery", String.format(Locale.US, "%.1f V", state.telemetry.batteryVoltage), palette)
            }
        }

        // Card 2: fault scan status.
        StudioCard(palette, Modifier.width(286.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Fault Scan", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = palette.text, modifier = Modifier.weight(1f))
                IconAction(
                    icon = AppIcon.DIAGNOSTICS,
                    label = "Open diagnostics",
                    tint = palette.blue,
                    background = palette.cardSoft,
                    size = 34.dp,
                    iconSize = 16.dp,
                    onClick = actions.openDiagnostics
                )
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = codeCount.toString().padStart(2, '0'),
                        fontSize = 32.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (codeCount > 0) palette.red else palette.green
                    )
                    Text(
                        text = when {
                            state.dtcs.isNotEmpty() -> "stored code(s)"
                            codeCount > 0 -> "pending or permanent"
                            state.scanError != null -> "scan error"
                            else -> "no fault codes"
                        },
                        fontSize = 11.sp,
                        color = palette.muted
                    )
                }
                ReadinessRing(state, palette)
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WideIconAction(
                    icon = AppIcon.SCAN,
                    label = "Scan now",
                    tint = textOn(palette.blue),
                    background = palette.blue,
                    enabled = state.connectionState == ConnectionState.CONNECTED,
                    modifier = Modifier.weight(1f),
                    onClick = actions.scanDtcs
                )
                SoftButton(label = "Details", palette = palette, onClick = actions.openDiagnostics)
            }
        }

        // Card 3: live drive and fuel.
        StudioCard(palette, Modifier.width(286.dp)) {
            Text("Live Drive", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = palette.text)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = speedValue(state.telemetry.speedKmh, state.units).toString(),
                    fontSize = 38.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = palette.text
                )
                Spacer(Modifier.width(5.dp))
                Text(speedUnit(state.units), fontSize = 12.sp, color = palette.muted, modifier = Modifier.padding(bottom = 7.dp))
                Spacer(Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.End) {
                    Text("${state.telemetry.rpm} rpm", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = palette.text)
                    Text("${state.telemetry.throttlePercent}% throttle", fontSize = 11.sp, color = palette.muted)
                }
            }
            Spacer(Modifier.height(6.dp))
            MiniBarChart(state.chartPoints.takeLast(14), palette.blue, palette.cardSoft)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MiniStat("Fuel use", "${fuelValue(state.telemetry.consumptionL100, state.units)} ${fuelUnit(state.units)}", palette)
                val trip = state.tripStats
                val dist = if (trip == null) "--" else if (state.units == UnitSystem.IMPERIAL) {
                    String.format(Locale.US, "%.1f mi", trip.distanceKm * 0.621371)
                } else {
                    String.format(Locale.US, "%.1f km", trip.distanceKm)
                }
                MiniStat("Trip", dist, palette)
                MiniStat("Cost", if (trip == null) "--" else money(state.currencySymbol, tripCost(trip, state.fuelPricePerL)), palette)
            }
        }
    }
}

@Composable
internal fun StudioCard(palette: Palette, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(palette.card)
            .padding(14.dp)
    ) {
        content()
    }
}

@Composable
internal fun MiniStat(label: String, value: String, palette: Palette, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(label, fontSize = 10.sp, color = palette.muted, fontWeight = FontWeight.SemiBold)
        Text(value, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.text, maxLines = 1)
    }
}

@Composable
internal fun MiniSparkline(points: List<Float>, color: Color, fill: Color) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
    ) {
        if (points.size < 2) {
            drawLine(fill, Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), strokeWidth = 2f)
            return@Canvas
        }
        val minV = points.minOrNull() ?: 0f
        val maxV = points.maxOrNull() ?: 1f
        val span = (maxV - minV).let { if (it < 0.001f) 1f else it }
        val path = Path()
        val area = Path()
        points.forEachIndexed { i, v ->
            val x = size.width * i / (points.size - 1)
            val y = size.height - ((v - minV) / span) * size.height
            if (i == 0) {
                path.moveTo(x, y)
                area.moveTo(x, size.height)
                area.lineTo(x, y)
            } else {
                path.lineTo(x, y)
                area.lineTo(x, y)
            }
        }
        area.lineTo(size.width, size.height)
        area.close()
        drawPath(area, fill.copy(alpha = 0.35f))
        drawPath(path, color, style = Stroke(width = 3f, cap = StrokeCap.Round))
    }
}

@Composable
internal fun MiniBarChart(points: List<Float>, color: Color, empty: Color) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
    ) {
        if (points.size < 2) {
            drawLine(empty, Offset(0f, size.height - 2f), Offset(size.width, size.height - 2f), strokeWidth = 2f)
            return@Canvas
        }
        val maxV = points.maxOrNull() ?: 1f
        val span = if (maxV < 0.001f) 1f else maxV
        val gap = 4f
        val barW = ((size.width - gap * (points.size - 1)) / points.size).coerceAtLeast(2f)
        points.forEachIndexed { i, v ->
            val h = ((v / span) * (size.height - 2f)).coerceAtLeast(2f)
            val x = i * (barW + gap)
            drawRoundRect(
                color = color.copy(alpha = 0.45f + 0.55f * (i.toFloat() / points.size)),
                topLeft = Offset(x, size.height - h),
                size = Size(barW, h),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(2f, 2f)
            )
        }
    }
}

@Composable
internal fun ReadinessRing(state: ObdUiState, palette: Palette) {
    val monitors = state.readiness?.monitors.orEmpty()
    val ready = monitors.count { it.ready }
    val total = monitors.size
    val fraction = if (total == 0) 0f else ready.toFloat() / total
    Box(modifier = Modifier.size(62.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 7f
            drawArc(
                color = palette.cardSoft,
                startAngle = 130f,
                sweepAngle = 280f,
                useCenter = false,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            drawArc(
                color = if (state.dtcs.isNotEmpty()) palette.red else palette.green,
                startAngle = 130f,
                sweepAngle = 280f * fraction,
                useCenter = false,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = if (total == 0) "—" else "$ready/$total",
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                color = palette.text
            )
            Text("ready", fontSize = 8.sp, color = palette.muted)
        }
    }
}

@Composable
internal fun LiveDetailsSection(state: ObdUiState, palette: Palette, actions: DashActions) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Live Details", color = palette.text, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            IconAction(
                icon = AppIcon.EDIT,
                label = "Customize details",
                tint = palette.blue,
                background = palette.cardSoft,
                size = 40.dp,
                iconSize = 18.dp,
                onClick = actions.openCustomize
            )
        }
        if (state.dashboardDetails.isEmpty()) {
            Text("No details selected", fontSize = 12.sp, color = palette.muted)
        }
        state.dashboardDetails.chunked(2).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rowItems.forEach { metric ->
                    DetailTile(
                        metric = metric,
                        state = state,
                        palette = palette,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (rowItems.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
internal fun DetailTile(metric: DetailMetric, state: ObdUiState, palette: Palette, modifier: Modifier = Modifier) {
    val t = state.telemetry
    val units = state.units
    val value: String
    val unit: String
    val accent: Color
    when (metric) {
        DetailMetric.SPEED -> {
            value = speedValue(t.speedKmh, units).toString()
            unit = speedUnit(units)
            accent = palette.blue
        }
        DetailMetric.RPM -> {
            value = t.rpm.toString()
            unit = "rev/min"
            accent = if (t.rpm > 4500) palette.red else palette.text
        }
        DetailMetric.GEAR -> {
            value = gearLabel(t.gear)
            unit = if (t.gear <= 0) "neutral" else "gear"
            accent = palette.blue
        }
        DetailMetric.TRANS_TEMP -> {
            value = t.transTempC?.let { tempValue(it, units).toString() } ?: "--"
            unit = if (t.transTempC == null) "N/A" else tempUnit(units)
            accent = if ((t.transTempC ?: 0) > 110) palette.red else palette.green
        }
        DetailMetric.COOLANT -> {
            value = tempValue(t.coolantTempC, units).toString()
            unit = tempUnit(units)
            accent = if (t.coolantTempC > 105) palette.red else palette.green
        }
        DetailMetric.VOLTAGE -> {
            value = String.format(Locale.US, "%.1f", t.batteryVoltage)
            unit = "V"
            accent = if (t.batteryVoltage in 1.0..12.1) palette.amber else palette.text
        }
        DetailMetric.THROTTLE -> {
            value = t.throttlePercent.toString()
            unit = "%"
            accent = palette.text
        }
        DetailMetric.ENGINE_LOAD -> {
            value = t.engineLoadPercent.toString()
            unit = "%"
            accent = palette.text
        }
        DetailMetric.FUEL_FLOW -> {
            value = String.format(Locale.US, "%.1f", t.fuelLph)
            unit = "L/h"
            accent = palette.text
        }
        DetailMetric.FUEL_USE -> {
            value = fuelValue(t.consumptionL100, units)
            unit = fuelUnit(units)
            accent = palette.blue
        }
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(palette.card)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(metric.label.uppercase(), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = palette.muted)
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = accent, maxLines = 1)
            Spacer(Modifier.width(5.dp))
            Text(unit, fontSize = 11.sp, color = palette.muted, modifier = Modifier.padding(bottom = 4.dp), maxLines = 1)
        }
    }
}

@Composable
internal fun DiagnosticsTab(state: ObdUiState, palette: Palette, actions: DashActions) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScanControls(state, palette, actions)
        ReadinessCard(state, palette)
        StoredCodesCard(state, palette)
        PendingCodesCard(state, palette)
        PermanentCodesCard(state, palette, actions)
        VehicleCard(state, palette)
        if (state.scanError != null) {
            Text("Last scan had an error. Codes shown are from the last good scan.", fontSize = 11.sp, color = palette.muted)
        }
    }
}

@Composable
internal fun ScanControls(state: ObdUiState, palette: Palette, actions: DashActions) {
    val connected = state.connectionState == ConnectionState.CONNECTED
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        WideIconAction(
            icon = AppIcon.SCAN,
            label = "Scan fault codes",
            tint = textOn(palette.blue),
            background = palette.blue,
            enabled = connected,
            modifier = Modifier.weight(1f),
            onClick = actions.scanDtcs
        )
        WideIconAction(
            icon = AppIcon.CLEAR,
            label = "Clear fault codes",
            tint = palette.text,
            background = palette.card,
            enabled = connected && (state.dtcs.isNotEmpty() || state.pendingDtcs.isNotEmpty()),
            modifier = Modifier.weight(1f),
            onClick = actions.clearRequest
        )
    }
}

@Composable
internal fun ReadinessCard(state: ObdUiState, palette: Palette) {
    val readiness = state.readiness
    val totalCodes = state.dtcs.size + state.pendingDtcs.size + state.permanentDtcs.size
    Card(
        colors = CardDefaults.cardColors(containerColor = palette.card),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("ENGINE CHECK", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.muted)
            val milOn = readiness?.milOn ?: (state.dtcs.isNotEmpty() || state.permanentDtcs.isNotEmpty())
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .background(if (milOn) palette.red else palette.green, CircleShape)
                )
                Text(
                    text = if (milOn) "Check-engine light: ON" else "Check-engine light: OFF",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (milOn) palette.red else palette.green
                )
            }
            if (readiness != null) {
                Text("${readiness.dtcCount} code(s) reported", fontSize = 12.sp, color = palette.text)
            }
            Text(
                text = "Stored: ${state.dtcs.size} · Pending: ${state.pendingDtcs.size} · Permanent: ${state.permanentDtcs.size}",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.text
            )
            if (readiness == null) {
                Text(
                    text = if (totalCodes > 0) "Readiness not read" else "Scan to read readiness",
                    fontSize = 12.sp,
                    color = palette.muted
                )
            } else if (readiness.monitors.isNotEmpty()) {
                Text("EMISSIONS READINESS", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = palette.muted)
                readiness.monitors.forEach { monitor ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .background(if (monitor.ready) palette.green else palette.amber, CircleShape)
                        )
                        Text(
                            text = "${monitor.name}: ${if (monitor.ready) "ready" else "not ready"}",
                            fontSize = 12.sp,
                            color = palette.text
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun VehicleCard(state: ObdUiState, palette: Palette) {
    val info = state.vehicleInfo ?: return
    if (info.vin.isBlank() && info.calibrationId.isBlank() && info.cvn.isBlank() && info.ecuName.isBlank()) return
    Card(
        colors = CardDefaults.cardColors(containerColor = palette.card),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("VEHICLE", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.muted)
            if (info.vin.isNotBlank()) Text("VIN: ${info.vin}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = palette.text)
            if (info.calibrationId.isNotBlank()) Text("Calibration ID: ${info.calibrationId}", fontSize = 12.sp, color = palette.muted)
            if (info.cvn.isNotBlank()) Text("CVN: ${info.cvn}", fontSize = 12.sp, color = palette.muted)
            if (info.ecuName.isNotBlank()) Text("ECU: ${info.ecuName}", fontSize = 12.sp, color = palette.muted)
        }
    }
}

@Composable
internal fun StoredCodesCard(state: ObdUiState, palette: Palette) {
    if (state.dtcs.isEmpty()) return
    val context = LocalContext.current
    Card(
        colors = CardDefaults.cardColors(containerColor = palette.alertCard),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("STORED", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.red)
            state.dtcs.forEach { code ->
                val info = DtcDatabase.lookup(code)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(code, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = palette.text, modifier = Modifier.weight(1f))
                    IconAction(AppIcon.SEARCH, "Web search $code", palette.blue, palette.cardSoft, size = 34.dp, iconSize = 16.dp) {
                        openCodeSearch(context, code)
                    }
                }
                Text(info.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = palette.text)
                if (info.causes.isNotBlank()) Text("Causes: ${info.causes}", fontSize = 12.sp, color = palette.muted)
                if (info.action.isNotBlank()) Text("Check: ${info.action}", fontSize = 12.sp, color = palette.muted)
                Spacer(Modifier.height(4.dp))
            }
            state.freezeFrame?.let { ff ->
                Spacer(Modifier.height(2.dp))
                Text("Freeze frame", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = palette.muted)
                Text(
                    text = "${speedValue(ff.speedKmh, state.units)} ${speedUnit(state.units)} · ${ff.rpm} rpm · " +
                        "${tempValue(ff.coolantTempC, state.units)} ${tempUnit(state.units)} · " +
                        "${ff.throttlePercent}% throttle · ${ff.engineLoadPercent}% load",
                    fontSize = 13.sp,
                    color = palette.text
                )
            }
        }
    }
}

@Composable
internal fun PendingCodesCard(state: ObdUiState, palette: Palette) {
    if (state.pendingDtcs.isEmpty()) return
    val context = LocalContext.current
    Card(
        colors = CardDefaults.cardColors(containerColor = palette.warnCard),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("PENDING", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.amber)
            state.pendingDtcs.forEach { code ->
                val info = DtcDatabase.lookup(code)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(code, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = palette.text)
                    Spacer(Modifier.width(8.dp))
                    Text(info.title, fontSize = 13.sp, color = palette.text, modifier = Modifier.weight(1f))
                    IconAction(AppIcon.SEARCH, "Web search $code", palette.blue, palette.cardSoft, size = 34.dp, iconSize = 16.dp) {
                        openCodeSearch(context, code)
                    }
                }
                if (info.causes.isNotBlank()) Text("Causes: ${info.causes}", fontSize = 12.sp, color = palette.muted)
            }
        }
    }
}

@Composable
internal fun PermanentCodesCard(state: ObdUiState, palette: Palette, actions: DashActions) {
    if (state.permanentDtcs.isEmpty()) return
    val context = LocalContext.current
    val acknowledged = state.permanentDtcs.filter { it in state.acknowledgedCodes }
    val visible = if (state.showAcknowledged) {
        state.permanentDtcs
    } else {
        state.permanentDtcs.filter { it !in state.acknowledgedCodes }
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = palette.card),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("PERMANENT", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.red, modifier = Modifier.weight(1f))
                if (acknowledged.isNotEmpty()) {
                    IconAction(
                        icon = if (state.showAcknowledged) AppIcon.EYE_OFF else AppIcon.EYE,
                        label = if (state.showAcknowledged) "Hide acknowledged" else "Show acknowledged",
                        tint = palette.muted,
                        background = palette.cardSoft,
                        size = 34.dp,
                        iconSize = 16.dp
                    ) { actions.toggleShowAcknowledged() }
                }
            }
            if (visible.isEmpty()) {
                Text("${acknowledged.size} acknowledged", fontSize = 12.sp, color = palette.muted)
            }
            visible.forEach { code ->
                val isAcked = code in state.acknowledgedCodes
                val info = DtcDatabase.lookup(code)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        code,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 18.sp,
                        color = if (isAcked) palette.muted else palette.text
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        info.title,
                        fontSize = 13.sp,
                        color = if (isAcked) palette.muted else palette.text,
                        modifier = Modifier.weight(1f)
                    )
                    IconAction(
                        icon = AppIcon.SEARCH,
                        label = "Web search $code",
                        tint = palette.blue,
                        background = palette.cardSoft,
                        size = 34.dp,
                        iconSize = 16.dp
                    ) { openCodeSearch(context, code) }
                    IconAction(
                        icon = AppIcon.ACK,
                        label = if (isAcked) "Unhide $code" else "Acknowledge $code",
                        tint = if (isAcked) palette.green else palette.muted,
                        background = palette.cardSoft,
                        size = 34.dp,
                        iconSize = 16.dp
                    ) { actions.toggleAcknowledge(code) }
                }
            }
        }
    }
}
