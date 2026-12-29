package com.example.ui.screens.material

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.repository.PermissionAuditReport
import com.example.data.repository.PermissionAuditorEngine
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.launch

@Composable
fun MaterialPermissionAuditorScreen(modifier: Modifier = Modifier) {
    val appContext = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var includeSystem by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf<PermissionAuditReport?>(null) }
    var loading by remember { mutableStateOf(false) }
    var expandedPerm by remember { mutableStateOf<String?>(null) }

    fun runAudit() {
        if (loading) return
        loading = true
        scope.launch {
            report = PermissionAuditorEngine.audit(appContext, includeSystemApps = includeSystem)
            loading = false
        }
    }

    LaunchedEffect(includeSystem) { runAudit() }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 760.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Permission Auditor", style = MaterialTheme.typography.titleLarge)
                    OutlinedButton(
                        onClick = { runAudit() },
                        enabled = !loading,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("perm_auditor_refresh")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh permission audit", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Refresh")
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !includeSystem, onClick = { includeSystem = false }, label = { Text("User Apps") })
                    FilterChip(selected = includeSystem, onClick = { includeSystem = true }, label = { Text("Include System") })
                }
            }

            if (loading && report == null) {
                item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
            }

            report?.let { rep ->
                item {
                    DiagnosticHeaderCard(
                        title = "${rep.totalSensitiveGrants} tracked grant(s) across ${rep.visibleAppCount} app(s)",
                        status = rep.overallStatus,
                        accessMethod = rep.accessMethod,
                        explanation = rep.statusExplanation
                    )
                }

                items(rep.groups, key = { it.permissionName }) { grp ->
                    val expanded = expandedPerm == grp.permissionName
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { expandedPerm = if (expanded) null else grp.permissionName }
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        grp.shortName,
                                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily)
                                    )
                                    Text(
                                        "${grp.sensitivity.label} • Granted: ${grp.grantedApps.size} • Requested only: ${grp.requestedOnlyApps.size}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Icon(
                                    if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                    contentDescription = if (expanded) "Collapse" else "Expand"
                                )
                            }
                            Text(grp.explanation, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (expanded) {
                                if (grp.grantedApps.isNotEmpty()) {
                                    Text("Granted (${grp.grantedApps.size})", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
                                    grp.grantedApps.forEach { Text("• $it", style = MaterialTheme.typography.labelSmall) }
                                }
                                if (grp.requestedOnlyApps.isNotEmpty()) {
                                    Text("Requested, Not Granted (${grp.requestedOnlyApps.size})", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    grp.requestedOnlyApps.forEach { Text("• $it", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
