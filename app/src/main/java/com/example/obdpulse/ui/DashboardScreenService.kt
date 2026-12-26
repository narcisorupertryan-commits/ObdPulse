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

@Composable
internal fun ServiceTab(state: ObdUiState, palette: Palette, actions: DashActions) {
    val t = state.telemetry
    val now = System.currentTimeMillis()
    var showOdometer by remember { mutableStateOf(false) }
    var confirmItem by remember { mutableStateOf<MaintenanceItem?>(null) }
    var rangeItem by remember { mutableStateOf<MaintenanceItem?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card(
            colors = CardDefaults.cardColors(containerColor = palette.card),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(modifier = Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TripStat("SPEED", "${speedValue(t.speedKmh, state.units)} ${speedUnit(state.units)}", palette, Modifier.weight(1f))
                TripStat(
                    "VOLTAGE",
                    if (t.batteryVoltage > 0.0) String.format(Locale.US, "%.1f V", t.batteryVoltage) else "--",
                    palette,
                    Modifier.weight(1f)
                )
                TripStat("COOLANT", "${tempValue(t.coolantTempC, state.units)} ${tempUnit(state.units)}", palette, Modifier.weight(1f))
            }
        }
        Card(
            colors = CardDefaults.cardColors(containerColor = palette.card),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("ODOMETER", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = palette.muted, letterSpacing = 0.4.sp)
                        Text(odometerText(state.odometerKm, state.units), fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = palette.text)
                        Text(
                            if (state.odometerManual) "Manual input" else "Auto input",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.blue
                        )
                    }
                    IconAction(
                        icon = AppIcon.EDIT,
                        label = "Edit odometer",
                        tint = palette.text,
                        background = palette.cardSoft,
                        size = 38.dp,
                        iconSize = 17.dp
                    ) { showOdometer = true }
                    SoftButton(
                        label = if (state.odometerManual) "Auto" else "Manual",
                        palette = palette,
                        contentColor = palette.blue,
                        onClick = { actions.setOdometerManual(!state.odometerManual) }
                    )
                }
                Text(
                    if (state.odometerManual) "You enter the odometer value. The app does not add distance."
                    else "The app adds distance while it is connected. You can edit the value at any time.",
                    fontSize = 11.sp,
                    color = palette.muted
                )
            }
        }
        Text(
            text = "Maintenance tracker",
            color = palette.text,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 2.dp)
        )
        Maintenance.items.forEach { item ->
            val record = state.maintenance[item.id] ?: return@forEach
            val entry = Maintenance.evaluate(item, record, state.odometerKm, now)
            MaintenanceCard(
                entry = entry,
                units = state.units,
                palette = palette,
                onDone = { confirmItem = item },
                onEditRange = { rangeItem = item }
            )
        }
    }
    confirmItem?.let { item ->
        AlertDialog(
            onDismissRequest = { confirmItem = null },
            title = { Text("Mark ${item.title} done?") },
            text = { Text("Last done is set to now, at ${maintenanceKmText(state.odometerKm, state.units)}.") },
            confirmButton = {
                TextButton(onClick = {
                    actions.markMaintenanceDone(item.id)
                    confirmItem = null
                }) {
                    Text("Mark done", color = palette.green, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmItem = null }) { Text("Cancel") }
            }
        )
    }
    rangeItem?.let { item ->
        MaintenanceRangeDialog(
            item = item,
            record = state.maintenance[item.id],
            units = state.units,
            palette = palette,
            onDismiss = { rangeItem = null },
            onSave = { km, days ->
                actions.setMaintenanceInterval(item.id, km, days)
                rangeItem = null
            }
        )
    }
    if (showOdometer) {
        OdometerDialog(
            state = state,
            palette = palette,
            onDismiss = { showOdometer = false },
            onSave = { km ->
                actions.setOdometer(km)
                showOdometer = false
            }
        )
    }
}

