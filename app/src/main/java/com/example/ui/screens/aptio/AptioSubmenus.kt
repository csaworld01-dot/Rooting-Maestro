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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BackupScope
import com.example.data.model.RootStatusLevel
import com.example.data.repository.SurviveUninstallBackupEngine
import com.example.ui.viewmodel.MaestroUiState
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
        AptioSubmenu.GENERAL_HELP -> {
            AptioText(
                text = """
                    APTIO SETUP UTILITY - ROOTING MAESTRO v1.3.9.1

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
