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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.data.repository.LogAnalyzerEngine
import com.example.data.repository.LogCategory
import com.example.data.repository.LogSeverity
import com.example.data.repository.LogSource
import com.example.data.repository.ParsedLogLine
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.MaestroUiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
fun MaterialLogAnalyzerScreen(
    state: MaestroUiState,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hasRoot = state.rootAccess.status == RootStatusLevel.GRANTED
    val sessionLabel = when {
        hasRoot -> "ROOT (su)"
        state.shizukuState.isReady -> "SHIZUKU (uid=${state.shizukuState.serverUid})"
        else -> "NORMAL (app sandbox)"
    }

    var source by remember { mutableStateOf(LogSource.LOGCAT) }
    var search by remember { mutableStateOf("") }
    var severity by remember { mutableStateOf(LogSeverity.ALL) }
    var category by remember { mutableStateOf(LogCategory.ALL) }
    var capturing by remember { mutableStateOf(false) }
    var captureJob by remember { mutableStateOf<Job?>(null) }
    val rawLines = remember { mutableStateListOf<ParsedLogLine>() }
    var rawRevision by remember { mutableIntStateOf(0) }

    fun stopCapture() {
        captureJob?.cancel()
        captureJob = null
        capturing = false
    }

    fun startCapture() {
        stopCapture()
        rawLines.clear()
        rawRevision++
        capturing = true
        val suForLog = if (hasRoot) state.rootAccess.suPathFound else null
        captureJob = scope.launch {
            LiveLogViewerEngine.streamLogs(source, suForLog).collect { line ->
                rawLines.add(LogAnalyzerEngine.parseLine(line))
                if (rawLines.size > LiveLogViewerEngine.MAX_BUFFERED_LINES) {
                    rawLines.removeAt(0)
                }
                rawRevision++
            }
            capturing = false
        }
    }

    DisposableEffect(Unit) {
        onDispose { stopCapture() }
    }

    val filtered = remember(rawRevision, search, severity, category) {
        LogAnalyzerEngine.filter(rawLines.toList(), search, severity, category)
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier.fillMaxSize().widthIn(max = 760.dp).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Log Analyzer", style = MaterialTheme.typography.titleLarge)
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = sessionLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Text(
                        text = "Respects Android log permissions (no silent elevation). Exported reports redact tokens, passwords, emails, serials, and IPv4 addresses.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LogSource.entries.forEach { src ->
                            FilterChip(
                                selected = source == src,
                                onClick = {
                                    source = src
                                    if (capturing) startCapture()
                                },
                                label = { Text(src.label) },
                                modifier = Modifier.testTag("log_src_${src.name.lowercase()}")
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        Button(
                            onClick = { if (capturing) stopCapture() else startCapture() },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("log_capture_toggle")
                        ) {
                            Icon(
                                if (capturing) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (capturing) "Stop" else "Capture")
                        }
                    }

                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        placeholder = { Text("Search logs or diagnostic hints...") },
                        modifier = Modifier.fillMaxWidth().testTag("log_search_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LogSeverity.entries.forEach { s ->
                            FilterChip(
                                selected = severity == s,
                                onClick = { severity = s },
                                label = { Text(s.label) }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LogCategory.entries.forEach { c ->
                            FilterChip(
                                selected = category == c,
                                onClick = { category = c },
                                label = { Text(c.label) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Showing ${filtered.size} / ${rawLines.size} lines",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    LogAnalyzerEngine.exportRedactedReport(
                                        context = context,
                                        source = source,
                                        sessionPrivilegeLabel = sessionLabel,
                                        lines = filtered,
                                        suPath = state.rootAccess.suPathFound,
                                        shizukuReady = state.shizukuState.isReady
                                    ).fold(
                                        onSuccess = { onShowMessage("Redacted report saved: $it") },
                                        onFailure = { onShowMessage("Export failed: ${it.message}") }
                                    )
                                }
                            },
                            enabled = filtered.isNotEmpty(),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("log_export_redacted_button")
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Export Redacted")
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (rawLines.isEmpty()) "Tap Capture to read available ${source.label} lines for this session."
                        else "No log lines match the current search and filters.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filtered.asReversed()) { item ->
                        val tint = when (item.severity) {
                            LogSeverity.ERROR -> Color(0xFFEF4444)
                            LogSeverity.WARN -> Color(0xFFF59E0B)
                            else -> MaterialTheme.colorScheme.outlineVariant
                        }
                        Card(
                            shape = RoundedCornerShape(10.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (item.severity == LogSeverity.ERROR)
                                    Color(0xFFEF4444).copy(alpha = 0.08f)
                                else MaterialTheme.colorScheme.surfaceContainerLow
                            ),
                            border = BorderStroke(1.dp, tint.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = item.severity.label,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = if (item.severity == LogSeverity.ERROR) Color(0xFFF87171) else MaterialTheme.colorScheme.primary
                                    )
                                    item.timestamp?.let {
                                        Text(
                                            text = it,
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = item.category.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                                Text(
                                    text = item.raw,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                item.hint?.let { h ->
                                    Text(
                                        text = "Note: $h",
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
    }
}
