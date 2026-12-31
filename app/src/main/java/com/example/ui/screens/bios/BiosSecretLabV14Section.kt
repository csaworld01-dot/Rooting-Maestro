package com.example.ui.screens.bios

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.IntegrityVerdict
import com.example.data.model.SecretLabState
import com.example.data.model.SecretLabToolId
import com.example.data.model.StaticFindingSeverity
import com.example.ui.screens.material.SecretLabV14Callbacks
import com.example.ui.theme.AwardBiosColors
import com.example.ui.theme.BiosTextStyles
import java.util.Locale

@Composable
fun BiosSecretLabV14Section(
    lab: SecretLabState,
    callbacks: SecretLabV14Callbacks,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, AwardBiosColors.VgaCyan)
            .background(AwardBiosColors.VgaDarkBlue)
            .padding(8.dp)
            .testTag("bios_secret_lab_v14"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "v1.4a SECRET LAB DIAGNOSTICS [10 READ-ONLY TOOLS]",
            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
            color = AwardBiosColors.VgaYellow
        )

        SecretLabToolId.entries.chunked(2).forEach { pair ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                pair.forEach { tool ->
                    val selected = lab.selectedTool == tool
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .border(1.dp, if (selected) AwardBiosColors.VgaYellow else AwardBiosColors.VgaCyan)
                            .background(if (selected) AwardBiosColors.VgaRedBar else AwardBiosColors.VgaBlue)
                            .clickable { callbacks.onSelectTool(tool) }
                            .padding(horizontal = 6.dp)
                            .testTag("bios_lab_v14_${tool.name.lowercase()}"),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "[ ${tool.shortTitle.uppercase(Locale.US)} ]",
                            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                            color = if (selected) AwardBiosColors.VgaYellow else AwardBiosColors.VgaWhite,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        val busy = lab.busyTool == lab.selectedTool
        lab.lastError?.let {
            Text("ERR: $it", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaBrightRed)
        }

        when (lab.selectedTool) {
            SecretLabToolId.STORAGE_ANALYZER -> {
                BiosLabActionBtn(if (busy) "SCANNING..." else "ANALYZE STORAGE", "bios_lab_storage_run", callbacks.onRunStorage)
                lab.storageReport?.let { r ->
                    val b = r.base
                    Text("FREE: ${b.availableBytes / (1024 * 1024)} MB / ${b.totalBytes / (1024 * 1024)} MB | SCANNED: ${b.scannedBytes / 1024} KB", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaGreen)
                    r.categoryPercentages.entries.take(5).forEach { (k, v) ->
                        Text(String.format(Locale.US, "  %-14s : %5.1f%%", k.take(14), v), style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaCyan)
                    }
                    b.largeFiles.take(4).forEach { f ->
                        Text("  ${f.name.take(24)} (${f.sizeBytes / 1024} KB)", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaLightGray)
                    }
                }
            }
            SecretLabToolId.APP_COMPAT_MATRIX -> {
                BiosLabActionBtn(
                    label = if (busy) "SCANNING..." else "SCAN APP COMPAT",
                    tag = "bios_lab_compat_run",
                    onClick = { callbacks.onRunAppCompat(false) }
                )
                lab.appCompatReport?.let { r ->
                    Text("API ${r.deviceSdk} (${r.deviceAbis.firstOrNull() ?: "?"}) | OK:${r.okCount} WARN:${r.warningCount} BAD:${r.incompatibleCount}", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaGreen)
                    r.entries.take(6).forEach { a ->
                        Text("  [${a.severity.label.take(4)}] ${a.appLabel.take(18)} min=${a.minSdk} tgt=${a.targetSdk}", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaCyan)
                    }
                }
            }
            SecretLabToolId.BATTERY_HISTORY -> {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    BiosLabActionBtn("SAMPLE", "bios_lab_bat_once", callbacks.onCaptureBatteryOnce, Modifier.weight(1f))
                    BiosLabActionBtn(if (lab.batteryHistory.recording) "STOP LOG" else "START LOG", "bios_lab_bat_toggle", callbacks.onToggleBatteryRec, Modifier.weight(1f))
                }
                val h = lab.batteryHistory
                Text("SAMPLES: ${h.samples.size} | TEMP: ${h.minTempC ?: "--"}-${h.maxTempC ?: "--"}C | V: ${h.minVoltageMv ?: "--"}-${h.maxVoltageMv ?: "--"}mV", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaGreen)
                if (h.unavailableMetrics.isNotEmpty()) {
                    Text("UNAVAIL: ${h.unavailableMetrics.joinToString(", ")}", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaLightGray)
                }
            }
            SecretLabToolId.THERMAL_HISTORY -> {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    BiosLabActionBtn("SAMPLE", "bios_lab_th_once", callbacks.onCaptureThermalOnce, Modifier.weight(1f))
                    BiosLabActionBtn(if (lab.thermalHistory.recording) "STOP REC" else "START REC", "bios_lab_th_toggle", callbacks.onToggleThermalRec, Modifier.weight(1f))
                }
                val t = lab.thermalHistory
                Text("SAMPLES: ${t.samples.size} | PEAK: ${t.peakRecordedC ?: "--"}C | EVENTS: ${t.throttleEvents.size}", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaGreen)
                t.throttleEvents.takeLast(3).forEach { ev ->
                    Text("  [THROTTLE] ${ev.label}", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaBrightRed)
                }
            }
            SecretLabToolId.PERMISSION_MONITOR -> {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    BiosLabActionBtn("BASELINE", "bios_lab_perm_base", callbacks.onRecapturePermBaseline, Modifier.weight(1f))
                    BiosLabActionBtn("CHECK DIFF", "bios_lab_perm_check", callbacks.onCheckPermChanges, Modifier.weight(1f))
                }
                val r = lab.permissionReport
                Text("TRACKED: ${r.trackedAppCount} APPS | DIFFS: ${r.changes.size}", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaGreen)
                r.note?.let { Text(it, style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaLightGray) }
                r.changes.take(6).forEach { c ->
                    Text("  [${c.kind.label}] ${c.appLabel}: ${c.permission}", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaCyan)
                }
            }
            SecretLabToolId.PROCESS_OBSERVER -> {
                BiosLabActionBtn(if (busy) "SCANNING..." else "OBSERVE PROCESSES", "bios_lab_proc_run", callbacks.onRunProcessObserver)
                lab.processReport?.let { r ->
                    Text("COUNT: ${r.processes.size} | PROTECTED: ${r.processes.count { it.isProtectedSystem }}", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaGreen)
                    r.processes.take(6).forEach { p ->
                        Text("  PID ${p.pid} ${p.processName.take(22)} ${if (p.isProtectedSystem) "[PROT]" else ""}", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaCyan)
                    }
                }
            }
            SecretLabToolId.NETWORK_LAB -> {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    BiosLabActionBtn("LOCAL ONLY", "bios_lab_net_local", { callbacks.onRunNetworkLab(false) }, Modifier.weight(1f))
                    BiosLabActionBtn("SAFE PROBES", "bios_lab_net_probe", { callbacks.onRunNetworkLab(true) }, Modifier.weight(1f))
                }
                lab.networkReport?.let { r ->
                    Text("${r.base.connectionSummary} | UP:${r.upInterfaceCount} v4:${r.ipv4Count} v6:${r.ipv6Count}", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaGreen)
                    r.base.interfaces.take(4).forEach { ni ->
                        Text("  ${ni.name}: ${if (ni.isUp) "UP" else "DOWN"} ${ni.addresses.firstOrNull().orEmpty()}", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaCyan)
                    }
                }
            }
            SecretLabToolId.DISPLAY_INSPECTOR -> {
                BiosLabActionBtn(if (busy) "READING..." else "INSPECT DISPLAY", "bios_lab_disp_run", callbacks.onRunDisplayInspector)
                lab.displayReport?.let { r ->
                    val b = r.base
                    Text("${b.widthPx}x${b.heightPx} ${r.densityBucket} | ${r.minRefreshRateHz}-${r.maxRefreshRateHz} Hz | HDR:${if (b.hdrSupportedTypes.isNotEmpty()) "YES" else "NO"}", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaGreen)
                }
            }
            SecretLabToolId.BACKUP_VERIFIER -> {
                BiosLabActionBtn("SELECT BACKUP ZIP", "bios_lab_bak_pick", callbacks.onPickBackupToVerify)
                lab.backupVerifyReport?.let { r ->
                    val ok = r.verdict == IntegrityVerdict.VALID
                    Text("${r.verdict.label}: ${r.fileName} (${r.entryCount} entries)", style = BiosTextStyles.BodyCompact, color = if (ok) AwardBiosColors.VgaGreen else AwardBiosColors.VgaBrightRed)
                    r.malformedEntries.take(4).forEach { m ->
                        Text("  [BAD] $m", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaBrightRed)
                    }
                    r.missingEntries.take(3).forEach { m ->
                        Text("  [MISS] $m", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaYellow)
                    }
                }
            }
            SecretLabToolId.MODULE_INSPECTOR -> {
                BiosLabActionBtn("INSPECT MODULE ZIP", "bios_lab_mod_pick", callbacks.onPickModuleToInspect)
                lab.moduleInspectReport?.let { r ->
                    val bad = r.overallRisk == StaticFindingSeverity.CRITICAL || r.overallRisk == StaticFindingSeverity.HIGH
                    Text("${r.fileName} | id=${r.moduleId ?: "MISSING"} | ${r.overallRisk.label}", style = BiosTextStyles.BodyCompact, color = if (bad) AwardBiosColors.VgaBrightRed else AwardBiosColors.VgaGreen)
                    r.scriptFindings.take(5).forEach { f ->
                        Text("  [${f.severity.label}] ${f.rule}", style = BiosTextStyles.BodyCompact, color = if (f.severity == StaticFindingSeverity.CRITICAL) AwardBiosColors.VgaBrightRed else AwardBiosColors.VgaYellow)
                    }
                }
            }
        }
    }
}

@Composable
private fun BiosLabActionBtn(
    label: String,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .border(1.dp, AwardBiosColors.VgaYellow)
            .background(AwardBiosColors.VgaRedBar)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp)
            .testTag(tag),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "[ $label ]",
            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
            color = AwardBiosColors.VgaYellow,
            maxLines = 1
        )
    }
}
