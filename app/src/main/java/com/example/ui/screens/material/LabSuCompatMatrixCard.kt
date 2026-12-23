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
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.repository.SuCompatMatrixReport
import com.example.data.repository.SuCompatibilityMatrix
import com.example.data.repository.SuFitLevel
import com.example.ui.components.BiosDoubleDivider
import com.example.ui.theme.AwardBiosColors
import com.example.ui.theme.BiosTextStyles
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun LabSuCompatMatrixCard(
    onCopyText: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var report by remember { mutableStateOf<SuCompatMatrixReport?>(null) }

    fun scan() {
        scope.launch {
            report = withContext(Dispatchers.IO) { SuCompatibilityMatrix.analyzeLive() }
        }
    }

    LaunchedEffect(Unit) {
        if (report == null) scan()
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("lab_su_compat_card")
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
                    Icon(Icons.Filled.CompareArrows, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text("SU Engine Compatibility Matrix", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                        Text(
                            text = "Magisk vs KernelSU vs APatch vs maestro-su (live)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)) {
                    Text(
                        text = "READ-ONLY",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            report?.let { r ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF0A0F14),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "OS      : Android ${r.androidRelease} (API ${r.sdkInt}) • ${r.primaryAbi}\n" +
                            "KERNEL  : ${r.kernelRelease}\n" +
                            "KMI/GKI : ${r.detectedKmi ?: "Non-GKI"} • SELinux: ${r.selinuxMode} • ${if (r.isAbDevice) "A/B" else "A-Only"}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = Color(0xFF67E8F9),
                        modifier = Modifier.padding(12.dp)
                    )
                }

                r.entries.forEachIndexed { idx, entry ->
                    if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    val clr = when (entry.fit) {
                        SuFitLevel.FIT -> Color(0xFF10B981)
                        SuFitLevel.PARTIAL -> Color(0xFFF59E0B)
                        SuFitLevel.UNSUPPORTED -> MaterialTheme.colorScheme.error
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = entry.engineName,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Surface(shape = RoundedCornerShape(6.dp), color = clr.copy(alpha = 0.16f)) {
                                Text(
                                    text = entry.fit.label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = clr,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = "Target: ${entry.targetImage}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = entry.reason,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { scan() },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).testTag("lab_su_compat_rescan")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Re-Check")
                    }
                    OutlinedButton(
                        onClick = { onCopyText(r.formatPlainReport(), "SU Compatibility Matrix") },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).testTag("lab_su_compat_copy")
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copy")
                    }
                }
            }
        }
    }
}

@Composable
internal fun BiosSuCompatMatrixSection(
    onCopyText: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var report by remember { mutableStateOf<SuCompatMatrixReport?>(null) }

    fun scan() {
        scope.launch {
            report = withContext(Dispatchers.IO) { SuCompatibilityMatrix.analyzeLive() }
        }
    }

    LaunchedEffect(Unit) {
        if (report == null) scan()
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BiosDoubleDivider()
        Text(
            text = "SU ENGINE COMPATIBILITY MATRIX [RO]",
            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
            color = AwardBiosColors.VgaYellow
        )
        val r = report
        if (r == null) {
            Text("ANALYZING KERNEL & ABI...", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaCyan)
        } else {
            Text(
                text = "A${r.androidRelease} | ${r.primaryAbi} | KMI:${r.detectedKmi ?: "legacy"} | SELinux:${r.selinuxMode}",
                style = BiosTextStyles.BodyCompact,
                color = AwardBiosColors.VgaCyan
            )
            r.entries.forEach { e ->
                val clr = when (e.fit) {
                    SuFitLevel.FIT -> AwardBiosColors.VgaGreen
                    SuFitLevel.PARTIAL -> AwardBiosColors.VgaYellow
                    SuFitLevel.UNSUPPORTED -> AwardBiosColors.VgaBrightRed
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, clr)
                        .background(AwardBiosColors.VgaDarkBlue)
                        .padding(6.dp)
                ) {
                    Text(
                        text = "[${e.fit.label}] ${e.engineName} -> ${e.targetImage}",
                        style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                        color = clr
                    )
                    Text(e.reason, style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaLightGray)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .border(1.dp, AwardBiosColors.VgaYellow)
                        .background(AwardBiosColors.VgaRedBar)
                        .clickable { scan() }
                        .testTag("bios_su_compat_rescan"),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("[ RE-CHECK ]", style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold), color = AwardBiosColors.VgaYellow)
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .border(1.dp, AwardBiosColors.VgaCyan)
                        .background(AwardBiosColors.VgaDarkBlue)
                        .clickable { onCopyText(r.formatPlainReport(), "SU Compatibility Matrix") }
                        .testTag("bios_su_compat_copy"),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("[ COPY MATRIX ]", style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold), color = AwardBiosColors.VgaCyan)
                }
            }
        }
    }
}