@Composable
internal fun MaintenanceCard(
    entry: MaintenanceEntry,
    units: UnitSystem,
    palette: Palette,
    onDone: () -> Unit,
    onEditRange: () -> Unit
) {
    val item = entry.item
    val statusColor = when (entry.status) {
        MaintenanceStatus.OK -> palette.green
        MaintenanceStatus.SOON -> palette.amber
        MaintenanceStatus.DUE -> palette.red
    }
    val statusLabel = when (entry.status) {
        MaintenanceStatus.OK -> "OK"
        MaintenanceStatus.SOON -> "DUE SOON"
        MaintenanceStatus.DUE -> "DUE NOW"
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = palette.card),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.cardSoft),
                contentAlignment = Alignment.Center
            ) {
                AppIconView(icon = maintenanceIcon(item.id), tint = statusColor, modifier = Modifier.size(20.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(item.title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = palette.text, modifier = Modifier.weight(1f))
                    Text(statusLabel, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = statusColor)
                }
                Text(maintenanceIntervalText(item, entry.record, units), fontSize = 11.sp, color = palette.muted)
                Text(maintenanceDetailText(entry, units), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = statusColor)
                Text(
                    if (entry.record.marked) "Last done ${formatServiceDate(entry.record.lastMs)}" else "Counts from ${formatServiceDate(entry.record.lastMs)}",
                    fontSize = 10.sp,
                    color = palette.muted
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconAction(
                    icon = AppIcon.EDIT,
                    label = "Set range for ${item.title}",
                    tint = palette.muted,
                    background = palette.cardSoft,
                    size = 38.dp,
                    iconSize = 16.dp,
                    onClick = onEditRange
                )
                IconAction(
                    icon = AppIcon.CHECK,
                    label = "Mark ${item.title} done",
                    tint = textOn(palette.blue),
                    background = palette.blue,
                    size = 38.dp,
                    iconSize = 18.dp,
                    onClick = onDone
                )
            }
        }
    }
}

