package com.example.ui.screens.bios

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.model.RootStatusLevel
import com.example.data.repository.LiveLogViewerEngine
import com.example.data.repository.LogFilter
import com.example.data.repository.LogSource
import com.example.ui.components.BiosFrameBox
import com.example.ui.theme.AwardBiosColors
import com.example.ui.theme.BiosTextStyles
import com.example.ui.viewmodel.MaestroUiState
import kotlinx.coroutines.launch

@Composable
fun BiosLogViewerScreen(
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
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        BiosFrameBox(
            title = "LIVE LOGCAT / DMESG CONSOLE",
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    BiosActionBar(
                        label = "[ LOGCAT ]",
                        highlight = source == LogSource.LOGCAT,
                        onClick = {
                            if (source != LogSource.LOGCAT) {
                                rawLines.clear(); source = LogSource.LOGCAT
                            }
                        },
                        modifier = Modifier.weight(1f),
                        testTag = "bios_logs_logcat"
                    )
                    BiosActionBar(
                        label = "[ DMESG ]",
                        highlight = source == LogSource.DMESG,
                        onClick = {
                            if (source != LogSource.DMESG) {
                                rawLines.clear(); source = LogSource.DMESG
                            }
                        },
                        modifier = Modifier.weight(1f),
                        testTag = "bios_logs_dmesg"
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                    BiosActionBar(
                        label = "[ ALL ]",
                        highlight = filter == LogFilter.ALL,
                        onClick = { filter = LogFilter.ALL },
                        modifier = Modifier.weight(0.8f),
                        testTag = "bios_logs_filter_all"
                    )
                    BiosActionBar(
                        label = "[ ERR ]",
                        highlight = filter == LogFilter.ERRORS,
                        onClick = { filter = LogFilter.ERRORS },
                        modifier = Modifier.weight(0.8f),
                        testTag = "bios_logs_filter_err"
                    )
                    BiosActionBar(
                        label = "[ ROOT ]",
                        highlight = filter == LogFilter.MAESTRO_ROOT,
                        onClick = { filter = LogFilter.MAESTRO_ROOT },
                        modifier = Modifier.weight(1f),
                        testTag = "bios_logs_filter_root"
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                    BiosActionBar(
                        label = if (paused) "[ RESUME ]" else "[ PAUSE ]",
                        highlight = paused,
                        onClick = { paused = !paused },
                        modifier = Modifier.weight(1f),
                        testTag = "bios_logs_pause"
                    )
                    BiosActionBar(
                        label = "[ CLEAR ]",
                        highlight = false,
                        onClick = { rawLines.clear(); exportStatus = null },
                        modifier = Modifier.weight(0.8f),
                        testTag = "bios_logs_clear"
                    )
                    BiosActionBar(
                        label = "[ EXPORT ]",
                        highlight = false,
                        onClick = {
                            scope.launch {
                                LiveLogViewerEngine.exportLogs(context, suPath, source, visibleLines).fold(
                                    onSuccess = { exportStatus = "OK: $it" },
                                    onFailure = { exportStatus = "ERR: ${it.message}" }
                                )
                            }
                        },
                        modifier = Modifier.weight(0.9f),
                        testTag = "bios_logs_export"
                    )
                }

                exportStatus?.let {
                    Text(it, style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaGreen)
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 240.dp)
                        .border(1.dp, AwardBiosColors.VgaCyan)
                        .background(AwardBiosColors.VgaDarkBlue)
                        .padding(6.dp)
                        .horizontalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (visibleLines.isEmpty()) {
                        Text(
                            text = "AWAITING ${source.label.uppercase()} STREAM (${filter.label.uppercase()})...",
                            style = BiosTextStyles.BodyCompact,
                            color = AwardBiosColors.VgaLightGray
                        )
                    } else {
                        visibleLines.takeLast(120).forEach { line ->
                            val c = when {
                                line.contains(" E/") || line.contains(" F/") || line.contains("error", true) -> AwardBiosColors.VgaBrightRed
                                line.contains("maestro", true) || line.contains("magisk", true) || line.contains("ksu", true) -> AwardBiosColors.VgaGreen
                                else -> AwardBiosColors.VgaWhite
                            }
                            Text(text = line, style = BiosTextStyles.BodyCompact, color = c, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}
