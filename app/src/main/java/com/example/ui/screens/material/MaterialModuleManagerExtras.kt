package com.example.ui.screens.material

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.PowerOff
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ModuleBulkAction
import com.example.data.model.ModuleFilterMode
import com.example.data.model.ModuleZipInspection
import com.example.data.repository.MaestroSuEngine
import com.example.data.repository.RootShellManager
import com.example.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ModuleManagerControlsCard(
    selectedDir: String?,
    effectiveDir: String,
    isRooted: Boolean,
    totalCount: Int,
    queuedRemoveCount: Int,
    disabledCount: Int,
    searchQuery: String,
    filterMode: ModuleFilterMode,
    bulkBusy: Boolean,
    onSelectDir: (String?) -> Unit,
    onQueryChange: (String) -> Unit,
    onSelectFilter: (ModuleFilterMode) -> Unit,
    onBulkAction: (ModuleBulkAction) -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("module_manager_controls_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.FolderOpen,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Module Directory & Rescue",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = effectiveDir,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (bulkBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                }
            }

            // Directory switcher chips: Auto (active provider), /data/adb/modules, /data/adb/maestro/modules
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedDir == null,
                    onClick = { onSelectDir(null) },
                    label = { Text("Auto") },
                    modifier = Modifier.testTag("module_dir_auto")
                )
                FilterChip(
                    selected = selectedDir == RootShellManager.DEFAULT_MODULE_DIR,
                    onClick = { onSelectDir(RootShellManager.DEFAULT_MODULE_DIR) },
                    label = { Text("Magisk/KSU/APatch") },
                    modifier = Modifier.testTag("module_dir_adb")
                )
                FilterChip(
                    selected = selectedDir == MaestroSuEngine.MAESTRO_MODULES_DIR,
                    onClick = { onSelectDir(MaestroSuEngine.MAESTRO_MODULES_DIR) },
                    label = { Text("Maestro") },
                    modifier = Modifier.testTag("module_dir_maestro")
                )
            }

            if (isRooted && totalCount > 0) {
                // One-tap rescue action bar
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = { onBulkAction(ModuleBulkAction.DISABLE_ALL) },
                        enabled = !bulkBusy,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("modules_disable_all_button")
                    ) {
                        Icon(Icons.Filled.PowerOff, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Disable All", style = MaterialTheme.typography.labelMedium)
                    }
                    if (disabledCount > 0) {
                        OutlinedButton(
                            onClick = { onBulkAction(ModuleBulkAction.ENABLE_ALL) },
                            enabled = !bulkBusy,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("modules_enable_all_button")
                        ) {
                            Icon(Icons.Filled.TaskAlt, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Enable All ($disabledCount)", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    if (queuedRemoveCount > 0) {
                        OutlinedButton(
                            onClick = { onBulkAction(ModuleBulkAction.CLEAR_REMOVALS) },
                            enabled = !bulkBusy,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("modules_clear_removals_button")
                        ) {
                            Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Undo Removals ($queuedRemoveCount)", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    placeholder = { Text("Search installed modules...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onQueryChange("") }) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear search", modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("module_search_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ModuleFilterMode.entries.forEach { mode ->
                        FilterChip(
                            selected = filterMode == mode,
                            onClick = { onSelectFilter(mode) },
                            label = { Text(mode.label) },
                            modifier = Modifier.testTag("module_filter_${mode.name.lowercase()}")
                        )
                    }
                }
            } else if (isRooted) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Filled.HealthAndSafety, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
                    Text(
                        text = "Rescue controls appear automatically when modules are installed in this folder.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ZipInspectionBadgesRow(
    info: ModuleZipInspection,
    modifier: Modifier = Modifier
) {
    val badges = buildList {
        if (info.hasModuleProp) {
            val (color, text) = when {
                info.propLintErrors > 0 -> Color(0xFFEF4444) to "module.prop: ${info.propLintSummary ?: "Errors"}"
                info.propLintWarnings > 0 -> Color(0xFFF59E0B) to "module.prop: ${info.propLintSummary ?: "Warnings"}"
                else -> Color(0xFF10B981) to "module.prop: ${info.propLintSummary ?: "OK"}"
            }
            add(text to color)
        } else {
            add("No module.prop" to Color(0xFFF59E0B))
        }
        if (info.hasCustomizeScript) add("customize.sh" to Color(0xFF3B82F6))
        if (info.hasPostFsData) add("post-fs-data.sh" to Color(0xFFF59E0B))
        if (info.hasServiceScript) add("service.sh" to Color(0xFF14B8A6))
        if (info.hasUninstallScript) add("uninstall.sh" to Color(0xFF8B5CF6))
        if (info.hasZygisk) add("Zygisk" to Color(0xFFEC4899))
        if (info.hasSystemOverlay) add("system/" to Color(0xFF6366F1))
    }

    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        badges.forEach { (label, accent) ->
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = accent.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = accent,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }
        }
    }
}
