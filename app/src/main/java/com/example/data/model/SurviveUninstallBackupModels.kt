package com.example.data.model

enum class BackupScope(val id: String, val label: String, val filePrefix: String) {
    ALL("all", "Full Backup", "maestro-full"),
    MODULES("modules", "Modules Only", "maestro-modules"),
    SETTINGS("settings", "Settings Only", "maestro-settings"),
    GAME_BOOSTER("game_booster", "Game Booster Profiles", "maestro-game-booster");

    companion object {
        fun fromId(raw: String?): BackupScope =
            entries.firstOrNull { it.id == raw?.trim()?.lowercase() } ?: ALL
    }
}

enum class RestoreItemStatus(val label: String, val biosTag: String) {
    VERIFIED("VERIFIED", "[ OK ]"),
    FAILED("FAILED", "[FAIL]"),
    SKIPPED("SKIPPED", "[SKIP]")
}

data class RestoreCheckItem(
    val category: String,
    val name: String,
    val expected: String,
    val actual: String,
    val status: RestoreItemStatus,
    val reason: String? = null
)

data class BackupSettingsPayload(
    val designModeId: String = UiDesignMode.MATERIAL3.id,
    val darkPrefId: String = MaterialDarkPref.DARK.id,
    val selectedEngineId: String = RootEngine.MAGISK.id,
    val biosPaletteModeId: String = BiosPaletteMode.CLASSIC_BLUE.id,
    val biosScanlinesEnabled: Boolean = true,
    val setupDone: Boolean = true,
    val userRoleId: String = UserRole.EXPERIENCED.id,
    val legacySuEnabled: Boolean = false,
    val apiCapOverride: Int = 0,
    val maestroGithubRepo: String = ""
)

data class BackupChecklistPayload(
    val completedStepIds: Set<String> = emptySet(),
    val bookmarkedCommandIds: Set<String> = emptySet()
)

data class BackupFileManagerPayload(
    val homePath: String = "",
    val tabPaths: List<String> = emptyList(),
    val activeTabIndex: Int = 0,
    val showHidden: Boolean = false,
    val sortMode: String = "NAME",
    val preferredBackend: String = "AUTO",
    val encryptionWarningSeen: Boolean = false
)

data class BackupSecretLabPayload(
    val devFlagUnlocked: Boolean = false,
    val biosPaletteModeId: String = BiosPaletteMode.CLASSIC_BLUE.id,
    val biosScanlinesEnabled: Boolean = true
)

data class BackupModuleEntry(
    val moduleId: String,
    val displayName: String,
    val version: String,
    val zipEntryPath: String,
    val sha256Hex: String,
    val sizeBytes: Long,
    val isDisabled: Boolean = false
)

data class BackupSuPolicyEntry(
    val uid: Int,
    val packageName: String,
    val appName: String,
    val decisionId: String,
    val rememberForever: Boolean,
    val lastUpdatedMs: Long
)

data class BackupManifest(
    val formatVersion: Int = 1,
    val appVersion: String = "1.3.9 Stable",
    val scope: BackupScope = BackupScope.ALL,
    val createdAtMs: Long = 0L,
    val isAutoBackup: Boolean = false,
    val entryChecksums: Map<String, String> = emptyMap(),
    val moduleCount: Int = 0,
    val settingCount: Int = 0,
    val profileCount: Int = 0
)

data class BackupBundle(
    val manifest: BackupManifest,
    val settings: BackupSettingsPayload? = null,
    val checklist: BackupChecklistPayload? = null,
    val suPolicies: List<BackupSuPolicyEntry>? = null,
    val gameBoosterProfilesJson: String? = null,
    val gameBoosterLogsJson: String? = null,
    val fileManagerPrefs: BackupFileManagerPayload? = null,
    val secretLab: BackupSecretLabPayload? = null,
    val modules: List<BackupModuleEntry> = emptyList(),
    val moduleZipBytes: Map<String, ByteArray> = emptyMap()
)

data class BackupExportResult(
    val scope: BackupScope,
    val fileName: String,
    val locationDisplay: String,
    val sizeBytes: Long,
    val moduleCount: Int,
    val settingCount: Int,
    val profileCount: Int,
    val createdAtMs: Long,
    val isAutoBackup: Boolean,
    val warning: String? = null
)

data class BackupRestoreResult(
    val success: Boolean,
    val sourceName: String,
    val scope: BackupScope,
    val restoredModules: Int,
    val restoredSettings: Int,
    val restoredProfiles: Int,
    val failedCount: Int,
    val items: List<RestoreCheckItem>,
    val errorMessage: String? = null,
    val completedAtMs: Long = System.currentTimeMillis()
) {
    val summaryHeadline: String
        get() = if (errorMessage != null && !success) {
            "Import aborted — existing data kept unchanged"
        } else {
            "Restored $restoredModules modules, $restoredSettings settings, $restoredProfiles profiles - $failedCount failed"
        }

    val failedItems: List<RestoreCheckItem>
        get() = items.filter { it.status == RestoreItemStatus.FAILED }
}

data class BackupUiState(
    val busy: Boolean = false,
    val statusMessage: String? = null,
    val lastAutoBackupMs: Long = 0L,
    val lastManualExportMs: Long = 0L,
    val lastBackupLocation: String = "Downloads/MaestroBackup",
    val autoBackupCount: Int = 0,
    val lastExportResult: BackupExportResult? = null,
    val lastRestoreResult: BackupRestoreResult? = null,
    val showRestoreResultDialog: Boolean = false
) {
    fun shouldShowSevenDayReminder(nowMs: Long = System.currentTimeMillis()): Boolean {
        val sevenDaysMs = 7L * 24L * 60L * 60L * 1000L
        if (lastManualExportMs <= 0L) return true
        return (nowMs - lastManualExportMs) >= sevenDaysMs
    }

    fun reminderText(nowMs: Long = System.currentTimeMillis()): String {
        val sevenDaysMs = 7L * 24L * 60L * 60L * 1000L
        if (lastManualExportMs <= 0L) {
            return "Backup is 7 days old - Export now?"
        }
        val days = ((nowMs - lastManualExportMs) / (24L * 60L * 60L * 1000L)).coerceAtLeast(7L)
        return if ((nowMs - lastManualExportMs) >= sevenDaysMs) {
            "Backup is $days days old - Export now?"
        } else {
            "Last manual backup is up to date."
        }
    }
}