@Composable
internal fun OdometerDialog(
    state: ObdUiState,
    palette: Palette,
    onDismiss: () -> Unit,
    onSave: (Double) -> Unit
) {
    val imperial = state.units == UnitSystem.IMPERIAL
    val shown = if (imperial) state.odometerKm * 0.621371 else state.odometerKm
    var text by remember { mutableStateOf(String.format(Locale.US, "%.1f", shown)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Odometer") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BorderlessField(
                    value = text,
                    onValueChange = { v -> text = v.filter { it.isDigit() || it == '.' }.take(9) },
                    label = if (imperial) "Distance (mi)" else "Distance (km)",
                    palette = palette
                )
                Text(
                    "Distance since the last service counts from this value.",
                    fontSize = 12.sp,
                    color = palette.muted
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val entered = text.toDoubleOrNull()
                if (entered != null) onSave(if (imperial) entered / 0.621371 else entered)
            }) {
                Text("Save", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
internal fun MaintenanceRangeDialog(
    item: MaintenanceItem,
    record: MaintenanceRecord?,
    units: UnitSystem,
    palette: Palette,
    onDismiss: () -> Unit,
    onSave: (Int?, Int?) -> Unit
) {
    val imperial = units == UnitSystem.IMPERIAL
    val effectiveKm = Maintenance.effectiveKm(item, record)
    val effectiveDays = Maintenance.effectiveDays(item, record)
    val shownKm = if (imperial) effectiveKm * 0.621371 else effectiveKm.toDouble()
    var kmText by remember {
        mutableStateOf(if (effectiveKm > 0) String.format(Locale.US, "%.0f", shownKm) else "")
    }
    var daysText by remember { mutableStateOf(if (effectiveDays > 0) effectiveDays.toString() else "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${item.title} range") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BorderlessField(
                    value = kmText,
                    onValueChange = { v -> kmText = v.filter { it.isDigit() }.take(7) },
                    label = if (imperial) "Replace every (mi)" else "Replace every (km)",
                    palette = palette
                )
                BorderlessField(
                    value = daysText,
                    onValueChange = { v -> daysText = v.filter { it.isDigit() }.take(5) },
                    label = "Or every (days)",
                    palette = palette
                )
                Text(
                    "Clear a field to use the default: ${maintenanceKmText(item.intervalKm.toDouble(), units)} or ${item.intervalDays} days.",
                    fontSize = 12.sp,
                    color = palette.muted
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val enteredKm = kmText.toIntOrNull()
                val km = when {
                    enteredKm == null || enteredKm <= 0 -> null
                    imperial -> Math.round(enteredKm / 0.621371).toInt()
                    else -> enteredKm
                }
                val days = daysText.toIntOrNull()?.takeIf { it > 0 }
                onSave(km, days)
            }) {
                Text("Save", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

internal fun maintenanceIcon(id: String): AppIcon = when (id) {
    "oil" -> AppIcon.OIL
    "tires" -> AppIcon.STEERING
    "air_filter" -> AppIcon.DPF
    "brakes" -> AppIcon.BRAKE
    "coolant" -> AppIcon.THERMO
    else -> AppIcon.SERVICE
}

internal fun maintenanceKmText(km: Double, units: UnitSystem): String =
    if (units == UnitSystem.IMPERIAL) {
        String.format(Locale.US, "%,.0f mi", km * 0.621371)
    } else {
        String.format(Locale.US, "%,.0f km", km)
    }

internal fun maintenanceIntervalText(item: MaintenanceItem, record: MaintenanceRecord?, units: UnitSystem): String {
    val km = Maintenance.effectiveKm(item, record)
    val days = Maintenance.effectiveDays(item, record)
    val parts = mutableListOf<String>()
    if (km > 0) parts += maintenanceKmText(km.toDouble(), units)
    if (days > 0) {
        val months = Math.round(days / 30.0).toInt()
        parts += when {
            months >= 24 -> "${months / 12} years"
            months >= 12 -> "1 year"
            else -> "$months months"
        }
    }
    return "Every " + parts.joinToString(" / ")
}

internal fun odometerText(km: Double, units: UnitSystem): String =
    if (units == UnitSystem.IMPERIAL) {
        String.format(Locale.US, "%,.1f mi", km * 0.621371)
    } else {
        String.format(Locale.US, "%,.1f km", km)
    }

internal fun maintenanceDetailText(entry: MaintenanceEntry, units: UnitSystem): String {
    val parts = mutableListOf<String>()
    val km = entry.kmLeft
    val days = entry.daysLeft
    if (km != null) {
        val text = maintenanceKmText(Math.abs(km), units)
        parts += if (km <= 0.0) "$text over" else "$text left"
    }
    if (days != null) {
        parts += when {
            days <= 0 -> "${-days} days over"
            days == 1 -> "1 day left"
            else -> "$days days left"
        }
    }
    return if (parts.isEmpty()) "No interval set" else parts.joinToString(" · ")
}

internal fun formatServiceDate(ms: Long): String =
    SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(ms))

@Composable
internal fun ToolsTab(state: ObdUiState, palette: Palette, actions: DashActions) {
    val connected = state.connectionState == ConnectionState.CONNECTED
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ToolCard(palette, AppIcon.BATTERY, "Battery test") {
            state.batteryTest?.let { r ->
                if (r.samples > 0) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        TripStat("AVERAGE", String.format(Locale.US, "%.1f V", r.avgV), palette, Modifier.weight(1f))
                        TripStat("MIN", String.format(Locale.US, "%.1f V", r.minV), palette, Modifier.weight(1f))
                        TripStat("MAX", String.format(Locale.US, "%.1f V", r.maxV), palette, Modifier.weight(1f))
                        TripStat("SAMPLES", r.samples.toString(), palette, Modifier.weight(1f))
                    }
                }
                Text(
                    r.verdict,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = when {
                        r.avgV >= 13.2 -> palette.green
                        r.avgV >= 12.4 -> palette.blue
                        else -> palette.red
                    }
                )
            }
            WideIconAction(
                icon = AppIcon.BATTERY,
                label = if (state.batteryTestRunning) "Battery test running" else "Run battery test",
                tint = textOn(palette.blue),
                background = palette.blue,
                enabled = connected && !state.batteryTestRunning,
                modifier = Modifier.fillMaxWidth(),
                onClick = actions.runBatteryTest
            )
        }

        ToolCard(palette, AppIcon.TRIPS, "0-100 km/h test") {
            val test = state.accelTest
            if (test != null) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    TripStat("ELAPSED", String.format(Locale.US, "%.2f s", test.elapsedSec), palette, Modifier.weight(1f))
                    TripStat("RESULT", test.resultSec?.let { String.format(Locale.US, "%.2f s", it) } ?: "--", palette, Modifier.weight(1f), palette.green)
                    TripStat("BEST", test.bestSec?.let { String.format(Locale.US, "%.2f s", it) } ?: "--", palette, Modifier.weight(1f))
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WideIconAction(
                    icon = AppIcon.PLAY,
                    label = "Start 0-100 km/h test",
                    tint = textOn(palette.blue),
                    background = palette.blue,
                    enabled = connected && test?.armed != true && test?.running != true,
                    modifier = Modifier.weight(1f),
                    onClick = actions.armAccelTest
                )
                if (test != null) {
                    IconAction(
                        icon = AppIcon.CLOSE,
                        label = "Reset acceleration test",
                        tint = palette.text,
                        background = palette.cardSoft,
                        onClick = actions.cancelAccelTest
                    )
                }
            }
        }

        ToolCard(palette, AppIcon.HUD, "HUD") {
            WideIconAction(
                icon = AppIcon.HUD,
                label = "Open HUD",
                tint = textOn(palette.green),
                background = palette.green,
                enabled = connected,
                modifier = Modifier.fillMaxWidth(),
                onClick = actions.openHud
            )
        }
    }
}

@Composable
internal fun ToolCard(palette: Palette, icon: AppIcon, title: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(palette.card)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppIconView(icon = icon, tint = palette.muted, modifier = Modifier.size(18.dp))
            Text(title.uppercase(), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.muted)
        }
        content()
    }
}

