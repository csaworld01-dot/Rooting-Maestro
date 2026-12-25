package com.example.ui.screens.material

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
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
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.MaestroUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun MaterialSystemSnapshotSection(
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
    var diffTargetLabel by remember { mutableStateOf<String?>(null) }
    var diffItems by remember { mutableStateOf<List<SnapshotDiffItem>>(emptyList()) }

    fun reloadSnapshots() {
        snapshots = SystemSnapshotEngine.listSnapshots(context)
    }

    LaunchedEffect(Unit) { reloadSnapshots() }

    suspend fun captureCurrent(label: String): SystemSnapshot = withContext(Dispatchers.IO) {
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
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "System Snapshot & Health Diff",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    text = "Capture a JSON baseline of Android version, effective API cap, SELinux, kernel, active slot, installed modules & su binaries. Compare any saved snapshot against your live device after updates or flashing.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = labelInput,
                    onValueChange = { labelInput = it },
                    singleLine = true,
                    label = { Text("Snapshot label (optional)") },
                    placeholder = { Text("e.g. Before Magisk module flash") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("snapshot_label_input")
                )
                Button(
                    onClick = {
                        if (busy) return@Button
                        busy = true
                        statusMsg = null
                        scope.launch {
                            val snap = captureCurrent(labelInput)
                            val saved = withContext(Dispatchers.IO) {
                                SystemSnapshotEngine.saveSnapshot(context, snap)
                            }
                            busy = false
                            if (saved.isSuccess) {
                                labelInput = ""
                                statusMsg = "Saved snapshot '${snap.label}' (${snap.modules.size} modules, ${snap.suPaths.size} su paths)"
                                reloadSnapshots()
                            } else {
                                statusMsg = "Save failed: ${saved.exceptionOrNull()?.message}"
                            }
                        }
                    },
                    enabled = !busy,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("snapshot_capture_button")
                ) {
                    if (busy) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        Spacer(Modifier.width(8.dp))
                        Text("Capturing…")
                    } else {
                        Icon(Icons.Filled.AddAPhoto, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Capture Live Snapshot")
                    }
                }
                statusMsg?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        if (diffTargetLabel != null) {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(1.5.dp, Color(0xFFF59E0B).copy(alpha = 0.65f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("snapshot_diff_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Diff vs Live: $diffTargetLabel",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    if (diffItems.isEmpty()) {
                        Text(
                            text = "No differences detected — live device matches this snapshot.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF10B981)
                        )
                    } else {
                        diffItems.forEachIndexed { idx, item ->
                            if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            val clr = when (item.kind) {
                                DiffKind.ADDED -> Color(0xFF10B981)
                                DiffKind.REMOVED -> Color(0xFFEF4444)
                                DiffKind.CHANGED -> Color(0xFFF59E0B)
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "[${item.kind.label}] ${item.field}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = clr
                                )
                                Text(
                                    text = "${item.before}  ->  ${item.after}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        Text(
            text = "Saved Snapshots (${snapshots.size})",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
        )

        if (snapshots.isEmpty()) {
            Text(
                text = "No snapshots saved yet. Tap Capture Live Snapshot above to save your baseline.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            snapshots.forEach { snap ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = snap.label,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = "${SystemSnapshotEngine.formatShortTime(snap.timestampMs)} • Android ${snap.androidRelease} (API ${snap.effectiveApi}) • ${snap.selinuxMode}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Modules: ${snap.modules.size} • su: ${snap.suPaths.size} • Slot: ${snap.activeSlot}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = {
                                    SystemSnapshotEngine.deleteSnapshot(context, snap.id)
                                    reloadSnapshots()
                                },
                                modifier = Modifier.testTag("snapshot_delete_${snap.id}")
                            ) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete snapshot", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = {
                                    if (busy) return@OutlinedButton
                                    busy = true
                                    scope.launch {
                                        val live = captureCurrent("Live")
                                        diffItems = SystemSnapshotEngine.diffSnapshots(snap, live)
                                        diffTargetLabel = snap.label
                                        busy = false
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("snapshot_diff_${snap.id}")
                            ) {
                                Icon(Icons.Filled.CompareArrows, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Diff vs Live", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        val exported = withContext(Dispatchers.IO) {
                                            SystemSnapshotEngine.exportSnapshotToSdcard(context, if (isRooted) suPath else null, snap)
                                        }
                                        statusMsg = exported.fold(
                                            onSuccess = { path -> "Exported to $path" },
                                            onFailure = { err -> "Export failed: ${err.message}" }
                                        )
                                        if (exported.isSuccess) {
                                            onCopyText(exported.getOrDefault(""), "Snapshot path")
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Export JSON", maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}
