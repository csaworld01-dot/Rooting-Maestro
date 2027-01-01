package com.example.ui.screens.material

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.RootStatusLevel
import com.example.data.model.ShellExecutionBackend
import com.example.data.repository.BenchmarkRunRecord
import com.example.data.repository.BenchmarkTelemetrySummary
import com.example.data.repository.MeasurementKind
import com.example.data.repository.PowerThermalSnapshot
import com.example.data.repository.PowerThermalTelemetryEngine
import com.example.data.repository.TechnicianBenchmarksEngine
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.MaestroUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MaterialBenchmarksScreen(
    state: MaestroUiState,
    onShowMessage: (String) -> Unit,
    execPrivileged: ((String) -> String?)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isRooted = state.rootAccess.status == RootStatusLevel.GRANTED
    val shizukuReady = state.shizukuState.isReady

    var selectedMode by remember { mutableStateOf(ShellExecutionBackend.USER) }
    var running by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var statusText by remember { mutableStateOf("Ready to run repeatable CPU, RAM, Crypto & Storage tests.") }
    var history by remember { mutableStateOf<List<BenchmarkRunRecord>>(emptyList()) }
    var currentResult by remember { mutableStateOf<BenchmarkRunRecord?>(null) }
    var liveTelemetry by remember { mutableStateOf<PowerThermalSnapshot?>(null) }
    var activeDelta by remember { mutableStateOf<BenchmarkTelemetrySummary?>(null) }

    LaunchedEffect(Unit) {
        val loaded = withContext(Dispatchers.IO) { TechnicianBenchmarksEngine.loadHistory(context) }
        history = loaded
        if (currentResult == null) currentResult = loaded.firstOrNull()
    }

    LaunchedEffect(execPrivileged, running) {
        if (running) return@LaunchedEffect
        while (isActive) {
            val snap = withContext(Dispatchers.IO) {
                runCatching { PowerThermalTelemetryEngine.sample(context, execPrivileged) }.getOrNull()
            }
            if (snap != null) liveTelemetry = snap
            delay(1_500L)
        }
    }

    val activeModeLabel = when (selectedMode) {
        ShellExecutionBackend.ROOT -> if (isRooted) "Root Mode (uid=0 available)" else "Non-Root Fallback"
        ShellExecutionBackend.SHIZUKU -> if (shizukuReady) "Shizuku Mode (uid=${state.shizukuState.serverUid})" else "Non-Root Fallback"
        else -> "Non-Root Mode"
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 760.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Maestro Benchmarks",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "Deterministic single-core/multi-core CPU, RAM copy bandwidth, SHA-256, and sequential storage read/write suite. Root does not make scores more accurate; overlay permission is not requested.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                ShellExecutionBackend.USER to "Non-Root",
                                ShellExecutionBackend.SHIZUKU to if (shizukuReady) "Shizuku" else "Shizuku (off)",
                                ShellExecutionBackend.ROOT to if (isRooted) "Root" else "Root (off)"
                            ).forEach { (mode, label) ->
                                FilterChip(
                                    selected = selectedMode == mode,
                                    onClick = { selectedMode = mode },
                                    enabled = !running && (
                                        mode == ShellExecutionBackend.USER ||
                                            (mode == ShellExecutionBackend.SHIZUKU && shizukuReady) ||
                                            (mode == ShellExecutionBackend.ROOT && isRooted)
                                        ),
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("bench_mode_${mode.name.lowercase()}")
                                )
                            }
                        }

                        if (running) {
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth().height(8.dp)
                            )
                        }
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.primary
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    running = true
                                    progress = 0f
                                    activeDelta = null
                                    scope.launch {
                                        val rec = TechnicianBenchmarksEngine.runSuite(
                                            context = context,
                                            report = state.deviceReport,
                                            requestedBackend = selectedMode,
                                            modeLabel = activeModeLabel,
                                            execPrivileged = execPrivileged,
                                            onTelemetryUpdate = { snap, summary ->
                                                liveTelemetry = snap
                                                activeDelta = summary
                                            }
                                        ) { p, msg ->
                                            progress = p
                                            statusText = msg
                                        }
                                        currentResult = rec
                                        activeDelta = rec.telemetrySummary
                                        history = withContext(Dispatchers.IO) { TechnicianBenchmarksEngine.loadHistory(context) }
                                        running = false
                                    }
                                },
                                enabled = !running,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).testTag("bench_run_button")
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (running) "Running..." else "Run Full Suite")
                            }
                            if (currentResult != null) {
                                OutlinedButton(
                                    onClick = {
                                        val rec = currentResult ?: return@OutlinedButton
                                        scope.launch {
                                            val res = TechnicianBenchmarksEngine.exportReport(
                                                context = context,
                                                record = rec,
                                                suPath = state.rootAccess.suPathFound,
                                                shizukuReady = shizukuReady
                                            )
                                            res.fold(
                                                onSuccess = { onShowMessage("Exported: $it") },
                                                onFailure = { onShowMessage("Export failed: ${it.message}") }
                                            )
                                        }
                                    },
                                    enabled = !running,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.testTag("bench_export_button")
                                ) {
                                    Icon(Icons.Filled.Download, contentDescription = "Export benchmark report", modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Export")
                                }
                            }
                        }
                    }
                }
            }

            item {
                LivePowerThermalsCard(
                    snapshot = liveTelemetry,
                    activeDelta = if (running) activeDelta else null
                )
            }

            currentResult?.let { rec ->
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "${rec.overallScore} pts",
                                        style = MaterialTheme.typography.headlineMedium.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "Composite Summary (${rec.overallKind.label})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = rec.modeLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            Text(
                                text = "${rec.deviceLabel} • Android ${rec.androidVersion} (API ${rec.sdkInt}) • ${rec.primaryAbi} • ${rec.cpuCores} cores • ${rec.totalRamMb} MB RAM",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = rec.methodologyNote,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val prev = history.getOrNull(1)
                            if (prev != null && prev.id != rec.id) {
                                TechnicianBenchmarksEngine.buildComparisonWarning(rec, prev)?.let { warn ->
                                    Text(
                                        text = warn,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                            rec.telemetrySummary?.let { ts ->
                                val vLine = ts.formatVoltageDropLine()
                                val tLine = ts.formatThermalRiseLine()
                                if (vLine != null || tLine != null) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("bench_delta_summary")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = "Run Power & Thermal Delta (${ts.sampleCount} samples)",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                            if (vLine != null) {
                                                Text(
                                                    text = vLine,
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                                )
                                            }
                                            if (tLine != null) {
                                                Text(
                                                    text = tLine,
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                items(rec.tests, key = { it.id }) { test ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(test.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                Text(test.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = test.measurementKind.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (test.measurementKind == MeasurementKind.DIRECTLY_MEASURED)
                                        MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = String.format(Locale.US, "%.1f %s", test.score, test.unit),
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${test.durationMs} ms",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            if (history.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Benchmark History (${history.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        TextButton(
                            onClick = {
                                scope.launch {
                                    withContext(Dispatchers.IO) { TechnicianBenchmarksEngine.clearHistory(context) }
                                    history = emptyList()
                                    onShowMessage("Benchmark history cleared.")
                                }
                            },
                            modifier = Modifier.testTag("bench_clear_history")
                        ) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Clear")
                        }
                    }
                }

                items(history, key = { it.id }) { item ->
                    val stamp = remember(item.timestampMs) {
                        SimpleDateFormat("MMM dd, HH:mm", Locale.US).format(Date(item.timestampMs))
                    }
                    Card(
                        onClick = { currentResult = item },
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (currentResult?.id == item.id)
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                            else MaterialTheme.colorScheme.surfaceContainerLow
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("$stamp • ${item.modeLabel}", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${item.deviceLabel} • API ${item.sdkInt}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "${item.overallScore} pts",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LivePowerThermalsCard(
    snapshot: PowerThermalSnapshot?,
    activeDelta: BenchmarkTelemetrySummary?
) {
    val charging = snapshot?.let { it.isCharging || it.isPluggedIn } == true
    val accent = if (charging) Color(0xFF10B981) else MaterialTheme.colorScheme.primary
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("bench_live_power_thermals")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (charging) Icons.Filled.Bolt else Icons.Filled.BatteryChargingFull,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Live Power & Thermals",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (snapshot != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = accent.copy(alpha = 0.14f)
                    ) {
                        val badgeLabel = if (charging) {
                            "⚡ ${snapshot.chargingStatusLabel}"
                        } else {
                            snapshot.chargingStatusLabel
                        }
                        Text(
                            text = badgeLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = accent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (snapshot == null) {
                Text(
                    text = "Reading battery & thermal sensors...",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = snapshot.formatPowerLine(),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag("bench_power_readout")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ThermalSensorTile(
                        label = "CPU Temp",
                        tempC = snapshot.cpuTempC,
                        source = snapshot.cpuSource,
                        modifier = Modifier.weight(1f)
                    )
                    ThermalSensorTile(
                        label = "GPU Temp",
                        tempC = snapshot.gpuTempC,
                        source = snapshot.gpuSource,
                        modifier = Modifier.weight(1f)
                    )
                    ThermalSensorTile(
                        label = "Battery",
                        tempC = snapshot.batteryTempC,
                        source = if (snapshot.batteryPercent != null) "${snapshot.batteryPercent}%" else null,
                        modifier = Modifier.weight(1f)
                    )
                }

                activeDelta?.let { d ->
                    val vLine = d.formatVoltageDropLine()
                    val tLine = d.formatThermalRiseLine()
                    if (vLine != null || tLine != null) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Tracking live run min/peak (${d.sampleCount} samples):",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (vLine != null) {
                                Text(
                                    text = vLine,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (tLine != null) {
                                Text(
                                    text = tLine,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThermalSensorTile(
    label: String,
    tempC: Float?,
    source: String?,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Thermostat,
                    contentDescription = null,
                    tint = if (tempC != null && tempC >= 45f) Color(0xFFEF4444) else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            Text(
                text = if (tempC != null) String.format(Locale.US, "%.1f°C", tempC) else "Restricted",
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = if (tempC != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            if (!source.isNullOrBlank()) {
                Text(
                    text = source,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}
