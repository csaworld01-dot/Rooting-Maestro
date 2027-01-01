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
import com.example.data.model.BiosPaletteMode
import com.example.data.model.WebLookupState
import com.example.ui.components.BiosCommandBlock
import com.example.ui.components.BiosDoubleDivider
import com.example.ui.components.BiosFrameBox
import com.example.ui.theme.AwardBiosColors
import com.example.ui.theme.BiosTextStyles
import com.example.ui.viewmodel.MaestroUiState
import java.util.Locale

@Composable
fun BiosLineageFinderScreen(
    state: MaestroUiState,
    onSearchLineage: () -> Unit,
    onPickImageFile: () -> Unit,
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
            title = "LINEAGEOS FINDER [WEB]",
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "API: download.lineageos.org/devices/${codename.lowercase()}",
                    style = BiosTextStyles.BodyCompact,
                    color = AwardBiosColors.VgaCyan
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .border(1.dp, AwardBiosColors.VgaYellow)
                        .background(AwardBiosColors.VgaRedBar)
                        .clickable(onClick = onSearchLineage)
                        .padding(horizontal = 8.dp)
                        .testTag("bios_lineage_scan_button"),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "[ SCAN OFFICIAL LINEAGEOS API ]",
                        style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                        color = AwardBiosColors.VgaYellow
                    )
                }

                when (val ls = state.lineageWebLookup) {
                    is WebLookupState.Idle -> {
                        Text(
                            text = "Press SCAN to query official LineageOS v2 builds for '$codename'.",
                            style = BiosTextStyles.BodyCompact,
                            color = AwardBiosColors.VgaLightGray
                        )
                    }
                    is WebLookupState.Loading -> {
                        Text(
                            text = "QUERYING download.lineageos.org...",
                            style = BiosTextStyles.Command.copy(fontWeight = FontWeight.Bold),
                            color = AwardBiosColors.VgaYellow
                        )
                    }
                    is WebLookupState.Ready -> {
                        val d = ls.data
                        val statusClr = if (d.officialFound) AwardBiosColors.VgaGreen else AwardBiosColors.VgaCyan
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, statusClr)
                                .background(AwardBiosColors.VgaDarkBlue)
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = if (d.officialFound) "OFFICIAL LINEAGEOS ${d.recommendedVersion}!" else "TARGET BRANCH: ${d.recommendedVersion} (A${d.recommendedAndroidVersion})",
                                style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                                color = statusClr
                            )
                            Text(
                                text = d.statusSummary,
                                style = BiosTextStyles.BodyCompact,
                                color = AwardBiosColors.VgaWhite
                            )
                        }

                        if (d.builds.isNotEmpty()) {
                            d.builds.forEach { b ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, AwardBiosColors.VgaGreen)
                                        .background(AwardBiosColors.VgaDarkBlue)
                                        .clickable { onOpenUrl(b.downloadUrl) }
                                        .padding(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "► ${b.fileName} [DL]",
                                        style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                                        color = AwardBiosColors.VgaGreen,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "v${b.version} • ${b.date} • ${String.format(Locale.US, "%.2f GB", b.sizeBytes / (1024.0 * 1024.0 * 1024.0))}",
                                        style = BiosTextStyles.BodyCompact,
                                        color = AwardBiosColors.VgaWhite
                                    )
                                    if (b.sha256 != null) {
                                        Text(
                                            text = "SHA256: ${b.sha256.take(18)}.. [COPY]",
                                            style = BiosTextStyles.BodyCompact,
                                            color = AwardBiosColors.VgaCyan,
                                            modifier = Modifier.clickable { onCopyCommand(b.sha256, "SHA-256") }
                                        )
                                    }
                                }
                            }
                        }

                        BiosCommandBlock(
                            command = d.recoveryFlashCommand,
                            label = "STEP 1: FLASH RECOVERY",
                            onCopy = { onCopyCommand(d.recoveryFlashCommand, "Recovery cmd") }
                        )
                        BiosCommandBlock(
                            command = d.sideloadCommand,
                            label = "STEP 2: SIDELOAD ZIP",
                            onCopy = { onCopyCommand(d.sideloadCommand, "Sideload cmd") }
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .border(1.dp, AwardBiosColors.VgaYellow)
                                .background(AwardBiosColors.VgaDarkBlue)
                                .clickable(onClick = onPickImageFile)
                                .padding(horizontal = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "[ VERIFY LOCAL .IMG / .ZIP SHA-256 ]",
                                style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                                color = AwardBiosColors.VgaYellow
                            )
                        }

                        BiosDoubleDivider()
                        d.searchLinks.forEach { link ->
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
                                Text("[OPEN]", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaCyan)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}

