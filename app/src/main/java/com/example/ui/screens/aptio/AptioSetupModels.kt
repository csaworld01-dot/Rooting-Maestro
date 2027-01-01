package com.example.ui.screens.aptio

import androidx.compose.ui.graphics.Color
import com.example.data.model.RootEngine
import com.example.data.model.RootStatusLevel
import com.example.data.model.ShellExecutionBackend
import com.example.data.model.UiDesignMode
import com.example.data.model.UserRole
import com.example.ui.viewmodel.MaestroUiState

object AptioColors {
    val CanvasGrey = Color(0xFFAAAAAA)
    val RoyalBlue = Color(0xFF0000AA)
    val RoyalBlueSemi = Color(0xCC0000AA)
    val PureWhite = Color(0xFFFFFFFF)
    val PureBlack = Color(0xFF000000)
    val DarkGrey = Color(0xFF555555)
    val InactiveTabText = Color(0xFFAAAAAA)
}

enum class AptioTab(val label: String) {
    MAIN("Main"),
    ADVANCED("Advanced"),
    BOOT("Boot"),
    SECURITY("Security"),
    SAVE_EXIT("Save & Exit")
}

enum class AptioSubmenu(val title: String) {
    DEVICE_SPECS("Hardware & Firmware Specs"),
    GUIDE_STEPS("8-Step Rooting Guide"),
    PARTITION_MAP("Android Partition Layout"),
    SHELL_OUTPUT("Recent Shell / Terminal Log"),
    SUPERUSER_POLICIES("Superuser App Policies"),
    SAFETY_NOTICES("Safety & Recovery Notices"),
    GAME_BOOSTER("Built-in Game Booster"),
    BACKUP_RESTORE("Survive-Uninstall Backup"),
    SAFEGUARD_SETTINGS("Settings > Safeguard"),
    SECRET_LAB_V14("Secret Lab Diagnostics (10)"),
    REMOTE_CONTROL("Remote Control (ADB/TLS)"),
    ADB_TERMINAL("ADB Terminal (libadb.so)"),
    BENCHMARKS("Benchmarks (Power/Thermals)"),
    GENERAL_HELP("Aptio General Help (F1)")
}

enum class AptioDialogType(val prompt: String, val confirmLabel: String = "Yes", val cancelLabel: String = "No") {
    SAVE_AND_EXIT("Save configuration and exit?"),
    DISCARD_AND_EXIT("Discard changes and exit?"),
    LOAD_DEFAULTS("Load Optimized Defaults?"),
    RESET_GUIDE("Reset all guide progress?"),
    RERUN_WIZARD("Re-run first-run Setup Wizard?"),
    DISABLE_ROOT_SAFEGUARD(
        prompt = "Disable Root Mode Safeguard? Extra CPU/GPU/LMK checks will be relaxed. Hardware thermal & critical system guards stay ON.",
        confirmLabel = "Disable",
        cancelLabel = "Keep ON"
    )
}

enum class AptioRowAction {
    OPEN_DEVICE_SPECS,
    REFRESH_DEVICE,
    CYCLE_USER_ROLE,
    CYCLE_ENGINE,
    CYCLE_DESIGN_MODE,
    SWITCH_MATERIAL3,
    SWITCH_AWARD_BIOS,
    REFRESH_ROOT,
    CYCLE_SHELL_BACKEND,
    TOGGLE_SHELL_AS_ROOT,
    TOGGLE_LEGACY_SU,
    REFRESH_SHIZUKU,
    RUN_ID_CHECK,
    OPEN_SHELL_OUTPUT,
    OPEN_MODULE_STORE,
    OPEN_FILE_MANAGER,
    OPEN_GAME_BOOSTER,
    OPEN_BACKUP_RESTORE,
    OPEN_SAFEGUARD_SETTINGS,
    OPEN_SECRET_LAB_V14,
    OPEN_REMOTE_CONTROL,
    OPEN_ADB_TERMINAL,
    OPEN_BENCHMARKS,
    TOGGLE_ROOT_SAFEGUARD,
    TOGGLE_MAKE_EASIER,
    OPEN_BOOT_IMAGE_PICKER,
    OPEN_MODULE_ZIP_PICKER,
    OPEN_GUIDE_STEPS,
    OPEN_PARTITION_MAP,
    OPEN_SUPERUSER_POLICIES,
    OPEN_SAFETY_NOTICES,
    PROMPT_RESET_GUIDE,
    PROMPT_SAVE_EXIT,
    PROMPT_DISCARD_EXIT,
    PROMPT_LOAD_DEFAULTS,
    PROMPT_RERUN_WIZARD
}

