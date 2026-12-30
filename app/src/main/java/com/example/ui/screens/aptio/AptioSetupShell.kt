package com.example.ui.screens.aptio

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.MaterialTab
import com.example.data.model.RootEngine
import com.example.data.model.ShellExecutionBackend
import com.example.data.model.UiDesignMode
import com.example.data.model.UserRole
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.MaestroUiState
import com.example.ui.viewmodel.MaestroViewModel

@Composable
fun AptioSetupShell(
    state: MaestroUiState,
    viewModel: MaestroViewModel,
    onPickImageFile: () -> Unit,
    onPickModuleZip: () -> Unit,
    onPickBackupZip: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var activeTab by rememberSaveable { mutableStateOf(AptioTab.MAIN) }
    var selectedRowIndex by rememberSaveable(activeTab) { mutableIntStateOf(0) }
    var activeSubmenu by rememberSaveable { mutableStateOf<AptioSubmenu?>(null) }
    var activeDialog by rememberSaveable { mutableStateOf<AptioDialogType?>(null) }
    var dialogFocusYes by rememberSaveable { mutableStateOf(true) }
    var statusNotice by remember { mutableStateOf<String?>(null) }

    val headerPairs = remember(state, activeTab) { AptioMenuBuilder.headerPairs(state, activeTab) }
    val menuItems = remember(state, activeTab) { AptioMenuBuilder.itemsForTab(state, activeTab) }
    val safeSelectedIndex = selectedRowIndex.coerceIn(0, (menuItems.size - 1).coerceAtLeast(0))
    val activeItem = menuItems.getOrNull(safeSelectedIndex)

    val liveHelpText = remember(activeSubmenu, activeItem, statusNotice) {
        when {
            statusNotice != null -> statusNotice.orEmpty()
            activeSubmenu == AptioSubmenu.GENERAL_HELP ->
                "Navigate screens using Left/Right arrows or tap top tabs. Move between items with Up/Down. Press Enter to execute or toggle options. Press F10 to Save & Exit, or ESC to close popups."
            activeSubmenu != null ->
                "Viewing ${activeSubmenu?.title}. Press ESC or tap [Back] to return to the ${activeTab.label} menu."
            else -> activeItem?.helpText ?: "Select an item to view details."
        }
    }

    fun switchTab(delta: Int) {
        if (activeDialog != null) {
            dialogFocusYes = !dialogFocusYes
            return
        }
        activeSubmenu = null
        statusNotice = null
        val tabs = AptioTab.entries
        val next = (activeTab.ordinal + delta + tabs.size) % tabs.size
        activeTab = tabs[next]
        selectedRowIndex = 0
    }

    fun moveSelection(delta: Int) {
        if (activeDialog != null || activeSubmenu != null || menuItems.isEmpty()) return
        statusNotice = null
        selectedRowIndex = (safeSelectedIndex + delta + menuItems.size) % menuItems.size
    }

    fun executeAction(item: AptioMenuItem) {
        statusNotice = null
        when (item.action) {
            AptioRowAction.OPEN_DEVICE_SPECS -> activeSubmenu = AptioSubmenu.DEVICE_SPECS
            AptioRowAction.REFRESH_DEVICE -> {
                viewModel.refreshDeviceInfo()
                statusNotice = "Hardware info refreshed from live system APIs."
            }
            AptioRowAction.CYCLE_USER_ROLE -> {
                val next = AptioMenuBuilder.nextRole(state.userRole)
                viewModel.setUserRole(next)
                statusNotice = "User Persona set to [${next.title}]."
            }
            AptioRowAction.CYCLE_ENGINE -> {
                val next = AptioMenuBuilder.nextEngine(state.selectedEngine)
                viewModel.selectRootEngine(next)
                statusNotice = "Target Root Engine set to [${next.displayName}]."
            }
            AptioRowAction.CYCLE_DESIGN_MODE -> {
                viewModel.setDesignMode(AptioMenuBuilder.nextDesignMode(state.designMode))
            }
            AptioRowAction.SWITCH_MATERIAL3 -> viewModel.setDesignMode(UiDesignMode.MATERIAL3)
            AptioRowAction.SWITCH_AWARD_BIOS -> viewModel.setDesignMode(UiDesignMode.AWARD_BIOS)
            AptioRowAction.REFRESH_ROOT -> {
                viewModel.checkRootAccess()
                statusNotice = "Probing maestro-su and external su binaries..."
            }
            AptioRowAction.CYCLE_SHELL_BACKEND -> {
                val next = AptioMenuBuilder.nextShellBackend(state.shellBackend)
                viewModel.setShellBackend(next)
                statusNotice = "Shell Backend set to [${next.label}]."
            }
            AptioRowAction.TOGGLE_SHELL_AS_ROOT -> {
                val next = !state.shellRunAsRoot
                viewModel.setShellRunAsRoot(next)
                statusNotice = "Prefer Root Shell set to [${if (next) "Enabled" else "Disabled"}]."
            }
            AptioRowAction.TOGGLE_LEGACY_SU -> {
                viewModel.toggleLegacySu()
                statusNotice = "Toggled legacy CWM SU path detection."
            }
            AptioRowAction.REFRESH_SHIZUKU -> {
                viewModel.refreshShizukuStatus()
                if (state.shizukuState.installed && !state.shizukuState.isReady) {
                    viewModel.requestShizukuPermission()
                }
                statusNotice = if (state.shizukuState.isReady) "Shizuku ready (uid=${state.shizukuState.serverUid})." else "Checked Shizuku binder status."
            }
            AptioRowAction.RUN_ID_CHECK -> {
                viewModel.runShellCommand("id")
                activeSubmenu = AptioSubmenu.SHELL_OUTPUT
                statusNotice = "Executed 'id' on ${state.shellBackend.label} backend."
            }
            AptioRowAction.OPEN_SHELL_OUTPUT -> activeSubmenu = AptioSubmenu.SHELL_OUTPUT
            AptioRowAction.OPEN_MODULE_STORE -> {
                viewModel.selectMaterialTab(MaterialTab.MODULES)
                viewModel.setDesignMode(UiDesignMode.MATERIAL3)
            }
            AptioRowAction.OPEN_FILE_MANAGER -> {
                viewModel.openFileManagerInMaterial()
                viewModel.setDesignMode(UiDesignMode.MATERIAL3)
            }
            AptioRowAction.OPEN_GAME_BOOSTER -> {
                viewModel.refreshGameBoosterTemp()
                activeSubmenu = AptioSubmenu.GAME_BOOSTER
            }
            AptioRowAction.OPEN_BACKUP_RESTORE -> {
                activeSubmenu = AptioSubmenu.BACKUP_RESTORE
            }
            AptioRowAction.OPEN_BOOT_IMAGE_PICKER -> onPickImageFile()
            AptioRowAction.OPEN_MODULE_ZIP_PICKER -> onPickModuleZip()
            AptioRowAction.OPEN_GUIDE_STEPS -> activeSubmenu = AptioSubmenu.GUIDE_STEPS
            AptioRowAction.OPEN_PARTITION_MAP -> activeSubmenu = AptioSubmenu.PARTITION_MAP
            AptioRowAction.OPEN_SUPERUSER_POLICIES -> activeSubmenu = AptioSubmenu.SUPERUSER_POLICIES
            AptioRowAction.OPEN_SAFETY_NOTICES -> activeSubmenu = AptioSubmenu.SAFETY_NOTICES
            AptioRowAction.PROMPT_RESET_GUIDE -> {
                dialogFocusYes = false
                activeDialog = AptioDialogType.RESET_GUIDE
            }
            AptioRowAction.PROMPT_SAVE_EXIT -> {
                dialogFocusYes = true
                activeDialog = AptioDialogType.SAVE_AND_EXIT
            }
            AptioRowAction.PROMPT_DISCARD_EXIT -> {
                dialogFocusYes = true
                activeDialog = AptioDialogType.DISCARD_AND_EXIT
            }
            AptioRowAction.PROMPT_LOAD_DEFAULTS -> {
                dialogFocusYes = true
                activeDialog = AptioDialogType.LOAD_DEFAULTS
            }
            AptioRowAction.PROMPT_RERUN_WIZARD -> {
                dialogFocusYes = false
                activeDialog = AptioDialogType.RERUN_WIZARD
            }
        }
    }

    fun confirmDialog(dialog: AptioDialogType) {
        activeDialog = null
        when (dialog) {
            AptioDialogType.SAVE_AND_EXIT, AptioDialogType.DISCARD_AND_EXIT -> {
                viewModel.setDesignMode(UiDesignMode.MATERIAL3)
            }
            AptioDialogType.LOAD_DEFAULTS -> {
                viewModel.setUserRole(UserRole.EXPERIENCED)
                viewModel.selectRootEngine(RootEngine.MAGISK)
                viewModel.setShellBackend(ShellExecutionBackend.AUTO)
                statusNotice = "Optimized defaults restored."
            }
            AptioDialogType.RESET_GUIDE -> {
                viewModel.resetProgress()
                statusNotice = "All guide checkmarks cleared."
            }
            AptioDialogType.RERUN_WIZARD -> {
                viewModel.reopenSetupWizard()
            }
        }
    }

    fun handleEsc() {
        when {
            activeDialog != null -> activeDialog = null
            activeSubmenu != null -> activeSubmenu = null
            else -> {
                dialogFocusYes = true
                activeDialog = AptioDialogType.SAVE_AND_EXIT
            }
        }
    }

    fun handleEnter() {
        val dlg = activeDialog
        if (dlg != null) {
            if (dialogFocusYes) confirmDialog(dlg) else activeDialog = null
            return
        }
        if (activeSubmenu != null) {
            activeSubmenu = null
            return
        }
        activeItem?.let { executeAction(it) }
    }

    BackHandler { handleEsc() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(AptioColors.RoyalBlue)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("aptio_setup_shell")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 1. Top Header Bar (Full Width, #0000AA with centered #FFFFFF text)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AptioColors.RoyalBlue)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Aptio Setup Utility - Copyright (C) 2012 American Megatrends, Inc.",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = AptioColors.PureWhite,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // 2. Tab Navigation Strip (Directly Below Header)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AptioColors.RoyalBlue)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                AptioTab.entries.forEach { tab ->
                    val isSelected = activeTab == tab
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .background(if (isSelected) AptioColors.CanvasGrey else AptioColors.RoyalBlue)
                            .clickable(
                                indication = null,
                                interactionSource = remember { MutableInteractionSource() }
                            ) {
                                activeSubmenu = null
                                statusNotice = null
                                activeTab = tab
                                selectedRowIndex = 0
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .testTag("aptio_tab_${tab.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tab.label,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = if (isSelected) AptioColors.RoyalBlue else AptioColors.InactiveTabText,
                            maxLines = 1
                        )
                    }
                }
            }

            // 3. Main Light Grey Canvas + Bordered Split-Screen Body (~65% Left / ~35% Right)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(AptioColors.CanvasGrey)
                    .padding(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .border(1.dp, AptioColors.PureBlack, RectangleShape)
                ) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        // Left Pane (~65%): Hardware header + two-column menu OR inline submenu
                        Column(
                            modifier = Modifier
                                .weight(0.65f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            val sub = activeSubmenu
                            if (sub != null) {
                                AptioSubmenuContent(
                                    submenu = sub,
                                    state = state,
                                    onToggleStep = { viewModel.toggleStepCompleted(it) },
                                    onOpenGameBoosterM3 = {
                                        viewModel.openGameBooster()
                                        viewModel.setDesignMode(UiDesignMode.MATERIAL3)
                                    },
                                    onUndoAllBoosts = { viewModel.undoAllBoosts() },
                                    onExportBackup = { viewModel.exportBackup(it) },
                                    onImportBackup = onPickBackupZip,
                                    onBack = { activeSubmenu = null }
                                )
                            } else {
                                // Read-only hardware / status info block
                                headerPairs.forEach { pair ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 1.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = pair.label,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 11.sp,
                                            color = AptioColors.DarkGrey,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(0.45f)
                                        )
                                        Text(
                                            text = pair.value,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 11.sp,
                                            color = AptioColors.PureBlack,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.End,
                                            modifier = Modifier.weight(0.55f)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(1.dp)
                                        .background(AptioColors.DarkGrey)
                                )
                                Spacer(Modifier.height(6.dp))

                                // Selectable two-column rows
                                menuItems.forEachIndexed { idx, item ->
                                    val selected = idx == safeSelectedIndex
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .background(if (selected) AptioColors.RoyalBlue else AptioColors.CanvasGrey)
                                            .clickable(
                                                indication = null,
                                                interactionSource = remember { MutableInteractionSource() }
                                            ) {
                                                if (selectedRowIndex == idx) {
                                                    executeAction(item)
                                                } else {
                                                    selectedRowIndex = idx
                                                    statusNotice = null
                                                }
                                            }
                                            .padding(horizontal = 6.dp, vertical = 6.dp)
                                            .testTag("aptio_row_${item.id}"),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val prefix = if (item.isSubmenu) "► " else ""
                                        Text(
                                            text = "$prefix${item.label}",
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            fontSize = 12.sp,
                                            color = if (selected) AptioColors.PureWhite else AptioColors.RoyalBlue,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (item.valueText != null) {
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                text = item.valueText,
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.sp,
                                                color = if (selected) AptioColors.PureWhite else AptioColors.RoyalBlue,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Crisp 1dp vertical black divider
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(AptioColors.PureBlack)
                        )

                        // Right Pane (~35%): Stacked Context Help + Key Legend
                        Column(
                            modifier = Modifier
                                .weight(0.35f)
                                .fillMaxHeight()
                        ) {
                            // Upper zone: Live description of highlighted row
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState())
                                    .padding(8.dp)
                            ) {
                                Text(
                                    text = liveHelpText,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    lineHeight = 14.sp,
                                    color = AptioColors.PureBlack
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(AptioColors.PureBlack)
                            )

                            // Lower zone: Static two-column key legend
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                AptioLegendPair("→←:", "Select Screen")
                                AptioLegendPair("↑↓:", "Select Item")
                                AptioLegendPair("Enter:", "Select")
                                AptioLegendPair("+/-:", "Change Opt.")
                                AptioLegendPair("F1:", "General Help")
                                AptioLegendPair("F9:", "Optimized Defaults")
                                AptioLegendPair("F10:", "Save & Exit")
                                AptioLegendPair("ESC:", "Exit")
                            }
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))

                // Quick Touch Adaptation Corner Controls:
                // Cross D-pad bottom-left + F1 / ENTER / ESC / F10 bottom-right (fits cleanly on 360dp portrait)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        AptioFrameKey("▲", "Select previous item", "aptio_key_up") { moveSelection(-1) }
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            AptioFrameKey("◄", "Previous tab", "aptio_key_left") { switchTab(-1) }
                            AptioFrameKey("▼", "Select next item", "aptio_key_down") { moveSelection(+1) }
                            AptioFrameKey("►", "Next tab", "aptio_key_right") { switchTab(+1) }
                        }
                    }
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            AptioFrameKey("F1", "General Help", "aptio_key_f1") {
                                activeSubmenu = if (activeSubmenu == AptioSubmenu.GENERAL_HELP) null else AptioSubmenu.GENERAL_HELP
                            }
                            AptioFrameKey("F9", "Load Optimized Defaults", "aptio_key_f9") {
                                dialogFocusYes = true
                                activeDialog = AptioDialogType.LOAD_DEFAULTS
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            AptioFrameKey("ENTER", "Select item", "aptio_key_enter") { handleEnter() }
                            AptioFrameKey("ESC", "Exit or back", "aptio_key_esc") { handleEsc() }
                            AptioFrameKey("F10", "Save and Exit", "aptio_key_f10") {
                                dialogFocusYes = true
                                activeDialog = AptioDialogType.SAVE_AND_EXIT
                            }
                        }
                    }
                }
            }

            // 4. Bottom Status / Copyright Footer (#0000AA full-width bar)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AptioColors.RoyalBlue)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Version 1.3.9 Stable • Rooting Maestro BIOS Mode",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = AptioColors.PureWhite,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // 5. Flat Confirmation Popup with hard, unblurred black offset shadow
        val dlg = activeDialog
        if (dlg != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() }
                    ) { /* block background clicks */ },
                contentAlignment = Alignment.Center
            ) {
                Box(modifier = Modifier.width(IntrinsicSize.Max).widthIn(min = 250.dp, max = 360.dp)) {
                    // Hard unblurred black offset shadow
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .offset(x = 6.dp, y = 6.dp)
                            .background(AptioColors.PureBlack)
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(AptioColors.CanvasGrey)
                            .border(1.dp, AptioColors.PureBlack, RectangleShape)
                            .padding(horizontal = 20.dp, vertical = 16.dp)
                            .testTag("aptio_confirm_dialog"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(
                            text = dlg.prompt,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = AptioColors.PureBlack,
                            textAlign = TextAlign.Center
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AptioDialogButton(
                                text = "[ ${dlg.confirmLabel} ]",
                                focused = dialogFocusYes,
                                tag = "aptio_dialog_yes",
                                onClick = { confirmDialog(dlg) }
                            )
                            AptioDialogButton(
                                text = "[ ${dlg.cancelLabel} ]",
                                focused = !dialogFocusYes,
                                tag = "aptio_dialog_no",
                                onClick = { activeDialog = null }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AptioLegendPair(key: String, label: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
        Text(
            text = key,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            color = AptioColors.PureBlack,
            modifier = Modifier.width(42.dp),
            maxLines = 1
        )
        Text(
            text = label,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 10.sp,
            color = AptioColors.PureBlack,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AptioFrameKey(
    label: String,
    contentDescription: String,
    tag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .background(AptioColors.RoyalBlueSemi)
            .border(1.dp, AptioColors.PureWhite, RectangleShape)
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClickLabel = contentDescription,
                onClick = onClick
            )
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            color = AptioColors.PureWhite,
            maxLines = 1
        )
    }
}

@Composable
private fun AptioDialogButton(
    text: String,
    focused: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .background(if (focused) AptioColors.RoyalBlue else AptioColors.CanvasGrey)
            .border(1.dp, if (focused) AptioColors.PureWhite else AptioColors.PureBlack, RectangleShape)
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            color = if (focused) AptioColors.PureWhite else AptioColors.RoyalBlue
        )
    }
}

@Composable
private fun AptioSubmenuContent(
    submenu: AptioSubmenu,
    state: MaestroUiState,
    onToggleStep: (String) -> Unit,
    onOpenGameBoosterM3: () -> Unit,
    onUndoAllBoosts: () -> Unit,
    onExportBackup: (com.example.data.model.BackupScope) -> Unit,
    onImportBackup: () -> Unit,
    onBack: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(AptioColors.RoyalBlue)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = submenu.title,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            color = AptioColors.PureWhite,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = "[Back]",
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            color = AptioColors.PureWhite,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() }
                ) { onBack() }
                .padding(horizontal = 6.dp, vertical = 2.dp)
                .testTag("aptio_submenu_back")
        )
    }
    Spacer(Modifier.height(6.dp))

    when (submenu) {
        AptioSubmenu.DEVICE_SPECS -> {
            val specs = state.deviceReport?.specs.orEmpty()
            if (specs.isEmpty()) {
                Text(
                    text = "Hardware telemetry unavailable. Select Refresh Hardware Info on Main tab.",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = AptioColors.PureBlack
                )
            }
            specs.forEach { spec ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = spec.label,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = AptioColors.DarkGrey,
                        modifier = Modifier.weight(0.45f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = spec.value,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = AptioColors.PureBlack,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(0.55f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        AptioSubmenu.GUIDE_STEPS -> {
            state.steps.forEach { step ->
                val done = step.id in state.completedStepIds
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() }
                        ) { onToggleStep(step.id) }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${step.stepNumber}. ${step.shortTitle}",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = AptioColors.RoyalBlue,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (done) "[DONE]" else "[TODO]",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = AptioColors.PureBlack
                    )
                }
            }
        }
        AptioSubmenu.PARTITION_MAP -> {
            state.partitions.forEach { part ->
                Column(modifier = Modifier.padding(vertical = 3.dp)) {
                    Text(
                        text = "${part.name}  [${if (part.modifiedBySystemless) "MOD" else "RO"}]",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = AptioColors.RoyalBlue
                    )
                    Text(
                        text = part.role,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        color = AptioColors.PureBlack
                    )
                }
            }
        }
        AptioSubmenu.SHELL_OUTPUT -> {
            if (state.shellHistory.isEmpty()) {
                Text(
                    text = "No shell commands executed yet. Use Advanced -> Run Quick 'id' Check or the Home Shell/Terminal in Material 3.",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = AptioColors.PureBlack
                )
            } else {
                state.shellHistory.take(5).forEach { entry ->
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        Text(
                            text = "${if (entry.asRoot) "#" else "$"} ${entry.command} [rc=${entry.exitCode}]",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = AptioColors.RoyalBlue
                        )
                        if (entry.stdout.isNotBlank()) {
                            Text(
                                text = entry.stdout.take(400),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                color = AptioColors.PureBlack
                            )
                        }
                        if (entry.stderr.isNotBlank()) {
                            Text(
                                text = entry.stderr.take(200),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                color = AptioColors.DarkGrey
                            )
                        }
                    }
                }
            }
        }
        AptioSubmenu.SUPERUSER_POLICIES -> {
            if (state.superuserPolicies.isEmpty()) {
                Text(
                    text = "No saved Superuser app policies recorded yet.",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = AptioColors.PureBlack
                )
            } else {
                state.superuserPolicies.forEach { pol ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = pol.appName.ifBlank { pol.packageName },
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = AptioColors.RoyalBlue,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "[${pol.decision.name}]",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = AptioColors.PureBlack
                        )
                    }
                }
            }
        }
        AptioSubmenu.SAFETY_NOTICES -> {
            state.safetyNotices.forEach { notice ->
                Column(modifier = Modifier.padding(vertical = 3.dp)) {
                    Text(
                        text = "[${notice.severity.label}] ${notice.title}",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = AptioColors.RoyalBlue
                    )
                    Text(
                        text = notice.description,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        color = AptioColors.PureBlack
                    )
                }
            }
        }
        AptioSubmenu.GAME_BOOSTER -> {
            val gb = state.gameBooster
            val isRooted = state.rootAccess.status == com.example.data.model.RootStatusLevel.GRANTED
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "BUILT-IN GAME BOOSTER (NOT A MODULE)",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = AptioColors.RoyalBlue
                )
                Text(
                    text = "Privilege   : ${if (isRooted) "ROOT (${state.rootAccess.providerName.ifBlank { "SU" }})" else "LIMITED — Root for FULL Booster"}\n" +
                        "Thermal     : ${gb.currentTempC?.let { String.format(java.util.Locale.US, "%.1f C", it) } ?: "N/A"} (>45C Balanced, >48C Restore)\n" +
                        "Saved Prof. : ${gb.profiles.size} game profile(s)\n" +
                        "Active Boost: ${gb.activeSnapshot?.let { "${it.appLabel} [${it.profile.title}]" } ?: "None"}\n" +
                        "Audit Logs  : ${gb.logs.size} entry(s)",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                    color = AptioColors.PureBlack
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AptioDialogButton(
                        text = "[ Open Booster ]",
                        focused = true,
                        tag = "aptio_open_gb_m3",
                        onClick = onOpenGameBoosterM3
                    )
                    if (gb.activeSnapshot != null) {
                        AptioDialogButton(
                            text = "[ Undo All ]",
                            focused = false,
                            tag = "aptio_gb_undo_all",
                            onClick = onUndoAllBoosts
                        )
                    }
                }
            }
        }
        AptioSubmenu.BACKUP_RESTORE -> {
            val bs = state.backupState
            val lastAuto = com.example.data.repository.SurviveUninstallBackupEngine.formatTimestamp(bs.lastAutoBackupMs)
            val lastManual = com.example.data.repository.SurviveUninstallBackupEngine.formatTimestamp(bs.lastManualExportMs)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "SURVIVE-UNINSTALL BACKUP SYSTEM",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = AptioColors.RoyalBlue
                )
                Text(
                    text = "Target      : Downloads/MaestroBackup\n" +
                        "Auto-Backup : $lastAuto (${bs.autoBackupCount}/3)\n" +
                        "Last Export : $lastManual",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                    color = AptioColors.PureBlack
                )
                if (bs.shouldShowSevenDayReminder()) {
                    Text(
                        text = "[!] ${bs.reminderText()}",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = AptioColors.RoyalBlue
                    )
                }
                bs.statusMessage?.let { msg ->
                    Text(
                        text = "Status: $msg",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        color = AptioColors.DarkGrey
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AptioDialogButton(
                        text = "[ Export All ]",
                        focused = true,
                        tag = "aptio_export_all_backup",
                        onClick = { onExportBackup(com.example.data.model.BackupScope.ALL) }
                    )
                    AptioDialogButton(
                        text = "[ Import ZIP ]",
                        focused = false,
                        tag = "aptio_import_backup",
                        onClick = onImportBackup
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AptioDialogButton(
                        text = "[ Modules ]",
                        focused = false,
                        tag = "aptio_export_modules_backup",
                        onClick = { onExportBackup(com.example.data.model.BackupScope.MODULES) }
                    )
                    AptioDialogButton(
                        text = "[ Settings ]",
                        focused = false,
                        tag = "aptio_export_settings_backup",
                        onClick = { onExportBackup(com.example.data.model.BackupScope.SETTINGS) }
                    )
                }
                AptioDialogButton(
                    text = "[ Game Booster Profiles ]",
                    focused = false,
                    tag = "aptio_export_gb_backup",
                    onClick = { onExportBackup(com.example.data.model.BackupScope.GAME_BOOSTER) }
                )
                bs.lastRestoreResult?.let { report ->
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "RESTORE CHECK: ${report.summaryHeadline}",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = AptioColors.RoyalBlue
                    )
                    report.errorMessage?.let { err ->
                        Text(
                            text = "ERROR: $err",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            color = AptioColors.PureBlack
                        )
                    }
                    report.items.forEach { item ->
                        Text(
                            text = "${item.status.biosTag} ${item.category} - ${item.name}: ${item.reason ?: item.actual}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 9.sp,
                            color = AptioColors.PureBlack
                        )
                    }
                }
            }
        }
        AptioSubmenu.GENERAL_HELP -> {
            Text(
                text = """
                    APTIO SETUP UTILITY - ROOTING MAESTRO v1.3.9 Stable

                    - Tap top tabs (Main, Advanced, Boot, Security, Save & Exit) or use ◄ / ► keys to switch screens.
                    - Use ▲ / ▼ to move the blue selection bar across rows. Live descriptions update on the right pane.
                    - Tap a highlighted row or press ENTER to run actions, open submenus, or toggle values.
                    - Press F10 or visit Save & Exit to open the confirmation popup and return to Material 3.
                    - All hardware specs, root checks, and shell commands are real read-only/verified operations.
                """.trimIndent(),
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                color = AptioColors.PureBlack
            )
        }
    }
}
