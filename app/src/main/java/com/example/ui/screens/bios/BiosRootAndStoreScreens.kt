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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ModuleBulkAction
import com.example.data.model.ModuleStoreCategory
import com.example.data.model.ModuleStoreLoadState
import com.example.data.model.ModuleZipState
import com.example.data.model.PowerAction
import com.example.data.model.RootStatusLevel
import com.example.data.model.StoreModuleItem
import com.example.data.repository.MaestroSuEngine
import com.example.data.repository.RootShellManager
import com.example.ui.components.BiosDoubleDivider
import com.example.ui.components.BiosFrameBox
import com.example.ui.screens.material.formatBytes
import com.example.ui.theme.AwardBiosColors
import com.example.ui.theme.BiosTextStyles
import com.example.ui.viewmodel.MaestroUiState

@Composable
fun BiosRootManagerScreen(
    state: MaestroUiState,
    onCheckRoot: () -> Unit,
    onRefreshModules: () -> Unit,
    onToggleModuleDisabled: (String, Boolean) -> Unit,
    onToggleModuleRemoval: (String, Boolean) -> Unit = { _, _ -> },
    onDeleteModuleNow: (String) -> Unit = {},
    onSelectModuleRootDir: (String?) -> Unit = {},
    onRunBulkModuleAction: (ModuleBulkAction) -> Unit = {},
    onRunShellCommand: (String) -> Unit,
    onToggleLegacySu: () -> Unit,
    onPowerAction: (PowerAction) -> Unit,
    onUnroot: () -> Unit,
    onBootstrapMaestroSu: () -> Unit,
    onCopyMaestroAsset: (String, String) -> Unit,
    onReinstallFromGitHub: (String) -> Unit = {},
    onSaveGithubRepo: (String) -> Unit = {},
    onPickModuleZip: () -> Unit,
    onInstallInspectedZip: () -> Unit,
    onClearZipState: () -> Unit = {},
    onOpenStore: () -> Unit,
    onCopyCommand: (String, String) -> Unit = { _, _ -> },
    onRefreshShizuku: () -> Unit = {},
    onRequestShizuku: () -> Unit = {},
    onOpenShizukuApp: () -> Unit = {},
    onOpenFileManager: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val access = state.rootAccess
    val isRooted = access.status == RootStatusLevel.GRANTED
    var shellCmd by rememberSaveable { mutableStateOf("id") }
    var confirmUnroot by rememberSaveable { mutableStateOf(false) }
    var confirmDeleteModId by rememberSaveable { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        BiosFrameBox(
            title = "ROOT MANAGER [SU / MODULES]",
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val statusClr = when (access.status) {
                    RootStatusLevel.GRANTED -> AwardBiosColors.VgaGreen
                    RootStatusLevel.DENIED_OR_UNAVAILABLE -> AwardBiosColors.VgaYellow
                    else -> AwardBiosColors.VgaRedBar
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, statusClr)
                        .background(AwardBiosColors.VgaDarkBlue)
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "STATUS  : ${access.status.name} (${access.providerName})",
                        style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                        color = statusClr
                    )
                    Text(
                        text = "SU PATH : ${access.suPathFound ?: "NOT FOUND"}",
                        style = BiosTextStyles.BodyCompact,
                        color = AwardBiosColors.VgaWhite
                    )
                    Text(
                        text = "SELINUX : ${access.selinuxMode}  |  BIN: ${access.installerBinary?.substringAfterLast('/') ?: "NONE"}",
                        style = BiosTextStyles.BodyCompact,
                        color = AwardBiosColors.VgaCyan
                    )
                    Text(
                        text = access.diagnosticMessage,
                        style = BiosTextStyles.BodyCompact,
                        color = AwardBiosColors.VgaLightGray
                    )
                }

                BiosActionBar(
                    label = if (access.status == RootStatusLevel.CHECKING) "[ PROBING SU... ]" else "[ CHECK / REQUEST ROOT ]",
                    highlight = true,
                    onClick = onCheckRoot,
                    testTag = "bios_check_root_button"
                )

                val shz = state.shizukuState
                val shzClr = when {
                    shz.isReady -> AwardBiosColors.VgaGreen
                    shz.binderAlive -> AwardBiosColors.VgaYellow
                    else -> AwardBiosColors.VgaCyan
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, shzClr)
                        .background(AwardBiosColors.VgaDarkBlue)
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "SHIZUKU : ${shz.badgeLabel} (NON-ROOT MODE)",
                        style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                        color = shzClr
                    )
                    Text(
                        text = shz.statusMessage,
                        style = BiosTextStyles.BodyCompact,
                        color = AwardBiosColors.VgaLightGray
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        if (shz.binderAlive && !shz.permissionGranted) {
                            BiosActionBar(
                                label = "[ GRANT SHIZUKU ]",
                                highlight = true,
                                onClick = onRequestShizuku,
                                modifier = Modifier.weight(1f),
                                testTag = "bios_shizuku_grant_btn"
                            )
                        } else {
                            BiosActionBar(
                                label = if (shz.installed) "[ OPEN SHIZUKU ]" else "[ GET SHIZUKU ]",
                                highlight = false,
                                onClick = onOpenShizukuApp,
                                modifier = Modifier.weight(1f),
                                testTag = "bios_shizuku_open_btn"
                            )
                        }
                        BiosActionBar(
                            label = "[ FILE MGR ]",
                            highlight = false,
                            onClick = onOpenFileManager,
                            modifier = Modifier.weight(1f),
                            testTag = "bios_open_file_mgr_btn"
                        )
                    }
                    BiosActionBar(
                        label = "[ REFRESH SHIZUKU ]",
                        highlight = false,
                        onClick = onRefreshShizuku,
                        testTag = "bios_shizuku_refresh_btn"
                    )
                }

                if (isRooted) {
                    if (!confirmUnroot) {
                        BiosActionBar(
                            label = if (state.unrootRunning) "[ UNROOTING... ]" else "[ UNROOT DEVICE ]",
                            highlight = false,
                            onClick = { if (!state.unrootRunning) confirmUnroot = true },
                            testTag = "bios_unroot_button"
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, AwardBiosColors.VgaYellow)
                                .background(AwardBiosColors.VgaRedBar)
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "CONFIRM ${access.providerName.uppercase()} UNROOT CLEANUP?",
                                style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                                color = AwardBiosColors.VgaYellow
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                BiosActionBar(
                                    label = "[ YES: UNROOT ]",
                                    highlight = true,
                                    onClick = {
                                        confirmUnroot = false
                                        onUnroot()
                                    },
                                    modifier = Modifier.weight(1f),
                                    testTag = "bios_confirm_unroot_button"
                                )
                                BiosActionBar(
                                    label = "[ CANCEL ]",
                                    highlight = false,
                                    onClick = { confirmUnroot = false },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                state.unrootOutput?.let { out ->
                    Text(
                        text = "UNROOT LOG: ${out.take(360)}",
                        style = BiosTextStyles.BodyCompact,
                        color = AwardBiosColors.VgaYellow
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    BiosActionBar(
                        label = "[ PICK .ZIP ]",
                        highlight = false,
                        onClick = onPickModuleZip,
                        modifier = Modifier.weight(1f),
                        testTag = "bios_pick_zip_button"
                    )
                    BiosActionBar(
                        label = "[ WEB STORE ]",
                        highlight = false,
                        onClick = onOpenStore,
                        modifier = Modifier.weight(1f),
                        testTag = "bios_open_store_button"
                    )
                }

                when (val zs = state.moduleZipState) {
                    is ModuleZipState.Inspected -> {
                        val info = zs.info
                        val hookFlags = buildList {
                            if (info.hasCustomizeScript) add("customize")
                            if (info.hasPostFsData) add("post-fs-data")
                            if (info.hasServiceScript) add("service")
                            if (info.hasZygisk) add("zygisk")
                            if (info.hasSystemOverlay) add("system/")
                        }.joinToString(", ").ifBlank { "none" }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, if (info.propLintErrors > 0) AwardBiosColors.VgaBrightRed else AwardBiosColors.VgaYellow)
                                .background(AwardBiosColors.VgaDarkBlue)
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "ZIP: ${info.moduleName ?: info.fileName} (${formatBytes(info.fileSizeBytes)})",
                                style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                                color = AwardBiosColors.VgaYellow
                            )
                            Text(
                                text = "LINT: ${info.propLintSummary ?: if (info.hasModuleProp) "module.prop OK" else "NO module.prop"} | HOOKS: $hookFlags",
                                style = BiosTextStyles.BodyCompact,
                                color = if (info.propLintErrors > 0) AwardBiosColors.VgaBrightRed else AwardBiosColors.VgaGreen
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            if (isRooted && info.hasModuleProp) {
                                BiosActionBar(
                                    label = "[ INSTALL MODULE ]",
                                    highlight = true,
                                    onClick = onInstallInspectedZip,
                                    modifier = Modifier.weight(1f),
                                    testTag = "bios_install_zip_button"
                                )
                            }
                            BiosActionBar(
                                label = "[ CLEAR ]",
                                highlight = false,
                                onClick = onClearZipState,
                                modifier = Modifier.weight(0.5f),
                                testTag = "bios_clear_zip_button"
                            )
                        }
                    }
                    is ModuleZipState.Installing -> {
                        Text(
                            text = "INSTALLING ${zs.info.fileName}...",
                            style = BiosTextStyles.Command.copy(fontWeight = FontWeight.Bold),
                            color = AwardBiosColors.VgaYellow
                        )
                    }
                    is ModuleZipState.InstallFinished -> {
                        Text(
                            text = "INSTALL EXIT=${zs.exitCode}: ${zs.output.take(220)}",
                            style = BiosTextStyles.BodyCompact,
                            color = if (zs.exitCode == 0) AwardBiosColors.VgaGreen else AwardBiosColors.VgaYellow
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            BiosActionBar(
                                label = "[ COPY LOG ]",
                                highlight = false,
                                onClick = { onCopyCommand(zs.output, "Install log") },
                                modifier = Modifier.weight(1f),
                                testTag = "bios_copy_install_log"
                            )
                            BiosActionBar(
                                label = "[ CLEAR ]",
                                highlight = false,
                                onClick = onClearZipState,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    else -> Unit
                }

                BiosDoubleDivider()
                state.maestroBundleInfo?.let { b ->
                    Text(
                        text = "ENGINE  : ${b.version}",
                        style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                        color = when {
                            state.rootAccess.takeoverActive -> AwardBiosColors.VgaGreen
                            state.rootAccess.magiskStillHandlingPrompts -> AwardBiosColors.VgaYellow
                            else -> AwardBiosColors.VgaCyan
                        }
                    )
                    Text(
                        text = when {
                            state.rootAccess.takeoverActive -> "HANDLER : Running Maestro-su (TAKEOVER ACTIVE)"
                            state.rootAccess.magiskStillHandlingPrompts -> "HANDLER : WARNING: Still on Magisk's Superuser"
                            else -> "HANDLER : STANDBY"
                        },
                        style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                        color = when {
                            state.rootAccess.takeoverActive -> AwardBiosColors.VgaGreen
                            state.rootAccess.magiskStillHandlingPrompts -> AwardBiosColors.VgaYellow
                            else -> AwardBiosColors.VgaLightGray
                        }
                    )
                    Text(
                        text = "SOCKET  : @${b.socketName} | HOME: ${b.homeDir}",
                        style = BiosTextStyles.BodyCompact,
                        color = AwardBiosColors.VgaCyan
                    )
                    Text(
                        text = "C SHA256: ${b.sourceSha256.take(20)}…",
                        style = BiosTextStyles.BodyCompact,
                        color = AwardBiosColors.VgaLightGray
                    )
                    Text(
                        text = if (b.binaryBundled) "BINARY  : BUNDLED (${b.binaryAssetName})"
                        else "BINARY  : NOT IN APK (CI/NDK needed for ${b.deviceAbi})",
                        style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                        color = if (b.binaryBundled) AwardBiosColors.VgaGreen else AwardBiosColors.VgaYellow
                    )
                    if (isRooted) {
                        BiosActionBar(
                            label = if (state.maestroBootstrapRunning) "[ BOOTSTRAPPING... ]" else "[ BOOTSTRAP & TAKE OVER SU ]",
                            highlight = true,
                            onClick = onBootstrapMaestroSu,
                            testTag = "bios_bootstrap_maestro_button"
                        )
                    }
                    BiosMaestroReinstallSection(
                        state = state,
                        onReinstallFromGitHub = onReinstallFromGitHub,
                        onSaveGithubRepo = onSaveGithubRepo,
                        onInstallBundled = onBootstrapMaestroSu,
                        onCheckRoot = onCheckRoot
                    )
                    state.maestroBootstrapLog?.let { log ->
                        Text(
                            text = log.take(240),
                            style = BiosTextStyles.BodyCompact,
                            color = AwardBiosColors.VgaGreen
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        BiosActionBar(
                            label = "[ COPY .C ]",
                            highlight = false,
                            onClick = { onCopyMaestroAsset("maestro_su/maestro_su.c", "maestro_su.c") },
                            modifier = Modifier.weight(1f)
                        )
                        BiosActionBar(
                            label = "[ COPY .SH ]",
                            highlight = false,
                            onClick = { onCopyMaestroAsset("maestro_su/install_maestro_su.sh", "install_maestro_su.sh") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                BiosDoubleDivider()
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
                    BiosActionBar(
                        label = if (state.legacySuEnabled) "[ LEGACY SU : ENABLED  ]" else "[ LEGACY SU : DISABLED ]",
                        highlight = state.legacySuEnabled,
                        onClick = onToggleLegacySu,
                        testTag = "bios_toggle_legacy_su"
                    )
                }

                BiosDoubleDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${state.effectiveModuleRootDir} (${state.installedModules.size})",
                        style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                        color = AwardBiosColors.VgaYellow,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (isRooted) {
                        Text(
                            text = "[REFRESH]",
                            style = BiosTextStyles.BodyCompact,
                            color = AwardBiosColors.VgaCyan,
                            modifier = Modifier
                                .clickable(onClick = onRefreshModules)
                                .padding(horizontal = 6.dp, vertical = 14.dp)
                                .testTag("bios_refresh_modules_button")
                        )
                    }
                }
                // Directory switcher
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                    BiosActionBar(
                        label = if (state.selectedModuleRootDir == null) "[*AUTO*]" else "[ AUTO ]",
                        highlight = state.selectedModuleRootDir == null,
                        onClick = { onSelectModuleRootDir(null) },
                        modifier = Modifier.weight(1f),
                        testTag = "bios_mod_dir_auto"
                    )
                    BiosActionBar(
                        label = if (state.selectedModuleRootDir == RootShellManager.DEFAULT_MODULE_DIR) "[*ADB*]" else "[ ADB ]",
                        highlight = state.selectedModuleRootDir == RootShellManager.DEFAULT_MODULE_DIR,
                        onClick = { onSelectModuleRootDir(RootShellManager.DEFAULT_MODULE_DIR) },
                        modifier = Modifier.weight(1f),
                        testTag = "bios_mod_dir_adb"
                    )
                    BiosActionBar(
                        label = if (state.selectedModuleRootDir == MaestroSuEngine.MAESTRO_MODULES_DIR) "[*MAEST*]" else "[ MAEST ]",
                        highlight = state.selectedModuleRootDir == MaestroSuEngine.MAESTRO_MODULES_DIR,
                        onClick = { onSelectModuleRootDir(MaestroSuEngine.MAESTRO_MODULES_DIR) },
                        modifier = Modifier.weight(1f),
                        testTag = "bios_mod_dir_maestro"
                    )
                }
                if (!isRooted) {
                    Text(
                        text = "ROOT (uid=0) REQUIRED TO LIST/TOGGLE/FLASH MODULES.",
                        style = BiosTextStyles.BodyCompact,
                        color = AwardBiosColors.VgaLightGray
                    )
                } else if (state.installedModules.isEmpty()) {
                    Text(
                        text = "NO MODULES FOUND IN ${state.effectiveModuleRootDir}.",
                        style = BiosTextStyles.BodyCompact,
                        color = AwardBiosColors.VgaLightGray
                    )
                } else {
                    val disabledCnt = state.installedModules.count { it.isDisabled }
                    val queuedCnt = state.installedModules.count { it.isMarkedForRemoval }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                        BiosActionBar(
                            label = "[ DISABLE ALL ]",
                            highlight = false,
                            onClick = { onRunBulkModuleAction(ModuleBulkAction.DISABLE_ALL) },
                            modifier = Modifier.weight(1f),
                            testTag = "bios_modules_disable_all"
                        )
                        if (disabledCnt > 0) {
                            BiosActionBar(
                                label = "[ ENABLE ($disabledCnt) ]",
                                highlight = false,
                                onClick = { onRunBulkModuleAction(ModuleBulkAction.ENABLE_ALL) },
                                modifier = Modifier.weight(1f),
                                testTag = "bios_modules_enable_all"
                            )
                        }
                        if (queuedCnt > 0) {
                            BiosActionBar(
                                label = "[ UNDO ($queuedCnt) ]",
                                highlight = false,
                                onClick = { onRunBulkModuleAction(ModuleBulkAction.CLEAR_REMOVALS) },
                                modifier = Modifier.weight(1f),
                                testTag = "bios_modules_clear_rem"
                            )
                        }
                    }
                    state.installedModules.forEach { mod ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    1.dp,
                                    if (mod.isMarkedForRemoval) AwardBiosColors.VgaBrightRed else AwardBiosColors.VgaCyan
                                )
                                .background(AwardBiosColors.VgaDarkBlue)
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${mod.name} (${mod.version})",
                                    style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                                    color = AwardBiosColors.VgaWhite,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = when {
                                        mod.isMarkedForRemoval -> "[RM-BOOT]"
                                        mod.isDisabled -> "[OFF]"
                                        else -> "[ ON ]"
                                    },
                                    style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                                    color = when {
                                        mod.isMarkedForRemoval -> AwardBiosColors.VgaBrightRed
                                        mod.isDisabled -> AwardBiosColors.VgaYellow
                                        else -> AwardBiosColors.VgaGreen
                                    }
                                )
                            }
                            if (confirmDeleteModId == mod.id) {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                                    BiosActionBar(
                                        label = "[ YES: RM -RF ]",
                                        highlight = true,
                                        onClick = {
                                            confirmDeleteModId = null
                                            onDeleteModuleNow(mod.id)
                                        },
                                        modifier = Modifier.weight(1f),
                                        testTag = "bios_confirm_del_${mod.id}"
                                    )
                                    BiosActionBar(
                                        label = "[ CANCEL ]",
                                        highlight = false,
                                        onClick = { confirmDeleteModId = null },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            } else {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                                    BiosActionBar(
                                        label = if (mod.isDisabled) "[ ENABLE ]" else "[ DISABLE ]",
                                        highlight = false,
                                        onClick = { onToggleModuleDisabled(mod.id, !mod.isDisabled) },
                                        modifier = Modifier.weight(1f)
                                    )
                                    BiosActionBar(
                                        label = if (mod.isMarkedForRemoval) "[ UNDO RM ]" else "[ RM BOOT ]",
                                        highlight = false,
                                        onClick = { onToggleModuleRemoval(mod.id, !mod.isMarkedForRemoval) },
                                        modifier = Modifier.weight(1f)
                                    )
                                    BiosActionBar(
                                        label = "[ DEL NOW ]",
                                        highlight = false,
                                        onClick = { confirmDeleteModId = mod.id },
                                        modifier = Modifier.weight(1f),
                                        testTag = "bios_del_now_${mod.id}"
                                    )
                                }
                            }
                        }
                    }
                }

                BiosDoubleDivider()
                Text(
                    text = if (isRooted) "SHELL (su -c)" else "SHELL (sh -c, unprivileged)",
                    style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                    color = AwardBiosColors.VgaYellow
                )
                OutlinedTextField(
                    value = shellCmd,
                    onValueChange = { shellCmd = it },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = AwardBiosColors.VgaWhite,
                        unfocusedTextColor = AwardBiosColors.VgaWhite,
                        focusedBorderColor = AwardBiosColors.VgaYellow,
                        unfocusedBorderColor = AwardBiosColors.VgaCyan
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                BiosActionBar(
                    label = if (state.shellRunning) "[ EXECUTING... ]" else "[ RUN COMMAND ]",
                    highlight = true,
                    onClick = { onRunShellCommand(shellCmd) }
                )
                state.shellHistory.take(2).forEach { entry ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(AwardBiosColors.VgaDarkBlue)
                            .border(1.dp, AwardBiosColors.VgaLightGray)
                            .padding(6.dp)
                    ) {
                        Text(
                            text = "${if (entry.asRoot) "#" else "$"} ${entry.command} [exit ${entry.exitCode}]",
                            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                            color = AwardBiosColors.VgaCyan
                        )
                        val body = (entry.stdout + "\n" + entry.stderr).trim().ifBlank { "(no output)" }
                        Text(
                            text = body.take(400),
                            style = BiosTextStyles.BodyCompact,
                            color = AwardBiosColors.VgaWhite
                        )
                    }
                }

                com.example.ui.components.BiosFlashComposerSection(onCopyCommand = onCopyCommand)

                if (isRooted) {
                    BiosDoubleDivider()
                    Text("POWER:", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaYellow)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        PowerAction.entries.forEach { act ->
                            BiosActionBar(
                                label = "[${act.label.removePrefix("Reboot ").uppercase().take(6)}]",
                                highlight = false,
                                onClick = { onPowerAction(act) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BiosModuleStoreScreen(
    state: MaestroUiState,
    onSelectCategory: (ModuleStoreCategory) -> Unit,
    onRefresh: () -> Unit,
    onDownloadModule: (StoreModuleItem) -> Unit,
    onCopyUrl: (String, String) -> Unit,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        BiosFrameBox(
            title = "WEB MODULE STORE [GITHUB API]",
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                    ModuleStoreCategory.entries.take(4).forEach { cat ->
                        val sel = state.moduleStoreCategory == cat
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .border(1.dp, if (sel) AwardBiosColors.VgaYellow else AwardBiosColors.VgaCyan)
                                .background(if (sel) AwardBiosColors.VgaRedBar else AwardBiosColors.VgaDarkBlue)
                                .clickable { onSelectCategory(cat) },
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = cat.label.uppercase(),
                                style = BiosTextStyles.BodyCompact,
                                color = if (sel) AwardBiosColors.VgaYellow else AwardBiosColors.VgaWhite,
                                maxLines = 1
                            )
                        }
                    }
                }

                BiosActionBar(
                    label = "[ REFRESH LIVE GITHUB STORE ]",
                    highlight = true,
                    onClick = onRefresh,
                    testTag = "bios_store_refresh_button"
                )

                when (val ls = state.moduleStoreState) {
                    is ModuleStoreLoadState.Idle -> Text(
                        text = "Press REFRESH to fetch direct module .zip links from GitHub.",
                        style = BiosTextStyles.BodyCompact,
                        color = AwardBiosColors.VgaLightGray
                    )
                    is ModuleStoreLoadState.Loading -> Text(
                        text = "QUERYING api.github.com...",
                        style = BiosTextStyles.Command.copy(fontWeight = FontWeight.Bold),
                        color = AwardBiosColors.VgaYellow
                    )
                    is ModuleStoreLoadState.Error -> Text(
                        text = "ERROR: ${ls.message}",
                        style = BiosTextStyles.BodyCompact,
                        color = AwardBiosColors.VgaYellow
                    )
                    is ModuleStoreLoadState.Ready -> {
                        Text(
                            text = ls.sourceSummary,
                            style = BiosTextStyles.BodyCompact,
                            color = AwardBiosColors.VgaGreen
                        )
                        ls.items.take(10).forEach { mod ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, AwardBiosColors.VgaCyan)
                                    .background(AwardBiosColors.VgaDarkBlue)
                                    .padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "${mod.name} (${mod.latestVersion}) ★${mod.stars}",
                                    style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                                    color = AwardBiosColors.VgaYellow
                                )
                                Text(
                                    text = mod.description,
                                    style = BiosTextStyles.BodyCompact,
                                    color = AwardBiosColors.VgaWhite,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val link = mod.directDownloadUrl ?: mod.releasePageUrl
                                Text(
                                    text = mod.assetName ?: "Releases Page",
                                    style = BiosTextStyles.BodyCompact,
                                    color = if (mod.directDownloadUrl != null) AwardBiosColors.VgaGreen else AwardBiosColors.VgaCyan,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                    BiosActionBar(
                                        label = if (mod.directDownloadUrl != null) "[ DL .ZIP ]" else "[ OPEN ]",
                                        highlight = true,
                                        onClick = { onDownloadModule(mod) },
                                        modifier = Modifier.weight(1f)
                                    )
                                    BiosActionBar(
                                        label = "[ COPY URL ]",
                                        highlight = false,
                                        onClick = { onCopyUrl(link, "${mod.name} URL") },
                                        modifier = Modifier.weight(1f)
                                    )
                                    BiosActionBar(
                                        label = "[ REPO ]",
                                        highlight = false,
                                        onClick = { onOpenUrl(mod.repoUrl) },
                                        modifier = Modifier.weight(0.8f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun BiosActionBar(
    label: String,
    highlight: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String? = null
) {
    val base = modifier
        .fillMaxWidth()
        .heightIn(min = 48.dp)
        .border(1.dp, if (highlight) AwardBiosColors.VgaYellow else AwardBiosColors.VgaCyan)
        .background(if (highlight) AwardBiosColors.VgaRedBar else AwardBiosColors.VgaDarkBlue)
        .clickable(onClick = onClick)
        .padding(horizontal = 6.dp)
    Row(
        modifier = if (testTag != null) base.testTag(testTag) else base,
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
            color = if (highlight) AwardBiosColors.VgaYellow else AwardBiosColors.VgaWhite,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
