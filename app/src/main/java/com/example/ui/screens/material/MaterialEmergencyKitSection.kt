package com.example.ui.screens.material

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.PhonelinkSetup
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.example.data.model.DeviceReadinessReport
import com.example.data.repository.EmergencySafeModeKit
import com.example.data.repository.RecoveryScenario
import com.example.ui.components.TerminalCommandBox
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
internal fun MaterialEmergencyKitSection(
    report: DeviceReadinessReport?,
    activeSlotSuffix: String,
    onCopyCommand: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var scenario by remember { mutableStateOf(RecoveryScenario.BAD_MODULE) }
    var moduleId by remember { mutableStateOf("") }

    val targetPart = (report?.likelyTargetPartition ?: "boot.img").removeSuffix(".img")
    val plan = remember(scenario, report, activeSlotSuffix, moduleId) {
        EmergencySafeModeKit.buildPlan(
            scenario = scenario,
            manufacturer = report?.manufacturer ?: "Android",
            targetPartition = targetPart,
            activeSlotSuffix = activeSlotSuffix,
            moduleIdRaw = moduleId
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("lifesaver_safemode_card")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.MedicalServices,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Emergency Safe-Mode Kit",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Feature 6 • Tailored ADB/Fastboot rescue scripts",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RecoveryScenario.entries.forEach { opt ->
                        FilterChip(
                            selected = scenario == opt,
                            onClick = { scenario = opt },
                            label = { Text(opt.label, maxLines = 1) },
                            modifier = Modifier.testTag("safemode_scenario_${opt.name.lowercase()}")
                        )
                    }
                }

                Text(
                    text = plan.scenario.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (scenario == RecoveryScenario.BAD_MODULE) {
                    OutlinedTextField(
                        value = moduleId,
                        onValueChange = { moduleId = it },
                        singleLine = true,
                        label = { Text("Optional module ID to disable (blank = all)") },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("safemode_module_id_input")
                    )
                }

                plan.steps.forEachIndexed { idx, step ->
                    Text(
                        text = "${idx + 1}. $step",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                TerminalCommandBox(
                    command = plan.primaryCommand,
                    label = "ONE-LINE RECOVERY COMMAND",
                    onCopy = { onCopyCommand(plan.primaryCommand, "Recovery command") }
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF0A0F14),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = plan.rescueShellScript,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = Color(0xFF6EE7B7),
                        modifier = Modifier.padding(12.dp)
                    )
                }

                Button(
                    onClick = { onCopyCommand(plan.rescueShellScript, "Emergency rescue script") },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("safemode_copy_script_button")
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Copy Full Rescue .sh Script")
                }
            }
        }

        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.PhonelinkSetup, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Hardware Key Combos (${plan.hardwareKeys.oemName})",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                }
                KeyComboRow("Safe Mode", plan.hardwareKeys.safeModeCombo)
                KeyComboRow("Recovery", plan.hardwareKeys.recoveryCombo)
                KeyComboRow("Bootloader", plan.hardwareKeys.bootloaderCombo)
            }
        }
    }
}

@Composable
private fun KeyComboRow(label: String, combo: String) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = combo,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
