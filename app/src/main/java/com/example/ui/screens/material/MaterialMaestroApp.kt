package com.example.ui.screens.material

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Store
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.LifeSaverSection
import com.example.data.model.MaterialTab
import com.example.data.model.TechnicianSection
import com.example.data.model.UiDesignMode
import com.example.ui.theme.AwardBiosColors
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.MaestroUiState
import com.example.ui.viewmodel.MaestroViewModel

private data class NavTabSpec(
    val tab: MaterialTab,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val materialTabs = listOf(
    NavTabSpec(MaterialTab.HOME, Icons.Filled.Home, Icons.Outlined.Home),
    NavTabSpec(MaterialTab.ROOT, Icons.Filled.AdminPanelSettings, Icons.Outlined.AdminPanelSettings),
    NavTabSpec(MaterialTab.SUPERUSER, Icons.Filled.Security, Icons.Outlined.Security),
    NavTabSpec(MaterialTab.FINDER, Icons.Filled.AutoFixHigh, Icons.Outlined.AutoFixHigh),
    NavTabSpec(MaterialTab.GUIDE, Icons.AutoMirrored.Filled.MenuBook, Icons.AutoMirrored.Outlined.MenuBook)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MaterialMaestroApp(
    state: MaestroUiState,
    viewModel: MaestroViewModel,
    snackbarHostState: SnackbarHostState,
    onPickImageFile: () -> Unit,
    onPickModuleZip: () -> Unit,
    onPickBackupZip: () -> Unit = {},
    onPickBackupToVerify: () -> Unit = {},
    onPickModuleToInspect: () -> Unit = {}
) {
    val adbTerminalCallbacks = AdbTerminalCallbacks(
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
    // Allow hardware Back to pop out of Technician / Life Saver sub-screens, then return to Home tab
    BackHandler(
        enabled = state.gameBoosterOpen || state.activeTechnicianSection != null || state.activeMaterialTab != MaterialTab.HOME
    ) {
        if (state.activeMaterialTab == MaterialTab.HOME && state.gameBoosterOpen) {
            viewModel.closeGameBooster()
        } else if (state.activeMaterialTab == MaterialTab.HOME && state.activeTechnicianSection != null) {
            viewModel.selectTechnicianSection(null)
        } else if (state.activeMaterialTab == MaterialTab.FINDER && state.lifeSaverSection != LifeSaverSection.MENU) {
            viewModel.selectLifeSaverSection(LifeSaverSection.MENU)
        } else {
            viewModel.selectMaterialTab(MaterialTab.HOME)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp
        val isShortLandscape = maxHeight < 520.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground
                    ),
                    navigationIcon = {
                        if (state.activeMaterialTab == MaterialTab.HOME && (state.gameBoosterOpen || state.activeTechnicianSection != null)) {
                            IconButton(
                                onClick = {
                                    if (state.gameBoosterOpen) viewModel.closeGameBooster()
                                    else viewModel.selectTechnicianSection(null)
                                },
                                modifier = Modifier.testTag("technician_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back to Home dashboard"
                                )
                            }
                        }
                    },
                    title = {
                        Text(
                            text = when (state.activeMaterialTab) {
                                MaterialTab.HOME -> when {
                                    state.gameBoosterOpen -> "Game Booster"
                                    else -> state.activeTechnicianSection?.title ?: "Rooting Maestro"
                                }
                                MaterialTab.ROOT -> "Root Manager"
                                MaterialTab.SUPERUSER -> "Superuser"
                                MaterialTab.MODULES -> "Module Store"
                                MaterialTab.FINDER -> when (state.lifeSaverSection) {
                                    LifeSaverSection.MENU -> "Life Saver"
                                    LifeSaverSection.LINEAGE_FINDER -> "LineageOS Finder"
                                    LifeSaverSection.TWRP_FINDER -> "TWRP Finder"
                                    LifeSaverSection.RESCUE_KIT -> "Rescue Kit"
                                    LifeSaverSection.PARTITION_VAULT -> "Partition Vault"
                                    LifeSaverSection.PRE_FLASH_HEALTH -> "Pre-Flash Health"
                                    LifeSaverSection.EMERGENCY_KIT -> "Safe-Mode Kit"
                                    LifeSaverSection.BOOTLOOP_STOPPER -> "Bootloop Stopper"
                                    LifeSaverSection.KERNEL_INSPECTOR -> "Kernel & SELinux"
                                    LifeSaverSection.DEBLOATER -> "Root Debloater"
                                    LifeSaverSection.PROP_TWEAKER -> "Prop Tweaker"
                                    LifeSaverSection.LOG_VIEWER -> "Log Viewer"
                                    LifeSaverSection.SU_CONFLICT_DOCTOR -> "SU Conflict Doctor"
                                    LifeSaverSection.API_COMPAT -> "API Compatibility"
                                    LifeSaverSection.SYSTEM_SNAPSHOT -> "System Snapshots"
                                    LifeSaverSection.APP_AUDITOR -> "App Auditor"
                                    LifeSaverSection.FILE_MANAGER -> "File Manager"
                                }
                                MaterialTab.GUIDE -> "Systemless Guide"
                                MaterialTab.LAB -> "Unnecessary Features"
                                MaterialTab.REMOTE -> "Remote Control"
                                MaterialTab.HELP -> "Safety & Settings"
                            },
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    actions = {
                        IconButton(
                            onClick = { viewModel.selectMaterialTab(MaterialTab.MODULES) },
                            modifier = Modifier.testTag("topbar_open_store")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Store,
                                contentDescription = "Open Module Store",
                                tint = if (state.activeMaterialTab == MaterialTab.MODULES)
                                    MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { viewModel.selectMaterialTab(MaterialTab.REMOTE) },
                            modifier = Modifier.testTag("topbar_open_remote")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Devices,
                                contentDescription = "Open Remote Control",
                                tint = if (state.activeMaterialTab == MaterialTab.REMOTE)
                                    MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { viewModel.selectMaterialTab(MaterialTab.LAB) },
                            modifier = Modifier.testTag("topbar_open_lab")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Science,
                                contentDescription = "Open Unnecessary Features Lab",
                                tint = if (state.activeMaterialTab == MaterialTab.LAB)
                                    MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { viewModel.selectMaterialTab(MaterialTab.HELP) },
                            modifier = Modifier.testTag("topbar_open_help")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Shield,
                                contentDescription = "Open Safety & Settings",
                                tint = if (state.activeMaterialTab == MaterialTab.HELP)
                                    MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        // Instant retro BIOS switcher pill in top bar
                        Surface(
                            onClick = { viewModel.setDesignMode(UiDesignMode.AWARD_BIOS) },
                            shape = RoundedCornerShape(10.dp),
                            color = AwardBiosColors.VgaBlue,
                            border = BorderStroke(1.dp, AwardBiosColors.VgaYellow.copy(alpha = 0.85f)),
                            modifier = Modifier
                                .padding(end = 10.dp)
                                .testTag("topbar_switch_to_bios")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Computer,
                                    contentDescription = "Switch to Award BIOS style",
                                    tint = AwardBiosColors.VgaYellow,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = "BIOS",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = AwardBiosColors.VgaYellow
                                )
                            }
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                        materialTabs.forEach { spec ->
                            val selected = state.activeMaterialTab == spec.tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    if (spec.tab == MaterialTab.HOME) {
                                        viewModel.closeGameBooster()
                                        viewModel.selectTechnicianSection(null)
                                    }
                                    viewModel.selectMaterialTab(spec.tab)
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) spec.selectedIcon else spec.unselectedIcon,
                                        contentDescription = spec.tab.label
                                    )
                                },
                                label = { Text(spec.tab.label, maxLines = 1) },
                                modifier = Modifier.testTag("nav_tab_${spec.tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState())
                                .padding(vertical = if (isShortLandscape) 2.dp else 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(if (isShortLandscape) 0.dp else 2.dp)
                        ) {
                            materialTabs.forEach { spec ->
                                val selected = state.activeMaterialTab == spec.tab &&
                                    !(spec.tab == MaterialTab.HOME && state.activeTechnicianSection != null)
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = {
                                        if (spec.tab == MaterialTab.HOME) {
                                            viewModel.closeGameBooster()
                                            viewModel.selectTechnicianSection(null)
                                        }
                                        viewModel.selectMaterialTab(spec.tab)
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) spec.selectedIcon else spec.unselectedIcon,
                                            contentDescription = spec.tab.label
                                        )
                                    },
                                    label = { Text(spec.tab.label, maxLines = 1) },
                                    alwaysShowLabel = true,
                                    modifier = Modifier.testTag("rail_tab_${spec.tab.name.lowercase()}")
                                )
                            }
                            val toolkitSelected = state.activeMaterialTab == MaterialTab.HOME &&
                                state.activeTechnicianSection != null
                            NavigationRailItem(
                                selected = toolkitSelected,
                                onClick = {
                                    viewModel.selectMaterialTab(MaterialTab.HOME)
                                    viewModel.selectTechnicianSection(TechnicianSection.TECHNICIAN_REPORT)
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (toolkitSelected) Icons.Filled.Build else Icons.Outlined.Build,
                                        contentDescription = "Technician Toolkit"
                                    )
                                },
                                label = { Text("Toolkit", maxLines = 1) },
                                alwaysShowLabel = true,
                                modifier = Modifier.testTag("rail_tab_toolkit")
                            )
                        }
                    }
                }
                Box(modifier = Modifier.weight(1f)) {
                    Crossfade(
                        targetState = state.activeMaterialTab,
                        label = "material_tab_crossfade"
                    ) { tab ->
                        when (tab) {
                            MaterialTab.HOME -> if (state.gameBoosterOpen) {
                                MaterialGameBoosterScreen(
                                    state = state,
                                    onRefreshApps = viewModel::loadGameBoosterApps,
                                    onRefreshTemp = viewModel::refreshGameBoosterTemp,
                                    onSaveProfile = viewModel::saveGameProfile,
                                    onBoostAndLaunch = viewModel::boostAndLaunchGame,
                                    onLaunchOnly = viewModel::launchGameOnly,
                                    onUndoAllBoosts = { viewModel.undoAllBoosts() },
                                    onClearLogs = viewModel::clearBoostLogs,
                                    onUpdateSettings = viewModel::updateGameBoosterSettings,
                                    onRequestPermission = viewModel::openGameBoosterPermissionSettings,
                                    onInstallShizuku = viewModel::openShizukuPlayStore,
                                    onClearCache = viewModel::clearGameBoosterCache,
                                    onOpenAppInfo = viewModel::openAppInfoSettings,
                                    onStopHud = viewModel::stopGameBoosterHud
                                )
                            } else when (state.activeTechnicianSection) {
                                null -> MaterialDashboardScreen(
                                    state = state,
                                    onSelectDesignMode = viewModel::setDesignMode,
                                    onNavigateTab = viewModel::selectMaterialTab,
                                    onOpenStep = viewModel::openGuideStepInMaterial,
                                    onCopyText = viewModel::copyCommand,
                                    onRunShellCommand = viewModel::runShellCommand,
                                    onSelectShellBackend = viewModel::setShellBackend,
                                    onToggleShellAsRoot = viewModel::setShellRunAsRoot,
                                    onClearShellHistory = viewModel::clearShellHistory,
                                    onVerifyShellSession = viewModel::verifyShellSessionPrivilege,
                                    onRunTerminalCommand = viewModel::runTerminalCommand,
                                    onStopTerminalCommand = viewModel::stopTerminalCommand,
                                    onClearTerminal = viewModel::clearTerminal,
                                    onResetTerminal = viewModel::resetTerminalSession,
                                    onOpenTechnicianSection = viewModel::selectTechnicianSection,
                                    onOpenGameBooster = viewModel::openGameBooster,
                                    adbTerminalCallbacks = adbTerminalCallbacks
                                )
                                TechnicianSection.TECHNICIAN_REPORT -> MaterialTechnicianReportScreen(
                                    state = state,
                                    onCopyText = viewModel::copyCommand,
                                    onShowMessage = viewModel::showMessage
                                )
                                TechnicianSection.BATTERY_DIAGNOSTICS -> MaterialBatteryDiagnosticsScreen()
                                TechnicianSection.CPU_GPU_MONITOR -> MaterialCpuGpuMonitorScreen()
                                TechnicianSection.DISPLAY_DIAGNOSTICS -> MaterialDisplayDiagnosticsScreen()
                                TechnicianSection.USB_PERIPHERALS -> MaterialUsbPeripheralsScreen()
                                TechnicianSection.THERMAL_DIAGNOSTICS -> MaterialThermalDiagnosticsScreen()
                                TechnicianSection.SYSTEM_PROPERTIES -> MaterialSystemPropertiesScreen(
                                    state = state,
                                    onCopyText = viewModel::copyCommand,
                                    onShowMessage = viewModel::showMessage,
                                    onRunShizukuProp = viewModel::executeShizukuReadOnly
                                )
                                TechnicianSection.PERMISSION_AUDITOR -> MaterialPermissionAuditorScreen()
                                TechnicianSection.WIFI_DIAGNOSTICS -> MaterialWifiDiagnosticsScreen()
                                TechnicianSection.BENCHMARKS -> MaterialBenchmarksScreen(
                                    state = state,
                                    onShowMessage = viewModel::showMessage,
                                    execPrivileged = viewModel::readPrivilegedThermalsSync
                                )
                                TechnicianSection.DEVICE_HEALTH -> MaterialDeviceHealthScreen()
                                TechnicianSection.LOG_ANALYZER -> MaterialLogAnalyzerScreen(
                                    state = state,
                                    onShowMessage = viewModel::showMessage
                                )
                                TechnicianSection.STORAGE_ANALYZER -> MaterialStorageAnalyzerScreen()
                                TechnicianSection.NETWORK_DIAGNOSTICS -> MaterialNetworkDiagnosticsScreen()
                                TechnicianSection.APP_INSPECTOR -> MaterialAppInspectorScreen()
                                TechnicianSection.SENSOR_DIAGNOSTICS -> MaterialSensorDiagnosticsScreen()
                                TechnicianSection.COMPATIBILITY_CHECKER -> MaterialCompatibilityCheckerScreen(
                                    state = state,
                                    onOpenUrl = { url -> viewModel.openExternalUrl(url) }
                                )
                            }
                            MaterialTab.ROOT -> MaterialRootManagerScreen(
                                state = state,
                                onCheckRoot = viewModel::checkRootAccess,
                                onRefreshModules = viewModel::refreshInstalledModules,
                                onToggleModuleDisabled = viewModel::toggleInstalledModuleDisabled,
                                onToggleModuleRemoval = viewModel::toggleInstalledModuleRemoval,
                                onDeleteModuleNow = viewModel::deleteInstalledModuleNow,
                                onSelectModuleRootDir = viewModel::selectModuleRootDir,
                                onSetModuleFilterMode = viewModel::setModuleFilterMode,
                                onSetModuleSearchQuery = viewModel::setInstalledModuleSearchQuery,
                                onRunBulkModuleAction = viewModel::runBulkModuleAction,
                                onRunShellCommand = viewModel::runShellCommand,
                                onToggleShellAsRoot = viewModel::setShellRunAsRoot,
                                onToggleLegacySu = viewModel::toggleLegacySu,
                                onClearShellHistory = viewModel::clearShellHistory,
                                onPowerAction = viewModel::executePowerAction,
                                onUnroot = viewModel::requestUnroot,
                                onClearUnrootOutput = viewModel::clearUnrootOutput,
                                onBootstrapMaestroSu = viewModel::bootstrapMaestroSu,
                                onCopyMaestroAsset = viewModel::copyMaestroAsset,
                                onSetMaestroUidPolicy = viewModel::setMaestroUidPolicy,
                                onOpenReinstallMaestro = viewModel::openReinstallMaestroDialog,
                                onPickModuleZip = onPickModuleZip,
                                onInstallInspectedZip = viewModel::installInspectedModuleZip,
                                onClearZipState = viewModel::clearModuleZipState,
                                onOpenModuleStore = { viewModel.selectMaterialTab(MaterialTab.MODULES) },
                                onCopyText = viewModel::copyCommand,
                                onRefreshShizuku = viewModel::refreshShizukuStatus,
                                onRequestShizuku = viewModel::requestShizukuPermission,
                                onOpenShizukuApp = viewModel::openShizukuApp,
                                onOpenFileManager = viewModel::openFileManagerInMaterial,
                                onSelectShellBackend = viewModel::setShellBackend
                            )
                            MaterialTab.SUPERUSER -> MaterialSuperuserScreen(
                                state = state,
                                onRefresh = viewModel::refreshSuperuserData,
                                onTakeOverSu = viewModel::bootstrapMaestroSu,
                                onRestoreMagiskSu = viewModel::restoreMagiskSu,
                                onCheckRoot = viewModel::checkRootAccess,
                                onUpdatePolicy = viewModel::updateSuperuserPolicy,
                                onClearLogs = viewModel::clearSuperuserLogs,
                                onOpenReinstallMaestro = viewModel::openReinstallMaestroDialog
                            )
                            MaterialTab.MODULES -> MaterialModuleStoreScreen(
                                state = state,
                                onQueryChange = viewModel::setModuleSearchQuery,
                                onSearch = { viewModel.loadModuleStore() },
                                onSelectCategory = viewModel::selectModuleCategory,
                                onRefresh = { viewModel.loadModuleStore(forceRefresh = true) },
                                onDownloadModule = viewModel::downloadModuleZip,
                                onCopyUrl = viewModel::copyCommand,
                                onOpenUrl = viewModel::openExternalUrl,
                                onPickLocalZip = {
                                    viewModel.selectMaterialTab(MaterialTab.ROOT)
                                    onPickModuleZip()
                                }
                            )
                            MaterialTab.FINDER -> MaterialFinderScreen(
                                state = state,
                                onSelectSection = viewModel::selectLifeSaverSection,
                                onSelectEngine = viewModel::selectRootEngine,
                                onSearchLineageWeb = viewModel::runLineageWebLookup,
                                onSearchTwrpWeb = viewModel::runTwrpWebLookup,
                                onPickImageFile = onPickImageFile,
                                onClearInspection = viewModel::clearImageInspection,
                                onRefreshDevice = viewModel::refreshDeviceInfo,
                                onCopyCommand = viewModel::copyCommand,
                                onOpenUrl = viewModel::openExternalUrl,
                                onCheckRoot = viewModel::checkRootAccess,
                                onScanVault = viewModel::scanPartitionVault,
                                onDumpPartition = viewModel::dumpSinglePartition,
                                onDumpRecommended = viewModel::dumpRecommendedPartitions,
                                onVerifyBackup = viewModel::verifyVaultBackup,
                                onDeleteBackup = viewModel::deleteVaultBackup,
                                onInstallBootloopStopper = viewModel::installBootloopStopper,
                                onInspectBootloopStopper = viewModel::inspectBootloopStopper,
                                onResetBootloopStopper = viewModel::resetBootloopStopperCounter,
                                onUninstallBootloopStopper = viewModel::uninstallBootloopStopper,
                                onOpenFastbootGuide = { viewModel.selectMaterialTab(MaterialTab.GUIDE) },
                                onSetApiCapOverride = viewModel::setApiCapOverride,
                                onRevokeSuPolicy = viewModel::updateSuperuserPolicy,
                                onRefreshShizuku = viewModel::refreshShizukuStatus,
                                onRequestShizuku = viewModel::requestShizukuPermission,
                                onUpdateFileManagerTabs = viewModel::updateFileManagerTabs,
                                onMarkEncryptionWarningSeen = viewModel::markEncryptionWarningSeen
                            )
                            MaterialTab.GUIDE -> MaterialGuideScreen(
                                state = state,
                                onSelectEngine = viewModel::selectRootEngine,
                                onSearchGuideWeb = viewModel::runGuideWebLookup,
                                onRefreshDevice = viewModel::refreshDeviceInfo,
                                onOpenUrl = viewModel::openExternalUrl,
                                onToggleExpand = viewModel::toggleExpandedStep,
                                onToggleComplete = viewModel::toggleStepCompleted,
                                onCopyCommand = viewModel::copyCommand,
                                onResetProgress = viewModel::resetProgress
                            )
                            MaterialTab.LAB -> MaterialLabScreen(
                                state = state,
                                onSelectBiosPalette = viewModel::setBiosPaletteMode,
                                onToggleScanlines = viewModel::toggleBiosScanlines,
                                onRunCpuBench = viewModel::runCpuHashBench,
                                onUnlockDevFlag = viewModel::unlockDevFlag,
                                onLockDevFlag = viewModel::lockDevFlag,
                                onCopyText = viewModel::copyCommand,
                                labV14Callbacks = SecretLabV14Callbacks(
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
                            MaterialTab.REMOTE -> MaterialRemoteControlScreen(
                                remote = state.remoteControl,
                                callbacks = RemoteControlCallbacks(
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
                                adbTerminalState = state.adbTerminal,
                                adbTerminalCallbacks = adbTerminalCallbacks
                            )
                            MaterialTab.HELP -> MaterialHelpScreen(
                                state = state,
                                onSelectDesignMode = viewModel::setDesignMode,
                                onSelectDarkPref = viewModel::setDarkPref,
                                onSelectUserRole = viewModel::setUserRole,
                                onToggleBiosScanlines = viewModel::toggleBiosScanlines,
                                onToggleLegacySu = viewModel::toggleLegacySu,
                                onResetProgress = viewModel::resetProgress,
                                onExportBackup = viewModel::exportBackup,
                                onImportBackup = onPickBackupZip,
                                onViewLastRestoreReport = {
                                    // Show dialog for the latest restore report if present
                                    state.backupState.lastRestoreResult?.let {
                                        viewModel.reopenRestoreResultDialog()
                                    }
                                },
                                onDismissRestoreReport = viewModel::dismissRestoreResultDialog,
                                onSetRootSafeguardEnabled = viewModel::setRootModeSafeguardEnabled,
                                onSetMakeSafeguardEasier = viewModel::setMakeSafeguardEasier
                            )
                        }
                    }
                }
            }
        }
    }

    if (state.backupState.showRestoreResultDialog && state.backupState.lastRestoreResult != null) {
        RestoreCheckResultDialog(
            result = state.backupState.lastRestoreResult,
            onDismiss = viewModel::dismissRestoreResultDialog
        )
    }

    if (state.showReinstallMaestroDialog) {
        ReinstallMaestroSuDialog(
            state = state,
            onDismiss = viewModel::dismissReinstallMaestroDialog,
            onFetchAndInstall = viewModel::reinstallMaestroSuFromGitHub,
            onInstallBundled = viewModel::bootstrapMaestroSu,
            onCheckRoot = viewModel::checkRootAccess
        )
    }
}