@Composable
fun BiosUnnecessaryLabScreen(
    state: MaestroUiState,
    onSelectPalette: (BiosPaletteMode) -> Unit,
    onToggleScanlines: () -> Unit,
    onRunBench: () -> Unit,
    onUnlockDevFlag: () -> Unit,
    onLockDevFlag: () -> Unit,
    onCopyText: (String, String) -> Unit = { _, _ -> },
    labV14Callbacks: com.example.ui.screens.material.SecretLabV14Callbacks? = null,
    modifier: Modifier = Modifier
) {
    val tapCount = androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val biosRamMsg = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    val biosRootPrank = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    val biosDodge = androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val biosOverlay = androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf(com.example.ui.screens.material.PrankOverlayMode.NONE)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        BiosFrameBox(
            title = "UNNECESSARY FEATURES [LAB v1.4b.1]",
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (labV14Callbacks != null) {
                    BiosSecretLabV14Section(
                        lab = state.secretLab,
                        callbacks = labV14Callbacks
                    )
                }
                // Always-unlocked harmless pranks zone
                Text(
                    text = "PRANKS ZONE [UNLOCKED • 100% HARMLESS]",
                    style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                    color = AwardBiosColors.VgaGreen
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .border(1.dp, AwardBiosColors.VgaCyan)
                            .background(AwardBiosColors.VgaDarkBlue)
                            .clickable {
                                biosRamMsg.value = "PRANKED! +128GB DDR6 downloaded. Real RAM added: 0 MB."
                            }
                            .padding(horizontal = 6.dp)
                            .testTag("bios_prank_ram"),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("[ +128GB RAM ]", style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold), color = AwardBiosColors.VgaCyan)
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .border(1.dp, AwardBiosColors.VgaYellow)
                            .background(AwardBiosColors.VgaDarkBlue)
                            .clickable {
                                biosRootPrank.value = "PRANK! Quantum root bypassed nothing. Zero files touched."
                            }
                            .padding(horizontal = 6.dp)
                            .testTag("bios_prank_root"),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("[ MAGIC ROOT ]", style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold), color = AwardBiosColors.VgaYellow)
                    }
                }
                biosRamMsg.value?.let {
                    Text(it, style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaGreen)
                }
                biosRootPrank.value?.let {
                    Text(it, style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaYellow)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .border(1.dp, AwardBiosColors.VgaBrightRed)
                        .background(AwardBiosColors.VgaRedBar)
                        .clickable {
                            biosDodge.intValue = (biosDodge.intValue + 1) % 4
                        }
                        .padding(horizontal = 8.dp)
                        .testTag("bios_prank_relock"),
                    horizontalArrangement = when (biosDodge.intValue) {
                        1 -> Arrangement.End
                        2 -> Arrangement.Start
                        else -> Arrangement.Center
                    },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when (biosDodge.intValue) {
                            1 -> "[ NOPE! ]"
                            2 -> "[ TOO SLOW! ]"
                            3 -> "[ PRANKED! SAFE ]"
                            else -> "[ RELOCK BOOTLOADER? ]"
                        },
                        style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                        color = AwardBiosColors.VgaYellow
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .border(1.dp, AwardBiosColors.VgaBrightRed)
                            .background(AwardBiosColors.VgaDarkBlue)
                            .clickable {
                                biosOverlay.value = com.example.ui.screens.material.PrankOverlayMode.KERNEL_PANIC
                            }
                            .padding(horizontal = 6.dp)
                            .testTag("bios_prank_panic"),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("[ FAKE PANIC ]", style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold), color = AwardBiosColors.VgaBrightRed)
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .border(1.dp, AwardBiosColors.VgaGreen)
                            .background(AwardBiosColors.VgaDarkBlue)
                            .clickable {
                                biosOverlay.value = com.example.ui.screens.material.PrankOverlayMode.MATRIX_RAIN
                            }
                            .padding(horizontal = 6.dp)
                            .testTag("bios_prank_matrix"),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("[ MATRIX RAIN ]", style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold), color = AwardBiosColors.VgaGreen)
                    }
                }
                BiosDoubleDivider()

                Text(
                    text = if (state.devFlagUnlocked) {
                        "SECRET LAB UNLOCKED  •  MAESTRO_DEV=1"
                    } else {
                        "SECRET LAB LOCKED  •  MAESTRO_DEV=0"
                    },
                    style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                    color = if (state.devFlagUnlocked) AwardBiosColors.VgaGreen else AwardBiosColors.VgaYellow
                )
                BiosDoubleDivider()

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .border(1.dp, if (state.devFlagUnlocked) AwardBiosColors.VgaGreen else AwardBiosColors.VgaYellow)
                        .background(if (state.devFlagUnlocked) AwardBiosColors.VgaDarkBlue else AwardBiosColors.VgaRedBar)
                        .clickable {
                            if (state.devFlagUnlocked) {
                                tapCount.intValue = 0
                                onLockDevFlag()
                            } else {
                                tapCount.intValue++
                                if (tapCount.intValue >= 7) {
                                    tapCount.intValue = 0
                                    onUnlockDevFlag()
                                }
                            }
                        }
                        .padding(horizontal = 8.dp)
                        .testTag("bios_dev_flag_button"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (state.devFlagUnlocked) "MAESTRO_DEV FLAG [TAP TO LOCK]:"
                        else if (tapCount.intValue > 0) "MAESTRO_DEV (${tapCount.intValue}/7 TAPS):"
                        else "MAESTRO_DEV FLAG (TAP 7x):",
                        style = BiosTextStyles.BodyCompact,
                        color = AwardBiosColors.VgaWhite
                    )
                    Text(
                        text = if (state.devFlagUnlocked) "[ ENABLED ]" else "[ LOCKED  ]",
                        style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                        color = if (state.devFlagUnlocked) AwardBiosColors.VgaGreen else AwardBiosColors.VgaYellow
                    )
                }

                if (!state.devFlagUnlocked) {
                    BiosDoubleDivider()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, AwardBiosColors.VgaLightGray)
                            .background(AwardBiosColors.VgaDarkBlue)
                            .padding(8.dp)
                            .testTag("bios_lab_locked_box"),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "ACCESS DENIED — FEATURES LOCKED:",
                            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                            color = AwardBiosColors.VgaBrightRed
                        )
                        Text(
                            text = " [LOCK] CRT Phosphor Palette Mode\n" +
                                " [LOCK] CRT Scanlines Overlay\n" +
                                " [LOCK] SHA-256 CPU Stress Bench\n" +
                                " [LOCK] Mount & Stealth X-Ray (RO)\n" +
                                " [LOCK] Toolchain & PATH Radar (RO)\n" +
                                " [LOCK] module.prop Manifest Linter\n" +
                                " [LOCK] SU Engine Compat Matrix (RO)",
                            style = BiosTextStyles.BodyCompact,
                            color = AwardBiosColors.VgaLightGray
                        )
                        Text(
                            text = "Tap the MAESTRO_DEV row 7 times to unlock.",
                            style = BiosTextStyles.BodyCompact,
                            color = AwardBiosColors.VgaCyan
                        )
                    }
                } else {
                    Text(
                        text = "CRT PHOSPHOR MODE:",
                        style = BiosTextStyles.BodyCompact,
                        color = AwardBiosColors.VgaLightGray
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        BiosPaletteMode.entries.forEach { mode ->
                            val selected = state.biosPaletteMode == mode
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .border(1.dp, if (selected) AwardBiosColors.VgaYellow else AwardBiosColors.VgaLightGray)
                                    .background(if (selected) AwardBiosColors.VgaRedBar else AwardBiosColors.VgaDarkBlue)
                                    .clickable { onSelectPalette(mode) }
                                    .padding(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = mode.label.uppercase(),
                                    style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                                    color = if (selected) AwardBiosColors.VgaYellow else AwardBiosColors.VgaWhite,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .border(1.dp, AwardBiosColors.VgaCyan)
                            .background(AwardBiosColors.VgaDarkBlue)
                            .clickable(onClick = onToggleScanlines)
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("CRT SCANLINES:", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaWhite)
                        Text(
                            text = if (state.biosScanlinesEnabled) "[ ON  ]" else "[ OFF ]",
                            style = BiosTextStyles.Command.copy(fontWeight = FontWeight.Bold),
                            color = if (state.biosScanlinesEnabled) AwardBiosColors.VgaGreen else AwardBiosColors.VgaBrightRed
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .border(1.dp, AwardBiosColors.VgaYellow)
                            .background(AwardBiosColors.VgaRedBar)
                            .clickable(onClick = onRunBench)
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (state.benchRunning) "[ BENCHMARKING CPU... ]" else "[ RUN SHA-256 CPU BENCH ]",
                            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                            color = AwardBiosColors.VgaYellow
                        )
                    }

                    state.benchResult?.let { b ->
                        Text(
                            text = "RESULT: ${b.hashesPerSec} H/s • ${b.hashesComputed} hashes (${b.durationMs} ms) • ${b.availableCores} cores",
                            style = BiosTextStyles.BodyCompact,
                            color = AwardBiosColors.VgaGreen
                        )
                    }

                    BiosMountXRaySection(onCopyText = onCopyText)
                    com.example.ui.screens.material.BiosToolchainRadarSection(onCopyText = onCopyText)
                    com.example.ui.screens.material.BiosModulePropLinterSection(onCopyText = onCopyText)
                    com.example.ui.screens.material.BiosSuCompatMatrixSection(onCopyText = onCopyText)
                }
            }
        }
    }

    if (biosOverlay.value != com.example.ui.screens.material.PrankOverlayMode.NONE) {
        com.example.ui.screens.material.PrankFullScreenOverlay(
            mode = biosOverlay.value,
            onDismiss = {
                biosOverlay.value = com.example.ui.screens.material.PrankOverlayMode.NONE
            }
        )
    }
}

