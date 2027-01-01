package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.BackupBundle
import com.example.data.model.BiosPaletteMode
import com.example.data.model.MaterialDarkPref
import com.example.data.model.RootEngine
import com.example.data.model.UiDesignMode
import com.example.data.model.UserRole
import com.example.data.repository.SurviveUninstallBackupEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.maestroDataStore: DataStore<Preferences> by preferencesDataStore(name = "rooting_maestro_prefs")

data class StoredSettings(
    val designMode: UiDesignMode = UiDesignMode.MATERIAL3,
    val darkPref: MaterialDarkPref = MaterialDarkPref.DARK,
    val selectedEngine: RootEngine = RootEngine.MAGISK,
    val biosPaletteMode: BiosPaletteMode = BiosPaletteMode.CLASSIC_BLUE,
    val completedStepIds: Set<String> = emptySet(),
    val bookmarkedCommandIds: Set<String> = emptySet(),
    val biosScanlinesEnabled: Boolean = true,
    val devFlagUnlocked: Boolean = false,
    val legacySuEnabled: Boolean = false,
    val maestroGithubRepo: String = "",
    val apiCapOverride: Int = 0,
    val storageMigratedV139b: Boolean = false,
    val setupDone: Boolean = false,
    val userRole: UserRole = UserRole.EXPERIENCED,
    val gameBoosterProfilesJson: String = "",
    val gameBoosterActiveSnapshotJson: String = "",
    val gameBoosterLogsJson: String = "",
    val encryptionWarningSeen: Boolean = false,
    val lastAutoBackupMs: Long = 0L,
    val lastManualExportMs: Long = 0L,
    val lastBackupLocation: String = "Downloads/MaestroBackup",
    val fileManagerPrefsJson: String = "",
    val suPoliciesBackupJson: String = "",
    val gbHudEnabled: Boolean = false,
    val gbDndEnabled: Boolean = true,
    val gbDisplayLockEnabled: Boolean = false,
    val gbFreezeBgApps: Boolean = false,
    val gbAotCompileGame: Boolean = false,
    val gbRootModeSafeguardEnabled: Boolean = true,
    val gbMakeSafeguardEasier: Boolean = false,
    val gbHudTopOffsetDp: Int = 56,
    val gbHudSavedX: Int = -1,
    val gbHudSavedY: Int = -1
)

class MaestroPreferences(private val context: Context) {

    private object Keys {
        val DESIGN_MODE = stringPreferencesKey("design_mode")
        val DARK_PREF = stringPreferencesKey("material_dark_pref")
        val ROOT_ENGINE = stringPreferencesKey("selected_root_engine")
        val BIOS_PALETTE = stringPreferencesKey("bios_palette_mode")
        val COMPLETED_STEPS = stringSetPreferencesKey("completed_step_ids")
        val BOOKMARKED_CMDS = stringSetPreferencesKey("bookmarked_command_ids")
        val BIOS_SCANLINES = booleanPreferencesKey("bios_scanlines_enabled")
        val DEV_FLAG_UNLOCKED = booleanPreferencesKey("maestro_dev_flag_unlocked")
        val LEGACY_SU_ENABLED = booleanPreferencesKey("legacy_su_enabled")
        val MAESTRO_GITHUB_REPO = stringPreferencesKey("maestro_github_repo")
        val API_CAP_OVERRIDE = intPreferencesKey("api_cap_override")
        val STORAGE_MIGRATED_V139B = booleanPreferencesKey("storage_migrated_v139b")
        val SETUP_DONE = booleanPreferencesKey("setup_done")
        val USER_ROLE = stringPreferencesKey("user_role")
        val GB_PROFILES = stringPreferencesKey("game_booster_profiles")
        val GB_ACTIVE_SNAPSHOT = stringPreferencesKey("game_booster_active_snapshot")
        val GB_LOGS = stringPreferencesKey("game_booster_logs")
        val ENC_WARNING_SEEN = booleanPreferencesKey("encryption_warning_seen")
        val LAST_AUTO_BACKUP_MS = longPreferencesKey("last_auto_backup_ms")
        val LAST_MANUAL_EXPORT_MS = longPreferencesKey("last_manual_export_ms")
        val LAST_BACKUP_LOCATION = stringPreferencesKey("last_backup_location")
        val FILE_MANAGER_PREFS_JSON = stringPreferencesKey("file_manager_prefs_json")
        val SU_POLICIES_BACKUP_JSON = stringPreferencesKey("su_policies_backup_json")
        val GB_HUD_ENABLED = booleanPreferencesKey("gb_hud_enabled")
        val GB_DND_ENABLED = booleanPreferencesKey("gb_dnd_enabled")
        val GB_DISPLAY_LOCK_ENABLED = booleanPreferencesKey("gb_display_lock_enabled")
        val GB_FREEZE_BG_APPS = booleanPreferencesKey("gb_freeze_bg_apps")
        val GB_AOT_COMPILE_GAME = booleanPreferencesKey("gb_aot_compile_game")
        val GB_ROOT_SAFEGUARD_ENABLED = booleanPreferencesKey("gb_root_mode_safeguard_enabled")
        val GB_MAKE_SAFEGUARD_EASIER = booleanPreferencesKey("gb_make_safeguard_easier")
        val GB_HUD_TOP_OFFSET_DP = intPreferencesKey("gb_hud_top_offset_dp")
        val GB_HUD_SAVED_X = intPreferencesKey("gb_hud_saved_x")
        val GB_HUD_SAVED_Y = intPreferencesKey("gb_hud_saved_y")
    }

