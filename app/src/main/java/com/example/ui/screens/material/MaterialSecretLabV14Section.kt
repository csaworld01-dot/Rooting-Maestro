package com.example.ui.screens.material

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.DisplaySettings
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AppCompatSeverity
import com.example.data.model.IntegrityVerdict
import com.example.data.model.SecretLabState
import com.example.data.model.SecretLabToolId
import com.example.data.model.StaticFindingSeverity
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SecretLabV14Callbacks(
    val onSelectTool: (SecretLabToolId) -> Unit,
    val onRunStorage: () -> Unit,
    val onRunAppCompat: (Boolean) -> Unit,
    val onCaptureBatteryOnce: () -> Unit,
    val onToggleBatteryRec: () -> Unit,
    val onCaptureThermalOnce: () -> Unit,
    val onToggleThermalRec: () -> Unit,
    val onRecapturePermBaseline: () -> Unit,
    val onCheckPermChanges: () -> Unit,
    val onRunProcessObserver: () -> Unit,
    val onRunNetworkLab: (Boolean) -> Unit,
    val onRunDisplayInspector: () -> Unit,
    val onPickBackupToVerify: () -> Unit,
    val onPickModuleToInspect: () -> Unit
)

@Composable
fun MaterialSecretLabV14Section(
    lab: SecretLabState,
    callbacks: SecretLabV14Callbacks,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("secret_lab_v14_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "v1.4a Lab Diagnostics",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "10 read-only & non-destructive utilities",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "10 TOOLS",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SecretLabToolId.entries.forEach { tool ->
                        FilterChip(
                            selected = lab.selectedTool == tool,
                            onClick = { callbacks.onSelectTool(tool) },
                            label = {
                                Text(
                                    text = tool.shortTitle,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = toolIcon(tool),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            modifier = Modifier.testTag("lab_v14_chip_${tool.name.lowercase()}")
                        )
                    }
                }

                lab.lastError?.let { err ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        }

        val isBusy = lab.busyTool == lab.selectedTool
        when (lab.selectedTool) {
            SecretLabToolId.STORAGE_ANALYZER -> StorageLabCard(lab, isBusy, callbacks.onRunStorage)
            SecretLabToolId.APP_COMPAT_MATRIX -> AppCompatLabCard(lab, isBusy, callbacks.onRunAppCompat)
            SecretLabToolId.BATTERY_HISTORY -> BatteryHistoryLabCard(lab, isBusy, callbacks.onCaptureBatteryOnce, callbacks.onToggleBatteryRec)
            SecretLabToolId.THERMAL_HISTORY -> ThermalHistoryLabCard(lab, isBusy, callbacks.onCaptureThermalOnce, callbacks.onToggleThermalRec)
            SecretLabToolId.PERMISSION_MONITOR -> PermissionMonitorLabCard(lab, isBusy, callbacks.onRecapturePermBaseline, callbacks.onCheckPermChanges)
            SecretLabToolId.PROCESS_OBSERVER -> ProcessObserverLabCard(lab, isBusy, callbacks.onRunProcessObserver)
            SecretLabToolId.NETWORK_LAB -> NetworkLabCard(lab, isBusy, callbacks.onRunNetworkLab)
            SecretLabToolId.DISPLAY_INSPECTOR -> DisplayInspectorLabCard(lab, isBusy, callbacks.onRunDisplayInspector)
            SecretLabToolId.BACKUP_VERIFIER -> BackupVerifierLabCard(lab, isBusy, callbacks.onPickBackupToVerify)
            SecretLabToolId.MODULE_INSPECTOR -> ModuleInspectorLabCard(lab, isBusy, callbacks.onPickModuleToInspect)
        }
    }
}

private fun toolIcon(tool: SecretLabToolId): ImageVector = when (tool) {
    SecretLabToolId.STORAGE_ANALYZER -> Icons.Filled.Storage
    SecretLabToolId.APP_COMPAT_MATRIX -> Icons.Filled.Apps
    SecretLabToolId.BATTERY_HISTORY -> Icons.Filled.BatteryChargingFull
    SecretLabToolId.THERMAL_HISTORY -> Icons.Filled.Thermostat
    SecretLabToolId.PERMISSION_MONITOR -> Icons.Filled.Security
    SecretLabToolId.PROCESS_OBSERVER -> Icons.Filled.Memory
    SecretLabToolId.NETWORK_LAB -> Icons.Filled.NetworkCheck
    SecretLabToolId.DISPLAY_INSPECTOR -> Icons.Filled.DisplaySettings
    SecretLabToolId.BACKUP_VERIFIER -> Icons.Filled.VerifiedUser
    SecretLabToolId.MODULE_INSPECTOR -> Icons.Filled.Inventory2
}

