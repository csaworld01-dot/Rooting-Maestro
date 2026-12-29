package com.example.ui.screens.material

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.GppBad
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.InstalledModule
import com.example.data.model.ModuleBulkAction
import com.example.data.model.ModuleFilterMode
import com.example.data.model.ModuleZipInspection
import com.example.data.model.ModuleZipState
import com.example.data.model.PowerAction
import com.example.data.model.RootStatusLevel
import com.example.data.model.ShellExecutionBackend
import com.example.data.model.ShellHistoryEntry
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.MaestroUiState
import java.util.Locale

@Composable
fun MaterialRootManagerScreen(
    state: MaestroUiState,
    onCheckRoot: () -> Unit,
    onRefreshModules: () -> Unit,
    onToggleModuleDisabled: (String, Boolean) -> Unit,
    onToggleModuleRemoval: (String, Boolean) -> Unit,
    onDeleteModuleNow: (String) -> Unit = {},
    onSelectModuleRootDir: (String?) -> Unit = {},
    onSetModuleFilterMode: (ModuleFilterMode) -> Unit = {},
    onSetModuleSearchQuery: (String) -> Unit = {},
    onRunBulkModuleAction: (ModuleBulkAction) -> Unit = {},
    onRunShellCommand: (String) -> Unit,
    onToggleShellAsRoot: (Boolean) -> Unit,
    onToggleLegacySu: () -> Unit,
    onClearShellHistory: () -> Unit,
    onPowerAction: (PowerAction) -> Unit,
    onUnroot: () -> Unit,
    onClearUnrootOutput: () -> Unit,
    onBootstrapMaestroSu: () -> Unit,
    onCopyMaestroAsset: (String, String) -> Unit,
    onSetMaestroUidPolicy: (Int, Boolean) -> Unit,
    onOpenReinstallMaestro: () -> Unit = {},
    onPickModuleZip: () -> Unit,
    onInstallInspectedZip: () -> Unit,
    onClearZipState: () -> Unit,
    onOpenModuleStore: () -> Unit,
    onCopyText: (String, String) -> Unit,
    onRefreshShizuku: () -> Unit = {},
    onRequestShizuku: () -> Unit = {},
    onOpenShizukuApp: () -> Unit = {},
    onOpenFileManager: () -> Unit = {},
    onSelectShellBackend: (ShellExecutionBackend) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var sectionIndex by rememberSaveable { mutableIntStateOf(0) }
    var pendingPowerAction by remember { mutableStateOf<PowerAction?>(null) }
    var pendingDeleteModule by remember { mutableStateOf<InstalledModule?>(null) }
    var showUnrootConfirm by remember { mutableStateOf(false) }
    var shellInput by rememberSaveable { mutableStateOf("") }

    val sections = listOf("Status", "Modules", "Shell")
    val isRooted = state.rootAccess.status == RootStatusLevel.GRANTED

    if (showUnrootConfirm && isRooted) {
        AlertDialog(
            onDismissRequest = { showUnrootConfirm = false },
            icon = {
                Icon(
                    imageVector = Icons.Filled.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text("Unroot Device?") },
            text = {
                Text(
                    "This runs the ${state.rootAccess.providerName} unroot cleanup helper as root (removing modules where supported and checking for stock boot backups). " +
                        "You may still need to flash stock boot.img/init_boot.img or finish uninstall inside the ${state.rootAccess.providerName} app to completely remove kernel/ramdisk patches."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showUnrootConfirm = false
                        onUnroot()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_unroot_button")
                ) {
                    Text("Unroot Now")
                }
            },
            dismissButton = {
                TextButton(onClick = { showUnrootConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (pendingPowerAction != null) {
        val action = pendingPowerAction!!
        AlertDialog(
            onDismissRequest = { pendingPowerAction = null },
            icon = {
                Icon(Icons.Filled.PowerSettingsNew, contentDescription = null)
            },
            title = { Text("Confirm ${action.label}") },
            text = { Text("${action.warning}\n\nRuns: su -c \"${action.command}\"") },
            confirmButton = {
                Button(
                    onClick = {
                        pendingPowerAction = null
                        onPowerAction(action)
                    },
                    modifier = Modifier.testTag("confirm_power_action_button")
                ) {
                    Text(action.label)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingPowerAction = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    pendingDeleteModule?.let { mod ->
        AlertDialog(
            onDismissRequest = { pendingDeleteModule = null },
            icon = {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text("Delete '${mod.name}' Now?") },
            text = {
                Text(
                    "This immediately deletes ${state.effectiveModuleRootDir}/${mod.id} as root (rm -rf). " +
                        "Use this only to rescue broken modules. Reboot afterward to finish cleanup."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteModule = null
                        onDeleteModuleNow(mod.id)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_delete_module_now")
                ) {
                    Text("Delete Now")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteModule = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    sections.forEachIndexed { idx, label ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = sections.size),
                            onClick = { sectionIndex = idx },
                            selected = sectionIndex == idx,
                            modifier = Modifier.testTag("root_section_${label.lowercase()}")
                        ) {
                            Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            when (sectionIndex) {
                0 -> {
                    item {
                        RootStatusCard(
                            state = state,
                            onCheckRoot = onCheckRoot,
                            onRequestUnroot = { showUnrootConfirm = true },
                            onClearUnrootOutput = onClearUnrootOutput
                        )
                    }
                    item {
                        MaterialShizukuCard(
                            shizuku = state.shizukuState,
                            isRooted = isRooted,
                            onRefresh = onRefreshShizuku,
                            onRequestPermission = onRequestShizuku,
                            onOpenShizuku = onOpenShizukuApp,
                            onOpenFileManager = onOpenFileManager
                        )
                    }
                    item {
                        MaestroSuEngineCard(
                            state = state,
                            onBootstrap = onBootstrapMaestroSu,
                            onCopyAsset = onCopyMaestroAsset,
                            onSetUidPolicy = onSetMaestroUidPolicy,
                            onOpenReinstallMaestro = onOpenReinstallMaestro
                        )
                    }
                    item {
                        LegacySuCompatCard(
                            enabled = state.legacySuEnabled,
                            activeOnDevice = state.rootAccess.legacySuCompatActive,
                            onToggle = onToggleLegacySu
                        )
                    }
                    item {
                        QuickRootManagerLinksCard(
                            isRooted = isRooted,
                            installedCount = state.installedModules.size,
                            onOpenModules = { sectionIndex = 1 },
                            onOpenShell = { sectionIndex = 2 },
                            onOpenStore = onOpenModuleStore
                        )
                    }
                    item {
                        PowerControlsCard(
                            isRooted = isRooted,
                            onSelectPower = { pendingPowerAction = it }
                        )
                    }
                    if (state.rootAccess.checkedPaths.isNotEmpty()) {
                        item {
                            CheckedSuPathsCard(
                                paths = state.rootAccess.checkedPaths,
                                foundPath = state.rootAccess.suPathFound
                            )
                        }
                    }
                }

                1 -> {
                    item {
                        LocalModuleZipCard(
                            zipState = state.moduleZipState,
                            isRooted = isRooted,
                            installerBinary = state.rootAccess.installerBinary,
                            onPickZip = onPickModuleZip,
                            onInstall = onInstallInspectedZip,
                            onClear = onClearZipState,
                            onOpenStore = onOpenModuleStore,
                            onCopy = onCopyText
                        )
                    }

                    item {
                        ModuleManagerControlsCard(
                            selectedDir = state.selectedModuleRootDir,
                            effectiveDir = state.effectiveModuleRootDir,
                            isRooted = isRooted,
                            totalCount = state.installedModules.size,
                            queuedRemoveCount = state.installedModules.count { it.isMarkedForRemoval },
                            disabledCount = state.installedModules.count { it.isDisabled },
                            searchQuery = state.moduleSearchQuery,
                            filterMode = state.moduleFilterMode,
                            bulkBusy = state.moduleBulkBusy,
                            onSelectDir = onSelectModuleRootDir,
                            onQueryChange = onSetModuleSearchQuery,
                            onSelectFilter = onSetModuleFilterMode,
                            onBulkAction = onRunBulkModuleAction
                        )
                    }

                    val displayedModules = state.filteredModules

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (displayedModules.size == state.installedModules.size) {
                                    "Installed Modules (${state.installedModules.size})"
                                } else {
                                    "Showing ${displayedModules.size} of ${state.installedModules.size}"
                                },
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            IconButton(
                                onClick = onRefreshModules,
                                enabled = isRooted && !state.modulesLoading,
                                modifier = Modifier.testTag("refresh_installed_modules_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = "Refresh installed modules"
                                )
                            }
                        }
                    }

                    if (!isRooted) {
                        item {
                            InfoCalloutCard(
                                title = "Requires Rooted Device (uid=0)",
                                body = "Live /data/adb/modules & /data/adb/maestro/modules management unlocks automatically once su access is granted by Magisk, KernelSU, APatch, or maestro-su. You can still browse and download modules from the Store tab and inspect any local .zip above.",
                                actionLabel = "Open Web Store",
                                onAction = onOpenModuleStore
                            )
                        }
                    } else if (state.modulesLoading) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator()
                            }
                        }
                    } else if (state.modulesError != null) {
                        item {
                            InfoCalloutCard(
                                title = "Unable to read ${state.effectiveModuleRootDir}",
                                body = state.modulesError,
                                actionLabel = "Retry",
                                onAction = onRefreshModules
                            )
                        }
                    } else if (state.installedModules.isEmpty()) {
                        item {
                            InfoCalloutCard(
                                title = "No modules installed in this folder",
                                body = "Download a compatible module .zip from the Store tab, then tap Pick Local .zip above to inspect, lint, and install it via ${state.rootAccess.installerBinary ?: "your root daemon"}.",
                                actionLabel = "Browse Store",
                                onAction = onOpenModuleStore
                            )
                        }
                    } else if (displayedModules.isEmpty()) {
                        item {
                            InfoCalloutCard(
                                title = "No matching modules",
                                body = "No modules match your current search or filter chip.",
                                actionLabel = "Clear Filters",
                                onAction = {
                                    onSetModuleSearchQuery("")
                                    onSetModuleFilterMode(ModuleFilterMode.ALL)
                                }
                            )
                        }
                    } else {
                        items(displayedModules, key = { it.id }) { module ->
                            InstalledModuleCard(
                                module = module,
                                onToggleDisabled = { disable -> onToggleModuleDisabled(module.id, disable) },
                                onToggleRemoval = { remove -> onToggleModuleRemoval(module.id, remove) },
                                onRequestDeleteNow = { pendingDeleteModule = module }
                            )
                        }
                    }
                }

                2 -> {
                    item {
                        ShellRunnerCard(
                            input = shellInput,
                            onInputChange = { shellInput = it },
                            isRooted = isRooted,
                            shizukuReady = state.shizukuState.isReady,
                            shizukuUid = state.shizukuState.serverUid,
                            shellBackend = state.shellBackend,
                            runAsRoot = state.shellRunAsRoot,
                            running = state.shellRunning,
                            onSelectBackend = onSelectShellBackend,
                            onToggleAsRoot = onToggleShellAsRoot,
                            onRun = { cmd ->
                                onRunShellCommand(cmd)
                                shellInput = cmd
                            },
                            onClearHistory = onClearShellHistory,
                            hasHistory = state.shellHistory.isNotEmpty()
                        )
                    }

                    item {
                        com.example.ui.components.MaterialFlashComposerCard(
                            onCopyCommand = onCopyText
                        )
                    }

                    if (state.shellHistory.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = when {
                                            isRooted && state.shellBackend != ShellExecutionBackend.USER && state.shellBackend != ShellExecutionBackend.SHIZUKU ->
                                                "Ready for live su -c commands"
                                            state.shizukuState.isReady && state.shellBackend != ShellExecutionBackend.USER ->
                                                "Ready for Shizuku shell (uid=${state.shizukuState.serverUid})"
                                            else -> "Running in unprivileged shell (sh -c)"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Tap any quick preset above or enter a command to view real stdout, stderr, exit code, and execution time.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        items(state.shellHistory, key = { it.id }) { entry ->
                            ShellHistoryCard(
                                entry = entry,
                                onCopy = onCopyText
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun RootStatusCard(
    state: MaestroUiState,
    onCheckRoot: () -> Unit,
    onRequestUnroot: () -> Unit,
    onClearUnrootOutput: () -> Unit
) {
    val access = state.rootAccess
    val (accent, badgeLabel, icon) = when (access.status) {
        RootStatusLevel.GRANTED -> Triple(Color(0xFF10B981), "ROOT GRANTED", Icons.Filled.AdminPanelSettings)
        RootStatusLevel.DENIED_OR_UNAVAILABLE -> Triple(Color(0xFFF59E0B), "SU DENIED", Icons.Filled.Warning)
        RootStatusLevel.NOT_ROOTED -> Triple(MaterialTheme.colorScheme.error, "NOT ROOTED", Icons.Filled.GppBad)
        RootStatusLevel.CHECKING -> Triple(MaterialTheme.colorScheme.primary, "PROBING...", Icons.Filled.AdminPanelSettings)
        RootStatusLevel.UNKNOWN -> Triple(MaterialTheme.colorScheme.secondary, "UNCHECKED", Icons.Filled.AdminPanelSettings)
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("root_status_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = accent.copy(alpha = 0.16f),
                        modifier = Modifier.size(46.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = icon,
                                contentDescription = badgeLabel,
                                tint = accent,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = badgeLabel,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = accent
                        )
                        Text(
                            text = buildString {
                                append(access.providerName)
                                access.providerVersion?.let { append(" · $it") }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Text(
                text = access.diagnosticMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricTile(
                    label = "SELINUX",
                    value = access.selinuxMode,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "INSTALLER",
                    value = access.installerBinary?.substringAfterLast('/') ?: "None",
                    modifier = Modifier.weight(1f)
                )
            }

            if (access.uidLine.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = access.uidLine,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Button(
                onClick = onCheckRoot,
                enabled = access.status != RootStatusLevel.CHECKING,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("check_root_button")
            ) {
                if (access.status == RootStatusLevel.CHECKING) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Checking su binary...")
                } else {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (access.status == RootStatusLevel.GRANTED) "Re-verify Root Access" else "Check / Request Root Access")
                }
            }

            if (access.status == RootStatusLevel.GRANTED) {
                OutlinedButton(
                    onClick = onRequestUnroot,
                    enabled = !state.unrootRunning,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.7f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("unroot_device_button")
                ) {
                    if (state.unrootRunning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.error
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Running Unroot Helper...")
                    } else {
                        Icon(Icons.Filled.GppBad, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Unroot Device")
                    }
                }
            }

            state.unrootOutput?.let { out ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("unroot_output_card")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Unroot Log",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.error
                            )
                            IconButton(onClick = onClearUnrootOutput) {
                                Icon(Icons.Filled.Close, contentDescription = "Dismiss unroot log", modifier = Modifier.size(18.dp))
                            }
                        }
                        Text(
                            text = out,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LegacySuCompatCard(
    enabled: Boolean,
    activeOnDevice: Boolean,
    onToggle: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(
            1.dp,
            if (enabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
            else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("root_legacy_su_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Legacy SU",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (activeOnDevice) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(0xFF10B981).copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "COMPAT ACTIVE",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color(0xFF10B981),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    text = "enable this option and the old superuser by Clockworkmod will be compatible with Rooting Maestro",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = enabled,
                onCheckedChange = { onToggle() },
                modifier = Modifier.testTag("root_toggle_legacy_su")
            )
        }
    }
}

@Composable
private fun QuickRootManagerLinksCard(
    isRooted: Boolean,
    installedCount: Int,
    onOpenModules: () -> Unit,
    onOpenShell: () -> Unit,
    onOpenStore: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Manager Tools",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenModules,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("root_quick_modules_btn")
                ) {
                    Icon(Icons.Filled.Extension, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isRooted) "Mods ($installedCount)" else "ZIP Tool", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onOpenShell,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("root_quick_shell_btn")
                ) {
                    Icon(Icons.Filled.Terminal, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Shell", maxLines = 1)
                }
            }
            Button(
                onClick = onOpenStore,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("root_open_module_store_btn")
            ) {
                Icon(Icons.Filled.Store, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Browse Live Web Module Store")
            }
        }
    }
}

@Composable
private fun PowerControlsCard(
    isRooted: Boolean,
    onSelectPower: (PowerAction) -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.PowerSettingsNew,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Power Actions",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = if (isRooted) "su unlocked" else "Needs root",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PowerAction.entries.forEach { action ->
                    OutlinedButton(
                        onClick = { onSelectPower(action) },
                        enabled = isRooted,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("power_${action.name.lowercase()}")
                    ) {
                        Text(
                            text = action.label.removePrefix("Reboot "),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CheckedSuPathsCard(
    paths: List<String>,
    foundPath: String?
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "Probed su Candidate Paths",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            paths.forEach { p ->
                val hit = p == foundPath
                Text(
                    text = "${if (hit) "[FOUND]" else "[MISS ]"} $p",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = if (hit) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun LocalModuleZipCard(
    zipState: ModuleZipState,
    isRooted: Boolean,
    installerBinary: String?,
    onPickZip: () -> Unit,
    onInstall: () -> Unit,
    onClear: () -> Unit,
    onOpenStore: () -> Unit,
    onCopy: (String, String) -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.FolderZip,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Install / Inspect Module .zip",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (zipState !is ModuleZipState.Idle) {
                    IconButton(onClick = onClear) {
                        Icon(Icons.Filled.Close, contentDescription = "Clear selected ZIP")
                    }
                }
            }

            when (zipState) {
                is ModuleZipState.Idle -> {
                    Text(
                        text = "Pick any downloaded Magisk, KernelSU, or APatch module .zip to verify its module.prop metadata and SHA-256 checksum — and install it directly if rooted.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onPickZip,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pick_module_zip_button")
                        ) {
                            Icon(Icons.Filled.FolderZip, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Pick Local .zip")
                        }
                        OutlinedButton(
                            onClick = onOpenStore,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Store, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Get Modules")
                        }
                    }
                }

                is ModuleZipState.Inspecting -> {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text("Inspecting module.prop & computing SHA-256...", style = MaterialTheme.typography.bodyMedium)
                    }
                }

                is ModuleZipState.Inspected -> {
                    ZipInfoBody(
                        info = zipState.info,
                        isRooted = isRooted,
                        installerBinary = installerBinary,
                        installing = false,
                        onInstall = onInstall,
                        onCopy = onCopy
                    )
                }

                is ModuleZipState.Installing -> {
                    ZipInfoBody(
                        info = zipState.info,
                        isRooted = isRooted,
                        installerBinary = installerBinary,
                        installing = true,
                        onInstall = {},
                        onCopy = onCopy
                    )
                }

                is ModuleZipState.InstallFinished -> {
                    ZipInfoBody(
                        info = zipState.info,
                        isRooted = isRooted,
                        installerBinary = installerBinary,
                        installing = false,
                        onInstall = onInstall,
                        onCopy = onCopy
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (zipState.exitCode == 0) Color(0xFF10B981).copy(alpha = 0.14f)
                        else MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Installer exit code: ${zipState.exitCode}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (zipState.exitCode == 0) Color(0xFF10B981) else MaterialTheme.colorScheme.error
                                )
                                IconButton(
                                    onClick = { onCopy(zipState.output, "Module install log") },
                                    modifier = Modifier.testTag("copy_module_install_log_button")
                                ) {
                                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copy install log", modifier = Modifier.size(16.dp))
                                }
                            }
                            Text(
                                text = zipState.output,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                is ModuleZipState.Error -> {
                    Text(
                        text = zipState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    OutlinedButton(onClick = onPickZip, shape = RoundedCornerShape(12.dp)) {
                        Text("Pick another .zip")
                    }
                }
            }
        }
    }
}

@Composable
private fun ZipInfoBody(
    info: ModuleZipInspection,
    isRooted: Boolean,
    installerBinary: String?,
    installing: Boolean,
    onInstall: () -> Unit,
    onCopy: (String, String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = info.moduleName ?: info.fileName,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = "${info.moduleVersion ?: "Unknown ver"} · ${info.moduleAuthor ?: "Unknown author"} · ${formatBytes(info.fileSizeBytes)} · ${info.entryCount} entries",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        info.moduleDescription?.let {
            Text(text = it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
        }
        ZipInspectionBadgesRow(info = info)
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "SHA-256: ${info.sha256Hex.take(24)}…",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { onCopy(info.sha256Hex, "Module SHA-256") }) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copy SHA-256", modifier = Modifier.size(16.dp))
                }
            }
        }
        if (isRooted && installerBinary != null && info.hasModuleProp) {
            Button(
                onClick = onInstall,
                enabled = !installing,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("install_module_zip_button")
            ) {
                if (installing) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    Spacer(Modifier.width(8.dp))
                    Text("Installing via ${installerBinary.substringAfterLast('/')}...")
                } else {
                    Text("Install Module via ${installerBinary.substringAfterLast('/')}")
                }
            }
        } else {
            val manualCmd = "magisk --install-module /sdcard/Download/${info.fileName}"
            OutlinedButton(
                onClick = { onCopy(manualCmd, "Install CLI command") },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (!info.hasModuleProp) "Copy CLI (missing module.prop)" else "Copy Flash Command (Needs Root)")
            }
        }
    }
}

@Composable
private fun InstalledModuleCard(
    module: InstalledModule,
    onToggleDisabled: (Boolean) -> Unit,
    onToggleRemoval: (Boolean) -> Unit,
    onRequestDeleteNow: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(
            1.dp,
            if (module.isMarkedForRemoval) MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
            else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = module.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${module.version} · ${module.author} · ${module.id}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = !module.isDisabled,
                    enabled = !module.isMarkedForRemoval,
                    onCheckedChange = { enabled -> onToggleDisabled(!enabled) },
                    modifier = Modifier.testTag("toggle_module_${module.id}")
                )
            }
            Text(
                text = module.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when {
                        module.isMarkedForRemoval -> "Marked for removal on next reboot"
                        module.hasUpdate -> "Update staged"
                        module.isDisabled -> "Disabled"
                        else -> "Active"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = when {
                        module.isMarkedForRemoval -> MaterialTheme.colorScheme.error
                        module.isDisabled -> MaterialTheme.colorScheme.onSurfaceVariant
                        else -> Color(0xFF10B981)
                    }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = { onToggleRemoval(!module.isMarkedForRemoval) },
                        modifier = Modifier.testTag("remove_module_${module.id}")
                    ) {
                        Icon(
                            imageVector = if (module.isMarkedForRemoval) Icons.Filled.RestoreFromTrash else Icons.Filled.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(if (module.isMarkedForRemoval) "Undo" else "On Reboot")
                    }
                    TextButton(
                        onClick = onRequestDeleteNow,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.testTag("delete_now_module_${module.id}")
                    ) {
                        Text("Delete Now")
                    }
                }
            }
        }
    }
}

@Composable
internal fun ShellRunnerCard(
    input: String,
    onInputChange: (String) -> Unit,
    isRooted: Boolean,
    shizukuReady: Boolean,
    shizukuUid: Int,
    shellBackend: ShellExecutionBackend,
    runAsRoot: Boolean,
    running: Boolean,
    onSelectBackend: (ShellExecutionBackend) -> Unit,
    onToggleAsRoot: (Boolean) -> Unit,
    onRun: (String) -> Unit,
    onClearHistory: () -> Unit,
    hasHistory: Boolean,
    tagPrefix: String = "root_",
    modifier: Modifier = Modifier
) {
    val activeLabel = when (shellBackend) {
        ShellExecutionBackend.AUTO -> when {
            isRooted -> "Root Shell (su -c)"
            shizukuReady -> "Shizuku Shell (uid=$shizukuUid)"
            else -> "User Shell (sh -c)"
        }
        ShellExecutionBackend.ROOT -> if (isRooted) "Root Shell (su -c)" else "User Shell (Root off)"
        ShellExecutionBackend.SHIZUKU -> if (shizukuReady) "Shizuku Shell (uid=$shizukuUid)" else "User Shell (Shizuku off)"
        ShellExecutionBackend.USER -> "User Shell (sh -c)"
    }
    val presets = listOf(
        "id",
        "uname -a",
        "getenforce",
        "ls -la /data/adb/modules",
        "getprop ro.build.fingerprint"
    )
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Terminal,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = activeLabel,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (hasHistory) {
                    TextButton(onClick = onClearHistory) { Text("Clear") }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ShellExecutionBackend.entries.forEach { mode ->
                    val available = when (mode) {
                        ShellExecutionBackend.ROOT -> isRooted
                        ShellExecutionBackend.SHIZUKU -> shizukuReady
                        else -> true
                    }
                    FilterChip(
                        selected = shellBackend == mode,
                        onClick = { onSelectBackend(mode) },
                        label = {
                            Text(
                                text = if (!available) "${mode.label} (off)" else mode.label,
                                style = MaterialTheme.typography.labelSmall
                            )
                        },
                        modifier = Modifier.testTag("${tagPrefix}shell_backend_${mode.name.lowercase()}")
                    )
                }
            }

            OutlinedTextField(
                value = input,
                onValueChange = onInputChange,
                singleLine = true,
                placeholder = { Text("Enter shell command (e.g. id, uname -a)") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onRun(input) }),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${tagPrefix}shell_input")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                presets.forEach { preset ->
                    FilterChip(
                        selected = false,
                        onClick = { onRun(preset) },
                        label = {
                            Text(
                                text = preset,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily)
                            )
                        }
                    )
                }
            }

            Button(
                onClick = { onRun(input) },
                enabled = !running && input.isNotBlank(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${tagPrefix}shell_run_button")
            ) {
                if (running) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    Spacer(Modifier.width(8.dp))
                    Text("Running...")
                } else {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Execute Command")
                }
            }
        }
    }
}

@Composable
internal fun ShellHistoryCard(
    entry: ShellHistoryEntry,
    onCopy: (String, String) -> Unit
) {
    val ok = entry.exitCode == 0
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${if (entry.asRoot) "#" else "$"} ${entry.command}",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                IconButton(onClick = {
                    val text = buildString {
                        if (entry.stdout.isNotBlank()) appendLine(entry.stdout)
                        if (entry.stderr.isNotBlank()) appendLine(entry.stderr)
                    }.trim()
                    onCopy(text, "Shell output")
                }) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copy shell output", modifier = Modifier.size(16.dp))
                }
            }
            Text(
                text = "${entry.backendLabel} · exit ${entry.exitCode} · ${entry.durationMs}ms",
                style = MaterialTheme.typography.labelSmall,
                color = if (ok) Color(0xFF10B981) else MaterialTheme.colorScheme.error
            )
            if (entry.stdout.isNotBlank()) {
                Text(
                    text = entry.stdout,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (entry.stderr.isNotBlank()) {
                Text(
                    text = entry.stderr,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.error
                )
            }
            if (entry.stdout.isBlank() && entry.stderr.isBlank()) {
                Text(
                    text = "(no output)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun InfoCalloutCard(
    title: String,
    body: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(text = title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
            Text(text = body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(onClick = onAction, shape = RoundedCornerShape(10.dp)) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
private fun MetricTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

internal fun formatBytes(bytes: Long): String = when {
    bytes <= 0L -> "size N/A"
    bytes >= 1_048_576L -> String.format(Locale.US, "%.2f MB", bytes / 1_048_576.0)
    bytes >= 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> "$bytes B"
}
