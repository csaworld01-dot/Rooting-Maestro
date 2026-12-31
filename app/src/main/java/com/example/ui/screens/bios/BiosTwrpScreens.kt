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
import com.example.data.model.BiosScreen
import com.example.data.model.WebLookupState
import com.example.ui.components.BiosCommandBlock
import com.example.ui.components.BiosDoubleDivider
import com.example.ui.components.BiosFrameBox
import com.example.ui.components.BiosMenuItemRow
import com.example.ui.theme.AwardBiosColors
import com.example.ui.theme.BiosTextStyles
import com.example.ui.viewmodel.MaestroUiState

@Composable
fun BiosLifeSaverMenuScreen(
    state: MaestroUiState,
    onOpenRootFinder: () -> Unit,
    onOpenTwrpFinder: () -> Unit,
    onOpenRescueKit: () -> Unit,
    onOpenPartitionVault: () -> Unit,
    onOpenPreFlashHealth: () -> Unit = {},
    onOpenEmergencyKit: () -> Unit = {},
    onOpenBootloopStopper: () -> Unit = {},
    onOpenKernelInspector: () -> Unit = {},
    onOpenDebloater: () -> Unit = {},
    onOpenPropTweaker: () -> Unit = {},
    onOpenLogViewer: () -> Unit = {},
    onOpenSuConflictDoctor: () -> Unit = {},
    onOpenApiCompat: () -> Unit = {},
    onOpenSystemSnapshot: () -> Unit = {},
    onOpenAppAuditor: () -> Unit = {},
    onOpenFileManager: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        BiosFrameBox(
            title = "LIFE SAVER MENU [16 TOOLS]",
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Select recovery or finder tool for ${state.deviceReport?.manufacturer ?: "Android"} ${state.deviceReport?.model ?: "Device"}:",
                    style = BiosTextStyles.BodyCompact,
                    color = AwardBiosColors.VgaLightGray
                )
                BiosDoubleDivider()

                BiosMenuItemRow(
                    label = "1. LineageOS Finder [WEB]",
                    rightTag = "ROM API",
                    selected = true,
                    onClick = onOpenRootFinder,
                    modifier = Modifier.testTag("bios_lifesaver_root")
                )
                Text(
                    text = "   Queries official LineageOS v2 API for codename '${state.deviceReport?.deviceCode ?: "device"}' + SHA-256 & sideload cmds.",
                    style = BiosTextStyles.BodyCompact,
                    color = AwardBiosColors.VgaCyan
                )

                BiosDoubleDivider(modifier = Modifier.padding(vertical = 2.dp))

                BiosMenuItemRow(
                    label = "2. TWRP Recovery Finder",
                    rightTag = "[WEB]",
                    selected = false,
                    onClick = onOpenTwrpFinder,
                    labelColor = AwardBiosColors.VgaGreen,
                    modifier = Modifier.testTag("bios_lifesaver_twrp")
                )
                Text(
                    text = "   Checks dl.twrp.me live for codename '${state.deviceReport?.deviceCode ?: "device"}' + install cmds & XDA search.",
                    style = BiosTextStyles.BodyCompact,
                    color = AwardBiosColors.VgaCyan
                )

                BiosDoubleDivider(modifier = Modifier.padding(vertical = 2.dp))

                BiosMenuItemRow(
                    label = "3. Bootloop & Unbrick Kit",
                    rightTag = "[RESCUE]",
                    selected = false,
                    onClick = onOpenRescueKit,
                    labelColor = AwardBiosColors.VgaYellow,
                    modifier = Modifier.testTag("bios_lifesaver_rescue")
                )
                Text(
                    text = "   Live getprop slot/AVB probe, Fastboot rescue command builder, checklist & OEM stock firmware links.",
                    style = BiosTextStyles.BodyCompact,
                    color = AwardBiosColors.VgaCyan
                )

                BiosDoubleDivider(modifier = Modifier.padding(vertical = 2.dp))

                BiosMenuItemRow(
                    label = "4. Partition Dumper & Vault",
                    rightTag = "[ROOT]",
                    selected = false,
                    onClick = onOpenPartitionVault,
                    labelColor = AwardBiosColors.VgaGreen,
                    modifier = Modifier.testTag("bios_lifesaver_vault")
                )
                Text(
                    text = "   Dumps boot/init_boot, recovery, vbmeta & dtbo to Android/media/com.aistudio.rootingmaestro.xkmvqp/backups/ with size & SHA-256 check.",
                    style = BiosTextStyles.BodyCompact,
                    color = AwardBiosColors.VgaCyan
                )

                BiosDoubleDivider(modifier = Modifier.padding(vertical = 2.dp))

                BiosMenuItemRow(
                    label = "5. Pre-Flash Health Check",
                    rightTag = "[RO]",
                    selected = false,
                    onClick = onOpenPreFlashHealth,
                    labelColor = AwardBiosColors.VgaCyan,
                    modifier = Modifier.testTag("bios_lifesaver_health")
                )
                Text(
                    text = "   Audits A/B slot, Virtual A/B, AVB lock state, dm-verity, KMI, battery & free /data storage.",
                    style = BiosTextStyles.BodyCompact,
                    color = AwardBiosColors.VgaCyan
                )

                BiosDoubleDivider(modifier = Modifier.padding(vertical = 2.dp))

                BiosMenuItemRow(
                    label = "6. Safe-Mode & Rescue Kit",
                    rightTag = "[SCRIPT]",
                    selected = false,
                    onClick = onOpenEmergencyKit,
                    labelColor = AwardBiosColors.VgaYellow,
                    modifier = Modifier.testTag("bios_lifesaver_safemode")
                )
                Text(
                    text = "   Generates ADB/Fastboot recovery commands, module-disable .sh script & OEM hardware key combos.",
                    style = BiosTextStyles.BodyCompact,
                    color = AwardBiosColors.VgaCyan
                )

                BiosDoubleDivider(modifier = Modifier.padding(vertical = 2.dp))

                BiosMenuItemRow(
                    label = "7. Bootloop Stopper",
                    rightTag = "[4/8/12]",
                    selected = false,
                    onClick = onOpenBootloopStopper,
                    labelColor = AwardBiosColors.VgaBrightRed,
                    modifier = Modifier.testTag("bios_lifesaver_stopper")
                )
                Text(
                    text = "   4 loops -> disable modules | 8 -> disable all mods | 12 -> auto-reboot to FASTBOOT mode.",
                    style = BiosTextStyles.BodyCompact,
                    color = AwardBiosColors.VgaCyan
                )

                BiosDoubleDivider(modifier = Modifier.padding(vertical = 2.dp))

                BiosMenuItemRow(
                    label = "8. Kernel & SELinux Health",
                    rightTag = "[SETENF]",
                    selected = false,
                    onClick = onOpenKernelInspector,
                    labelColor = AwardBiosColors.VgaGreen,
                    modifier = Modifier.testTag("bios_lifesaver_kernel")
                )
                Text(
                    text = "   Live SELinux mode, uname -a, AVB/dm-verity, ro.build props & temporary setenforce 0/1 toggle.",
                    style = BiosTextStyles.BodyCompact,
                    color = AwardBiosColors.VgaCyan
                )

                BiosDoubleDivider(modifier = Modifier.padding(vertical = 2.dp))

                BiosMenuItemRow(
                    label = "9. Rooted Debloater / Freeze",
                    rightTag = "[PM]",
                    selected = false,
                    onClick = onOpenDebloater,
                    labelColor = AwardBiosColors.VgaCyan,
                    modifier = Modifier.testTag("bios_lifesaver_debloater")
                )
                Text(
                    text = "   Freeze or uninstall OEM bloatware for user 0, plus Frozen/Removed restore tab.",
                    style = BiosTextStyles.BodyCompact,
                    color = AwardBiosColors.VgaCyan
                )

                BiosDoubleDivider(modifier = Modifier.padding(vertical = 2.dp))

                BiosMenuItemRow(
                    label = "10. System Prop Tweaker",
                    rightTag = "[BAK]",
                    selected = false,
                    onClick = onOpenPropTweaker,
                    labelColor = AwardBiosColors.VgaYellow,
                    modifier = Modifier.testTag("bios_lifesaver_props")
                )
                Text(
                    text = "   Search getprop & override via resetprop/service.d with mandatory auto-backup.",
                    style = BiosTextStyles.BodyCompact,
                    color = AwardBiosColors.VgaCyan
                )

                BiosDoubleDivider(modifier = Modifier.padding(vertical = 2.dp))

                BiosMenuItemRow(
                    label = "11. Live logcat & dmesg",
                    rightTag = "[LOGS]",
                    selected = false,
                    onClick = onOpenLogViewer,
                    labelColor = AwardBiosColors.VgaGreen,
                    modifier = Modifier.testTag("bios_lifesaver_logs")
                )
                Text(
                    text = "   Real-time kernel/Android logs with All/Errors/Root filters, Pause, Clear & .txt export.",
                    style = BiosTextStyles.BodyCompact,
                    color = AwardBiosColors.VgaCyan
                )

                BiosDoubleDivider(modifier = Modifier.padding(vertical = 2.dp))

                BiosMenuItemRow(
                    label = "12. SU Binary Conflict Doctor",
                    rightTag = "[DIAG]",
                    selected = false,
                    onClick = onOpenSuConflictDoctor,
                    labelColor = AwardBiosColors.VgaYellow,
                    modifier = Modifier.testTag("bios_lifesaver_su_doctor")
                )
                Text(
                    text = "   Scans maestro-su, Magisk, KernelSU, APatch paths, \$PATH priority & daemon health.",
                    style = BiosTextStyles.BodyCompact,
                    color = AwardBiosColors.VgaCyan
                )

                BiosDoubleDivider(modifier = Modifier.padding(vertical = 2.dp))

                BiosMenuItemRow(
                    label = "13. Android API Compat Engine",
                    rightTag = "[API ${state.apiCompatProfile.effectiveMaxApi}]",
                    selected = false,
                    onClick = onOpenApiCompat,
                    labelColor = AwardBiosColors.VgaGreen,
                    modifier = Modifier.testTag("bios_lifesaver_api_compat")
                )
                Text(
                    text = "   Detects Android version/SDK and caps runtime API calls (e.g. Android 7.1.2 -> API 25).",
                    style = BiosTextStyles.BodyCompact,
                    color = AwardBiosColors.VgaCyan
                )

                BiosDoubleDivider(modifier = Modifier.padding(vertical = 2.dp))

                BiosMenuItemRow(
                    label = "14. System Snapshot & Diff",
                    rightTag = "[JSON]",
                    selected = false,
                    onClick = onOpenSystemSnapshot,
                    labelColor = AwardBiosColors.VgaCyan,
                    modifier = Modifier.testTag("bios_lifesaver_snapshot")
                )
                Text(
                    text = "   Saves JSON device/module baselines and diffs changes against live system.",
                    style = BiosTextStyles.BodyCompact,
                    color = AwardBiosColors.VgaCyan
                )

                BiosDoubleDivider(modifier = Modifier.padding(vertical = 2.dp))

                BiosMenuItemRow(
                    label = "15. Root App & Perm Auditor",
                    rightTag = "[AUDIT]",
                    selected = false,
                    onClick = onOpenAppAuditor,
                    labelColor = AwardBiosColors.VgaBrightRed,
                    modifier = Modifier.testTag("bios_lifesaver_app_auditor")
                )
                Text(
                    text = "   Scans user apps for sensitive perms, debuggable/sideloaded flags & root grants.",
                    style = BiosTextStyles.BodyCompact,
                    color = AwardBiosColors.VgaCyan
                )

                BiosDoubleDivider(modifier = Modifier.padding(vertical = 2.dp))

                BiosMenuItemRow(
                    label = "16. Built-in File Manager",
                    rightTag = "[FILES]",
                    selected = false,
                    onClick = onOpenFileManager,
                    labelColor = AwardBiosColors.VgaGreen,
                    modifier = Modifier.testTag("bios_lifesaver_file_manager")
                )
                Text(
                    text = "   Browse, edit text, copy/move/chmod/delete via Root, Shizuku (non-root), or Local.",
                    style = BiosTextStyles.BodyCompact,
                    color = AwardBiosColors.VgaCyan
                )

                BiosDoubleDivider(modifier = Modifier.padding(vertical = 2.dp))
                Text(
                    text = "ESC: Return to CMOS Main Menu",
                    style = BiosTextStyles.BodyCompact,
                    color = AwardBiosColors.VgaLightGray
                )
            }
        }
    }
}