@Composable
internal fun TripsTab(state: ObdUiState, palette: Palette, actions: DashActions) {
    var showFuelPrice by remember { mutableStateOf(false) }
    if (showFuelPrice) {
        FuelPriceDialog(
            state = state,
            palette = palette,
            onDismiss = { showFuelPrice = false },
            onSave = { price, currency ->
                actions.setFuelPrice(price)
                actions.setCurrency(currency)
                showFuelPrice = false
            }
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TripControls(state, palette, actions) { showFuelPrice = true }
        TrendCard(state, palette, actions.selectMetric)
        HistoryCard(state, palette, actions.clearHistory)
    }
}

@Composable
internal fun SettingsTab(state: ObdUiState, palette: Palette, actions: DashActions) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            SmallToggle("Alerts: ${if (state.alertsEnabled) "On" else "Off"}", actions.toggleAlerts)
            SmallToggle("Units: ${if (state.units == UnitSystem.METRIC) "Metric" else "Imperial"}", actions.toggleUnits)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            SoftButton(label = "Display & background", palette = palette, modifier = Modifier.weight(1f), onClick = actions.openDisplay)
            SoftButton(label = "Customize details", palette = palette, modifier = Modifier.weight(1f), onClick = actions.openCustomize)
        }
        SoftButton(label = "Refresh paired devices", palette = palette, modifier = Modifier.fillMaxWidth(), onClick = actions.refreshDevices)
        if (state.connectionState != ConnectionState.DISCONNECTED) {
            SoftButton(label = "Disconnect adapter", palette = palette, modifier = Modifier.fillMaxWidth(), contentColor = palette.red, onClick = actions.disconnect)
        }
        SoftButton(label = "Lock app", palette = palette, modifier = Modifier.fillMaxWidth(), onClick = actions.lock)
    }
}

@Composable
internal fun DashboardDisplayDialog(
    state: ObdUiState,
    palette: Palette,
    onSetTheme: (ThemeMode) -> Unit,
    onSetBackground: (DashboardBackground) -> Unit,
    onSetBackgroundScrim: (Float) -> Unit,
    onPickPhoto: () -> Unit,
    onRemovePhoto: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Dashboard display") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("THEME", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = palette.muted)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        ChoiceChip(themeLabel(mode), mode == state.themeMode, palette) { onSetTheme(mode) }
                    }
                }
                Text("BACKGROUND", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = palette.muted)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DashboardBackground.entries
                        .filter { it != DashboardBackground.PHOTO }
                        .forEach { option ->
                            ChoiceChip(option.label, option == state.background, palette) { onSetBackground(option) }
                        }
                    if (state.backgroundPhotoPath != null) {
                        ChoiceChip(
                            DashboardBackground.PHOTO.label,
                            state.background == DashboardBackground.PHOTO,
                            palette
                        ) { onSetBackground(DashboardBackground.PHOTO) }
                    }
                }
                Text(
                    "BLEND ${(state.backgroundScrim * 100).toInt()}%",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.muted
                )
                Slider(
                    value = state.backgroundScrim,
                    onValueChange = onSetBackgroundScrim,
                    valueRange = 0f..0.9f,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SoftButton(
                        label = if (state.backgroundPhotoPath == null) "Import photo" else "Change photo",
                        palette = palette,
                        onClick = onPickPhoto
                    )
                    if (state.backgroundPhotoPath != null) {
                        SoftButton(
                            label = "Remove photo",
                            palette = palette,
                            contentColor = palette.red,
                            onClick = onRemovePhoto
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done", fontWeight = FontWeight.Bold) }
        }
    )
}

@Composable
internal fun ChoiceChip(label: String, selected: Boolean, palette: Palette, onClick: () -> Unit) {
    val bg = if (selected) palette.blue else palette.cardSoft
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(
            label,
            color = if (selected) textOn(bg) else palette.text,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
internal fun CustomizeDetailsDialog(
    selected: List<DetailMetric>,
    palette: Palette,
    onToggle: (DetailMetric) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Live details") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                DetailMetric.entries.forEach { metric ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggle(metric) }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = metric in selected, onCheckedChange = null)
                        Text(metric.label, fontSize = 14.sp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done", fontWeight = FontWeight.Bold) }
        }
    )
}

internal fun openCodeSearch(context: Context, code: String) {
    runCatching {
        val query = Uri.encode("$code OBD-II fault code meaning causes repair")
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=$query"))
        context.startActivity(intent)
    }
}

internal fun shareFile(context: Context, path: String) {
    runCatching {
        val file = File(path)
        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
        val mime = if (file.name.endsWith(".csv", ignoreCase = true)) "text/csv" else "text/plain"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, file.name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share ${file.name}"))
    }
}

@Composable
internal fun SmallToggle(label: String, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
        modifier = Modifier.height(30.dp)
    ) {
        Text(label, fontSize = 12.sp)
    }
}