    val settingsFlow: Flow<StoredSettings> = context.maestroDataStore.data.map { prefs ->
        StoredSettings(
            designMode = UiDesignMode.fromId(prefs[Keys.DESIGN_MODE]),
            darkPref = MaterialDarkPref.fromId(prefs[Keys.DARK_PREF]),
            selectedEngine = RootEngine.fromId(prefs[Keys.ROOT_ENGINE]),
            biosPaletteMode = BiosPaletteMode.fromId(prefs[Keys.BIOS_PALETTE]),
            completedStepIds = prefs[Keys.COMPLETED_STEPS] ?: emptySet(),
            bookmarkedCommandIds = prefs[Keys.BOOKMARKED_CMDS] ?: emptySet(),
            biosScanlinesEnabled = prefs[Keys.BIOS_SCANLINES] ?: true,
            devFlagUnlocked = prefs[Keys.DEV_FLAG_UNLOCKED] ?: false,
            legacySuEnabled = prefs[Keys.LEGACY_SU_ENABLED] ?: false,
            maestroGithubRepo = prefs[Keys.MAESTRO_GITHUB_REPO] ?: "",
            apiCapOverride = prefs[Keys.API_CAP_OVERRIDE] ?: 0,
            storageMigratedV139b = prefs[Keys.STORAGE_MIGRATED_V139B] ?: false,
            setupDone = prefs[Keys.SETUP_DONE] ?: false,
            userRole = UserRole.fromId(prefs[Keys.USER_ROLE]),
            gameBoosterProfilesJson = prefs[Keys.GB_PROFILES] ?: "",
            gameBoosterActiveSnapshotJson = prefs[Keys.GB_ACTIVE_SNAPSHOT] ?: "",
            gameBoosterLogsJson = prefs[Keys.GB_LOGS] ?: "",
            encryptionWarningSeen = prefs[Keys.ENC_WARNING_SEEN] ?: false,
            lastAutoBackupMs = prefs[Keys.LAST_AUTO_BACKUP_MS] ?: 0L,
            lastManualExportMs = prefs[Keys.LAST_MANUAL_EXPORT_MS] ?: 0L,
            lastBackupLocation = prefs[Keys.LAST_BACKUP_LOCATION] ?: "Downloads/MaestroBackup",
            fileManagerPrefsJson = prefs[Keys.FILE_MANAGER_PREFS_JSON] ?: "",
            suPoliciesBackupJson = prefs[Keys.SU_POLICIES_BACKUP_JSON] ?: "",
            gbHudEnabled = prefs[Keys.GB_HUD_ENABLED] ?: false,
            gbDndEnabled = prefs[Keys.GB_DND_ENABLED] ?: true,
            gbDisplayLockEnabled = prefs[Keys.GB_DISPLAY_LOCK_ENABLED] ?: false,
            gbFreezeBgApps = prefs[Keys.GB_FREEZE_BG_APPS] ?: false,
            gbAotCompileGame = prefs[Keys.GB_AOT_COMPILE_GAME] ?: false,
            gbRootModeSafeguardEnabled = prefs[Keys.GB_ROOT_SAFEGUARD_ENABLED] ?: true,
            gbMakeSafeguardEasier = prefs[Keys.GB_MAKE_SAFEGUARD_EASIER] ?: false,
            gbHudTopOffsetDp = (prefs[Keys.GB_HUD_TOP_OFFSET_DP] ?: 56).coerceIn(0, 180),
            gbHudSavedX = prefs[Keys.GB_HUD_SAVED_X] ?: -1,
            gbHudSavedY = prefs[Keys.GB_HUD_SAVED_Y] ?: -1
        )
    }

