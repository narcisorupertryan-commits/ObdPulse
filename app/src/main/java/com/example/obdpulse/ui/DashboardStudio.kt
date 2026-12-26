package com.example.obdpulse.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.obdpulse.obd.ConnectionState
import com.example.obdpulse.obd.DashboardBackground
import com.example.obdpulse.obd.EngineLimits
import com.example.obdpulse.obd.ObdUiState
import com.example.obdpulse.obd.PairedDevice
import com.example.obdpulse.obd.UnitSystem
import java.util.Locale

// Dark studio palette for the landscape dashboard.
private val StudioGlass = Color(0x33101822)
private val StudioText = Color(0xFFF4F8FB)
private val StudioMuted = Color(0xFFA9BCC8)
private val StudioBlue = Color(0xFF7DD3FC)
private val StudioGreen = Color(0xFF4ADE80)
private val StudioAmber = Color(0xFFFBBF24)
private val StudioRed = Color(0xFFF87171)

private val StudioTabs = listOf(
    "Overview" to AppIcon.OVERVIEW,
    "Diagnostics" to AppIcon.DIAGNOSTICS,
    "Service" to AppIcon.SERVICE,
    "Tools" to AppIcon.TOOLS,
    "Trips" to AppIcon.TRIPS,
    "Settings" to AppIcon.SETTINGS
)

private fun studioStatusColor(state: ObdUiState): Color = when (state.connectionState) {
    ConnectionState.CONNECTED -> StudioGreen
    ConnectionState.CONNECTING, ConnectionState.RECONNECTING -> StudioAmber
    ConnectionState.ERROR -> StudioRed
    ConnectionState.DISCONNECTED -> StudioMuted
}

@Composable
private fun StudioBackdrop(
    background: DashboardBackground,
    photoPath: String?,
    scrim: Float,
    content: @Composable () -> Unit
) {
    DashboardBackdrop(background = background, photoPath = photoPath, dark = true, scrim = scrim) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color(0x553E6178), Color.Transparent),
                        center = androidx.compose.ui.geometry.Offset(560f, 140f),
                        radius = 900f
                    )
                )
        )
        content()
    }
}

/**
 * Full-screen landscape dashboard. A borderless gauge cluster sits at the left,
 * a large animated gear indicator fills the centre, the tabs are at the top and
 * soft cards are at the bottom. Other tabs reuse the portrait tab content.
 */