@Composable
fun BiosTwrpFinderScreen(
    state: MaestroUiState,
    onSearchTwrp: () -> Unit,
    onCopyCommand: (String, String) -> Unit,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val codename = state.deviceReport?.deviceCode ?: "unknown"
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        BiosFrameBox(
            title = "TWRP RECOVERY FINDER [WEB]",
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "TARGET: dl.twrp.me/${codename.lowercase()}/",
                    style = BiosTextStyles.Command,
                    color = AwardBiosColors.VgaCyan
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .border(1.dp, AwardBiosColors.VgaYellow)
                        .background(AwardBiosColors.VgaRedBar)
                        .clickable(onClick = onSearchTwrp)
                        .padding(horizontal = 8.dp)
                        .testTag("bios_twrp_scan_button"),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "[ SCAN TWRP WEB INDEX ]",
                        style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                        color = AwardBiosColors.VgaYellow
                    )
                }

                when (val twrp = state.twrpWebLookup) {
                    is WebLookupState.Idle -> {
                        Text(
                            text = "Press SCAN to query official Team Win Recovery Project index.",
                            style = BiosTextStyles.BodyCompact,
                            color = AwardBiosColors.VgaLightGray
                        )
                    }
                    is WebLookupState.Loading -> {
                        Text(
                            text = "CONTACTING dl.twrp.me... PLEASE WAIT",
                            style = BiosTextStyles.Command.copy(fontWeight = FontWeight.Bold),
                            color = AwardBiosColors.VgaYellow
                        )
                    }
                    is WebLookupState.Ready -> {
                        val data = twrp.data
                        val statusColor = if (data.officialFound) AwardBiosColors.VgaGreen else AwardBiosColors.VgaCyan
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, statusColor)
                                .background(AwardBiosColors.VgaDarkBlue)
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = if (data.officialFound) "OFFICIAL TWRP DETECTED!" else "NO OFFICIAL INDEX MATCH",
                                style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                                color = statusColor
                            )
                            Text(
                                text = data.statusSummary,
                                style = BiosTextStyles.BodyCompact,
                                color = AwardBiosColors.VgaWhite
                            )
                        }

                        if (data.builds.isNotEmpty()) {
                            BiosDoubleDivider()
                            Text(
                                text = "DISCOVERED BUILDS:",
                                style = BiosTextStyles.BodyCompact,
                                color = AwardBiosColors.VgaYellow
                            )
                            data.builds.forEach { build ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .border(1.dp, AwardBiosColors.VgaGreen)
                                        .background(AwardBiosColors.VgaDarkBlue)
                                        .clickable { onOpenUrl(build.pageUrl) }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = build.fileName,
                                        style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                                        color = AwardBiosColors.VgaGreen,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "[DL]",
                                        style = BiosTextStyles.BodyCompact,
                                        color = AwardBiosColors.VgaYellow
                                    )
                                }
                            }
                        }

                        BiosCommandBlock(
                            command = data.installCommand,
                            label = "INSTALL (${data.flashMethod})",
                            onCopy = { onCopyCommand(data.installCommand, "TWRP install cmd") }
                        )
                        BiosCommandBlock(
                            command = data.altCommand,
                            label = "ALTERNATIVE / POST-FLASH",
                            onCopy = { onCopyCommand(data.altCommand, "TWRP alt cmd") }
                        )

                        data.notes.forEachIndexed { idx, note ->
                            Text(
                                text = " ${idx + 1}. $note",
                                style = BiosTextStyles.BodyCompact,
                                color = AwardBiosColors.VgaLightGray
                            )
                        }

                        BiosDoubleDivider()
                        Text(
                            text = "WEB & XDA SEARCH LINKS:",
                            style = BiosTextStyles.BodyCompact,
                            color = AwardBiosColors.VgaLightGray
                        )
                        data.searchLinks.forEach { link ->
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
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}
