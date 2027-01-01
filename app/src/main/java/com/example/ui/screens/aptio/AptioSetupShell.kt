package com.example.ui.screens.aptio

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.unit.dp
import com.example.data.model.BackupScope
import com.example.data.model.MaterialTab
import com.example.data.model.RootEngine
import com.example.data.model.ShellExecutionBackend
import com.example.data.model.UiDesignMode
import com.example.data.model.UserRole
import com.example.ui.viewmodel.MaestroUiState
import com.example.ui.viewmodel.MaestroViewModel

@Composable
fun AptioSetupShell(
    state: MaestroUiState,
    viewModel: MaestroViewModel,
    onPickImageFile: () -> Unit,
    onPickModuleZip: () -> Unit,
    onPickBackupZip: () -> Unit = {},
    onPickBackupToVerify: () -> Unit = {},
    onPickModuleToInspect: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var activeTab by rememberSaveable { mutableStateOf(AptioTab.MAIN) }
    var selectedRowIndex by rememberSaveable(activeTab) { mutableIntStateOf(0) }
    var activeSubmenu by rememberSaveable { mutableStateOf<AptioSubmenu?>(null) }
    var activeDialog by rememberSaveable { mutableStateOf<AptioDialogType?>(null) }
    var dialogFocusYes by rememberSaveable { mutableStateOf(true) }
    var statusNotice by rememberSaveable { mutableStateOf<String?>(null) }
    val leftScrollState = rememberScrollState()

    val headerPairs = remember(state, activeTab) { AptioMenuBuilder.headerPairs(state, activeTab) }
    val menuItems = remember(state, activeTab) { AptioMenuBuilder.itemsForTab(state, activeTab) }
    val safeSelectedIndex = selectedRowIndex.coerceIn(0, (menuItems.size - 1).coerceAtLeast(0))
    val activeItem = menuItems.getOrNull(safeSelectedIndex)

    val liveHelpText = remember(activeSubmenu, activeItem, statusNotice, activeTab) {
        when {
            statusNotice != null -> statusNotice.orEmpty()
            activeSubmenu == AptioSubmenu.GENERAL_HELP ->
                "Navigate screens using Left/Right keys or tap top tabs. Move between items with Up/Down. Press Enter to execute or toggle options. Press F9 for Optimized Defaults, F10 to Save & Exit, or ESC to close popups."
            activeSubmenu != null ->
                "Viewing ${activeSubmenu?.title}. Press ESC or tap [Back] to return to the ${activeTab.label} menu."
            else -> activeItem?.helpText ?: "Select an item to view details."
        }
    }

    fun selectTab(tab: AptioTab) {
        activeSubmenu = null
        statusNotice = null
        activeTab = tab
        selectedRowIndex = 0
    }

    fun switchTab(delta: Int) {
        if (activeDialog != null) {
            dialogFocusYes = !dialogFocusYes
            return
        }
        val tabs = AptioTab.entries
        val next = (activeTab.ordinal + delta + tabs.size) % tabs.size
        selectTab(tabs[next])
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
                statusNotice = if (state.shizukuState.isReady) {
                    "Shizuku ready (uid=${state.shizukuState.serverUid})."
                } else {
                    "Checked Shizuku binder status."
                }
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
            AptioRowAction.OPEN_BACKUP_RESTORE -> activeSubmenu = AptioSubmenu.BACKUP_RESTORE
            AptioRowAction.OPEN_SAFEGUARD_SETTINGS -> activeSubmenu = AptioSubmenu.SAFEGUARD_SETTINGS
            AptioRowAction.OPEN_SECRET_LAB_V14 -> activeSubmenu = AptioSubmenu.SECRET_LAB_V14
            AptioRowAction.OPEN_REMOTE_CONTROL -> {
                viewModel.refreshRemoteEnvironment()
                activeSubmenu = AptioSubmenu.REMOTE_CONTROL
            }
            AptioRowAction.OPEN_ADB_TERMINAL -> {
                viewModel.refreshAdbTerminalEnv()
                activeSubmenu = AptioSubmenu.ADB_TERMINAL
            }
            AptioRowAction.OPEN_BENCHMARKS -> {
                activeSubmenu = AptioSubmenu.BENCHMARKS
            }
            AptioRowAction.TOGGLE_ROOT_SAFEGUARD -> {
                if (state.gameBooster.rootModeSafeguardEnabled) {
                    dialogFocusYes = false
                    activeDialog = AptioDialogType.DISABLE_ROOT_SAFEGUARD
                } else {
                    viewModel.setRootModeSafeguardEnabled(true)
                    statusNotice = "Root Mode Safeguard ENABLED."
                }
            }
            AptioRowAction.TOGGLE_MAKE_EASIER -> {
                val next = !state.gameBooster.makeSafeguardEasier
                viewModel.setMakeSafeguardEasier(next)
                statusNotice = "Make it easier set to [${if (next) "ON" else "OFF"}]."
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
            AptioDialogType.DISABLE_ROOT_SAFEGUARD -> {
                viewModel.setRootModeSafeguardEnabled(false)
                statusNotice = "WARNING: Root Mode Safeguard DISABLED."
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

    fun handleF1() {
        activeSubmenu = if (activeSubmenu == AptioSubmenu.GENERAL_HELP) null else AptioSubmenu.GENERAL_HELP
    }

    fun handleF9() {
        dialogFocusYes = true
        activeDialog = AptioDialogType.LOAD_DEFAULTS
    }

    fun handleF10() {
        dialogFocusYes = true
        activeDialog = AptioDialogType.SAVE_AND_EXIT
    }

    fun handleRowTap(idx: Int, item: AptioMenuItem) {
        if (selectedRowIndex == idx) {
            executeAction(item)
        } else {
            selectedRowIndex = idx
            statusNotice = null
        }
    }

    BackHandler { handleEsc() }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(AptioColors.RoyalBlue)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("aptio_setup_shell")
    ) {
        val isLandscape = maxWidth > maxHeight

        val callbacks = AptioShellCallbacks(
            onSelectTab = ::selectTab,
            onSwitchTab = ::switchTab,
            onMoveSelection = ::moveSelection,
            onRowTap = ::handleRowTap,
            onF1 = ::handleF1,
            onF9 = ::handleF9,
            onF10 = ::handleF10,
            onEnter = ::handleEnter,
            onEsc = ::handleEsc,
            onToggleStep = { viewModel.toggleStepCompleted(it) },
            onOpenGameBoosterM3 = {
                viewModel.openGameBooster()
                viewModel.setDesignMode(UiDesignMode.MATERIAL3)
            },
            onUndoAllBoosts = { viewModel.undoAllBoosts() },
            onExportBackup = { viewModel.exportBackup(it) },
            onImportBackup = onPickBackupZip,
            onRequestToggleSafeguard = { desired ->
                if (desired) {
                    viewModel.setRootModeSafeguardEnabled(true)
                    statusNotice = "Root Mode Safeguard ENABLED."
                } else {
                    dialogFocusYes = false
                    activeDialog = AptioDialogType.DISABLE_ROOT_SAFEGUARD
                }
            },
            onSetMakeEasier = { enabled ->
                viewModel.setMakeSafeguardEasier(enabled)
                statusNotice = "Make it easier set to [${if (enabled) "ON" else "OFF"}]."
            },
            labV14Callbacks = com.example.ui.screens.material.SecretLabV14Callbacks(
                onSelectTool = viewModel::selectSecretLabTool,
                onRunStorage = viewModel::runLabStorageAnalyzer,
                onRunAppCompat = viewModel::runLabAppCompatMatrix,
                onCaptureBatteryOnce = viewModel::captureLabBatterySampleOnce,
                onToggleBatteryRec = viewModel::toggleLabBatteryRecording,
                onCaptureThermalOnce = viewModel::captureLabThermalSampleOnce,
                onToggleThermalRec = viewModel::toggleLabThermalRecording,
                onRecapturePermBaseline = viewModel::recaptureLabPermissionBaseline,
                onCheckPermChanges = viewModel::checkLabPermissionChanges,
                onRunProcessObserver = viewModel::runLabProcessObserver,
                onRunNetworkLab = viewModel::runLabNetworkDiagnostics,
                onRunDisplayInspector = viewModel::runLabDisplayInspector,
                onPickBackupToVerify = onPickBackupToVerify,
                onPickModuleToInspect = onPickModuleToInspect
            ),
            remoteCallbacks = com.example.ui.screens.material.RemoteControlCallbacks(
                onRefreshEnv = viewModel::refreshRemoteEnvironment,
                onStartSecureHost = viewModel::startSecureRemoteHost,
                onStopSecureHost = viewModel::stopSecureRemoteHost,
                onRegenerateCode = viewModel::regenerateRemotePairingCode,
                onPairWirelessAdb = viewModel::pairWirelessAdb,
                onConnectWirelessAdb = viewModel::connectWirelessAdb,
                onConnectSecurePeer = viewModel::connectSecureRemotePeer,
                onRunOperation = viewModel::runRemoteOperation,
                onDismissPendingOp = viewModel::dismissPendingRemoteOp,
                onDisconnectDevice = viewModel::disconnectRemoteDevice,
                onRevokeDevice = viewModel::revokeRemoteDevice
            ),
            adbCallbacks = com.example.ui.screens.material.AdbTerminalCallbacks(
                onRefreshEnv = viewModel::refreshAdbTerminalEnv,
                onUpdateHost = viewModel::updateAdbPairHost,
                onUpdatePairPort = viewModel::updateAdbPairPort,
                onUpdatePairCode = viewModel::updateAdbPairCode,
                onUpdateConnectPort = viewModel::updateAdbConnectPort,
                onPairAndConnect = viewModel::pairAndConnectAdbLoopback,
                onRunCommand = viewModel::runAdbTerminalCommand,
                onStopCommand = viewModel::stopAdbTerminalCommand,
                onDisconnect = viewModel::disconnectAdbTerminal,
                onKillServer = viewModel::killAdbServer,
                onClear = viewModel::clearAdbTerminal,
                onReset = viewModel::resetAdbTerminal,
                onCopyText = viewModel::copyCommand
            ),
            onOpenAdbTerminal = {
                viewModel.refreshAdbTerminalEnv()
                activeSubmenu = AptioSubmenu.ADB_TERMINAL
            },
            execPrivileged = viewModel::readPrivilegedThermalsSync,
            onSubmenuBack = { activeSubmenu = null }
        )

        if (isLandscape) {
            AptioLandscapeLayout(
                state = state,
                activeTab = activeTab,
                activeSubmenu = activeSubmenu,
                headerPairs = headerPairs,
                menuItems = menuItems,
                selectedIndex = safeSelectedIndex,
                liveHelpText = liveHelpText,
                leftScrollState = leftScrollState,
                callbacks = callbacks
            )
        } else {
            AptioPortraitLayout(
                state = state,
                activeTab = activeTab,
                activeSubmenu = activeSubmenu,
                headerPairs = headerPairs,
                menuItems = menuItems,
                selectedIndex = safeSelectedIndex,
                liveHelpText = liveHelpText,
                leftScrollState = leftScrollState,
                callbacks = callbacks
            )
        }

        val dlg = activeDialog
        if (dlg != null) {
            AptioConfirmDialog(
                dialog = dlg,
                focusYes = dialogFocusYes,
                onConfirm = { confirmDialog(dlg) },
                onDismiss = { activeDialog = null }
            )
        }
    }
}

private data class AptioShellCallbacks(
    val onSelectTab: (AptioTab) -> Unit,
    val onSwitchTab: (Int) -> Unit,
    val onMoveSelection: (Int) -> Unit,
    val onRowTap: (Int, AptioMenuItem) -> Unit,
    val onF1: () -> Unit,
    val onF9: () -> Unit,
    val onF10: () -> Unit,
    val onEnter: () -> Unit,
    val onEsc: () -> Unit,
    val onToggleStep: (String) -> Unit,
    val onOpenGameBoosterM3: () -> Unit,
    val onUndoAllBoosts: () -> Unit,
    val onExportBackup: (BackupScope) -> Unit,
    val onImportBackup: () -> Unit,
    val onRequestToggleSafeguard: (Boolean) -> Unit,
    val onSetMakeEasier: (Boolean) -> Unit,
    val labV14Callbacks: com.example.ui.screens.material.SecretLabV14Callbacks,
    val remoteCallbacks: com.example.ui.screens.material.RemoteControlCallbacks,
    val adbCallbacks: com.example.ui.screens.material.AdbTerminalCallbacks,
    val onOpenAdbTerminal: () -> Unit,
    val execPrivileged: ((String) -> String?)?,
    val onSubmenuBack: () -> Unit
)

@Composable
private fun AptioSplitBody(
    isLandscape: Boolean,
    state: MaestroUiState,
    activeSubmenu: AptioSubmenu?,
    headerPairs: List<AptioHeaderPair>,
    menuItems: List<AptioMenuItem>,
    selectedIndex: Int,
    liveHelpText: String,
    leftScrollState: ScrollState,
    callbacks: AptioShellCallbacks,
    modifier: Modifier = Modifier
) {
    val leftWeight = if (isLandscape) 0.60f else 0.58f
    val rightWeight = 1f - leftWeight

    Box(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, AptioColors.PureBlack, RectangleShape)
            .testTag("aptio_split_body")
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            // Left Pane: Hardware info + selectable menu OR inline submenu
            Column(
                modifier = Modifier
                    .weight(leftWeight)
                    .fillMaxHeight()
                    .verticalScroll(leftScrollState)
                    .padding(horizontal = 8.dp, vertical = if (isLandscape) 5.dp else 6.dp)
                    .testTag("aptio_left_pane")
            ) {
                if (activeSubmenu != null) {
                    AptioSubmenuContent(
                        submenu = activeSubmenu,
                        state = state,
                        onToggleStep = callbacks.onToggleStep,
                        onOpenGameBoosterM3 = callbacks.onOpenGameBoosterM3,
                        onUndoAllBoosts = callbacks.onUndoAllBoosts,
                        onExportBackup = callbacks.onExportBackup,
                        onImportBackup = callbacks.onImportBackup,
                        onRequestToggleSafeguard = callbacks.onRequestToggleSafeguard,
                        onSetMakeEasier = callbacks.onSetMakeEasier,
                        labV14Callbacks = callbacks.labV14Callbacks,
                        remoteCallbacks = callbacks.remoteCallbacks,
                        adbCallbacks = callbacks.adbCallbacks,
                        onOpenAdbTerminal = callbacks.onOpenAdbTerminal,
                        execPrivileged = callbacks.execPrivileged,
                        onBack = callbacks.onSubmenuBack
                    )
                } else {
                    AptioHeaderInfoBlock(headerPairs = headerPairs, isLandscape = isLandscape)
                    Spacer(Modifier.height(if (isLandscape) 4.dp else 6.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(AptioColors.DarkGrey)
                    )
                    Spacer(Modifier.height(if (isLandscape) 4.dp else 6.dp))
                    AptioMenuRowsBlock(
                        menuItems = menuItems,
                        selectedIndex = selectedIndex,
                        isLandscape = isLandscape,
                        onSelectOrExecute = callbacks.onRowTap
                    )
                }
            }

            // Crisp 1dp vertical black divider
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(AptioColors.PureBlack)
            )

            // Right Pane: Context Help + Key Legend
            AptioHelpPane(
                helpText = liveHelpText,
                isLandscape = isLandscape,
                modifier = Modifier
                    .weight(rightWeight)
                    .testTag("aptio_right_pane")
            )
        }
    }
}

