package com.example.data.model

enum class GameBoostProfile(
    val id: String,
    val title: String,
    val subtitle: String
) {
    MAX_FPS(
        id = "max_fps",
        title = "Max FPS",
        subtitle = "BGMI / CODM / Genshin — full CPU + GPU boost"
    ),
    BALANCED(
        id = "balanced",
        title = "Balanced",
        subtitle = "Normal games — medium boost, cooler temps"
    ),
    BATTERY_SAVER(
        id = "battery_saver",
        title = "Battery Saver",
        subtitle = "Casual games — light boost, save battery"
    ),
    CUSTOM(
        id = "custom",
        title = "Custom",
        subtitle = "Toggle each optimization method per game"
    );

    companion object {
        fun fromId(id: String?): GameBoostProfile =
            entries.firstOrNull { it.id == id } ?: BALANCED
    }
}

enum class GameBoostCategory(val label: String) {
    CPU("CPU"),
    GPU("GPU"),
    RAM("RAM"),
    THERMAL("Thermal"),
    NETWORK("Network"),
    SYSTEM("System")
}

enum class GameBoostMethod(
    val id: String,
    val category: GameBoostCategory,
    val label: String,
    val description: String,
    val requiresRoot: Boolean
) {
    CPU_GOVERNOR(
        id = "cpu_governor",
        category = GameBoostCategory.CPU,
        label = "CPU Governor",
        description = "Switches governor to performance / schedutil; restores on exit.",
        requiresRoot = true
    ),
    CPU_AFFINITY(
        id = "cpu_affinity",
        category = GameBoostCategory.CPU,
        label = "Big-Core Affinity",
        description = "Pins game PID to big cores and leaves background on little cores.",
        requiresRoot = true
    ),
    CPU_MIN_FREQ(
        id = "cpu_min_freq",
        category = GameBoostCategory.CPU,
        label = "Raise CPU Min Freq",
        description = "Lifts scaling_min_freq slightly; never raises max above stock.",
        requiresRoot = true
    ),
    GPU_MIN_FREQ(
        id = "gpu_min_freq",
        category = GameBoostCategory.GPU,
        label = "Raise GPU Min Freq",
        description = "Lifts GPU minimum clock slightly; keeps max clock at stock.",
        requiresRoot = true
    ),
    GPU_FORCE_RENDER(
        id = "gpu_force_render",
        category = GameBoostCategory.GPU,
        label = "Force GPU Rendering",
        description = "Enables hardware-accelerated rendering properties while gaming.",
        requiresRoot = true
    ),
    RAM_KILL_BG(
        id = "ram_kill_bg",
        category = GameBoostCategory.RAM,
        label = "Kill Background Apps",
        description = "Stops non-essential background processes to free memory.",
        requiresRoot = false
    ),
    RAM_DROP_CACHES(
        id = "ram_drop_caches",
        category = GameBoostCategory.RAM,
        label = "Clear / Drop Safe Caches",
        description = "Root drops clean pagecache; Shizuku runs safe pm trim-caches.",
        requiresRoot = false
    ),
    RAM_LMK_LOCK(
        id = "ram_lmk_lock",
        category = GameBoostCategory.RAM,
        label = "Lock Game in RAM (LMK)",
        description = "Lowers game oom_score_adj so LowMemoryKiller avoids killing it.",
        requiresRoot = true
    ),
    THERMAL_GUARD(
        id = "thermal_guard",
        category = GameBoostCategory.THERMAL,
        label = "Maestro Thermal Guard",
        description = "Hard cut-off: >45°C drops to Balanced, >48°C restores & warns.",
        requiresRoot = true
    ),
    NET_FLUSH_DNS(
        id = "net_flush_dns",
        category = GameBoostCategory.NETWORK,
        label = "Flush DNS Cache",
        description = "Clears resolver DNS cache at game launch.",
        requiresRoot = true
    ),
    NET_LOW_LATENCY_DNS(
        id = "net_low_latency_dns",
        category = GameBoostCategory.NETWORK,
        label = "Low-Latency DNS",
        description = "Sets Private DNS to one.one.one.one while gaming; restores on exit.",
        requiresRoot = true
    ),
    NET_PAUSE_SYNC(
        id = "net_pause_sync",
        category = GameBoostCategory.NETWORK,
        label = "Pause Background Sync",
        description = "Pauses auto-sync / store updates while gaming; restores on exit.",
        requiresRoot = true
    ),
    SYS_DISABLE_DOZE(
        id = "sys_disable_doze",
        category = GameBoostCategory.SYSTEM,
        label = "Disable Doze for Game",
        description = "Whitelists game from battery optimization while active.",
        requiresRoot = false
    ),
    SYS_AUTO_DND(
        id = "sys_auto_dnd",
        category = GameBoostCategory.SYSTEM,
        label = "Auto Do Not Disturb",
        description = "Silences distracting notifications while gaming; restores on exit.",
        requiresRoot = false
    ),
    SYS_MAX_REFRESH_RATE(
        id = "sys_max_refresh_rate",
        category = GameBoostCategory.SYSTEM,
        label = "Lock Max Refresh Rate",
        description = "Pins peak/min refresh rate to device max; restores on exit.",
        requiresRoot = false
    )
}