@Composable
internal fun DeviceCard(device: PairedDevice, palette: Palette, onClick: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = palette.card),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(device.name, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = palette.text)
                Text(device.address, fontSize = 11.sp, color = palette.muted)
            }
            if (device.isBle) {
                Text("BLE", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = palette.blue)
            }
        }
    }
}

@Composable
internal fun ErrorBanner(state: ObdUiState, palette: Palette) {
    val scanError = state.scanError
    if (state.connectionState != ConnectionState.ERROR && scanError == null) return
    Card(
        colors = CardDefaults.cardColors(containerColor = palette.alertCard),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .background(palette.red, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text("!", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("ERROR", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = palette.red)
                Text(
                    text = scanError ?: state.statusMessage,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.text
                )
            }
        }
    }
}

@Composable
internal fun AlertBanner(state: ObdUiState, palette: Palette) {
    val live = state.currentAlert
    val dueTitles = mutableListOf<String>()
    val soonTitles = mutableListOf<String>()
    if (live == null) {
        val now = System.currentTimeMillis()
        Maintenance.items.forEach { item ->
            val record = state.maintenance[item.id] ?: return@forEach
            val entry = Maintenance.evaluate(item, record, state.odometerKm, now)
            when (entry.status) {
                MaintenanceStatus.DUE -> dueTitles += "${item.title} (${maintenanceDetailText(entry, state.units)})"
                MaintenanceStatus.SOON -> soonTitles += "${item.title} (${maintenanceDetailText(entry, state.units)})"
                MaintenanceStatus.OK -> Unit
            }
        }
    }
    val text = live ?: when {
        dueTitles.isNotEmpty() -> "Service due: ${dueTitles.joinToString(", ")}"
        soonTitles.isNotEmpty() -> "Service soon: ${soonTitles.joinToString(", ")}"
        else -> null
    }
    if (text == null) return
    val labelColor = if (live != null || dueTitles.isNotEmpty()) palette.red else palette.amber
    Card(
        colors = CardDefaults.cardColors(containerColor = palette.alertCard),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (live != null) "ALERT" else "SERVICE", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = labelColor)
            Spacer(Modifier.width(8.dp))
            Text(text, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = palette.text, modifier = Modifier.weight(1f))
            if (live != null && !state.alertsEnabled) {
                AppIconView(icon = AppIcon.CLOSE, tint = palette.muted, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
internal fun TripControls(state: ObdUiState, palette: Palette, actions: DashActions, onEditFuelPrice: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Button(
            onClick = actions.toggleRecording,
            enabled = state.connectionState == ConnectionState.CONNECTED,
            colors = if (state.isRecording) {
                ButtonDefaults.buttonColors(containerColor = palette.red)
            } else {
                ButtonDefaults.buttonColors()
            },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = if (state.isRecording) "Stop (${state.tripSamples})" else "Record trip",
                fontWeight = FontWeight.Bold
            )
        }
        SoftButton(
            label = "Share CSV",
            palette = palette,
            enabled = state.tripFilePath != null && !state.isRecording,
            onClick = actions.shareCsv
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        SoftButton(
            label = "Share report",
            palette = palette,
            modifier = Modifier.weight(1f),
            enabled = state.connectionState == ConnectionState.CONNECTED || state.adapterInfo != null,
            onClick = actions.shareReport
        )
        SoftButton(
            label = "Reset trip",
            palette = palette,
            modifier = Modifier.weight(1f),
            enabled = state.tripStats != null,
            onClick = actions.resetTrip
        )
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = palette.card),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("FUEL PRICE", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = palette.muted)
                Text(
                    "${money(state.currencySymbol, state.fuelPricePerL)} per litre",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.text
                )
            }
            IconAction(
                icon = AppIcon.EDIT,
                label = "Edit fuel price",
                tint = palette.blue,
                background = palette.cardSoft,
                size = 36.dp,
                iconSize = 16.dp,
                onClick = onEditFuelPrice
            )
        }
    }

    val stats = state.tripStats
    Card(
        colors = CardDefaults.cardColors(containerColor = palette.card),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (state.connectionState == ConnectionState.CONNECTED) "CURRENT TRIP" else "LAST TRIP",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.muted,
                    modifier = Modifier.weight(1f)
                )
                if (state.isRecording) {
                    Text(
                        "REC",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = palette.red,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(palette.red.copy(alpha = 0.14f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            if (stats == null) {
                Text("No trip data", fontSize = 12.sp, color = palette.muted)
            } else {
                val imperial = state.units == UnitSystem.IMPERIAL
                val dist = if (imperial) String.format(Locale.US, "%.1f mi", stats.distanceKm * 0.621371) else String.format(Locale.US, "%.1f km", stats.distanceKm)
                Row(modifier = Modifier.fillMaxWidth()) {
                    TripStat("DISTANCE", dist, palette, Modifier.weight(1f))
                    TripStat("AVG SPEED", "${speedValue(stats.avgSpeedKmh, state.units)} ${speedUnit(state.units)}", palette, Modifier.weight(1f))
                    TripStat("MAX SPEED", "${speedValue(stats.maxSpeedKmh, state.units)} ${speedUnit(state.units)}", palette, Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth()) {
                    val fuelUsed = if (imperial) String.format(Locale.US, "%.2f gal", stats.liters * 0.264172) else String.format(Locale.US, "%.2f L", stats.liters)
                    TripStat("FUEL USED", fuelUsed, palette, Modifier.weight(1f))
                    TripStat("AVG FUEL USE", "${fuelValue(stats.avgL100Km, state.units)} ${fuelUnit(state.units)}", palette, Modifier.weight(1f))
                    TripStat("EST. COST", money(state.currencySymbol, tripCost(stats, state.fuelPricePerL)), palette, Modifier.weight(1f), palette.green)
                }
                Text("Time ${formatDuration(stats.durationSec)} · ${stats.samples} samples", fontSize = 11.sp, color = palette.muted)
            }
        }
    }
}

@Composable
internal fun TripStat(label: String, value: String, palette: Palette, modifier: Modifier = Modifier, valueColor: Color = palette.text) {
    Column(modifier = modifier) {
        Text(label, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, color = palette.muted, letterSpacing = 0.4.sp)
        Text(value, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = valueColor, maxLines = 1)
    }
}

@Composable
internal fun FuelPriceDialog(
    state: ObdUiState,
    palette: Palette,
    onDismiss: () -> Unit,
    onSave: (Double, String) -> Unit
) {
    var priceText by remember { mutableStateOf(String.format(Locale.US, "%.2f", state.fuelPricePerL)) }
    var currency by remember { mutableStateOf(state.currencySymbol) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Fuel price") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BorderlessField(
                    value = priceText,
                    onValueChange = { v -> priceText = v.filter { it.isDigit() || it == '.' || it == ',' }.replace(',', '.').take(6) },
                    label = "Price per litre",
                    palette = palette
                )
                BorderlessField(
                    value = currency,
                    onValueChange = { currency = it.take(3) },
                    label = "Currency symbol",
                    palette = palette
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val price = priceText.toDoubleOrNull() ?: state.fuelPricePerL
                onSave(price, currency)
            }) {
                Text("Save", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
internal fun TrendCard(state: ObdUiState, palette: Palette, onSelectMetric: (ChartMetric) -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = palette.card),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text("TREND (last 60 s)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.muted)
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                ChartMetric.entries.forEach { metric ->
                    val selected = metric == state.chartMetric
                    TextButton(
                        onClick = { onSelectMetric(metric) },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        modifier = Modifier.height(28.dp)
                    ) {
                        Text(
                            text = metricLabel(metric),
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            color = if (selected) palette.blue else palette.muted
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            val points = state.chartPoints.map { chartDisplayValue(it, state.chartMetric, state.units) }
            if (points.size < 2) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(90.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("No samples", fontSize = 12.sp, color = palette.muted)
                }
            } else {
                val minV = points.minOrNull() ?: 0f
                val maxV = points.maxOrNull() ?: 0f
                val span = (maxV - minV).let { if (it < 0.001f) 1f else it }
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(90.dp)
                ) {
                    val w = size.width
                    val h = size.height
                    val path = Path()
                    points.forEachIndexed { i, v ->
                        val x = if (points.size <= 1) 0f else w * i / (points.size - 1)
                        val y = h - ((v - minV) / span) * h
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(path, color = palette.blue, style = Stroke(width = 3f, cap = StrokeCap.Round))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("min ${fmtChart(minV)}", fontSize = 11.sp, color = palette.muted)
                    Text("max ${fmtChart(maxV)} ${chartUnit(state.chartMetric, state.units)}", fontSize = 11.sp, color = palette.muted)
                }
            }
        }
    }
}

@Composable
internal fun HistoryCard(state: ObdUiState, palette: Palette, onClearHistory: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = palette.card),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("CODE HISTORY", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.muted, modifier = Modifier.weight(1f))
                if (state.dtcHistory.isNotEmpty()) {
                    TextButton(
                        onClick = onClearHistory,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        modifier = Modifier.height(28.dp)
                    ) {
                        Text("Clear", fontSize = 11.sp)
                    }
                }
            }
            if (state.dtcHistory.isEmpty()) {
                Text("No history", fontSize = 12.sp, color = palette.muted)
            } else {
                val formatter = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }
                state.dtcHistory.takeLast(12).reversed().forEach { entry ->
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = formatter.format(Date(entry.timestampMs)),
                            fontSize = 12.sp,
                            color = palette.muted,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${entry.code} · ${entry.kind}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = when (entry.kind) {
                                "Cleared" -> palette.green
                                "Pending" -> palette.amber
                                else -> palette.red
                            }
                        )
                    }
                }
            }
        }
    }
}

