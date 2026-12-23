package com.example.ui.screens.material

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.dp
import com.example.data.repository.ModulePropLinter
import com.example.data.repository.PropLintLevel
import com.example.ui.components.BiosDoubleDivider
import com.example.ui.theme.AwardBiosColors
import com.example.ui.theme.BiosTextStyles
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
internal fun LabModulePropLinterCard(
    onCopyText: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var input by remember { mutableStateOf(ModulePropLinter.sampleValid) }
    val result = remember(input) { ModulePropLinter.lint(input) }

    val badgeColor = when {
        result.errorCount > 0 -> MaterialTheme.colorScheme.error
        result.warnCount > 0 -> Color(0xFFF59E0B)
        else -> Color(0xFF10B981)
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.2.dp, badgeColor.copy(alpha = 0.55f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("lab_module_prop_linter_card")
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
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Description, contentDescription = null, tint = badgeColor, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text("module.prop Manifest Linter", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                        Text(
                            text = "Offline Magisk / KSU / APatch / Maestro validator",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(shape = RoundedCornerShape(6.dp), color = badgeColor.copy(alpha = 0.16f)) {
                    Text(
                        text = if (result.valid) "PASS" else "${result.errorCount} ERR",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { input = ModulePropLinter.sampleValid },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).testTag("lab_prop_preset_valid")
                ) { Text("Load Valid", maxLines = 1) }
                OutlinedButton(
                    onClick = { input = ModulePropLinter.sampleBroken },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).testTag("lab_prop_preset_broken")
                ) { Text("Load Broken", maxLines = 1) }
            }

            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                label = { Text("Paste module.prop contents") },
                minLines = 5,
                maxLines = 9,
                textStyle = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("lab_prop_input")
            )

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF0A0F14),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (result.issues.isEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(16.dp))
                            Text(
                                text = "All required keys valid! Ready for Magisk / KSU / APatch / Maestro.",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = Color(0xFF6EE7B7)
                            )
                        }
                    } else {
                        result.issues.forEach { issue ->
                            val clr = when (issue.level) {
                                PropLintLevel.ERROR -> Color(0xFFF87171)
                                PropLintLevel.WARN -> Color(0xFFFBBF24)
                                PropLintLevel.OK -> Color(0xFF6EE7B7)
                            }
                            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(
                                    imageVector = if (issue.level == PropLintLevel.ERROR) Icons.Filled.Error else Icons.Filled.Warning,
                                    contentDescription = issue.level.label,
                                    tint = clr,
                                    modifier = Modifier.size(14.dp).padding(top = 2.dp)
                                )
                                Text(
                                    text = "[${issue.level.label}] ${issue.message}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = clr
                                )
                            }
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { input = result.autoFixedText },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).testTag("lab_prop_autofix_button")
                ) {
                    Icon(Icons.Filled.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Auto-Fix", maxLines = 1)
                }
                OutlinedButton(
                    onClick = { onCopyText(result.autoFixedText, "Cleaned module.prop") },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).testTag("lab_prop_copy_button")
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Copy Fixed", maxLines = 1)
                }
            }
        }
    }
}

@Composable
internal fun BiosModulePropLinterSection(
    onCopyText: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var input by remember { mutableStateOf(ModulePropLinter.sampleBroken) }
    val result = remember(input) { ModulePropLinter.lint(input) }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BiosDoubleDivider()
        Text(
            text = "MODULE.PROP LINTER [${if (result.valid) "PASS" else "${result.errorCount} ERR / ${result.warnCount} WARN"}]",
            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
            color = if (result.valid) AwardBiosColors.VgaGreen else AwardBiosColors.VgaYellow
        )
        OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            minLines = 4,
            maxLines = 7,
            textStyle = BiosTextStyles.BodyCompact,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = AwardBiosColors.VgaWhite,
                unfocusedTextColor = AwardBiosColors.VgaWhite,
                focusedBorderColor = AwardBiosColors.VgaYellow,
                unfocusedBorderColor = AwardBiosColors.VgaCyan
            ),
            modifier = Modifier.fillMaxWidth()
        )
        if (result.issues.isEmpty()) {
            Text("[OK] Valid manifest for Magisk/KSU/APatch/Maestro.", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaGreen)
        } else {
            result.issues.take(6).forEach { issue ->
                Text(
                    text = "[${issue.level.label}] ${issue.message}",
                    style = BiosTextStyles.BodyCompact,
                    color = if (issue.level == PropLintLevel.ERROR) AwardBiosColors.VgaBrightRed else AwardBiosColors.VgaYellow
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .border(1.dp, AwardBiosColors.VgaYellow)
                    .background(AwardBiosColors.VgaRedBar)
                    .clickable { input = result.autoFixedText }
                    .testTag("bios_prop_autofix"),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("[ AUTO-FIX ]", style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold), color = AwardBiosColors.VgaYellow)
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .border(1.dp, AwardBiosColors.VgaCyan)
                    .background(AwardBiosColors.VgaDarkBlue)
                    .clickable { onCopyText(result.autoFixedText, "Cleaned module.prop") }
                    .testTag("bios_prop_copy"),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("[ COPY FIXED ]", style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold), color = AwardBiosColors.VgaCyan)
            }
        }
    }
}
