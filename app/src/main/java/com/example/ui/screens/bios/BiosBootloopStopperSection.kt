package com.example.ui.screens.bios

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.RootStatusLevel
import com.example.data.repository.BootloopStopperConfig
import com.example.data.repository.BootloopStopperManager
import com.example.ui.components.BiosDoubleDivider
import com.example.ui.components.BiosFrameBox
import com.example.ui.theme.AwardBiosColors
import com.example.ui.theme.BiosTextStyles
import com.example.ui.viewmodel.MaestroUiState

@Composable
fun BiosBootloopStopperScreen(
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
    val config = remember { BootloopStopperConfig() }
    val status = state.bootloopStopperStatus
    var simCount by remember { mutableIntStateOf(0) }
    var confirmRemove by remember { mutableStateOf(false) }
    val simStage = remember(simCount) { BootloopStopperManager.evaluateStage(simCount, config) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        BiosFrameBox(
            title = "BOOTLOOP STOPPER [F7 • 4/8/12]",
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, if (status.installed) AwardBiosColors.VgaGreen else AwardBiosColors.VgaYellow)
                        .background(AwardBiosColors.VgaDarkBlue)
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "STAGE 1 (#4)  : DISABLE ALL MODULES",
                        style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                        color = AwardBiosColors.VgaYellow
                    )
                    Text(
                        text = "STAGE 2 (#8)  : DISABLE ALL MODIFICATIONS",
                        style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                        color = AwardBiosColors.VgaCyan
                    )
                    Text(
                        text = "STAGE 3 (#12) : AUTO-REBOOT TO FASTBOOT",
                        style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                        color = AwardBiosColors.VgaBrightRed
                    )
                    Text(
                        text = "RESET HOOK    : 0 AFTER HEALTHY BOOT +30s",
                        style = BiosTextStyles.BodyCompact,
                        color = AwardBiosColors.VgaGreen
                    )
                }

                Text(
                    text = if (isRooted) {
                        "STATUS: ${if (status.installed) "INSTALLED" else "MISSING"} | RESET: ${if (status.resetHookInstalled) "OK" else "MISSING"} | COUNT: ${status.currentCount}/12"
                    } else {
                        "STATUS: ROOT REQUIRED FOR AUTO-INSTALL (COPY .SH BELOW)"
                    },
                    style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                    color = if (status.installed) AwardBiosColors.VgaGreen else AwardBiosColors.VgaLightGray
                )

                if (isRooted) {
                    BiosActionBar(
                        label = if (state.bootloopStopperBusy) "[ WORKING... ]" else "[ INSTALL 4/8/12 STOPPER HOOKS ]",
                        highlight = true,
                        onClick = { onInstallHooks(config) },
                        testTag = "bios_stopper_install"
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        BiosActionBar(
                            label = "[ CHECK ]",
                            highlight = false,
                            onClick = onInspectStatus,
                            modifier = Modifier.weight(1f),
                            testTag = "bios_stopper_check"
                        )
                        BiosActionBar(
                            label = "[ RESET 0 ]",
                            highlight = false,
                            onClick = onResetCounter,
                            modifier = Modifier.weight(1f),
                            testTag = "bios_stopper_reset"
                        )
                    }
                    if (status.installed || status.resetHookInstalled) {
                        if (confirmRemove) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                BiosActionBar(
                                    label = "[ YES: REMOVE ]",
                                    highlight = true,
                                    onClick = {
                                        confirmRemove = false
                                        onUninstallHooks()
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                BiosActionBar(
                                    label = "[ CANCEL ]",
                                    highlight = false,
                                    onClick = { confirmRemove = false },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        } else {
                            BiosActionBar(
                                label = "[ UNINSTALL HOOKS ]",
                                highlight = false,
                                onClick = { confirmRemove = true },
                                testTag = "bios_stopper_uninstall"
                            )
                        }
                    }
                }

                BiosDoubleDivider()
                Text(
                    text = "SIM TEST: BOOT #$simCount -> ${simStage.label.uppercase()}",
                    style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                    color = AwardBiosColors.VgaYellow
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    BiosActionBar(
                        label = "[ SIM FAIL +1 ]",
                        highlight = false,
                        onClick = { simCount = (simCount + 1).coerceAtMost(14) },
                        modifier = Modifier.weight(1f),
                        testTag = "bios_stopper_sim_plus"
                    )
                    BiosActionBar(
                        label = "[ SIM HEALTHY ]",
                        highlight = false,
                        onClick = { simCount = 0 },
                        modifier = Modifier.weight(1f),
                        testTag = "bios_stopper_sim_reset"
                    )
                }

                BiosDoubleDivider()
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    BiosActionBar(
                        label = "[ COPY STOPPER.SH ]",
                        highlight = false,
                        onClick = { onCopyCommand(BootloopStopperManager.generatePostFsDataScript(config), "Stopper script") },
                        modifier = Modifier.weight(1f),
                        testTag = "bios_stopper_copy_postfs"
                    )
                    BiosActionBar(
                        label = "[ COPY RESET.SH ]",
                        highlight = false,
                        onClick = { onCopyCommand(BootloopStopperManager.generateBootResetScript(config), "Reset script") },
                        modifier = Modifier.weight(1f),
                        testTag = "bios_stopper_copy_reset"
                    )
                }
                BiosActionBar(
                    label = "[ OPEN FASTBOOT GUIDE ]",
                    highlight = true,
                    onClick = onOpenFastbootGuide,
                    testTag = "bios_stopper_open_fb_guide"
                )
            }
        }
    }
}