/** Soft filled button with no outline. */
@Composable
internal fun SoftButton(
    label: String,
    palette: Palette,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentColor: Color = palette.text,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(palette.cardSoft.copy(alpha = if (enabled) 1f else 0.45f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (enabled) contentColor else palette.muted,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

/** Filled text field with no outline. */
@Composable
internal fun BorderlessField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    palette: Palette
) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = palette.cardSoft,
            unfocusedContainerColor = palette.cardSoft,
            disabledContainerColor = palette.cardSoft,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
            cursorColor = palette.blue,
            focusedLabelColor = palette.blue,
            unfocusedLabelColor = palette.muted,
            focusedTextColor = palette.text,
            unfocusedTextColor = palette.text
        ),
        modifier = Modifier.fillMaxWidth()
    )
}

/**
 * Round arc gauge. The arc runs 270 degrees from lower left to lower right.
 * An optional warning zone marks the redline.
 */
@Composable
internal fun ArcGauge(
    value: Float,
    max: Float,
    label: String,
    valueText: String,
    unit: String,
    accent: Color,
    track: Color,
    muted: Color,
    modifier: Modifier = Modifier,
    warningStart: Float? = null,
    warningColor: Color = Color(0xFFF87171)
) {
    val fraction = if (max <= 0f) 0f else (value / max).coerceIn(0f, 1f)
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val d = minOf(size.width, size.height)
            val stroke = d * 0.075f
            val inset = stroke / 2f + d * 0.04f
            val arcD = (d - inset * 2f).coerceAtLeast(1f)
            val left = (size.width - arcD) / 2f
            val top = (size.height - arcD) / 2f
            val start = 135f
            val sweep = 270f
            drawArc(track, start, sweep, false, Offset(left, top), Size(arcD, arcD), style = Stroke(stroke, cap = StrokeCap.Round))
            warningStart?.let { w ->
                val wf = (w / max).coerceIn(0f, 1f)
                drawArc(
                    warningColor.copy(alpha = 0.55f),
                    start + sweep * wf,
                    sweep * (1f - wf),
                    false,
                    Offset(left, top),
                    Size(arcD, arcD),
                    style = Stroke(stroke * 0.45f, cap = StrokeCap.Round)
                )
            }
            if (fraction > 0.002f) {
                drawArc(accent, start, sweep * fraction, false, Offset(left, top), Size(arcD, arcD), style = Stroke(stroke, cap = StrokeCap.Round))
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, color = muted, fontSize = 9.sp, lineHeight = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, maxLines = 1)
            Text(valueText, color = accent, fontSize = 30.sp, lineHeight = 32.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            Text(unit, color = muted, fontSize = 10.sp, lineHeight = 12.sp, maxLines = 1)
        }
    }
}