@Composable
fun DashboardLandscape(
    state: ObdUiState,
    tab: Int,
    onTab: (Int) -> Unit,
    onRefreshDevices: () -> Unit,
    onScanBle: () -> Unit,
    onConnectDevice: (PairedDevice) -> Unit,
    onDisconnect: () -> Unit,
    onScanDtcs: () -> Unit,
    onClearRequest: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenHud: () -> Unit,
    onLock: () -> Unit,
    otherTab: @Composable () -> Unit
) {
    StudioBackdrop(state.background, state.backgroundPhotoPath, state.backgroundScrim) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            StudioTopBar(state, tab, onTab, onLock)
            if (tab == 0) {
                StudioOverview(
                    state = state,
                    onRefreshDevices = onRefreshDevices,
                    onScanBle = onScanBle,
                    onConnectDevice = onConnectDevice,
                    onDisconnect = onDisconnect,
                    onScanDtcs = onScanDtcs,
                    onClearRequest = onClearRequest,
                    onOpenDiagnostics = onOpenDiagnostics,
                    onOpenHud = onOpenHud
                )
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(top = 8.dp, bottom = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Column(modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
                        otherTab()
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioTopBar(
    state: ObdUiState,
    tab: Int,
    onTab: (Int) -> Unit,
    onLock: () -> Unit
) {
    val statusColor = studioStatusColor(state)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "OBD PULSE",
                color = StudioText,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 2.sp,
                maxLines = 1
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(modifier = Modifier.size(7.dp).background(statusColor, CircleShape))
                Text(
                    state.statusMessage,
                    color = statusColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            StudioTabs.forEachIndexed { index, (label, icon) ->
                TabIconButton(
                    icon = icon,
                    label = label,
                    selected = tab == index,
                    palette = DarkPalette
                ) { onTab(index) }
            }
        }
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
            ){
            IconAction(
                icon = AppIcon.LOCK,
                label = "Lock app",
                tint = StudioText,
                background = StudioGlass,
                onClick = onLock
            )
        }
    }
}

@Composable
private fun ColumnScope.StudioOverview(
    state: ObdUiState,
    onRefreshDevices: () -> Unit,
    onScanBle: () -> Unit,
    onConnectDevice: (PairedDevice) -> Unit,
    onDisconnect: () -> Unit,
    onScanDtcs: () -> Unit,
    onClearRequest: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenHud: () -> Unit
) {
    val sessionActive = state.connectionState == ConnectionState.CONNECTED ||
        state.connectionState == ConnectionState.RECONNECTING
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .padding(top = 4.dp)
    ) {
        if (!sessionActive) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                StudioConnectPanel(state, onRefreshDevices, onScanBle, onConnectDevice)
            }
            return@Column
        }
        Row(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            StudioGaugeRail(state)
            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                StudioGearStage(state)
                Row(
                    modifier = Modifier.align(Alignment.TopEnd).padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconAction(
                        icon = AppIcon.HUD,
                        label = "Open HUD",
                        tint = StudioGreen,
                        background = StudioGlass,
                        size = 40.dp,
                        iconSize = 18.dp,
                        onClick = onOpenHud
                    )
                    IconAction(
                        icon = AppIcon.CLOSE,
                        label = "Disconnect",
                        tint = StudioRed,
                        background = StudioGlass,
                        size = 40.dp,
                        iconSize = 18.dp,
                        onClick = onDisconnect
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth().height(144.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StudioVehicleCard(state, Modifier.weight(1f))
            StudioDriveCard(state, Modifier.weight(1f))
            StudioFaultCard(state, onScanDtcs, onClearRequest, onOpenDiagnostics, Modifier.weight(1f))
        }
    }
}

@Composable
private fun StudioGearStage(state: ObdUiState) {
    val t = state.telemetry
    AnimatedContent(
        targetState = gearLabel(t.gear),
        transitionSpec = {
            (fadeIn(tween(220)) + scaleIn(tween(220), initialScale = 0.7f)) togetherWith
                (fadeOut(tween(140)) + scaleOut(tween(140), targetScale = 1.2f))
        },
        label = "gearStage"
    ) { gear ->
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxSize()) {
            Spacer(Modifier.weight(1f))
            Text("GEAR", color = StudioMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
            Text(
                text = gear,
                color = StudioBlue,
                fontSize = 148.sp,
                lineHeight = 148.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun StudioPanel(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(StudioGlass)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        content = content
    )
}

@Composable
private fun StudioGaugeRail(state: ObdUiState) {
    val t = state.telemetry
    val units = state.units
    val charging = when {
        t.batteryVoltage <= 0.0 -> "NO READING"
        t.batteryVoltage < 12.2 -> "LOW"
        t.batteryVoltage >= 13.2 -> "CHARGING"
        else -> "BATTERY"
    }
    val chargeColor = when (charging) {
        "CHARGING" -> StudioGreen
        "LOW" -> StudioRed
        "NO READING" -> StudioMuted
        else -> StudioAmber
    }
    val distance = if (units == UnitSystem.IMPERIAL) {
        String.format(Locale.US, "%.1f mi", state.odometerKm * 0.621371)
    } else {
        String.format(Locale.US, "%.1f km", state.odometerKm)
    }
    val speedMax = if (units == UnitSystem.IMPERIAL) 125f else 200f
    val rpmColor = if (t.rpm > EngineLimits.WARN_RPM) StudioRed else StudioText
    Column(
        modifier = Modifier.width(330.dp).fillMaxHeight(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ArcGauge(
                value = speedValue(t.speedKmh, units).toFloat(),
                max = speedMax,
                label = "SPEED",
                valueText = speedValue(t.speedKmh, units).toString(),
                unit = speedUnit(units),
                accent = StudioBlue,
                track = Color(0x33FFFFFF),
                muted = StudioMuted,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
            ArcGauge(
                value = t.rpm.toFloat(),
                max = EngineLimits.GAUGE_MAX_RPM.toFloat(),
                label = "RPM",
                valueText = t.rpm.toString(),
                unit = "rev/min",
                accent = rpmColor,
                track = Color(0x33FFFFFF),
                muted = StudioMuted,
                warningStart = EngineLimits.WARN_RPM.toFloat(),
                warningColor = StudioRed,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StudioTile("GEAR", gearLabel(t.gear), if (t.gear <= 0) "neutral" else "gear", StudioBlue, Modifier.weight(1f))
            StudioTile("CHARGE", if (t.batteryVoltage > 0.0) String.format(Locale.US, "%.1f V", t.batteryVoltage) else "--", charging, chargeColor, Modifier.weight(1.2f))
            StudioTile("ODO", distance, "distance", StudioText, Modifier.weight(1.3f))
        }
    }
}

@Composable
private fun StudioTile(label: String, value: String, unit: String, accent: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(StudioGlass)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(label, color = StudioMuted, fontSize = 7.sp, lineHeight = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
        Text(value, color = accent, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        Text(unit, color = StudioMuted, fontSize = 8.sp, lineHeight = 10.sp, maxLines = 1)
    }
}

@Composable
private fun StudioVehicleCard(state: ObdUiState, modifier: Modifier = Modifier) {
    val codeCount = state.dtcs.size + state.pendingDtcs.size + state.permanentDtcs.size
    val condition = when {
        state.dtcs.isNotEmpty() -> "Fault found" to StudioRed
        codeCount > 0 -> "Attention" to StudioAmber
        state.readiness != null -> "All clear" to StudioGreen
        else -> "Ready" to StudioText
    }
    StudioPanel(modifier) {
        Text("Vehicle", color = StudioText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(2.dp))
        Text(condition.first, color = condition.second, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            StudioMiniStat("COOLANT", "${tempValue(state.telemetry.coolantTempC, state.units)} ${tempUnit(state.units)}")
            StudioMiniStat("TRANS", transTempText(state.telemetry.transTempC, state.units))
            StudioMiniStat("BATTERY", String.format(Locale.US, "%.1f V", state.telemetry.batteryVoltage))
        }
    }
}

@Composable
private fun StudioDriveCard(state: ObdUiState, modifier: Modifier = Modifier) {
    val t = state.telemetry
    val units = state.units
    val trip = state.tripStats
    val dist = if (trip == null) "--" else if (units == UnitSystem.IMPERIAL) {
        String.format(Locale.US, "%.1f mi", trip.distanceKm * 0.621371)
    } else {
        String.format(Locale.US, "%.1f km", trip.distanceKm)
    }
    StudioPanel(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Live Drive", color = StudioText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("GEAR ${gearLabel(t.gear)}", color = StudioBlue, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                Text("${t.throttlePercent}% · ${t.engineLoadPercent}%", color = StudioMuted, fontSize = 9.sp)
            }
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                speedValue(t.speedKmh, units).toString(),
                color = StudioText,
                fontSize = 26.sp,
                lineHeight = 28.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Spacer(Modifier.width(5.dp))
            Text(speedUnit(units), color = StudioMuted, fontSize = 10.sp, modifier = Modifier.padding(bottom = 4.dp))
        }
        Spacer(Modifier.weight(1f))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StudioMiniStat("TRIP", dist, Modifier.weight(1f))
            StudioMiniStat("AVG SPEED", if (trip == null) "--" else "${speedValue(trip.avgSpeedKmh, units)} ${speedUnit(units)}", Modifier.weight(1f))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StudioMiniStat(
                "FUEL USE",
                if (trip?.avgL100Km != null) "${fuelValue(trip.avgL100Km, units)} ${fuelUnit(units)}"
                else "${fuelValue(t.consumptionL100, units)} ${fuelUnit(units)}",
                Modifier.weight(1f)
            )
            StudioMiniStat(
                "COST",
                if (trip == null) "--" else money(state.currencySymbol, tripCost(trip, state.fuelPricePerL)),
                Modifier.weight(1f),
                StudioGreen
            )
        }
    }
}

@Composable
private fun StudioFaultCard(
    state: ObdUiState,
    onScan: () -> Unit,
    onClearRequest: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    modifier: Modifier = Modifier
) {
    val codeCount = state.dtcs.size + state.pendingDtcs.size + state.permanentDtcs.size
    val canClear = state.connectionState == ConnectionState.CONNECTED &&
        (state.dtcs.isNotEmpty() || state.pendingDtcs.isNotEmpty())
    StudioPanel(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Fault Scan", color = StudioText, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            IconAction(
                icon = AppIcon.DIAGNOSTICS,
                label = "Open diagnostics",
                tint = StudioBlue,
                background = Color(0x22FFFFFF),
                size = 32.dp,
                iconSize = 15.dp,
                onClick = onOpenDiagnostics
            )
        }
        Spacer(Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                codeCount.toString().padStart(2, '0'),
                color = if (codeCount > 0) StudioRed else StudioGreen,
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Spacer(Modifier.width(8.dp))
            Text(
                when {
                    state.dtcs.isNotEmpty() -> "stored code(s)"
                    codeCount > 0 -> "pending or permanent"
                    state.scanError != null -> "scan error"
                    else -> "no fault codes"
                },
                color = StudioMuted,
                fontSize = 9.sp,
                modifier = Modifier.padding(bottom = 5.dp),
                maxLines = 2
            )
        }
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            IconAction(
                icon = AppIcon.SCAN,
                label = "Scan now",
                tint = textOn(StudioBlue),
                background = StudioBlue,
                enabled = state.connectionState == ConnectionState.CONNECTED,
                size = 36.dp,
                iconSize = 17.dp,
                onClick = onScan
            )
            IconAction(
                icon = AppIcon.CLEAR,
                label = "Clear fault codes",
                tint = StudioText,
                background = Color(0x33FFFFFF),
                enabled = canClear,
                size = 36.dp,
                iconSize = 17.dp,
                onClick = onClearRequest
            )
        }
    }
}

@Composable
private fun StudioMiniStat(label: String, value: String, modifier: Modifier = Modifier, valueColor: Color = StudioText) {
    Column(modifier = modifier) {
        Text(label, color = StudioMuted, fontSize = 8.sp, lineHeight = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp)
        Text(value, color = valueColor, fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun StudioConnectPanel(
    state: ObdUiState,
    onRefreshDevices: () -> Unit,
    onScanBle: () -> Unit,
    onConnectDevice: (PairedDevice) -> Unit
) {
    StudioPanel(modifier = Modifier.width(440.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Adapter", color = StudioText, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            IconAction(
                icon = AppIcon.HUD,
                label = "Scan BLE",
                tint = StudioBlue,
                background = Color(0x22FFFFFF),
                size = 36.dp,
                iconSize = 17.dp,
                onClick = onScanBle
            )
            Spacer(Modifier.width(6.dp))
            IconAction(
                icon = AppIcon.SCAN,
                label = "Refresh paired devices",
                tint = StudioBlue,
                background = Color(0x22FFFFFF),
                size = 36.dp,
                iconSize = 17.dp,
                onClick = onRefreshDevices
            )
        }
        val devices = state.pairedDevices + state.bleDevices
        if (devices.isEmpty()) {
            Text(
                "No paired devices",
                color = StudioMuted,
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
        devices.forEach { device ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0x22FFFFFF))
                    .clickable { onConnectDevice(device) }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(device.name, color = StudioText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(device.address, color = StudioMuted, fontSize = 9.sp)
                }
                AppIconView(icon = AppIcon.PLAY, tint = StudioBlue, modifier = Modifier.size(16.dp))
            }
        }
    }
}
