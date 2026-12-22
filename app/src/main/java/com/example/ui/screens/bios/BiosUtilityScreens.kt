package com.example.ui.screens.bios

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CommandCategory
import com.example.data.model.ReadinessStatus
import com.example.data.model.RiskLevel
import com.example.ui.components.BiosCommandBlock
import com.example.ui.components.BiosDoubleDivider
import com.example.ui.components.BiosFrameBox
import com.example.ui.theme.AwardBiosColors
import com.example.ui.theme.BiosTextStyles
import com.example.ui.viewmodel.MaestroUiState
import java.util.Locale

@Composable
fun BiosDeviceInfoScreen(
    state: MaestroUiState,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val report = state.deviceReport
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        BiosFrameBox(
            title = "STANDARD READINESS INFO",
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (report != null) {
                    BiosKvLine("VENDOR / MODEL", "${report.manufacturer} ${report.model}")
                    BiosKvLine("DEVICE CODE", report.deviceCode)
                    BiosKvLine("OS / API", "Android ${report.androidVersion} (API ${report.sdkInt})")
                    BiosKvLine("SECURITY PATCH", report.securityPatch)
                    BiosKvLine("CPU ABI", report.primaryAbi)
                    BiosKvLine("RAM / FREE DISK", "${report.totalRamMb} MB / ${String.format(Locale.US, "%.1f GB", report.freeStorageGb)}")
                    BiosKvLine("KERNEL", report.kernelVersion)
                    BiosKvLine("TARGET IMAGE", report.likelyTargetPartition, valueColor = AwardBiosColors.VgaGreen)
                    BiosDoubleDivider()

                    report.specs.forEach { spec ->
                        val statusColor = when (spec.status) {
                            ReadinessStatus.OK -> AwardBiosColors.VgaGreen
                            ReadinessStatus.INFO -> AwardBiosColors.VgaCyan
                            ReadinessStatus.WARN -> AwardBiosColors.VgaYellow
                            ReadinessStatus.DETECTED -> AwardBiosColors.VgaBrightRed
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = spec.label,
                                style = BiosTextStyles.BodyCompact,
                                color = AwardBiosColors.VgaWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = spec.status.biosTag,
                                style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                                color = statusColor
                            )
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .border(1.dp, AwardBiosColors.VgaYellow)
                            .background(AwardBiosColors.VgaRedBar)
                            .clickable(onClick = onRefresh)
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "[ RE-SCAN DEVICE HARDWARE ]",
                            style = BiosTextStyles.Command.copy(fontWeight = FontWeight.Bold),
                            color = AwardBiosColors.VgaYellow
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BiosKvLine(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color = AwardBiosColors.VgaCyan
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "$label :",
            style = BiosTextStyles.BodyCompact,
            color = AwardBiosColors.VgaLightGray
        )
        Text(
            text = "  $value",
            style = BiosTextStyles.Command,
            color = valueColor
        )
    }
}

@Composable
fun BiosCommandsScreen(
    state: MaestroUiState,
    onSelectCategory: (CommandCategory) -> Unit,
    onCopyCommand: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val filtered = state.commands.filter {
        state.selectedCommandCategory == CommandCategory.ALL || it.category == state.selectedCommandCategory
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        BiosFrameBox(
            title = "ADB / FASTBOOT COMMAND REF",
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Retro category filter buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    CommandCategory.entries.take(3).forEach { cat ->
                        BiosFilterTab(
                            label = cat.label.uppercase(),
                            selected = state.selectedCommandCategory == cat,
                            onClick = { onSelectCategory(cat) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    CommandCategory.entries.drop(3).forEach { cat ->
                        BiosFilterTab(
                            label = cat.label.uppercase(),
                            selected = state.selectedCommandCategory == cat,
                            onClick = { onSelectCategory(cat) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                BiosDoubleDivider()

                filtered.forEach { snippet ->
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        BiosCommandBlock(
                            command = snippet.command,
                            label = "${snippet.category.biosLabel} - ${snippet.title}",
                            onCopy = { onCopyCommand(snippet.command, snippet.title) }
                        )
                        Text(
                            text = "  ${snippet.description}",
                            style = BiosTextStyles.BodyCompact,
                            color = AwardBiosColors.VgaLightGray
                        )
                        if (snippet.caution != null) {
                            Text(
                                text = "  ! ${snippet.caution}",
                                style = BiosTextStyles.BodyCompact,
                                color = AwardBiosColors.VgaBrightRed
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BiosFilterTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .border(1.dp, if (selected) AwardBiosColors.VgaYellow else AwardBiosColors.VgaLightGray)
            .background(if (selected) AwardBiosColors.VgaRedBar else AwardBiosColors.VgaDarkBlue)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Text(
            text = label,
            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
            color = if (selected) AwardBiosColors.VgaYellow else AwardBiosColors.VgaWhite,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun BiosPartitionMapScreen(
    state: MaestroUiState,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        BiosFrameBox(
            title = "PARTITION & OVERLAY TABLE",
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "SYSTEMLESS ARCHITECTURE: /system & /vendor remain byte-exact read-only.",
                    style = BiosTextStyles.BodyCompact,
                    color = AwardBiosColors.VgaGreen
                )
                BiosDoubleDivider()
                state.partitions.forEach { part ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                if (part.modifiedBySystemless) AwardBiosColors.VgaYellow else AwardBiosColors.VgaLightGray
                            )
                            .background(AwardBiosColors.VgaDarkBlue)
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "/${part.name}",
                                style = BiosTextStyles.Command.copy(fontWeight = FontWeight.Bold),
                                color = AwardBiosColors.VgaYellow
                            )
                            Text(
                                text = "[${part.biosTag}]",
                                style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                                color = if (part.modifiedBySystemless) AwardBiosColors.VgaBrightRed else AwardBiosColors.VgaGreen
                            )
                        }
                        Text(
                            text = part.era,
                            style = BiosTextStyles.BodyCompact,
                            color = AwardBiosColors.VgaCyan
                        )
                        Text(
                            text = part.role,
                            style = BiosTextStyles.BodyCompact,
                            color = AwardBiosColors.VgaWhite
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BiosSafetyScreen(
    state: MaestroUiState,
    onToggleLegacySu: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        BiosFrameBox(
            title = "SECURITY & RISK WARNINGS",
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            if (state.legacySuEnabled) AwardBiosColors.VgaGreen else AwardBiosColors.VgaCyan
                        )
                        .background(AwardBiosColors.VgaDarkBlue)
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (state.rootAccess.legacySuCompatActive) "Legacy SU [COMPAT ACTIVE]" else "Legacy SU",
                        style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                        color = if (state.legacySuEnabled) AwardBiosColors.VgaGreen else AwardBiosColors.VgaYellow
                    )
                    Text(
                        text = "enable this option and the old superuser by Clockworkmod will be compatible with Rooting Maestro",
                        style = BiosTextStyles.BodyCompact,
                        color = AwardBiosColors.VgaLightGray
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .border(1.dp, if (state.legacySuEnabled) AwardBiosColors.VgaYellow else AwardBiosColors.VgaCyan)
                            .background(if (state.legacySuEnabled) AwardBiosColors.VgaRedBar else AwardBiosColors.VgaDarkBlue)
                            .clickable(onClick = onToggleLegacySu)
                            .padding(horizontal = 8.dp)
                            .testTag("bios_safety_toggle_legacy_su"),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (state.legacySuEnabled) "[ LEGACY SU : ENABLED  ]" else "[ LEGACY SU : DISABLED ]",
                            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                            color = if (state.legacySuEnabled) AwardBiosColors.VgaYellow else AwardBiosColors.VgaWhite
                        )
                    }
                }
                BiosDoubleDivider()
                state.safetyNotices.forEach { notice ->
                    val badgeColor = when (notice.severity) {
                        RiskLevel.CRITICAL -> AwardBiosColors.VgaBrightRed
                        RiskLevel.HIGH -> AwardBiosColors.VgaYellow
                        RiskLevel.MODERATE -> AwardBiosColors.VgaCyan
                        RiskLevel.LOW -> AwardBiosColors.VgaGreen
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, badgeColor)
                            .background(AwardBiosColors.VgaDarkBlue)
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = notice.title,
                                style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                                color = AwardBiosColors.VgaYellow,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "[${notice.severity.label}]",
                                style = BiosTextStyles.BodyCompact,
                                color = badgeColor
                            )
                        }
                        Text(
                            text = notice.description,
                            style = BiosTextStyles.BodyCompact,
                            color = AwardBiosColors.VgaWhite
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BiosTroubleshootScreen(
    state: MaestroUiState,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        BiosFrameBox(
            title = "BOOTLOOP RESCUE & FAQ",
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                state.troubleshootingItems.forEach { item ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, AwardBiosColors.VgaLightGray)
                            .background(AwardBiosColors.VgaDarkBlue)
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = ">> ${item.symptom}",
                            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                            color = AwardBiosColors.VgaYellow
                        )
                        Text(
                            text = "Cause: ${item.cause}",
                            style = BiosTextStyles.BodyCompact,
                            color = AwardBiosColors.VgaCyan
                        )
                        item.fixSteps.forEachIndexed { idx, fix ->
                            Text(
                                text = "  ${idx + 1}) $fix",
                                style = BiosTextStyles.BodyCompact,
                                color = AwardBiosColors.VgaWhite
                            )
                        }
                    }
                }
            }
        }
    }
}
