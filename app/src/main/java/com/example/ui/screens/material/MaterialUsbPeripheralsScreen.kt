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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.repository.UsbPeripheralDiagnosticsEngine
import com.example.data.repository.UsbPeripheralReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun MaterialUsbPeripheralsScreen(modifier: Modifier = Modifier) {
    val appContext = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var report by remember { mutableStateOf<UsbPeripheralReport?>(null) }
    var loading by remember { mutableStateOf(false) }

    fun refresh() {
        if (loading) return
        loading = true
        scope.launch {
            report = withContext(Dispatchers.IO) { UsbPeripheralDiagnosticsEngine.inspect(appContext) }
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
                    Text("USB & Peripherals", style = MaterialTheme.typography.titleLarge)
                    OutlinedButton(
                        onClick = { refresh() },
                        enabled = !loading,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("usb_diag_refresh")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh peripherals", modifier = Modifier.size(18.dp))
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
                        title = "Peripheral Enumeration",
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
                            Text("Hardware Capability Flags", style = MaterialTheme.typography.titleMedium)
                            rep.hardwareFlags.forEach { flag ->
                                TechKvRow(flag.label, if (flag.supported) "Supported" else "Not reported")
                            }
                        }
                    }
                }

                item {
                    Text("Connected USB Devices (${rep.connectedUsbDevices.size})", style = MaterialTheme.typography.titleMedium)
                }
                if (rep.connectedUsbDevices.isEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "No USB OTG devices detected (Accessories: ${rep.connectedAccessoryCount}).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                } else {
                    items(rep.connectedUsbDevices) { dev ->
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(dev.name, style = MaterialTheme.typography.titleSmall)
                                TechKvRow("VID : PID", "${dev.vendorIdHex} : ${dev.productIdHex}")
                                TechKvRow("Class / Interfaces", "${dev.deviceClass} / ${dev.interfaceCount}")
                            }
                        }
                    }
                }

                item { Text("Audio Endpoints (${rep.audioRoutes.size})", style = MaterialTheme.typography.titleMedium) }
                items(rep.audioRoutes) { audio ->
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${audio.typeLabel} — ${audio.productName}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Text(if (audio.isSink) "Output" else "Input", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }

                item { Text("Input Peripherals (${rep.inputPeripherals.size})", style = MaterialTheme.typography.titleMedium) }
                items(rep.inputPeripherals) { inp ->
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(inp.name, style = MaterialTheme.typography.bodySmall)
                            Text(
                                "${inp.sourcesLabel} • ${if (inp.isExternal) "External" else "Built-in"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
