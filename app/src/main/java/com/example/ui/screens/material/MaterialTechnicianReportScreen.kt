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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.example.data.repository.TechnicianReportGenerator
import com.example.data.repository.UnifiedTechnicianReport
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.MaestroUiState
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MaterialTechnicianReportScreen(
    state: MaestroUiState,
    onCopyText: (String, String) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val appContext = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var report by remember { mutableStateOf<UnifiedTechnicianReport?>(null) }
    var generating by remember { mutableStateOf(false) }
    var redactSensitive by remember { mutableStateOf(true) }

    fun generate() {
        if (generating) return
        generating = true
        scope.launch {
            report = TechnicianReportGenerator.generate(
                context = appContext,
                deviceReport = state.deviceReport,
                exactMatch = state.exactMatch,
                selectedEngine = state.selectedEngine,
                verifiedSession = state.verifiedShellSession
            )
            generating = false
        }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 760.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text("Unified Device Health Report", style = MaterialTheme.typography.titleLarge)
                        }
                        Text(
                            text = "Collects live read-only snapshots from Battery, CPU/GPU, Display, USB, Thermal, Sensors, Wi-Fi/Network, Storage, and Compatibility with timestamps, access privileges, and clear unavailable-vs-fault explanations.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Redact IPs, emails, tokens & serials",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f).padding(end = 8.dp)
                            )
                            Switch(checked = redactSensitive, onCheckedChange = { redactSensitive = it })
                        }
                        if (generating) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { generate() },
                                enabled = !generating,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).testTag("report_generate_button")
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (generating) "Building..." else "Generate Report")
                            }
                            if (report != null) {
                                OutlinedButton(
                                    onClick = {
                                        val rep = report ?: return@OutlinedButton
                                        onCopyText(rep.toPlainText(redactSensitive), "Technician Report")
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.testTag("report_copy_button")
                                ) {
                                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copy report", modifier = Modifier.size(18.dp))
                                }
                                OutlinedButton(
                                    onClick = {
                                        val rep = report ?: return@OutlinedButton
                                        scope.launch {
                                            TechnicianReportGenerator.exportReport(
                                                context = appContext,
                                                report = rep,
                                                redactSensitive = redactSensitive,
                                                suPath = state.rootAccess.suPathFound,
                                                shizukuReady = state.shizukuState.isReady
                                            ).fold(
                                                onSuccess = { onShowMessage("Exported: $it") },
                                                onFailure = { onShowMessage("Export failed: ${it.message}") }
                                            )
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.testTag("report_export_button")
                                ) {
                                    Icon(Icons.Filled.Download, contentDescription = "Export report", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }

            report?.let { rep ->
                item {
                    val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(rep.generatedAtMs))
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("${rep.deviceSummary} • ${rep.androidSummary}", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Generated $stamp • Session: ${rep.sessionBadge}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${rep.passCount} PASS • ${rep.warnCount} WARN • ${rep.unavailableCount} UNAVAILABLE/RESTRICTED",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                items(rep.sections, key = { it.title }) { section ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, diagnosticStatusColor(section.status).copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(section.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                Spacer(Modifier.width(8.dp))
                                DiagnosticStatusBadge(section.status)
                            }
                            Text(section.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                "Access: ${section.privilegeUsed}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(section.explanation, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            section.details.forEach { (k, v) ->
                                TechKvRow(k, v)
                            }
                        }
                    }
                }
            }
        }
    }
}
