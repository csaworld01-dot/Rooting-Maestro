package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AdbTerminalUiState
import com.example.data.model.BackupBundle
import com.example.data.model.BackupChecklistPayload
import com.example.data.model.BackupFileManagerPayload
import com.example.data.model.BackupManifest
import com.example.data.model.BackupRestoreResult
import com.example.data.model.BackupScope
import com.example.data.model.BackupSecretLabPayload
import com.example.data.model.BackupSettingsPayload
import com.example.data.model.BackupSuPolicyEntry
import com.example.data.model.BackupUiState
import com.example.data.model.BiosPaletteMode
import com.example.data.model.BiosScreen
import com.example.data.model.CommandCategory
import com.example.data.model.CommandSnippet
import com.example.data.model.BoostLogEntry
import com.example.data.model.BoostRestoreSnapshot
import com.example.data.model.CpuBenchResult
import com.example.data.model.DeviceReadinessReport
import com.example.data.model.ExactFlashMatch
import com.example.data.model.GameBoostProfile
import com.example.data.model.GameBoosterUiState
import com.example.data.model.GameProfileConfig
import com.example.data.model.GuideStep
import com.example.data.model.GuideWebMatchResult
import com.example.data.model.ImageAnalysisState
import com.example.data.model.InstalledBoostApp
import com.example.data.model.ThermalGuardDecision
import com.example.data.model.InstalledModule
import com.example.data.model.LifeSaverSection
import com.example.data.model.LineageWebLookupResult
import com.example.data.model.MaestroSuBundleInfo
import com.example.data.model.MaestroSuHealthReport
import com.example.data.model.MaestroSuPolicyEntry
import com.example.data.model.MaterialDarkPref
import com.example.data.model.MaterialTab
import com.example.data.model.ModuleBulkAction
import com.example.data.model.ModuleFilterMode
import com.example.data.model.ModuleStoreCategory
import com.example.data.model.ModuleStoreLoadState
import com.example.data.model.ModuleZipState
import com.example.data.model.PartitionBackupEntry
import com.example.data.model.PartitionBlockEntry
import com.example.data.model.PartitionInfo
import com.example.data.model.PartitionVaultState
import com.example.data.model.PowerAction
import com.example.data.model.RootAccessState
import com.example.data.model.RootEngine
import com.example.data.model.RootStatusLevel
import com.example.data.model.RootWebLookupResult
import com.example.data.model.SafetyNotice
import com.example.data.model.RemoteControlUiState
import com.example.data.model.RemoteOperationScope
import com.example.data.model.SecretLabState
import com.example.data.model.SecretLabToolId
import com.example.data.model.ShellHistoryEntry
import com.example.data.model.StoreModuleItem
import com.example.data.model.SuPolicyDecision
import com.example.data.model.SuperuserAppPolicy
import com.example.data.model.SuperuserRequestLog
import com.example.data.model.TroubleshootingItem
import com.example.data.model.TwrpWebLookupResult
import com.example.data.model.UiDesignMode
import com.example.data.model.WebLookupState
import com.example.data.preferences.MaestroPreferences
import com.example.data.repository.AndroidApiCompatEngine
import com.example.data.repository.ApiCompatProfile
import com.example.data.repository.BootImageAnalyzer
import com.example.data.repository.BootloopStopperConfig
import com.example.data.repository.BootloopStopperManager
import com.example.data.repository.BootloopStopperStatus
import com.example.data.repository.DeviceAwareGuideEngine
import com.example.data.repository.DeviceInfoProvider
import com.example.data.repository.ExactFileMatcher
import com.example.data.repository.GuideContentRepository
import com.example.data.repository.LineageLookupService
import com.example.data.repository.MaestroSuEngine
import com.example.data.repository.MaestroSuReleaseInstaller
import com.example.data.repository.ModuleStoreService
import com.example.data.model.ShellExecutionBackend
import com.example.data.model.ShizukuAccessState
import com.example.data.model.TechnicianSection
import com.example.data.model.UserRole
import com.example.data.model.VerifiedPrivilegeLevel
import com.example.data.model.VerifiedShellSession
import com.example.data.repository.FileManagerTabController
import com.example.data.repository.FileManagerTabsState
import com.example.data.repository.MaestroStorage
import com.example.data.repository.PartitionVaultManager
import com.example.data.repository.RootShellManager
import com.example.data.repository.ShizukuShellManager
import com.example.data.repository.EnvMutation
import com.example.data.repository.TerminalLine
import com.example.data.repository.TerminalLineKind
import com.example.data.repository.TerminalSessionEngine
import com.example.data.repository.GameBoosterEngine
import com.example.data.repository.RemoteDeviceManager
import com.example.data.repository.SecretLabManager
import com.example.data.repository.SurviveUninstallBackupEngine
import com.example.data.repository.TerminalSessionState
import com.example.data.repository.WebLookupService
import com.example.data.repository.runSuScriptCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.MessageDigest

data class MaestroUiState(
    val designMode: UiDesignMode = UiDesignMode.MATERIAL3,
    val darkPref: MaterialDarkPref = MaterialDarkPref.DARK,
    val selectedEngine: RootEngine = RootEngine.MAGISK,
    val biosPaletteMode: BiosPaletteMode = BiosPaletteMode.CLASSIC_BLUE,
    val biosScanlinesEnabled: Boolean = true,
    val activeMaterialTab: MaterialTab = MaterialTab.HOME,
    val expandedStepId: String? = "step_backup",
    val activeBiosScreen: BiosScreen = BiosScreen.MAIN_MENU,
    val selectedBiosMainIndex: Int = 0,
    val selectedBiosStepId: String = "step_backup",
    val showBiosHelpDialog: Boolean = false,
    val selectedCommandCategory: CommandCategory = CommandCategory.ALL,
    val commandSearchQuery: String = "",
    val showBookmarkedOnly: Boolean = false,
    val completedStepIds: Set<String> = emptySet(),
    val bookmarkedCommandIds: Set<String> = emptySet(),
    val steps: List<GuideStep> = GuideContentRepository.guideSteps,
    val commands: List<CommandSnippet> = GuideContentRepository.commandSnippets,
    val partitions: List<PartitionInfo> = GuideContentRepository.partitions,
    val safetyNotices: List<SafetyNotice> = GuideContentRepository.safetyNotices,
    val troubleshootingItems: List<TroubleshootingItem> = GuideContentRepository.troubleshootingItems,
    val deviceReport: DeviceReadinessReport? = null,
    val exactMatch: ExactFlashMatch? = null,
    val lifeSaverSection: LifeSaverSection = LifeSaverSection.MENU,
    val lineageWebLookup: WebLookupState<LineageWebLookupResult> = WebLookupState.Idle,
    val rootWebLookup: WebLookupState<RootWebLookupResult> = WebLookupState.Idle,
    val twrpWebLookup: WebLookupState<TwrpWebLookupResult> = WebLookupState.Idle,
    val guideWebLookup: WebLookupState<GuideWebMatchResult> = WebLookupState.Idle,
    val imageAnalysisState: ImageAnalysisState = ImageAnalysisState.Idle,
    val benchRunning: Boolean = false,
    val benchResult: CpuBenchResult? = null,
    val devFlagUnlocked: Boolean = false,
    val legacySuEnabled: Boolean = false,
    val apiCapOverride: Int = 0,
    val statusBannerText: String? = null,
    // Root Manager state
    val rootAccess: RootAccessState = RootAccessState(),
    val installedModules: List<InstalledModule> = emptyList(),
    val modulesLoading: Boolean = false,
    val modulesError: String? = null,
    val selectedModuleRootDir: String? = null,
    val moduleFilterMode: ModuleFilterMode = ModuleFilterMode.ALL,
    val moduleSearchQuery: String = "",
    val moduleBulkBusy: Boolean = false,
    val shellHistory: List<ShellHistoryEntry> = emptyList(),
    val shellRunning: Boolean = false,
    val shellRunAsRoot: Boolean = true,
    val shellBackend: ShellExecutionBackend = ShellExecutionBackend.AUTO,
    val shizukuState: ShizukuAccessState = ShizukuAccessState(),
    val moduleZipState: ModuleZipState = ModuleZipState.Idle,
    val unrootRunning: Boolean = false,
    val unrootOutput: String? = null,
    // Standalone maestro-su engine & Superuser tab state
    val maestroBundleInfo: MaestroSuBundleInfo? = null,
    val maestroPolicies: List<MaestroSuPolicyEntry> = emptyList(),
    val superuserPolicies: List<SuperuserAppPolicy> = emptyList(),
    val superuserLogs: List<SuperuserRequestLog> = emptyList(),
    val superuserLoading: Boolean = false,
    val maestroBootstrapRunning: Boolean = false,
    val maestroBootstrapLog: String? = null,
    // Smart re-install maestro-su from GitHub Releases/Pre-releases
    val maestroGithubRepo: String = "",
    val maestroReinstallRunning: Boolean = false,
    val maestroReinstallProgress: String? = null,
    val maestroReinstallLog: String? = null,
    val maestroReinstallError: String? = null,
    val showReinstallMaestroDialog: Boolean = false,
    // Web Module Store state
    val moduleStoreCategory: ModuleStoreCategory = ModuleStoreCategory.ALL,
    val moduleStoreSearchQuery: String = "",
    val moduleStoreState: ModuleStoreLoadState = ModuleStoreLoadState.Idle,
    // Life Saver Feature 4: Stock Partition Dumper & Vault
    val partitionVaultState: PartitionVaultState = PartitionVaultState(),
    // Life Saver Feature 7: 3-Stage Bootloop Stopper
    val bootloopStopperStatus: BootloopStopperStatus = BootloopStopperStatus(),
    val bootloopStopperBusy: Boolean = false,
    // v1.3.9b: Persistent browser tabs & storage migration status
    val fileManagerTabsState: FileManagerTabsState = FileManagerTabController.initial(MaestroStorage.BASE_DIR),
    val storageFallbackWarning: String? = null,
    // v1.3.9b.1: Technician Dashboard Expansion & verified shell session privilege
    val activeTechnicianSection: TechnicianSection? = null,
    val verifiedShellSession: VerifiedShellSession = VerifiedShellSession(),
    // v1.3.9c: First-run Setup Wizard & User persona
    val settingsLoaded: Boolean = false,
    val setupDone: Boolean = false,
    val userRole: UserRole = UserRole.EXPERIENCED,
    // Interactive Home Terminal state
    val terminalState: TerminalSessionState = TerminalSessionState(),
    // v1.3.9 Stable: Built-in Game Booster & File Manager Encryption state
    val gameBooster: GameBoosterUiState = GameBoosterUiState(),
    val gameBoosterOpen: Boolean = false,
    val encryptionWarningSeen: Boolean = false,
    // Survive Uninstall Backup System state
    val backupState: BackupUiState = BackupUiState(),
    // v1.4a: 10 Secret Lab diagnostic features & Remote Control state
    val secretLab: SecretLabState = SecretLabState(),
    val remoteControl: RemoteControlUiState = RemoteControlUiState(),
    // v1.4b: Dedicated standalone ADB-only Terminal state
    val adbTerminal: AdbTerminalUiState = AdbTerminalUiState()
) {
    val completedCount: Int get() = completedStepIds.size
    val totalStepsCount: Int get() = steps.size
    val progressFraction: Float
        get() = if (totalStepsCount == 0) 0f else completedCount.toFloat() / totalStepsCount.toFloat()
    val progressPercent: Int get() = (progressFraction * 100f).toInt()

    val selectedBiosStep: GuideStep
        get() = steps.firstOrNull { it.id == selectedBiosStepId } ?: steps.first()

    val nextIncompleteStep: GuideStep?
        get() = steps.firstOrNull { it.id !in completedStepIds }

    val effectiveModuleRootDir: String
        get() = com.example.data.repository.RootShellManager.resolveSafeModuleRootDir(
            selectedModuleRootDir ?: rootAccess.moduleRootDir
        )

    val maestroSuHealth: MaestroSuHealthReport
        get() = MaestroSuReleaseInstaller.evaluateHealth(rootAccess, maestroBundleInfo)

    val apiCompatProfile: ApiCompatProfile
        get() = AndroidApiCompatEngine.inspectProfile(capOverride = apiCapOverride)

    val filteredModules: List<InstalledModule>
        get() = com.example.data.repository.RootShellManager.filterModules(
            installedModules,
            moduleSearchQuery,
            moduleFilterMode
        )
}

sealed interface MaestroUiEvent {
    data class CopyCommand(val command: String, val label: String) : MaestroUiEvent
    data class ShowMessage(val message: String) : MaestroUiEvent
    data class ShowToast(val message: String) : MaestroUiEvent
    data class OpenUrl(val url: String) : MaestroUiEvent
    data class DownloadFile(val url: String, val fileName: String, val title: String) : MaestroUiEvent
}

class MaestroViewModel(application: Application) : AndroidViewModel(application) {

    private val preferences = MaestroPreferences(application.applicationContext)
    private val deviceInfoProvider = DeviceInfoProvider(application.applicationContext)
    private val bootImageAnalyzer = BootImageAnalyzer(application.applicationContext)
    private val rootShellManager = RootShellManager(application.applicationContext)
    private val maestroSuEngine = MaestroSuEngine(application.applicationContext)
    private val shizukuShellManager = ShizukuShellManager(application.applicationContext)
    private val secretLabManager = SecretLabManager(application.applicationContext, viewModelScope)
    private val remoteDeviceManager = RemoteDeviceManager(application.applicationContext, viewModelScope)
    private val adbTerminalManager = com.example.data.repository.AdbTerminalManager(application.applicationContext, viewModelScope)

    private val initialReport = deviceInfoProvider.inspectDevice()
    private val initialMatch = ExactFileMatcher.match(initialReport, RootEngine.MAGISK)
    private val initialHomePath = MaestroStorage.defaultHomePath(application.applicationContext)
    private val _uiState = MutableStateFlow(
        MaestroUiState(
            deviceReport = initialReport,
            exactMatch = initialMatch,
            steps = DeviceAwareGuideEngine.tailorSteps(initialReport, initialMatch, RootEngine.MAGISK),
            fileManagerTabsState = FileManagerTabController.initial(initialHomePath),
            terminalState = TerminalSessionState(cwd = initialHomePath)
        )
    )
    val uiState: StateFlow<MaestroUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<MaestroUiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<MaestroUiEvent> = _events.asSharedFlow()

    private var storageMigrationStarted = false
    private var storageMigrationCompleted = false
    private var verifySessionJob: Job? = null
    private var terminalJob: Job? = null
    private var terminalLineSeq: Long = 10L
    private var gameBoostMonitorJob: Job? = null
    private var autoBackupJob: Job? = null
    private var recoveredSnapshotHandled = false

