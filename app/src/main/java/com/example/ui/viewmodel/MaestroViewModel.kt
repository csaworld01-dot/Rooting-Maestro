package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.BiosScreen
import com.example.data.model.CommandCategory
import com.example.data.model.CommandSnippet
import com.example.data.model.DeviceReadinessReport
import com.example.data.model.ExactFlashMatch
import com.example.data.model.GuideStep
import com.example.data.model.ImageAnalysisState
import com.example.data.model.MaterialDarkPref
import com.example.data.model.MaterialTab
import com.example.data.model.PartitionInfo
import com.example.data.model.RootEngine
import com.example.data.model.SafetyNotice
import com.example.data.model.TroubleshootingItem
import com.example.data.model.UiDesignMode
import com.example.data.preferences.MaestroPreferences
import com.example.data.repository.BootImageAnalyzer
import com.example.data.repository.DeviceInfoProvider
import com.example.data.repository.ExactFileMatcher
import com.example.data.repository.GuideContentRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MaestroUiState(
    val designMode: UiDesignMode = UiDesignMode.MATERIAL3,
    val darkPref: MaterialDarkPref = MaterialDarkPref.DARK,
    val selectedEngine: RootEngine = RootEngine.MAGISK,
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
    val imageAnalysisState: ImageAnalysisState = ImageAnalysisState.Idle,
    val statusBannerText: String? = null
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
}

sealed interface MaestroUiEvent {
    data class CopyCommand(val command: String, val label: String) : MaestroUiEvent
    data class ShowMessage(val message: String) : MaestroUiEvent
    data class OpenUrl(val url: String) : MaestroUiEvent
}

class MaestroViewModel(application: Application) : AndroidViewModel(application) {

    private val preferences = MaestroPreferences(application.applicationContext)
    private val deviceInfoProvider = DeviceInfoProvider(application.applicationContext)
    private val bootImageAnalyzer = BootImageAnalyzer(application.applicationContext)

    private val initialReport = deviceInfoProvider.inspectDevice()
    private val _uiState = MutableStateFlow(
        MaestroUiState(
            deviceReport = initialReport,
            exactMatch = ExactFileMatcher.match(initialReport, RootEngine.MAGISK)
        )
    )
    val uiState: StateFlow<MaestroUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<MaestroUiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<MaestroUiEvent> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            preferences.settingsFlow.collect { stored ->
                _uiState.update { state ->
                    val report = state.deviceReport
                    state.copy(
                        designMode = stored.designMode,
                        darkPref = stored.darkPref,
                        selectedEngine = stored.selectedEngine,
                        exactMatch = report?.let { ExactFileMatcher.match(it, stored.selectedEngine) },
                        completedStepIds = stored.completedStepIds,
                        bookmarkedCommandIds = stored.bookmarkedCommandIds,
                        biosScanlinesEnabled = stored.biosScanlinesEnabled
                    )
                }
            }
        }
    }

    fun setDesignMode(mode: UiDesignMode) {
        _uiState.update { it.copy(designMode = mode, showBiosHelpDialog = false) }
        viewModelScope.launch { preferences.setDesignMode(mode) }
    }

    fun toggleDesignMode() {
        val next = if (_uiState.value.designMode == UiDesignMode.MATERIAL3) {
            UiDesignMode.AWARD_BIOS
        } else {
            UiDesignMode.MATERIAL3
        }
        setDesignMode(next)
    }

    fun setDarkPref(pref: MaterialDarkPref) {
        _uiState.update { it.copy(darkPref = pref) }
        viewModelScope.launch { preferences.setDarkPref(pref) }
    }

    fun toggleBiosScanlines() {
        val next = !_uiState.value.biosScanlinesEnabled
        _uiState.update { it.copy(biosScanlinesEnabled = next) }
        viewModelScope.launch { preferences.setBiosScanlines(next) }
    }

    fun selectMaterialTab(tab: MaterialTab) {
        _uiState.update { it.copy(activeMaterialTab = tab) }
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
            state.copy(selectedEngine = engine, exactMatch = updatedMatch)
        }
        viewModelScope.launch { preferences.setRootEngine(engine) }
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
            state.copy(
                deviceReport = fresh,
                exactMatch = ExactFileMatcher.match(fresh, state.selectedEngine)
            )
        }
        viewModelScope.launch {
            _events.emit(MaestroUiEvent.ShowMessage("Device telemetry & match refreshed"))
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
    }

    fun selectBiosMainIndex(index: Int) {
        _uiState.update { it.copy(selectedBiosMainIndex = index.coerceIn(0, 8)) }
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
        val next = (current + delta + 9) % 9
        _uiState.update { it.copy(selectedBiosMainIndex = next) }
    }
}
