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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.repository.ThermalDiagnosticReport
import com.example.data.repository.ThermalDiagnosticsEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun MaterialThermalDiagnosticsScreen(modifier: Modifier = Modifier) {
    val appContext = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var report by remember { mutableStateOf<ThermalDiagnosticReport?>(null) }
    var loading by remember { mutableStateOf(false) }

    fun refresh() {
        if (loading) return
        loading = true
        scope.launch {
            report = withContext(Dispatchers.IO) { ThermalDiagnosticsEngine.inspect(appContext) }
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
                    Text("Thermal Diagnostics", style = MaterialTheme.typography.titleLarge)
                    OutlinedButton(
                        onClick = { refresh() },
                        enabled = !loading,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("thermal_diag_refresh")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh thermal diagnostics", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Refresh")
                    }
                }
            }

            report?.let { rep ->
                item {
                    DiagnosticHeaderCard(
                        title = "Thermal Status",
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
                            Text("System Thermal Readings", style = MaterialTheme.typography.titleMedium)
                            TechKvRow("OS Thermal Status", rep.osThermalStatusLabel)
                            TechKvRow("Thermal Headroom (10s)", rep.thermalHeadroomForecast?.let { String.format(Locale.US, "%.2f", it) } ?: "Unavailable (API 30+ / OEM)")
                            TechKvRow("Battery Temperature", rep.batteryTempC?.let { String.format(Locale.US, "%.1f °C", it) } ?: "Unavailable")
                            TechKvRow("Peak Sysfs Zone", rep.peakZoneTempC?.let { String.format(Locale.US, "%.1f °C", it) } ?: "Restricted / N/A")
                            rep.restrictionNote?.let {
                                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                if (rep.zones.isNotEmpty()) {
                    item { Text("Readable Thermal Zones (${rep.zones.size})", style = MaterialTheme.typography.titleMedium) }
                    items(rep.zones) { zone ->
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(modifier = Modifier.padding(12.dp)) {
                                TechKvRow(zone.label, String.format(Locale.US, "%.1f °C", zone.celsius))
                            }
                        }
                    }
                }
            }
        }
    }
}