    init {
        shizukuShellManager.registerListeners {
            refreshShizukuStatus()
        }
        viewModelScope.launch {
            secretLabManager.state.collect { lab ->
                _uiState.update { it.copy(secretLab = lab) }
            }
        }
        viewModelScope.launch {
            remoteDeviceManager.state.collect { remote ->
                _uiState.update { it.copy(remoteControl = remote) }
            }
        }
        viewModelScope.launch {
            adbTerminalManager.state.collect { adb ->
                _uiState.update { s ->
                    val tier = GameBoosterEngine.detectTier(
                        isRooted = s.rootAccess.status == RootStatusLevel.GRANTED,
                        shizukuReady = s.shizukuState.isReady,
                        adbReady = adb.isConnected
                    )
                    s.copy(
                        adbTerminal = adb,
                        gameBooster = s.gameBooster.copy(tier = tier)
                    )
                }
            }
        }
        viewModelScope.launch {
            val info = maestroSuEngine.inspectBundledAssets()
            val shizuku = withContext(Dispatchers.IO) { shizukuShellManager.inspectStatus() }
            _uiState.update { it.copy(maestroBundleInfo = info, shizukuState = shizuku) }
            verifyShellSessionPrivilege()
        }
        viewModelScope.launch {
            preferences.settingsFlow.collect { stored ->
                storageMigrationCompleted = stored.storageMigratedV139b
                _uiState.update { state ->
                    val report = state.deviceReport
                    val updatedMatch = report?.let { ExactFileMatcher.match(it, stored.selectedEngine) }
                    state.copy(
                        designMode = stored.designMode,
                        darkPref = stored.darkPref,
                        selectedEngine = stored.selectedEngine,
                        biosPaletteMode = stored.biosPaletteMode,
                        exactMatch = updatedMatch,
                        steps = DeviceAwareGuideEngine.tailorSteps(report, updatedMatch, stored.selectedEngine),
                        completedStepIds = stored.completedStepIds,
                        bookmarkedCommandIds = stored.bookmarkedCommandIds,
                        biosScanlinesEnabled = stored.biosScanlinesEnabled,
                        devFlagUnlocked = stored.devFlagUnlocked,
                        legacySuEnabled = stored.legacySuEnabled,
                        maestroGithubRepo = stored.maestroGithubRepo,
                        apiCapOverride = stored.apiCapOverride,
                        settingsLoaded = true,
                        setupDone = stored.setupDone,
                        userRole = stored.userRole,
                        encryptionWarningSeen = stored.encryptionWarningSeen,
                        backupState = state.backupState.copy(
                            lastAutoBackupMs = stored.lastAutoBackupMs,
                            lastManualExportMs = stored.lastManualExportMs,
                            lastBackupLocation = stored.lastBackupLocation,
                            autoBackupCount = SurviveUninstallBackupEngine.listAutoBackups(getApplication()).size
                        ),
                        gameBooster = state.gameBooster.copy(
                            profiles = if (stored.gameBoosterProfilesJson.isNotBlank()) {
                                GameBoosterEngine.decodeProfiles(stored.gameBoosterProfilesJson)
                            } else state.gameBooster.profiles,
                            logs = if (stored.gameBoosterLogsJson.isNotBlank()) {
                                GameBoosterEngine.decodeLogs(stored.gameBoosterLogsJson)
                            } else state.gameBooster.logs,
                            activeSnapshot = state.gameBooster.activeSnapshot ?: GameBoosterEngine.decodeSnapshot(stored.gameBoosterActiveSnapshotJson),
                            settings = com.example.data.model.GameBoosterSettings(
                                hudEnabled = stored.gbHudEnabled,
                                dndEnabled = stored.gbDndEnabled,
                                displayLockEnabled = stored.gbDisplayLockEnabled,
                                freezeBackgroundApps = stored.gbFreezeBgApps,
                                aotCompileGame = stored.gbAotCompileGame,
                                hudTopOffsetDp = stored.gbHudTopOffsetDp
                            ),
                            tier = GameBoosterEngine.detectTier(
                                isRooted = state.rootAccess.status == RootStatusLevel.GRANTED,
                                shizukuReady = state.shizukuState.isReady,
                                adbReady = state.adbTerminal.isConnected
                            ),
                            rootModeSafeguardEnabled = stored.gbRootModeSafeguardEnabled,
                            makeSafeguardEasier = stored.gbMakeSafeguardEasier
                        )
                    ).also {
                        AndroidApiCompatEngine.setRuntimeCapOverride(stored.apiCapOverride)
                        com.example.data.repository.GameHudOverlayController.restoreSavedPosition(
                            stored.gbHudSavedX,
                            stored.gbHudSavedY
                        )
                    }
                }
                if (!recoveredSnapshotHandled) {
                    val leftover = GameBoosterEngine.decodeSnapshot(stored.gameBoosterActiveSnapshotJson)
                    recoveredSnapshotHandled = true
                    if (leftover != null) {
                        recoverLeftoverGameBoost(leftover)
                    }
                }
                if (!stored.storageMigratedV139b && !storageMigrationStarted) {
                    storageMigrationStarted = true
                    runLegacyStorageMigration()
                }
            }
        }
    }

    private fun runLegacyStorageMigration(forceRetry: Boolean = false) {
        if (storageMigrationCompleted && !forceRetry) return
        viewModelScope.launch {
            val state = _uiState.value
            val suPath = if (state.rootAccess.status == RootStatusLevel.GRANTED) state.rootAccess.suPathFound else null
            val res = MaestroStorage.migrateLegacyFilesIfNeeded(
                context = getApplication(),
                suPath = suPath,
                shizukuReady = state.shizukuState.isReady
            )
            if (res.shouldMarkComplete) {
                storageMigrationCompleted = true
                preferences.setStorageMigratedV139b(true)
            }
            _uiState.update {
                it.copy(
                    storageFallbackWarning = res.warning,
                    fileManagerTabsState = if (it.fileManagerTabsState.tabs.size == 1 &&
                        it.fileManagerTabsState.activeTab.history.size == 1 &&
                        it.fileManagerTabsState.activeTab.path != res.targetRoot &&
                        res.movedCount > 0
                    ) {
                        FileManagerTabController.initial(res.targetRoot)
                    } else {
                        it.fileManagerTabsState
                    }
                )
            }
            res.toastMessage?.let { toast ->
                _events.emit(MaestroUiEvent.ShowToast(toast))
            }
            if (res.warning != null && res.toastMessage == null) {
                _events.emit(MaestroUiEvent.ShowMessage(res.warning))
            }
        }
    }

    fun updateFileManagerTabs(transform: (FileManagerTabsState) -> FileManagerTabsState) {
        val next = transform(_uiState.value.fileManagerTabsState)
        _uiState.update { it.copy(fileManagerTabsState = next) }
        val active = next.activeTab
        val payload = BackupFileManagerPayload(
            homePath = initialHomePath,
            tabPaths = next.tabs.map { it.path },
            activeTabIndex = next.tabs.indexOfFirst { it.id == next.activeTabId }.coerceAtLeast(0),
            showHidden = active.showHidden,
            sortMode = "NAME",
            preferredBackend = active.preferredBackend.name,
            encryptionWarningSeen = _uiState.value.encryptionWarningSeen
        )
        viewModelScope.launch {
            preferences.setFileManagerPrefsJson(SurviveUninstallBackupEngine.encodeFileManagerPrefs(payload))
        }
    }

    fun setDesignMode(mode: UiDesignMode) {
        _uiState.update { it.copy(designMode = mode, showBiosHelpDialog = false) }
        viewModelScope.launch {
            preferences.setDesignMode(mode)
            scheduleAutoBackup("theme change")
        }
    }

    fun setUserRole(role: UserRole) {
        _uiState.update { it.copy(userRole = role) }
        viewModelScope.launch {
            preferences.setUserRole(role)
            scheduleAutoBackup("persona change")
        }
    }

    fun completeSetupWizard() {
        val role = _uiState.value.userRole
        val targetTab = if (role == UserRole.BEGINNER) MaterialTab.GUIDE else MaterialTab.HOME
        _uiState.update {
            it.copy(
                setupDone = true,
                activeMaterialTab = targetTab,
                activeTechnicianSection = null,
                designMode = UiDesignMode.MATERIAL3
            )
        }
        viewModelScope.launch {
            preferences.setUserRole(role)
            preferences.setSetupDone(true)
            preferences.setDesignMode(UiDesignMode.MATERIAL3)
        }
    }

    fun reopenSetupWizard() {
        _uiState.update { it.copy(setupDone = false, showBiosHelpDialog = false) }
        viewModelScope.launch { preferences.setSetupDone(false) }
    }

    fun toggleDesignMode() {
        val next = when (_uiState.value.designMode) {
            UiDesignMode.MATERIAL3 -> UiDesignMode.AWARD_BIOS
            UiDesignMode.AWARD_BIOS -> UiDesignMode.APTIO_BIOS
            UiDesignMode.APTIO_BIOS -> UiDesignMode.MATERIAL3
        }
        setDesignMode(next)
    }

    fun setDarkPref(pref: MaterialDarkPref) {
        _uiState.update { it.copy(darkPref = pref) }
        viewModelScope.launch {
            preferences.setDarkPref(pref)
            scheduleAutoBackup("dark mode change")
        }
    }

    fun toggleBiosScanlines() {
        val next = !_uiState.value.biosScanlinesEnabled
        _uiState.update { it.copy(biosScanlinesEnabled = next) }
        viewModelScope.launch {
            preferences.setBiosScanlines(next)
            scheduleAutoBackup("scanlines change")
        }
    }

    fun toggleLegacySu() {
        val next = !_uiState.value.legacySuEnabled
        _uiState.update { it.copy(legacySuEnabled = next) }
        viewModelScope.launch {
            preferences.setLegacySuEnabled(next)
            _events.emit(
                MaestroUiEvent.ShowMessage(
                    if (next) "Legacy SU enabled: ClockworkMod Superuser compatibility active"
                    else "Legacy SU disabled"
                )
            )
            scheduleAutoBackup("legacy SU toggle")
        }
        if (_uiState.value.rootAccess.status != RootStatusLevel.UNKNOWN) {
            checkRootAccess()
        }
    }

    fun setApiCapOverride(cap: Int) {
        val safeCap = cap.coerceAtLeast(0)
        AndroidApiCompatEngine.setRuntimeCapOverride(safeCap)
        _uiState.update { it.copy(apiCapOverride = safeCap) }
        viewModelScope.launch {
            preferences.setApiCapOverride(safeCap)
            val eff = AndroidApiCompatEngine.currentEffectiveApi()
            val label = if (safeCap == 0) {
                "API mode set to Auto (max API $eff for this device)"
            } else {
                "API cap set — Rooting Maestro now uses max API $eff"
            }
            _events.emit(MaestroUiEvent.ShowMessage(label))
            scheduleAutoBackup("API cap change")
        }
    }

    fun selectMaterialTab(tab: MaterialTab) {
        _uiState.update { it.copy(activeMaterialTab = tab) }
        if (tab == MaterialTab.MODULES && _uiState.value.moduleStoreState is ModuleStoreLoadState.Idle) {
            loadModuleStore()
        } else if (tab == MaterialTab.ROOT && _uiState.value.rootAccess.status == RootStatusLevel.UNKNOWN) {
            checkRootAccess()
        } else if (tab == MaterialTab.SUPERUSER) {
            if (_uiState.value.rootAccess.status == RootStatusLevel.UNKNOWN) {
                checkRootAccess()
            } else {
                refreshSuperuserData()
            }
        } else if (tab == MaterialTab.GUIDE && _uiState.value.guideWebLookup is WebLookupState.Idle) {
            runGuideWebLookup()
        }
    }

    fun openGuideStepInMaterial(stepId: String) {
        _uiState.update {
            it.copy(
                activeMaterialTab = MaterialTab.GUIDE,
                expandedStepId = stepId
            )
        }
    }

    fun toggleExpandedStep(stepId: String) {
        _uiState.update { state ->
            state.copy(expandedStepId = if (state.expandedStepId == stepId) null else stepId)
        }
    }

    fun toggleStepCompleted(stepId: String) {
        _uiState.update { state ->
            val updated = if (stepId in state.completedStepIds) {
                state.completedStepIds - stepId
            } else {
                state.completedStepIds + stepId
            }
            state.copy(completedStepIds = updated)
        }
        viewModelScope.launch { preferences.toggleStepCompleted(stepId) }
    }

    fun toggleCommandBookmark(commandId: String) {
        _uiState.update { state ->
            val updated = if (commandId in state.bookmarkedCommandIds) {
                state.bookmarkedCommandIds - commandId
            } else {
                state.bookmarkedCommandIds + commandId
            }
            state.copy(bookmarkedCommandIds = updated)
        }
        viewModelScope.launch { preferences.toggleCommandBookmark(commandId) }
    }

    fun setCommandCategory(category: CommandCategory) {
        _uiState.update { it.copy(selectedCommandCategory = category) }
    }

    fun setCommandSearchQuery(query: String) {
        _uiState.update { it.copy(commandSearchQuery = query) }
    }

    fun toggleBookmarkedOnly() {
        _uiState.update { it.copy(showBookmarkedOnly = !it.showBookmarkedOnly) }
    }

    fun resetProgress() {
        _uiState.update { it.copy(completedStepIds = emptySet(), statusBannerText = "Progress cleared") }
        viewModelScope.launch {
            preferences.resetProgress()
            _events.emit(MaestroUiEvent.ShowMessage("Checklist progress cleared"))
        }
    }

    fun selectRootEngine(engine: RootEngine) {
        _uiState.update { state ->
            val updatedMatch = state.deviceReport?.let { ExactFileMatcher.match(it, engine) }
            state.copy(
                selectedEngine = engine,
                exactMatch = updatedMatch,
                steps = DeviceAwareGuideEngine.tailorSteps(state.deviceReport, updatedMatch, engine),
                rootWebLookup = WebLookupState.Idle,
                guideWebLookup = WebLookupState.Idle
            )
        }
        viewModelScope.launch {
            preferences.setRootEngine(engine)
            scheduleAutoBackup("engine change")
        }
        val st = _uiState.value
        if (st.activeMaterialTab == MaterialTab.GUIDE || st.activeBiosScreen == BiosScreen.GUIDE_LIST) {
            runGuideWebLookup()
        }
    }

    fun selectLifeSaverSection(section: LifeSaverSection) {
        _uiState.update { it.copy(lifeSaverSection = section) }
        when (section) {
            LifeSaverSection.LINEAGE_FINDER -> if (_uiState.value.lineageWebLookup is WebLookupState.Idle) {
                runLineageWebLookup()
            }
            LifeSaverSection.TWRP_FINDER -> if (_uiState.value.twrpWebLookup is WebLookupState.Idle) {
                runTwrpWebLookup()
            }
            LifeSaverSection.PARTITION_VAULT -> {
                if (_uiState.value.rootAccess.status == RootStatusLevel.UNKNOWN) {
                    checkRootAccess()
                } else if (_uiState.value.rootAccess.status == RootStatusLevel.GRANTED &&
                    _uiState.value.partitionVaultState.discoveredPartitions.isEmpty() &&
                    !_uiState.value.partitionVaultState.isScanning
                ) {
                    scanPartitionVault()
                }
            }
            LifeSaverSection.MENU,
            LifeSaverSection.RESCUE_KIT,
            LifeSaverSection.PRE_FLASH_HEALTH,
            LifeSaverSection.EMERGENCY_KIT,
            LifeSaverSection.KERNEL_INSPECTOR,
            LifeSaverSection.DEBLOATER,
            LifeSaverSection.PROP_TWEAKER,
            LifeSaverSection.LOG_VIEWER,
            LifeSaverSection.SU_CONFLICT_DOCTOR,
            LifeSaverSection.API_COMPAT,
            LifeSaverSection.SYSTEM_SNAPSHOT,
            LifeSaverSection.APP_AUDITOR -> Unit
            LifeSaverSection.FILE_MANAGER -> refreshShizukuStatus()
            LifeSaverSection.BOOTLOOP_STOPPER -> {
                if (_uiState.value.rootAccess.status == RootStatusLevel.GRANTED) {
                    inspectBootloopStopper()
                }
            }
        }
    }

    fun inspectBootloopStopper() {
        val access = _uiState.value.rootAccess
        val su = access.suPathFound ?: return
        if (access.status != RootStatusLevel.GRANTED || _uiState.value.bootloopStopperBusy) return
        _uiState.update { it.copy(bootloopStopperBusy = true) }
        viewModelScope.launch {
            val res = BootloopStopperManager.inspectStatus(su)
            _uiState.update { it.copy(bootloopStopperBusy = false) }
            res.fold(
                onSuccess = { st -> _uiState.update { it.copy(bootloopStopperStatus = st) } },
                onFailure = { err -> _events.emit(MaestroUiEvent.ShowMessage(err.message ?: "Bootloop Stopper check failed")) }
            )
        }
    }

    fun installBootloopStopper(config: BootloopStopperConfig) {
        val access = _uiState.value.rootAccess
        val su = access.suPathFound ?: return
        if (access.status != RootStatusLevel.GRANTED || _uiState.value.bootloopStopperBusy) return
        _uiState.update { it.copy(bootloopStopperBusy = true) }
        viewModelScope.launch {
            val res = BootloopStopperManager.installHooks(su, config)
            _uiState.update { it.copy(bootloopStopperBusy = false) }
            res.fold(
                onSuccess = { msg ->
                    _events.emit(MaestroUiEvent.ShowMessage(msg))
                    inspectBootloopStopper()
                },
                onFailure = { err -> _events.emit(MaestroUiEvent.ShowMessage(err.message ?: "Install failed")) }
            )
        }
    }

    fun resetBootloopStopperCounter() {
        val access = _uiState.value.rootAccess
        val su = access.suPathFound ?: return
        if (access.status != RootStatusLevel.GRANTED || _uiState.value.bootloopStopperBusy) return
        _uiState.update { it.copy(bootloopStopperBusy = true) }
        viewModelScope.launch {
            val res = BootloopStopperManager.resetCounter(su)
            _uiState.update { it.copy(bootloopStopperBusy = false) }
            res.fold(
                onSuccess = { msg ->
                    _events.emit(MaestroUiEvent.ShowMessage(msg))
                    inspectBootloopStopper()
                },
                onFailure = { err -> _events.emit(MaestroUiEvent.ShowMessage(err.message ?: "Reset failed")) }
            )
        }
    }

    fun uninstallBootloopStopper() {
        val access = _uiState.value.rootAccess
        val su = access.suPathFound ?: return
        if (access.status != RootStatusLevel.GRANTED || _uiState.value.bootloopStopperBusy) return
        _uiState.update { it.copy(bootloopStopperBusy = true) }
        viewModelScope.launch {
            val res = BootloopStopperManager.uninstallHooks(su)
            _uiState.update { it.copy(bootloopStopperBusy = false) }
            res.fold(
                onSuccess = { msg ->
                    _events.emit(MaestroUiEvent.ShowMessage(msg))
                    inspectBootloopStopper()
                },
                onFailure = { err -> _events.emit(MaestroUiEvent.ShowMessage(err.message ?: "Uninstall failed")) }
            )
        }
    }

