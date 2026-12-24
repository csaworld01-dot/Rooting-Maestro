package com.example.ui.screens.material

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.RootStatusLevel
import com.example.data.repository.DebloatAppEntry
import com.example.data.repository.DebloatState
import com.example.data.repository.RootDebloaterManager
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.MaestroUiState
import kotlinx.coroutines.launch

@Composable
fun MaterialDebloaterSection(
    state: MaestroUiState,
    onCheckRoot: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isRooted = state.rootAccess.status == RootStatusLevel.GRANTED
    val suPath = if (isRooted) state.rootAccess.suPathFound else null
    val scope = rememberCoroutineScope()

    var apps by remember { mutableStateOf<List<DebloatAppEntry>>(emptyList()) }
    var activeTab by remember { mutableIntStateOf(0) } // 0 = System/Bloat, 1 = Frozen/Removed
    var query by remember { mutableStateOf("") }
    var bloatOnly by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var busyPkg by remember { mutableStateOf<String?>(null) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var pendingUninstall by remember { mutableStateOf<DebloatAppEntry?>(null) }

    fun reload() {
        scope.launch {
            isLoading = true
            errorMsg = null
            RootDebloaterManager.loadSystemApps(context, suPath).fold(
                onSuccess = { apps = it },
                onFailure = { errorMsg = it.message ?: "Failed listing packages" }
            )
            isLoading = false
        }
    }

    LaunchedEffect(suPath) { reload() }

    val filtered = remember(apps, activeTab, query, bloatOnly) {
        val q = query.trim().lowercase()
        apps.filter { entry ->
            val tabOk = if (activeTab == 0) entry.state == DebloatState.ACTIVE_SYSTEM
            else entry.state != DebloatState.ACTIVE_SYSTEM
            val bloatOk = !bloatOnly || activeTab == 1 || entry.isOemOrBloatCandidate
            val queryOk = q.isBlank() ||
                entry.packageName.lowercase().contains(q) ||
                entry.appLabel.lowercase().contains(q)
            tabOk && bloatOk && queryOk
        }.take(120)
    }

    val activeCount = remember(apps) { apps.count { it.state == DebloatState.ACTIVE_SYSTEM } }
    val frozenCount = remember(apps) { apps.count { it.state != DebloatState.ACTIVE_SYSTEM } }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Rooted Debloater & Frozen Manager",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "$activeCount active system • $frozenCount frozen/removed",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = { reload() },
                        enabled = !isLoading,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("debloater_refresh")
                    ) {
                        if (isLoading) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Filled.Refresh, contentDescription = "Refresh apps", modifier = Modifier.size(18.dp))
                    }
                }

                if (!isRooted) {
                    OutlinedButton(
                        onClick = onCheckRoot,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("debloater_check_root")
                    ) {
                        Icon(Icons.Filled.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Check / Request Root to Freeze or Debloat")
                    }
                }

                TabRow(selectedTabIndex = activeTab) {
                    Tab(
                        selected = activeTab == 0,
                        onClick = { activeTab = 0 },
                        text = { Text("System ($activeCount)") },
                        modifier = Modifier.testTag("debloater_tab_system")
                    )
                    Tab(
                        selected = activeTab == 1,
                        onClick = { activeTab = 1 },
                        text = { Text("Frozen / Removed ($frozenCount)") },
                        modifier = Modifier.testTag("debloater_tab_frozen")
                    )
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search label or package name…") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("debloater_search_input")
                )

                if (activeTab == 0) {
                    FilterChip(
                        selected = bloatOnly,
                        onClick = { bloatOnly = !bloatOnly },
                        label = { Text("OEM / Bloat candidates only") },
                        modifier = Modifier.testTag("debloater_bloat_chip")
                    )
                }

                statusMsg?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Color(0xFF10B981)) }
                errorMsg?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            }
        }

        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (filtered.isEmpty()) {
                    Text(
                        text = if (isLoading) "Loading system packages…"
                        else if (activeTab == 1) "No frozen or removed system apps found."
                        else "No matching system packages.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    filtered.forEachIndexed { idx, entry ->
                        if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.appLabel,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = entry.packageName,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (entry.isOemOrBloatCandidate && entry.state == DebloatState.ACTIVE_SYSTEM) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = Color(0xFFF59E0B).copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = "BLOAT?",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = Color(0xFFF59E0B),
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                } else if (entry.state != DebloatState.ACTIVE_SYSTEM) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Text(
                                            text = if (entry.state == DebloatState.FROZEN) "FROZEN" else "REMOVED",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            if (isRooted) {
                                val activeSu = suPath ?: ""
                                if (entry.state == DebloatState.ACTIVE_SYSTEM) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                scope.launch {
                                                    busyPkg = entry.packageName
                                                    statusMsg = null; errorMsg = null
                                                    RootDebloaterManager.freezeApp(activeSu, entry.packageName).fold(
                                                        onSuccess = { statusMsg = it; reload() },
                                                        onFailure = { errorMsg = it.message }
                                                    )
                                                    busyPkg = null
                                                }
                                            },
                                            enabled = busyPkg == null,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f).testTag("debloat_freeze_${entry.packageName}")
                                        ) {
                                            Icon(Icons.Filled.AcUnit, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Freeze", maxLines = 1)
                                        }
                                        OutlinedButton(
                                            onClick = { pendingUninstall = entry },
                                            enabled = busyPkg == null,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f).testTag("debloat_uninstall_${entry.packageName}")
                                        ) {
                                            Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Uninstall", maxLines = 1)
                                        }
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = {
                                            scope.launch {
                                                busyPkg = entry.packageName
                                                statusMsg = null; errorMsg = null
                                                RootDebloaterManager.restoreApp(activeSu, entry).fold(
                                                    onSuccess = { statusMsg = it; reload() },
                                                    onFailure = { errorMsg = it.message }
                                                )
                                                busyPkg = null
                                            }
                                        },
                                        enabled = busyPkg == null,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth().testTag("debloat_restore_${entry.packageName}")
                                    ) {
                                        Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            if (entry.state == DebloatState.FROZEN) "Restore (pm enable)"
                                            else "Restore (install-existing)"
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

    pendingUninstall?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingUninstall = null },
            title = { Text("Uninstall for User 0?") },
            text = { Text("Run pm uninstall --user 0 ${target.packageName}? You can restore it later from the Frozen / Removed tab.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        val activeSu = suPath ?: return@TextButton
                        pendingUninstall = null
                        scope.launch {
                            busyPkg = target.packageName
                            statusMsg = null; errorMsg = null
                            RootDebloaterManager.uninstallAppForUser(activeSu, target.packageName).fold(
                                onSuccess = { statusMsg = it; reload() },
                                onFailure = { errorMsg = it.message }
                            )
                            busyPkg = null
                        }
                    },
                    modifier = Modifier.testTag("debloat_confirm_uninstall")
                ) {
                    Text("Uninstall", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { pendingUninstall = null }) { Text("Cancel") } }
        )
    }
}
