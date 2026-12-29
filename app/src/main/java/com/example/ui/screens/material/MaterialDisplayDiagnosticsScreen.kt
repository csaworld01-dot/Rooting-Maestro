package com.example.ui.screens.material

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.repository.DisplayDiagnosticsEngine
import java.util.Locale

@Composable
fun MaterialDisplayDiagnosticsScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var report by remember { mutableStateOf(DisplayDiagnosticsEngine.inspect(context)) }
    var testColorIndex by remember { mutableIntStateOf(-1) }

    val testColors = remember {
        listOf(
            "Red" to Color(0xFFFF0000),
            "Green" to Color(0xFF00FF00),
            "Blue" to Color(0xFF0000FF),
            "White" to Color(0xFFFFFFFF),
            "Black" to Color(0xFF000000),
            "Gray 50%" to Color(0xFF808080)
        )
    }

    if (testColorIndex in testColors.indices) {
        val (name, color) = testColors[testColorIndex]
        val textColor = if (color == Color.White || color == Color.Green) Color.Black else Color.White
        BackHandler { testColorIndex = -1 }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(color)
                .clickable {
                    testColorIndex = if (testColorIndex + 1 < testColors.size) testColorIndex + 1 else -1
                }
                .testTag("display_pixel_test_surface"),
            contentAlignment = Alignment.BottomCenter
        ) {
            Text(
                text = "$name (${testColorIndex + 1}/${testColors.size}) — Tap to cycle, Back to exit",
                style = MaterialTheme.typography.labelLarge,
                color = textColor.copy(alpha = 0.72f),
                modifier = Modifier.padding(24.dp)
            )
        }
        return
    }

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
                    Text("Display Diagnostics", style = MaterialTheme.typography.titleLarge)
                    OutlinedButton(
                        onClick = { report = DisplayDiagnosticsEngine.inspect(context) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("display_diag_refresh")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh display diagnostics", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Refresh")
                    }
                }
            }

            item {
                DiagnosticHeaderCard(
                    title = report.displayName,
                    status = report.overallStatus,
                    accessMethod = report.accessMethod,
                    explanation = report.statusExplanation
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
                        Text("Panel Specifications", style = MaterialTheme.typography.titleMedium)
                        TechKvRow("Resolution", "${report.widthPx} × ${report.heightPx} px")
                        TechKvRow("Aspect Ratio", report.aspectRatioLabel)
                        TechKvRow("Density", "${report.densityDpi} dpi")
                        TechKvRow("Physical DPI (X/Y)", String.format(Locale.US, "%.1f / %.1f dpi", report.xdpi, report.ydpi))
                        TechKvRow("Current Refresh Rate", String.format(Locale.US, "%.2f Hz", report.refreshRateHz))
                        TechKvRow("Rotation", report.rotationLabel)
                        TechKvRow("Wide Color Gamut", when (report.wideColorGamutSupported) {
                            true -> "Supported"
                            false -> "Not reported"
                            null -> "Unavailable (API 26+)"
                        })
                        TechKvRow("HDR Capabilities", report.hdrSupportedTypes.ifEmpty { listOf("None / SDR") }.joinToString(", "))
                    }
                }
            }

            if (report.supportedModesSummary.isNotEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Supported Display Modes (${report.supportedModesSummary.size})", style = MaterialTheme.typography.titleSmall)
                            report.supportedModesSummary.forEach { mode ->
                                Text("• $mode", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            item {
                Button(
                    onClick = { testColorIndex = 0 },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("display_start_pixel_test")
                ) {
                    Icon(Icons.Filled.Fullscreen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Start Dead-Pixel & Uniformity Color Test")
                }
            }

            if (report.notes.isNotEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            report.notes.forEach { n ->
                                Text("• $n", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}
