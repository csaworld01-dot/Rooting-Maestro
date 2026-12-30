package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.BiosPaletteMode
import com.example.data.model.MaterialDarkPref
import com.example.data.model.RootEngine
import com.example.data.model.UiDesignMode
import com.example.data.model.UserRole
import kotlinx.coroutines.flow.Flow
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
    val encryptionWarningSeen: Boolean = false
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
            encryptionWarningSeen = prefs[Keys.ENC_WARNING_SEEN] ?: false
        )
    }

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

    suspend fun setEncryptionWarningSeen(seen: Boolean) {
        context.maestroDataStore.edit { it[Keys.ENC_WARNING_SEEN] = seen }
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