@Composable
internal fun StatusChip(
    label: String,
    value: String,
    unit: String,
    accent: Color,
    palette: Palette,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(palette.cardSoft)
            .padding(horizontal = 10.dp, vertical = 7.dp)
    ) {
        Text(label, color = palette.muted, fontSize = 8.sp, lineHeight = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp, maxLines = 1)
        Text(value, color = accent, fontSize = 16.sp, lineHeight = 19.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        Text(unit, color = palette.muted, fontSize = 8.sp, lineHeight = 10.sp, maxLines = 1)
    }
}

/** Full-screen HUD. Large speed, gear and engine data on a black screen. */
@Composable
internal fun HudScreen(state: ObdUiState, onClose: () -> Unit) {
    val palette = DarkPalette
    val t = state.telemetry
    val units = state.units
    val hudLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(onClick = onClose)
            .semantics { contentDescription = "HUD screen" }
            .padding(18.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("SPEED ${speedUnit(units)}", color = palette.muted, fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                    Text(
                        speedValue(t.speedKmh, units).toString(),
                        color = Color.White,
                        fontSize = 108.sp,
                        lineHeight = 110.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("GEAR", color = palette.muted, fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                    AnimatedContent(
                        targetState = gearLabel(t.gear),
                        transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) },
                        label = "hudGear"
                    ) { gear ->
                        Text(gear, color = palette.blue, fontSize = 84.sp, lineHeight = 88.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
            if (hudLandscape) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    HudStat("RPM", t.rpm.toString(), if (t.rpm > EngineLimits.WARN_RPM) palette.red else Color.White)
                    HudStat("COOLANT", "${tempValue(t.coolantTempC, units)} ${tempUnit(units)}", Color.White)
                    HudStat("TRANS", transTempText(t.transTempC, units), Color.White)
                    HudStat("FUEL", "${fuelValue(t.consumptionL100, units)} ${fuelUnit(units)}", palette.blue)
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        HudStat("RPM", t.rpm.toString(), if (t.rpm > EngineLimits.WARN_RPM) palette.red else Color.White)
                        HudStat("COOLANT", "${tempValue(t.coolantTempC, units)} ${tempUnit(units)}", Color.White)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        HudStat("TRANS", transTempText(t.transTempC, units), Color.White)
                        HudStat("FUEL", "${fuelValue(t.consumptionL100, units)} ${fuelUnit(units)}", palette.blue)
                    }
                }
            }
            Text(
                "TAP TO EXIT",
                color = palette.muted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.5.sp
            )
        }
    }
}

