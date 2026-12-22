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
import com.example.data.model.PartitionBackupEntry
import com.example.data.model.PartitionBlockEntry
import com.example.data.model.RootStatusLevel
import com.example.data.repository.PartitionVaultManager
import com.example.ui.components.BiosDoubleDivider
import com.example.ui.components.BiosFrameBox
import com.example.ui.screens.material.formatBackupTimestamp
import com.example.ui.screens.material.formatPartitionSize
import com.example.ui.theme.AwardBiosColors
import com.example.ui.theme.BiosTextStyles
import com.example.ui.viewmodel.MaestroUiState

@Composable
fun BiosPartitionVaultScreen(
    state: MaestroUiState,
    onCheckRoot: () -> Unit,
    onScanVault: () -> Unit,
    onDumpPartition: (PartitionBlockEntry) -> Unit,
    onDumpRecommended: () -> Unit,
    onVerifyBackup: (PartitionBackupEntry) -> Unit,
    onDeleteBackup: (PartitionBackupEntry) -> Unit,
    onCopyCommand: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val access = state.rootAccess
    val vault = state.partitionVaultState
    val isRooted = access.status == RootStatusLevel.GRANTED
    var confirmDelete by remember { mutableStateOf<PartitionBackupEntry?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        BiosFrameBox(
            title = "STOCK PARTITION DUMPER & VAULT [ROOT]",
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, if (isRooted) AwardBiosColors.VgaGreen else AwardBiosColors.VgaYellow)
                        .background(AwardBiosColors.VgaDarkBlue)
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = if (isRooted) "ROOT OK : ${access.providerName} (${access.suPathFound ?: "su"})"
                        else "ROOT REQ: GRANT SU TO READ /dev/block/by-name/",
                        style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                        color = if (isRooted) AwardBiosColors.VgaGreen else AwardBiosColors.VgaYellow
                    )
                    Text(
                        text = "SLOT    : ${vault.activeSlot.ifBlank { "A-only" }}  |  DIR: ${vault.byNameDir.ifBlank { "--" }}",
                        style = BiosTextStyles.BodyCompact,
                        color = AwardBiosColors.VgaCyan
                    )
                    Text(
                        text = "VAULT   : ${PartitionVaultManager.BACKUP_DIR}/",
                        style = BiosTextStyles.BodyCompact,
                        color = AwardBiosColors.VgaLightGray
                    )
                }

                if (!isRooted) {
                    BiosVaultBtn(
                        label = "[ CHECK / REQUEST ROOT ACCESS ]",
                        highlight = true,
                        onClick = onCheckRoot,
                        testTag = "bios_vault_check_root"
                    )
                } else {
                    val recCount = vault.discoveredPartitions.count { it.isRecommended }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        BiosVaultBtn(
                            label = if (vault.dumpingPartition != null) "[ DUMPING... ]"
                            else "[ BACKUP SET ($recCount) ]",
                            highlight = true,
                            onClick = { if (vault.dumpingPartition == null && !vault.isScanning && recCount > 0) onDumpRecommended() },
                            modifier = Modifier.weight(1f),
                            testTag = "bios_vault_backup_set"
                        )
                        BiosVaultBtn(
                            label = if (vault.isScanning) "[ SCAN... ]" else "[ SCAN ]",
                            highlight = false,
                            onClick = { if (!vault.isScanning) onScanVault() },
                            modifier = Modifier.weight(0.6f),
                            testTag = "bios_vault_scan"
                        )
                    }
                }

                vault.lastStatusMessage?.let { msg ->
                    Text(text = "OK: $msg", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaGreen)
                }
                vault.lastError?.let { err ->
                    Text(text = "ERR: $err", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaYellow)
                }

                if (isRooted) {
                    BiosDoubleDivider()
                    Text(
                        text = "PARTITIONS (${vault.discoveredPartitions.size}):",
                        style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                        color = AwardBiosColors.VgaYellow
                    )
                    if (vault.discoveredPartitions.isEmpty()) {
                        Text(
                            text = "Tap [ SCAN ] to probe /dev/block/by-name/.",
                            style = BiosTextStyles.BodyCompact,
                            color = AwardBiosColors.VgaLightGray
                        )
                    } else {
                        vault.discoveredPartitions.forEach { entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, if (entry.isRecommended) AwardBiosColors.VgaGreen else AwardBiosColors.VgaCyan)
                                    .background(AwardBiosColors.VgaDarkBlue)
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${entry.name}${if (entry.isRecommended) " [ACTIVE]" else ""}",
                                        style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                                        color = if (entry.isRecommended) AwardBiosColors.VgaGreen else AwardBiosColors.VgaWhite
                                    )
                                    Text(
                                        text = formatPartitionSize(entry.sizeBytes),
                                        style = BiosTextStyles.BodyCompact,
                                        color = AwardBiosColors.VgaLightGray
                                    )
                                }
                                BiosVaultBtn(
                                    label = if (vault.dumpingPartition == entry.name) "[...]" else "[ DUMP ]",
                                    highlight = entry.isRecommended,
                                    onClick = { if (vault.dumpingPartition == null && !vault.isScanning) onDumpPartition(entry) },
                                    modifier = Modifier.weight(0.6f),
                                    testTag = "bios_vault_dump_${entry.name}"
                                )
                            }
                        }
                    }

                    BiosDoubleDivider()
                    Text(
                        text = "SAVED BACKUPS (${vault.backups.size}):",
                        style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                        color = AwardBiosColors.VgaYellow
                    )
                    if (vault.backups.isEmpty()) {
                        Text(
                            text = "No .img backups in ${PartitionVaultManager.BACKUP_DIR}/ yet.",
                            style = BiosTextStyles.BodyCompact,
                            color = AwardBiosColors.VgaLightGray
                        )
                    } else {
                        vault.backups.forEach { backup ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, AwardBiosColors.VgaCyan)
                                    .background(AwardBiosColors.VgaDarkBlue)
                                    .padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = backup.fileName,
                                    style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                                    color = AwardBiosColors.VgaWhite,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${formatPartitionSize(backup.sizeBytes)} | ${formatBackupTimestamp(backup.modifiedEpochSec)}",
                                    style = BiosTextStyles.BodyCompact,
                                    color = AwardBiosColors.VgaLightGray
                                )
                                if (backup.sha256.isNotBlank()) {
                                    Text(
                                        text = "SHA256: ${backup.sha256.take(22)}…",
                                        style = BiosTextStyles.BodyCompact,
                                        color = AwardBiosColors.VgaGreen
                                    )
                                }
                                if (confirmDelete?.filePath == backup.filePath) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                        BiosVaultBtn(
                                            label = "[ CONFIRM DEL ]",
                                            highlight = true,
                                            onClick = {
                                                onDeleteBackup(backup)
                                                confirmDelete = null
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                        BiosVaultBtn(
                                            label = "[ CANCEL ]",
                                            highlight = false,
                                            onClick = { confirmDelete = null },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                } else {
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                                        BiosVaultBtn(
                                            label = if (vault.verifyingPath == backup.filePath) "[...]" else "[ VERIFY ]",
                                            highlight = false,
                                            onClick = { if (vault.verifyingPath == null) onVerifyBackup(backup) },
                                            modifier = Modifier.weight(1f)
                                        )
                                        BiosVaultBtn(
                                            label = "[ CMD ]",
                                            highlight = false,
                                            onClick = {
                                                onCopyCommand(PartitionVaultManager.buildFastbootRestoreCommand(backup), "Fastboot restore")
                                            },
                                            modifier = Modifier.weight(0.8f)
                                        )
                                        BiosVaultBtn(
                                            label = "[ DEL ]",
                                            highlight = false,
                                            onClick = { confirmDelete = backup },
                                            modifier = Modifier.weight(0.7f)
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
}

@Composable
private fun BiosVaultBtn(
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
