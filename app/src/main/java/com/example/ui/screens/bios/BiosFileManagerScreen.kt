package com.example.ui.screens.bios

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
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
import com.example.ui.components.BiosDoubleDivider
import com.example.ui.components.BiosFrameBox
import com.example.ui.screens.material.FileDecryptDialog
import com.example.ui.screens.material.FileEncryptDialog
import com.example.ui.theme.AwardBiosColors
import com.example.ui.theme.BiosTextStyles
import com.example.ui.viewmodel.MaestroUiState
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BiosFileManagerScreen(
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
    val haptics = LocalHapticFeedback.current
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
    var selectedEntry by remember { mutableStateOf<FileEntry?>(null) }
    var newNameInput by rememberSaveable { mutableStateOf("") }
    var chmodInput by rememberSaveable { mutableStateOf("0644") }
    var editingEntry by remember { mutableStateOf<FileEntry?>(null) }
    var editingText by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }
    var encryptedFilterOnly by remember { mutableStateOf(false) }
    var encryptTarget by remember { mutableStateOf<FileEntry?>(null) }
    var decryptTarget by remember { mutableStateOf<FileEntry?>(null) }

    val saveCurrentScroll: () -> Unit = {
        val currentOffset = listingScrollState.value
        onUpdateTabs { FileManagerTabController.setScrollOffset(it, activeTabId, currentOffset) }
    }

    val navigateActiveTab: (String) -> Unit = { targetPath ->
        onUpdateTabs { FileManagerTabController.navigateTo(it, activeTabId, targetPath) }
        scope.launch { tabScrollStates[activeTabId]?.scrollTo(0) }
    }

    LaunchedEffect(activeTabId, listingScrollState) {
        snapshotFlow { listingScrollState.value }
            .distinctUntilChanged()
            .collect { offset ->
                onUpdateTabs { FileManagerTabController.setScrollOffset(it, activeTabId, offset) }
            }
    }

    val loadKey = "$currentPath|${activeBackend.name}"
    LaunchedEffect(activeTabId, currentPath, activeBackend, refreshTick) {
        selectedEntry = null
        editingEntry = null
        confirmDelete = false
        val alreadyLoaded = tabLoadedKeys[activeTabId] == loadKey &&
            lastLoadedRefreshTick[activeTabId] == refreshTick &&
            tabEntriesCache.containsKey(activeTabId)
        if (alreadyLoaded) {
            loading = false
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
    }

    val visibleEntries = remember(entries, showHidden, encryptedFilterOnly) {
        entries.filter {
            (showHidden || !it.isHidden) &&
                (!encryptedFilterOnly || FileEncryptionEngine.isEncryptedFile(it.name))
        }
    }

    encryptTarget?.let { target ->
        FileEncryptDialog(
            targets = listOf(target),
            activeBackend = activeBackend,
            suPath = suPath,
            encryptionWarningSeen = state.encryptionWarningSeen,
            onMarkWarningSeen = onMarkEncryptionWarningSeen,
            onFinished = { msg, shouldRefresh ->
                encryptTarget = null
                statusMsg = msg
                if (shouldRefresh) refreshTick++
            },
            onDismiss = { encryptTarget = null }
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        BiosFrameBox(
            title = "MAESTRO FILE COMMANDER [${activeBackend.shortTag}]",
            modifier = Modifier
                .fillMaxWidth()
                .testTag("bios_file_manager_screen")
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Award BIOS Browser Tab Bar ABOVE the Path Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .testTag("bios_fm_tab_bar"),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    tabsState.tabs.forEach { tab ->
                        val isTabActive = tab.id == activeTabId
                        Row(
                            modifier = Modifier
                                .widthIn(min = 104.dp, max = 180.dp)
                                .heightIn(min = 48.dp)
                                .border(
                                    width = if (isTabActive) 2.dp else 1.dp,
                                    color = if (isTabActive) AwardBiosColors.VgaYellow else AwardBiosColors.VgaLightGray
                                )
                                .background(
                                    if (isTabActive) AwardBiosColors.VgaRedBar else AwardBiosColors.VgaDarkBlue
                                )
                                .combinedClickable(
                                    onClick = {
                                        if (tab.id != activeTabId) {
                                            saveCurrentScroll()
                                            onUpdateTabs { FileManagerTabController.selectTab(it, tab.id) }
                                        }
                                    },
                                    onLongClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        saveCurrentScroll()
                                        val newId = tabsState.nextTabId
                                        val targetEntries = tabEntriesCache[tab.id]
                                        val targetErr = tabErrorsCache[tab.id]
                                        val targetKey = tabLoadedKeys[tab.id]
                                        if (targetEntries != null) {
                                            tabEntriesCache[newId] = targetEntries
                                            tabErrorsCache[newId] = targetErr
                                            if (targetKey != null) tabLoadedKeys[newId] = targetKey
                                            lastLoadedRefreshTick = lastLoadedRefreshTick + (newId to refreshTick)
                                        }
                                        val srcOffset = tabScrollStates[tab.id]?.value ?: tab.scrollOffsetPx
                                        tabScrollStates[newId] = ScrollState(srcOffset)
                                        onUpdateTabs { FileManagerTabController.duplicateTab(it, tab.id) }
                                        statusMsg = "Duplicated tab ${tab.title}"
                                    }
                                )
                                .padding(start = 8.dp)
                                .testTag("bios_fm_tab_${tab.id}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = tab.title,
                                style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                                color = if (isTabActive) AwardBiosColors.VgaYellow else AwardBiosColors.VgaWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Box(
                                modifier = Modifier
                                    .widthIn(min = 48.dp)
                                    .heightIn(min = 48.dp)
                                    .clickable {
                                        if (tabsState.tabs.size <= 1) {
                                            tabScrollStates[tab.id] = ScrollState(0)
                                            onUpdateTabs { FileManagerTabController.closeTab(it, tab.id, homePath) }
                                            statusMsg = "Reset tab to Maestro home."
                                        } else {
                                            tabEntriesCache.remove(tab.id)
                                            tabErrorsCache.remove(tab.id)
                                            tabLoadedKeys.remove(tab.id)
                                            tabScrollStates.remove(tab.id)
                                            onUpdateTabs { FileManagerTabController.closeTab(it, tab.id, homePath) }
                                        }
                                    }
                                    .testTag("bios_fm_tab_close_${tab.id}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "[X]",
                                    style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                                    color = if (isTabActive) AwardBiosColors.VgaYellow else AwardBiosColors.VgaLightGray
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .widthIn(min = 48.dp)
                            .heightIn(min = 48.dp)
                            .border(1.dp, AwardBiosColors.VgaCyan)
                            .background(AwardBiosColors.VgaDarkBlue)
                            .clickable {
                                saveCurrentScroll()
                                onUpdateTabs { FileManagerTabController.openNewTab(it) }
                            }
                            .testTag("bios_fm_tab_add"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "[+]",
                            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                            color = AwardBiosColors.VgaCyan
                        )
                    }
                }

                // Back / Forward / Up + Path Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .widthIn(min = 48.dp)
                            .heightIn(min = 48.dp)
                            .border(1.dp, if (activeTab.canGoBack) AwardBiosColors.VgaYellow else AwardBiosColors.VgaLightGray.copy(alpha = 0.4f))
                            .clickable(enabled = activeTab.canGoBack) {
                                onUpdateTabs { FileManagerTabController.goBack(it, activeTabId) }
                            }
                            .testTag("bios_fm_back"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "[<]",
                            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                            color = if (activeTab.canGoBack) AwardBiosColors.VgaYellow else AwardBiosColors.VgaLightGray.copy(alpha = 0.4f)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .widthIn(min = 48.dp)
                            .heightIn(min = 48.dp)
                            .border(1.dp, if (activeTab.canGoForward) AwardBiosColors.VgaYellow else AwardBiosColors.VgaLightGray.copy(alpha = 0.4f))
                            .clickable(enabled = activeTab.canGoForward) {
                                onUpdateTabs { FileManagerTabController.goForward(it, activeTabId) }
                            }
                            .testTag("bios_fm_forward"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "[>]",
                            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                            color = if (activeTab.canGoForward) AwardBiosColors.VgaYellow else AwardBiosColors.VgaLightGray.copy(alpha = 0.4f)
                        )
                    }
                    Text(
                        text = "PATH: $currentPath",
                        style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                        color = AwardBiosColors.VgaYellow,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onCopyText(currentPath, "Path") }
                    )
                }

                state.storageFallbackWarning?.let { warning ->
                    Text(
                        text = "WARN: $warning",
                        style = BiosTextStyles.BodyCompact,
                        color = AwardBiosColors.VgaBrightRed
                    )
                }

                Text(
                    text = "MODE: ${activeBackend.label} | SU=${if (rootGranted) "ON" else "OFF"} | SHZ=${state.shizukuState.badgeLabel}",
                    style = BiosTextStyles.BodyCompact,
                    color = if (activeBackend != FileAccessBackend.LOCAL) AwardBiosColors.VgaGreen else AwardBiosColors.VgaCyan
                )

                // Backend switcher row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FileAccessBackend.entries.forEach { mode ->
                        val selected = preferredBackend == mode
                        Row(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .border(1.dp, if (selected) AwardBiosColors.VgaYellow else AwardBiosColors.VgaLightGray)
                                .background(if (selected) AwardBiosColors.VgaRedBar else AwardBiosColors.VgaDarkBlue)
                                .clickable {
                                    if (mode == FileAccessBackend.SHIZUKU && !shizukuReady && state.shizukuState.binderAlive) {
                                        onRequestShizuku()
                                    }
                                    onUpdateTabs { FileManagerTabController.setBackend(it, activeTabId, mode) }
                                }
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "[${mode.shortTag}]",
                                style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                                color = if (selected) AwardBiosColors.VgaYellow else AwardBiosColors.VgaWhite
                            )
                        }
                    }
                }

                // Bookmark strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    bookmarks.forEach { bm ->
                        Row(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .border(1.dp, AwardBiosColors.VgaCyan)
                                .background(AwardBiosColors.VgaDarkBlue)
                                .clickable { navigateActiveTab(bm.path) }
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = bm.label.uppercase(),
                                style = BiosTextStyles.BodyCompact,
                                color = AwardBiosColors.VgaCyan
                            )
                        }
                    }
                }

                // Toolbar actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BiosActionBar(
                        label = if (showHidden) "[DOT:ON]" else "[DOT:OFF]",
                        highlight = showHidden,
                        onClick = { onUpdateTabs { FileManagerTabController.setShowHidden(it, activeTabId, !showHidden) } },
                        modifier = Modifier.weight(1f)
                    )
                    BiosActionBar(
                        label = if (encryptedFilterOnly) "[ENC:ON]" else "[ENC:ALL]",
                        highlight = encryptedFilterOnly,
                        onClick = { encryptedFilterOnly = !encryptedFilterOnly },
                        modifier = Modifier.weight(1f)
                    )
                    BiosActionBar(
                        label = "[REFRESH]",
                        highlight = false,
                        onClick = {
                            onRefreshShizuku()
                            refreshTick++
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                // Create folder / file input
                OutlinedTextField(
                    value = newNameInput,
                    onValueChange = { newNameInput = it },
                    label = { Text("NEW / RENAME NAME", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaCyan) },
                    singleLine = true,
                    textStyle = BiosTextStyles.BodyCompact.copy(color = AwardBiosColors.VgaWhite),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AwardBiosColors.VgaYellow,
                        unfocusedBorderColor = AwardBiosColors.VgaLightGray,
                        focusedTextColor = AwardBiosColors.VgaWhite,
                        unfocusedTextColor = AwardBiosColors.VgaWhite
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BiosActionBar(
                        label = "[MKDIR]",
                        highlight = false,
                        onClick = {
                            scope.launch {
                                FileManagerEngine.createFolder(currentPath, newNameInput, activeBackend, suPath).fold(
                                    onSuccess = { statusMsg = it; newNameInput = ""; refreshTick++ },
                                    onFailure = { statusMsg = "ERR: ${it.message}" }
                                )
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    BiosActionBar(
                        label = "[TOUCH]",
                        highlight = false,
                        onClick = {
                            scope.launch {
                                FileManagerEngine.createFile(currentPath, newNameInput, activeBackend, suPath).fold(
                                    onSuccess = { statusMsg = it; newNameInput = ""; refreshTick++ },
                                    onFailure = { statusMsg = "ERR: ${it.message}" }
                                )
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    clipboard?.let { clip ->
                        BiosActionBar(
                            label = if (clip.isMove) "[MOVE HERE]" else "[PASTE]",
                            highlight = true,
                            onClick = {
                                scope.launch {
                                    FileManagerEngine.pasteItem(clip, currentPath, activeBackend, suPath).fold(
                                        onSuccess = { statusMsg = it; clipboard = null; refreshTick++ },
                                        onFailure = { statusMsg = "ERR: ${it.message}" }
                                    )
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                statusMsg?.let { msg ->
                    Text(
                        text = ">> $msg",
                        style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                        color = AwardBiosColors.VgaYellow
                    )
                }

                // Inline Text Viewer/Editor
                editingEntry?.let { entry ->
                    BiosDoubleDivider()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, AwardBiosColors.VgaGreen)
                            .background(AwardBiosColors.VgaDarkBlue)
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "EDIT: ${entry.name}",
                            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                            color = AwardBiosColors.VgaGreen
                        )
                        OutlinedTextField(
                            value = editingText,
                            onValueChange = { editingText = it },
                            textStyle = BiosTextStyles.BodyCompact.copy(color = AwardBiosColors.VgaWhite),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = AwardBiosColors.VgaGreen,
                                unfocusedBorderColor = AwardBiosColors.VgaCyan,
                                focusedTextColor = AwardBiosColors.VgaWhite,
                                unfocusedTextColor = AwardBiosColors.VgaWhite
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 140.dp, max = 260.dp)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            BiosActionBar(
                                label = "[SAVE]",
                                highlight = true,
                                onClick = {
                                    scope.launch {
                                        FileManagerEngine.writeTextFile(entry.fullPath, editingText, activeBackend, suPath).fold(
                                            onSuccess = { statusMsg = it; editingEntry = null; refreshTick++ },
                                            onFailure = { statusMsg = "ERR: ${it.message}" }
                                        )
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                            BiosActionBar(
                                label = "[CLOSE]",
                                highlight = false,
                                onClick = { editingEntry = null },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Selected item action panel
                selectedEntry?.let { sel ->
                    BiosDoubleDivider()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, AwardBiosColors.VgaYellow)
                            .background(AwardBiosColors.VgaDarkBlue)
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "SEL: ${sel.name} (${if (sel.isDirectory) "DIR" else FileManagerEngine.formatBytes(sel.sizeBytes)})",
                            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                            color = AwardBiosColors.VgaYellow,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            if (sel.isDirectory || sel.isSymlink) {
                                BiosActionBar(
                                    label = if (sel.isDirectory) "[OPEN DIR]" else "[OPEN]",
                                    highlight = true,
                                    onClick = {
                                        if (sel.isDirectory) {
                                            navigateActiveTab(sel.fullPath)
                                        } else {
                                            scope.launch {
                                                if (FileManagerEngine.isDirectoryPath(sel.fullPath, activeBackend, suPath)) {
                                                    navigateActiveTab(sel.fullPath)
                                                } else if (FileManagerEngine.isTextPreviewable(sel.symlinkTarget ?: sel.name, sel.sizeBytes)) {
                                                    FileManagerEngine.readTextFile(sel.fullPath, activeBackend, suPath).fold(
                                                        onSuccess = { editingText = it; editingEntry = sel },
                                                        onFailure = { statusMsg = "ERR: ${it.message}" }
                                                    )
                                                } else {
                                                    statusMsg = "Symlink points to file: ${sel.symlinkTarget ?: sel.name}"
                                                }
                                            }
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            } else if (FileManagerEngine.isTextPreviewable(sel.name, sel.sizeBytes)) {
                                BiosActionBar(
                                    label = "[VIEW/EDIT]",
                                    highlight = true,
                                    onClick = {
                                        scope.launch {
                                            FileManagerEngine.readTextFile(sel.fullPath, activeBackend, suPath).fold(
                                                onSuccess = { editingText = it; editingEntry = sel },
                                                onFailure = { statusMsg = "ERR: ${it.message}" }
                                            )
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            } else {
                                BiosActionBar(
                                    label = "[SHA-256]",
                                    highlight = false,
                                    onClick = {
                                        scope.launch {
                                            FileManagerEngine.computeSha256(sel.fullPath, activeBackend, suPath).fold(
                                                onSuccess = { statusMsg = "SHA256: $it"; onCopyText(it, "SHA-256") },
                                                onFailure = { statusMsg = "ERR: ${it.message}" }
                                            )
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            BiosActionBar(
                                label = "[COPY]",
                                highlight = false,
                                onClick = {
                                    clipboard = FileClipboard(sel.fullPath, sel.name, sel.isDirectory, isMove = false)
                                    statusMsg = "Copied ${sel.name} to clipboard."
                                },
                                modifier = Modifier.weight(1f)
                            )
                            BiosActionBar(
                                label = "[CUT]",
                                highlight = false,
                                onClick = {
                                    clipboard = FileClipboard(sel.fullPath, sel.name, sel.isDirectory, isMove = true)
                                    statusMsg = "Cut ${sel.name} — navigate & tap MOVE HERE."
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            BiosActionBar(
                                label = "[RENAME]",
                                highlight = false,
                                onClick = {
                                    scope.launch {
                                        FileManagerEngine.renameItem(sel.fullPath, newNameInput, activeBackend, suPath).fold(
                                            onSuccess = { statusMsg = it; newNameInput = ""; refreshTick++ },
                                            onFailure = { statusMsg = "ERR: ${it.message}" }
                                        )
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                            if (activeBackend != FileAccessBackend.LOCAL) {
                                BiosActionBar(
                                    label = "[CHMOD $chmodInput]",
                                    highlight = false,
                                    onClick = {
                                        scope.launch {
                                            FileManagerEngine.chmodItem(sel.fullPath, chmodInput, activeBackend, suPath).fold(
                                                onSuccess = { statusMsg = it; refreshTick++ },
                                                onFailure = { statusMsg = "ERR: ${it.message}" }
                                            )
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            BiosActionBar(
                                label = if (confirmDelete) "[CONFIRM DEL]" else "[DELETE]",
                                highlight = confirmDelete,
                                onClick = {
                                    if (!confirmDelete) {
                                        confirmDelete = true
                                    } else {
                                        confirmDelete = false
                                        scope.launch {
                                            FileManagerEngine.deleteItem(sel.fullPath, sel.isDirectory, activeBackend, suPath).fold(
                                                onSuccess = { statusMsg = it; selectedEntry = null; refreshTick++ },
                                                onFailure = { statusMsg = "ERR: ${it.message}" }
                                            )
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (!sel.isDirectory) {
                            val isEnc = FileEncryptionEngine.isEncryptedFile(sel.name)
                            BiosActionBar(
                                label = if (isEnc) "[DECRYPT .MAESTRO-ENC]" else "[ENCRYPT -> .MAESTRO-ENC]",
                                highlight = true,
                                onClick = {
                                    if (isEnc) decryptTarget = sel else encryptTarget = sel
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                BiosDoubleDivider()

                // Parent row [..]
                if (currentPath != "/") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .border(1.dp, AwardBiosColors.VgaCyan)
                            .background(AwardBiosColors.VgaDarkBlue)
                            .clickable { navigateActiveTab(FileManagerEngine.parentPath(currentPath)) }
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "[..]  <PARENT DIRECTORY>",
                            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                            color = AwardBiosColors.VgaCyan
                        )
                        Text(text = "<UP>", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaYellow)
                    }
                }

                when {
                    loading -> {
                        Text(
                            text = "READING DIRECTORY...",
                            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                            color = AwardBiosColors.VgaYellow
                        )
                    }
                    errorMsg != null -> {
                        Text(
                            text = "ERR: $errorMsg",
                            style = BiosTextStyles.BodyCompact,
                            color = AwardBiosColors.VgaBrightRed
                        )
                    }
                    visibleEntries.isEmpty() -> {
                        Text(
                            text = "<EMPTY DIRECTORY>",
                            style = BiosTextStyles.BodyCompact,
                            color = AwardBiosColors.VgaLightGray
                        )
                    }
                    else -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 420.dp)
                                .verticalScroll(listingScrollState),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            visibleEntries.forEach { entry ->
                                val isSelected = selectedEntry?.fullPath == entry.fullPath
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .background(if (isSelected) AwardBiosColors.VgaRedBar else AwardBiosColors.VgaDarkBlue)
                                        .border(1.dp, if (isSelected) AwardBiosColors.VgaYellow else AwardBiosColors.VgaLightGray.copy(alpha = 0.35f))
                                        .clickable {
                                            if (isSelected && entry.isDirectory) {
                                                navigateActiveTab(entry.fullPath)
                                            } else if (isSelected && entry.isSymlink) {
                                                scope.launch {
                                                    if (FileManagerEngine.isDirectoryPath(entry.fullPath, activeBackend, suPath)) {
                                                        navigateActiveTab(entry.fullPath)
                                                    } else {
                                                        statusMsg = "Symlink points to file: ${entry.symlinkTarget ?: entry.name}"
                                                    }
                                                }
                                            } else {
                                                selectedEntry = entry
                                                newNameInput = entry.name
                                                chmodInput = if (entry.isDirectory) "0755" else "0644"
                                                confirmDelete = false
                                            }
                                        }
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (entry.isDirectory) "[${entry.name}]" else entry.name,
                                        style = BiosTextStyles.BodyCompact.copy(
                                            fontWeight = if (entry.isDirectory) FontWeight.Bold else FontWeight.Normal
                                        ),
                                        color = when {
                                            isSelected -> AwardBiosColors.VgaYellow
                                            entry.isDirectory -> AwardBiosColors.VgaGreen
                                            entry.isSymlink -> AwardBiosColors.VgaCyan
                                            else -> AwardBiosColors.VgaWhite
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = if (entry.isDirectory) "<DIR>" else FileManagerEngine.formatBytes(entry.sizeBytes),
                                        style = BiosTextStyles.BodyCompact,
                                        color = AwardBiosColors.VgaLightGray
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}