@Composable
private fun LabToolShell(
    title: String,
    subtitle: String,
    icon: ImageVector,
    isBusy: Boolean,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (isBusy) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            }
            content()
        }
    }
}

@Composable
private fun StorageLabCard(lab: SecretLabState, busy: Boolean, onRun: () -> Unit) {
    LabToolShell(
        title = "Storage Analyzer",
        subtitle = "Read-only scan of app & accessible storage. Never deletes files.",
        icon = Icons.Filled.Storage,
        isBusy = busy
    ) {
        Button(
            onClick = onRun,
            enabled = !busy,
            modifier = Modifier.fillMaxWidth().testTag("lab_storage_run")
        ) { Text(if (busy) "Analyzing..." else "Analyze Storage") }

        val r = lab.storageReport ?: return@LabToolShell
        val b = r.base
        Text(
            text = "Device free: ${formatLabBytes(b.availableBytes)} / ${formatLabBytes(b.totalBytes)}  •  Scanned: ${formatLabBytes(b.scannedBytes)}",
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily)
        )
        r.categoryPercentages.entries.sortedByDescending { it.value }.forEach { (cat, pct) ->
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(cat, style = MaterialTheme.typography.bodySmall)
                    Text(String.format(Locale.US, "%.1f%%", pct), style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily))
                }
                LinearProgressIndicator(progress = { (pct / 100f).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
            }
        }
        if (b.largeFiles.isNotEmpty()) {
            HorizontalDivider()
            Text("Largest Files (${b.largeFiles.size})", style = MaterialTheme.typography.labelLarge)
            b.largeFiles.take(8).forEach { f ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(f.name, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    Text(formatLabBytes(f.sizeBytes), style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily))
                }
            }
        }
        if (r.largeDirectoryHints.isNotEmpty()) {
            Text(
                text = "Top dirs: ${r.largeDirectoryHints.take(4).joinToString(" • ") { "${it.first}: ${formatLabBytes(it.second)}" }}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AppCompatLabCard(lab: SecretLabState, busy: Boolean, onRun: (Boolean) -> Unit) {
    var includeSystem by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf<AppCompatSeverity?>(null) }
    LabToolShell(
        title = "App Compatibility Matrix",
        subtitle = "Checks minSdk, targetSdk, ABIs, and debuggable flags.",
        icon = Icons.Filled.Apps,
        isBusy = busy
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = includeSystem,
                onClick = { includeSystem = !includeSystem },
                label = { Text("Include System") }
            )
            Button(
                onClick = { onRun(includeSystem) },
                enabled = !busy,
                modifier = Modifier.weight(1f).testTag("lab_compat_run")
            ) { Text("Scan Apps") }
        }
        val r = lab.appCompatReport ?: return@LabToolShell
        Text(
            text = "Device API ${r.deviceSdk} (${r.deviceAbis.firstOrNull() ?: "?"})  •  OK ${r.okCount}  WARN ${r.warningCount}  INCOMPAT ${r.incompatibleCount}",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            FilterChip(selected = filter == null, onClick = { filter = null }, label = { Text("All (${r.entries.size})") })
            FilterChip(selected = filter == AppCompatSeverity.INCOMPATIBLE, onClick = { filter = AppCompatSeverity.INCOMPATIBLE }, label = { Text("Incompat (${r.incompatibleCount})") })
            FilterChip(selected = filter == AppCompatSeverity.WARNING, onClick = { filter = AppCompatSeverity.WARNING }, label = { Text("Warn (${r.warningCount})") })
            FilterChip(selected = filter == AppCompatSeverity.OK, onClick = { filter = AppCompatSeverity.OK }, label = { Text("OK (${r.okCount})") })
        }
        val shown = r.entries.filter { filter == null || it.severity == filter }.take(25)
        shown.forEach { app ->
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(app.appLabel, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text(
                            text = app.severity.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
                            color = when (app.severity) {
                                AppCompatSeverity.INCOMPATIBLE -> MaterialTheme.colorScheme.error
                                AppCompatSeverity.WARNING -> MaterialTheme.colorScheme.tertiary
                                AppCompatSeverity.OK -> MaterialTheme.colorScheme.primary
                            }
                        )
                    }
                    Text(
                        text = "${app.packageName} • min=${app.minSdk} tgt=${app.targetSdk} • ${app.nativeAbis.joinToString("/").ifBlank { "no-native" }}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2
                    )
                    if (app.findings.isNotEmpty()) {
                        Text(app.findings.joinToString(" • ") { it.reason }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        if (r.entries.size > 25) {
            Text("Showing first 25 of ${r.entries.size} matching apps.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun BatteryHistoryLabCard(
    lab: SecretLabState,
    busy: Boolean,
    onOnce: () -> Unit,
    onToggleRec: () -> Unit
) {
    val h = lab.batteryHistory
    LabToolShell(
        title = "Battery History Lab",
        subtitle = "Bounded 120-sample session log (level, temp, voltage, current).",
        icon = Icons.Filled.BatteryChargingFull,
        isBusy = busy
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onOnce, enabled = !busy, modifier = Modifier.weight(1f).testTag("lab_battery_once")) {
                Text("Sample")
            }
            Button(onClick = onToggleRec, modifier = Modifier.weight(1f).testTag("lab_battery_toggle")) {
                Text(if (h.recording) "Stop Log" else "Start Log")
            }
        }
        Text(
            text = "Samples: ${h.samples.size}  •  Temp: ${fmtF(h.minTempC)}–${fmtF(h.maxTempC)}°C (avg ${fmtF(h.avgTempC)})  •  V: ${h.minVoltageMv ?: "?"}–${h.maxVoltageMv ?: "?"} mV",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily)
        )
        if (h.samples.size >= 2) {
            MiniLineChart(
                values = h.samples.mapNotNull { it.temperatureC ?: it.levelPercent?.toFloat() },
                lineColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxWidth().height(92.dp)
            )
        }
        h.samples.lastOrNull()?.let { s ->
            Text(
                text = "Latest: ${s.levelPercent ?: "?"}% • ${fmtF(s.temperatureC)}°C • ${s.voltageMv ?: "?"} mV • ${s.chargingState}",
                style = MaterialTheme.typography.bodySmall
            )
        }
        if (h.unavailableMetrics.isNotEmpty()) {
            Text(
                text = "Unavailable on this device: ${h.unavailableMetrics.joinToString(", ")}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ThermalHistoryLabCard(
    lab: SecretLabState,
    busy: Boolean,
    onOnce: () -> Unit,
    onToggleRec: () -> Unit
) {
    val t = lab.thermalHistory
    LabToolShell(
        title = "Thermal History Recorder",
        subtitle = "Read-only monitoring & throttling detection. Never touches thermal limits.",
        icon = Icons.Filled.Thermostat,
        isBusy = busy
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onOnce, enabled = !busy, modifier = Modifier.weight(1f).testTag("lab_thermal_once")) {
                Text("Sample")
            }
            Button(onClick = onToggleRec, modifier = Modifier.weight(1f).testTag("lab_thermal_toggle")) {
                Text(if (t.recording) "Stop Rec" else "Start Rec")
            }
        }
        Text(
            text = "Samples: ${t.samples.size}  •  Peak: ${fmtF(t.peakRecordedC)}°C  •  Events: ${t.throttleEvents.size}",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily)
        )
        if (t.samples.size >= 2) {
            val series = t.samples.mapNotNull { it.peakZoneTempC ?: it.batteryTempC }
            if (series.size >= 2) {
                MiniLineChart(
                    values = series,
                    lineColor = MaterialTheme.colorScheme.error,
                    modifier = Modifier.fillMaxWidth().height(92.dp)
                )
            }
        }
        t.throttleEvents.takeLast(5).reversed().forEach { ev ->
            Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "${fmtTime(ev.timestampMs)} • ${ev.label}: ${ev.detail}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(8.dp)
                )
            }
        }
        t.note?.let {
            Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PermissionMonitorLabCard(
    lab: SecretLabState,
    busy: Boolean,
    onBaseline: () -> Unit,
    onCheck: () -> Unit
) {
    LabToolShell(
        title = "Permission Change Monitor",
        subtitle = "Compares live runtime permissions against saved baseline. Never modifies permissions.",
        icon = Icons.Filled.Security,
        isBusy = busy
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onBaseline, enabled = !busy, modifier = Modifier.weight(1f).testTag("lab_perm_baseline")) {
                Text("Save Baseline")
            }
            Button(onClick = onCheck, enabled = !busy, modifier = Modifier.weight(1f).testTag("lab_perm_check")) {
                Text("Check Changes")
            }
        }
        val r = lab.permissionReport
        Text(
            text = "Tracked apps: ${r.trackedAppCount}  •  Changes: ${r.changes.size}  •  Last: ${fmtTime(r.lastCheckedAtMs ?: 0L)}",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily)
        )
        r.note?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        r.changes.take(25).forEach { ch ->
            Text(
                text = "[${ch.kind.label}] ${ch.appLabel}: ${ch.permission}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily)
            )
        }
    }
}