enum class ThermalGuardDecision {
    KEEP,
    THROTTLE_TO_BALANCED,
    EMERGENCY_RESTORE
}

data class InstalledBoostApp(
    val packageName: String,
    val appLabel: String,
    val isGame: Boolean
)

data class GameProfileConfig(
    val packageName: String,
    val appLabel: String,
    val profile: GameBoostProfile = GameBoostProfile.BALANCED,
    val customMethods: Set<String> = emptySet()
)

data class BoostLogEntry(
    val id: Long,
    val timestampMs: Long,
    val packageName: String,
    val category: String,
    val target: String,
    val oldValue: String,
    val newValue: String,
    val action: String,
    val backendLabel: String
)

enum class GameBoosterTier(
    val id: String,
    val badgeLabel: String,
    val shortLabel: String
) {
    NO_ROOT(
        id = "no_root",
        badgeLabel = "No-Root Mode - Basic Optimizations Only",
        shortLabel = "No-Root"
    ),
    ADB(
        id = "adb",
        badgeLabel = "ADB Mode - Wireless Debugging Boost (uid=2000)",
        shortLabel = "ADB"
    ),
    SHIZUKU(
        id = "shizuku",
        badgeLabel = "Shizuku Mode - Shell Optimizations (No Root)",
        shortLabel = "Shizuku"
    ),
    ROOT(
        id = "root",
        badgeLabel = "Root Mode - Full Kernel & System Boost",
        shortLabel = "Root"
    );

    companion object {
        fun fromId(id: String?): GameBoosterTier? =
            entries.firstOrNull { it.id == id }
    }
}

data class GameBoosterSettings(
    val hudEnabled: Boolean = false,
    val dndEnabled: Boolean = true,
    val displayLockEnabled: Boolean = false,
    val freezeBackgroundApps: Boolean = false,
    val aotCompileGame: Boolean = false,
    val hudTopOffsetDp: Int = 56
)

data class GameBoosterPermissionStatus(
    val canDrawOverlays: Boolean = false,
    val dndAccessGranted: Boolean = false,
    val canWriteSettings: Boolean = false,
    val usageAccessGranted: Boolean = false
)

data class BackgroundAppInfo(
    val packageName: String,
    val appLabel: String,
    val isGame: Boolean = false,
    val lastUsedMs: Long = 0L
)

data class DeviceQuickStats(
    val availRamMb: Long = 0L,
    val totalRamMb: Long = 0L,
    val freeStorageMb: Long = 0L,
    val totalStorageMb: Long = 0L,
    val maestroCacheBytes: Long = 0L
)

data class BoostRestoreSnapshot(
    val packageName: String,
    val appLabel: String,
    val profile: GameBoostProfile,
    val backendLabel: String,
    val appliedAtMs: Long,
    val savedValues: Map<String, String> = emptyMap(),
    val appliedMethods: Set<String> = emptySet(),
    val tier: GameBoosterTier = GameBoosterTier.ROOT
)

data class GameBoosterUiState(
    val apps: List<InstalledBoostApp> = emptyList(),
    val appsLoaded: Boolean = false,
    val profiles: Map<String, GameProfileConfig> = emptyMap(),
    val activeSnapshot: BoostRestoreSnapshot? = null,
    val logs: List<BoostLogEntry> = emptyList(),
    val currentTempC: Float? = null,
    val thermalDecision: ThermalGuardDecision = ThermalGuardDecision.KEEP,
    val busy: Boolean = false,
    val statusBanner: String? = null,
    val tier: GameBoosterTier = GameBoosterTier.NO_ROOT,
    val settings: GameBoosterSettings = GameBoosterSettings(),
    val permissions: GameBoosterPermissionStatus = GameBoosterPermissionStatus(),
    val backgroundApps: List<BackgroundAppInfo> = emptyList(),
    val quickStats: DeviceQuickStats = DeviceQuickStats(),
    val shizukuInstalled: Boolean = false,
    val hudActive: Boolean = false,
    val rootModeSafeguardEnabled: Boolean = true,
    val makeSafeguardEasier: Boolean = false
)
