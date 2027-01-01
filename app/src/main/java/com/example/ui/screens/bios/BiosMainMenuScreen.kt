package com.example.ui.screens.bios

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.Locale
import com.example.data.model.BiosScreen
import com.example.data.model.UiDesignMode
import com.example.data.repository.AndroidApiCompatEngine
import com.example.ui.components.BiosAsciiProgressBar
import com.example.ui.components.BiosDoubleDivider
import com.example.ui.components.BiosFrameBox
import com.example.ui.components.BiosMenuItemRow
import com.example.ui.theme.AwardBiosColors
import com.example.ui.theme.BiosTextStyles
import com.example.ui.viewmodel.MaestroUiState

private data class BiosMenuEntry(
    val index: Int,
    val title: String,
    val rightTag: String,
    val helpText: String,
    val testTag: String
)

@Composable
fun BiosMainMenuScreen(
    state: MaestroUiState,
    onSelectIndex: (Int) -> Unit,
    onNavigate: (BiosScreen) -> Unit,
    onResetProgress: () -> Unit,
    onSwitchDesign: (UiDesignMode) -> Unit,
    onCopyCommand: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val entries = listOf(
        BiosMenuEntry(
            index = 0,
            title = "Root Manager [SU / MODS]",
            rightTag = when {
                state.rootAccess.takeoverActive -> "MAESTRO"
                state.rootAccess.magiskStillHandlingPrompts -> "MAGISK!"
                state.rootAccess.status == com.example.data.model.RootStatusLevel.GRANTED -> "UID=0"
                state.rootAccess.status == com.example.data.model.RootStatusLevel.DENIED_OR_UNAVAILABLE -> "DENIED"
                state.rootAccess.status == com.example.data.model.RootStatusLevel.NOT_ROOTED -> "NO SU"
                else -> "CHECK"
            },
            helpText = "Real root shell & manager: probe su binaries, manage /data/adb/modules, inspect/install local .zip modules, run shell commands & power actions.",
            testTag = "bios_menu_root_manager"
        ),
        BiosMenuEntry(
            index = 1,
            title = "Superuser [ALLOW/DENY]",
            rightTag = when {
                state.rootAccess.takeoverActive -> "MAESTRO"
                state.rootAccess.magiskStillHandlingPrompts -> "MAGISK!"
                else -> "POLICY"
            },
            helpText = "Manage per-app root policies (Allow / Deny / Ask), Remember Forever toggle, Granted/Denied log, and Maestro SU takeover controls.",
            testTag = "bios_menu_superuser"
        ),
        BiosMenuEntry(
            index = 2,
            title = "Web Module Store [HTTPS]",
            rightTag = "GITHUB",
            helpText = "Live GitHub Releases Module Store with direct .zip download links, category filters, and copyable URLs.",
            testTag = "bios_menu_module_store"
        ),
        BiosMenuEntry(
            index = 3,
            title = "Life Saver Suite [WEB]",
            rightTag = "6 TOOLS",
            helpText = "Open 6-item Life Saver menu: LineageOS Finder, TWRP Finder, Rescue Kit, Partition Vault, Pre-Flash Health Check & Safe-Mode Kit.",
            testTag = "bios_menu_file_finder"
        ),
        BiosMenuEntry(
            index = 4,
            title = "Standard Readiness Info",
            rightTag = state.deviceReport?.primaryAbi ?: "SCAN",
            helpText = "Inspect read-only CPU ABI, Android API level, RAM, storage, kernel release, and recommended boot/init_boot target.",
            testTag = "bios_menu_device"
        ),
        BiosMenuEntry(
            index = 5,
            title = "Systemless Root Guide",
            rightTag = "${state.completedCount}/${state.totalStepsCount}",
            helpText = "Complete 8-step Systemless Root setup procedure: backup, OEM unlock, image extraction, patching, flashing, and verification.",
            testTag = "bios_menu_guide"
        ),
        BiosMenuEntry(
            index = 6,
            title = "ADB / Fastboot Commands",
            rightTag = "${state.commands.size} CMD",
            helpText = "Categorized shell command reference with instant clipboard copy for ADB, Fastboot, diagnostics, and rescue.",
            testTag = "bios_menu_commands"
        ),
        BiosMenuEntry(
            index = 7,
            title = "Partition & Boot Map",
            rightTag = "LAYERS",
            helpText = "Review init_boot, boot, system, vendor, vbmeta, and userdata roles in a non-destructive systemless overlay.",
            testTag = "bios_menu_partitions"
        ),
        BiosMenuEntry(
            index = 8,
            title = "Safety & Risk Warnings",
            rightTag = "WARN!",
            helpText = "Critical advisories: mandatory data wipe on unlock, Play Integrity impact, Knox e-fuse, and relock hazards.",
            testTag = "bios_menu_safety"
        ),
        BiosMenuEntry(
            index = 9,
            title = "Bootloop Rescue FAQ",
            rightTag = "FIXES",
            helpText = "Step-by-step recovery routines for module bootloops, stuck splash logos, missing Fastboot drivers, and OTAs.",
            testTag = "bios_menu_troubleshoot"
        ),
        BiosMenuEntry(
            index = 10,
            title = "Unnecessary Features",
            rightTag = "[LAB]",
            helpText = "Secret experimental test lab: CRT Phosphor tints (VGA Blue / IBM Green / Amber), CPU SHA-256 bench & dev flag.",
            testTag = "bios_menu_lab"
        ),
        BiosMenuEntry(
            index = 11,
            title = "Reset Setup Checklist",
            rightTag = "[CLR]",
            helpText = "Load default empty checklist state (clears all marked guide step completions without touching your device).",
            testTag = "bios_menu_reset"
        ),
        BiosMenuEntry(
            index = 12,
            title = "UI Design: [AWARD BIOS]",
            rightTag = "→ M3",
            helpText = "Toggle Rooting Maestro immediately back to the modern Material 3 interface design.",
            testTag = "bios_menu_switch_m3"
        ),
        BiosMenuEntry(
            index = 13,
            title = "UI Design: [APTIO SETUP]",
            rightTag = "→ AMI",
            helpText = "Switch to the flat grey & royal-blue Aptio Setup Utility (AMI UEFI style) interface mode.",
            testTag = "bios_menu_switch_aptio"
        ),
        BiosMenuEntry(
            index = 14,
            title = "Built-in Game Booster",
            rightTag = if (state.gameBooster.activeSnapshot != null) "ACTIVE" else "BOOST",
            helpText = "Real built-in Game Booster (not a module): per-game profiles, Thermal Guard (>45°C / >48°C), auto-restore on exit, and Boost Log.",
            testTag = "bios_menu_game_booster"
        ),
        BiosMenuEntry(
            index = 15,
            title = "Survive-Uninstall Backup",
            rightTag = if (state.backupState.shouldShowSevenDayReminder()) "7D DUE" else "BACKUP",
            helpText = "Export/Import .maestro-backup.zip in Downloads/MaestroBackup (modules, settings, checklist, SU policy, Game Booster profiles, File Manager prefs, Lab). Auto-backup keeps last 3.",
            testTag = "bios_menu_backup_system"
        ),
        BiosMenuEntry(
            index = 16,
            title = "Settings [SAFEGUARD]",
            rightTag = when {
                !state.gameBooster.rootModeSafeguardEnabled -> "WARN!"
                state.gameBooster.makeSafeguardEasier -> "QUICK"
                else -> "SAFE"
            },
            helpText = "Settings -> Safeguard -> Game Booster -> Root Mode -> Safeguard, plus Totally Unrelated -> Make it easier shortcut.",
            testTag = "bios_menu_safeguard_settings"
        ),
        BiosMenuEntry(
            index = 17,
            title = "Remote Control [ADB/TLS]",
            rightTag = if (state.remoteControl.secureListenerActive) "HOSTING" else "${state.remoteControl.trustedDevices.size} DEV",
            helpText = "Authorized USB/Wireless ADB and AES-256-GCM encrypted peer control with pairing code, pinning, allowlist & audit log.",
            testTag = "bios_menu_remote_control"
        ),
        BiosMenuEntry(
            index = 18,
            title = "ADB Terminal [libadb.so]",
            rightTag = when (state.adbTerminal.connectionState) {
                com.example.data.model.AdbConnectionState.CONNECTED -> "CONN"
                com.example.data.model.AdbConnectionState.PAIRING -> "PAIR"
                com.example.data.model.AdbConnectionState.CONNECTING -> "TRY"
                com.example.data.model.AdbConnectionState.UNAUTHORIZED -> "UNAUTH"
                com.example.data.model.AdbConnectionState.ERROR -> "ERR"
                com.example.data.model.AdbConnectionState.DISCONNECTED -> "NO ROOT"
            },
            helpText = "Dedicated standalone ADB-only terminal (pair/connect Wireless Debugging 127.0.0.1, adb shell, no su/root).",
            testTag = "bios_menu_adb_terminal"
        ),
        BiosMenuEntry(
            index = 19,
            title = "Benchmarks [PWR/TMP]",
            rightTag = "TELEM",
            helpText = "Live Power & Multi-Sensor Thermals (V, mA, W, CPU/GPU/BAT) plus CPU/RAM/Crypto/Storage benchmark suite with Vdroop and thermal rise deltas.",
            testTag = "bios_menu_benchmarks"
        )
    )

    val activeHelp = entries.getOrNull(state.selectedBiosMainIndex)?.helpText ?: entries.first().helpText

    val activateEntry: (BiosMenuEntry) -> Unit = { entry ->
        onSelectIndex(entry.index)
        when (entry.index) {
            0 -> onNavigate(BiosScreen.ROOT_MANAGER)
            1 -> onNavigate(BiosScreen.SUPERUSER)
            2 -> onNavigate(BiosScreen.MODULE_STORE)
            3 -> onNavigate(BiosScreen.LIFE_SAVER_MENU)
            4 -> onNavigate(BiosScreen.DEVICE_INFO)
            5 -> onNavigate(BiosScreen.GUIDE_LIST)
            6 -> onNavigate(BiosScreen.COMMANDS)
            7 -> onNavigate(BiosScreen.PARTITION_MAP)
            8 -> onNavigate(BiosScreen.SAFETY)
            9 -> onNavigate(BiosScreen.TROUBLESHOOT)
            10 -> onNavigate(BiosScreen.UNNECESSARY_LAB)
            11 -> onResetProgress()
            12 -> onSwitchDesign(UiDesignMode.MATERIAL3)
            13 -> onSwitchDesign(UiDesignMode.APTIO_BIOS)
            14 -> onNavigate(BiosScreen.GAME_BOOSTER)
            15 -> onNavigate(BiosScreen.BACKUP_SYSTEM)
            16 -> onNavigate(BiosScreen.SAFEGUARD_SETTINGS)
            17 -> onNavigate(BiosScreen.REMOTE_CONTROL)
            18 -> onNavigate(BiosScreen.ADB_TERMINAL)
            19 -> onNavigate(BiosScreen.BENCHMARKS)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (state.rootAccess.takeoverActive || state.rootAccess.magiskStillHandlingPrompts) {
            val isTakenOver = state.rootAccess.takeoverActive
            val bannerColor = if (isTakenOver) AwardBiosColors.VgaGreen else AwardBiosColors.VgaYellow
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .border(1.dp, bannerColor)
                    .background(if (isTakenOver) AwardBiosColors.VgaDarkBlue else AwardBiosColors.VgaRedBar)
                    .clickable { onNavigate(BiosScreen.SUPERUSER) }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag("bios_home_takeover_banner"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isTakenOver) "Running Maestro-su"
                    else "WARNING: Still on Magisk's Superuser",
                    style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                    color = bannerColor
                )
                Text(
                    text = "[OPEN]",
                    style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                    color = AwardBiosColors.VgaWhite
                )
            }
        }
        BiosFrameBox(
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Use 2-column classic Award CMOS layout on wider screens, clean single-column on compact phones
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    if (maxWidth >= 560.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                entries.take(5).forEach { entry ->
                                    BiosMenuItemRow(
                                        label = entry.title,
                                        rightTag = entry.rightTag,
                                        selected = state.selectedBiosMainIndex == entry.index,
                                        onClick = { activateEntry(entry) },
                                        modifier = Modifier.testTag(entry.testTag)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                entries.drop(5).forEach { entry ->
                                    BiosMenuItemRow(
                                        label = entry.title,
                                        rightTag = entry.rightTag,
                                        selected = state.selectedBiosMainIndex == entry.index,
                                        onClick = { activateEntry(entry) },
                                        modifier = Modifier.testTag(entry.testTag)
                                    )
                                }
                            }
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            entries.take(5).forEach { entry ->
                                BiosMenuItemRow(
                                    label = entry.title,
                                    rightTag = entry.rightTag,
                                    selected = state.selectedBiosMainIndex == entry.index,
                                    onClick = { activateEntry(entry) },
                                    modifier = Modifier.testTag(entry.testTag)
                                )
                            }
                            BiosDoubleDivider(modifier = Modifier.padding(vertical = 4.dp))
                            entries.drop(5).forEach { entry ->
                                BiosMenuItemRow(
                                    label = entry.title,
                                    rightTag = entry.rightTag,
                                    selected = state.selectedBiosMainIndex == entry.index,
                                    onClick = { activateEntry(entry) },
                                    modifier = Modifier.testTag(entry.testTag)
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))
                BiosDoubleDivider()
                Spacer(Modifier.height(6.dp))

                // Classic progress readout bar inside main frame
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "SETUP STATUS:",
                        style = BiosTextStyles.BodyCompact,
                        color = AwardBiosColors.VgaLightGray
                    )
                    BiosAsciiProgressBar(progressPercent = state.progressPercent, segments = 10)
                }

                Spacer(Modifier.height(6.dp))
                BiosDoubleDivider()
                Spacer(Modifier.height(6.dp))

                // Classic Bottom Item Help Box
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(AwardBiosColors.VgaDarkBlue)
                        .padding(horizontal = 8.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "Item Help",
                        style = BiosTextStyles.BodyCompact,
                        color = AwardBiosColors.VgaWhite
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = activeHelp,
                        style = BiosTextStyles.Body,
                        color = AwardBiosColors.VgaCyan
                    )
                }
            }
        }

        // CSPRNG Entropy Radar (graduated from Lab)
        val entropyState = remember { mutableStateOf(com.example.ui.screens.material.measureCsprngEntropy()) }
        BiosFrameBox(
            title = "CSPRNG ENTROPY RADAR [LIVE]",
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val (bits, nonce) = entropyState.value
                Text(
                    text = String.format(Locale.US, "ENTROPY: %.3f / 8.000 bits/byte (4 KB sample)", bits),
                    style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                    color = AwardBiosColors.VgaGreen
                )
                Text(
                    text = "NONCE  : ${nonce.take(24)}…",
                    style = BiosTextStyles.BodyCompact,
                    color = AwardBiosColors.VgaCyan
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .border(1.dp, AwardBiosColors.VgaCyan)
                            .background(AwardBiosColors.VgaDarkBlue)
                            .clickable {
                                entropyState.value = com.example.ui.screens.material.measureCsprngEntropy()
                            }
                            .padding(horizontal = 8.dp)
                            .testTag("bios_home_entropy_sample"),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "[ RESAMPLE 4KB ]",
                            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                            color = AwardBiosColors.VgaCyan
                        )
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .border(1.dp, AwardBiosColors.VgaYellow)
                            .background(AwardBiosColors.VgaRedBar)
                            .clickable { onCopyCommand(nonce, "CSPRNG Nonce") }
                            .padding(horizontal = 8.dp)
                            .testTag("bios_home_entropy_copy"),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "[ COPY NONCE ]",
                            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                            color = AwardBiosColors.VgaYellow
                        )
                    }
                }
            }
        }

        // v1.3.8a: Live SoC Clock & Thermal Pulse
        com.example.ui.screens.material.BiosCpuThermalCard()

        // Authentic bottom copyright line
        Text(
            text = "POST OK  •  API ${AndroidApiCompatEngine.effectiveApi(state.deviceReport?.sdkInt ?: 24, state.apiCapOverride)}/${state.deviceReport?.sdkInt ?: "--"}  •  ROOTING MAESTRO v1.4b.1",
            style = BiosTextStyles.BodyCompact,
            color = AwardBiosColors.VgaWhite,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
    }
}
