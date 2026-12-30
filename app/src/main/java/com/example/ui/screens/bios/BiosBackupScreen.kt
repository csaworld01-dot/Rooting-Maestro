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
import androidx.compose.ui.unit.dp
import com.example.data.model.BackupScope
import com.example.data.model.RestoreItemStatus
import com.example.data.repository.SurviveUninstallBackupEngine
import com.example.ui.components.BiosDoubleDivider
import com.example.ui.components.BiosFrameBox
import com.example.ui.theme.AwardBiosColors
import com.example.ui.theme.BiosTextStyles
import com.example.ui.viewmodel.MaestroUiState

@Composable
fun BiosBackupScreen(
    state: MaestroUiState,
    onExportBackup: (BackupScope) -> Unit,
    onImportBackup: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bs = state.backupState
    val lastAuto = SurviveUninstallBackupEngine.formatTimestamp(bs.lastAutoBackupMs)
    val lastManual = SurviveUninstallBackupEngine.formatTimestamp(bs.lastManualExportMs)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(AwardBiosColors.VgaBlue)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        BiosFrameBox(title = "Survive-Uninstall Backup System") {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Target: Downloads/MaestroBackup (.maestro-backup.zip)",
                    style = BiosTextStyles.BodyCompact,
                    color = AwardBiosColors.VgaWhite
                )
                Text(
                    text = "Last auto-backup: $lastAuto (${bs.autoBackupCount}/${SurviveUninstallBackupEngine.MAX_AUTO_BACKUPS})",
                    style = BiosTextStyles.BodyCompact,
                    color = AwardBiosColors.VgaCyan
                )
                Text(
                    text = "Last manual export: $lastManual",
                    style = BiosTextStyles.BodyCompact,
                    color = AwardBiosColors.VgaLightGray
                )

                if (bs.shouldShowSevenDayReminder()) {
                    BiosDoubleDivider()
                    Text(
                        text = "[!] ${bs.reminderText()}",
                        style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                        color = AwardBiosColors.VgaYellow
                    )
                }

                bs.statusMessage?.let { msg ->
                    BiosDoubleDivider()
                    Text(
                        text = "STATUS: $msg",
                        style = BiosTextStyles.BodyCompact,
                        color = AwardBiosColors.VgaGreen
                    )
                }

                BiosDoubleDivider()

                BiosActionRow(
                    label = "[1] Export Backup (ALL)",
                    tag = "[SAVE]",
                    enabled = !bs.busy,
                    testTag = "bios_export_all_backup",
                    onClick = { onExportBackup(BackupScope.ALL) }
                )
                BiosActionRow(
                    label = "[2] Import Backup (.zip)",
                    tag = "[LOAD]",
                    enabled = !bs.busy,
                    testTag = "bios_import_backup",
                    onClick = onImportBackup
                )
                BiosActionRow(
                    label = "[3] Export Modules Only",
                    tag = "[MODS]",
                    enabled = !bs.busy,
                    testTag = "bios_export_modules_backup",
                    onClick = { onExportBackup(BackupScope.MODULES) }
                )
                BiosActionRow(
                    label = "[4] Export Settings Only",
                    tag = "[CONF]",
                    enabled = !bs.busy,
                    testTag = "bios_export_settings_backup",
                    onClick = { onExportBackup(BackupScope.SETTINGS) }
                )
                BiosActionRow(
                    label = "[5] Export Game Booster Profiles",
                    tag = "[PROF]",
                    enabled = !bs.busy,
                    testTag = "bios_export_gb_backup",
                    onClick = { onExportBackup(BackupScope.GAME_BOOSTER) }
                )
            }
        }

        bs.lastRestoreResult?.let { report ->
            BiosFrameBox(title = "Restore Check Report") {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = report.summaryHeadline,
                        style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                        color = if (report.success) AwardBiosColors.VgaGreen else AwardBiosColors.VgaYellow
                    )
                    Text(
                        text = "Source: ${report.sourceName} [${report.scope.label}]",
                        style = BiosTextStyles.BodyCompact,
                        color = AwardBiosColors.VgaLightGray
                    )
                    report.errorMessage?.let { err ->
                        Text(
                            text = "ERROR: $err",
                            style = BiosTextStyles.BodyCompact,
                            color = AwardBiosColors.VgaYellow
                        )
                    }
                    BiosDoubleDivider()
                    report.items.forEach { item ->
                        val color = when (item.status) {
                            RestoreItemStatus.VERIFIED -> AwardBiosColors.VgaGreen
                            RestoreItemStatus.FAILED -> AwardBiosColors.VgaYellow
                            RestoreItemStatus.SKIPPED -> AwardBiosColors.VgaLightGray
                        }
                        Text(
                            text = "${item.status.biosTag} ${item.category}: ${item.name} -> ${item.reason ?: item.actual}",
                            style = BiosTextStyles.BodyCompact,
                            color = color
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun BiosActionRow(
    label: String,
    tag: String,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .border(1.dp, if (enabled) AwardBiosColors.VgaYellow else AwardBiosColors.VgaLightGray)
            .background(if (enabled) AwardBiosColors.VgaCyan.copy(alpha = 0.25f) else AwardBiosColors.VgaBlue)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp)
            .testTag(testTag),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
            color = if (enabled) AwardBiosColors.VgaYellow else AwardBiosColors.VgaLightGray,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = tag,
            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
            color = AwardBiosColors.VgaWhite
        )
    }
}
