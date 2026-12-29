package com.example.ui.screens.bios

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.RootStatusLevel
import com.example.data.repository.FileAccessBackend
import com.example.data.repository.FileClipboard
import com.example.data.repository.FileEntry
import com.example.data.repository.FileManagerEngine
import com.example.ui.components.BiosDoubleDivider
import com.example.ui.components.BiosFrameBox
import com.example.ui.theme.AwardBiosColors
import com.example.ui.theme.BiosTextStyles
import com.example.ui.viewmodel.MaestroUiState
import kotlinx.coroutines.launch

@Composable
fun BiosFileManagerScreen(
    state: MaestroUiState,
    onRefreshShizuku: () -> Unit,
    onRequestShizuku: () -> Unit,
    onCopyText: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val bookmarks = remember(context) { FileManagerEngine.defaultBookmarks(context) }
    val rootGranted = state.rootAccess.status == RootStatusLevel.GRANTED
    val shizukuReady = state.shizukuState.isReady
    val suPath = state.rootAccess.suPathFound

    var preferredBackend by rememberSaveable { mutableStateOf(FileAccessBackend.AUTO) }
    val activeBackend = FileManagerEngine.resolveBackend(preferredBackend, rootGranted, shizukuReady)

    var currentPath by rememberSaveable {
        mutableStateOf(bookmarks.firstOrNull()?.path ?: "/storage/emulated/0")
    }
    var entries by remember { mutableStateOf<List<FileEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var showHidden by rememberSaveable { mutableStateOf(false) }
    var clipboard by remember { mutableStateOf<FileClipboard?>(null) }
    var refreshTick by remember { mutableStateOf(0) }
    var selectedEntry by remember { mutableStateOf<FileEntry?>(null) }
    var newNameInput by rememberSaveable { mutableStateOf("") }
    var chmodInput by rememberSaveable { mutableStateOf("0644") }
    var editingEntry by remember { mutableStateOf<FileEntry?>(null) }
    var editingText by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(currentPath, activeBackend, refreshTick) {
        loading = true
        errorMsg = null
        val res = FileManagerEngine.listDirectory(currentPath, activeBackend, suPath)
        currentPath = res.path
        entries = res.entries
        errorMsg = res.error
        selectedEntry = null
        editingEntry = null
        confirmDelete = false
        loading = false
    }

    val visibleEntries = remember(entries, showHidden) {
        entries.filter { showHidden || !it.isHidden }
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
                Text(
                    text = "PATH: $currentPath",
                    style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                    color = AwardBiosColors.VgaYellow,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable { onCopyText(currentPath, "Path") }
                )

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
                                    preferredBackend = mode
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
                                .clickable { currentPath = bm.path }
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
                        onClick = { showHidden = !showHidden },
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
                                            currentPath = sel.fullPath
                                        } else {
                                            scope.launch {
                                                if (FileManagerEngine.isDirectoryPath(sel.fullPath, activeBackend, suPath)) {
                                                    currentPath = sel.fullPath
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
                            .clickable { currentPath = FileManagerEngine.parentPath(currentPath) }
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
                                            currentPath = entry.fullPath
                                        } else if (isSelected && entry.isSymlink) {
                                            scope.launch {
                                                if (FileManagerEngine.isDirectoryPath(entry.fullPath, activeBackend, suPath)) {
                                                    currentPath = entry.fullPath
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
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}