data class AptioHeaderPair(
    val label: String,
    val value: String
)

data class AptioMenuItem(
    val id: String,
    val label: String,
    val valueText: String? = null,
    val isSubmenu: Boolean = false,
    val helpText: String,
    val action: AptioRowAction
)

object AptioMenuBuilder {

    fun rootStatusLabel(status: RootStatusLevel): String = when (status) {
        RootStatusLevel.GRANTED -> "GRANTED"
        RootStatusLevel.CHECKING -> "CHECKING"
        RootStatusLevel.DENIED_OR_UNAVAILABLE -> "DENIED"
        RootStatusLevel.NOT_ROOTED -> "NOT ROOTED"
        RootStatusLevel.UNKNOWN -> "UNKNOWN"
    }

    fun headerPairs(state: MaestroUiState, tab: AptioTab): List<AptioHeaderPair> {
        val d = state.deviceReport
        val m = state.exactMatch
        val r = state.rootAccess
        return when (tab) {
            AptioTab.MAIN -> listOf(
                AptioHeaderPair("BIOS Version", "1.4b.1"),
                AptioHeaderPair("Build Patch", d?.securityPatch?.ifBlank { "Unavailable" } ?: "Unavailable"),
                AptioHeaderPair("Processor", d?.let { "${it.hardware.ifBlank { it.model }} (${it.primaryAbi})" } ?: "Unavailable"),
                AptioHeaderPair("Total Memory", d?.let { "${it.totalRamMb} MB" } ?: "Unavailable"),
                AptioHeaderPair("Android OS", d?.let { "${it.androidVersion} (API ${it.sdkInt})" } ?: "Unavailable")
            )
            AptioTab.ADVANCED -> listOf(
                AptioHeaderPair("Root Status", rootStatusLabel(r.status)),
                AptioHeaderPair("SU Provider", r.providerName.ifBlank { "None detected" }),
                AptioHeaderPair("Shizuku", if (state.shizukuState.isReady) "Ready (uid=${state.shizukuState.serverUid})" else "Unavailable"),
                AptioHeaderPair("Verified UID", state.verifiedShellSession.displayBadge)
            )
            AptioTab.BOOT -> listOf(
                AptioHeaderPair("Target Part.", m?.exactTargetPartition ?: "Unavailable"),
                AptioHeaderPair("Bootloader", d?.bootloaderVersion?.ifBlank { "Unavailable" } ?: "Unavailable"),
                AptioHeaderPair("Kernel", d?.kernelVersion?.take(28)?.ifBlank { "Unavailable" } ?: "Unavailable"),
                AptioHeaderPair("Storage Free", d?.let { String.format(java.util.Locale.US, "%.1f / %.1f GB", it.freeStorageGb, it.totalStorageGb) } ?: "Unavailable")
            )
            AptioTab.SECURITY -> listOf(
                AptioHeaderPair("SELinux Mode", r.selinuxMode.ifBlank { "Restricted" }),
                AptioHeaderPair("Build Tags", d?.let { "${it.buildType} / ${it.buildTags}" } ?: "Unavailable"),
                AptioHeaderPair("maestro-su", if (r.maestroDaemonOnline) "Daemon Online" else "Not Active"),
                AptioHeaderPair("Takeover", if (r.takeoverActive) "ACTIVE" else "Inactive"),
                AptioHeaderPair("GB Safeguard", if (state.gameBooster.rootModeSafeguardEnabled) "ENABLED" else "DISABLED!")
            )
            AptioTab.SAVE_EXIT -> listOf(
                AptioHeaderPair("Active Mode", state.designMode.displayName),
                AptioHeaderPair("User Persona", state.userRole.title),
                AptioHeaderPair("Target Engine", state.selectedEngine.displayName),
                AptioHeaderPair("Guide Done", "${state.completedCount}/${state.totalStepsCount} steps")
            )
        }
    }

