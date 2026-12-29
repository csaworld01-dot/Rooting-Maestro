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
import com.example.data.repository.WifiDiagnosticReport
import com.example.data.repository.WifiDiagnosticsEngine
import kotlinx.coroutines.launch

@Composable
fun MaterialWifiDiagnosticsScreen(modifier: Modifier = Modifier) {
    val appContext = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var report by remember { mutableStateOf<WifiDiagnosticReport?>(null) }
    var loading by remember { mutableStateOf(false) }

    fun refresh() {
        if (loading) return
        loading = true
        scope.launch {
            report = WifiDiagnosticsEngine.inspect(appContext)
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
                    Text("Wi-Fi Diagnostics", style = MaterialTheme.typography.titleLarge)
                    OutlinedButton(
                        onClick = { refresh() },
                        enabled = !loading,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("wifi_diag_refresh")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh Wi-Fi diagnostics", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Refresh")
                    }
                }
            }

            report?.let { rep ->
                item {
                    DiagnosticHeaderCard(
                        title = rep.ssidDisplay,
                        status = rep.overallStatus,
                        accessMethod = rep.accessMethod,
                        explanation = "${rep.statusExplanation} ${rep.privacyNote}"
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
                            Text("Link Details", style = MaterialTheme.typography.titleMedium)
                            TechKvRow("Wi-Fi Radio", when (rep.wifiEnabled) { true -> "Enabled"; false -> "Disabled"; null -> "Unavailable" })
                            TechKvRow("Signal (RSSI)", rep.rssiDbm?.let { "$it dBm (${rep.signalQualityLabel})" } ?: "Unavailable")
                            TechKvRow("Band / Channel", rep.bandAndChannel)
                            TechKvRow("Frequency", rep.frequencyMhz?.let { "$it MHz" } ?: "Unavailable")
                            TechKvRow("Wi-Fi Standard", rep.wifiStandardLabel)
                            TechKvRow("Link Speed", rep.linkSpeedMbps?.let { "$it Mbps" } ?: "Unavailable")
                            TechKvRow("Tx / Rx Speed", if (rep.txLinkSpeedMbps != null || rep.rxLinkSpeedMbps != null) "${rep.txLinkSpeedMbps ?: "--"} / ${rep.rxLinkSpeedMbps ?: "--"} Mbps" else "Unavailable (API 29+)")
                            TechKvRow("IPv4 Address", rep.ipAddress ?: "Unavailable")
                            TechKvRow("DNS Servers", rep.dnsServers.ifEmpty { listOf("Unavailable") }.joinToString(", "))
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
                            Text("Radio Capabilities", style = MaterialTheme.typography.titleMedium)
                            TechKvRow("5 GHz Band", formatBool(rep.supports5Ghz))
                            TechKvRow("6 GHz Band (Wi-Fi 6E)", formatBool(rep.supports6Ghz))
                            TechKvRow("Wi-Fi Direct (P2P)", formatBool(rep.supportsP2p))
                            TechKvRow("TDLS", formatBool(rep.supportsTdls))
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

private fun formatBool(v: Boolean?): String = when (v) {
    true -> "Supported"
    false -> "Not supported"
    null -> "Unavailable"
}
