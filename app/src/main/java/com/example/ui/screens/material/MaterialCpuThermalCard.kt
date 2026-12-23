package com.example.ui.screens.material

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeviceThermostat
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.repository.CpuThermalSnapshot
import com.example.data.repository.CpuThermalTelemetry
import com.example.ui.components.BiosFrameBox
import com.example.ui.theme.AwardBiosColors
import com.example.ui.theme.BiosTextStyles
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
internal fun MaterialCpuThermalCard(modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    var snap by remember { mutableStateOf<CpuThermalSnapshot?>(null) }

    fun resample() {
        scope.launch {
            snap = withContext(Dispatchers.IO) { CpuThermalTelemetry.sampleLive() }
        }
    }

    LaunchedEffect(Unit) {
        if (snap == null) resample()
    }

    val barAccent = MaterialTheme.colorScheme.secondary
    val trackBg = MaterialTheme.colorScheme.surfaceVariant

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_cpu_thermal_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Speed, contentDescription = null, tint = barAccent, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text("SoC Clock & Thermal Pulse", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                        Text(
                            text = snap?.let { "${it.onlineCores}/${it.totalCores} cores online • gov: ${it.primaryGovernor ?: "restricted"}" } ?: "Sampling sysfs…",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                val peakTemp = snap?.peakThermalC
                if (peakTemp != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = (if (peakTemp >= 65f) Color(0xFFEF4444) else Color(0xFF10B981)).copy(alpha = 0.16f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Filled.DeviceThermostat, contentDescription = "Peak temperature", tint = if (peakTemp >= 65f) Color(0xFFEF4444) else Color(0xFF10B981), modifier = Modifier.size(14.dp))
                            Text(
                                text = String.format(Locale.US, "%.1f°C", peakTemp),
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
                                color = if (peakTemp >= 65f) Color(0xFFEF4444) else Color(0xFF10B981)
                            )
                        }
                    }
                }
            }

            snap?.let { s ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF0A0F14),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(58.dp)
                        ) {
                            val count = s.cores.size.coerceAtLeast(1)
                            val gap = 6.dp.toPx()
                            val barW = ((size.width - gap * (count - 1)) / count).coerceAtLeast(6f)
                            s.cores.forEachIndexed { idx, core ->
                                val x = idx * (barW + gap)
                                drawRoundRect(
                                    color = trackBg.copy(alpha = 0.18f),
                                    topLeft = Offset(x, 0f),
                                    size = Size(barW, size.height),
                                    cornerRadius = CornerRadius(4f, 4f)
                                )
                                val fillRatio = when {
                                    !core.online -> 0.06f
                                    core.curMhz != null && core.maxMhz != null -> core.utilizationRatio.coerceAtLeast(0.12f)
                                    else -> 0.45f
                                }
                                val barH = size.height * fillRatio
                                val color = when {
                                    !core.online -> Color(0xFF475569)
                                    core.utilizationRatio >= 0.78f -> Color(0xFFF59E0B)
                                    core.curMhz != null -> Color(0xFF10B981)
                                    else -> barAccent
                                }
                                drawRoundRect(
                                    color = color,
                                    topLeft = Offset(x, size.height - barH),
                                    size = Size(barW, barH),
                                    cornerRadius = CornerRadius(4f, 4f)
                                )
                            }
                        }
                        Text(
                            text = "AVG: ${CpuThermalTelemetry.formatMhz(s.avgMhz)}   •   PEAK: ${CpuThermalTelemetry.formatMhz(s.peakMhz)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = Color(0xFF67E8F9)
                        )
                        if (s.thermals.isNotEmpty()) {
                            Text(
                                text = s.thermals.joinToString("  •  ") { "${it.label}: ${String.format(Locale.US, "%.1f°C", it.celsius)}" },
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = Color(0xFFCBD5E1)
                            )
                        }
                        s.restrictedNote?.let { note ->
                            Text(
                                text = note,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF94A3B8)
                            )
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = { resample() },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_cpu_thermal_refresh")
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Refresh SoC Pulse")
            }
        }
    }
}

@Composable
internal fun BiosCpuThermalCard(modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    var snap by remember { mutableStateOf<CpuThermalSnapshot?>(null) }

    fun resample() {
        scope.launch {
            snap = withContext(Dispatchers.IO) { CpuThermalTelemetry.sampleLive() }
        }
    }

    LaunchedEffect(Unit) {
        if (snap == null) resample()
    }

    BiosFrameBox(
        title = "SOC CLOCK & THERMAL PULSE [LIVE]",
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val s = snap
            if (s == null) {
                Text("SAMPLING /sys/devices/system/cpu...", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaCyan)
            } else {
                Text(
                    text = "CORES: ${s.onlineCores}/${s.totalCores} ONLINE | AVG: ${CpuThermalTelemetry.formatMhz(s.avgMhz)} | PEAK: ${CpuThermalTelemetry.formatMhz(s.peakMhz)}",
                    style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                    color = AwardBiosColors.VgaGreen
                )
                Text(
                    text = "GOV  : ${s.primaryGovernor ?: "restricted"} | TEMP: ${s.peakThermalC?.let { String.format(Locale.US, "%.1f C", it) } ?: "restricted"}",
                    style = BiosTextStyles.BodyCompact,
                    color = AwardBiosColors.VgaCyan
                )
                s.restrictedNote?.let {
                    Text(it, style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaLightGray)
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .border(1.dp, AwardBiosColors.VgaCyan)
                    .background(AwardBiosColors.VgaDarkBlue)
                    .clickable { resample() }
                    .testTag("bios_home_cpu_refresh"),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("[ REFRESH SOC PULSE ]", style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold), color = AwardBiosColors.VgaCyan)
            }
        }
    }
}
