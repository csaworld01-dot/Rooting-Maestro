package com.example.ui.screens.material

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.RootStatusLevel
import com.example.data.repository.BootloopStage
import com.example.data.repository.BootloopStopperConfig
import com.example.data.repository.BootloopStopperManager
import com.example.data.repository.BootloopStopperStatus
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.MaestroUiState
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MaterialBootloopStopperSection(
    state: MaestroUiState,
    onInstallHooks: (BootloopStopperConfig) -> Unit,
    onInspectStatus: () -> Unit,
    onResetCounter: () -> Unit,
    onUninstallHooks: () -> Unit,
    onOpenFastbootGuide: () -> Unit,
    onCopyCommand: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val isRooted = state.rootAccess.status == RootStatusLevel.GRANTED
    var s1 by remember { mutableIntStateOf(4) }
    var s2Gap by remember { mutableIntStateOf(4) }
    var s3Gap by remember { mutableIntStateOf(4) }
    var settleSec by remember { mutableIntStateOf(30) }
    var simBootCount by remember { mutableIntStateOf(0) }
    var showUninstallConfirm by remember { mutableStateOf(false) }

    val config = remember(s1, s2Gap, s3Gap, settleSec) {
        BootloopStopperConfig(
            disableModulesAfter = s1,
            disableModsAfter = s1 + s2Gap,
            fastbootAfter = s1 + s2Gap + s3Gap,
            healthyBootSettleSec = settleSec
        ).normalized()
    }
    val simStage = remember(simBootCount, config) {
        BootloopStopperManager.evaluateStage(simBootCount, config)
    }
    val postFsScript = remember(config) { BootloopStopperManager.generatePostFsDataScript(config) }
    val resetScript = remember(config) { BootloopStopperManager.generateBootResetScript(config) }
    val status: BootloopStopperStatus = state.bootloopStopperStatus

    if (showUninstallConfirm) {
        AlertDialog(
            onDismissRequest = { showUninstallConfirm = false },
            icon = { Icon(Icons.Filled.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Remove Bootloop Stopper?") },
            text = {
                Text("This deletes ${BootloopStopperManager.POST_FS_HOOK_PATH} and ${BootloopStopperManager.SERVICE_RESET_PATH}. Your modules stay untouched.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showUninstallConfirm = false
                        onUninstallHooks()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Remove Hooks")
                }
            },
            dismissButton = {
                TextButton(onClick = { showUninstallConfirm = false }) { Text("Cancel") }
            }
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Overview & Escalation Ladder
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = BorderStroke(
                1.5.dp,
                if (status.installed) Color(0xFF10B981).copy(alpha = 0.65f)
                else MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            )
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = null,
                            tint = if (status.installed) Color(0xFF10B981) else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "3-Stage Bootloop Stopper",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "${config.disableModulesAfter} → Modules off • ${config.disableModsAfter} → All mods off • ${config.fastbootAfter} → FASTBOOT",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = (if (status.installed) Color(0xFF10B981) else Color(0xFFF59E0B)).copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = if (status.installed) "ACTIVE" else "STANDBY",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (status.installed) Color(0xFF10B981) else Color(0xFFF59E0B),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                StageRow(
                    badge = "BOOT #${config.disableModulesAfter}",
                    title = "Stage 1: Disable All Modules",
                    desc = "Touches disable inside /data/adb/modules/* and /data/adb/maestro/modules/*.",
                    accent = Color(0xFFF59E0B)
                )
                StageRow(
                    badge = "BOOT #${config.disableModsAfter}",
                    title = "Stage 2: Disable All Modifications",
                    desc = "Disables post-fs-data.d & service.d scripts (keeps stopper), disables Zygisk, flags mods_disabled.",
                    accent = Color(0xFFF97316)
                )
                StageRow(
                    badge = "BOOT #${config.fastbootAfter}",
                    title = "Stage 3: Auto-Reboot to FASTBOOT",
                    desc = "Triggers reboot bootloader so you can recover immediately via Fastboot.",
                    accent = Color(0xFFEF4444)
                )

                Text(
                    text = "Healthy boot reset: Once sys.boot_completed=1 stays stable for ${config.healthyBootSettleSec}s, the counter resets to 0 automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedButton(
                    onClick = onOpenFastbootGuide,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("stopper_open_fastboot_guide")
                ) {
                    Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open FASTBOOT Guide in Guide Tab")
                }
            }
        }

        // Root Status & One-Tap Install Controls
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Live Hook Status",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    if (state.bootloopStopperBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    }
                }
                Text(
                    text = if (isRooted) status.diagnostic else "Root (uid=0) required for one-tap install. You can still configure thresholds and copy the .sh hooks below.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (isRooted) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = buildString {
                                appendLine("HOOK   : ${if (status.installed) "INSTALLED" else "MISSING"} (post-fs-data.d)")
                                appendLine("RESET  : ${if (status.resetHookInstalled) "INSTALLED" else "MISSING"} (service.d)")
                                appendLine("COUNT  : ${status.currentCount} / ${config.fastbootAfter}")
                                append("FLAG   : ${if (status.modsDisabledFlag) "mods_disabled ACTIVE" else "normal"}")
                                if (status.lastLogLine.isNotBlank()) {
                                    appendLine()
                                    append("LOG    : ${status.lastLogLine}")
                                }
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    Button(
                        onClick = { onInstallHooks(config) },
                        enabled = !state.bootloopStopperBusy,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("stopper_install_button")
                    ) {
                        Icon(Icons.Filled.InstallMobile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (status.installed) "Update Stopper Hooks (${config.disableModulesAfter}/${config.disableModsAfter}/${config.fastbootAfter})" else "Install 3-Stage Bootloop Stopper")
                    }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = onInspectStatus,
                            enabled = !state.bootloopStopperBusy,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("stopper_refresh_button")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Check")
                        }
                        OutlinedButton(
                            onClick = onResetCounter,
                            enabled = !state.bootloopStopperBusy,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("stopper_reset_button")
                        ) {
                            Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Reset Count")
                        }
                        if (status.installed || status.resetHookInstalled) {
                            OutlinedButton(
                                onClick = { showUninstallConfirm = true },
                                enabled = !state.bootloopStopperBusy,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("stopper_uninstall_button")
                            ) {
                                Icon(Icons.Filled.DeleteForever, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Uninstall")
                            }
                        }
                    }
                }
            }
        }

        // Custom Thresholds + Dry-Run Escalation Simulator
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Custom Bootloop Thresholds",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )
                Text("Disable modules after: $s1 bootloop(s)", style = MaterialTheme.typography.bodySmall)
                Slider(
                    value = s1.toFloat(),
                    onValueChange = { s1 = it.roundToInt().coerceIn(2, 10) },
                    valueRange = 2f..10f,
                    steps = 7
                )
                Text("Then disable all modifications after: +$s2Gap more (at #${config.disableModsAfter})", style = MaterialTheme.typography.bodySmall)
                Slider(
                    value = s2Gap.toFloat(),
                    onValueChange = { s2Gap = it.roundToInt().coerceIn(2, 10) },
                    valueRange = 2f..10f,
                    steps = 7
                )
                Text("Then auto-reboot to FASTBOOT after: +$s3Gap more (at #${config.fastbootAfter})", style = MaterialTheme.typography.bodySmall)
                Slider(
                    value = s3Gap.toFloat(),
                    onValueChange = { s3Gap = it.roundToInt().coerceIn(2, 10) },
                    valueRange = 2f..10f,
                    steps = 7
                )
                Text("Healthy boot reset delay: ${settleSec}s", style = MaterialTheme.typography.bodySmall)
                Slider(
                    value = settleSec.toFloat(),
                    onValueChange = { settleSec = it.roundToInt().coerceIn(15, 90) },
                    valueRange = 15f..90f,
                    steps = 14
                )

                val simColor = when (simStage) {
                    BootloopStage.HEALTHY -> Color(0xFF10B981)
                    BootloopStage.DISABLE_MODULES -> Color(0xFFF59E0B)
                    BootloopStage.DISABLE_MODIFICATIONS -> Color(0xFFF97316)
                    BootloopStage.REBOOT_FASTBOOT -> Color(0xFFEF4444)
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = simColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, simColor.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "SIMULATION TEST • Boot #$simBootCount → ${simStage.label}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = simColor
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { simBootCount = (simBootCount + 1).coerceAtMost(config.fastbootAfter + 2) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("stopper_sim_boot")
                            ) {
                                Text("Sim Fail +1")
                            }
                            OutlinedButton(
                                onClick = { simBootCount = 0 },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("stopper_sim_reset")
                            ) {
                                Text("Sim Healthy Boot")
                            }
                        }
                    }
                }
            }
        }

        // Script Export / Copy
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Security, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
                    Text("Export Standalone Shell Hooks", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onCopyCommand(postFsScript, "post-fs-data stopper script") },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("stopper_copy_postfs")
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Stopper .sh", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { onCopyCommand(resetScript, "service.d reset script") },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("stopper_copy_reset")
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Reset .sh", maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun StageRow(
    badge: String,
    title: String,
    desc: String,
    accent: Color
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = accent
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = desc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
