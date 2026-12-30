package com.example.ui.screens.material

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.RootStatusLevel
import com.example.data.repository.FileAccessBackend
import com.example.data.repository.FileClipboard
import com.example.data.repository.FileEncryptionEngine
import com.example.data.repository.FileEntry
import com.example.data.repository.FileManagerEngine
import com.example.data.repository.FileManagerTabController
import com.example.data.repository.FileManagerTabsState
import com.example.data.repository.MaestroStorage
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.MaestroUiState
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@Composable
fun MaterialFileManagerSection(
    state: MaestroUiState,
    onRefreshShizuku: () -> Unit,
    onRequestShizuku: () -> Unit,
    onCopyText: (String, String) -> Unit,
    onUpdateTabs: ((FileManagerTabsState) -> FileManagerTabsState) -> Unit = {},
    onMarkEncryptionWarningSeen: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val bookmarks = remember(context) { FileManagerEngine.defaultBookmarks(context) }
    val homePath = remember(bookmarks) {
        bookmarks.firstOrNull()?.path ?: MaestroStorage.defaultHomePath(context)
    }
    val rootGranted = state.rootAccess.status == RootStatusLevel.GRANTED
    val shizukuReady = state.shizukuState.isReady
    val suPath = state.rootAccess.suPathFound

    val tabsState = state.fileManagerTabsState
    val activeTab = tabsState.activeTab
    val activeTabId = activeTab.id
    val currentPath = activeTab.path
    val preferredBackend = activeTab.preferredBackend
    val activeBackend = FileManagerEngine.resolveBackend(preferredBackend, rootGranted, shizukuReady)
    val showHidden = activeTab.showHidden
    val searchQuery = activeTab.searchQuery

    val tabEntriesCache = remember { mutableStateMapOf<Long, List<FileEntry>>() }
    val tabErrorsCache = remember { mutableStateMapOf<Long, String?>() }
    val tabLoadedKeys = remember { mutableStateMapOf<Long, String>() }
    val tabScrollStates = remember { mutableStateMapOf<Long, ScrollState>() }
    val listingScrollState = tabScrollStates.getOrPut(activeTabId) { ScrollState(activeTab.scrollOffsetPx) }

    val entries = tabEntriesCache[activeTabId].orEmpty()
    val errorMsg = tabErrorsCache[activeTabId]
    var loading by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var clipboard by remember { mutableStateOf<FileClipboard?>(null) }
    var refreshTick by remember { mutableStateOf(0) }
    var lastLoadedRefreshTick by remember { mutableStateOf<Map<Long, Int>>(emptyMap()) }
    var pendingScrollRestoreTabId by remember { mutableStateOf<Long?>(null) }

    // Dialog states
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var showCreateFileDialog by remember { mutableStateOf(false) }
    var createInput by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<FileEntry?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<FileEntry?>(null) }
    var chmodTarget by remember { mutableStateOf<FileEntry?>(null) }
    var chmodInput by remember { mutableStateOf("0644") }
    var infoTarget by remember { mutableStateOf<FileEntry?>(null) }
    var infoSha256 by remember { mutableStateOf<String?>(null) }
    var editingFile by remember { mutableStateOf<FileEntry?>(null) }
    var editingText by remember { mutableStateOf("") }
    var editingLoading by remember { mutableStateOf(false) }
    var editingSaving by remember { mutableStateOf(false) }
    var editingError by remember { mutableStateOf<String?>(null) }
    // v1.3.9 Stable: Encryption states inside existing File Manager
    var encryptedFilterOnly by remember { mutableStateOf(false) }
    var selectMode by remember { mutableStateOf(false) }
    var selectedPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var encryptTargets by remember { mutableStateOf<List<FileEntry>>(emptyList()) }
    var decryptTarget by remember { mutableStateOf<FileEntry?>(null) }

    val saveCurrentScroll: () -> Unit = {
        val currentOffset = listingScrollState.value
        onUpdateTabs { FileManagerTabController.setScrollOffset(it, activeTabId, currentOffset) }
    }

    val navigateActiveTab: (String) -> Unit = { targetPath ->
        onUpdateTabs { FileManagerTabController.navigateTo(it, activeTabId, targetPath) }
        scope.launch { tabScrollStates[activeTabId]?.scrollTo(0) }
    }

    // Persist scroll offset as the user scrolls inside the active tab listing.
    LaunchedEffect(activeTabId, listingScrollState) {
        snapshotFlow { listingScrollState.value }
            .distinctUntilChanged()
            .collect { offset ->
                onUpdateTabs { FileManagerTabController.setScrollOffset(it, activeTabId, offset) }
            }
    }

    val loadKey = "$currentPath|${activeBackend.name}"
    LaunchedEffect(activeTabId, currentPath, activeBackend, refreshTick) {
        val alreadyLoaded = tabLoadedKeys[activeTabId] == loadKey &&
            lastLoadedRefreshTick[activeTabId] == refreshTick &&
            tabEntriesCache.containsKey(activeTabId)
        if (alreadyLoaded) {
            loading = false
            if (pendingScrollRestoreTabId == activeTabId) {
                listingScrollState.scrollTo(activeTab.scrollOffsetPx)
                pendingScrollRestoreTabId = null
            }
            return@LaunchedEffect
        }
        loading = true
        tabErrorsCache[activeTabId] = null
        val res = FileManagerEngine.listDirectory(currentPath, activeBackend, suPath)
        tabEntriesCache[activeTabId] = res.entries
        tabErrorsCache[activeTabId] = res.error
        tabLoadedKeys[activeTabId] = "${res.path}|${activeBackend.name}"
        lastLoadedRefreshTick = lastLoadedRefreshTick + (activeTabId to refreshTick)
        if (res.path != currentPath) {
            onUpdateTabs { FileManagerTabController.syncResolvedPath(it, activeTabId, res.path) }
        }
        loading = false
        listingScrollState.scrollTo(activeTab.scrollOffsetPx)
        pendingScrollRestoreTabId = null
    }

    val visibleEntries = remember(entries, showHidden, searchQuery, encryptedFilterOnly) {
        val q = searchQuery.trim().lowercase()
        entries.filter { item ->
            (showHidden || !item.isHidden) &&
                (!encryptedFilterOnly || FileEncryptionEngine.isEncryptedFile(item.name)) &&
                (q.isEmpty() || item.name.lowercase().contains(q))
        }
    }

    val openTextEditor: (FileEntry) -> Unit = { entry ->
        editingFile = entry
        editingText = ""
        editingError = null
        editingLoading = true
        scope.launch {
            val res = FileManagerEngine.readTextFile(entry.fullPath, activeBackend, suPath)
            editingLoading = false
            res.fold(
                onSuccess = { editingText = it },
                onFailure = { err ->
                    editingFile = null
                    statusMsg = "Open failed: ${err.message}"
                }
            )
        }
    }

    // --- Dialogs ---
    if (encryptTargets.isNotEmpty()) {
        FileEncryptDialog(
            targets = encryptTargets,
            activeBackend = activeBackend,
            suPath = suPath,
            encryptionWarningSeen = state.encryptionWarningSeen,
            onMarkWarningSeen = onMarkEncryptionWarningSeen,
            onFinished = { msg, shouldRefresh ->
                encryptTargets = emptyList()
                selectMode = false
                selectedPaths = emptySet()
                statusMsg = msg
                if (shouldRefresh) refreshTick++
            },
            onDismiss = { encryptTargets = emptyList() }
        )
    }

    decryptTarget?.let { target ->
        FileDecryptDialog(
            entry = target,
            activeBackend = activeBackend,
            suPath = suPath,
            onFinished = { msg, shouldRefresh ->
                decryptTarget = null
                statusMsg = msg
                if (shouldRefresh) refreshTick++
            },
            onDismiss = { decryptTarget = null }
        )
    }

    if (showCreateFolderDialog) {
        AlertDialog(
            onDismissRequest = { showCreateFolderDialog = false },
            title = { Text("New Folder") },
            text = {
                OutlinedTextField(
                    value = createInput,
                    onValueChange = { createInput = it },
                    label = { Text("Folder name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("fm_create_folder_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val name = createInput
                        showCreateFolderDialog = false
                        scope.launch {
                            FileManagerEngine.createFolder(currentPath, name, activeBackend, suPath).fold(
                                onSuccess = {
                                    statusMsg = it
                                    refreshTick++
                                },
                                onFailure = { statusMsg = it.message ?: "Failed creating folder" }
                            )
                        }
                    },
                    modifier = Modifier.testTag("fm_create_folder_confirm")
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateFolderDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showCreateFileDialog) {
        AlertDialog(
            onDismissRequest = { showCreateFileDialog = false },
            title = { Text("New File") },
            text = {
                OutlinedTextField(
                    value = createInput,
                    onValueChange = { createInput = it },
                    label = { Text("File name (e.g. notes.txt)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("fm_create_file_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val name = createInput
                        showCreateFileDialog = false
                        scope.launch {
                            FileManagerEngine.createFile(currentPath, name, activeBackend, suPath).fold(
                                onSuccess = {
                                    statusMsg = it
                                    refreshTick++
                                },
                                onFailure = { statusMsg = it.message ?: "Failed creating file" }
                            )
                        }
                    },
                    modifier = Modifier.testTag("fm_create_file_confirm")
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateFileDialog = false }) { Text("Cancel") }
            }
        )
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename") },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    label = { Text("New name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val newName = renameInput
                    renameTarget = null
                    scope.launch {
                        FileManagerEngine.renameItem(target.fullPath, newName, activeBackend, suPath).fold(
                            onSuccess = {
                                statusMsg = it
                                refreshTick++
                            },
                            onFailure = { statusMsg = it.message ?: "Rename failed" }
                        )
                    }
                }) { Text("Rename") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete '${target.name}'?") },
            text = {
                Text(
                    if (target.isDirectory) "Deletes this folder and everything inside it via ${activeBackend.label}."
                    else "Permanently deletes ${target.fullPath} via ${activeBackend.label}."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        deleteTarget = null
                        scope.launch {
                            FileManagerEngine.deleteItem(target.fullPath, target.isDirectory, activeBackend, suPath).fold(
                                onSuccess = {
                                    statusMsg = it
                                    refreshTick++
                                },
                                onFailure = { statusMsg = it.message ?: "Delete failed" }
                            )
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
            }
        )
    }

    chmodTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { chmodTarget = null },
            title = { Text("Permissions (chmod)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(target.name, style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily))
                    OutlinedTextField(
                        value = chmodInput,
                        onValueChange = { chmodInput = it },
                        label = { Text("Octal mode (e.g. 0644, 0755)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("0644", "0755", "0600").forEach { mode ->
                            FilterChip(
                                selected = chmodInput == mode,
                                onClick = { chmodInput = mode },
                                label = { Text(mode, style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily)) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val mode = chmodInput
                    chmodTarget = null
                    scope.launch {
                        FileManagerEngine.chmodItem(target.fullPath, mode, activeBackend, suPath).fold(
                            onSuccess = {
                                statusMsg = it
                                refreshTick++
                            },
                            onFailure = { statusMsg = it.message ?: "chmod failed" }
                        )
                    }
                }) { Text("Apply") }
            },
            dismissButton = {
                TextButton(onClick = { chmodTarget = null }) { Text("Cancel") }
            }
        )
    }

    infoTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { infoTarget = null },
            title = { Text(target.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Path: ${target.fullPath}", style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily))
                    Text("Type: ${if (target.isDirectory) "Directory" else if (target.isSymlink) "Symlink -> ${target.symlinkTarget}" else "File"}", style = MaterialTheme.typography.bodySmall)
                    if (!target.isDirectory) {
                        Text("Size: ${FileManagerEngine.formatBytes(target.sizeBytes)} (${target.sizeBytes} bytes)", style = MaterialTheme.typography.bodySmall)
                    }
                    if (target.permissions.isNotBlank()) {
                        Text("Mode: ${target.permissions}  ${target.owner}:${target.group}", style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily))
                    }
                    if (target.modifiedLabel.isNotBlank()) {
                        Text("Modified: ${target.modifiedLabel}", style = MaterialTheme.typography.bodySmall)
                    }
                    infoSha256?.let { hash ->
                        Text(
                            text = "SHA-256: $hash",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            },
            confirmButton = {
                if (!target.isDirectory && infoSha256 == null) {
                    TextButton(onClick = {
                        scope.launch {
                            FileManagerEngine.computeSha256(target.fullPath, activeBackend, suPath).fold(
                                onSuccess = { infoSha256 = it },
                                onFailure = { infoSha256 = "Error: ${it.message}" }
                            )
                        }
                    }) {
                        Icon(Icons.Filled.Fingerprint, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("SHA-256")
                    }
                } else {
                    TextButton(onClick = { onCopyText(infoSha256 ?: target.fullPath, if (infoSha256 != null) "SHA-256" else "Path") }) {
                        Text(if (infoSha256 != null) "Copy Hash" else "Copy Path")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { infoTarget = null }) { Text("Close") }
            }
        )
    }

    editingFile?.let { file ->
        AlertDialog(
            onDismissRequest = { editingFile = null },
            title = {
                Text(
                    text = file.name,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            text = {
                if (editingLoading) {
                    Box(modifier = Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${file.fullPath} (${activeBackend.label})",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        editingError?.let { errText ->
                            Text(
                                text = errText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        OutlinedTextField(
                            value = editingText,
                            onValueChange = { editingText = it },
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 200.dp)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !editingLoading && !editingSaving,
                    onClick = {
                        editingSaving = true
                        editingError = null
                        scope.launch {
                            FileManagerEngine.writeTextFile(file.fullPath, editingText, activeBackend, suPath).fold(
                                onSuccess = {
                                    statusMsg = it
                                    editingFile = null
                                    editingError = null
                                    refreshTick++
                                },
                                onFailure = { err ->
                                    editingError = err.message ?: "Save failed"
                                }
                            )
                            editingSaving = false
                        }
                    }
                ) {
                    Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (editingSaving) "Saving…" else "Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingFile = null }) { Text("Close") }
            }
        )
    }

    // --- Main File Manager Body ---
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("file_manager_screen"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header & Backend Switcher
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Built-in File Manager",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Active mode: ${activeBackend.label}" + when (activeBackend) {
                                FileAccessBackend.ROOT -> " (uid=0)"
                                FileAccessBackend.SHIZUKU -> " (uid=${state.shizukuState.serverUid})"
                                else -> " (standard storage)"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = if (activeBackend != FileAccessBackend.LOCAL) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row {
                        IconButton(
                            onClick = {
                                onUpdateTabs { FileManagerTabController.setShowHidden(it, activeTabId, !showHidden) }
                            },
                            modifier = Modifier.testTag("fm_toggle_hidden")
                        ) {
                            Icon(
                                imageVector = if (showHidden) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                                contentDescription = if (showHidden) "Hide dotfiles" else "Show dotfiles",
                                tint = if (showHidden) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = {
                                onRefreshShizuku()
                                refreshTick++
                            },
                            modifier = Modifier.testTag("fm_refresh")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Refresh directory")
                        }
                    }
                }

                state.storageFallbackWarning?.let { warning ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF451A03).copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.7f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = warning,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFFDE68A),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                }

                // Backend chips: Auto / Local / Shizuku / Root
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FileAccessBackend.entries.forEach { mode ->
                        val available = when (mode) {
                            FileAccessBackend.ROOT -> rootGranted
                            FileAccessBackend.SHIZUKU -> shizukuReady
                            else -> true
                        }
                        FilterChip(
                            selected = preferredBackend == mode,
                            onClick = {
                                if (mode == FileAccessBackend.SHIZUKU && !shizukuReady && state.shizukuState.binderAlive) {
                                    onRequestShizuku()
                                }
                                onUpdateTabs { FileManagerTabController.setBackend(it, activeTabId, mode) }
                            },
                            label = {
                                Text(
                                    text = if (!available) "${mode.label} (off)" else mode.label,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            modifier = Modifier.testTag("fm_backend_${mode.name.lowercase()}")
                        )
                    }
                }

                // Quick Jump Bookmarks
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    bookmarks.forEach { bm ->
                        Surface(
                            onClick = { navigateActiveTab(bm.path) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (currentPath == bm.path) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(
                                1.dp,
                                if (currentPath == bm.path) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Text(
                                text = bm.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (currentPath == bm.path) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                            )
                        }
                    }
                }

                // Browser Tab Bar ABOVE the Path Bar (Chrome / Windows 11 Explorer style)
                MaterialFileManagerTabBar(
                    tabs = tabsState.tabs,
                    activeTabId = activeTabId,
                    onSelectTab = { targetId ->
                        if (targetId != activeTabId) {
                            saveCurrentScroll()
                            pendingScrollRestoreTabId = targetId
                            onUpdateTabs { FileManagerTabController.selectTab(it, targetId) }
                        }
                    },
                    onDuplicateTab = { targetId ->
                        saveCurrentScroll()
                        val targetEntries = tabEntriesCache[targetId]
                        val targetErr = tabErrorsCache[targetId]
                        val targetKey = tabLoadedKeys[targetId]
                        val newId = tabsState.nextTabId
                        if (targetEntries != null) {
                            tabEntriesCache[newId] = targetEntries
                            tabErrorsCache[newId] = targetErr
                            if (targetKey != null) tabLoadedKeys[newId] = targetKey
                            lastLoadedRefreshTick = lastLoadedRefreshTick + (newId to refreshTick)
                        }
                        val sourceOffset = tabScrollStates[targetId]?.value
                            ?: tabsState.tabs.firstOrNull { it.id == targetId }?.scrollOffsetPx
                            ?: 0
                        tabScrollStates[newId] = ScrollState(sourceOffset)
                        pendingScrollRestoreTabId = newId
                        onUpdateTabs { FileManagerTabController.duplicateTab(it, targetId) }
                        statusMsg = "Duplicated tab"
                    },
                    onCloseTab = { targetId ->
                        if (tabsState.tabs.size <= 1) {
                            tabScrollStates[targetId] = ScrollState(0)
                            onUpdateTabs { FileManagerTabController.closeTab(it, targetId, homePath) }
                            statusMsg = "Reset tab to Maestro home"
                        } else {
                            tabEntriesCache.remove(targetId)
                            tabErrorsCache.remove(targetId)
                            tabLoadedKeys.remove(targetId)
                            tabScrollStates.remove(targetId)
                            val updated = FileManagerTabController.closeTab(tabsState, targetId, homePath)
                            pendingScrollRestoreTabId = updated.activeTabId
                            onUpdateTabs { FileManagerTabController.closeTab(it, targetId, homePath) }
                        }
                    },
                    onNewTab = {
                        saveCurrentScroll()
                        onUpdateTabs { FileManagerTabController.openNewTab(it) }
                    }
                )

                // Path Bar + Back/Forward/Up + Create buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = { onUpdateTabs { FileManagerTabController.goBack(it, activeTabId) } },
                        enabled = activeTab.canGoBack,
                        modifier = Modifier.testTag("fm_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back in tab history")
                    }
                    IconButton(
                        onClick = { onUpdateTabs { FileManagerTabController.goForward(it, activeTabId) } },
                        enabled = activeTab.canGoForward,
                        modifier = Modifier.testTag("fm_forward_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Forward in tab history")
                    }
                    IconButton(
                        onClick = { navigateActiveTab(FileManagerEngine.parentPath(currentPath)) },
                        enabled = currentPath != "/",
                        modifier = Modifier.testTag("fm_up_button")
                    ) {
                        Icon(Icons.Filled.ArrowUpward, contentDescription = "Parent directory")
                    }
                    Surface(
                        onClick = { onCopyText(currentPath, "Path") },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = currentPath,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            createInput = ""
                            showCreateFolderDialog = true
                        },
                        modifier = Modifier.testTag("fm_new_folder_button")
                    ) {
                        Icon(Icons.Filled.CreateNewFolder, contentDescription = "New folder", tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(
                        onClick = {
                            createInput = ""
                            showCreateFileDialog = true
                        },
                        modifier = Modifier.testTag("fm_new_file_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "New file", tint = MaterialTheme.colorScheme.primary)
                    }
                }

                // Search filter inside current directory
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { q ->
                        onUpdateTabs { FileManagerTabController.setSearchQuery(it, activeTabId, q) }
                    },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onUpdateTabs { FileManagerTabController.setSearchQuery(it, activeTabId, "") } }) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear filter", modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    placeholder = { Text("Filter ${entries.size} items…") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("fm_search_input")
                )

                // Encrypted Files filter + multi-select batch encrypt controls
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = encryptedFilterOnly,
                        onClick = { encryptedFilterOnly = !encryptedFilterOnly },
                        leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Encrypted Files", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("fm_filter_encrypted")
                    )
                    FilterChip(
                        selected = selectMode,
                        onClick = {
                            selectMode = !selectMode
                            if (!selectMode) selectedPaths = emptySet()
                        },
                        leadingIcon = { Icon(Icons.Filled.SelectAll, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = {
                            Text(
                                text = if (selectMode && selectedPaths.isNotEmpty()) "Selected (${selectedPaths.size})" else "Select Files",
                                style = MaterialTheme.typography.labelSmall
                            )
                        },
                        modifier = Modifier.testTag("fm_toggle_multiselect")
                    )
                    if (selectMode && selectedPaths.isNotEmpty()) {
                        val chosenFiles = entries.filter { it.fullPath in selectedPaths && !it.isDirectory && !FileEncryptionEngine.isEncryptedFile(it.name) }
                        if (chosenFiles.isNotEmpty()) {
                            Button(
                                onClick = { encryptTargets = chosenFiles },
                                modifier = Modifier.testTag("fm_batch_encrypt_button")
                            ) {
                                Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Encrypt (${chosenFiles.size})")
                            }
                        }
                    }
                }
            }
        }

        // Clipboard Paste Bar
        AnimatedVisibility(visible = clipboard != null) {
            clipboard?.let { clip ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (clip.isMove) Icons.Filled.ContentCut else Icons.Filled.ContentCopy,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "${if (clip.isMove) "Moving" else "Copying"}: ${clip.name}",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = {
                            scope.launch {
                                FileManagerEngine.pasteItem(clip, currentPath, activeBackend, suPath).fold(
                                    onSuccess = {
                                        statusMsg = it
                                        clipboard = null
                                        refreshTick++
                                    },
                                    onFailure = { statusMsg = it.message ?: "Paste failed" }
                                )
                            }
                        }) {
                            Icon(Icons.Filled.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Paste")
                        }
                        IconButton(onClick = { clipboard = null }) {
                            Icon(Icons.Filled.Close, contentDescription = "Cancel clipboard", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        // Status Feedback Banner
        statusMsg?.let { msg ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { statusMsg = null }) {
                        Icon(Icons.Filled.Close, contentDescription = "Dismiss message", modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        // Non-root hint when browsing restricted storage without Shizuku
        if (!rootGranted && !shizukuReady && state.shizukuState.binderAlive) {
            OutlinedButton(
                onClick = onRequestShizuku,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Grant Shizuku Permission to Browse Protected Folders")
            }
        }

        // Directory Listing Card
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            when {
                loading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
                errorMsg != null -> {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Cannot open directory",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.error
                        )
                        Text(
                            text = errorMsg.orEmpty(),
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                visibleEntries.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Folder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = if (searchQuery.isBlank()) "Folder is empty" else "No files match \"$searchQuery\"",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                else -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 520.dp)
                            .verticalScroll(listingScrollState)
                    ) {
                        visibleEntries.forEachIndexed { idx, item ->
                            if (idx > 0) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            }
                            FileEntryRow(
                                entry = item,
                                canChmod = activeBackend != FileAccessBackend.LOCAL,
                                selectMode = selectMode,
                                isSelected = item.fullPath in selectedPaths,
                                onToggleSelect = {
                                    if (!item.isDirectory) {
                                        selectedPaths = if (item.fullPath in selectedPaths) selectedPaths - item.fullPath else selectedPaths + item.fullPath
                                    }
                                },
                                onOpen = {
                                    if (selectMode && !item.isDirectory) {
                                        selectedPaths = if (item.fullPath in selectedPaths) selectedPaths - item.fullPath else selectedPaths + item.fullPath
                                        return@FileEntryRow
                                    }
                                    when {
                                        item.isDirectory -> navigateActiveTab(item.fullPath)
                                        FileEncryptionEngine.isEncryptedFile(item.name) -> decryptTarget = item
                                        item.isSymlink -> {
                                            scope.launch {
                                                if (FileManagerEngine.isDirectoryPath(item.fullPath, activeBackend, suPath)) {
                                                    navigateActiveTab(item.fullPath)
                                                } else if (FileManagerEngine.isTextPreviewable(item.name, item.sizeBytes)) {
                                                    openTextEditor(item)
                                                } else {
                                                    infoTarget = item
                                                    infoSha256 = null
                                                }
                                            }
                                        }
                                        FileManagerEngine.isTextPreviewable(item.name, item.sizeBytes) -> openTextEditor(item)
                                        else -> {
                                            infoTarget = item
                                            infoSha256 = null
                                        }
                                    }
                                },
                                onEncrypt = { encryptTargets = listOf(item) },
                                onDecrypt = { decryptTarget = item },
                                onEdit = { openTextEditor(item) },
                                onRename = {
                                    renameInput = item.name
                                    renameTarget = item
                                },
                                onCopy = {
                                    clipboard = FileClipboard(item.fullPath, item.name, item.isDirectory, isMove = false)
                                },
                                onCut = {
                                    clipboard = FileClipboard(item.fullPath, item.name, item.isDirectory, isMove = true)
                                },
                                onChmod = {
                                    chmodInput = if (item.isDirectory) "0755" else "0644"
                                    chmodTarget = item
                                },
                                onInfo = {
                                    infoTarget = item
                                    infoSha256 = null
                                },
                                onCopyPath = { onCopyText(item.fullPath, "Path") },
                                onDelete = { deleteTarget = item }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FileEntryRow(
    entry: FileEntry,
    canChmod: Boolean,
    selectMode: Boolean,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onOpen: () -> Unit,
    onEncrypt: () -> Unit,
    onDecrypt: () -> Unit,
    onEdit: () -> Unit,
    onRename: () -> Unit,
    onCopy: () -> Unit,
    onCut: () -> Unit,
    onChmod: () -> Unit,
    onInfo: () -> Unit,
    onCopyPath: () -> Unit,
    onDelete: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    val isEncrypted = FileEncryptionEngine.isEncryptedFile(entry.name)
    val icon = when {
        entry.isDirectory -> Icons.Filled.Folder
        isEncrypted -> Icons.Filled.Lock
        entry.isSymlink -> Icons.Filled.Link
        FileManagerEngine.isTextPreviewable(entry.name, entry.sizeBytes) -> Icons.Filled.Description
        else -> Icons.AutoMirrored.Filled.InsertDriveFile
    }
    val iconTint = when {
        entry.isDirectory -> MaterialTheme.colorScheme.primary
        isEncrypted -> Color(0xFFF59E0B)
        entry.isSymlink -> Color(0xFF38BDF8)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        onClick = onOpen,
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f) else Color.Transparent,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (selectMode && !entry.isDirectory) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onToggleSelect() }
                )
            }
            Icon(
                imageVector = icon,
                contentDescription = if (entry.isDirectory) "Folder" else if (isEncrypted) "Encrypted file" else "File",
                tint = iconTint,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (entry.isSymlink && entry.symlinkTarget != null) {
                        "${entry.name} -> ${entry.symlinkTarget}"
                    } else {
                        entry.name
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = if (entry.isDirectory) FontWeight.SemiBold else FontWeight.Normal
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        if (!entry.isDirectory) append(FileManagerEngine.formatBytes(entry.sizeBytes))
                        else append("Folder")
                        if (entry.permissions.isNotBlank()) {
                            append(" · ")
                            append(entry.permissions)
                        }
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = "File actions for ${entry.name}",
                        modifier = Modifier.size(20.dp)
                    )
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false }
                ) {
                    if (!entry.isDirectory && isEncrypted) {
                        DropdownMenuItem(
                            text = { Text("Decrypt") },
                            leadingIcon = { Icon(Icons.Filled.LockOpen, contentDescription = null) },
                            onClick = { menuOpen = false; onDecrypt() }
                        )
                    } else if (!entry.isDirectory) {
                        DropdownMenuItem(
                            text = { Text("Encrypt") },
                            leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                            onClick = { menuOpen = false; onEncrypt() }
                        )
                    }
                    if (!entry.isDirectory && !isEncrypted && FileManagerEngine.isTextPreviewable(entry.name, entry.sizeBytes)) {
                        DropdownMenuItem(
                            text = { Text("View / Edit") },
                            leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                            onClick = { menuOpen = false; onEdit() }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Copy") },
                        leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                        onClick = { menuOpen = false; onCopy() }
                    )
                    DropdownMenuItem(
                        text = { Text("Cut / Move") },
                        leadingIcon = { Icon(Icons.Filled.ContentCut, contentDescription = null) },
                        onClick = { menuOpen = false; onCut() }
                    )
                    DropdownMenuItem(
                        text = { Text("Rename") },
                        leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                        onClick = { menuOpen = false; onRename() }
                    )
                    if (canChmod) {
                        DropdownMenuItem(
                            text = { Text("Permissions (chmod)") },
                            leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                            onClick = { menuOpen = false; onChmod() }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Copy Path") },
                        leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                        onClick = { menuOpen = false; onCopyPath() }
                    )
                    DropdownMenuItem(
                        text = { Text("Info & SHA-256") },
                        leadingIcon = { Icon(Icons.Filled.Info, contentDescription = null) },
                        onClick = { menuOpen = false; onInfo() }
                    )
                    DropdownMenuItem(
                        text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = { Icon(Icons.Filled.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                        onClick = { menuOpen = false; onDelete() }
                    )
                }
            }
        }
    }
}