@Composable
private fun ProcessObserverLabCard(lab: SecretLabState, busy: Boolean, onRun: () -> Unit) {
    LabToolShell(
        title = "Process Observer",
        subtitle = "Read-only view of processes exposed to this app sandbox.",
        icon = Icons.Filled.Memory,
        isBusy = busy
    ) {
        Button(onClick = onRun, enabled = !busy, modifier = Modifier.fillMaxWidth().testTag("lab_process_run")) {
            Text(if (busy) "Scanning..." else "Observe Processes")
        }
        val r = lab.processReport ?: return@LabToolShell
        Text(
            text = "RAM: ${r.availRamMb}/${r.totalRamMb} MB • Observed: ${r.processes.size} • Protected: ${r.processes.count { it.isProtectedSystem }}",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily)
        )
        r.processes.take(25).forEach { p ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(p.processName, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("PID ${p.pid} • UID ${p.uid ?: "?"} • ${p.importanceLabel}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (p.isProtectedSystem) {
                    Text("[PROTECTED]", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        Text(r.visibilityNote, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun NetworkLabCard(lab: SecretLabState, busy: Boolean, onRun: (Boolean) -> Unit) {
    LabToolShell(
        title = "Network Diagnostics Lab",
        subtitle = "Local-only by default. External probes require your tap.",
        icon = Icons.Filled.NetworkCheck,
        isBusy = busy
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { onRun(false) }, enabled = !busy, modifier = Modifier.weight(1f).testTag("lab_net_local")) {
                Text("Local Only")
            }
            OutlinedButton(onClick = { onRun(true) }, enabled = !busy, modifier = Modifier.weight(1f).testTag("lab_net_probes")) {
                Text("Safe Probes")
            }
        }
        val r = lab.networkReport ?: return@LabToolShell
        val b = r.base
        Text(
            text = "${b.connectionSummary} • ${if (r.localOnlyMode) "LOCAL" else "PROBED"} • UP=${r.upInterfaceCount} IPv4=${r.ipv4Count} IPv6=${r.ipv6Count}",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily)
        )
        if (b.dnsServers.isNotEmpty()) {
            Text("DNS: ${b.dnsServers.joinToString(", ")}", style = MaterialTheme.typography.bodySmall)
        }
        b.interfaces.take(8).forEach { ni ->
            Text("${ni.name} [${if (ni.isUp) "UP" else "DOWN"}]: ${ni.addresses.joinToString(", ").ifBlank { "no addr" }}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily))
        }
        b.connectivityProbes.forEach { pr ->
            Text("${pr.label}: ${if (pr.reachable) "${pr.latencyMs}ms" else "UNREACH"}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily))
        }
        Text(b.diagnosticConclusion, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun DisplayInspectorLabCard(lab: SecretLabState, busy: Boolean, onRun: () -> Unit) {
    LabToolShell(
        title = "Display Capability Inspector",
        subtitle = "Resolution, refresh rate modes, HDR, density, and diagonal estimate.",
        icon = Icons.Filled.DisplaySettings,
        isBusy = busy
    ) {
        Button(onClick = onRun, enabled = !busy, modifier = Modifier.fillMaxWidth().testTag("lab_display_run")) {
            Text(if (busy) "Inspecting..." else "Inspect Display")
        }
        val r = lab.displayReport ?: return@LabToolShell
        val b = r.base
        Text(
            text = "${b.widthPx}×${b.heightPx} (${r.densityBucket}, ${b.densityDpi} dpi, ${b.aspectRatioLabel})\n" +
                "Refresh: ${fmtF(r.minRefreshRateHz)}–${fmtF(r.maxRefreshRateHz)} Hz (cur ${fmtF(b.refreshRateHz)} Hz)\n" +
                "Diag: ${r.physicalDiagonalInches?.let { String.format(Locale.US, "%.2f in", it) } ?: "N/A"} • HDR: ${if (b.hdrSupportedTypes.isNotEmpty()) b.hdrSupportedTypes.joinToString(", ") else "No"}",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily)
        )
        if (b.supportedModesSummary.isNotEmpty()) {
            Text("Modes: ${b.supportedModesSummary.take(10).joinToString(" | ")}", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun BackupVerifierLabCard(lab: SecretLabState, busy: Boolean, onPick: () -> Unit) {
    LabToolShell(
        title = "Backup Integrity Verifier",
        subtitle = "Read-only ZIP, Zip-Slip, manifest, JSON & SHA-256 verification. Never alters the file.",
        icon = Icons.Filled.VerifiedUser,
        isBusy = busy
    ) {
        Button(onClick = onPick, enabled = !busy, modifier = Modifier.fillMaxWidth().testTag("lab_backup_pick")) {
            Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Select Backup ZIP")
        }
        val r = lab.backupVerifyReport ?: return@LabToolShell
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = when (r.verdict) {
                IntegrityVerdict.VALID -> MaterialTheme.colorScheme.primaryContainer
                IntegrityVerdict.VALID_WITH_WARNINGS -> MaterialTheme.colorScheme.tertiaryContainer
                IntegrityVerdict.INVALID -> MaterialTheme.colorScheme.errorContainer
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "${r.verdict.label} • ${r.fileName}",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    text = "Entries: ${r.entryCount} • Size: ${formatLabBytes(r.fileSizeBytes)} • Ver: ${r.appVersion ?: "?"} • Scope: ${r.scopeLabel ?: "?"}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily)
                )
                if (r.sha256Hex.isNotBlank()) {
                    Text("SHA-256: ${r.sha256Hex.take(32)}…", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily))
                }
            }
        }
        r.errorSummary?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        r.malformedEntries.forEach {
            Text("[MALFORMED] $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        r.missingEntries.forEach {
            Text("[MISSING] $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
        }
        r.warnings.forEach {
            Text("[WARN] $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ModuleInspectorLabCard(lab: SecretLabState, busy: Boolean, onPick: () -> Unit) {
    LabToolShell(
        title = "Module Package Inspector",
        subtitle = "Static read-only Magisk/KSU/APatch ZIP analyzer. Never executes scripts or installs.",
        icon = Icons.Filled.Inventory2,
        isBusy = busy
    ) {
        Button(onClick = onPick, enabled = !busy, modifier = Modifier.fillMaxWidth().testTag("lab_module_pick")) {
            Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Inspect Module ZIP")
        }
        val r = lab.moduleInspectReport ?: return@LabToolShell
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = when (r.overallRisk) {
                StaticFindingSeverity.CRITICAL, StaticFindingSeverity.HIGH -> MaterialTheme.colorScheme.errorContainer
                StaticFindingSeverity.WARN -> MaterialTheme.colorScheme.tertiaryContainer
                StaticFindingSeverity.INFO -> MaterialTheme.colorScheme.primaryContainer
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("${r.overallRisk.label} • ${r.fileName} (${formatLabBytes(r.fileSizeBytes)})", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                Text(
                    text = "id=${r.moduleId ?: "missing"} • name=${r.moduleName ?: "missing"} • ver=${r.moduleVersion ?: "?"}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily)
                )
                Text(
                    text = "Entries: ${r.entryCount} • Findings: ${r.scriptFindings.size} • Prop err/warn: ${r.propErrors}/${r.propWarnings}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily)
                )
            }
        }
        r.zipSafetyWarnings.forEach {
            Text("[ZIP] $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        r.compatibilityWarnings.forEach {
            Text("[COMPAT] $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        r.scriptFindings.take(25).forEach { f ->
            Text(
                text = "[${f.severity.label}] ${f.entryName}:${f.lineNumber} ${f.rule}",
                style = MaterialTheme.typography.bodySmall,
                color = if (f.severity == StaticFindingSeverity.CRITICAL || f.severity == StaticFindingSeverity.HIGH)
                    MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun MiniLineChart(
    values: List<Float>,
    lineColor: Color,
    modifier: Modifier = Modifier
) {
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier = modifier) {
        val min = values.minOrNull() ?: 0f
        val max = values.maxOrNull() ?: 1f
        val span = (max - min).coerceAtLeast(1f)
        drawLine(gridColor, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1f)
        drawLine(gridColor, Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = 1f)
        val path = Path()
        values.forEachIndexed { idx, v ->
            val x = if (values.size <= 1) 0f else (idx.toFloat() / (values.size - 1)) * size.width
            val y = size.height - ((v - min) / span) * (size.height - 8f) - 4f
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path = path, color = lineColor, style = Stroke(width = 3f))
    }
}

private fun formatLabBytes(bytes: Long): String {
    if (bytes < 0L) return "N/A"
    return when {
        bytes >= 1024L * 1024L * 1024L -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
        bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        bytes >= 1024L -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
        else -> "$bytes B"
    }
}

private fun fmtF(value: Float?): String = value?.let { String.format(Locale.US, "%.1f", it) } ?: "N/A"

private fun fmtTime(ms: Long): String =
    if (ms <= 0L) "Never" else SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(ms))