@Composable
private fun AptioPortraitLayout(
    state: MaestroUiState,
    activeTab: AptioTab,
    activeSubmenu: AptioSubmenu?,
    headerPairs: List<AptioHeaderPair>,
    menuItems: List<AptioMenuItem>,
    selectedIndex: Int,
    liveHelpText: String,
    leftScrollState: ScrollState,
    callbacks: AptioShellCallbacks
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("aptio_portrait_layout")
    ) {
        AptioHeaderBar(isLandscape = false)
        AptioTabStrip(
            activeTab = activeTab,
            isLandscape = false,
            onSelectTab = callbacks.onSelectTab
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(AptioColors.CanvasGrey)
                .padding(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 6.dp)
        ) {
            AptioSplitBody(
                isLandscape = false,
                state = state,
                activeSubmenu = activeSubmenu,
                headerPairs = headerPairs,
                menuItems = menuItems,
                selectedIndex = selectedIndex,
                liveHelpText = liveHelpText,
                leftScrollState = leftScrollState,
                callbacks = callbacks,
                modifier = Modifier.weight(1f)
            )

            Spacer(Modifier.height(6.dp))

            // Corner touch controls below main panel (zero overlap)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("aptio_key_bar"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    AptioArrowKey(AptioArrowDirection.UP, "Select previous item", "aptio_key_up") {
                        callbacks.onMoveSelection(-1)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        AptioArrowKey(AptioArrowDirection.LEFT, "Previous tab", "aptio_key_left") {
                            callbacks.onSwitchTab(-1)
                        }
                        AptioArrowKey(AptioArrowDirection.DOWN, "Select next item", "aptio_key_down") {
                            callbacks.onMoveSelection(+1)
                        }
                        AptioArrowKey(AptioArrowDirection.RIGHT, "Next tab", "aptio_key_right") {
                            callbacks.onSwitchTab(+1)
                        }
                    }
                }
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        AptioFrameKey("F1", "General Help", "aptio_key_f1", onClick = callbacks.onF1)
                        AptioFrameKey("F9", "Load Optimized Defaults", "aptio_key_f9", onClick = callbacks.onF9)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        AptioFrameKey("ENTER", "Select item", "aptio_key_enter", onClick = callbacks.onEnter)
                        AptioFrameKey("ESC", "Exit or back", "aptio_key_esc", onClick = callbacks.onEsc)
                        AptioFrameKey("F10", "Save and Exit", "aptio_key_f10", onClick = callbacks.onF10)
                    }
                }
            }
        }

        AptioFooterBar(isLandscape = false)
    }
}

