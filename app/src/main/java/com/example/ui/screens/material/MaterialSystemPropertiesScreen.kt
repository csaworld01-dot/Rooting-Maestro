package com.example.ui.screens.material

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.unit.dp
import com.example.data.model.DiagnosticCheckStatus
import com.example.data.model.RootStatusLevel
import com.example.data.repository.MaestroStorage
import com.example.data.repository.PropCategory
import com.example.data.repository.SystemPropertiesExplorerEngine
import com.example.data.repository.SystemPropertiesSnapshot
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.MaestroUiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MaterialSystemPropertiesScreen(
    state: MaestroUiState,
    onCopyText: (String, String) -> Unit,
    onShowMessage: (String) -> Unit,
    onRunShizukuProp: suspend (String) -> String?,
    modifier: Modifier = Modifier
) {
    val appContext = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val hasRoot = state.rootAccess.status == RootStatusLevel.GRANTED
    val hasShizuku = state.shizukuState.isReady

    var useElevated by remember { mutableStateOf(false) }
    var snapshot by remember { mutableStateOf<SystemPropertiesSnapshot?>(null) }
    var loading by remember { mutableStateOf(false) }
    var loadJob by remember { mutableStateOf<Job?>(null) }
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(PropCategory.ALL) }
    var redactExport by remember { mutableStateOf(true) }

    fun loadProps() {
        loadJob?.cancel()
        loading = true
        loadJob = scope.launch {
            val result = SystemPropertiesExplorerEngine.load(
                suPath = if (useElevated && hasRoot) state.rootAccess.suPathFound else null,
                useShizuku = useElevated && !hasRoot && hasShizuku,
                shizukuExecutor = onRunShizukuProp
            )
            snapshot = result
            loading = false
        }
    }

    LaunchedEffect(useElevated, hasRoot, hasShizuku) { loadProps() }

    val filtered = remember(snapshot, query, category) {
        snapshot?.let { SystemPropertiesExplorerEngine.filter(it.props, query, category) }.orEmpty()
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier.fillMaxSize().widthIn(max = 760.dp).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("System Properties", style = MaterialTheme.typography.titleLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = { loadProps() },
                        enabled = !loading,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("sysprops_refresh")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh properties", modifier = Modifier.size(16.dp))
                    }
                    OutlinedButton(
                        onClick = {
                            if (filtered.isEmpty()) return@OutlinedButton
                            scope.launch {
                                val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                                MaestroStorage.writeTextWithPrivilegedFallback(
                                    context = appContext,
                                    subDir = MaestroStorage.SUB_EXPORTS,
                                    fileName = "maestro_props_$stamp.txt",
                                    content = SystemPropertiesExplorerEngine.formatExport(filtered, redactExport),
                                    suPath = state.rootAccess.suPathFound,
                                    shizukuReady = hasShizuku
                                ).fold(
                                    onSuccess = { (p, _) -> onShowMessage("Exported: $p") },
                                    onFailure = { onShowMessage("Export failed: ${it.message}") }
                                )
                            }
                        },
                        enabled = filtered.isNotEmpty(),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("sysprops_export")
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = "Export properties", modifier = Modifier.size(16.dp))
                    }
                }
            }

            snapshot?.let { snap ->
                DiagnosticHeaderCard(
                    title = "${snap.props.size} properties (read-only)",
                    status = if (snap.props.isNotEmpty()) DiagnosticCheckStatus.PASS else DiagnosticCheckStatus.UNAVAILABLE,
                    accessMethod = snap.privilegeLabel,
                    explanation = snap.errorNote ?: "Tap any property row to copy its key=value pair. Elevated reading is optional."
                )
            }

            if (hasRoot || hasShizuku) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (hasRoot) "Optional: use Root (su) for read-only getprop"
                        else "Optional: use Shizuku for read-only getprop",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    Switch(checked = useElevated, onCheckedChange = { useElevated = it })
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                placeholder = { Text("Search property key or value...") },
                modifier = Modifier.fillMaxWidth().testTag("sysprops_search")
            )

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PropCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        label = { Text(cat.label) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Showing ${filtered.size} • Redact export",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                Switch(checked = redactExport, onCheckedChange = { redactExport = it })
            }

            if (loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(filtered, key = { it.key }) { prop ->
                    Card(
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onCopyText("${prop.key}=${prop.value}", prop.key) }
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = prop.key,
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = prop.value.ifBlank { "(empty)" },
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}
