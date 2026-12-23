package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.repository.FlashCommandComposer
import com.example.data.repository.FlashPartitionTarget
import com.example.data.repository.FlashSlotOption
import com.example.ui.theme.AwardBiosColors
import com.example.ui.theme.BiosTextStyles
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun MaterialFlashComposerCard(
    onCopyCommand: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var partition by remember { mutableStateOf(FlashPartitionTarget.INIT_BOOT) }
    var slot by remember { mutableStateOf(FlashSlotOption.ACTIVE) }
    var fileName by remember { mutableStateOf(FlashPartitionTarget.INIT_BOOT.defaultFile) }
    var disableVerity by remember { mutableStateOf(true) }
    var disableVerification by remember { mutableStateOf(true) }
    var autoReboot by remember { mutableStateOf(false) }

    val composed = remember(partition, slot, fileName, disableVerity, disableVerification, autoReboot) {
        FlashCommandComposer.compose(
            partition = partition,
            slot = slot,
            imageNameRaw = fileName,
            disableVerity = disableVerity,
            disableVerification = disableVerification,
            autoReboot = autoReboot
        )
    }

    val riskColor = when (composed.riskTag) {
        "HIGH RISK" -> MaterialTheme.colorScheme.error
        "MODERATE" -> Color(0xFFF59E0B)
        else -> Color(0xFF10B981)
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("root_flash_composer_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Build, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Fastboot Command Composer", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                }
                Surface(shape = RoundedCornerShape(6.dp), color = riskColor.copy(alpha = 0.16f)) {
                    Text(
                        text = composed.riskTag,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = riskColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FlashPartitionTarget.entries.forEach { target ->
                    FilterChip(
                        selected = partition == target,
                        onClick = {
                            partition = target
                            fileName = target.defaultFile
                        },
                        label = { Text(target.id, style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily)) },
                        modifier = Modifier.testTag("composer_part_${target.id}")
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FlashSlotOption.entries.forEach { opt ->
                    FilterChip(
                        selected = slot == opt,
                        onClick = { slot = opt },
                        label = { Text("Slot: ${opt.label}", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("composer_slot_${opt.name.lowercase()}")
                    )
                }
            }

            OutlinedTextField(
                value = fileName,
                onValueChange = { fileName = it },
                singleLine = true,
                label = { Text("Image filename") },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("composer_filename_input")
            )

            if (partition == FlashPartitionTarget.VBMETA) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("--disable-verity", style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily))
                    Switch(checked = disableVerity, onCheckedChange = { disableVerity = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("--disable-verification", style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily))
                    Switch(checked = disableVerification, onCheckedChange = { disableVerification = it })
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Append && fastboot reboot", style = MaterialTheme.typography.bodySmall)
                Switch(checked = autoReboot, onCheckedChange = { autoReboot = it })
            }

            TerminalCommandBox(
                command = composed.command,
                label = "GENERATED COMMAND (DRY-RUN ONLY)",
                note = composed.cautionNote,
                onCopy = { onCopyCommand(composed.command, "Fastboot command") }
            )
        }
    }
}

@Composable
fun BiosFlashComposerSection(
    onCopyCommand: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var partition by remember { mutableStateOf(FlashPartitionTarget.INIT_BOOT) }
    var slot by remember { mutableStateOf(FlashSlotOption.ACTIVE) }
    var fileName by remember { mutableStateOf(FlashPartitionTarget.INIT_BOOT.defaultFile) }

    val composed = remember(partition, slot, fileName) {
        FlashCommandComposer.compose(
            partition = partition,
            slot = slot,
            imageNameRaw = fileName,
            disableVerity = partition == FlashPartitionTarget.VBMETA,
            disableVerification = partition == FlashPartitionTarget.VBMETA,
            autoReboot = false
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        BiosDoubleDivider()
        Text(
            text = "FASTBOOT CMD COMPOSER [${composed.riskTag}]",
            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
            color = AwardBiosColors.VgaYellow
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
            listOf(FlashPartitionTarget.INIT_BOOT, FlashPartitionTarget.BOOT, FlashPartitionTarget.VBMETA).forEach { target ->
                val sel = partition == target
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .border(1.dp, if (sel) AwardBiosColors.VgaYellow else AwardBiosColors.VgaCyan)
                        .background(if (sel) AwardBiosColors.VgaRedBar else AwardBiosColors.VgaDarkBlue)
                        .clickable {
                            partition = target
                            fileName = target.defaultFile
                        },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(target.id.uppercase(), style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold), color = if (sel) AwardBiosColors.VgaYellow else AwardBiosColors.VgaWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
            FlashSlotOption.entries.forEach { opt ->
                val sel = slot == opt
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .border(1.dp, if (sel) AwardBiosColors.VgaYellow else AwardBiosColors.VgaCyan)
                        .background(if (sel) AwardBiosColors.VgaRedBar else AwardBiosColors.VgaDarkBlue)
                        .clickable { slot = opt },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(opt.label.uppercase(), style = BiosTextStyles.BodyCompact, color = if (sel) AwardBiosColors.VgaYellow else AwardBiosColors.VgaWhite, maxLines = 1)
                }
            }
        }
        OutlinedTextField(
            value = fileName,
            onValueChange = { fileName = it },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = AwardBiosColors.VgaWhite,
                unfocusedTextColor = AwardBiosColors.VgaWhite,
                focusedBorderColor = AwardBiosColors.VgaYellow,
                unfocusedBorderColor = AwardBiosColors.VgaCyan
            ),
            modifier = Modifier.fillMaxWidth()
        )
        BiosCommandBlock(
            command = composed.command,
            label = "DRY-RUN COMMAND",
            onCopy = { onCopyCommand(composed.command, "Fastboot command") }
        )
        Text(composed.cautionNote, style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaLightGray)
    }
}