    fun openLifeSaverInMaterial(section: LifeSaverSection = LifeSaverSection.MENU) {
        _uiState.update { it.copy(activeMaterialTab = MaterialTab.FINDER) }
        selectLifeSaverSection(section)
    }

    fun runLineageWebLookup() {
        val report = _uiState.value.deviceReport ?: return
        _uiState.update { it.copy(lineageWebLookup = WebLookupState.Loading) }
        viewModelScope.launch {
            val result = LineageLookupService.searchLineageOnWeb(report)
            _uiState.update { it.copy(lineageWebLookup = WebLookupState.Ready(result)) }
        }
    }

    fun runRootWebLookup() {
        val state = _uiState.value
        val report = state.deviceReport ?: return
        val match = state.exactMatch ?: return
        val engine = state.selectedEngine
        _uiState.update { it.copy(rootWebLookup = WebLookupState.Loading) }
        viewModelScope.launch {
            val result = WebLookupService.searchRootFileOnWeb(report, match, engine)
            _uiState.update { it.copy(rootWebLookup = WebLookupState.Ready(result)) }
        }
    }

    fun runTwrpWebLookup() {
        val report = _uiState.value.deviceReport ?: return
        _uiState.update { it.copy(twrpWebLookup = WebLookupState.Loading) }
        viewModelScope.launch {
            val result = WebLookupService.searchTwrpOnWeb(report)
            _uiState.update { it.copy(twrpWebLookup = WebLookupState.Ready(result)) }
        }
    }

    fun runGuideWebLookup() {
        val st = _uiState.value
        val report = st.deviceReport ?: return
        _uiState.update { it.copy(guideWebLookup = WebLookupState.Loading) }
        viewModelScope.launch {
            val result = DeviceAwareGuideEngine.searchBestGuideOnWeb(report, st.exactMatch, st.selectedEngine)
            _uiState.update { it.copy(guideWebLookup = WebLookupState.Ready(result)) }
        }
    }

    fun setBiosPaletteMode(mode: BiosPaletteMode) {
        _uiState.update { it.copy(biosPaletteMode = mode) }
        viewModelScope.launch {
            preferences.setBiosPaletteMode(mode)
            scheduleAutoBackup("BIOS palette change")
        }
    }

    fun unlockDevFlag() {
        if (!_uiState.value.devFlagUnlocked) {
            _uiState.update { it.copy(devFlagUnlocked = true) }
            viewModelScope.launch {
                preferences.setDevFlagUnlocked(true)
                _events.emit(MaestroUiEvent.ShowMessage("SECRET LAB UNLOCKED: MAESTRO_DEV=1"))
            }
        }
    }

    fun lockDevFlag() {
        if (_uiState.value.devFlagUnlocked) {
            _uiState.update { it.copy(devFlagUnlocked = false, benchRunning = false) }
            viewModelScope.launch {
                preferences.setDevFlagUnlocked(false)
                _events.emit(MaestroUiEvent.ShowMessage("LAB LOCKED: MAESTRO_DEV=0"))
            }
        }
    }

