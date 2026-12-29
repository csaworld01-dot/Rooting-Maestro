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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Thermostat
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.repository.CpuThermalTelemetry
import com.example.data.repository.DeviceHealthEngine
import com.example.data.repository.DeviceHealthSnapshot
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MaterialDeviceHealthScreen(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var snapshot by remember { mutableStateOf<DeviceHealthSnapshot?>(null) }
    var refreshing by remember { mutableStateOf(false) }

    fun refreshNow() {
        if (refreshing) return
        refreshing = true
        scope.launch {
            snapshot = withContext(Dispatchers.IO) { DeviceHealthEngine.sample(context) }
            refreshing = false
        }
    }

    LaunchedEffect(Unit) { refreshNow() }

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
                    Column {
                        Text(
                            text = "Device Health Monitor",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val stamp = snapshot?.sampledAtMs?.let {
                            SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(it))
                        } ?: "--:--:--"
                        Text(
                            text = "Manual snapshot • Updated $stamp (no background polling)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = { refreshNow() },
                        enabled = !refreshing,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("health_refresh_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh health metrics", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (refreshing) "..." else "Refresh")
                    }
                }
            }

            snapshot?.let { snap ->
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Memory, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Text("Memory (RAM)", style = MaterialTheme.typography.titleMedium)
                            }
                            if (snap.totalRamMb > 0L) {
                                Text(
                                    text = "${snap.usedRamMb} MB used / ${snap.totalRamMb} MB total (${snap.availableRamMb} MB free)",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily)
                                )
                                LinearProgressIndicator(
                                    progress = { snap.ramUsedFraction },
                                    strokeCap = StrokeCap.Round,
                                    modifier = Modifier.fillMaxWidth().height(8.dp)
                                )
                                if (snap.lowMemory) {
                                    Text(
                                        text = "System reports low-memory state.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            } else {
                                Text("RAM metrics unavailable.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Storage, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Text("Internal Storage (/data)", style = MaterialTheme.typography.titleMedium)
                            }
                            Text(
                                text = "${DeviceHealthEngine.formatBytes(snap.availableStorageBytes)} free of ${DeviceHealthEngine.formatBytes(snap.totalStorageBytes)}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily)
                            )
                            LinearProgressIndicator(
                                progress = { snap.storageUsedFraction },
                                strokeCap = StrokeCap.Round,
                                modifier = Modifier.fillMaxWidth().height(8.dp)
                            )
                        }
                    }
                }

                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.BatteryChargingFull, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Text("Battery", style = MaterialTheme.typography.titleMedium)
                            }
                            HealthRow("Level", snap.batteryPercent?.let { "$it%" } ?: "Unavailable")
                            HealthRow("State", snap.batteryChargingState)
                            HealthRow("Temperature", snap.batteryTempC?.let { String.format(Locale.US, "%.1f °C", it) } ?: "Unavailable")
                            HealthRow("Voltage", snap.batteryVoltageMv?.let { "$it mV" } ?: "Unavailable")
                            HealthRow("Technology", snap.batteryTechnology ?: "Unavailable")
                        }
                    }
                }

                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Thermostat, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Text("CPU & Thermals", style = MaterialTheme.typography.titleMedium)
                            }
                            HealthRow("CPU Cores", "${snap.cpuThermal.onlineCores} / ${snap.cpuThermal.totalCores} online")
                            HealthRow("Average Clock", CpuThermalTelemetry.formatMhz(snap.cpuThermal.avgMhz).let { if (it == "--") "Restricted / N/A" else it })
                            HealthRow("Peak Clock", CpuThermalTelemetry.formatMhz(snap.cpuThermal.peakMhz).let { if (it == "--") "Restricted / N/A" else it })
                            HealthRow("Governor", snap.cpuThermal.primaryGovernor ?: "Restricted / N/A")
                            HealthRow(
                                "CPU Utilization",
                                snap.cpuUtilizationPercent?.let { String.format(Locale.US, "%.1f%%", it) } ?: "Restricted"
                            )
                            snap.cpuUtilizationNote?.let {
                                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            snap.cpuThermal.thermals.forEach { tz ->
                                HealthRow("Thermal (${tz.label})", String.format(Locale.US, "%.1f °C", tz.celsius))
                            }
                            snap.cpuThermal.restrictedNote?.let {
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
                            Text("System Identity", style = MaterialTheme.typography.titleMedium)
                            HealthRow("Device Model", "${snap.manufacturer} ${snap.deviceModel}")
                            HealthRow("Android Version", "${snap.androidVersion} (API ${snap.sdkInt})")
                            HealthRow("Security Patch", snap.securityPatch)
                            HealthRow("Kernel", snap.kernelVersion)
                            HealthRow("Device Uptime", DeviceHealthEngine.formatUptime(snap.uptimeMs))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HealthRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Medium
            ),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