    suspend fun currentSettings(): StoredSettings = settingsFlow.first()

    suspend fun setDesignMode(mode: UiDesignMode) {
        context.maestroDataStore.edit { it[Keys.DESIGN_MODE] = mode.id }
    }

    suspend fun setDarkPref(pref: MaterialDarkPref) {
        context.maestroDataStore.edit { it[Keys.DARK_PREF] = pref.id }
    }

    suspend fun setRootEngine(engine: RootEngine) {
        context.maestroDataStore.edit { it[Keys.ROOT_ENGINE] = engine.id }
    }

    suspend fun setBiosPaletteMode(mode: BiosPaletteMode) {
        context.maestroDataStore.edit { it[Keys.BIOS_PALETTE] = mode.id }
    }

    suspend fun setBiosScanlines(enabled: Boolean) {
        context.maestroDataStore.edit { it[Keys.BIOS_SCANLINES] = enabled }
    }

    suspend fun setDevFlagUnlocked(unlocked: Boolean) {
        context.maestroDataStore.edit { it[Keys.DEV_FLAG_UNLOCKED] = unlocked }
    }

    suspend fun setLegacySuEnabled(enabled: Boolean) {
        context.maestroDataStore.edit { it[Keys.LEGACY_SU_ENABLED] = enabled }
    }

    suspend fun setMaestroGithubRepo(repoSlug: String) {
        context.maestroDataStore.edit { it[Keys.MAESTRO_GITHUB_REPO] = repoSlug }
    }

    suspend fun setApiCapOverride(cap: Int) {
        context.maestroDataStore.edit { it[Keys.API_CAP_OVERRIDE] = cap.coerceAtLeast(0) }
    }

    suspend fun setStorageMigratedV139b(done: Boolean) {
        context.maestroDataStore.edit { it[Keys.STORAGE_MIGRATED_V139B] = done }
    }

    suspend fun setSetupDone(done: Boolean) {
        context.maestroDataStore.edit { it[Keys.SETUP_DONE] = done }
    }

    suspend fun setUserRole(role: UserRole) {
        context.maestroDataStore.edit { it[Keys.USER_ROLE] = role.id }
    }

    suspend fun setGameBoosterProfilesJson(json: String) {
        context.maestroDataStore.edit { it[Keys.GB_PROFILES] = json }
    }

    suspend fun setGameBoosterActiveSnapshotJson(json: String) {
        context.maestroDataStore.edit { it[Keys.GB_ACTIVE_SNAPSHOT] = json }
    }

    suspend fun setGameBoosterLogsJson(json: String) {
        context.maestroDataStore.edit { it[Keys.GB_LOGS] = json }
    }

    suspend fun setGameBoosterSettings(
        hudEnabled: Boolean,
        dndEnabled: Boolean,
        displayLockEnabled: Boolean,
        freezeBackgroundApps: Boolean,
        aotCompileGame: Boolean,
        hudTopOffsetDp: Int = 56
    ) {
        context.maestroDataStore.edit {
            it[Keys.GB_HUD_ENABLED] = hudEnabled
            it[Keys.GB_DND_ENABLED] = dndEnabled
            it[Keys.GB_DISPLAY_LOCK_ENABLED] = displayLockEnabled
            it[Keys.GB_FREEZE_BG_APPS] = freezeBackgroundApps
            it[Keys.GB_AOT_COMPILE_GAME] = aotCompileGame
            it[Keys.GB_HUD_TOP_OFFSET_DP] = hudTopOffsetDp.coerceIn(0, 180)
        }
    }

    suspend fun setGameBoosterHudPosition(x: Int, y: Int) {
        context.maestroDataStore.edit {
            it[Keys.GB_HUD_SAVED_X] = x.coerceAtLeast(0)
            it[Keys.GB_HUD_SAVED_Y] = y.coerceAtLeast(0)
        }
    }

    suspend fun clearGameBoosterHudSavedY() {
        context.maestroDataStore.edit {
            it.remove(Keys.GB_HUD_SAVED_Y)
        }
    }

    suspend fun setRootModeSafeguardEnabled(enabled: Boolean) {
        context.maestroDataStore.edit { it[Keys.GB_ROOT_SAFEGUARD_ENABLED] = enabled }
    }

    suspend fun setMakeSafeguardEasier(enabled: Boolean) {
        context.maestroDataStore.edit { it[Keys.GB_MAKE_SAFEGUARD_EASIER] = enabled }
    }

    suspend fun setEncryptionWarningSeen(seen: Boolean) {
        context.maestroDataStore.edit { it[Keys.ENC_WARNING_SEEN] = seen }
    }

