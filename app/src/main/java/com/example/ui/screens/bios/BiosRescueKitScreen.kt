package com.example.ui.screens.bios

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.repository.BootRescueTelemetry
import com.example.data.repository.RescueKitInspector
import com.example.ui.components.BiosCommandBlock
import com.example.ui.components.BiosDoubleDivider
import com.example.ui.components.BiosFrameBox
import com.example.ui.theme.AwardBiosColors
import com.example.ui.theme.BiosTextStyles
import com.example.ui.viewmodel.MaestroUiState
import kotlinx.coroutines.launch

private val biosChecklist = listOf(
    "Battery >= 60%",
    "Stock boot/init_boot.img on PC",
    "Build ID matches device OS",
    "Platform-Tools (ADB/Fastboot) ready",
    "User data & 2FA backed up"
)

@Composable
fun BiosRescueKitScreen(
    state: MaestroUiState,
    onCopyCommand: (String, String) -> Unit,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val report = state.deviceReport
    val telemetryState = remember { mutableStateOf<BootRescueTelemetry?>(null) }
    val loadingState = remember { mutableStateOf(true) }
    val slotState = remember { mutableStateOf("current") }
    val checkedState = remember { mutableStateOf(setOf<Int>()) }

    val runProbe: () -> Unit = {
        loadingState.value = true
        scope.launch {
            telemetryState.value = RescueKitInspector.probeBootTelemetry(report)
            loadingState.value = false
        }
    }

    LaunchedEffect(report?.deviceCode, report?.sdkInt) {
        runProbe()
    }

    val oemLinks = remember(report?.manufacturer, report?.model, report?.deviceCode) {
        RescueKitInspector.buildOemRescueLinks(report)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        BiosFrameBox(
            title = "BOOTLOOP & UNBRICK RESCUE KIT",
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .border(1.dp, AwardBiosColors.VgaYellow)
                        .background(AwardBiosColors.VgaRedBar)
                        .clickable(onClick = runProbe)
                        .padding(horizontal = 8.dp)
                        .testTag("bios_rescue_rescan"),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "[ RE-SCAN BOOT & AVB PROPERTIES ]",
                        style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                        color = AwardBiosColors.VgaYellow
                    )
                }

                val info = telemetryState.value
                if (loadingState.value || info == null) {
                    Text(
                        text = "PROBING getprop BOOT / VBMETA STATE...",
                        style = BiosTextStyles.Command,
                        color = AwardBiosColors.VgaYellow
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, AwardBiosColors.VgaCyan)
                            .background(AwardBiosColors.VgaDarkBlue)
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "LIVE BOOT TELEMETRY:",
                            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                            color = AwardBiosColors.VgaYellow
                        )
                        Text(
                            text = "SLOT     : ${info.activeSlot} (A/B: ${info.abUpdateSupported})\n" +
                                "DYNAMIC  : ${info.dynamicPartitions} | TREBLE: ${info.trebleEnabled}\n" +
                                "VERIFIED : ${info.verifiedBootState} | VBMETA: ${info.vbmetaDeviceState}\n" +
                                "LOCK     : ${info.flashLocked} | CRYPTO: ${info.cryptoState}\n" +
                                "TARGET   : ${info.targetPartition}.img\n" +
                                "MODE     : ${info.oemModeSummary}",
                            style = BiosTextStyles.BodyCompact,
                            color = AwardBiosColors.VgaWhite
                        )
                    }

                    BiosDoubleDivider()
                    Text(
                        text = "TARGET SLOT SUFFIX:",
                        style = BiosTextStyles.BodyCompact,
                        color = AwardBiosColors.VgaYellow
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("current" to "CURRENT", "_a" to "SLOT _a", "_b" to "SLOT _b").forEach { (key, label) ->
                            val active = slotState.value == key
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .border(1.dp, if (active) AwardBiosColors.VgaYellow else AwardBiosColors.VgaCyan)
                                    .background(if (active) AwardBiosColors.VgaRedBar else AwardBiosColors.VgaDarkBlue)
                                    .clickable { slotState.value = key }
                                    .testTag("bios_rescue_slot_$key"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                                    color = if (active) AwardBiosColors.VgaYellow else AwardBiosColors.VgaWhite
                                )
                            }
                        }
                    }

                    val commands = remember(info, slotState.value) {
                        RescueKitInspector.buildRescueCommands(info, slotState.value)
                    }
                    commands.forEach { cmd ->
                        BiosCommandBlock(
                            command = cmd.command,
                            label = "[${cmd.badge}] ${cmd.title}",
                            onCopy = { onCopyCommand(cmd.command, cmd.title) }
                        )
                    }
                }

                BiosDoubleDivider()
                Text(
                    text = "PRE-FLASH SAFETY CHECKLIST (${checkedState.value.size}/${biosChecklist.size}):",
                    style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                    color = AwardBiosColors.VgaYellow
                )
                biosChecklist.forEachIndexed { idx, label ->
                    val checked = idx in checkedState.value
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .border(1.dp, if (checked) AwardBiosColors.VgaGreen else AwardBiosColors.VgaLightGray)
                            .background(AwardBiosColors.VgaDarkBlue)
                            .clickable {
                                checkedState.value = if (checked) checkedState.value - idx else checkedState.value + idx
                            }
                            .padding(horizontal = 8.dp)
                            .testTag("bios_rescue_check_$idx"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (checked) "[X] $label" else "[ ] $label",
                            style = BiosTextStyles.BodyCompact,
                            color = if (checked) AwardBiosColors.VgaGreen else AwardBiosColors.VgaWhite
                        )
                    }
                }

                BiosDoubleDivider()
                Text(
                    text = "OEM STOCK FIRMWARE & UNBRICK LINKS:",
                    style = BiosTextStyles.BodyCompact,
                    color = AwardBiosColors.VgaYellow
                )
                oemLinks.forEach { link ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .border(1.dp, AwardBiosColors.VgaCyan)
                            .background(AwardBiosColors.VgaDarkBlue)
                            .clickable { onOpenUrl(link.url) }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "► ${link.title}",
                            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                            color = AwardBiosColors.VgaYellow,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "[OPEN]",
                            style = BiosTextStyles.BodyCompact,
                            color = AwardBiosColors.VgaCyan
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}
