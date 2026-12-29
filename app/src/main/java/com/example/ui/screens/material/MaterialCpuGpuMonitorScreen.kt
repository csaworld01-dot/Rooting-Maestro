package com.example.ui.screens.material

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.repository.CpuGpuDiagnosticReport
import com.example.data.repository.CpuGpuMonitorEngine
import com.example.data.repository.CpuThermalTelemetry
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun MaterialCpuGpuMonitorScreen(modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    var report by remember { mutableStateOf<CpuGpuDiagnosticReport?>(null) }
    var loading by remember { mutableStateOf(false) }

    fun refresh() {
        if (loading) return
        loading = true
        scope.launch {
            report = CpuGpuMonitorEngine.sample()
            loading = false
        }
    }

    LaunchedEffect(Unit) { refresh() }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 760.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("CPU & GPU Monitor", style = MaterialTheme.typography.titleLarge)
                    OutlinedButton(
                        onClick = { refresh() },
                        enabled = !loading,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("cpugpu_refresh_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh CPU and GPU info", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Refresh")
                    }
                }
            }

            if (loading && report == null) {
                item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
            }

            report?.let { rep ->
                item {
                    DiagnosticHeaderCard(
                        title = rep.socLabel,
                        status = rep.overallStatus,
                        accessMethod = rep.accessMethod,
                        explanation = rep.statusExplanation
                    )
                }

                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("CPU Overview", style = MaterialTheme.typography.titleMedium)
                            TechKvRow("Hardware", rep.hardware)
                            TechKvRow("Supported ABIs", rep.supportedAbis)
                            TechKvRow("Online Cores", "${rep.cpuSnapshot.onlineCores} / ${rep.cpuSnapshot.totalCores}")
                            TechKvRow("Average Clock", CpuThermalTelemetry.formatMhz(rep.cpuSnapshot.avgMhz).let { if (it == "--") "Restricted / N/A" else it })
                            TechKvRow("Peak Clock", CpuThermalTelemetry.formatMhz(rep.cpuSnapshot.peakMhz).let { if (it == "--") "Restricted / N/A" else it })
                            TechKvRow("Governor", rep.cpuSnapshot.primaryGovernor ?: "Restricted / N/A")
                            TechKvRow("Utilization", rep.cpuUtilizationPercent?.let { String.format(Locale.US, "%.1f%%", it) } ?: "Restricted")
                            rep.cpuUtilizationNote?.let {
                                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("GPU (OpenGL ES / Sysfs)", style = MaterialTheme.typography.titleMedium)
                            TechKvRow("Renderer", rep.gpu.renderer ?: "Unavailable")
                            TechKvRow("Vendor", rep.gpu.vendor ?: "Unavailable")
                            TechKvRow("GLES Version", rep.gpu.glVersion ?: "Unavailable")
                            TechKvRow("GL Extensions", rep.gpu.extensionCount?.toString() ?: "Unavailable")
                            TechKvRow("GPU Clock (sysfs)", rep.gpu.sysfsClockMhz?.let { "$it MHz" } ?: "Restricted / N/A")
                            TechKvRow("GPU Governor", rep.gpu.sysfsGovernor ?: "Restricted / N/A")
                            Text(rep.gpu.accessNote, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                item { Text("Per-Core Topology", style = MaterialTheme.typography.titleMedium) }
                items(rep.cpuSnapshot.cores, key = { it.coreIndex }) { core ->
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "CPU ${core.coreIndex} (${if (core.online) "Online" else "Offline"})",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                "${CpuThermalTelemetry.formatMhz(core.curMhz)} / ${CpuThermalTelemetry.formatMhz(core.maxMhz)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}
