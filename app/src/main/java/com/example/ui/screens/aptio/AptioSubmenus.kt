package com.example.ui.screens.aptio

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.border
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BackupScope
import com.example.data.model.RootStatusLevel
import com.example.data.model.ShellExecutionBackend
import com.example.data.repository.BenchmarkRunRecord
import com.example.data.repository.BenchmarkTelemetrySummary
import com.example.data.repository.PowerThermalSnapshot
import com.example.data.repository.PowerThermalTelemetryEngine
import com.example.data.repository.SurviveUninstallBackupEngine
import com.example.data.repository.TechnicianBenchmarksEngine
import com.example.ui.viewmodel.MaestroUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
internal fun AptioSubmenuContent(
    submenu: AptioSubmenu,
    state: MaestroUiState,
    onToggleStep: (String) -> Unit,
    onOpenGameBoosterM3: () -> Unit,
    onUndoAllBoosts: () -> Unit,
    onExportBackup: (BackupScope) -> Unit,
    onImportBackup: () -> Unit,
    onRequestToggleSafeguard: (Boolean) -> Unit = {},
    onSetMakeEasier: (Boolean) -> Unit = {},
    labV14Callbacks: com.example.ui.screens.material.SecretLabV14Callbacks? = null,
    remoteCallbacks: com.example.ui.screens.material.RemoteControlCallbacks? = null,
    adbCallbacks: com.example.ui.screens.material.AdbTerminalCallbacks? = null,
    onOpenAdbTerminal: (() -> Unit)? = null,
    execPrivileged: ((String) -> String?)? = null,
    onBack: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(AptioColors.RoyalBlue)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        AptioText(
            text = submenu.title,
            size = 16.sp,
            lineHeight = 17.sp,
            color = AptioColors.PureWhite,
            modifier = Modifier
                .weight(1f)
                .padding(end = 6.dp)
        )
        AptioText(
            text = "[Back]",
            size = 16.sp,
            lineHeight = 17.sp,
            color = AptioColors.PureWhite,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    role = Role.Button
                ) { onBack() }
                .padding(horizontal = 6.dp, vertical = 8.dp)
                .testTag("aptio_submenu_back")
        )
    }
    Spacer(Modifier.height(6.dp))

    when (submenu) {
        AptioSubmenu.DEVICE_SPECS -> {
            val specs = state.deviceReport?.specs.orEmpty()
            if (specs.isEmpty()) {
                AptioText(
                    text = "Hardware telemetry unavailable. Select Refresh Hardware Info on Main tab.",
                    size = 15.sp,
                    color = AptioColors.PureBlack
                )
            }
            specs.forEach { spec ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    AptioText(
                        text = spec.label,
                        size = 15.sp,
                        color = AptioColors.DarkGrey,
                        modifier = Modifier
                            .weight(0.42f)
                            .padding(end = 6.dp)
                    )
                    AptioText(
                        text = spec.value,
                        size = 15.sp,
                        color = AptioColors.PureBlack,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(0.58f)
                    )
                }
            }
        }
        AptioSubmenu.GUIDE_STEPS -> {
            state.steps.forEach { step ->
                val done = step.id in state.completedStepIds
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() }
                        ) { onToggleStep(step.id) }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AptioText(
                        text = "${step.stepNumber}. ${step.shortTitle}",
                        size = 15.sp,
                        color = AptioColors.RoyalBlue,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 6.dp)
                    )
                    AptioText(
                        text = if (done) "[DONE]" else "[TODO]",
                        size = 15.sp,
                        color = AptioColors.PureBlack
                    )
                }
            }
        }
        AptioSubmenu.PARTITION_MAP -> {
            state.partitions.forEach { part ->
                Column(modifier = Modifier.padding(vertical = 3.dp)) {
                    AptioText(
                        text = "${part.name}  [${if (part.modifiedBySystemless) "MOD" else "RO"}]",
                        size = 15.sp,
                        color = AptioColors.RoyalBlue
                    )
                    AptioText(
                        text = part.role,
                        size = 14.sp,
                        color = AptioColors.PureBlack
                    )
                }
            }
        }
        AptioSubmenu.SHELL_OUTPUT -> {
            if (state.shellHistory.isEmpty()) {
                AptioText(
                    text = "No shell commands executed yet. Use Advanced -> Run Quick 'id' Check or the Home Shell/Terminal in Material 3.",
                    size = 15.sp,
                    color = AptioColors.PureBlack
                )
            } else {
                state.shellHistory.take(5).forEach { entry ->
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        AptioText(
                            text = "${if (entry.asRoot) "#" else "$"} ${entry.command} [rc=${entry.exitCode}]",
                            size = 15.sp,
                            color = AptioColors.RoyalBlue
                        )
                        if (entry.stdout.isNotBlank()) {
                            AptioText(
                                text = entry.stdout.take(400),
                                size = 14.sp,
                                color = AptioColors.PureBlack
                            )
                        }
                        if (entry.stderr.isNotBlank()) {
                            AptioText(
                                text = entry.stderr.take(200),
                                size = 14.sp,
                                color = AptioColors.DarkGrey
                            )
                        }
                    }
                }
            }
        }
        AptioSubmenu.SUPERUSER_POLICIES -> {
            if (state.superuserPolicies.isEmpty()) {
                AptioText(
                    text = "No saved Superuser app policies recorded yet.",
                    size = 15.sp,
                    color = AptioColors.PureBlack
                )
            } else {
                state.superuserPolicies.forEach { pol ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        AptioText(
                            text = pol.appName.ifBlank { pol.packageName },
                            size = 15.sp,
                            color = AptioColors.RoyalBlue,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 6.dp)
                        )
                        AptioText(
                            text = "[${pol.decision.name}]",
                            size = 15.sp,
                            color = AptioColors.PureBlack
                        )
                    }
                }
            }
        }
        AptioSubmenu.SAFETY_NOTICES -> {
            state.safetyNotices.forEach { notice ->
                Column(modifier = Modifier.padding(vertical = 3.dp)) {
                    AptioText(
                        text = "[${notice.severity.label}] ${notice.title}",
                        size = 15.sp,
                        color = AptioColors.RoyalBlue
                    )
                    AptioText(
                        text = notice.description,
                        size = 14.sp,
                        color = AptioColors.PureBlack
                    )
                }
            }
        }
        AptioSubmenu.GAME_BOOSTER -> {
            val gb = state.gameBooster
            val isRooted = state.rootAccess.status == RootStatusLevel.GRANTED
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AptioText(
                    text = "BUILT-IN GAME BOOSTER (NOT A MODULE)",
                    size = 15.sp,
                    color = AptioColors.RoyalBlue
                )
                AptioText(
                    text = "Privilege   : ${if (isRooted) "ROOT (${state.rootAccess.providerName.ifBlank { "SU" }})" else "LIMITED - Root for FULL Booster"}\n" +
                        "Thermal     : ${gb.currentTempC?.let { String.format(Locale.US, "%.1f C", it) } ?: "N/A"} (>45C Balanced, >48C Restore)\n" +
                        "Saved Prof. : ${gb.profiles.size} game profile(s)\n" +
                        "Active Boost: ${gb.activeSnapshot?.let { "${it.appLabel} [${it.profile.title}]" } ?: "None"}\n" +
                        "Audit Logs  : ${gb.logs.size} entry(s)",
                    size = 14.sp,
                    lineHeight = 16.sp,
                    color = AptioColors.PureBlack
                )
                if (isRooted && !gb.rootModeSafeguardEnabled) {
                    AptioText(
                        text = "[WARNING] Root Mode Safeguard is DISABLED! Hardware thermal & critical system guards stay ACTIVE.",
                        size = 14.sp,
                        lineHeight = 16.sp,
                        color = AptioColors.RoyalBlue,
                        modifier = Modifier.testTag("aptio_gb_safeguard_warning")
                    )
                } else if (isRooted) {
                    AptioText(
                        text = "Safeguard   : ENABLED (System, thermal & stock max caps)",
                        size = 14.sp,
                        lineHeight = 16.sp,
                        color = AptioColors.PureBlack
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AptioDialogButton(
                        text = "[ Open Booster ]",
                        focused = true,
                        tag = "aptio_open_gb_m3",
                        onClick = onOpenGameBoosterM3
                    )
                    if (gb.activeSnapshot != null) {
                        AptioDialogButton(
                            text = "[ Undo All ]",
                            focused = false,
                            tag = "aptio_gb_undo_all",
                            onClick = onUndoAllBoosts
                        )
                    }
                }
            }
        }
        AptioSubmenu.BACKUP_RESTORE -> {
            val bs = state.backupState
            val lastAuto = SurviveUninstallBackupEngine.formatTimestamp(bs.lastAutoBackupMs)
            val lastManual = SurviveUninstallBackupEngine.formatTimestamp(bs.lastManualExportMs)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AptioText(
                    text = "SURVIVE-UNINSTALL BACKUP SYSTEM",
                    size = 15.sp,
                    color = AptioColors.RoyalBlue
                )
                AptioText(
                    text = "Target      : Downloads/MaestroBackup\n" +
                        "Auto-Backup : $lastAuto (${bs.autoBackupCount}/3)\n" +
                        "Last Export : $lastManual",
                    size = 14.sp,
                    lineHeight = 16.sp,
                    color = AptioColors.PureBlack
                )
                if (bs.shouldShowSevenDayReminder()) {
                    AptioText(
                        text = "[!] ${bs.reminderText()}",
                        size = 14.sp,
                        color = AptioColors.RoyalBlue
                    )
                }
                bs.statusMessage?.let { msg ->
                    AptioText(
                        text = "Status: $msg",
                        size = 14.sp,
                        color = AptioColors.DarkGrey
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AptioDialogButton(
                        text = "[ Export All ]",
                        focused = true,
                        tag = "aptio_export_all_backup",
                        onClick = { onExportBackup(BackupScope.ALL) }
                    )
                    AptioDialogButton(
                        text = "[ Import ZIP ]",
                        focused = false,
                        tag = "aptio_import_backup",
                        onClick = onImportBackup
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AptioDialogButton(
                        text = "[ Modules ]",
                        focused = false,
                        tag = "aptio_export_modules_backup",
                        onClick = { onExportBackup(BackupScope.MODULES) }
                    )
                    AptioDialogButton(
                        text = "[ Settings ]",
                        focused = false,
                        tag = "aptio_export_settings_backup",
                        onClick = { onExportBackup(BackupScope.SETTINGS) }
                    )
                }
                AptioDialogButton(
                    text = "[ Game Booster Profiles ]",
                    focused = false,
                    tag = "aptio_export_gb_backup",
                    onClick = { onExportBackup(BackupScope.GAME_BOOSTER) }
                )
                bs.lastRestoreResult?.let { report ->
                    Spacer(Modifier.height(4.dp))
                    AptioText(
                        text = "RESTORE CHECK: ${report.summaryHeadline}",
                        size = 14.sp,
                        color = AptioColors.RoyalBlue
                    )
                    report.errorMessage?.let { err ->
                        AptioText(
                            text = "ERROR: $err",
                            size = 14.sp,
                            color = AptioColors.PureBlack
                        )
                    }
                    report.items.forEach { item ->
                        AptioText(
                            text = "${item.status.biosTag} ${item.category} - ${item.name}: ${item.reason ?: item.actual}",
                            size = 13.sp,
                            color = AptioColors.PureBlack
                        )
                    }
                }
            }
        }
        AptioSubmenu.SAFEGUARD_SETTINGS -> {
            val safeguardOn = state.gameBooster.rootModeSafeguardEnabled
            val shortcutOn = state.gameBooster.makeSafeguardEasier
            var depth by rememberSaveable { mutableIntStateOf(0) } // 0=Safeguard, 1=Game Booster, 2=Root Mode
            val breadcrumb = when (depth) {
                0 -> "Settings > Safeguard"
                1 -> "Settings > Safeguard > Game Booster"
                else -> "Settings > Safeguard > Game Booster > Root Mode"
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AptioText(
                    text = breadcrumb,
                    size = 14.sp,
                    color = AptioColors.RoyalBlue
                )
                if (!safeguardOn) {
                    AptioText(
                        text = "[WARNING] Root Mode Safeguard is DISABLED. Hardware thermal & critical system protections remain ACTIVE.",
                        size = 13.sp,
                        lineHeight = 15.sp,
                        color = AptioColors.PureBlack,
                        modifier = Modifier.testTag("aptio_safeguard_warning")
                    )
                }
                when (depth) {
                    0 -> {
                        AptioDialogButton(
                            text = if (safeguardOn) "[ Game Booster (ON) ]" else "[ Game Booster (WARN!) ]",
                            focused = true,
                            tag = "aptio_sg_open_gb",
                            onClick = { depth = 1 }
                        )
                    }
                    1 -> {
                        AptioDialogButton(
                            text = if (safeguardOn) "[ Root Mode (SAFE) ]" else "[ Root Mode (WARN!) ]",
                            focused = true,
                            tag = "aptio_sg_open_root",
                            onClick = { depth = 2 }
                        )
                        AptioDialogButton(
                            text = "[ < Back to Safeguard ]",
                            focused = false,
                            tag = "aptio_sg_back_0",
                            onClick = { depth = 0 }
                        )
                    }
                    else -> {
                        AptioDialogButton(
                            text = if (safeguardOn) "[ Safeguard: ENABLED ]" else "[ Safeguard: DISABLED ]",
                            focused = true,
                            tag = "aptio_sg_toggle_root",
                            onClick = { onRequestToggleSafeguard(!safeguardOn) }
                        )
                        AptioText(
                            text = "Protects critical processes, CPU/GPU stock max limits, thermal trip points, and game oom_score_adj.",
                            size = 13.sp,
                            lineHeight = 15.sp,
                            color = AptioColors.DarkGrey
                        )
                        Spacer(Modifier.height(4.dp))
                        AptioText(
                            text = "--- Totally Unrelated ---",
                            size = 14.sp,
                            color = AptioColors.RoyalBlue
                        )
                        AptioDialogButton(
                            text = if (shortcutOn) "[ Make it easier: ON ]" else "[ Make it easier: OFF ]",
                            focused = false,
                            tag = "aptio_sg_toggle_make_easier",
                            onClick = { onSetMakeEasier(!shortcutOn) }
                        )
                        AptioText(
                            text = "Exposes Root Mode Safeguard directly on the Security tab.",
                            size = 13.sp,
                            lineHeight = 15.sp,
                            color = AptioColors.DarkGrey
                        )
                        AptioDialogButton(
                            text = "[ < Back to Game Booster ]",
                            focused = false,
                            tag = "aptio_sg_back_1",
                            onClick = { depth = 1 }
                        )
                    }
                }
            }
        }
        AptioSubmenu.SECRET_LAB_V14 -> {
            val lab = state.secretLab
            val cb = labV14Callbacks
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                AptioText(
                    text = "v1.4a DIAGNOSTIC SUITE (READ-ONLY)",
                    size = 15.sp,
                    color = AptioColors.RoyalBlue
                )
                com.example.data.model.SecretLabToolId.entries.forEach { tool ->
                    val active = lab.selectedTool == tool
                    AptioDialogButton(
                        text = "${if (active) ">" else " "} ${tool.shortTitle}",
                        focused = active,
                        tag = "aptio_lab_${tool.name.lowercase()}",
                        onClick = { cb?.onSelectTool?.invoke(tool) }
                    )
                }
                Spacer(Modifier.height(4.dp))
                when (lab.selectedTool) {
                    com.example.data.model.SecretLabToolId.STORAGE_ANALYZER -> {
                        AptioDialogButton("[ Run Storage Scan ]", true, "aptio_lab_run_storage") { cb?.onRunStorage?.invoke() }
                        lab.storageReport?.let { r ->
                            AptioText("Free: ${r.base.availableBytes / (1024 * 1024)} MB / ${r.base.totalBytes / (1024 * 1024)} MB", size = 14.sp, color = AptioColors.PureBlack)
                        }
                    }
                    com.example.data.model.SecretLabToolId.APP_COMPAT_MATRIX -> {
                        AptioDialogButton("[ Scan App Compat ]", true, "aptio_lab_run_compat") { cb?.onRunAppCompat?.invoke(false) }
                        lab.appCompatReport?.let { r ->
                            AptioText("OK:${r.okCount} WARN:${r.warningCount} BAD:${r.incompatibleCount}", size = 14.sp, color = AptioColors.PureBlack)
                        }
                    }
                    com.example.data.model.SecretLabToolId.BATTERY_HISTORY -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AptioDialogButton("[ Sample ]", true, "aptio_lab_bat_once") { cb?.onCaptureBatteryOnce?.invoke() }
                            AptioDialogButton(if (lab.batteryHistory.recording) "[ Stop ]" else "[ Log ]", false, "aptio_lab_bat_log") { cb?.onToggleBatteryRec?.invoke() }
                        }
                        AptioText("Samples: ${lab.batteryHistory.samples.size} Temp:${lab.batteryHistory.minTempC ?: "--"}-${lab.batteryHistory.maxTempC ?: "--"}C", size = 14.sp, color = AptioColors.PureBlack)
                    }
                    com.example.data.model.SecretLabToolId.THERMAL_HISTORY -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AptioDialogButton("[ Sample ]", true, "aptio_lab_th_once") { cb?.onCaptureThermalOnce?.invoke() }
                            AptioDialogButton(if (lab.thermalHistory.recording) "[ Stop ]" else "[ Rec ]", false, "aptio_lab_th_log") { cb?.onToggleThermalRec?.invoke() }
                        }
                        AptioText("Samples: ${lab.thermalHistory.samples.size} Peak:${lab.thermalHistory.peakRecordedC ?: "--"}C Events:${lab.thermalHistory.throttleEvents.size}", size = 14.sp, color = AptioColors.PureBlack)
                    }
                    com.example.data.model.SecretLabToolId.PERMISSION_MONITOR -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AptioDialogButton("[ Base ]", true, "aptio_lab_perm_base") { cb?.onRecapturePermBaseline?.invoke() }
                            AptioDialogButton("[ Diff ]", false, "aptio_lab_perm_diff") { cb?.onCheckPermChanges?.invoke() }
                        }
                        val r = lab.permissionReport
                        AptioText("Apps:${r.trackedAppCount} Changes:${r.changes.size}", size = 14.sp, color = AptioColors.PureBlack)
                    }
                    com.example.data.model.SecretLabToolId.PROCESS_OBSERVER -> {
                        AptioDialogButton("[ Observe Processes ]", true, "aptio_lab_run_proc") { cb?.onRunProcessObserver?.invoke() }
                        lab.processReport?.let { r -> AptioText("Count:${r.processes.size} Protected:${r.processes.count { it.isProtectedSystem }}", size = 14.sp, color = AptioColors.PureBlack) }
                    }
                    com.example.data.model.SecretLabToolId.NETWORK_LAB -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AptioDialogButton("[ Local ]", true, "aptio_lab_net_local") { cb?.onRunNetworkLab?.invoke(false) }
                            AptioDialogButton("[ Probe ]", false, "aptio_lab_net_probe") { cb?.onRunNetworkLab?.invoke(true) }
                        }
                        lab.networkReport?.let { r -> AptioText("${r.base.connectionSummary} UP:${r.upInterfaceCount}", size = 14.sp, color = AptioColors.PureBlack) }
                    }
                    com.example.data.model.SecretLabToolId.DISPLAY_INSPECTOR -> {
                        AptioDialogButton("[ Inspect Display ]", true, "aptio_lab_run_disp") { cb?.onRunDisplayInspector?.invoke() }
                        lab.displayReport?.let { r -> AptioText("${r.base.widthPx}x${r.base.heightPx} ${r.maxRefreshRateHz}Hz", size = 14.sp, color = AptioColors.PureBlack) }
                    }
                    com.example.data.model.SecretLabToolId.BACKUP_VERIFIER -> {
                        AptioDialogButton("[ Pick Backup ZIP ]", true, "aptio_lab_pick_bak") { cb?.onPickBackupToVerify?.invoke() }
                        lab.backupVerifyReport?.let { r -> AptioText("${r.verdict.label}: ${r.fileName} (${r.missingEntries.size + r.malformedEntries.size} issues)", size = 14.sp, color = AptioColors.PureBlack) }
                    }
                    com.example.data.model.SecretLabToolId.MODULE_INSPECTOR -> {
                        AptioDialogButton("[ Pick Module ZIP ]", true, "aptio_lab_pick_mod") { cb?.onPickModuleToInspect?.invoke() }
                        lab.moduleInspectReport?.let { r -> AptioText("${r.fileName} ${r.overallRisk.label} (${r.scriptFindings.size} findings)", size = 14.sp, color = AptioColors.PureBlack) }
                    }
                }
            }
        }
        AptioSubmenu.REMOTE_CONTROL -> {
            val r = state.remoteControl
            val cb = remoteCallbacks
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                AptioText("LOCAL FP: ${r.localFingerprintShort}", size = 14.sp, color = AptioColors.RoyalBlue)
                AptioText("ADB: ${if (r.adbBinaryAvailable) "FOUND" else "MISSING"} | USB: ${r.usbDevicesDetected.size} | SHELL: OFF", size = 13.sp, color = AptioColors.PureBlack)
                r.statusMessage?.let { AptioText(it, size = 13.sp, color = AptioColors.DarkGrey) }
                r.errorMessage?.let { AptioText("ERR: $it", size = 13.sp, color = AptioColors.RoyalBlue) }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AptioDialogButton("[ Probe ADB ]", true, "aptio_remote_probe") { cb?.onRefreshEnv?.invoke() }
                    if (r.secureListenerActive) {
                        AptioDialogButton("[ Stop Host ]", false, "aptio_remote_stop") { cb?.onStopSecureHost?.invoke() }
                    } else {
                        AptioDialogButton("[ Start Host ]", false, "aptio_remote_start") { cb?.onStartSecureHost?.invoke() }
                    }
                }
                if (r.secureListenerActive) {
                    AptioText("PORT ${r.secureListenerPort} | CODE: ${r.pairingOffer?.code ?: "------"}", size = 14.sp, color = AptioColors.RoyalBlue)
                    AptioDialogButton("[ New Code ]", false, "aptio_remote_regen") { cb?.onRegenerateCode?.invoke() }
                }
                r.pendingSensitiveOp?.let { pending ->
                    AptioText("CONFIRM: ${pending.summary}", size = 13.sp, color = AptioColors.RoyalBlue)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AptioDialogButton("[ Allow Once ]", true, "aptio_remote_allow") {
                            cb?.onRunOperation?.invoke(pending.deviceId, pending.scope, true, pending.filePathOrName)
                        }
                        AptioDialogButton("[ Cancel ]", false, "aptio_remote_cancel") { cb?.onDismissPendingOp?.invoke() }
                    }
                }
                AptioText("Paired Devices (${r.trustedDevices.size}):", size = 14.sp, color = AptioColors.RoyalBlue)
                r.trustedDevices.forEach { dev ->
                    val snap = r.snapshots[dev.deviceId]
                    AptioText("${dev.model} [${snap?.status?.label ?: "DISC"}]", size = 13.sp, color = AptioColors.PureBlack)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AptioDialogButton("[ Info ]", false, "aptio_rem_info_${dev.deviceId}") {
                            cb?.onRunOperation?.invoke(dev.deviceId, com.example.data.model.RemoteOperationScope.DEVICE_INFO, false, null)
                        }
                        AptioDialogButton("[ Disc ]", false, "aptio_rem_disc_${dev.deviceId}") { cb?.onDisconnectDevice?.invoke(dev.deviceId) }
                        AptioDialogButton("[ Revoke ]", false, "aptio_rem_rev_${dev.deviceId}") { cb?.onRevokeDevice?.invoke(dev.deviceId) }
                    }
                }
                Spacer(Modifier.height(4.dp))
                AptioText("Local ADB Client (separate from Secure Remote Host):", size = 13.sp, color = AptioColors.DarkGrey)
                if (onOpenAdbTerminal != null) {
                    AptioDialogButton("[ Open ADB Terminal (No Root) ]", false, "aptio_remote_open_adb") {
                        onOpenAdbTerminal()
                    }
                }
            }
        }
        AptioSubmenu.ADB_TERMINAL -> {
            val adb = state.adbTerminal
            val cb = adbCallbacks
            var cmdText by rememberSaveable { mutableStateOf("") }
            Column(verticalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.testTag("aptio_adb_terminal")) {
                AptioText("ADB ONLY • NO ROOT (libadb.so)", size = 14.sp, color = AptioColors.RoyalBlue)
                AptioText(
                    "STATUS: ${adb.statusBadgeText}",
                    size = 13.sp,
                    color = AptioColors.PureBlack
                )
                AptioText(
                    "TARGET: ${adb.activeTarget.ifBlank { "${adb.pairHost}:${adb.connectPort.ifBlank { "----" }}" }} | BIN: ${adb.binaryInfo.source.shortBadge}",
                    size = 12.sp,
                    color = AptioColors.DarkGrey
                )
                adb.errorMessage?.let { AptioText("ERR: $it", size = 12.sp, color = AptioColors.RoyalBlue) }

                AptioText("PAIR & CONNECT (${adb.connectStrategy.shortLabel}):", size = 13.sp, color = AptioColors.RoyalBlue)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                    AptioMiniField("Pair Port", adb.pairPort, Modifier.weight(1f), "aptio_adb_pair_port") {
                        cb?.onUpdatePairPort?.invoke(it)
                    }
                    AptioMiniField("6-Digit Code", adb.pairCode, Modifier.weight(1f), "aptio_adb_pair_code") {
                        cb?.onUpdatePairCode?.invoke(it)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                    AptioMiniField("Connect Port", adb.connectPort, Modifier.weight(1f), "aptio_adb_conn_port") {
                        cb?.onUpdateConnectPort?.invoke(it)
                    }
                    AptioDialogButton("[ Pair+Conn ]", true, "aptio_adb_pair_btn") {
                        cb?.onPairAndConnect?.invoke()
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                    AptioDialogButton("[ Connect ]", false, "aptio_adb_conn_btn") {
                        val port = adb.connectPort.trim()
                        if (port.isNotEmpty()) cb?.onRunCommand?.invoke("adb connect ${adb.pairHost}:$port")
                    }
                    AptioDialogButton("[ Devices ]", false, "aptio_adb_devices_btn") { cb?.onRunCommand?.invoke("adb devices -l") }
                    AptioDialogButton("[ id ]", false, "aptio_adb_id_btn") { cb?.onRunCommand?.invoke("shell id") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                    AptioDialogButton("[ Kill Srv ]", false, "aptio_adb_kill_btn") { cb?.onKillServer?.invoke() }
                    AptioDialogButton("[ Disc ]", false, "aptio_adb_disc_btn") { cb?.onDisconnect?.invoke() }
                    AptioDialogButton("[ Clear ]", false, "aptio_adb_clear_btn") { cb?.onClear?.invoke() }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, AptioColors.PureBlack)
                        .background(AptioColors.PureWhite)
                        .padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    val visibleLines = adb.lines.takeLast(14)
                    if (visibleLines.isEmpty()) {
                        AptioText("adb> Ready. Type 'help' or 'devices'.", size = 12.sp, color = AptioColors.DarkGrey)
                    } else {
                        visibleLines.forEach { ln ->
                            val isErr = ln.kind == com.example.data.repository.TerminalLineKind.STDERR
                            AptioText(
                                text = ln.text,
                                size = 12.sp,
                                lineHeight = 14.sp,
                                color = if (isErr) AptioColors.RoyalBlue else AptioColors.PureBlack
                            )
                        }
                    }
                }
                AptioMiniField("adb> ", cmdText, Modifier.fillMaxWidth(), "aptio_adb_cmd_input") { cmdText = it }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                    AptioDialogButton(if (adb.running) "[ Running... ]" else "[ Run ]", true, "aptio_adb_run_btn") {
                        if (!adb.running && cmdText.isNotBlank()) {
                            cb?.onRunCommand?.invoke(cmdText)
                            cmdText = ""
                        }
                    }
                    if (adb.running) {
                        AptioDialogButton("[ Stop ]", false, "aptio_adb_stop_btn") { cb?.onStopCommand?.invoke() }
                    }
                    AptioDialogButton("[ Reset ]", false, "aptio_adb_reset_btn") { cb?.onReset?.invoke() }
                }
            }
        }
        AptioSubmenu.BENCHMARKS -> {
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            val isRooted = state.rootAccess.status == RootStatusLevel.GRANTED
            val shizukuReady = state.shizukuState.isReady
            val backend = when {
                isRooted -> ShellExecutionBackend.ROOT
                shizukuReady -> ShellExecutionBackend.SHIZUKU
                else -> ShellExecutionBackend.USER
            }
            val modeLabel = when (backend) {
                ShellExecutionBackend.ROOT -> "Root Mode (uid=0)"
                ShellExecutionBackend.SHIZUKU -> "Shizuku Mode"
                else -> "Non-Root Mode"
            }

            var running by remember { mutableStateOf(false) }
            var progress by remember { mutableFloatStateOf(0f) }
            var statusText by remember { mutableStateOf("Ready to run CPU/RAM/Crypto/Storage suite.") }
            var currentResult by remember { mutableStateOf<BenchmarkRunRecord?>(null) }
            var liveTelemetry by remember { mutableStateOf<PowerThermalSnapshot?>(null) }
            var activeDelta by remember { mutableStateOf<BenchmarkTelemetrySummary?>(null) }

            LaunchedEffect(Unit) {
                currentResult = withContext(Dispatchers.IO) {
                    TechnicianBenchmarksEngine.loadHistory(context).firstOrNull()
                }
            }
            LaunchedEffect(execPrivileged, running) {
                if (running) return@LaunchedEffect
                while (isActive) {
                    val snap = withContext(Dispatchers.IO) {
                        runCatching { PowerThermalTelemetryEngine.sample(context, execPrivileged) }.getOrNull()
                    }
                    if (snap != null) liveTelemetry = snap
                    delay(1_500L)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.testTag("aptio_benchmarks_submenu")) {
                AptioText("LIVE POWER & THERMALS ($modeLabel)", size = 14.sp, color = AptioColors.RoyalBlue)
                val snap = liveTelemetry
                if (snap == null) {
                    AptioText("Reading battery & thermal sensors...", size = 13.sp, color = AptioColors.DarkGrey)
                } else {
                    AptioText(snap.formatPowerLine(), size = 13.sp, lineHeight = 15.sp, color = AptioColors.PureBlack)
                    val tempParts = buildList {
                        snap.cpuTempC?.let { add(String.format(Locale.US, "CPU: %.1fC", it)) }
                        snap.gpuTempC?.let { add(String.format(Locale.US, "GPU: %.1fC", it)) }
                        snap.batteryTempC?.let { add(String.format(Locale.US, "BAT: %.1fC", it)) }
                    }
                    if (tempParts.isNotEmpty()) {
                        AptioText(tempParts.joinToString(" | "), size = 13.sp, lineHeight = 15.sp, color = AptioColors.RoyalBlue)
                    }
                }
                if (running) {
                    activeDelta?.let { d ->
                        d.formatVoltageDropLine()?.let { AptioText(it, size = 12.sp, color = AptioColors.PureBlack) }
                        d.formatThermalRiseLine()?.let { AptioText(it, size = 12.sp, color = AptioColors.RoyalBlue) }
                    }
                }
                Spacer(Modifier.height(2.dp))
                AptioText(
                    text = if (running) "${(progress * 100).toInt()}% - $statusText" else statusText,
                    size = 12.sp,
                    color = AptioColors.DarkGrey
                )
                AptioDialogButton(
                    text = if (running) "[ Running Suite... ]" else "[ Run Full Suite ]",
                    focused = !running,
                    tag = "aptio_bench_run_btn",
                    onClick = {
                        if (!running) {
                            running = true
                            progress = 0f
                            activeDelta = null
                            scope.launch {
                                val rec = TechnicianBenchmarksEngine.runSuite(
                                    context = context,
                                    report = state.deviceReport,
                                    requestedBackend = backend,
                                    modeLabel = modeLabel,
                                    execPrivileged = execPrivileged,
                                    onTelemetryUpdate = { s, summary ->
                                        liveTelemetry = s
                                        activeDelta = summary
                                    }
                                ) { p, msg ->
                                    progress = p
                                    statusText = msg
                                }
                                currentResult = rec
                                activeDelta = rec.telemetrySummary
                                running = false
                            }
                        }
                    }
                )
                currentResult?.let { rec ->
                    Spacer(Modifier.height(2.dp))
                    AptioText("LAST SCORE: ${rec.overallScore} PTS (${rec.overallKind.label})", size = 13.sp, color = AptioColors.RoyalBlue)
                    rec.telemetrySummary?.let { ts ->
                        ts.formatVoltageDropLine()?.let { AptioText(it, size = 12.sp, color = AptioColors.PureBlack) }
                        ts.formatThermalRiseLine()?.let { AptioText(it, size = 12.sp, color = AptioColors.PureBlack) }
                    }
                    rec.tests.forEach { t ->
                        AptioText(
                            String.format(Locale.US, "%-16s %7.1f %s", t.name.take(16), t.score, t.unit),
                            size = 12.sp,
                            color = AptioColors.DarkGrey
                        )
                    }
                }
            }
        }
        AptioSubmenu.GENERAL_HELP -> {
            AptioText(
                text = """
                    APTIO SETUP UTILITY - ROOTING MAESTRO v1.4b.1

                    - Tap top tabs (Main, Advanced, Boot, Security, Save & Exit) or use < / > keys to switch screens.
                    - Use ^ / v to move the blue selection bar across rows. Live descriptions update on the right pane.
                    - Tap a highlighted row or press ENTER to run actions, open submenus, or toggle values.
                    - Press F9 for Optimized Defaults, F10 to Save & Exit, or ESC to close popups.
                    - Supports both Portrait and Landscape orientations cleanly without losing state.
                    - All hardware specs, root checks, and shell commands are real read-only/verified operations.
                """.trimIndent(),
                size = 15.sp,
                lineHeight = 17.sp,
                color = AptioColors.PureBlack
            )
        }
    }
}

@Composable
private fun AptioMiniField(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    tag: String,
    onValueChange: (String) -> Unit
) {
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .border(1.dp, AptioColors.PureBlack)
            .background(AptioColors.PureWhite)
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AptioText(text = "$label:", size = 11.sp, color = AptioColors.DarkGrey)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            cursorBrush = SolidColor(AptioColors.RoyalBlue),
            modifier = Modifier
                .weight(1f)
                .padding(start = 4.dp)
        )
    }
}