    suspend fun setLastAutoBackup(timestampMs: Long, location: String? = null) {
        context.maestroDataStore.edit {
            it[Keys.LAST_AUTO_BACKUP_MS] = timestampMs
            if (!location.isNullOrBlank()) {
                it[Keys.LAST_BACKUP_LOCATION] = location
            }
        }
    }

    suspend fun setLastManualExport(timestampMs: Long, location: String) {
        context.maestroDataStore.edit {
            it[Keys.LAST_MANUAL_EXPORT_MS] = timestampMs
            it[Keys.LAST_BACKUP_LOCATION] = location
        }
    }

    suspend fun setFileManagerPrefsJson(json: String) {
        context.maestroDataStore.edit { it[Keys.FILE_MANAGER_PREFS_JSON] = json }
    }

    suspend fun setSuPoliciesBackupJson(json: String) {
        context.maestroDataStore.edit { it[Keys.SU_POLICIES_BACKUP_JSON] = json }
    }

    /**
     * Atomically applies only the sections present in a validated [BackupBundle].
     * Never clears unrelated preferences for partial backups (e.g. Modules Only or Game Booster Only).
     */
    suspend fun applyBackupBundle(bundle: BackupBundle) {
        context.maestroDataStore.edit { prefs ->
            bundle.settings?.let { s ->
                prefs[Keys.DESIGN_MODE] = UiDesignMode.fromId(s.designModeId).id
                prefs[Keys.DARK_PREF] = MaterialDarkPref.fromId(s.darkPrefId).id
                prefs[Keys.ROOT_ENGINE] = RootEngine.fromId(s.selectedEngineId).id
                prefs[Keys.BIOS_PALETTE] = BiosPaletteMode.fromId(s.biosPaletteModeId).id
                prefs[Keys.BIOS_SCANLINES] = s.biosScanlinesEnabled
                prefs[Keys.SETUP_DONE] = s.setupDone
                prefs[Keys.USER_ROLE] = UserRole.fromId(s.userRoleId).id
                prefs[Keys.LEGACY_SU_ENABLED] = s.legacySuEnabled
                prefs[Keys.API_CAP_OVERRIDE] = s.apiCapOverride.coerceAtLeast(0)
                prefs[Keys.MAESTRO_GITHUB_REPO] = s.maestroGithubRepo
            }
            bundle.checklist?.let { c ->
                prefs[Keys.COMPLETED_STEPS] = c.completedStepIds
                prefs[Keys.BOOKMARKED_CMDS] = c.bookmarkedCommandIds
            }
            bundle.suPolicies?.let { policies ->
                prefs[Keys.SU_POLICIES_BACKUP_JSON] = SurviveUninstallBackupEngine.encodeSuPolicies(policies)
            }
            bundle.fileManagerPrefs?.let { fm ->
                prefs[Keys.FILE_MANAGER_PREFS_JSON] = SurviveUninstallBackupEngine.encodeFileManagerPrefs(fm)
                prefs[Keys.ENC_WARNING_SEEN] = fm.encryptionWarningSeen
            }
            bundle.secretLab?.let { lab ->
                prefs[Keys.DEV_FLAG_UNLOCKED] = lab.devFlagUnlocked
                if (bundle.settings == null) {
                    prefs[Keys.BIOS_PALETTE] = BiosPaletteMode.fromId(lab.biosPaletteModeId).id
                    prefs[Keys.BIOS_SCANLINES] = lab.biosScanlinesEnabled
                }
            }
            bundle.gameBoosterProfilesJson?.let { json ->
                prefs[Keys.GB_PROFILES] = json
            }
            bundle.gameBoosterLogsJson?.let { logs ->
                if (logs.isNotBlank()) prefs[Keys.GB_LOGS] = logs
            }
        }
    }

    suspend fun toggleStepCompleted(stepId: String) {
        context.maestroDataStore.edit { prefs ->
            val current = prefs[Keys.COMPLETED_STEPS] ?: emptySet()
            prefs[Keys.COMPLETED_STEPS] = if (stepId in current) current - stepId else current + stepId
        }
    }

    suspend fun toggleCommandBookmark(commandId: String) {
        context.maestroDataStore.edit { prefs ->
            val current = prefs[Keys.BOOKMARKED_CMDS] ?: emptySet()
            prefs[Keys.BOOKMARKED_CMDS] = if (commandId in current) current - commandId else current + commandId
        }
    }

    suspend fun resetProgress() {
        context.maestroDataStore.edit { prefs ->
            prefs[Keys.COMPLETED_STEPS] = emptySet()
        }
    }
}
