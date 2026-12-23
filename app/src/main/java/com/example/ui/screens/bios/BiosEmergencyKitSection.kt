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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.repository.EmergencySafeModeKit
import com.example.data.repository.RecoveryScenario
import com.example.ui.components.BiosCommandBlock
import com.example.ui.components.BiosDoubleDivider
import com.example.ui.components.BiosFrameBox
import com.example.ui.theme.AwardBiosColors
import com.example.ui.theme.BiosTextStyles
import com.example.ui.viewmodel.MaestroUiState

@Composable
fun BiosEmergencyKitScreen(
    state: MaestroUiState,
    onCopyCommand: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var scenario by remember { mutableStateOf(RecoveryScenario.BAD_MODULE) }
    var moduleId by remember { mutableStateOf("") }

    val report = state.deviceReport
    val targetPart = (report?.likelyTargetPartition ?: "boot.img").removeSuffix(".img")
    val plan = remember(scenario, report, state.partitionVaultState.activeSlot, moduleId) {
        EmergencySafeModeKit.buildPlan(
            scenario = scenario,
            manufacturer = report?.manufacturer ?: "Android",
            targetPartition = targetPart,
            activeSlotSuffix = state.partitionVaultState.activeSlot,
            moduleIdRaw = moduleId
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        BiosFrameBox(
            title = "EMERGENCY SAFE-MODE KIT [F6]",
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                    RecoveryScenario.entries.take(2).forEach { opt ->
                        val sel = scenario == opt
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .border(1.dp, if (sel) AwardBiosColors.VgaYellow else AwardBiosColors.VgaCyan)
                                .background(if (sel) AwardBiosColors.VgaRedBar else AwardBiosColors.VgaDarkBlue)
                                .clickable { scenario = opt }
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(opt.label.uppercase(), style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold), color = if (sel) AwardBiosColors.VgaYellow else AwardBiosColors.VgaWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                    RecoveryScenario.entries.drop(2).forEach { opt ->
                        val sel = scenario == opt
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .border(1.dp, if (sel) AwardBiosColors.VgaYellow else AwardBiosColors.VgaCyan)
                                .background(if (sel) AwardBiosColors.VgaRedBar else AwardBiosColors.VgaDarkBlue)
                                .clickable { scenario = opt }
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(opt.label.uppercase(), style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold), color = if (sel) AwardBiosColors.VgaYellow else AwardBiosColors.VgaWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                if (scenario == RecoveryScenario.BAD_MODULE) {
                    OutlinedTextField(
                        value = moduleId,
                        onValueChange = { moduleId = it },
                        singleLine = true,
                        label = { Text("Module ID (blank=all)", color = AwardBiosColors.VgaCyan) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = AwardBiosColors.VgaWhite,
                            unfocusedTextColor = AwardBiosColors.VgaWhite,
                            focusedBorderColor = AwardBiosColors.VgaYellow,
                            unfocusedBorderColor = AwardBiosColors.VgaCyan
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                plan.steps.forEachIndexed { i, step ->
                    Text("${i + 1}. $step", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaLightGray)
                }

                BiosCommandBlock(
                    command = plan.primaryCommand,
                    label = "ONE-LINE RECOVERY CMD",
                    onCopy = { onCopyCommand(plan.primaryCommand, "Recovery command") }
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .border(1.dp, AwardBiosColors.VgaYellow)
                        .background(AwardBiosColors.VgaRedBar)
                        .clickable { onCopyCommand(plan.rescueShellScript, "Emergency rescue script") }
                        .testTag("bios_safemode_copy_script"),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("[ COPY RESCUE .SH SCRIPT ]", style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold), color = AwardBiosColors.VgaYellow)
                }

                BiosDoubleDivider()
                Text("KEYS (${plan.hardwareKeys.oemName.uppercase()}):", style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold), color = AwardBiosColors.VgaYellow)
                Text("SAFE MODE : ${plan.hardwareKeys.safeModeCombo}", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaGreen)
                Text("RECOVERY  : ${plan.hardwareKeys.recoveryCombo}", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaCyan)
                Text("BOOTLOADER: ${plan.hardwareKeys.bootloaderCombo}", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaWhite)
            }
        }
    }
}
