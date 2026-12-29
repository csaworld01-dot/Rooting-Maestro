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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.repository.BatteryDiagnosticReport
import com.example.data.repository.BatteryDiagnosticsEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun MaterialBatteryDiagnosticsScreen(modifier: Modifier = Modifier) {
    val appContext = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var report by remember { mutableStateOf<BatteryDiagnosticReport?>(null) }
    var loading by remember { mutableStateOf(false) }

    fun refresh() {
        if (loading) return
        loading = true
        scope.launch {
            report = withContext(Dispatchers.IO) { BatteryDiagnosticsEngine.inspect(appContext) }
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
                    Text("Battery Diagnostics", style = MaterialTheme.typography.titleLarge)
                    OutlinedButton(
                        onClick = { refresh() },
                        enabled = !loading,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("battery_diag_refresh")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh battery diagnostics", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Refresh")
                    }
                }
            }

            report?.let { rep ->
                item {
                    DiagnosticHeaderCard(
                        title = "Battery Status",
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
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Charge & Health", style = MaterialTheme.typography.titleMedium)
                            rep.levelPercent?.let { pct ->
                                LinearProgressIndicator(
                                    progress = { (pct / 100f).coerceIn(0f, 1f) },
                                    strokeCap = StrokeCap.Round,
                                    modifier = Modifier.fillMaxWidth().height(8.dp)
                                )
                            }
                            TechKvRow("Charge Level", rep.levelPercent?.let { "$it%" } ?: "Unavailable")
                            TechKvRow("Reported Health", rep.healthLabel)
                            TechKvRow("Charging State", rep.chargingState)
                            TechKvRow("Power Source", rep.plugSource)
                            TechKvRow("Power Save Mode", when (rep.powerSaveMode) {
                                true -> "Enabled"
                                false -> "Disabled"
                                null -> "Unavailable"
                            })
                            TechKvRow("Cycle Count", rep.cycleCountHint?.toString() ?: "Unavailable (API 34+ / OEM)")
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
                            Text("Electrical Telemetry", style = MaterialTheme.typography.titleMedium)
                            TechKvRow("Temperature", rep.temperatureC?.let { String.format(Locale.US, "%.1f °C", it) } ?: "N/A (Unavailable)")
                            TechKvRow("Voltage", rep.voltageMv?.let { "$it mV" } ?: "N/A (Unavailable)")
                            TechKvRow("Technology", rep.technology ?: "Unavailable")
                            TechKvRow("Current Now", BatteryDiagnosticsEngine.formatMicroAmps(rep.currentNowMicroAmps).let { if (it == "Unavailable") "N/A (Unavailable)" else it })
                            TechKvRow("Average Current", BatteryDiagnosticsEngine.formatMicroAmps(rep.currentAverageMicroAmps).let { if (it == "Unavailable") "N/A (Unavailable)" else it })
                            TechKvRow("Charge Counter", rep.chargeCounterMicroAh?.let { String.format(Locale.US, "%.1f mAh", it / 1000.0) } ?: "Unavailable")
                            TechKvRow("Energy Counter", rep.energyCounterNwh?.let { "$it nWh" } ?: "Unavailable")
                        }
                    }
                }
                if (rep.notes.isNotEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Platform Notes", style = MaterialTheme.typography.titleSmall)
                                rep.notes.forEach { n ->
                                    Text("• $n", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