@Composable
internal fun HudStat(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = DarkPalette.muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp, maxLines = 1)
        Text(value, color = color, fontSize = 26.sp, lineHeight = 30.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
    }
}

internal fun speedValue(kmh: Int, units: UnitSystem): Int =
    if (units == UnitSystem.IMPERIAL) Math.round(kmh * 0.621371).toInt() else kmh

internal fun speedUnit(units: UnitSystem): String = if (units == UnitSystem.IMPERIAL) "mph" else "km/h"

internal fun tempValue(c: Int, units: UnitSystem): Int =
    if (units == UnitSystem.IMPERIAL) Math.round(c * 9.0 / 5.0 + 32.0).toInt() else c

internal fun tempUnit(units: UnitSystem): String = if (units == UnitSystem.IMPERIAL) "°F" else "°C"

internal fun fuelValue(l100: Double?, units: UnitSystem): String {
    if (l100 == null || l100 <= 0.0) return "--"
    return if (units == UnitSystem.IMPERIAL) String.format(Locale.US, "%.1f", 235.215 / l100) else String.format(Locale.US, "%.1f", l100)
}

internal fun fuelUnit(units: UnitSystem): String = if (units == UnitSystem.IMPERIAL) "mpg" else "L/100 km"

internal fun chartDisplayValue(raw: Float, metric: ChartMetric, units: UnitSystem): Float = when (metric) {
    ChartMetric.SPEED -> if (units == UnitSystem.IMPERIAL) raw * 0.621371f else raw
    ChartMetric.COOLANT -> if (units == UnitSystem.IMPERIAL) raw * 9f / 5f + 32f else raw
    else -> raw
}

internal fun chartUnit(metric: ChartMetric, units: UnitSystem): String = when (metric) {
    ChartMetric.RPM -> "rpm"
    ChartMetric.SPEED -> speedUnit(units)
    ChartMetric.COOLANT -> tempUnit(units)
    ChartMetric.VOLTAGE -> "V"
}

internal fun metricLabel(metric: ChartMetric): String = when (metric) {
    ChartMetric.RPM -> "RPM"
    ChartMetric.SPEED -> "Speed"
    ChartMetric.COOLANT -> "Coolant"
    ChartMetric.VOLTAGE -> "Voltage"
}

internal fun fmtChart(v: Float): String = String.format(Locale.US, "%.1f", v)

internal fun themeLabel(mode: ThemeMode): String = when (mode) {
    ThemeMode.AUTO -> "Auto"
    ThemeMode.LIGHT -> "Light"
    ThemeMode.DARK -> "Dark"
}

/** Text colour that stays readable on a filled accent colour. */
internal fun textOn(color: Color): Color = if (color == Color(0xFF0369A1)) Color.White else Color(0xFF07131B)

internal fun gearLabel(gear: Int): String = if (gear <= 0) "N" else gear.toString()

internal fun transTempText(c: Int?, units: UnitSystem): String =
    if (c == null) "--" else "${tempValue(c, units)} ${tempUnit(units)}"

internal fun tripCost(stats: TripStats, pricePerLitre: Double): Double = stats.liters * pricePerLitre

internal fun money(currency: String, value: Double): String = currency + String.format(Locale.US, "%.2f", value)

internal fun formatDuration(seconds: Int): String =
    if (seconds >= 3600) String.format(Locale.US, "%dh %02dm", seconds / 3600, (seconds % 3600) / 60)
    else String.format(Locale.US, "%dm %02ds", seconds / 60, seconds % 60)
