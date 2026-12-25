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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.RootStatusLevel
import com.example.data.repository.DiffKind
import com.example.data.repository.KernelSelinuxInspector
import com.example.data.repository.SnapshotDiffItem
import com.example.data.repository.SystemSnapshot
import com.example.data.repository.SystemSnapshotEngine
import com.example.ui.components.BiosDoubleDivider
import com.example.ui.components.BiosFrameBox
import com.example.ui.theme.AwardBiosColors
import com.example.ui.theme.BiosTextStyles
import com.example.ui.viewmodel.MaestroUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun BiosSystemSnapshotScreen(
    state: MaestroUiState,
    onCopyText: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isRooted = state.rootAccess.status == RootStatusLevel.GRANTED
    val suPath = state.rootAccess.suPathFound

    var labelInput by rememberSaveable { mutableStateOf("") }
    var snapshots by remember { mutableStateOf<List<SystemSnapshot>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var diffLabel by remember { mutableStateOf<String?>(null) }
    var diffItems by remember { mutableStateOf<List<SnapshotDiffItem>>(emptyList()) }

    fun reload() {
        snapshots = SystemSnapshotEngine.listSnapshots(context)
    }

    LaunchedEffect(Unit) { reload() }

    suspend fun captureNow(label: String): SystemSnapshot = withContext(Dispatchers.IO) {
        val selinux = KernelSelinuxInspector.inspect(if (isRooted) suPath else null).selinuxMode.label
        val report = state.deviceReport
        SystemSnapshotEngine.captureLive(
            label = label,
            effectiveApi = state.apiCompatProfile.effectiveMaxApi,
            deviceCode = report?.deviceCode.orEmpty(),
            activeSlot = state.partitionVaultState.activeSlot.ifBlank { "A-only" },
            selinuxMode = selinux,
            securityPatch = report?.securityPatch.orEmpty(),
            rooted = isRooted,
            suProvider = state.rootAccess.providerName,
            installedModules = state.installedModules,
            suPath = if (isRooted) suPath else null
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        BiosFrameBox(
            title = "SYSTEM SNAPSHOT & DIFF [JSON]",
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("LABEL (OPTIONAL):", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaCyan)
                BasicTextField(
                    value = labelInput,
                    onValueChange = { labelInput = it },
                    singleLine = true,
                    textStyle = BiosTextStyles.BodyCompact.copy(color = AwardBiosColors.VgaYellow),
                    cursorBrush = SolidColor(AwardBiosColors.VgaYellow),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .border(1.dp, AwardBiosColors.VgaCyan)
                        .background(AwardBiosColors.VgaDarkBlue)
                        .padding(horizontal = 8.dp, vertical = 12.dp)
                        .testTag("bios_snapshot_label_input")
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .border(1.dp, AwardBiosColors.VgaYellow)
                        .background(AwardBiosColors.VgaRedBar)
                        .clickable(enabled = !busy) {
                            busy = true
                            scope.launch {
                                val snap = captureNow(labelInput)
                                val res = withContext(Dispatchers.IO) { SystemSnapshotEngine.saveSnapshot(context, snap) }
                                busy = false
                                statusMsg = if (res.isSuccess) {
                                    labelInput = ""
                                    reload()
                                    "SAVED: ${snap.label} (${snap.modules.size} MODS)"
                                } else "ERR: ${res.exceptionOrNull()?.message}"
                            }
                        }
                        .testTag("bios_snapshot_capture_btn"),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (busy) "[ CAPTURING... ]" else "[ CAPTURE LIVE SNAPSHOT ]",
                        style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                        color = AwardBiosColors.VgaYellow
                    )
                }

                statusMsg?.let {
                    Text(it, style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaGreen)
                }

                if (diffLabel != null) {
                    BiosDoubleDivider()
                    Text("DIFF VS LIVE ($diffLabel):", style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold), color = AwardBiosColors.VgaYellow)
                    if (diffItems.isEmpty()) {
                        Text("NO CHANGES DETECTED.", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaGreen)
                    } else {
                        diffItems.forEach { d ->
                            val c = when (d.kind) {
                                DiffKind.ADDED -> AwardBiosColors.VgaGreen
                                DiffKind.REMOVED -> AwardBiosColors.VgaBrightRed
                                DiffKind.CHANGED -> AwardBiosColors.VgaYellow
                            }
                            Text("[${d.kind.label}] ${d.field}: ${d.before} -> ${d.after}", style = BiosTextStyles.BodyCompact, color = c)
                        }
                    }
                }

                BiosDoubleDivider()
                Text("SAVED SNAPSHOTS (${snapshots.size}):", style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold), color = AwardBiosColors.VgaYellow)
                snapshots.forEach { snap ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, AwardBiosColors.VgaCyan)
                            .background(AwardBiosColors.VgaDarkBlue)
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("${snap.label} | ${SystemSnapshotEngine.formatShortTime(snap.timestampMs)}", style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold), color = AwardBiosColors.VgaWhite)
                        Text("OS:${snap.androidRelease} API:${snap.effectiveApi} SELINUX:${snap.selinuxMode} MODS:${snap.modules.size}", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaLightGray)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .border(1.dp, AwardBiosColors.VgaGreen)
                                    .clickable {
                                        if (busy) return@clickable
                                        busy = true
                                        scope.launch {
                                            val live = captureNow("Live")
                                            diffItems = SystemSnapshotEngine.diffSnapshots(snap, live)
                                            diffLabel = snap.label
                                            busy = false
                                        }
                                    },
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("[ DIFF ]", style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold), color = AwardBiosColors.VgaGreen)
                            }
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .border(1.dp, AwardBiosColors.VgaCyan)
                                    .clickable {
                                        scope.launch {
                                            val out = withContext(Dispatchers.IO) {
                                                SystemSnapshotEngine.exportSnapshotToSdcard(context, if (isRooted) suPath else null, snap)
                                            }
                                            statusMsg = out.fold(
                                                onSuccess = { p -> onCopyText(p, "Snapshot path"); "EXPORTED: $p" },
                                                onFailure = { e -> "ERR: ${e.message}" }
                                            )
                                        }
                                    },
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("[ EXPORT ]", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaCyan)
                            }
                            Row(
                                modifier = Modifier
                                    .weight(0.7f)
                                    .heightIn(min = 48.dp)
                                    .border(1.dp, AwardBiosColors.VgaBrightRed)
                                    .clickable {
                                        SystemSnapshotEngine.deleteSnapshot(context, snap.id)
                                        reload()
                                    },
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("[ DEL ]", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaBrightRed)
                            }
                        }
                    }
                }
            }
        }
    }
}
