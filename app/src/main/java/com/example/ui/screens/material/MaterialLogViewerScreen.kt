package com.example.ui.screens.material

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import com.example.data.repository.LiveLogViewerEngine
import com.example.data.repository.LogFilter
import com.example.data.repository.LogSource
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.MaestroUiState
import kotlinx.coroutines.launch

@Composable
fun MaterialLogViewerSection(
    state: MaestroUiState,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isRooted = state.rootAccess.status == RootStatusLevel.GRANTED
    val suPath = if (isRooted) state.rootAccess.suPathFound else null
    val scope = rememberCoroutineScope()

    var source by remember { mutableStateOf(LogSource.LOGCAT) }
    var filter by remember { mutableStateOf(LogFilter.ALL) }
    var paused by remember { mutableStateOf(false) }
    var exportStatus by remember { mutableStateOf<String?>(null) }
    val rawLines = remember { mutableStateListOf<String>() }
    var lineTick by remember { mutableStateOf(0) }

    LaunchedEffect(source, paused, suPath) {
        if (paused) return@LaunchedEffect
        LiveLogViewerEngine.streamLogs(source, suPath).collect { line ->
            rawLines.add(line)
            if (rawLines.size > LiveLogViewerEngine.MAX_BUFFERED_LINES) {
                rawLines.removeAt(0)
            }
            lineTick++
        }
    }

    val visibleLines = remember(lineTick, rawLines.size, filter, source) {
        LiveLogViewerEngine.filterLines(rawLines.toList(), filter)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Live logcat & dmesg Viewer",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )

                TabRow(selectedTabIndex = if (source == LogSource.LOGCAT) 0 else 1) {
                    Tab(
                        selected = source == LogSource.LOGCAT,
                        onClick = {
                            if (source != LogSource.LOGCAT) {
                                rawLines.clear()
                                source = LogSource.LOGCAT
                            }
                        },
                        text = { Text("logcat (Android)") },
                        modifier = Modifier.testTag("logs_tab_logcat")
                    )
                    Tab(
                        selected = source == LogSource.DMESG,
                        onClick = {
                            if (source != LogSource.DMESG) {
                                rawLines.clear()
                                source = LogSource.DMESG
                            }
                        },
                        text = { Text("dmesg (Kernel)") },
                        modifier = Modifier.testTag("logs_tab_dmesg")
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LogFilter.entries.forEach { f ->
                        FilterChip(
                            selected = filter == f,
                            onClick = { filter = f },
                            label = { Text(f.label) },
                            modifier = Modifier.testTag("logs_filter_${f.name.lowercase()}")
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { paused = !paused },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).testTag("logs_pause_resume")
                    ) {
                        Icon(
                            if (paused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(if (paused) "Resume" else "Pause", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { rawLines.clear(); exportStatus = null },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(0.9f).testTag("logs_clear")
                    ) {
                        Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Clear", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                LiveLogViewerEngine.exportLogs(context, suPath, source, visibleLines).fold(
                                    onSuccess = { path -> exportStatus = "Exported to $path" },
                                    onFailure = { err -> exportStatus = "Export failed: ${err.message}" }
                                )
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).testTag("logs_export")
                    ) {
                        Icon(Icons.Filled.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Export", maxLines = 1)
                    }
                }

                exportStatus?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = if (it.startsWith("Exported")) Color(0xFF10B981) else MaterialTheme.colorScheme.error
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 240.dp, max = 420.dp)
                        .background(Color(0xFF0A0F14), RoundedCornerShape(12.dp))
                        .padding(10.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (visibleLines.isEmpty()) {
                            Text(
                                text = "Waiting for ${source.label} lines (${filter.label})…",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = Color(0xFF94A3B8)
                            )
                        } else {
                            visibleLines.takeLast(160).forEach { line ->
                                val tint = when {
                                    line.contains(" E/") || line.contains(" F/") || line.contains("error", true) || line.contains("avc: denied", true) -> Color(0xFFFCA5A5)
                                    line.contains("maestro", true) || line.contains("magisk", true) || line.contains("ksu", true) || line.contains("apatch", true) -> Color(0xFF6EE7B7)
                                    else -> Color(0xFFCBD5E1)
                                }
                                Text(
                                    text = line,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = tint,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
                Text(
                    text = "Showing ${visibleLines.size.coerceAtMost(160)} of ${visibleLines.size} filtered lines (${rawLines.size} buffered) • Export dir: ${LiveLogViewerEngine.EXPORT_DIR}/",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.End)
                )
            }
        }
    }
}