    fun runCpuHashBench() {
        if (!_uiState.value.devFlagUnlocked || _uiState.value.benchRunning) return
        _uiState.update { it.copy(benchRunning = true) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.Default) {
                val digest = MessageDigest.getInstance("SHA-256")
                val seed = "RootingMaestro-Lab-Bench".toByteArray()
                val start = System.nanoTime()
                var count = 0
                var buf = seed
                while ((System.nanoTime() - start) < 180_000_000L && count < 120_000) {
                    buf = digest.digest(buf)
                    count++
                }
                val elapsedMs = ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)
                CpuBenchResult(
                    durationMs = elapsedMs,
                    hashesComputed = count,
                    hashesPerSec = (count * 1000L) / elapsedMs,
                    availableCores = Runtime.getRuntime().availableProcessors()
                )
            }
            _uiState.update { it.copy(benchRunning = false, benchResult = result) }
        }
    }

    fun inspectBootImage(uri: Uri) {
        val state = _uiState.value
        val report = state.deviceReport ?: return
        val expectedPart = state.exactMatch?.exactTargetPartition ?: report.likelyTargetPartition.removeSuffix(".img")
        _uiState.update { it.copy(imageAnalysisState = ImageAnalysisState.Analyzing("image.img")) }
        viewModelScope.launch {
            val result = bootImageAnalyzer.inspect(uri, report, expectedPart)
            result.fold(
                onSuccess = { inspection ->
                    _uiState.update { it.copy(imageAnalysisState = ImageAnalysisState.Success(inspection)) }
                    _events.emit(MaestroUiEvent.ShowMessage("Verified: ${inspection.verdictTitle}"))
                },
                onFailure = { err ->
                    val msg = err.message ?: "Unable to read selected file"
                    _uiState.update { it.copy(imageAnalysisState = ImageAnalysisState.Error(msg)) }
                    _events.emit(MaestroUiEvent.ShowMessage(msg))
                }
            )
        }
    }

    fun clearImageInspection() {
        _uiState.update { it.copy(imageAnalysisState = ImageAnalysisState.Idle) }
    }

    fun openExternalUrl(url: String) {
        viewModelScope.launch {
            _events.emit(MaestroUiEvent.OpenUrl(url))
        }
    }

    fun refreshDeviceInfo() {
        val fresh = deviceInfoProvider.inspectDevice()
        _uiState.update { state ->
            val updatedMatch = ExactFileMatcher.match(fresh, state.selectedEngine)
            state.copy(
                deviceReport = fresh,
                exactMatch = updatedMatch,
                steps = DeviceAwareGuideEngine.tailorSteps(fresh, updatedMatch, state.selectedEngine),
                guideWebLookup = WebLookupState.Idle
            )
        }
        viewModelScope.launch {
            _events.emit(MaestroUiEvent.ShowMessage("Device telemetry & tailored guide refreshed"))
        }
    }

    fun copyCommand(command: String, label: String = "Command") {
        viewModelScope.launch {
            _events.emit(MaestroUiEvent.CopyCommand(command, label))
        }
    }

    // --- Award BIOS navigation ---
    fun navigateBios(screen: BiosScreen) {
        _uiState.update { it.copy(activeBiosScreen = screen, showBiosHelpDialog = false) }
        if (screen == BiosScreen.FILE_FINDER && _uiState.value.lineageWebLookup is WebLookupState.Idle) {
            runLineageWebLookup()
        } else if (screen == BiosScreen.TWRP_FINDER && _uiState.value.twrpWebLookup is WebLookupState.Idle) {
            runTwrpWebLookup()
        } else if (screen == BiosScreen.MODULE_STORE && _uiState.value.moduleStoreState is ModuleStoreLoadState.Idle) {
            loadModuleStore()
        } else if (screen == BiosScreen.ROOT_MANAGER && _uiState.value.rootAccess.status == RootStatusLevel.UNKNOWN) {
            checkRootAccess()
        } else if (screen == BiosScreen.SUPERUSER) {
            if (_uiState.value.rootAccess.status == RootStatusLevel.UNKNOWN) {
                checkRootAccess()
            } else {
                refreshSuperuserData()
            }
        } else if (screen == BiosScreen.PARTITION_VAULT) {
            if (_uiState.value.rootAccess.status == RootStatusLevel.UNKNOWN) {
                checkRootAccess()
            } else if (_uiState.value.rootAccess.status == RootStatusLevel.GRANTED &&
                _uiState.value.partitionVaultState.discoveredPartitions.isEmpty() &&
                !_uiState.value.partitionVaultState.isScanning
            ) {
                scanPartitionVault()
            }
        } else if (screen == BiosScreen.GUIDE_LIST && _uiState.value.guideWebLookup is WebLookupState.Idle) {
            runGuideWebLookup()
        }
    }

    fun selectBiosMainIndex(index: Int) {
        _uiState.update { it.copy(selectedBiosMainIndex = index.coerceIn(0, 12)) }
    }

    fun openBiosStepDetail(stepId: String) {
        _uiState.update {
            it.copy(
                selectedBiosStepId = stepId,
                activeBiosScreen = BiosScreen.GUIDE_DETAIL
            )
        }
    }

    fun navigateBiosBack(): Boolean {
        val state = _uiState.value
        if (state.showBiosHelpDialog) {
            _uiState.update { it.copy(showBiosHelpDialog = false) }
            return true
        }
        return when (state.activeBiosScreen) {
            BiosScreen.MAIN_MENU -> false
            BiosScreen.FILE_FINDER,
            BiosScreen.TWRP_FINDER,
            BiosScreen.RESCUE_KIT,
            BiosScreen.PARTITION_VAULT,
            BiosScreen.PRE_FLASH_HEALTH,
            BiosScreen.EMERGENCY_KIT,
            BiosScreen.BOOTLOOP_STOPPER,
            BiosScreen.KERNEL_INSPECTOR,
            BiosScreen.DEBLOATER,
            BiosScreen.PROP_TWEAKER,
            BiosScreen.LOG_VIEWER,
            BiosScreen.SU_CONFLICT_DOCTOR,
            BiosScreen.API_COMPAT,
            BiosScreen.SYSTEM_SNAPSHOT,
            BiosScreen.APP_AUDITOR,
            BiosScreen.FILE_MANAGER -> {
                _uiState.update { it.copy(activeBiosScreen = BiosScreen.LIFE_SAVER_MENU) }
                true
            }
            BiosScreen.GUIDE_DETAIL -> {
                _uiState.update { it.copy(activeBiosScreen = BiosScreen.GUIDE_LIST) }
                true
            }
            else -> {
                _uiState.update { it.copy(activeBiosScreen = BiosScreen.MAIN_MENU) }
                true
            }
        }
    }

    fun setBiosHelpVisible(visible: Boolean) {
        _uiState.update { it.copy(showBiosHelpDialog = visible) }
    }

    fun stepBiosSelection(delta: Int) {
        val current = _uiState.value.selectedBiosMainIndex
        val next = (current + delta + 13) % 13
        _uiState.update { it.copy(selectedBiosMainIndex = next) }
    }

    // --- Real Root Manager ---
    fun checkRootAccess() {
        _uiState.update {
            it.copy(rootAccess = it.rootAccess.copy(status = RootStatusLevel.CHECKING))
        }
        viewModelScope.launch {
            val fresh = rootShellManager.checkRootAccess(legacySuEnabled = _uiState.value.legacySuEnabled)
            _uiState.update {
                it.copy(
                    rootAccess = fresh,
                    shellRunAsRoot = fresh.status == RootStatusLevel.GRANTED
                )
            }
            if (fresh.status == RootStatusLevel.GRANTED) {
                refreshInstalledModules()
                refreshMaestroPolicies()
                refreshSuperuserData()
            } else {
                _uiState.update {
                    it.copy(
                        installedModules = emptyList(),
                        modulesError = null,
                        maestroPolicies = emptyList(),
                        superuserPolicies = emptyList(),
                        superuserLogs = emptyList()
                    )
                }
            }
            verifyShellSessionPrivilege()
        }
    }

    fun selectModuleRootDir(dir: String?) {
        _uiState.update { it.copy(selectedModuleRootDir = dir) }
        if (_uiState.value.rootAccess.status == RootStatusLevel.GRANTED) {
            refreshInstalledModules()
        }
    }

    fun setModuleFilterMode(mode: ModuleFilterMode) {
        _uiState.update { it.copy(moduleFilterMode = mode) }
    }

    fun setInstalledModuleSearchQuery(query: String) {
        _uiState.update { it.copy(moduleSearchQuery = query) }
    }

    fun refreshInstalledModules() {
        val current = _uiState.value
        val access = current.rootAccess
        if (access.status != RootStatusLevel.GRANTED) return
        val targetDir = current.effectiveModuleRootDir
        _uiState.update { it.copy(modulesLoading = true, modulesError = null) }
        viewModelScope.launch {
            val result = rootShellManager.loadInstalledModules(access.suPathFound, targetDir)
            result.fold(
                onSuccess = { list ->
                    _uiState.update { it.copy(installedModules = list, modulesLoading = false) }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            modulesLoading = false,
                            modulesError = err.message ?: "Failed to read $targetDir"
                        )
                    }
                }
            )
        }
    }

    fun toggleInstalledModuleDisabled(moduleId: String, disable: Boolean) {
        val current = _uiState.value
        val access = current.rootAccess
        val targetDir = current.effectiveModuleRootDir
        viewModelScope.launch {
            val result = rootShellManager.toggleModuleDisabled(access.suPathFound, moduleId, disable, targetDir)
            result.fold(
                onSuccess = { msg ->
                    _events.emit(MaestroUiEvent.ShowMessage(msg))
                    refreshInstalledModules()
                },
                onFailure = { err ->
                    _events.emit(MaestroUiEvent.ShowMessage(err.message ?: "Failed to update module"))
                }
            )
        }
    }

    fun toggleInstalledModuleRemoval(moduleId: String, markRemove: Boolean) {
        val current = _uiState.value
        val access = current.rootAccess
        val targetDir = current.effectiveModuleRootDir
        viewModelScope.launch {
            val result = rootShellManager.toggleModuleRemoval(access.suPathFound, moduleId, markRemove, targetDir)
            result.fold(
                onSuccess = { msg ->
                    _events.emit(MaestroUiEvent.ShowMessage(msg))
                    refreshInstalledModules()
                },
                onFailure = { err ->
                    _events.emit(MaestroUiEvent.ShowMessage(err.message ?: "Failed to update module"))
                }
            )
        }
    }

    fun deleteInstalledModuleNow(moduleId: String) {
        val current = _uiState.value
        val access = current.rootAccess
        if (access.status != RootStatusLevel.GRANTED) return
        val targetDir = current.effectiveModuleRootDir
        viewModelScope.launch {
            val result = rootShellManager.deleteModuleImmediately(access.suPathFound, moduleId, targetDir)
            result.fold(
                onSuccess = { msg ->
                    _events.emit(MaestroUiEvent.ShowMessage(msg))
                    refreshInstalledModules()
                },
                onFailure = { err ->
                    _events.emit(MaestroUiEvent.ShowMessage(err.message ?: "Failed to delete module"))
                }
            )
        }
    }

    fun runBulkModuleAction(action: ModuleBulkAction) {
        val current = _uiState.value
        val access = current.rootAccess
        if (access.status != RootStatusLevel.GRANTED || current.moduleBulkBusy) return
        val targetDir = current.effectiveModuleRootDir
        _uiState.update { it.copy(moduleBulkBusy = true) }
        viewModelScope.launch {
            val result = rootShellManager.bulkUpdateModules(access.suPathFound, targetDir, action)
            _uiState.update { it.copy(moduleBulkBusy = false) }
            result.fold(
                onSuccess = { msg ->
                    _events.emit(MaestroUiEvent.ShowMessage(msg))
                    refreshInstalledModules()
                },
                onFailure = { err ->
                    _events.emit(MaestroUiEvent.ShowMessage(err.message ?: "Bulk module action failed"))
                }
            )
        }
    }

    // --- Standalone maestro-su Engine ---
    fun bootstrapMaestroSu() {
        val access = _uiState.value.rootAccess
        val su = access.suPathFound
        if (access.status != RootStatusLevel.GRANTED || su == null || _uiState.value.maestroBootstrapRunning) return
        _uiState.update { it.copy(maestroBootstrapRunning = true, maestroBootstrapLog = null) }
        viewModelScope.launch {
            val res = maestroSuEngine.bootstrapEnvironment(su)
            val bundle = maestroSuEngine.inspectBundledAssets()
            res.fold(
                onSuccess = { out ->
                    _uiState.update {
                        it.copy(
                            maestroBootstrapRunning = false,
                            maestroBootstrapLog = out,
                            maestroBundleInfo = bundle
                        )
                    }
                    val toast = if (bundle.binaryBundled || bundle.binaryInstalledOnDevice) {
                        "Bootstrapped /data/adb/maestro — re-checking maestro-su..."
                    } else {
                        "Created maestro-mod only (no compiled maestro-su binary in this APK)"
                    }
                    _events.emit(MaestroUiEvent.ShowMessage(toast))
                    checkRootAccess()
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            maestroBootstrapRunning = false,
                            maestroBootstrapLog = err.message ?: "Bootstrap failed.",
                            maestroBundleInfo = bundle
                        )
                    }
                    _events.emit(MaestroUiEvent.ShowMessage("maestro-su bootstrap failed."))
                }
            )
        }
    }

    fun openReinstallMaestroDialog() {
        _uiState.update {
            it.copy(
                showReinstallMaestroDialog = true,
                maestroReinstallError = null,
                maestroReinstallProgress = null
            )
        }
    }

    fun dismissReinstallMaestroDialog() {
        if (_uiState.value.maestroReinstallRunning) return
        _uiState.update {
            it.copy(
                showReinstallMaestroDialog = false,
                maestroReinstallError = null,
                maestroReinstallProgress = null
            )
        }
    }

    fun saveMaestroGithubRepo(rawInput: String) {
        val normalized = MaestroSuReleaseInstaller.normalizeRepoSlug(rawInput)
        _uiState.update { it.copy(maestroGithubRepo = normalized) }
        viewModelScope.launch {
            preferences.setMaestroGithubRepo(normalized)
        }
    }

    fun reinstallMaestroSuFromGitHub(rawRepoInput: String) {
        if (_uiState.value.maestroReinstallRunning) return
        val normalized = MaestroSuReleaseInstaller.normalizeRepoSlug(rawRepoInput)
        if (!MaestroSuReleaseInstaller.isValidRepoSlug(normalized)) {
            _uiState.update {
                it.copy(
                    maestroReinstallError = "Enter a valid GitHub repository (owner/repo or https://github.com/owner/repo)."
                )
            }
            return
        }
        val access = _uiState.value.rootAccess
        val su = access.suPathFound
        if (access.status != RootStatusLevel.GRANTED || su.isNullOrBlank()) {
            _uiState.update {
                it.copy(
                    maestroReinstallError = "Root access is required to re-install maestro-su into /data/adb/maestro."
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                maestroGithubRepo = normalized,
                maestroReinstallRunning = true,
                maestroReinstallProgress = "Contacting GitHub Releases for $normalized…",
                maestroReinstallLog = null,
                maestroReinstallError = null
            )
        }
        viewModelScope.launch {
            preferences.setMaestroGithubRepo(normalized)
            val result = MaestroSuReleaseInstaller.fetchAndReinstallFromGitHub(
                context = getApplication(),
                suPath = su,
                rawRepoInput = normalized,
                onProgress = { status ->
                    _uiState.update { it.copy(maestroReinstallProgress = status) }
                }
            )
            val bundle = maestroSuEngine.inspectBundledAssets()
            result.fold(
                onSuccess = { log ->
                    _uiState.update {
                        it.copy(
                            maestroReinstallRunning = false,
                            maestroReinstallProgress = null,
                            maestroReinstallLog = log,
                            maestroReinstallError = null,
                            maestroBundleInfo = bundle
                        )
                    }
                    _events.emit(MaestroUiEvent.ShowMessage("maestro-su re-installed from GitHub — re-checking status…"))
                    checkRootAccess()
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            maestroReinstallRunning = false,
                            maestroReinstallProgress = null,
                            maestroReinstallError = err.message ?: "Failed to fetch or re-install maestro-su.",
                            maestroBundleInfo = bundle
                        )
                    }
                    _events.emit(MaestroUiEvent.ShowMessage("maestro-su re-install failed."))
                }
            )
        }
    }

    fun refreshMaestroPolicies() {
        refreshSuperuserData()
    }

    fun refreshSuperuserData() {
        val access = _uiState.value.rootAccess
        val su = access.suPathFound ?: return
        if (access.status != RootStatusLevel.GRANTED) return
        _uiState.update { it.copy(superuserLoading = true) }
        viewModelScope.launch {
            val suPolicies = maestroSuEngine.loadSuperuserPolicies(su)
            val suLogs = maestroSuEngine.loadRequestLogs(su)
            _uiState.update {
                it.copy(
                    superuserLoading = false,
                    superuserPolicies = suPolicies,
                    superuserLogs = suLogs,
                    maestroPolicies = suPolicies.map { p ->
                        MaestroSuPolicyEntry(
                            uid = p.uid,
                            allow = p.decision == SuPolicyDecision.ALLOW && p.rememberForever
                        )
                    }
                )
            }
        }
    }

    fun updateSuperuserPolicy(
        uid: Int,
        decision: SuPolicyDecision,
        rememberForever: Boolean,
        appName: String = ""
    ) {
        val su = _uiState.value.rootAccess.suPathFound ?: return
        viewModelScope.launch {
            val res = maestroSuEngine.saveSuperuserPolicy(su, uid, decision, rememberForever, appName)
            res.fold(
                onSuccess = { msg ->
                    _events.emit(MaestroUiEvent.ShowMessage(msg))
                    refreshSuperuserData()
                    val mirrored = _uiState.value.superuserPolicies.map {
                        BackupSuPolicyEntry(
                            uid = it.uid,
                            packageName = it.packageName,
                            appName = it.appName,
                            decisionId = it.decision.id,
                            rememberForever = it.rememberForever,
                            lastUpdatedMs = it.lastUpdatedMs
                        )
                    }
                    preferences.setSuPoliciesBackupJson(SurviveUninstallBackupEngine.encodeSuPolicies(mirrored))
                },
                onFailure = { err ->
                    _events.emit(MaestroUiEvent.ShowMessage(err.message ?: "Policy update failed"))
                }
            )
        }
    }

    fun clearSuperuserLogs() {
        val su = _uiState.value.rootAccess.suPathFound ?: return
        viewModelScope.launch {
            val res = maestroSuEngine.clearRequestLogs(su)
            res.fold(
                onSuccess = { msg ->
                    _events.emit(MaestroUiEvent.ShowMessage(msg))
                    refreshSuperuserData()
                },
                onFailure = { err ->
                    _events.emit(MaestroUiEvent.ShowMessage(err.message ?: "Could not clear log"))
                }
            )
        }
    }

    fun restoreMagiskSu() {
        val su = _uiState.value.rootAccess.suPathFound ?: return
        viewModelScope.launch {
            val res = maestroSuEngine.restoreMagiskSu(su)
            res.fold(
                onSuccess = { msg ->
                    _events.emit(MaestroUiEvent.ShowMessage(msg))
                    checkRootAccess()
                },
                onFailure = { err ->
                    _events.emit(MaestroUiEvent.ShowMessage(err.message ?: "Restore failed"))
                }
            )
        }
    }

    // --- Life Saver Feature 4: Stock Partition Dumper & Vault ---
    fun scanPartitionVault() {
        val access = _uiState.value.rootAccess
        val su = access.suPathFound ?: return
        if (access.status != RootStatusLevel.GRANTED) return
        _uiState.update {
            it.copy(
                partitionVaultState = it.partitionVaultState.copy(
                    isScanning = true,
                    lastError = null
                )
            )
        }
        viewModelScope.launch {
            val res = PartitionVaultManager.scanVault(su)
            res.fold(
                onSuccess = { scan ->
                    _uiState.update {
                        it.copy(
                            partitionVaultState = it.partitionVaultState.copy(
                                isScanning = false,
                                activeSlot = scan.activeSlot,
                                byNameDir = scan.byNameDir,
                                discoveredPartitions = scan.partitions,
                                backups = scan.backups,
                                lastError = null
                            )
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            partitionVaultState = it.partitionVaultState.copy(
                                isScanning = false,
                                lastError = err.message ?: "Partition scan failed"
                            )
                        )
                    }
                }
            )
        }
    }

    fun dumpSinglePartition(entry: PartitionBlockEntry) {
        val access = _uiState.value.rootAccess
        val su = access.suPathFound ?: return
        if (access.status != RootStatusLevel.GRANTED || _uiState.value.partitionVaultState.dumpingPartition != null) return
        val deviceCode = _uiState.value.deviceReport?.deviceCode ?: "device"
        _uiState.update {
            it.copy(
                partitionVaultState = it.partitionVaultState.copy(
                    dumpingPartition = entry.name,
                    lastError = null,
                    lastStatusMessage = null
                )
            )
        }
        viewModelScope.launch {
            val res = PartitionVaultManager.dumpPartition(su, entry, deviceCode)
            res.fold(
                onSuccess = { dump ->
                    val sizeLabel = "${formatBytesShort(dump.sizeBytes)} (${if (dump.sizeVerified) "size verified" else "size mismatch!"})"
                    val status = when {
                        !dump.sizeVerified -> "Backed up ${dump.entry.name} ($sizeLabel) — retry dump!"
                        dump.verified -> "Backed up ${dump.entry.name} • $sizeLabel • SHA-256 OK (${dump.backupSha256.take(12)}…)"
                        dump.backupSha256.isBlank() -> "Backed up ${dump.entry.name} • $sizeLabel (sha256sum unavailable)."
                        else -> "Backed up ${dump.entry.name} • $sizeLabel, but SHA-256 MISMATCHED — retry dump!"
                    }
                    val hasError = !dump.sizeVerified || (!dump.verified && dump.backupSha256.isNotBlank())
                    _uiState.update {
                        it.copy(
                            partitionVaultState = it.partitionVaultState.copy(
                                dumpingPartition = null,
                                lastStatusMessage = if (!hasError) status else null,
                                lastError = if (hasError) status else null
                            )
                        )
                    }
                    _events.emit(MaestroUiEvent.ShowMessage(status))
                    scanPartitionVault()
                },
                onFailure = { err ->
                    val msg = err.message ?: "Failed to dump ${entry.name}"
                    _uiState.update {
                        it.copy(
                            partitionVaultState = it.partitionVaultState.copy(
                                dumpingPartition = null,
                                lastError = msg
                            )
                        )
                    }
                    _events.emit(MaestroUiEvent.ShowMessage(msg))
                }
            )
        }
    }

    fun dumpRecommendedPartitions() {
        val access = _uiState.value.rootAccess
        val su = access.suPathFound ?: return
        if (access.status != RootStatusLevel.GRANTED || _uiState.value.partitionVaultState.dumpingPartition != null) return
        val targets = _uiState.value.partitionVaultState.discoveredPartitions.filter { it.isRecommended }
        if (targets.isEmpty()) return
        val deviceCode = _uiState.value.deviceReport?.deviceCode ?: "device"
        viewModelScope.launch {
            var verifiedCount = 0
            var dumpedCount = 0
            for (entry in targets) {
                _uiState.update {
                    it.copy(
                        partitionVaultState = it.partitionVaultState.copy(
                            dumpingPartition = entry.name,
                            lastError = null
                        )
                    )
                }
                val res = PartitionVaultManager.dumpPartition(su, entry, deviceCode)
                res.onSuccess { d ->
                    dumpedCount++
                    if (d.verified) verifiedCount++
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(
                            partitionVaultState = it.partitionVaultState.copy(
                                dumpingPartition = null,
                                lastError = "Failed on ${entry.name}: ${err.message}"
                            )
                        )
                    }
                    _events.emit(MaestroUiEvent.ShowMessage("Dump failed on ${entry.name}"))
                    scanPartitionVault()
                    return@launch
                }
            }
            val summary = "Backed up $dumpedCount active partition(s) ($verifiedCount SHA-256 + size verified) to ${PartitionVaultManager.BACKUP_DIR}/."
            _uiState.update {
                it.copy(
                    partitionVaultState = it.partitionVaultState.copy(
                        dumpingPartition = null,
                        lastStatusMessage = summary
                    )
                )
            }
            _events.emit(MaestroUiEvent.ShowMessage(summary))
            scanPartitionVault()
        }
    }

    private fun formatBytesShort(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1.0) String.format(java.util.Locale.US, "%.1f MB", mb)
        else String.format(java.util.Locale.US, "%.0f KB", bytes / 1024.0)
    }

    fun verifyVaultBackup(backup: PartitionBackupEntry) {
        val su = _uiState.value.rootAccess.suPathFound ?: return
        _uiState.update {
            it.copy(
                partitionVaultState = it.partitionVaultState.copy(
                    verifyingPath = backup.filePath,
                    lastError = null
                )
            )
        }
        viewModelScope.launch {
            val res = PartitionVaultManager.verifyBackup(su, backup)
            res.fold(
                onSuccess = { (ok, msg) ->
                    _uiState.update {
                        it.copy(
                            partitionVaultState = it.partitionVaultState.copy(
                                verifyingPath = null,
                                lastStatusMessage = if (ok) msg else null,
                                lastError = if (!ok) msg else null
                            )
                        )
                    }
                    _events.emit(MaestroUiEvent.ShowMessage(msg))
                },
                onFailure = { err ->
                    val msg = err.message ?: "Verify failed"
                    _uiState.update {
                        it.copy(
                            partitionVaultState = it.partitionVaultState.copy(
                                verifyingPath = null,
                                lastError = msg
                            )
                        )
                    }
                    _events.emit(MaestroUiEvent.ShowMessage(msg))
                }
            )
        }
    }

    fun deleteVaultBackup(backup: PartitionBackupEntry) {
        val su = _uiState.value.rootAccess.suPathFound ?: return
        viewModelScope.launch {
            val res = PartitionVaultManager.deleteBackup(su, backup)
            res.fold(
                onSuccess = { msg ->
                    _uiState.update {
                        it.copy(partitionVaultState = it.partitionVaultState.copy(lastStatusMessage = msg))
                    }
                    _events.emit(MaestroUiEvent.ShowMessage(msg))
                    scanPartitionVault()
                },
                onFailure = { err ->
                    _events.emit(MaestroUiEvent.ShowMessage(err.message ?: "Delete failed"))
                }
            )
        }
    }

    fun setMaestroUidPolicy(uid: Int, allow: Boolean) {
        updateSuperuserPolicy(
            uid = uid,
            decision = if (allow) SuPolicyDecision.ALLOW else SuPolicyDecision.DENY,
            rememberForever = true
        )
    }

    fun copyMaestroAsset(assetPath: String, label: String) {
        viewModelScope.launch {
            val text = maestroSuEngine.readAssetText(assetPath)
            if (text.isNotBlank()) {
                _events.emit(MaestroUiEvent.CopyCommand(text, label))
            } else {
                _events.emit(MaestroUiEvent.ShowMessage("Asset unavailable: $assetPath"))
            }
        }
    }

    fun setShellRunAsRoot(asRoot: Boolean) {
        _uiState.update {
            it.copy(
                shellRunAsRoot = asRoot,
                shellBackend = if (asRoot) ShellExecutionBackend.ROOT else ShellExecutionBackend.USER
            )
        }
    }

    fun setShellBackend(backend: ShellExecutionBackend) {
        _uiState.update {
            it.copy(
                shellBackend = backend,
                shellRunAsRoot = backend == ShellExecutionBackend.ROOT
            )
        }
        verifyShellSessionPrivilege()
    }

    fun selectTechnicianSection(section: TechnicianSection?) {
        _uiState.update {
            it.copy(
                activeTechnicianSection = section,
                activeMaterialTab = if (section != null) MaterialTab.HOME else it.activeMaterialTab
            )
        }
    }

    fun showMessage(message: String) {
        viewModelScope.launch { _events.emit(MaestroUiEvent.ShowMessage(message)) }
    }

    /**
     * Derives effective session privilege ONLY from an actual `id` execution against the
     * active backend (never from merely detecting an installed root manager or service).
     */
    fun verifyShellSessionPrivilege() {
        val stateNow = _uiState.value
        val access = stateNow.rootAccess
        val shizuku = stateNow.shizukuState
        val resolvedBackend = when (stateNow.shellBackend) {
            ShellExecutionBackend.AUTO -> when {
                access.status == RootStatusLevel.GRANTED -> ShellExecutionBackend.ROOT
                shizuku.isReady -> ShellExecutionBackend.SHIZUKU
                else -> ShellExecutionBackend.USER
            }
            ShellExecutionBackend.ROOT -> if (access.status == RootStatusLevel.GRANTED) ShellExecutionBackend.ROOT else ShellExecutionBackend.USER
            ShellExecutionBackend.SHIZUKU -> if (shizuku.isReady) ShellExecutionBackend.SHIZUKU else ShellExecutionBackend.USER
            ShellExecutionBackend.USER -> ShellExecutionBackend.USER
        }
        verifySessionJob?.cancel()
        verifySessionJob = viewModelScope.launch {
            val verified = withContext(Dispatchers.IO) {
                val idRaw = when (resolvedBackend) {
                    ShellExecutionBackend.SHIZUKU -> {
                        val out = shizukuShellManager.execute("id", timeoutSec = 6L)
                        if (out.exitCode == 0) out.stdout.trim() else ""
                    }
                    ShellExecutionBackend.ROOT -> {
                        val res = rootShellManager.executeCommand(
                            command = "id",
                            asRoot = true,
                            suPath = access.suPathFound,
                            legacySuEnabled = stateNow.legacySuEnabled
                        )
                        if (res.exitCode == 0) res.stdout.trim() else ""
                    }
                    else -> {
                        val res = rootShellManager.executeCommand(
                            command = "id",
                            asRoot = false,
                            suPath = null,
                            legacySuEnabled = false
                        )
                        if (res.exitCode == 0) res.stdout.trim() else ""
                    }
                }
                val parsedUid = Regex("""uid=(\d+)""").find(idRaw)?.groupValues?.get(1)?.toIntOrNull()
                val level = when {
                    parsedUid == 0 -> VerifiedPrivilegeLevel.ROOT
                    resolvedBackend == ShellExecutionBackend.SHIZUKU && parsedUid != null && parsedUid == 2000 ->
                        VerifiedPrivilegeLevel.SHIZUKU
                    parsedUid != null -> VerifiedPrivilegeLevel.NON_ROOT
                    else -> VerifiedPrivilegeLevel.NON_ROOT
                }
                val note = when (level) {
                    VerifiedPrivilegeLevel.ROOT -> "Confirmed uid=0 via executed shell session."
                    VerifiedPrivilegeLevel.SHIZUKU -> "Confirmed Shizuku shell session (uid=$parsedUid)."
                    else -> if (parsedUid != null) "Confirmed non-root sandbox session (uid=$parsedUid)."
                    else "Could not verify elevated privilege; treating session as NON-ROOT."
                }
                VerifiedShellSession(
                    level = level,
                    uid = parsedUid,
                    idOutput = idRaw,
                    backendUsed = resolvedBackend,
                    verifiedAtMs = System.currentTimeMillis(),
                    note = note
                )
            }
            _uiState.update { it.copy(verifiedShellSession = verified) }
        }
    }

    fun refreshShizukuStatus() {
        viewModelScope.launch {
            val fresh = withContext(Dispatchers.IO) { shizukuShellManager.inspectStatus() }
            _uiState.update { it.copy(shizukuState = fresh) }
        }
    }

    fun requestShizukuPermission() {
        val result = shizukuShellManager.requestPermission()
        result.fold(
            onSuccess = { msg ->
                viewModelScope.launch { _events.emit(MaestroUiEvent.ShowMessage(msg)) }
                refreshShizukuStatus()
            },
            onFailure = { err ->
                viewModelScope.launch {
                    _events.emit(MaestroUiEvent.ShowMessage(err.message ?: "Shizuku unavailable"))
                }
            }
        )
    }

    fun openShizukuApp() {
        val ok = shizukuShellManager.openShizukuOrWebsite()
        if (!ok) {
            viewModelScope.launch {
                _events.emit(MaestroUiEvent.ShowMessage("Could not launch Shizuku or browser."))
            }
        }
    }

    fun openFileManagerInMaterial() {
        _uiState.update {
            it.copy(
                activeMaterialTab = MaterialTab.FINDER,
                lifeSaverSection = LifeSaverSection.FILE_MANAGER
            )
        }
        refreshShizukuStatus()
    }

    override fun onCleared() {
        super.onCleared()
        terminalJob?.cancel()
        verifySessionJob?.cancel()
        gameBoostMonitorJob?.cancel()
        autoBackupJob?.cancel()
        shizukuShellManager.unregisterListeners()
        secretLabManager.cancelAll()
        remoteDeviceManager.cancelAll()
        adbTerminalManager.cancelAll()
    }

    fun runShellCommand(command: String) {
        val trimmed = command.trim()
        if (trimmed.isEmpty() || _uiState.value.shellRunning) return
        val stateNow = _uiState.value
        val access = stateNow.rootAccess
        val shizuku = stateNow.shizukuState
        val resolvedBackend = when (stateNow.shellBackend) {
            ShellExecutionBackend.AUTO -> when {
                access.status == RootStatusLevel.GRANTED -> ShellExecutionBackend.ROOT
                shizuku.isReady -> ShellExecutionBackend.SHIZUKU
                else -> ShellExecutionBackend.USER
            }
            ShellExecutionBackend.ROOT -> if (access.status == RootStatusLevel.GRANTED) ShellExecutionBackend.ROOT else ShellExecutionBackend.USER
            ShellExecutionBackend.SHIZUKU -> if (shizuku.isReady) ShellExecutionBackend.SHIZUKU else ShellExecutionBackend.USER
            ShellExecutionBackend.USER -> ShellExecutionBackend.USER
        }
        _uiState.update { it.copy(shellRunning = true) }
        viewModelScope.launch {
            try {
                val entry = try {
                    if (resolvedBackend == ShellExecutionBackend.SHIZUKU) {
                        val startMs = System.currentTimeMillis()
                        val out = shizukuShellManager.execute(trimmed, timeoutSec = 20L)
                        val dur = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                        ShellHistoryEntry(
                            id = System.nanoTime(),
                            command = trimmed,
                            asRoot = shizuku.isRootBacked,
                            exitCode = out.exitCode,
                            stdout = out.stdout.trimEnd(),
                            stderr = out.stderr.trimEnd(),
                            durationMs = dur,
                            backendLabel = if (shizuku.isRootBacked) "SHIZUKU (ROOT)" else "SHIZUKU"
                        )
                    } else {
                        val useRoot = resolvedBackend == ShellExecutionBackend.ROOT
                        val base = rootShellManager.executeCommand(
                            command = trimmed,
                            asRoot = useRoot,
                            suPath = access.suPathFound,
                            legacySuEnabled = stateNow.legacySuEnabled
                        )
                        base.copy(backendLabel = if (useRoot) "ROOT" else "SH")
                    }
                } catch (e: Exception) {
                    ShellHistoryEntry(
                        id = System.nanoTime(),
                        command = trimmed,
                        asRoot = resolvedBackend == ShellExecutionBackend.ROOT,
                        exitCode = -1,
                        stdout = "",
                        stderr = e.message ?: "Command failed unexpectedly.",
                        durationMs = 1L,
                        backendLabel = resolvedBackend.name
                    )
                }
                _uiState.update { state ->
                    val updatedSession = if (trimmed == "id" || trimmed.startsWith("id ")) {
                        val parsedUid = Regex("""uid=(\d+)""").find(entry.stdout)?.groupValues?.get(1)?.toIntOrNull()
                        val level = when {
                            entry.exitCode == 0 && parsedUid == 0 -> VerifiedPrivilegeLevel.ROOT
                            entry.exitCode == 0 && resolvedBackend == ShellExecutionBackend.SHIZUKU && parsedUid == 2000 ->
                                VerifiedPrivilegeLevel.SHIZUKU
                            else -> VerifiedPrivilegeLevel.NON_ROOT
                        }
                        VerifiedShellSession(
                            level = level,
                            uid = parsedUid,
                            idOutput = entry.stdout.take(120),
                            backendUsed = resolvedBackend,
                            verifiedAtMs = System.currentTimeMillis(),
                            note = "Verified from latest 'id' command."
                        )
                    } else state.verifiedShellSession
                    state.copy(
                        shellRunning = false,
                        shellHistory = (listOf(entry) + state.shellHistory).take(25),
                        verifiedShellSession = updatedSession
                    )
                }
            } finally {
                _uiState.update { it.copy(shellRunning = false) }
            }
        }
    }

    fun clearShellHistory() {
        _uiState.update { it.copy(shellHistory = emptyList()) }
    }

    private fun nextTerminalLineId(): Long = ++terminalLineSeq

    fun runTerminalCommand(rawCommand: String) {
        val trimmed = rawCommand.trim()
        if (trimmed.isEmpty()) return
        val stateNow = _uiState.value
        val termNow = stateNow.terminalState
        if (termNow.running) return

        val access = stateNow.rootAccess
        val shizuku = stateNow.shizukuState
        val resolvedBackend = when (stateNow.shellBackend) {
            ShellExecutionBackend.AUTO -> when {
                access.status == RootStatusLevel.GRANTED -> ShellExecutionBackend.ROOT
                shizuku.isReady -> ShellExecutionBackend.SHIZUKU
                else -> ShellExecutionBackend.USER
            }
            ShellExecutionBackend.ROOT -> if (access.status == RootStatusLevel.GRANTED) ShellExecutionBackend.ROOT else ShellExecutionBackend.USER
            ShellExecutionBackend.SHIZUKU -> if (shizuku.isReady) ShellExecutionBackend.SHIZUKU else ShellExecutionBackend.USER
            ShellExecutionBackend.USER -> ShellExecutionBackend.USER
        }
        val isRoot = resolvedBackend == ShellExecutionBackend.ROOT ||
            (resolvedBackend == ShellExecutionBackend.SHIZUKU && shizuku.isRootBacked)
        val isShizuku = resolvedBackend == ShellExecutionBackend.SHIZUKU
        val backendLabel = when (resolvedBackend) {
            ShellExecutionBackend.ROOT -> "ROOT"
            ShellExecutionBackend.SHIZUKU -> if (shizuku.isRootBacked) "SHIZUKU (ROOT)" else "SHIZUKU"
            else -> "SH"
        }
        val promptHeader = "${TerminalSessionEngine.formatPrompt(termNow.cwd, isRoot, isShizuku)} $trimmed"
        val updatedHistory = TerminalSessionEngine.pushHistory(termNow.commandHistory, trimmed)

        // Built-ins run immediately without spawning a shell process
        when (trimmed) {
            "clear", "cls" -> {
                _uiState.update {
                    it.copy(
                        terminalState = it.terminalState.copy(
                            lines = emptyList(),
                            commandHistory = updatedHistory,
                            activeBackendLabel = backendLabel,
                            isRootBacked = isRoot,
                            isShizukuBacked = isShizuku
                        )
                    )
                }
                return
            }
            "reset", "exit" -> {
                resetTerminalSession()
                return
            }
            "help" -> {
                val outLines = listOf(
                    TerminalLine(nextTerminalLineId(), promptHeader, TerminalLineKind.PROMPT),
                    TerminalLine(nextTerminalLineId(), TerminalSessionEngine.buildHelpText(), TerminalLineKind.SYSTEM)
                )
                _uiState.update {
                    it.copy(
                        terminalState = it.terminalState.copy(
                            lines = TerminalSessionEngine.appendLines(it.terminalState.lines, outLines),
                            commandHistory = updatedHistory,
                            lastExitCode = 0,
                            activeBackendLabel = backendLabel,
                            isRootBacked = isRoot,
                            isShizukuBacked = isShizuku
                        )
                    )
                }
                return
            }
            "history" -> {
                val formatted = if (updatedHistory.isEmpty()) "(empty)"
                else updatedHistory.mapIndexed { idx, cmd -> "  ${idx + 1}  $cmd" }.joinToString("\n")
                val outLines = listOf(
                    TerminalLine(nextTerminalLineId(), promptHeader, TerminalLineKind.PROMPT),
                    TerminalLine(nextTerminalLineId(), formatted, TerminalLineKind.STDOUT)
                )
                _uiState.update {
                    it.copy(
                        terminalState = it.terminalState.copy(
                            lines = TerminalSessionEngine.appendLines(it.terminalState.lines, outLines),
                            commandHistory = updatedHistory,
                            lastExitCode = 0,
                            activeBackendLabel = backendLabel,
                            isRootBacked = isRoot,
                            isShizukuBacked = isShizuku
                        )
                    )
                }
                return
            }
        }

        // Handle session-persistent export / unset cleanly
        val envMutation = TerminalSessionEngine.parseExportOrUnset(trimmed)
        if (envMutation != null) {
            val nextEnv = termNow.envVars.toMutableMap().apply {
                if (envMutation.type == EnvMutation.SET) put(envMutation.key, envMutation.value.orEmpty())
                else remove(envMutation.key)
            }.toMap()
            val note = if (envMutation.type == EnvMutation.SET) {
                "export ${envMutation.key}=${envMutation.value.orEmpty()}"
            } else {
                "unset ${envMutation.key}"
            }
            _uiState.update {
                it.copy(
                    terminalState = it.terminalState.copy(
                        envVars = nextEnv,
                        lines = TerminalSessionEngine.appendLines(
                            it.terminalState.lines,
                            listOf(
                                TerminalLine(nextTerminalLineId(), promptHeader, TerminalLineKind.PROMPT),
                                TerminalLine(nextTerminalLineId(), note, TerminalLineKind.SYSTEM)
                            )
                        ),
                        commandHistory = updatedHistory,
                        lastExitCode = 0,
                        activeBackendLabel = backendLabel,
                        isRootBacked = isRoot,
                        isShizukuBacked = isShizuku
                    )
                )
            }
            return
        }

        // Real shell execution wrapped for persistent cwd + env vars + accurate exit code
        val markerToken = "__MAESTRO_TERM_${System.nanoTime()}"
        val wrapped = TerminalSessionEngine.buildWrappedCommand(
            command = trimmed,
            cwd = termNow.cwd,
            previousCwd = termNow.previousCwd,
            envVars = termNow.envVars,
            markerToken = markerToken
        )

        _uiState.update {
            it.copy(
                terminalState = it.terminalState.copy(
                    lines = TerminalSessionEngine.appendLines(
                        it.terminalState.lines,
                        listOf(TerminalLine(nextTerminalLineId(), promptHeader, TerminalLineKind.PROMPT))
                    ),
                    commandHistory = updatedHistory,
                    running = true,
                    activeBackendLabel = backendLabel,
                    isRootBacked = isRoot,
                    isShizukuBacked = isShizuku
                )
            )
        }

        terminalJob?.cancel()
        terminalJob = viewModelScope.launch {
            try {
                val (rawOut, rawErr, rawRc) = if (resolvedBackend == ShellExecutionBackend.SHIZUKU) {
                    val res = shizukuShellManager.execute(wrapped, timeoutSec = 25L)
                    Triple(res.stdout, res.stderr, res.exitCode)
                } else {
                    val useRoot = resolvedBackend == ShellExecutionBackend.ROOT
                    val res = rootShellManager.executeCommand(
                        command = wrapped,
                        asRoot = useRoot,
                        suPath = access.suPathFound,
                        legacySuEnabled = stateNow.legacySuEnabled
                    )
                    Triple(res.stdout, res.stderr, res.exitCode)
                }
                val parsed = TerminalSessionEngine.parseWrappedOutput(
                    rawStdout = rawOut,
                    rawStderr = rawErr,
                    rawExitCode = rawRc,
                    fallbackCwd = termNow.cwd,
                    markerToken = markerToken
                )
                val newLines = mutableListOf<TerminalLine>()
                if (parsed.stdout.isNotEmpty()) {
                    newLines += TerminalLine(nextTerminalLineId(), parsed.stdout, TerminalLineKind.STDOUT)
                }
                if (parsed.stderr.isNotEmpty()) {
                    newLines += TerminalLine(nextTerminalLineId(), parsed.stderr, TerminalLineKind.STDERR)
                }
                if (parsed.exitCode != 0) {
                    newLines += TerminalLine(nextTerminalLineId(), "[exit ${parsed.exitCode}]", TerminalLineKind.EXIT_ERROR)
                }
                _uiState.update { state ->
                    val nextPrevCwd = if (parsed.newCwd != termNow.cwd) termNow.cwd else termNow.previousCwd
                    val updatedSession = if (trimmed == "id" || trimmed.startsWith("id ")) {
                        val parsedUid = Regex("""uid=(\d+)""").find(parsed.stdout)?.groupValues?.get(1)?.toIntOrNull()
                        val level = when {
                            parsed.exitCode == 0 && parsedUid == 0 -> VerifiedPrivilegeLevel.ROOT
                            parsed.exitCode == 0 && isShizuku && parsedUid == 2000 -> VerifiedPrivilegeLevel.SHIZUKU
                            else -> VerifiedPrivilegeLevel.NON_ROOT
                        }
                        VerifiedShellSession(
                            level = level,
                            uid = parsedUid,
                            idOutput = parsed.stdout.take(120),
                            backendUsed = resolvedBackend,
                            verifiedAtMs = System.currentTimeMillis(),
                            note = "Verified from latest terminal 'id' command."
                        )
                    } else state.verifiedShellSession
                    state.copy(
                        verifiedShellSession = updatedSession,
                        terminalState = state.terminalState.copy(
                            cwd = parsed.newCwd,
                            previousCwd = nextPrevCwd,
                            lines = TerminalSessionEngine.appendLines(state.terminalState.lines, newLines),
                            running = false,
                            lastExitCode = parsed.exitCode,
                            activeBackendLabel = backendLabel,
                            isRootBacked = isRoot,
                            isShizukuBacked = isShizuku
                        )
                    )
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                _uiState.update { state ->
                    state.copy(
                        terminalState = state.terminalState.copy(
                            lines = TerminalSessionEngine.appendLines(
                                state.terminalState.lines,
                                listOf(TerminalLine(nextTerminalLineId(), "^C (interrupted)", TerminalLineKind.EXIT_ERROR))
                            ),
                            running = false,
                            lastExitCode = 130
                        )
                    )
                }
                throw ce
            }
        }
    }

    fun stopTerminalCommand() {
        terminalJob?.cancel()
        terminalJob = null
    }

    fun clearTerminal() {
        _uiState.update {
            it.copy(
                terminalState = it.terminalState.copy(
                    lines = emptyList(),
                    lastExitCode = null
                )
            )
        }
    }

    fun resetTerminalSession() {
        terminalJob?.cancel()
        terminalJob = null
        _uiState.update { state ->
            state.copy(
                terminalState = TerminalSessionState(
                    cwd = initialHomePath,
                    commandHistory = state.terminalState.commandHistory,
                    lines = TerminalSessionState.initialBanner() + listOf(
                        TerminalLine(nextTerminalLineId(), "Session reset to ${TerminalSessionEngine.shortDisplayPath(initialHomePath)}.", TerminalLineKind.SYSTEM)
                    )
                )
            )
        }
    }

    fun executePowerAction(action: PowerAction) {
        val access = _uiState.value.rootAccess
        if (access.status != RootStatusLevel.GRANTED) {
            viewModelScope.launch {
                _events.emit(MaestroUiEvent.ShowMessage("Root access required for ${action.label}."))
            }
            return
        }
        viewModelScope.launch {
            val res = rootShellManager.executePowerAction(action, access.suPathFound)
            res.fold(
                onSuccess = { _events.emit(MaestroUiEvent.ShowMessage(it)) },
                onFailure = { _events.emit(MaestroUiEvent.ShowMessage(it.message ?: "Power command failed")) }
            )
        }
    }

    fun requestUnroot() {
        val access = _uiState.value.rootAccess
        if (access.status != RootStatusLevel.GRANTED || _uiState.value.unrootRunning) return
        _uiState.update { it.copy(unrootRunning = true, unrootOutput = null) }
        viewModelScope.launch {
            val res = rootShellManager.unrootDevice(access)
            res.fold(
                onSuccess = { output ->
                    _uiState.update { it.copy(unrootRunning = false, unrootOutput = output) }
                    _events.emit(MaestroUiEvent.ShowMessage("Unroot routine finished — review output below."))
                    refreshInstalledModules()
                },
                onFailure = { err ->
                    val msg = err.message ?: "Unroot command failed."
                    _uiState.update { it.copy(unrootRunning = false, unrootOutput = msg) }
                    _events.emit(MaestroUiEvent.ShowMessage("Unroot exited with error."))
                }
            )
        }
    }

    fun clearUnrootOutput() {
        _uiState.update { it.copy(unrootOutput = null) }
    }

    fun inspectModuleZip(uri: Uri) {
        _uiState.update { it.copy(moduleZipState = ModuleZipState.Inspecting) }
        viewModelScope.launch {
            val res = rootShellManager.inspectModuleZip(uri)
            res.fold(
                onSuccess = { info ->
                    _uiState.update { it.copy(moduleZipState = ModuleZipState.Inspected(info)) }
                    _events.emit(MaestroUiEvent.ShowMessage("Loaded ${info.moduleName ?: info.fileName}"))
                },
                onFailure = { err ->
                    val msg = err.message ?: "Unable to inspect selected ZIP."
                    _uiState.update { it.copy(moduleZipState = ModuleZipState.Error(msg)) }
                    _events.emit(MaestroUiEvent.ShowMessage(msg))
                }
            )
        }
    }

    fun installInspectedModuleZip() {
        val current = _uiState.value.moduleZipState
        val info = when (current) {
            is ModuleZipState.Inspected -> current.info
            is ModuleZipState.InstallFinished -> current.info
            else -> return
        }
        val access = _uiState.value.rootAccess
        _uiState.update { it.copy(moduleZipState = ModuleZipState.Installing(info)) }
        viewModelScope.launch {
            val (code, output) = rootShellManager.installModuleZip(info, access)
            _uiState.update {
                it.copy(moduleZipState = ModuleZipState.InstallFinished(info, code, output))
            }
            if (code == 0) {
                // Archive module ZIP locally so Survive-Uninstall backup captures it.
                withContext(Dispatchers.IO) {
                    runCatching {
                        SurviveUninstallBackupEngine.archiveInstalledModuleZip(
                            context = getApplication(),
                            moduleId = info.moduleId ?: info.fileName.removeSuffix(".zip"),
                            sourceUri = Uri.parse(info.uriString),
                            displayName = info.moduleName ?: info.fileName,
                            version = info.moduleVersion ?: "?"
                        )
                    }
                }
                _events.emit(MaestroUiEvent.ShowMessage("Module installed! Reboot to activate."))
                refreshInstalledModules()
                scheduleAutoBackup("module install")
            } else {
                _events.emit(MaestroUiEvent.ShowMessage("Install exited with code $code"))
            }
        }
    }

    fun clearModuleZipState() {
        _uiState.update { it.copy(moduleZipState = ModuleZipState.Idle) }
    }

    // --- Live Web Module Store ---
    fun selectModuleCategory(category: ModuleStoreCategory) {
        _uiState.update { it.copy(moduleStoreCategory = category) }
        loadModuleStore(category = category, query = _uiState.value.moduleStoreSearchQuery)
    }

    fun setModuleSearchQuery(query: String) {
        _uiState.update { it.copy(moduleStoreSearchQuery = query) }
    }

    fun loadModuleStore(
        category: ModuleStoreCategory = _uiState.value.moduleStoreCategory,
        query: String = _uiState.value.moduleStoreSearchQuery,
        forceRefresh: Boolean = false
    ) {
        _uiState.update { it.copy(moduleStoreState = ModuleStoreLoadState.Loading) }
        viewModelScope.launch {
            val res = ModuleStoreService.fetchModules(category, query, forceRefresh)
            res.fold(
                onSuccess = { (items, summary) ->
                    _uiState.update {
                        it.copy(
                            moduleStoreState = ModuleStoreLoadState.Ready(
                                items = items,
                                sourceSummary = summary,
                                checkedAtMs = System.currentTimeMillis()
                            )
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            moduleStoreState = ModuleStoreLoadState.Error(
                                err.message ?: "Could not reach GitHub API."
                            )
                        )
                    }
                }
            )
        }
    }

    fun downloadModuleZip(module: StoreModuleItem) {
        val url = module.directDownloadUrl ?: module.releasePageUrl
        if (module.directDownloadUrl != null) {
            val safeName = module.assetName?.takeIf { it.isNotBlank() } ?: "${module.name}-${module.latestVersion}.zip"
            viewModelScope.launch {
                _events.emit(MaestroUiEvent.DownloadFile(url, safeName, "${module.name} ${module.latestVersion}"))
            }
        } else {
            openExternalUrl(url)
        }
    }

    suspend fun executeShizukuReadOnly(command: String): String? = withContext(Dispatchers.IO) {
        val out = shizukuShellManager.execute(command, timeoutSec = 10L)
        if (out.exitCode == 0) out.stdout else null
    }

    // --- v1.3.9 Stable: File Encryption first-time warning ---
    fun markEncryptionWarningSeen() {
        _uiState.update { it.copy(encryptionWarningSeen = true) }
        viewModelScope.launch { preferences.setEncryptionWarningSeen(true) }
    }

    // --- v1.3.9.2: Built-in 3-Tier Game Booster (No-Root + Shizuku + Root) ---
    fun openGameBooster() {
        _uiState.update { it.copy(gameBoosterOpen = true, activeTechnicianSection = null) }
        if (!_uiState.value.gameBooster.appsLoaded) {
            loadGameBoosterApps()
        } else {
            refreshGameBoosterEnvironment()
        }
        refreshGameBoosterTemp()
    }

    fun closeGameBooster() {
        _uiState.update { it.copy(gameBoosterOpen = false) }
    }

    fun loadGameBoosterApps() {
        viewModelScope.launch {
            _uiState.update { it.copy(gameBooster = it.gameBooster.copy(busy = true)) }
            val apps = GameBoosterEngine.loadLaunchableApps(getApplication())
            _uiState.update {
                it.copy(
                    gameBooster = it.gameBooster.copy(
                        apps = apps,
                        appsLoaded = true,
                        busy = false
                    )
                )
            }
            refreshGameBoosterEnvironment()
        }
    }

    fun refreshGameBoosterEnvironment() {
        viewModelScope.launch(Dispatchers.IO) {
            val ctx = getApplication<Application>()
            val state = _uiState.value
            val tier = GameBoosterEngine.detectTier(
                isRooted = state.rootAccess.status == RootStatusLevel.GRANTED,
                shizukuReady = state.shizukuState.isReady,
                adbReady = state.adbTerminal.isConnected
            )
            val perms = GameBoosterEngine.checkPermissions(ctx)
            val shizukuInstalled = GameBoosterEngine.isShizukuInstalled(ctx)
            val stats = GameBoosterEngine.readDeviceQuickStats(ctx)
            val bgApps = GameBoosterEngine.loadBackgroundAppSuggestions(
                context = ctx,
                targetPkg = state.gameBooster.activeSnapshot?.packageName,
                existingApps = state.gameBooster.apps
            )
            _uiState.update {
                it.copy(
                    gameBooster = it.gameBooster.copy(
                        tier = tier,
                        permissions = perms,
                        shizukuInstalled = shizukuInstalled,
                        quickStats = stats,
                        backgroundApps = bgApps,
                        hudActive = com.example.data.repository.GameHudOverlayController.active
                    )
                )
            }
        }
    }

    fun updateGameBoosterSettings(settings: com.example.data.model.GameBoosterSettings) {
        val prevOffset = _uiState.value.gameBooster.settings.hudTopOffsetDp
        _uiState.update { it.copy(gameBooster = it.gameBooster.copy(settings = settings)) }
        if (prevOffset != settings.hudTopOffsetDp) {
            viewModelScope.launch { preferences.clearGameBoosterHudSavedY() }
            if (com.example.data.repository.GameHudOverlayController.active) {
                com.example.data.repository.GameHudOverlayController.applyTopOffsetDp(getApplication(), settings.hudTopOffsetDp)
            }
        }
        viewModelScope.launch {
            preferences.setGameBoosterSettings(
                hudEnabled = settings.hudEnabled,
                dndEnabled = settings.dndEnabled,
                displayLockEnabled = settings.displayLockEnabled,
                freezeBackgroundApps = settings.freezeBackgroundApps,
                aotCompileGame = settings.aotCompileGame,
                hudTopOffsetDp = settings.hudTopOffsetDp
            )
        }
    }

    fun readPrivilegedThermalsSync(cmd: String): String? {
        val state = _uiState.value
        val suPath = state.rootAccess.suPathFound
        if (state.rootAccess.status == RootStatusLevel.GRANTED && !suPath.isNullOrBlank()) {
            val res = runSuScriptCompat(suPath, cmd, 5L)
            if (res.stdout.isNotBlank()) return res.stdout
        }
        if (state.shizukuState.isReady) {
            val res = ShizukuShellManager.runShizukuCommandSync(cmd, 5L)
            if (res.stdout.isNotBlank()) return res.stdout
        }
        if (state.adbTerminal.isConnected) {
            val res = adbTerminalManager.runShellSyncForGameBooster(cmd, 5L)
            if (res.stdout.isNotBlank()) return res.stdout
        }
        return null
    }

    fun setRootModeSafeguardEnabled(enabled: Boolean) {
        _uiState.update {
            it.copy(
                gameBooster = it.gameBooster.copy(
                    rootModeSafeguardEnabled = enabled
                )
            )
        }
        viewModelScope.launch {
            preferences.setRootModeSafeguardEnabled(enabled)
            val msg = if (enabled) {
                "Root Mode Safeguard enabled."
            } else {
                "WARNING: Root Mode Safeguard disabled. Hardware thermal & critical system guards stay active."
            }
            _events.emit(MaestroUiEvent.ShowMessage(msg))
        }
    }

    fun setMakeSafeguardEasier(enabled: Boolean) {
        // Intentionally updates ONLY the shortcut visibility flag — never alters rootModeSafeguardEnabled.
        _uiState.update {
            it.copy(
                gameBooster = it.gameBooster.copy(
                    makeSafeguardEasier = enabled
                )
            )
        }
        viewModelScope.launch {
            preferences.setMakeSafeguardEasier(enabled)
        }
    }

    fun clearGameBoosterCache() {
        viewModelScope.launch(Dispatchers.IO) {
            val ctx = getApplication<Application>()
            val freedBytes = GameBoosterEngine.clearMaestroCache(ctx)
            val stats = GameBoosterEngine.readDeviceQuickStats(ctx)
            val freedLabel = when {
                freedBytes >= 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f MB", freedBytes / (1024.0 * 1024.0))
                freedBytes >= 1024L -> "${freedBytes / 1024L} KB"
                else -> "$freedBytes B"
            }
            val msg = if (freedBytes > 0L) {
                "Cleared $freedLabel from Rooting Maestro's own cache."
            } else {
                "Rooting Maestro's cache is already clean."
            }
            _uiState.update {
                it.copy(
                    gameBooster = it.gameBooster.copy(
                        quickStats = stats,
                        statusBanner = msg
                    )
                )
            }
            _events.emit(MaestroUiEvent.ShowMessage(msg))
        }
    }

    fun stopGameBoosterHud() {
        com.example.data.repository.GameHudOverlayController.stop(getApplication())
        _uiState.update { it.copy(gameBooster = it.gameBooster.copy(hudActive = false)) }
    }

    fun openAppInfoSettings(packageName: String) {
        runCatching {
            val ctx = getApplication<Application>()
            val intent = android.content.Intent(
                android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                android.net.Uri.parse("package:$packageName")
            ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(intent)
        }.onFailure {
            viewModelScope.launch { _events.emit(MaestroUiEvent.ShowMessage("Unable to open App Info for $packageName.")) }
        }
    }

    fun openShizukuPlayStore() {
        val ctx = getApplication<Application>()
        val openedMarket = runCatching {
            val market = android.content.Intent(
                android.content.Intent.ACTION_VIEW,
                android.net.Uri.parse(GameBoosterEngine.SHIZUKU_MARKET_URI)
            ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(market)
        }.isSuccess
        if (!openedMarket) {
            runCatching {
                val web = android.content.Intent(
                    android.content.Intent.ACTION_VIEW,
                    android.net.Uri.parse(GameBoosterEngine.SHIZUKU_HTTPS_URI)
                ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                ctx.startActivity(web)
            }.onFailure {
                viewModelScope.launch { _events.emit(MaestroUiEvent.ShowMessage("Could not open Play Store for Shizuku.")) }
            }
        }
    }

    fun openGameBoosterPermissionSettings(kind: String) {
        val ctx = getApplication<Application>()
        val pkgUri = android.net.Uri.parse("package:${ctx.packageName}")
        val intent = when (kind) {
            "overlay" -> android.content.Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkgUri)
            "dnd" -> android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            "write_settings" -> android.content.Intent(android.provider.Settings.ACTION_MANAGE_WRITE_SETTINGS, pkgUri)
            "usage_stats" -> android.content.Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS)
            else -> return
        }.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { ctx.startActivity(intent) }.onFailure {
            viewModelScope.launch {
                _events.emit(MaestroUiEvent.ShowMessage("Open Android Settings to grant this permission manually."))
            }
        }
    }

    fun launchGameOnly(app: InstalledBoostApp) {
        launchTargetApp(app.packageName)
        viewModelScope.launch {
            _events.emit(MaestroUiEvent.ShowMessage("Launching ${app.appLabel}..."))
        }
    }

    fun refreshGameBoosterTemp() {
        viewModelScope.launch(Dispatchers.IO) {
            val temp = GameBoosterEngine.readCurrentTempC(getApplication())
            val decision = GameBoosterEngine.evaluateThermalGuard(temp)
            _uiState.update {
                it.copy(
                    gameBooster = it.gameBooster.copy(
                        currentTempC = temp,
                        thermalDecision = decision
                    )
                )
            }
        }
    }

    fun saveGameProfile(config: GameProfileConfig) {
        val updatedProfiles = _uiState.value.gameBooster.profiles.toMutableMap().apply {
            put(config.packageName, config)
        }
        _uiState.update {
            it.copy(
                gameBooster = it.gameBooster.copy(
                    profiles = updatedProfiles,
                    statusBanner = "Saved ${config.profile.title} profile for ${config.appLabel}."
                )
            )
        }
        viewModelScope.launch {
            preferences.setGameBoosterProfilesJson(GameBoosterEngine.encodeProfiles(updatedProfiles))
            scheduleAutoBackup("Game Booster profile change")
        }
    }

    fun boostAndLaunchGame(app: InstalledBoostApp) {
        val state = _uiState.value
        val isRooted = state.rootAccess.status == RootStatusLevel.GRANTED
        val shizukuReady = state.shizukuState.isReady
        val adbReady = state.adbTerminal.isConnected
        val tier = GameBoosterEngine.detectTier(isRooted, shizukuReady, adbReady)
        val suPath = state.rootAccess.suPathFound ?: "su"
        val config = state.gameBooster.profiles[app.packageName]
            ?: GameProfileConfig(app.packageName, app.appLabel, GameBoostProfile.BALANCED)
        val settings = state.gameBooster.settings

        val backendLabel = when (tier) {
            com.example.data.model.GameBoosterTier.ROOT -> state.rootAccess.providerName.ifBlank { "SU" }
            com.example.data.model.GameBoosterTier.SHIZUKU -> "Shizuku"
            com.example.data.model.GameBoosterTier.ADB -> "ADB"
            com.example.data.model.GameBoosterTier.NO_ROOT -> "No-Root"
        }

        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val statusStart = when (tier) {
                com.example.data.model.GameBoosterTier.NO_ROOT -> "Applying No-Root session optimizations for ${app.appLabel}..."
                com.example.data.model.GameBoosterTier.ADB -> "Applying local ADB boost (uid=2000) for ${app.appLabel}..."
                com.example.data.model.GameBoosterTier.SHIZUKU -> "Applying Shizuku boost for ${app.appLabel}..."
                com.example.data.model.GameBoosterTier.ROOT -> "Applying ${config.profile.title} boost for ${app.appLabel}..."
            }
            _uiState.update {
                it.copy(gameBooster = it.gameBooster.copy(busy = true, tier = tier, statusBanner = statusStart))
            }

            // If another game was previously boosted, restore it cleanly first
            state.gameBooster.activeSnapshot?.let { prev ->
                com.example.data.repository.GameHudOverlayController.stop(ctx)
                val restoreLogs = GameBoosterEngine.restoreBoost(
                    snapshot = prev,
                    reason = "Switched game",
                    isRooted = isRooted,
                    shizukuReady = shizukuReady,
                    execRoot = { cmd -> runSuScriptCompat(suPath, cmd, 15L) },
                    execShizuku = { cmd -> ShizukuShellManager.runShizukuCommandSync(cmd, 15L) },
                    context = ctx,
                    adbReady = adbReady,
                    execAdb = { cmd -> adbTerminalManager.runShellSyncForGameBooster(cmd, 15L) }
                )
                appendBoostLogs(restoreLogs)
            }

            val result = GameBoosterEngine.applyBoost(
                context = ctx,
                config = config,
                isRooted = isRooted,
                shizukuReady = shizukuReady,
                backendLabel = backendLabel,
                settings = settings,
                safeguardEnabled = state.gameBooster.rootModeSafeguardEnabled,
                execRoot = { cmd -> runSuScriptCompat(suPath, cmd, 15L) },
                execShizuku = { cmd -> ShizukuShellManager.runShizukuCommandSync(cmd, 15L) },
                adbReady = adbReady,
                execAdb = { cmd -> adbTerminalManager.runShellSyncForGameBooster(cmd, 15L) }
            )

            // Hold low-latency Wi-Fi lock during Shizuku / ADB gaming sessions
            if (tier == com.example.data.model.GameBoosterTier.SHIZUKU || tier == com.example.data.model.GameBoosterTier.ADB) {
                com.example.data.repository.GameHudOverlayController.acquireWifiLock(ctx)
            }

            // Show optional read-only HUD overlay when enabled and permitted
            var hudShown = false
            if (settings.hudEnabled) {
                hudShown = com.example.data.repository.GameHudOverlayController.show(
                    context = ctx,
                    tierShortLabel = tier.shortLabel,
                    topOffsetDp = settings.hudTopOffsetDp,
                    execPrivileged = { cmd -> readPrivilegedThermalsSync(cmd) },
                    onPositionChanged = { x, y ->
                        viewModelScope.launch { preferences.setGameBoosterHudPosition(x, y) }
                    },
                    onClosedByUser = {
                        _uiState.update { s -> s.copy(gameBooster = s.gameBooster.copy(hudActive = false)) }
                    }
                )
                if (!hudShown) {
                    _events.emit(MaestroUiEvent.ShowMessage("Grant Display Over Other Apps permission to show the Live HUD."))
                }
            }

            // Persist restore snapshot immediately so crash/reboot recovery always restores original values
            preferences.setGameBoosterActiveSnapshotJson(GameBoosterEngine.encodeSnapshot(result.snapshot))
            appendBoostLogs(result.logEntries)

            val temp = withContext(Dispatchers.IO) { GameBoosterEngine.readCurrentTempC(ctx) }
            val stats = withContext(Dispatchers.IO) { GameBoosterEngine.readDeviceQuickStats(ctx) }
            _uiState.update {
                it.copy(
                    gameBooster = it.gameBooster.copy(
                        activeSnapshot = result.snapshot,
                        tier = tier,
                        currentTempC = temp,
                        thermalDecision = GameBoosterEngine.evaluateThermalGuard(temp),
                        quickStats = stats,
                        hudActive = hudShown,
                        busy = false,
                        statusBanner = result.summary
                    )
                )
            }

            launchTargetApp(app.packageName)
            startGameBoostMonitor(
                snapshot = result.snapshot,
                requestedMethods = if (tier == com.example.data.model.GameBoosterTier.NO_ROOT) emptySet()
                else GameBoosterEngine.effectiveMethods(config.profile, config.customMethods, isRooted)
            )
        }
    }

    private fun launchTargetApp(packageName: String) {
        runCatching {
            val ctx = getApplication<Application>()
            val launchIntent = ctx.packageManager.getLaunchIntentForPackage(packageName)
            if (launchIntent != null) {
                launchIntent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                ctx.startActivity(launchIntent)
            }
        }
    }

    private fun startGameBoostMonitor(
        snapshot: BoostRestoreSnapshot,
        requestedMethods: Set<com.example.data.model.GameBoostMethod> = emptySet()
    ) {
        gameBoostMonitorJob?.cancel()
        gameBoostMonitorJob = viewModelScope.launch(Dispatchers.IO) {
            var seenRunning = false
            var missedAfterRunning = 0
            var throttledOnce = false
            var postLaunchApplied = false
            var warnedNoPid = false
            var elapsedChecks = 0
            // Grace period for app process to start
            delay(5_000L)
            while (isActive) {
                val stateNow = _uiState.value
                var currentActive = stateNow.gameBooster.activeSnapshot
                if (currentActive == null || currentActive.appliedAtMs != snapshot.appliedAtMs) break

                val isRooted = stateNow.rootAccess.status == RootStatusLevel.GRANTED
                val shizukuReady = stateNow.shizukuState.isReady
                val suPath = stateNow.rootAccess.suPathFound ?: "su"
                val execRoot: (String) -> com.example.data.repository.ShellExecOut =
                    { cmd -> runSuScriptCompat(suPath, cmd, 10L) }
                val execShizuku: (String) -> com.example.data.repository.ShellExecOut =
                    { cmd -> ShizukuShellManager.runShizukuCommandSync(cmd, 10L) }

                // 1. Maestro Thermal Guard check (>45°C -> Balanced, >48°C -> emergency restore + warn)
                val temp = GameBoosterEngine.readCurrentTempC(getApplication())
                val decision = GameBoosterEngine.evaluateThermalGuard(temp)
                _uiState.update {
                    it.copy(
                        gameBooster = it.gameBooster.copy(
                            currentTempC = temp,
                            thermalDecision = decision
                        )
                    )
                }

                when (decision) {
                    ThermalGuardDecision.EMERGENCY_RESTORE -> {
                        val msg = "Thermal Guard (${String.format(java.util.Locale.US, "%.1f", temp)}°C > 48°C): Boost disabled & stock values restored!"
                        // Emit BEFORE cancelling this monitor job so the warning is never dropped.
                        _events.emit(MaestroUiEvent.ShowMessage(msg))
                        undoAllBoosts(reason = "Thermal >48°C", bannerOverride = msg)
                        break
                    }
                    ThermalGuardDecision.THROTTLE_TO_BALANCED -> {
                        if (!throttledOnce && currentActive.profile == GameBoostProfile.MAX_FPS) {
                            throttledOnce = true
                            val balancedSnap = currentActive.copy(profile = GameBoostProfile.BALANCED)
                            if (isRooted) {
                                execRoot(
                                    "for d in /sys/devices/system/cpu/cpu[0-9]*; do " +
                                        "gf=\"\$d/cpufreq/scaling_governor\"; af=\"\$d/cpufreq/scaling_available_governors\"; " +
                                        "[ -w \"\$gf\" ] || continue; " +
                                        "AVAIL=\$(cat \"\$af\" 2>/dev/null); " +
                                        "for CAND in schedutil interactive ondemand conservative; do " +
                                        "case \" \$AVAIL \" in *\" \$CAND \"*) echo \"\$CAND\" > \"\$gf\"; break;; esac; " +
                                        "done; done"
                                )
                            }
                            val entry = BoostLogEntry(
                                id = System.currentTimeMillis(),
                                timestampMs = System.currentTimeMillis(),
                                packageName = currentActive.packageName,
                                category = "Thermal",
                                target = "Maestro Thermal Guard",
                                oldValue = "Max FPS (${String.format(java.util.Locale.US, "%.1f", temp)}°C)",
                                newValue = "Throttled to Balanced",
                                action = "THROTTLED (>45°C)",
                                backendLabel = currentActive.backendLabel
                            )
                            appendBoostLogs(listOf(entry))
                            preferences.setGameBoosterActiveSnapshotJson(GameBoosterEngine.encodeSnapshot(balancedSnap))
                            currentActive = balancedSnap
                            _uiState.update {
                                it.copy(
                                    gameBooster = it.gameBooster.copy(
                                        activeSnapshot = balancedSnap,
                                        statusBanner = "Thermal Guard (${String.format(java.util.Locale.US, "%.1f", temp)}°C > 45°C): Reduced to Balanced."
                                    )
                                )
                            }
                        }
                    }
                    ThermalGuardDecision.KEEP -> Unit
                }

                // 2. Game exit / app switch detection -> post-launch PID tweaks & auto-restore
                val fgCheck = GameBoosterEngine.isForegroundPackageViaUsageStats(getApplication(), snapshot.packageName)
                val procRunning: Boolean = if (isRooted || shizukuReady) {
                    GameBoosterEngine.isGameProcessRunning(
                        packageName = snapshot.packageName,
                        isRooted = isRooted,
                        shizukuReady = shizukuReady,
                        suPath = suPath,
                        execRoot = execRoot,
                        execShizuku = execShizuku
                    )
                } else {
                    fgCheck ?: true
                }
                val switchedAway = fgCheck == false
                val running = procRunning && !switchedAway
                val hasUsageCheck = GameBoosterEngine.hasUsageStatsPermission(getApplication())

                if (running && (isRooted || shizukuReady || hasUsageCheck)) {
                    seenRunning = true
                    missedAfterRunning = 0
                    if (!postLaunchApplied && isRooted && requestedMethods.isNotEmpty()) {
                        postLaunchApplied = true
                        val (updatedSnap, tweakLogs) = GameBoosterEngine.applyPostLaunchProcessTweaks(
                            snapshot = currentActive,
                            requestedMethods = requestedMethods,
                            isRooted = true,
                            safeguardEnabled = stateNow.gameBooster.rootModeSafeguardEnabled,
                            execRoot = execRoot
                        )
                        if (tweakLogs.isNotEmpty()) {
                            appendBoostLogs(tweakLogs)
                            preferences.setGameBoosterActiveSnapshotJson(GameBoosterEngine.encodeSnapshot(updatedSnap))
                            _uiState.update {
                                it.copy(gameBooster = it.gameBooster.copy(activeSnapshot = updatedSnap))
                            }
                        }
                    }
                } else if (seenRunning && (isRooted || shizukuReady || hasUsageCheck)) {
                    missedAfterRunning++
                    if (missedAfterRunning >= 2) {
                        val restoreReason = if (switchedAway) "Switched apps" else "Game closed"
                        undoAllBoosts(reason = restoreReason)
                        break
                    }
                } else if (!warnedNoPid && elapsedChecks >= 4) {
                    warnedNoPid = true
                    val hint = if (!isRooted && !shizukuReady && !hasUsageCheck) {
                        "No-Root session active for ${currentActive.appLabel}. Grant Usage Access for auto-exit restore, or tap Undo All Boosts when done."
                    } else {
                        "Boost active for ${currentActive.appLabel}. Process ID hidden on this device — tap Undo Boost when done."
                    }
                    _uiState.update {
                        it.copy(
                            gameBooster = it.gameBooster.copy(
                                statusBanner = hint
                            )
                        )
                    }
                }

                elapsedChecks++
                delay(6_000L)
            }
        }
    }

    fun undoAllBoosts(reason: String = "Manual Undo", bannerOverride: String? = null) {
        gameBoostMonitorJob?.cancel()
        val snap = _uiState.value.gameBooster.activeSnapshot ?: return
        val isRooted = _uiState.value.rootAccess.status == RootStatusLevel.GRANTED
        val shizukuReady = _uiState.value.shizukuState.isReady
        val adbReady = _uiState.value.adbTerminal.isConnected
        val suPath = _uiState.value.rootAccess.suPathFound ?: "su"
        val ctx = getApplication<Application>()
        com.example.data.repository.GameHudOverlayController.stop(ctx)
        viewModelScope.launch {
            _uiState.update { it.copy(gameBooster = it.gameBooster.copy(busy = true, hudActive = false)) }
            val logs = GameBoosterEngine.restoreBoost(
                snapshot = snap,
                reason = reason,
                isRooted = isRooted,
                shizukuReady = shizukuReady,
                execRoot = { cmd -> runSuScriptCompat(suPath, cmd, 15L) },
                execShizuku = { cmd -> ShizukuShellManager.runShizukuCommandSync(cmd, 15L) },
                context = ctx,
                adbReady = adbReady,
                execAdb = { cmd -> adbTerminalManager.runShellSyncForGameBooster(cmd, 15L) }
            )
            appendBoostLogs(logs)
            preferences.setGameBoosterActiveSnapshotJson("")
            val banner = bannerOverride ?: "Restored all original values for ${snap.appLabel} ($reason)."
            val stats = withContext(Dispatchers.IO) { GameBoosterEngine.readDeviceQuickStats(ctx) }
            _uiState.update {
                it.copy(
                    gameBooster = it.gameBooster.copy(
                        activeSnapshot = null,
                        hudActive = false,
                        quickStats = stats,
                        busy = false,
                        statusBanner = banner
                    )
                )
            }
            _events.emit(MaestroUiEvent.ShowMessage(banner))
        }
    }

    private fun recoverLeftoverGameBoost(snapshot: BoostRestoreSnapshot) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            com.example.data.repository.GameHudOverlayController.stop(ctx)
            val isRooted = _uiState.value.rootAccess.status == RootStatusLevel.GRANTED
            val shizukuReady = _uiState.value.shizukuState.isReady
            val adbReady = _uiState.value.adbTerminal.isConnected
            val suPath = _uiState.value.rootAccess.suPathFound ?: "su"
            val logs = GameBoosterEngine.restoreBoost(
                snapshot = snapshot,
                reason = "Crash/Reboot Recovery",
                isRooted = isRooted,
                shizukuReady = shizukuReady,
                execRoot = { cmd -> runSuScriptCompat(suPath, cmd, 15L) },
                execShizuku = { cmd -> ShizukuShellManager.runShizukuCommandSync(cmd, 15L) },
                context = ctx,
                adbReady = adbReady,
                execAdb = { cmd -> adbTerminalManager.runShellSyncForGameBooster(cmd, 15L) }
            )
            appendBoostLogs(logs)
            preferences.setGameBoosterActiveSnapshotJson("")
            _uiState.update {
                it.copy(
                    gameBooster = it.gameBooster.copy(
                        activeSnapshot = null,
                        hudActive = false,
                        statusBanner = "Auto-restored leftover boost for ${snapshot.appLabel} after restart."
                    )
                )
            }
        }
    }

    private suspend fun appendBoostLogs(newEntries: List<BoostLogEntry>) {
        if (newEntries.isEmpty()) return
        val combined = (newEntries.reversed() + _uiState.value.gameBooster.logs)
            .take(GameBoosterEngine.MAX_LOG_ENTRIES)
        _uiState.update { it.copy(gameBooster = it.gameBooster.copy(logs = combined)) }
        preferences.setGameBoosterLogsJson(GameBoosterEngine.encodeLogs(combined))
    }

    fun clearBoostLogs() {
        _uiState.update { it.copy(gameBooster = it.gameBooster.copy(logs = emptyList())) }
        viewModelScope.launch { preferences.setGameBoosterLogsJson("") }
    }

    // --- Survive Uninstall Backup System ---

    fun dismissRestoreResultDialog() {
        _uiState.update { it.copy(backupState = it.backupState.copy(showRestoreResultDialog = false)) }
    }

    fun reopenRestoreResultDialog() {
        if (_uiState.value.backupState.lastRestoreResult != null) {
            _uiState.update { it.copy(backupState = it.backupState.copy(showRestoreResultDialog = true)) }
        }
    }

    fun exportBackup(scope: BackupScope = BackupScope.ALL) {
        if (_uiState.value.backupState.busy) return
        _uiState.update {
            it.copy(backupState = it.backupState.copy(busy = true, statusMessage = "Creating ${scope.label} archive..."))
        }
        viewModelScope.launch {
            val (bundle, moduleFiles) = buildCurrentBackupBundleForExport(scope = scope, isAutoBackup = false)
            val res = SurviveUninstallBackupEngine.exportToDownloads(
                context = getApplication(),
                bundle = bundle,
                isAutoBackup = false,
                moduleFiles = moduleFiles
            )
            res.fold(
                onSuccess = { exported ->
                    preferences.setLastManualExport(exported.createdAtMs, exported.locationDisplay)
                    val msg = buildString {
                        append("Exported ${scope.label} to ${exported.locationDisplay} ")
                        append("(${SurviveUninstallBackupEngine.formatSize(exported.sizeBytes)})")
                        if (!exported.warning.isNullOrBlank()) append(" — ${exported.warning}")
                    }
                    _uiState.update {
                        it.copy(
                            backupState = it.backupState.copy(
                                busy = false,
                                lastManualExportMs = exported.createdAtMs,
                                lastBackupLocation = exported.locationDisplay,
                                lastExportResult = exported,
                                statusMessage = msg
                            )
                        )
                    }
                    _events.emit(MaestroUiEvent.ShowMessage("Saved ${exported.fileName} to ${exported.locationDisplay}"))
                },
                onFailure = { err ->
                    val errMsg = "Backup export failed: ${err.message ?: "Unknown error"}"
                    _uiState.update {
                        it.copy(backupState = it.backupState.copy(busy = false, statusMessage = errMsg))
                    }
                    _events.emit(MaestroUiEvent.ShowMessage(errMsg))
                }
            )
        }
    }

    fun importBackup(uri: Uri) {
        if (_uiState.value.backupState.busy) return
        val app = getApplication<Application>()
        _uiState.update {
            it.copy(backupState = it.backupState.copy(busy = true, statusMessage = "Validating backup archive before restoring..."))
        }
        viewModelScope.launch {
            val sourceName = runCatching {
                app.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment ?: "backup.maestro-backup.zip"

            // Step 1: Validate ENTIRE archive BEFORE touching any stored data!
            val parsedResult = withContext(Dispatchers.IO) {
                runCatching {
                    app.contentResolver.openInputStream(uri)?.use { stream ->
                        SurviveUninstallBackupEngine.parseAndValidateBackupZip(stream).getOrThrow()
                    } ?: error("Could not open selected backup file.")
                }
            }

            val bundle = parsedResult.getOrElse { err ->
                val failReport = BackupRestoreResult(
                    success = false,
                    sourceName = sourceName,
                    scope = BackupScope.ALL,
                    restoredModules = 0,
                    restoredSettings = 0,
                    restoredProfiles = 0,
                    failedCount = 1,
                    items = listOf(
                        com.example.data.model.RestoreCheckItem(
                            category = "Validation",
                            name = sourceName,
                            expected = "Valid .maestro-backup.zip",
                            actual = "Invalid",
                            status = com.example.data.model.RestoreItemStatus.FAILED,
                            reason = err.message ?: "Archive validation failed"
                        )
                    ),
                    errorMessage = err.message ?: "Invalid backup archive"
                )
                _uiState.update {
                    it.copy(
                        backupState = it.backupState.copy(
                            busy = false,
                            statusMessage = failReport.summaryHeadline,
                            lastRestoreResult = failReport,
                            showRestoreResultDialog = true
                        )
                    )
                }
                _events.emit(MaestroUiEvent.ShowMessage("Invalid backup — old data kept safe!"))
                return@launch
            }

            // Step 2: Apply validated bundle atomically to DataStore & module archive storage
            preferences.applyBackupBundle(bundle)

            val moduleItems = withContext(Dispatchers.IO) {
                if (bundle.manifest.scope == BackupScope.ALL || bundle.manifest.scope == BackupScope.MODULES) {
                    SurviveUninstallBackupEngine.restoreModulesToDir(
                        targetDir = SurviveUninstallBackupEngine.moduleArchiveDir(app),
                        modules = bundle.modules,
                        moduleZipBytes = bundle.moduleZipBytes
                    )
                } else {
                    emptyList()
                }
            }

            // Apply SU policies live if root is currently active and verify actual live writes
            val suPath = _uiState.value.rootAccess.suPathFound
            val rootGranted = !suPath.isNullOrBlank() && _uiState.value.rootAccess.status == RootStatusLevel.GRANTED
            var liveSuAppliedCount: Int? = null
            val suLiveErrors = mutableListOf<String>()
            if (rootGranted && bundle.suPolicies != null) {
                var okLive = 0
                bundle.suPolicies.forEach { p ->
                    val savedRes = runCatching {
                        maestroSuEngine.saveSuperuserPolicy(
                            suPath = suPath,
                            uid = p.uid,
                            decision = SuPolicyDecision.fromId(p.decisionId),
                            rememberForever = p.rememberForever,
                            appLabel = p.appName
                        )
                    }.getOrElse { Result.failure(it) }
                    if (savedRes.isSuccess) {
                        okLive++
                    } else {
                        suLiveErrors += "${p.appName.ifBlank { p.packageName.ifBlank { "UID ${p.uid}" } }}: ${savedRes.exceptionOrNull()?.message ?: "write failed"}"
                    }
                }
                liveSuAppliedCount = okLive
                refreshSuperuserData()
            }

            // Step 3: Re-read persisted preferences & verify every restored item
            val after = preferences.currentSettings()
            val actualSettings = BackupSettingsPayload(
                designModeId = after.designMode.id,
                darkPrefId = after.darkPref.id,
                selectedEngineId = after.selectedEngine.id,
                biosPaletteModeId = after.biosPaletteMode.id,
                biosScanlinesEnabled = after.biosScanlinesEnabled,
                setupDone = after.setupDone,
                userRoleId = after.userRole.id,
                legacySuEnabled = after.legacySuEnabled,
                apiCapOverride = after.apiCapOverride,
                maestroGithubRepo = after.maestroGithubRepo
            )
            val actualChecklist = BackupChecklistPayload(
                completedStepIds = after.completedStepIds,
                bookmarkedCommandIds = after.bookmarkedCommandIds
            )
            val savedSuBackupCount = if (after.suPoliciesBackupJson.isNotBlank()) {
                runCatching { SurviveUninstallBackupEngine.decodeSuPolicies(after.suPoliciesBackupJson).size }.getOrNull()
            } else if (bundle.suPolicies?.isEmpty() == true) 0 else null
            // When root is granted, require live policies.conf write count to match; otherwise report backup-only accurately.
            val actualSuCount = if (rootGranted && bundle.suPolicies != null) liveSuAppliedCount else savedSuBackupCount
            val actualFm = if (after.fileManagerPrefsJson.isNotBlank()) {
                runCatching { SurviveUninstallBackupEngine.decodeFileManagerPrefs(after.fileManagerPrefsJson) }.getOrNull()
            } else {
                BackupFileManagerPayload(encryptionWarningSeen = after.encryptionWarningSeen)
            }
            val actualLab = BackupSecretLabPayload(
                devFlagUnlocked = after.devFlagUnlocked,
                biosPaletteModeId = after.biosPaletteMode.id,
                biosScanlinesEnabled = after.biosScanlinesEnabled
            )

            val baseReport = SurviveUninstallBackupEngine.buildRestoreVerificationReport(
                sourceName = sourceName,
                expected = bundle,
                actualSettings = actualSettings,
                actualChecklist = actualChecklist,
                actualSuPoliciesCount = actualSuCount,
                actualFileManager = actualFm,
                actualSecretLab = actualLab,
                actualGbProfilesJson = after.gameBoosterProfilesJson,
                moduleItems = moduleItems
            )
            val adjustedItems = if (bundle.suPolicies != null) {
                baseReport.items.map { item ->
                    if (item.category == "SU Policy") {
                        when {
                            rootGranted && suLiveErrors.isNotEmpty() -> item.copy(
                                status = com.example.data.model.RestoreItemStatus.FAILED,
                                reason = "Failed writing to live policies.conf: ${suLiveErrors.take(2).joinToString("; ")}"
                            )
                            !rootGranted && bundle.suPolicies.isNotEmpty() -> item.copy(
                                actual = "${savedSuBackupCount ?: 0} saved in app (grant root to apply live)"
                            )
                            else -> item.copy(actual = "${actualSuCount ?: 0} verified live")
                        }
                    } else item
                }
            } else baseReport.items
            val finalFailed = adjustedItems.count { it.status == com.example.data.model.RestoreItemStatus.FAILED }
            val report = baseReport.copy(
                items = adjustedItems,
                failedCount = finalFailed,
                success = finalFailed == 0
            )

            _uiState.update {
                it.copy(
                    backupState = it.backupState.copy(
                        busy = false,
                        statusMessage = report.summaryHeadline,
                        lastRestoreResult = report,
                        showRestoreResultDialog = true
                    )
                )
            }
            _events.emit(MaestroUiEvent.ShowMessage(report.summaryHeadline))
        }
    }

    private fun scheduleAutoBackup(reason: String) {
        autoBackupJob?.cancel()
        autoBackupJob = viewModelScope.launch {
            delay(800L)
            if (!_uiState.value.settingsLoaded) return@launch
            val (bundle, moduleFiles) = buildCurrentBackupBundleForExport(scope = BackupScope.ALL, isAutoBackup = true)
            val res = SurviveUninstallBackupEngine.exportToDownloads(
                context = getApplication(),
                bundle = bundle,
                isAutoBackup = true,
                moduleFiles = moduleFiles
            )
            res.onSuccess { exported ->
                preferences.setLastAutoBackup(exported.createdAtMs, exported.locationDisplay)
                val count = SurviveUninstallBackupEngine.listAutoBackups(getApplication()).size
                _uiState.update {
                    it.copy(
                        backupState = it.backupState.copy(
                            lastAutoBackupMs = exported.createdAtMs,
                            autoBackupCount = count,
                            statusMessage = "Auto-backup saved ($reason)"
                        )
                    )
                }
            }
        }
    }

    private suspend fun buildCurrentBackupBundleForExport(
        scope: BackupScope,
        isAutoBackup: Boolean
    ): Pair<BackupBundle, Map<String, java.io.File>> = withContext(Dispatchers.IO) {
        val stored = preferences.currentSettings()
        val state = _uiState.value

        val settings = BackupSettingsPayload(
            designModeId = stored.designMode.id,
            darkPrefId = stored.darkPref.id,
            selectedEngineId = stored.selectedEngine.id,
            biosPaletteModeId = stored.biosPaletteMode.id,
            biosScanlinesEnabled = stored.biosScanlinesEnabled,
            setupDone = stored.setupDone,
            userRoleId = stored.userRole.id,
            legacySuEnabled = stored.legacySuEnabled,
            apiCapOverride = stored.apiCapOverride,
            maestroGithubRepo = stored.maestroGithubRepo
        )
        val checklist = BackupChecklistPayload(
            completedStepIds = stored.completedStepIds,
            bookmarkedCommandIds = stored.bookmarkedCommandIds
        )
        val suPolicies = if (state.superuserPolicies.isNotEmpty()) {
            state.superuserPolicies.map {
                BackupSuPolicyEntry(
                    uid = it.uid,
                    packageName = it.packageName,
                    appName = it.appName,
                    decisionId = it.decision.id,
                    rememberForever = it.rememberForever,
                    lastUpdatedMs = it.lastUpdatedMs
                )
            }
        } else {
            runCatching { SurviveUninstallBackupEngine.decodeSuPolicies(stored.suPoliciesBackupJson) }
                .getOrDefault(emptyList())
        }
        val activeTab = state.fileManagerTabsState.activeTab
        val fmPrefs = if (stored.fileManagerPrefsJson.isNotBlank()) {
            runCatching {
                SurviveUninstallBackupEngine.decodeFileManagerPrefs(stored.fileManagerPrefsJson)
                    .copy(encryptionWarningSeen = stored.encryptionWarningSeen)
            }.getOrDefault(
                BackupFileManagerPayload(
                    homePath = initialHomePath,
                    tabPaths = state.fileManagerTabsState.tabs.map { it.path },
                    showHidden = activeTab.showHidden,
                    sortMode = "NAME",
                    preferredBackend = activeTab.preferredBackend.name,
                    encryptionWarningSeen = stored.encryptionWarningSeen
                )
            )
        } else {
            BackupFileManagerPayload(
                homePath = initialHomePath,
                tabPaths = state.fileManagerTabsState.tabs.map { it.path },
                showHidden = activeTab.showHidden,
                sortMode = "NAME",
                preferredBackend = activeTab.preferredBackend.name,
                encryptionWarningSeen = stored.encryptionWarningSeen
            )
        }
        val lab = BackupSecretLabPayload(
            devFlagUnlocked = stored.devFlagUnlocked,
            biosPaletteModeId = stored.biosPaletteMode.id,
            biosScanlinesEnabled = stored.biosScanlinesEnabled
        )
        val (modules, moduleFiles) = if (scope == BackupScope.ALL || scope == BackupScope.MODULES) {
            SurviveUninstallBackupEngine.loadArchivedModuleFiles(getApplication())
        } else {
            emptyList<com.example.data.model.BackupModuleEntry>() to emptyMap()
        }

        val bundle = BackupBundle(
            manifest = BackupManifest(
                formatVersion = SurviveUninstallBackupEngine.BACKUP_FORMAT_VERSION,
                appVersion = "1.4b.1",
                scope = scope,
                createdAtMs = System.currentTimeMillis(),
                isAutoBackup = isAutoBackup
            ),
            settings = settings,
            checklist = checklist,
            suPolicies = suPolicies,
            gameBoosterProfilesJson = stored.gameBoosterProfilesJson,
            gameBoosterLogsJson = stored.gameBoosterLogsJson,
            fileManagerPrefs = fmPrefs,
            secretLab = lab,
            modules = modules,
            moduleZipBytes = emptyMap()
        )
        bundle to moduleFiles
    }

    // --- v1.4a: 10 Secret Lab Diagnostic Tools ---
    fun selectSecretLabTool(tool: SecretLabToolId) = secretLabManager.selectTool(tool)
    fun runLabStorageAnalyzer() = secretLabManager.runStorageAnalyzer()
    fun runLabAppCompatMatrix(includeSystem: Boolean = false) = secretLabManager.runAppCompatibilityMatrix(includeSystem)
    fun captureLabBatterySampleOnce() = secretLabManager.captureBatterySampleOnce()
    fun toggleLabBatteryRecording() = secretLabManager.toggleBatteryRecording()
    fun stopLabBatteryRecording() = secretLabManager.stopBatteryRecording()
    fun captureLabThermalSampleOnce() = secretLabManager.captureThermalSampleOnce()
    fun toggleLabThermalRecording() = secretLabManager.toggleThermalRecording()
    fun stopLabThermalRecording() = secretLabManager.stopThermalRecording()
    fun recaptureLabPermissionBaseline() = secretLabManager.recapturePermissionBaseline()
    fun checkLabPermissionChanges() = secretLabManager.checkPermissionChanges()
    fun runLabProcessObserver() = secretLabManager.runProcessObserver()
    fun runLabNetworkDiagnostics(includeExternalProbes: Boolean = false) = secretLabManager.runNetworkLab(includeExternalProbes)
    fun runLabDisplayInspector() = secretLabManager.runDisplayInspector()
    fun verifyLabBackupArchive(uri: Uri, fileName: String) = secretLabManager.verifyBackupArchive(uri, fileName)
    fun inspectLabModulePackage(uri: Uri, fileName: String) = secretLabManager.inspectModulePackage(uri, fileName)

    // --- v1.4a: Remote Control (ADB & Secure Remote AES-256-GCM) ---
    fun refreshRemoteEnvironment() = remoteDeviceManager.refreshEnvironment()
    fun selectRemoteDevice(deviceId: String?) = remoteDeviceManager.selectDevice(deviceId)
    fun startSecureRemoteHost() = remoteDeviceManager.startSecureHost()
    fun stopSecureRemoteHost() = remoteDeviceManager.stopSecureHost()
    fun regenerateRemotePairingCode() = remoteDeviceManager.regeneratePairingCode()
    fun pairWirelessAdb(host: String, port: Int, pairingCode: String) =
        remoteDeviceManager.pairAndConnectWirelessAdb(host, port, pairingCode)
    fun connectWirelessAdb(host: String, port: Int) =
        remoteDeviceManager.connectWirelessAdb(host, port)
    fun connectSecureRemotePeer(host: String, port: Int, pairingCode: String, expectedFingerprint: String? = null) =
        remoteDeviceManager.connectSecureRemotePeer(host, port, pairingCode, expectedFingerprint)
    fun runRemoteOperation(
        deviceId: String,
        op: RemoteOperationScope,
        confirmedByUser: Boolean = false,
        filePathOrName: String? = null
    ) = remoteDeviceManager.runDeviceOperation(deviceId, op, confirmedByUser, filePathOrName)
    fun dismissPendingRemoteOp() = remoteDeviceManager.dismissPendingSensitiveOp()
    fun disconnectRemoteDevice(deviceId: String) = remoteDeviceManager.disconnectDevice(deviceId)
    fun revokeRemoteDevice(deviceId: String) = remoteDeviceManager.revokeDevice(deviceId)

    // --- v1.4b: Dedicated Standalone ADB-Only Terminal (libadb.so) ---
    fun refreshAdbTerminalEnv() = adbTerminalManager.refreshEnvironment(silent = false)
    fun updateAdbPairHost(value: String) = adbTerminalManager.updatePairHost(value)
    fun updateAdbPairPort(value: String) = adbTerminalManager.updatePairPort(value)
    fun updateAdbPairCode(value: String) = adbTerminalManager.updatePairCode(value)
    fun updateAdbConnectPort(value: String) = adbTerminalManager.updateConnectPort(value)
    fun pairAndConnectAdbLoopback() = adbTerminalManager.pairAndConnect()
    fun runAdbTerminalCommand(rawCommand: String) = adbTerminalManager.runCommand(rawCommand)
    fun stopAdbTerminalCommand() = adbTerminalManager.stopCommand()
    fun disconnectAdbTerminal() = adbTerminalManager.disconnect()
    fun killAdbServer() = adbTerminalManager.killServer()
    fun clearAdbTerminal() = adbTerminalManager.clearTerminal()
    fun resetAdbTerminal() = adbTerminalManager.resetTerminal()
}