    fun itemsForTab(state: MaestroUiState, tab: AptioTab): List<AptioMenuItem> = when (tab) {
        AptioTab.MAIN -> listOf(
            AptioMenuItem(
                id = "main_specs",
                label = "System Information",
                isSubmenu = true,
                helpText = "Inspect full read-only hardware, firmware, kernel, ABI, and storage telemetry detected on this device.",
                action = AptioRowAction.OPEN_DEVICE_SPECS
            ),
            AptioMenuItem(
                id = "main_refresh",
                label = "Refresh Hardware Info",
                valueText = "[Run]",
                helpText = "Re-query live device properties, memory, storage, and bootloader identifiers without modifying the system.",
                action = AptioRowAction.REFRESH_DEVICE
            ),
            AptioMenuItem(
                id = "main_role",
                label = "User Persona",
                valueText = "[${state.userRole.title}]",
                helpText = "Controls default Home layout in Material 3. Press Enter or +/- to cycle between New to rooting, Experienced, and Technician.",
                action = AptioRowAction.CYCLE_USER_ROLE
            ),
            AptioMenuItem(
                id = "main_engine",
                label = "Target Root Engine",
                valueText = "[${state.selectedEngine.shortName}]",
                helpText = "Selects which rooting workflow (Magisk, KernelSU, or APatch) drives exact boot image matching and guide steps.",
                action = AptioRowAction.CYCLE_ENGINE
            ),
            AptioMenuItem(
                id = "main_mode_cycle",
                label = "Interface Mode",
                valueText = "[${state.designMode.shortLabel}]",
                helpText = "Cycle between Material 3, Award BIOS, and Aptio Setup Utility interfaces. Preference is saved automatically.",
                action = AptioRowAction.CYCLE_DESIGN_MODE
            ),
            AptioMenuItem(
                id = "main_to_m3",
                label = "Launch Material 3 UI",
                isSubmenu = true,
                helpText = "Switch immediately to the modern Material 3 interface with Home, Technician Toolkit, Shell, and Terminal.",
                action = AptioRowAction.SWITCH_MATERIAL3
            ),
            AptioMenuItem(
                id = "main_to_award",
                label = "Launch Award BIOS UI",
                isSubmenu = true,
                helpText = "Switch to the classic blue VGA Award BIOS interface mode.",
                action = AptioRowAction.SWITCH_AWARD_BIOS
            )
        )

        AptioTab.ADVANCED -> listOf(
            AptioMenuItem(
                id = "adv_root_probe",
                label = "Root / SU Access Probe",
                valueText = "[${rootStatusLabel(state.rootAccess.status)}]",
                helpText = "Re-probe maestro-su and external su binaries (Magisk, KernelSU, APatch, CWM) to verify live root status.",
                action = AptioRowAction.REFRESH_ROOT
            ),
            AptioMenuItem(
                id = "adv_shell_backend",
                label = "Shell Backend Mode",
                valueText = "[${state.shellBackend.label}]",
                helpText = "Select execution backend for Shell and Terminal commands: Auto, Root, Shizuku, or User sh. Press Enter or +/- to change.",
                action = AptioRowAction.CYCLE_SHELL_BACKEND
            ),
            AptioMenuItem(
                id = "adv_shell_root",
                label = "Prefer Root Shell",
                valueText = if (state.shellRunAsRoot) "[Enabled]" else "[Disabled]",
                helpText = "When Enabled and root is granted, shell commands request uid=0 privileges.",
                action = AptioRowAction.TOGGLE_SHELL_AS_ROOT
            ),
            AptioMenuItem(
                id = "adv_legacy_su",
                label = "Legacy CWM SU Probe",
                valueText = if (state.legacySuEnabled) "[Enabled]" else "[Disabled]",
                helpText = "Enable detection for ClockworkMod Superuser paths on older devices below Android 8.",
                action = AptioRowAction.TOGGLE_LEGACY_SU
            ),
            AptioMenuItem(
                id = "adv_shizuku",
                label = "Shizuku Binder Check",
                valueText = if (state.shizukuState.isReady) "[Enabled]" else "[Disabled]",
                helpText = "Re-check Shizuku service status and request permission when installed on non-rooted devices.",
                action = AptioRowAction.REFRESH_SHIZUKU
            ),
            AptioMenuItem(
                id = "adv_run_id",
                label = "Run Quick 'id' Check",
                valueText = "[Exec]",
                helpText = "Execute a real 'id' command on the selected backend to verify active UID/GID privileges.",
                action = AptioRowAction.RUN_ID_CHECK
            ),
            AptioMenuItem(
                id = "adv_shell_log",
                label = "Shell / Terminal Output",
                isSubmenu = true,
                helpText = "View recent real shell and terminal command results inside Aptio Setup Utility.",
                action = AptioRowAction.OPEN_SHELL_OUTPUT
            ),
            AptioMenuItem(
                id = "adv_modules",
                label = "Open Module Store (M3)",
                isSubmenu = true,
                helpText = "Open the built-in Module Store in Material 3 mode to browse and verify modules.",
                action = AptioRowAction.OPEN_MODULE_STORE
            ),
            AptioMenuItem(
                id = "adv_files",
                label = "Open File Manager (M3)",
                isSubmenu = true,
                helpText = "Open Maestro File Commander (with browser tabs, AES-256-GCM/ChaCha20 encryption) in Material 3 mode.",
                action = AptioRowAction.OPEN_FILE_MANAGER
            ),
            AptioMenuItem(
                id = "adv_game_booster",
                label = "Built-in Game Booster",
                valueText = if (state.gameBooster.activeSnapshot != null) "[ACTIVE]" else "[Ready]",
                isSubmenu = true,
                helpText = "Open Built-in Game Booster (not a module): Thermal Guard (>45°C / >48°C), per-game profiles, auto-restore on exit.",
                action = AptioRowAction.OPEN_GAME_BOOSTER
            ),
            AptioMenuItem(
                id = "adv_secret_lab_v14",
                label = "Secret Lab Diagnostics",
                valueText = "[10 Tools]",
                isSubmenu = true,
                helpText = "Run the 10 read-only v1.4a diagnostic utilities: Storage, App Compat, Battery/Thermal History, Permissions, Processes, Network, Display, Backup & Module Inspectors.",
                action = AptioRowAction.OPEN_SECRET_LAB_V14
            ),
            AptioMenuItem(
                id = "adv_remote_control",
                label = "Remote Control [ADB/TLS]",
                valueText = if (state.remoteControl.secureListenerActive) "[HOSTING]" else "[${state.remoteControl.trustedDevices.size} Dev]",
                isSubmenu = true,
                helpText = "Manage authorized USB/Wireless ADB and AES-256-GCM encrypted peer sessions with pairing code, fingerprint pinning, allowlist & audit log.",
                action = AptioRowAction.OPEN_REMOTE_CONTROL
            ),
            AptioMenuItem(
                id = "adv_adb_terminal",
                label = "ADB Terminal [libadb.so]",
                valueText = when (state.adbTerminal.connectionState) {
                    com.example.data.model.AdbConnectionState.CONNECTED -> "[CONN]"
                    com.example.data.model.AdbConnectionState.PAIRING -> "[PAIR]"
                    com.example.data.model.AdbConnectionState.CONNECTING -> "[TRY]"
                    com.example.data.model.AdbConnectionState.UNAUTHORIZED -> "[UNAUTH]"
                    com.example.data.model.AdbConnectionState.ERROR -> "[ERR]"
                    com.example.data.model.AdbConnectionState.DISCONNECTED -> "[NO ROOT]"
                },
                isSubmenu = true,
                helpText = "Dedicated standalone ADB-only terminal (Wireless Debugging 127.0.0.1 pairing, adb connect, adb shell). Strictly excludes su/root.",
                action = AptioRowAction.OPEN_ADB_TERMINAL
            ),
            AptioMenuItem(
                id = "adv_benchmarks",
                label = "Benchmarks [Power/Thermals]",
                valueText = "[LIVE]",
                isSubmenu = true,
                helpText = "Live battery voltage, current, wattage, CPU/GPU/Battery temperatures, plus CPU/RAM/Crypto/Storage benchmark suite with Vdroop and thermal rise deltas.",
                action = AptioRowAction.OPEN_BENCHMARKS
            )
        )

        AptioTab.BOOT -> listOf(
            AptioMenuItem(
                id = "boot_target",
                label = "Target Boot Partition",
                valueText = "[${state.exactMatch?.exactTargetPartition ?: "N/A"}]",
                helpText = "Partition detected by exact-match heuristics for ${state.selectedEngine.displayName} (${state.exactMatch?.confidenceLabel ?: "pending"}).",
                action = AptioRowAction.OPEN_PARTITION_MAP
            ),
            AptioMenuItem(
                id = "boot_inspect_img",
                label = "Inspect Boot Image (.img)",
                isSubmenu = true,
                helpText = "Open the Android document picker to inspect a local boot.img or init_boot.img header and SHA-256 hash.",
                action = AptioRowAction.OPEN_BOOT_IMAGE_PICKER
            ),
            AptioMenuItem(
                id = "boot_inspect_zip",
                label = "Inspect Module Archive (.zip)",
                isSubmenu = true,
                helpText = "Open the Android document picker to inspect a local module ZIP safely before flashing.",
                action = AptioRowAction.OPEN_MODULE_ZIP_PICKER
            ),
            AptioMenuItem(
                id = "boot_guide",
                label = "8-Step Rooting Guide",
                valueText = "[${state.completedCount}/${state.totalStepsCount}]",
                isSubmenu = true,
                helpText = "Browse the tailored device-aware rooting guide steps and toggle step completion inside Aptio mode.",
                action = AptioRowAction.OPEN_GUIDE_STEPS
            ),
            AptioMenuItem(
                id = "boot_part_map",
                label = "Android Partition Map",
                isSubmenu = true,
                helpText = "View reference map of Android partitions, mount roles, and whether systemless root modifies them.",
                action = AptioRowAction.OPEN_PARTITION_MAP
            )
        )

        AptioTab.SECURITY -> buildList {
            add(
                AptioMenuItem(
                    id = "sec_safeguard",
                    label = "Safeguard",
                    valueText = if (state.gameBooster.rootModeSafeguardEnabled) "[ON]" else "[WARN!]",
                    isSubmenu = true,
                    helpText = "Navigate Settings -> Safeguard -> Game Booster -> Root Mode -> Safeguard, plus Totally Unrelated -> Make it easier shortcut.",
                    action = AptioRowAction.OPEN_SAFEGUARD_SETTINGS
                )
            )
            if (state.gameBooster.makeSafeguardEasier) {
                add(
                    AptioMenuItem(
                        id = "sec_safeguard_shortcut",
                        label = "Root Mode Safeguard",
                        valueText = if (state.gameBooster.rootModeSafeguardEnabled) "[Enabled]" else "[Disabled!]",
                        helpText = "Shortcut enabled by Totally Unrelated -> Make it easier. Controls the exact same Root Mode Safeguard preference.",
                        action = AptioRowAction.TOGGLE_ROOT_SAFEGUARD
                    )
                )
            }
            add(
                AptioMenuItem(
                    id = "sec_selinux",
                    label = "SELinux Enforcement",
                    valueText = "[${state.rootAccess.selinuxMode.ifBlank { "Restricted" }}]",
                    helpText = "Read-only SELinux status reported by the device kernel. Re-probes root state on selection.",
                    action = AptioRowAction.REFRESH_ROOT
                )
            )
            add(
                AptioMenuItem(
                    id = "sec_policies",
                    label = "Superuser App Policies",
                    valueText = "[${state.superuserPolicies.size} apps]",
                    isSubmenu = true,
                    helpText = "Inspect saved Superuser allow/deny policies managed by Rooting Maestro.",
                    action = AptioRowAction.OPEN_SUPERUSER_POLICIES
                )
            )
            add(
                AptioMenuItem(
                    id = "sec_notices",
                    label = "Safety & Recovery Notices",
                    isSubmenu = true,
                    helpText = "Read critical bootloader unlock, dm-verity, data-wipe, and brick recovery warnings.",
                    action = AptioRowAction.OPEN_SAFETY_NOTICES
                )
            )
            add(
                AptioMenuItem(
                    id = "sec_file_enc",
                    label = "File Encryption Engine",
                    valueText = "[AES-256-GCM]",
                    isSubmenu = true,
                    helpText = "Integrated inside existing File Manager: AES-256-GCM, ChaCha20-Poly1305, AES-256-CBC+HMAC with PBKDF2 120k iterations. Opens File Manager.",
                    action = AptioRowAction.OPEN_FILE_MANAGER
                )
            )
            add(
                AptioMenuItem(
                    id = "sec_reset_guide",
                    label = "Reset Guide Progress",
                    valueText = "[Clear]",
                    helpText = "Clears completed checkmarks in the 8-Step Rooting Guide. Prompts for confirmation before proceeding.",
                    action = AptioRowAction.PROMPT_RESET_GUIDE
                )
            )
        }

        AptioTab.SAVE_EXIT -> listOf(
            AptioMenuItem(
                id = "exit_save",
                label = "Save Changes and Exit",
                helpText = "Saves current preferences and exits Aptio Setup Utility back to Material 3 mode.",
                action = AptioRowAction.PROMPT_SAVE_EXIT
            ),
            AptioMenuItem(
                id = "exit_discard",
                label = "Discard Changes and Exit",
                helpText = "Exits Aptio Setup Utility confirmation dialog back to Material 3 without altering guide progress.",
                action = AptioRowAction.PROMPT_DISCARD_EXIT
            ),
            AptioMenuItem(
                id = "exit_defaults",
                label = "Restore Defaults",
                helpText = "Resets interface defaults (Experienced persona, Magisk engine, Auto shell backend) after confirmation.",
                action = AptioRowAction.PROMPT_LOAD_DEFAULTS
            ),
            AptioMenuItem(
                id = "exit_m3",
                label = "Switch to Material 3 UI",
                isSubmenu = true,
                helpText = "Open the modern Material 3 layout immediately.",
                action = AptioRowAction.SWITCH_MATERIAL3
            ),
            AptioMenuItem(
                id = "exit_award",
                label = "Switch to Award BIOS UI",
                isSubmenu = true,
                helpText = "Open the classic blue VGA Award BIOS interface mode immediately.",
                action = AptioRowAction.SWITCH_AWARD_BIOS
            ),
            AptioMenuItem(
                id = "exit_backup_restore",
                label = "Survive-Uninstall Backup",
                valueText = if (state.backupState.shouldShowSevenDayReminder()) "[7D DUE]" else "[Ready]",
                isSubmenu = true,
                helpText = "Export/Import .maestro-backup.zip (Full, Modules, Settings, Game Booster Profiles), last auto-backup status, 7-day reminder & restore verification.",
                action = AptioRowAction.OPEN_BACKUP_RESTORE
            ),
            AptioMenuItem(
                id = "exit_wizard",
                label = "Re-run Setup Wizard",
                helpText = "Show the Windows XP Welcome splash and first-run Setup Wizard again after confirmation.",
                action = AptioRowAction.PROMPT_RERUN_WIZARD
            )
        )
    }

    fun nextRole(current: UserRole): UserRole =
        UserRole.entries[(current.ordinal + 1) % UserRole.entries.size]

    fun nextEngine(current: RootEngine): RootEngine =
        RootEngine.entries[(current.ordinal + 1) % RootEngine.entries.size]

    fun nextShellBackend(current: ShellExecutionBackend): ShellExecutionBackend =
        ShellExecutionBackend.entries[(current.ordinal + 1) % ShellExecutionBackend.entries.size]

    fun nextDesignMode(current: UiDesignMode): UiDesignMode =
        UiDesignMode.entries[(current.ordinal + 1) % UiDesignMode.entries.size]

    fun statusBadge(state: MaestroUiState): String = when (state.rootAccess.status) {
        RootStatusLevel.GRANTED -> "ROOTED"
        RootStatusLevel.DENIED_OR_UNAVAILABLE -> "DENIED"
        else -> "NON-ROOT"
    }
}