@Composable
private fun AptioLandscapeLayout(
    state: MaestroUiState,
    activeTab: AptioTab,
    activeSubmenu: AptioSubmenu?,
    headerPairs: List<AptioHeaderPair>,
    menuItems: List<AptioMenuItem>,
    selectedIndex: Int,
    liveHelpText: String,
    leftScrollState: ScrollState,
    callbacks: AptioShellCallbacks
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("aptio_landscape_layout")
    ) {
        // 1. Full-width top header bar
        AptioHeaderBar(isLandscape = true)

        // 2. Full-width horizontal tab bar (Main / Advanced / Boot / Security / Save & Exit)
        AptioTabStrip(
            activeTab = activeTab,
            isLandscape = true,
            onSelectTab = callbacks.onSelectTab
        )

        // 3. Dedicated landscape split-screen main panel (Left: info + menu, Right: help + 2-col legend)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(AptioColors.CanvasGrey)
                .padding(horizontal = 6.dp, vertical = 4.dp)
        ) {
            AptioSplitBody(
                isLandscape = true,
                state = state,
                activeSubmenu = activeSubmenu,
                headerPairs = headerPairs,
                menuItems = menuItems,
                selectedIndex = selectedIndex,
                liveHelpText = liveHelpText,
                leftScrollState = leftScrollState,
                callbacks = callbacks,
                modifier = Modifier.fillMaxSize()
            )
        }

        // 4. Dedicated single-row bottom key bar (NO overlap with main panel!)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .background(AptioColors.RoyalBlue)
                .padding(horizontal = 6.dp, vertical = 2.dp)
                .testTag("aptio_key_bar")
        ) {
            val spreadWide = maxWidth >= 560.dp
            Row(
                modifier = Modifier
                    .then(if (spreadWide) Modifier.fillMaxWidth() else Modifier.horizontalScroll(rememberScrollState())),
                horizontalArrangement = if (spreadWide) Arrangement.SpaceBetween else Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AptioArrowKey(AptioArrowDirection.LEFT, "Previous tab", "aptio_key_left") {
                        callbacks.onSwitchTab(-1)
                    }
                    AptioArrowKey(AptioArrowDirection.RIGHT, "Next tab", "aptio_key_right") {
                        callbacks.onSwitchTab(+1)
                    }
                    AptioArrowKey(AptioArrowDirection.UP, "Select previous item", "aptio_key_up") {
                        callbacks.onMoveSelection(-1)
                    }
                    AptioArrowKey(AptioArrowDirection.DOWN, "Select next item", "aptio_key_down") {
                        callbacks.onMoveSelection(+1)
                    }
                }
                if (!spreadWide) Spacer(Modifier.width(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AptioFrameKey("F1", "General Help", "aptio_key_f1", onClick = callbacks.onF1)
                    AptioFrameKey("F9", "Load Optimized Defaults", "aptio_key_f9", onClick = callbacks.onF9)
                    AptioFrameKey("ENTER", "Select item", "aptio_key_enter", onClick = callbacks.onEnter)
                    AptioFrameKey("ESC", "Exit or back", "aptio_key_esc", onClick = callbacks.onEsc)
                    AptioFrameKey("F10", "Save and Exit", "aptio_key_f10", onClick = callbacks.onF10)
                }
            }
        }

        // 5. Full-width bottom footer bar
        AptioFooterBar(isLandscape = true)
    }
}
