package com.example.ui.screens.bios

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.RootStatusLevel
import com.example.data.model.ShellExecutionBackend
import com.example.data.repository.BenchmarkRunRecord
import com.example.data.repository.BenchmarkTelemetrySummary
import com.example.data.repository.PowerThermalSnapshot
import com.example.data.repository.PowerThermalTelemetryEngine
import com.example.data.repository.TechnicianBenchmarksEngine
import com.example.ui.components.BiosDoubleDivider
import com.example.ui.components.BiosFrameBox
import com.example.ui.theme.AwardBiosColors
import com.example.ui.theme.BiosTextStyles
import com.example.ui.viewmodel.MaestroUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun BiosBenchmarksScreen(
    state: MaestroUiState,
    execPrivileged: ((String) -> String?)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isRooted = state.rootAccess.status == RootStatusLevel.GRANTED
    val shizukuReady = state.shizukuState.isReady
    val backend = when {
        isRooted -> ShellExecutionBackend.ROOT
        shizukuReady -> ShellExecutionBackend.SHIZUKU
        else -> ShellExecutionBackend.USER
    }
    val modeLabel = when (backend) {
        ShellExecutionBackend.ROOT -> "Root Mode (uid=0)"
        ShellExecutionBackend.SHIZUKU -> "Shizuku Mode"
        else -> "Non-Root Mode"
    }

    var running by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var statusText by remember { mutableStateOf("READY TO RUN CPU / RAM / CRYPTO / STORAGE SUITE") }
    var currentResult by remember { mutableStateOf<BenchmarkRunRecord?>(null) }
    var liveTelemetry by remember { mutableStateOf<PowerThermalSnapshot?>(null) }
    var activeDelta by remember { mutableStateOf<BenchmarkTelemetrySummary?>(null) }

    LaunchedEffect(Unit) {
        val loaded = withContext(Dispatchers.IO) { TechnicianBenchmarksEngine.loadHistory(context) }
        currentResult = loaded.firstOrNull()
    }

    LaunchedEffect(execPrivileged, running) {
        if (running) return@LaunchedEffect
        while (isActive) {
            val snap = withContext(Dispatchers.IO) {
                runCatching { PowerThermalTelemetryEngine.sample(context, execPrivileged) }.getOrNull()
            }
            if (snap != null) liveTelemetry = snap
            delay(1_500L)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag("bios_benchmarks_screen"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        BiosFrameBox(title = "LIVE POWER & THERMALS", modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val snap = liveTelemetry
                if (snap == null) {
                    Text("PROBING BATTERY & THERMAL SENSORS...", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaLightGray)
                } else {
                    Text(
                        text = snap.formatPowerLine(),
                        style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                        color = if (snap.isCharging || snap.isPluggedIn) AwardBiosColors.VgaGreen else AwardBiosColors.VgaYellow
                    )
                    val tempParts = buildList {
                        snap.cpuTempC?.let { add(String.format(Locale.US, "CPU: %.1fC", it)) }
                        snap.gpuTempC?.let { add(String.format(Locale.US, "GPU: %.1fC", it)) }
                        snap.batteryTempC?.let { add(String.format(Locale.US, "BAT: %.1fC", it)) }
                    }
                    Text(
                        text = if (tempParts.isEmpty()) "THERMAL ZONES RESTRICTED" else tempParts.joinToString("  |  "),
                        style = BiosTextStyles.BodyCompact,
                        color = AwardBiosColors.VgaCyan
                    )
                }
                if (running) {
                    activeDelta?.let { d ->
                        d.formatVoltageDropLine()?.let {
                            Text(it, style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaYellow)
                        }
                        d.formatThermalRiseLine()?.let {
                            Text(it, style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaCyan)
                        }
                    }
                }
            }
        }

        BiosFrameBox(title = "MAESTRO BENCHMARKS [$modeLabel]", modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (running) "${(progress * 100).toInt()}% - $statusText" else statusText,
                    style = BiosTextStyles.BodyCompact,
                    color = AwardBiosColors.VgaWhite
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .border(1.dp, AwardBiosColors.VgaYellow)
                        .background(if (running) AwardBiosColors.VgaDarkBlue else AwardBiosColors.VgaRedBar)
                        .clickable(enabled = !running) {
                            running = true
                            progress = 0f
                            activeDelta = null
                            scope.launch {
                                val rec = TechnicianBenchmarksEngine.runSuite(
                                    context = context,
                                    report = state.deviceReport,
                                    requestedBackend = backend,
                                    modeLabel = modeLabel,
                                    execPrivileged = execPrivileged,
                                    onTelemetryUpdate = { snap, summary ->
                                        liveTelemetry = snap
                                        activeDelta = summary
                                    }
                                ) { p, msg ->
                                    progress = p
                                    statusText = msg
                                }
                                currentResult = rec
                                activeDelta = rec.telemetrySummary
                                running = false
                            }
                        }
                        .testTag("bios_bench_run_btn"),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (running) "[ RUNNING SUITE... ]" else "[ RUN FULL SUITE ]",
                        style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                        color = AwardBiosColors.VgaYellow
                    )
                }

                currentResult?.let { rec ->
                    BiosDoubleDivider()
                    Text(
                        text = "SCORE: ${rec.overallScore} PTS (${rec.overallKind.label})",
                        style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                        color = AwardBiosColors.VgaGreen
                    )
                    rec.telemetrySummary?.let { ts ->
                        ts.formatVoltageDropLine()?.let {
                            Text(it, style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaYellow)
                        }
                        ts.formatThermalRiseLine()?.let {
                            Text(it, style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaCyan)
                        }
                    }
                    rec.tests.forEach { t ->
                        Text(
                            text = String.format(Locale.US, "%-20s %8.1f %s", t.name.take(20), t.score, t.unit),
                            style = BiosTextStyles.BodyCompact,
                            color = AwardBiosColors.VgaWhite
                        )
                    }
                }
            }
        }
    }
}
