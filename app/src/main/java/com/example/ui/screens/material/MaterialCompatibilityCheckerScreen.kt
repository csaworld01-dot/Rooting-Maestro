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
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.repository.CompatibilityCheckerEngine
import com.example.data.repository.CompatibilityStatus
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.MaestroUiState
import java.util.Locale

@Composable
fun MaterialCompatibilityCheckerScreen(
    state: MaestroUiState,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var customSpec by remember { mutableStateOf("") }
    val report = remember(state.deviceReport, state.exactMatch, state.selectedEngine, customSpec) {
        CompatibilityCheckerEngine.evaluate(
            report = state.deviceReport,
            exactMatch = state.exactMatch,
            selectedEngine = state.selectedEngine,
            customSpecQuery = customSpec
        )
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
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text("Maestro Compatibility Checker", style = MaterialTheme.typography.titleLarge)
                        }
                        Text(
                            text = "${report.deviceSummary} • ${report.androidLabel} • ${report.abiLabel} • Kernel ${report.kernelLabel} • Free: ${String.format(Locale.US, "%.1f GB", report.freeStorageGb)}",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Fingerprint: ${report.fingerprintSummary}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Verified: ${report.verifiedCount} • Probable: ${report.probableCount} • Unknown: ${report.unknownCount}. Model match alone is never treated as verified.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )

                        OutlinedTextField(
                            value = customSpec,
                            onValueChange = { customSpec = it },
                            singleLine = true,
                            label = { Text("Check filename / module / recovery string") },
                            placeholder = { Text("e.g. twrp-codename-android14-6.1-arm64-v8a.img") },
                            modifier = Modifier.fillMaxWidth().testTag("compat_custom_input")
                        )
                    }
                }
            }

            items(report.items, key = { it.id }) { item ->
                val accent = when (item.status) {
                    CompatibilityStatus.VERIFIED -> Color(0xFF10B981)
                    CompatibilityStatus.PROBABLE -> MaterialTheme.colorScheme.primary
                    CompatibilityStatus.UNKNOWN -> Color(0xFFF59E0B)
                    CompatibilityStatus.INCOMPATIBLE -> Color(0xFFEF4444)
                }
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = accent.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = item.status.label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = accent,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Text(item.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        item.missingRequirements.forEach { m ->
                            Text("Missing: $m", style = MaterialTheme.typography.labelSmall, color = Color(0xFFF87171))
                        }
                        item.warnings.forEach { w ->
                            Text("Warning: $w", style = MaterialTheme.typography.labelSmall, color = Color(0xFFFBBF24))
                        }
                        item.sourceUrl?.let { url ->
                            TextButton(onClick = { onOpenUrl(url) }) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Open Original Source")
                            }
                        }
                    }
                }
            }
        }
    }
}
