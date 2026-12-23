package com.example.ui.screens.bios

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.repository.MountXRayFilter
import com.example.data.repository.MountXRayReport
import com.example.data.repository.MountXRayScanner
import com.example.data.repository.StealthSignalLevel
import com.example.ui.components.BiosDoubleDivider
import com.example.ui.theme.AwardBiosColors
import com.example.ui.theme.BiosTextStyles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Award BIOS parity panel for Lab 8 (v1.3.8):
 * Pure read-only Mount & Process Stealth X-Ray.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BiosMountXRaySection(
    onCopyText: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var report by remember { mutableStateOf<MountXRayReport?>(null) }
    var scanning by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf(MountXRayFilter.FLAGGED) }

    fun runScan() {
        if (scanning) return
        scanning = true
        scope.launch {
            val fresh = withContext(Dispatchers.IO) { MountXRayScanner.scanLive() }
            report = fresh
            scanning = false
        }
    }

    LaunchedEffect(Unit) {
        if (report == null) runScan()
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        BiosDoubleDivider()
        Text(
            text = "MOUNT & STEALTH X-RAY [READ-ONLY / NO SU]",
            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
            color = AwardBiosColors.VgaYellow
        )

        val current = report
        if (current == null || scanning) {
            Text(
                text = "SCANNING /proc/self/mounts & /proc/self/status...",
                style = BiosTextStyles.BodyCompact,
                color = AwardBiosColors.VgaCyan
            )
        } else {
            val signalColor = when (current.signalLevel) {
                StealthSignalLevel.CLEAN -> AwardBiosColors.VgaGreen
                StealthSignalLevel.NOTABLE -> AwardBiosColors.VgaYellow
                StealthSignalLevel.ELEVATED -> AwardBiosColors.VgaBrightRed
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, signalColor)
                    .background(AwardBiosColors.VgaDarkBlue)
                    .padding(8.dp)
                    .testTag("bios_mount_xray_summary"),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = "SIGNAL : ${current.signalLevel.label.uppercase()} (${current.flaggedMounts.size}/${current.totalMounts} FLAGGED)",
                    style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                    color = signalColor
                )
                Text(
                    text = "TRACER : ${current.posture.tracerPid} | SECCOMP: ${current.posture.seccompMode} | NNP: ${current.posture.noNewPrivs}",
                    style = BiosTextStyles.BodyCompact,
                    color = AwardBiosColors.VgaWhite
                )
                Text(
                    text = "CAPEFF : 0x${current.posture.capEffHex.takeLast(8)} (${current.posture.capEffBitCount} bits) | UID: ${current.posture.uid}",
                    style = BiosTextStyles.BodyCompact,
                    color = if (current.posture.hasElevatedCaps) AwardBiosColors.VgaBrightRed else AwardBiosColors.VgaCyan
                )
                current.summaryNotes.take(2).forEach { note ->
                    Text(
                        text = "* $note",
                        style = BiosTextStyles.BodyCompact,
                        color = AwardBiosColors.VgaLightGray
                    )
                }
            }

            Text(
                text = "KERNEL FS (${current.supportedFsCount} REGISTERED):",
                style = BiosTextStyles.BodyCompact,
                color = AwardBiosColors.VgaLightGray
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                current.trackedFilesystems.forEach { fs ->
                    Text(
                        text = if (fs.supported) "[+${fs.name}]" else "[-${fs.name}]",
                        style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                        color = if (fs.supported) AwardBiosColors.VgaGreen else AwardBiosColors.VgaLightGray
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MountXRayFilter.entries.forEach { opt ->
                    val selected = filter == opt
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .border(1.dp, if (selected) AwardBiosColors.VgaYellow else AwardBiosColors.VgaCyan)
                            .background(if (selected) AwardBiosColors.VgaRedBar else AwardBiosColors.VgaDarkBlue)
                            .clickable { filter = opt }
                            .padding(horizontal = 4.dp)
                            .testTag("bios_mount_xray_filter_${opt.name.lowercase()}"),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = opt.label.uppercase(),
                            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                            color = if (selected) AwardBiosColors.VgaYellow else AwardBiosColors.VgaWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            val rows = current.filterMounts(filter).take(12)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, AwardBiosColors.VgaLightGray)
                    .background(AwardBiosColors.VgaDarkBlue)
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (rows.isEmpty()) {
                    Text(
                        text = "NO MATCHING MOUNTS.",
                        style = BiosTextStyles.BodyCompact,
                        color = AwardBiosColors.VgaLightGray
                    )
                } else {
                    rows.forEach { m ->
                        val rw = if (m.isReadWrite) "RW" else "RO"
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable {
                                    onCopyText(
                                        "${m.source} -> ${m.mountPoint} (${m.fsType}, ${m.options})",
                                        m.mountPoint
                                    )
                                }
                                .padding(vertical = 4.dp),
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "${m.mountPoint} [${m.fsType}/$rw]",
                                style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                                color = if (m.flagReason != null) AwardBiosColors.VgaYellow else AwardBiosColors.VgaGreen,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = m.flagReason?.let { "FLAG: $it | ${m.source}" } ?: m.source,
                                style = BiosTextStyles.BodyCompact,
                                color = AwardBiosColors.VgaLightGray,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .border(1.dp, AwardBiosColors.VgaYellow)
                        .background(AwardBiosColors.VgaRedBar)
                        .clickable { runScan() }
                        .padding(horizontal = 6.dp)
                        .testTag("bios_mount_xray_rescan"),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "[ RESCAN /PROC ]",
                        style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                        color = AwardBiosColors.VgaYellow,
                        maxLines = 1
                    )
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .border(1.dp, AwardBiosColors.VgaCyan)
                        .background(AwardBiosColors.VgaDarkBlue)
                        .clickable { onCopyText(current.formatPlainReport(), "Mount X-Ray report") }
                        .padding(horizontal = 6.dp)
                        .testTag("bios_mount_xray_copy"),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "[ COPY REPORT ]",
                        style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                        color = AwardBiosColors.VgaCyan,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
