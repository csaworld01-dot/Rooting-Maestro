package com.example.ui.screens.bios

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.BiosPaletteMode
import com.example.data.model.BiosScreen
import com.example.data.model.UiDesignMode
import androidx.compose.foundation.Canvas
import com.example.ui.components.BiosCrtOverlay
import com.example.ui.components.BiosDoubleDivider
import com.example.ui.components.BiosFrameBox
import com.example.ui.components.BiosFunctionKeyBar
import com.example.ui.theme.AwardBiosColors
import com.example.ui.theme.BiosTextStyles
import com.example.ui.viewmodel.MaestroUiState
import com.example.ui.viewmodel.MaestroViewModel

@Composable
fun AwardBiosRootShell(
    state: MaestroUiState,
    viewModel: MaestroViewModel,
    snackbarHostState: SnackbarHostState,
    onPickImageFile: () -> Unit,
    onPickModuleZip: () -> Unit,
    onPickBackupZip: () -> Unit = {},
    onPickBackupToVerify: () -> Unit = {},
    onPickModuleToInspect: () -> Unit = {}
) {
    val canGoBack = state.activeBiosScreen != BiosScreen.MAIN_MENU || state.showBiosHelpDialog
    BackHandler(enabled = canGoBack) {
        viewModel.navigateBiosBack()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AwardBiosColors.VgaBlue)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Classic Award Modular BIOS Header Banner (respects status bar inset)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AwardBiosColors.VgaBlue)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(top = 6.dp, bottom = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "CMOS Setup Utility - Rooting Maestro",
                    style = BiosTextStyles.Header,
                    color = AwardBiosColors.VgaWhite,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Award Modular BIOS v6.00PG  •  Systemless Ed.",
                    style = BiosTextStyles.BodyCompact,
                    color = AwardBiosColors.VgaYellow,
                    textAlign = TextAlign.Center
                )
            }

            // Active BIOS screen viewport
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (state.activeBiosScreen) {
                    BiosScreen.MAIN_MENU -> BiosMainMenuScreen(
                        state = state,
                        onSelectIndex = viewModel::selectBiosMainIndex,
                        onNavigate = viewModel::navigateBios,
                        onResetProgress = viewModel::resetProgress,
                        onSwitchDesign = viewModel::setDesignMode,
                        onCopyCommand = viewModel::copyCommand
                    )
                    BiosScreen.ROOT_MANAGER -> BiosRootManagerScreen(
                        state = state,
                        onCheckRoot = viewModel::checkRootAccess,
                        onRefreshModules = viewModel::refreshInstalledModules,
                        onToggleModuleDisabled = viewModel::toggleInstalledModuleDisabled,
                        onToggleModuleRemoval = viewModel::toggleInstalledModuleRemoval,
                        onDeleteModuleNow = viewModel::deleteInstalledModuleNow,
                        onSelectModuleRootDir = viewModel::selectModuleRootDir,
                        onRunBulkModuleAction = viewModel::runBulkModuleAction,
                        onRunShellCommand = viewModel::runShellCommand,
                        onToggleLegacySu = viewModel::toggleLegacySu,
                        onPowerAction = viewModel::executePowerAction,
                        onUnroot = viewModel::requestUnroot,
                        onBootstrapMaestroSu = viewModel::bootstrapMaestroSu,
                        onCopyMaestroAsset = viewModel::copyMaestroAsset,
                        onReinstallFromGitHub = viewModel::reinstallMaestroSuFromGitHub,
                        onSaveGithubRepo = viewModel::saveMaestroGithubRepo,
                        onPickModuleZip = onPickModuleZip,
                        onInstallInspectedZip = viewModel::installInspectedModuleZip,
                        onClearZipState = viewModel::clearModuleZipState,
                        onOpenStore = { viewModel.navigateBios(BiosScreen.MODULE_STORE) },
                        onCopyCommand = viewModel::copyCommand,
                        onRefreshShizuku = viewModel::refreshShizukuStatus,
                        onRequestShizuku = viewModel::requestShizukuPermission,
                        onOpenShizukuApp = viewModel::openShizukuApp,
                        onOpenFileManager = { viewModel.navigateBios(BiosScreen.FILE_MANAGER) }
                    )
                    BiosScreen.SUPERUSER -> BiosSuperuserScreen(
                        state = state,
                        onRefresh = viewModel::refreshSuperuserData,
                        onTakeOverSu = viewModel::bootstrapMaestroSu,
                        onRestoreMagiskSu = viewModel::restoreMagiskSu,
                        onUpdatePolicy = viewModel::updateSuperuserPolicy,
                        onClearLogs = viewModel::clearSuperuserLogs,
                        onReinstallFromGitHub = viewModel::reinstallMaestroSuFromGitHub,
                        onSaveGithubRepo = viewModel::saveMaestroGithubRepo,
                        onCheckRoot = viewModel::checkRootAccess
                    )
                    BiosScreen.MODULE_STORE -> BiosModuleStoreScreen(
                        state = state,
                        onSelectCategory = viewModel::selectModuleCategory,
                        onRefresh = { viewModel.loadModuleStore(forceRefresh = true) },
                        onDownloadModule = viewModel::downloadModuleZip,
                        onCopyUrl = viewModel::copyCommand,
                        onOpenUrl = viewModel::openExternalUrl
                    )
                    BiosScreen.LIFE_SAVER_MENU -> BiosLifeSaverMenuScreen(
                        state = state,
                        onOpenRootFinder = { viewModel.navigateBios(BiosScreen.FILE_FINDER) },
                        onOpenTwrpFinder = { viewModel.navigateBios(BiosScreen.TWRP_FINDER) },
                        onOpenRescueKit = { viewModel.navigateBios(BiosScreen.RESCUE_KIT) },
                        onOpenPartitionVault = { viewModel.navigateBios(BiosScreen.PARTITION_VAULT) },
                        onOpenPreFlashHealth = { viewModel.navigateBios(BiosScreen.PRE_FLASH_HEALTH) },
                        onOpenEmergencyKit = { viewModel.navigateBios(BiosScreen.EMERGENCY_KIT) },
                        onOpenBootloopStopper = { viewModel.navigateBios(BiosScreen.BOOTLOOP_STOPPER) },
                        onOpenKernelInspector = { viewModel.navigateBios(BiosScreen.KERNEL_INSPECTOR) },
                        onOpenDebloater = { viewModel.navigateBios(BiosScreen.DEBLOATER) },
                        onOpenPropTweaker = { viewModel.navigateBios(BiosScreen.PROP_TWEAKER) },
                        onOpenLogViewer = { viewModel.navigateBios(BiosScreen.LOG_VIEWER) },
                        onOpenSuConflictDoctor = { viewModel.navigateBios(BiosScreen.SU_CONFLICT_DOCTOR) },
                        onOpenApiCompat = { viewModel.navigateBios(BiosScreen.API_COMPAT) },
                        onOpenSystemSnapshot = { viewModel.navigateBios(BiosScreen.SYSTEM_SNAPSHOT) },
                        onOpenAppAuditor = { viewModel.navigateBios(BiosScreen.APP_AUDITOR) },
                        onOpenFileManager = { viewModel.navigateBios(BiosScreen.FILE_MANAGER) }
                    )
                    BiosScreen.FILE_FINDER -> BiosLineageFinderScreen(
                        state = state,
                        onSearchLineage = viewModel::runLineageWebLookup,
                        onPickImageFile = onPickImageFile,
                        onCopyCommand = viewModel::copyCommand,
                        onOpenUrl = viewModel::openExternalUrl
                    )
                    BiosScreen.TWRP_FINDER -> BiosTwrpFinderScreen(
                        state = state,
                        onSearchTwrp = viewModel::runTwrpWebLookup,
                        onCopyCommand = viewModel::copyCommand,
                        onOpenUrl = viewModel::openExternalUrl
                    )
                    BiosScreen.RESCUE_KIT -> BiosRescueKitScreen(
                        state = state,
                        onCopyCommand = viewModel::copyCommand,
                        onOpenUrl = viewModel::openExternalUrl
                    )
                    BiosScreen.PARTITION_VAULT -> BiosPartitionVaultScreen(
                        state = state,
                        onCheckRoot = viewModel::checkRootAccess,
                        onScanVault = viewModel::scanPartitionVault,
                        onDumpPartition = viewModel::dumpSinglePartition,
                        onDumpRecommended = viewModel::dumpRecommendedPartitions,
                        onVerifyBackup = viewModel::verifyVaultBackup,
                        onDeleteBackup = viewModel::deleteVaultBackup,
                        onCopyCommand = viewModel::copyCommand
                    )
                    BiosScreen.PRE_FLASH_HEALTH -> BiosPreFlashHealthScreen(
                        onCopyCommand = viewModel::copyCommand
                    )
                    BiosScreen.EMERGENCY_KIT -> BiosEmergencyKitScreen(
                        state = state,
                        onCopyCommand = viewModel::copyCommand
                    )
                    BiosScreen.BOOTLOOP_STOPPER -> BiosBootloopStopperScreen(
                        state = state,
                        onInstallHooks = viewModel::installBootloopStopper,
                        onInspectStatus = viewModel::inspectBootloopStopper,
                        onResetCounter = viewModel::resetBootloopStopperCounter,
                        onUninstallHooks = viewModel::uninstallBootloopStopper,
                        onOpenFastbootGuide = { viewModel.navigateBios(BiosScreen.GUIDE_LIST) },
                        onCopyCommand = viewModel::copyCommand
                    )
                    BiosScreen.KERNEL_INSPECTOR -> BiosKernelInspectorScreen(
                        state = state,
                        onCheckRoot = viewModel::checkRootAccess,
                        onCopyText = viewModel::copyCommand
                    )
                    BiosScreen.DEBLOATER -> BiosDebloaterScreen(
                        state = state,
                        onCheckRoot = viewModel::checkRootAccess
                    )
                    BiosScreen.PROP_TWEAKER -> BiosPropTweakerScreen(
                        state = state,
                        onCheckRoot = viewModel::checkRootAccess,
                        onCopyText = viewModel::copyCommand
                    )
                    BiosScreen.LOG_VIEWER -> BiosLogViewerScreen(state = state)
                    BiosScreen.SU_CONFLICT_DOCTOR -> BiosSuConflictDoctorScreen(
                        state = state,
                        onCopyText = viewModel::copyCommand
                    )
                    BiosScreen.API_COMPAT -> BiosApiCompatScreen(
                        state = state,
                        onSetApiCapOverride = viewModel::setApiCapOverride
                    )
                    BiosScreen.SYSTEM_SNAPSHOT -> BiosSystemSnapshotScreen(
                        state = state,
                        onCopyText = viewModel::copyCommand
                    )
                    BiosScreen.APP_AUDITOR -> BiosAppAuditorScreen(
                        state = state,
                        onCopyText = viewModel::copyCommand,
                        onRevokeSu = viewModel::updateSuperuserPolicy
                    )
                    BiosScreen.FILE_MANAGER -> BiosFileManagerScreen(
                        state = state,
                        onRefreshShizuku = viewModel::refreshShizukuStatus,
                        onRequestShizuku = viewModel::requestShizukuPermission,
                        onCopyText = viewModel::copyCommand,
                        onUpdateTabs = viewModel::updateFileManagerTabs,
                        onMarkEncryptionWarningSeen = viewModel::markEncryptionWarningSeen
                    )
                    BiosScreen.GAME_BOOSTER -> {
                        androidx.compose.runtime.LaunchedEffect(Unit) {
                            if (!state.gameBooster.appsLoaded) viewModel.loadGameBoosterApps()
                            viewModel.refreshGameBoosterTemp()
                        }
                        BiosGameBoosterScreen(
                            state = state,
                            onRefreshApps = viewModel::loadGameBoosterApps,
                            onRefreshTemp = viewModel::refreshGameBoosterTemp,
                            onSaveProfile = viewModel::saveGameProfile,
                            onBoostAndLaunch = viewModel::boostAndLaunchGame,
                            onUndoAllBoosts = { viewModel.undoAllBoosts() },
                            onClearLogs = viewModel::clearBoostLogs
                        )
                    }
                    BiosScreen.BACKUP_SYSTEM -> BiosBackupScreen(
                        state = state,
                        onExportBackup = viewModel::exportBackup,
                        onImportBackup = onPickBackupZip
                    )
                    BiosScreen.SAFEGUARD_SETTINGS -> BiosSafeguardSettingsScreen(
                        state = state,
                        onSetSafeguardEnabled = viewModel::setRootModeSafeguardEnabled,
                        onSetMakeEasier = viewModel::setMakeSafeguardEasier
                    )
                    BiosScreen.UNNECESSARY_LAB -> BiosUnnecessaryLabScreen(
                        state = state,
                        onSelectPalette = viewModel::setBiosPaletteMode,
                        onToggleScanlines = viewModel::toggleBiosScanlines,
                        onRunBench = viewModel::runCpuHashBench,
                        onUnlockDevFlag = viewModel::unlockDevFlag,
                        onLockDevFlag = viewModel::lockDevFlag,
                        onCopyText = viewModel::copyCommand,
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
                        )
                    )
                    BiosScreen.REMOTE_CONTROL -> BiosRemoteControlScreen(
                        remote = state.remoteControl,
                        callbacks = com.example.ui.screens.material.RemoteControlCallbacks(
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
                        onOpenAdbTerminal = { viewModel.navigateBios(BiosScreen.ADB_TERMINAL) }
                    )
                    BiosScreen.ADB_TERMINAL -> BiosAdbTerminalScreen(
                        adbState = state.adbTerminal,
                        callbacks = com.example.ui.screens.material.AdbTerminalCallbacks(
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
                        )
                    )
                    BiosScreen.BENCHMARKS -> BiosBenchmarksScreen(
                        state = state,
                        execPrivileged = viewModel::readPrivilegedThermalsSync
                    )
                    BiosScreen.DEVICE_INFO -> BiosDeviceInfoScreen(
                        state = state,
                        onRefresh = viewModel::refreshDeviceInfo
                    )
                    BiosScreen.GUIDE_LIST -> BiosGuideListScreen(
                        state = state,
                        onSelectEngine = viewModel::selectRootEngine,
                        onSearchGuideWeb = viewModel::runGuideWebLookup,
                        onOpenUrl = viewModel::openExternalUrl,
                        onOpenStep = viewModel::openBiosStepDetail
                    )
                    BiosScreen.GUIDE_DETAIL -> BiosGuideDetailScreen(
                        state = state,
                        onToggleComplete = viewModel::toggleStepCompleted,
                        onCopyCommand = viewModel::copyCommand,
                        onNavigatePrevNext = viewModel::openBiosStepDetail
                    )
                    BiosScreen.COMMANDS -> BiosCommandsScreen(
                        state = state,
                        onSelectCategory = viewModel::setCommandCategory,
                        onCopyCommand = viewModel::copyCommand
                    )
                    BiosScreen.PARTITION_MAP -> BiosPartitionMapScreen(state = state)
                    BiosScreen.SAFETY -> BiosSafetyScreen(
                        state = state,
                        onToggleLegacySu = viewModel::toggleLegacySu
                    )
                    BiosScreen.TROUBLESHOOT -> BiosTroubleshootScreen(state = state)
                }

                // Authentic DOS-style Snackbar toast
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) { data ->
                    Snackbar(
                        containerColor = AwardBiosColors.VgaRedBar,
                        contentColor = AwardBiosColors.VgaYellow,
                        modifier = Modifier.border(1.dp, AwardBiosColors.VgaYellow)
                    ) {
                        Text(
                            text = ">> ${data.visuals.message}",
                            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                            color = AwardBiosColors.VgaYellow
                        )
                    }
                }
            }

            // Classic Function-Key Footer Bar (handles navigationBar inset cleanly)
            BiosFunctionKeyBar(
                canGoBack = canGoBack,
                onBack = { viewModel.navigateBiosBack() },
                onHelp = { viewModel.setBiosHelpVisible(!state.showBiosHelpDialog) },
                onSwitchToMaterial = { viewModel.setDesignMode(UiDesignMode.MATERIAL3) },
                onMoveUp = if (state.activeBiosScreen == BiosScreen.MAIN_MENU) {
                    { viewModel.stepBiosSelection(-1) }
                } else null,
                onMoveDown = if (state.activeBiosScreen == BiosScreen.MAIN_MENU) {
                    { viewModel.stepBiosSelection(1) }
                } else null
            )
        }

        // F1 General Help Dialog Box
        if (state.showBiosHelpDialog) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(AwardBiosColors.VgaBlack.copy(alpha = 0.55f))
                    .clickable { viewModel.setBiosHelpVisible(false) }
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                BiosFrameBox(
                    title = "GENERAL HELP (F1)",
                    borderColor = AwardBiosColors.VgaYellow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = false) {}
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Welcome to Rooting Maestro in Award Modular BIOS Setup style.",
                            style = BiosTextStyles.Body,
                            color = AwardBiosColors.VgaWhite
                        )
                        BiosDoubleDivider(color = AwardBiosColors.VgaYellow)
                        Text(
                            text = "ESC   : Return to previous menu\n" +
                                "▲▼    : Highlight main menu item\n" +
                                "F1    : Toggle this General Help box\n" +
                                "F10   : Switch UI to Material 3",
                            style = BiosTextStyles.Command,
                            color = AwardBiosColors.VgaCyan
                        )
                        Text(
                            text = "NOTE: Live su & GitHub Module Store enabled. Root actions require an already-rooted device (Magisk/KernelSU/APatch).",
                            style = BiosTextStyles.BodyCompact,
                            color = AwardBiosColors.VgaLightGray
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .border(1.dp, AwardBiosColors.VgaYellow)
                                .background(AwardBiosColors.VgaRedBar)
                                .clickable { viewModel.setBiosHelpVisible(false) }
                                .testTag("bios_close_help_button"),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "[ OK / PRESS ESC ]",
                                style = BiosTextStyles.Command.copy(fontWeight = FontWeight.Bold),
                                color = AwardBiosColors.VgaYellow
                            )
                        }
                    }
                }
            }
        }

        // Optional experimental CRT Phosphor tint (controlled from Unnecessary Features Lab)
        if (state.biosPaletteMode != BiosPaletteMode.CLASSIC_BLUE) {
            val tintColor = when (state.biosPaletteMode) {
                BiosPaletteMode.PHOSPHOR_GREEN -> Color(0xFF10B981).copy(alpha = 0.24f)
                BiosPaletteMode.AMBER_CRT -> Color(0xFFF59E0B).copy(alpha = 0.26f)
                BiosPaletteMode.CLASSIC_BLUE -> Color.Transparent
            }
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(color = tintColor, style = Fill, blendMode = BlendMode.Color)
            }
        }

        // Subtle CRT Scanlines Overlay
        if (state.biosScanlinesEnabled) {
            BiosCrtOverlay()
        }
    }
}
