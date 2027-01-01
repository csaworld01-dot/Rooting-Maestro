package com.example.data.model

enum class UiDesignMode(val id: String, val displayName: String, val shortLabel: String) {
    MATERIAL3("material3", "Material 3", "M3"),
    AWARD_BIOS("award_bios", "Award BIOS", "BIOS"),
    APTIO_BIOS("aptio_bios", "Aptio Setup", "APTIO");

    companion object {
        fun fromId(id: String?): UiDesignMode =
            entries.firstOrNull { it.id == id } ?: MATERIAL3
    }
}

enum class MaterialDarkPref(val id: String, val label: String) {
    DARK("dark", "Dark"),
    LIGHT("light", "Light"),
    SYSTEM("system", "System");

    companion object {
        fun fromId(id: String?): MaterialDarkPref =
            entries.firstOrNull { it.id == id } ?: DARK
    }
}

enum class RiskLevel(val label: String) {
    LOW("LOW RISK"),
    MODERATE("MODERATE"),
    HIGH("HIGH RISK"),
    CRITICAL("DATA WIPE")
}

enum class CommandCategory(val label: String, val biosLabel: String) {
    ALL("All", "ALL CMDS"),
    ADB("ADB", "ADB SHELL"),
    FASTBOOT("Fastboot", "FASTBOOT"),
    VERIFY("Verify", "DIAGNOSTIC"),
    RECOVERY("Recovery", "RESCUE")
}

enum class RootPhase(val label: String, val biosCode: String) {
    PREP("Preparation", "PHASE 1: PREP"),
    UNLOCK("Bootloader", "PHASE 2: UNLK"),
    PATCH("Patch & Flash", "PHASE 3: FLSH"),
    POST("Post-Root", "PHASE 4: POST"),
    FASTBOOT("Fastboot", "PHASE 5: FBT")
}

data class GuideCommand(
    val label: String,
    val command: String,
    val note: String
)

data class GuideStep(
    val id: String,
    val stepNumber: Int,
    val biosMenuCode: String,
    val title: String,
    val shortTitle: String,
    val phase: RootPhase,
    val risk: RiskLevel,
    val estimatedMinutes: Int,
    val summary: String,
    val details: List<String>,
    val warning: String? = null,
    val tip: String? = null,
    val commands: List<GuideCommand> = emptyList()
)

data class CommandSnippet(
    val id: String,
    val title: String,
    val command: String,
    val category: CommandCategory,
    val description: String,
    val caution: String? = null
)

data class PartitionInfo(
    val name: String,
    val modifiedBySystemless: Boolean,
    val era: String,
    val role: String,
    val biosTag: String
)

data class TroubleshootingItem(
    val id: String,
    val symptom: String,
    val cause: String,
    val fixSteps: List<String>,
    val severity: RiskLevel
)

data class SafetyNotice(
    val id: String,
    val title: String,
    val description: String,
    val severity: RiskLevel
)

data class DeviceSpecItem(
    val label: String,
    val value: String,
    val status: ReadinessStatus,
    val hint: String
)

enum class ReadinessStatus(val label: String, val biosTag: String) {
    OK("READY", "[  OK  ]"),
    INFO("INFO", "[ INFO ]"),
    WARN("CHECK", "[ WARN ]"),
    DETECTED("FOUND", "[DETECT]")
}

data class DeviceReadinessReport(
    val manufacturer: String,
    val model: String,
    val deviceCode: String,
    val androidVersion: String,
    val sdkInt: Int,
    val securityPatch: String,
    val primaryAbi: String,
    val supportedAbis: String,
    val bootloaderVersion: String,
    val kernelVersion: String,
    val buildTags: String,
    val buildType: String,
    val hardware: String,
    val totalRamMb: Long,
    val totalStorageGb: Double,
    val freeStorageGb: Double,
    val likelyTargetPartition: String,
    val targetPartitionReason: String,
    val suBinaryDetected: Boolean,
    val testKeysBuild: Boolean,
    val specs: List<DeviceSpecItem>
)

enum class RootEngine(
    val id: String,
    val displayName: String,
    val shortName: String,
    val biosTag: String,
    val approach: String,
    val repoUrl: String
) {
    MAGISK(
        id = "magisk",
        displayName = "Magisk",
        shortName = "Magisk",
        biosTag = "MAGISK ",
        approach = "Ramdisk patch (init_boot / boot)",
        repoUrl = "https://github.com/topjohnwu/Magisk/releases/latest"
    ),
    KERNELSU(
        id = "kernelsu",
        displayName = "KernelSU",
        shortName = "KSU",
        biosTag = "KRNLSU ",
        approach = "GKI kernel-level root (boot.img)",
        repoUrl = "https://github.com/tiann/KernelSU/releases/latest"
    ),
    APATCH(
        id = "apatch",
        displayName = "APatch",
        shortName = "APatch",
        biosTag = "APATCH ",
        approach = "KernelPatch supercall (boot.img)",
        repoUrl = "https://github.com/bmax121/APatch/releases/latest"
    );

    companion object {
        fun fromId(id: String?): RootEngine =
            entries.firstOrNull { it.id == id } ?: MAGISK
    }
}

data class OfficialSourceLink(
    val title: String,
    val subtitle: String,
    val url: String
)

data class ExactFlashMatch(
    val engine: RootEngine,
    val oemFamily: String,
    val deviceSummary: String,
    val codename: String,
    val exactBuildId: String,
    val securityPatch: String,
    val kernelRelease: String,
    val detectedKmi: String?,
    val isGkiLikely: Boolean,
    val exactTargetPartition: String,
    val exactStockFileName: String,
    val exactFirmwarePattern: String,
    val exactPatchedOutputName: String,
    val flashMethod: String,
    val confidenceLabel: String,
    val matchReason: String,
    val lifeSaverTips: List<String>,
    val flashCommand: String,
    val rescueCommand: String,
    val verifyCommand: String,
    val officialLinks: List<OfficialSourceLink>
)

data class BootImageInspectionResult(
    val fileName: String,
    val fileSizeBytes: Long,
    val sha256Hex: String,
    val magic: String,
    val headerVersion: Int?,
    val detectedType: String,
    val kernelSizeBytes: Long,
    val ramdiskSizeBytes: Long,
    val embeddedOsVersion: String?,
    val embeddedPatchLevel: String?,
    val matchesDeviceOs: Boolean?,
    val matchesDevicePatch: Boolean?,
    val matchesExpectedTarget: Boolean,
    val verdictTitle: String,
    val verdictDetail: String,
    val verdictLevel: ReadinessStatus
)

sealed interface ImageAnalysisState {
    data object Idle : ImageAnalysisState
    data class Analyzing(val fileName: String) : ImageAnalysisState
    data class Success(val result: BootImageInspectionResult) : ImageAnalysisState
    data class Error(val message: String) : ImageAnalysisState
}

enum class LifeSaverSection(val label: String) {
    MENU("Menu"),
    LINEAGE_FINDER("LineageOS"),
    TWRP_FINDER("TWRP"),
    RESCUE_KIT("Rescue"),
    PARTITION_VAULT("Vault"),
    PRE_FLASH_HEALTH("Health"),
    EMERGENCY_KIT("SafeMode"),
    BOOTLOOP_STOPPER("Stopper"),
    KERNEL_INSPECTOR("SELinux"),
    DEBLOATER("Debloat"),
    PROP_TWEAKER("Props"),
    LOG_VIEWER("Logs"),
    SU_CONFLICT_DOCTOR("SU Doctor"),
    API_COMPAT("API Cap"),
    SYSTEM_SNAPSHOT("Snapshots"),
    APP_AUDITOR("App Audit"),
    FILE_MANAGER("Files")
}

data class PartitionBlockEntry(
    val name: String,
    val blockPath: String,
    val sizeBytes: Long,
    val isActiveSlot: Boolean,
    val isRecommended: Boolean
)

data class PartitionBackupEntry(
    val fileName: String,
    val filePath: String,
    val partitionName: String,
    val sizeBytes: Long,
    val sha256: String,
    val modifiedEpochSec: Long
)

data class PartitionVaultState(
    val activeSlot: String = "",
    val byNameDir: String = "",
    val discoveredPartitions: List<PartitionBlockEntry> = emptyList(),
    val backups: List<PartitionBackupEntry> = emptyList(),
    val isScanning: Boolean = false,
    val dumpingPartition: String? = null,
    val verifyingPath: String? = null,
    val lastStatusMessage: String? = null,
    val lastError: String? = null
)

data class LineageBuildInfo(
    val version: String,
    val buildType: String,
    val date: String,
    val fileName: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val sha256: String?,
    val recoveryFileName: String?,
    val recoveryUrl: String?
)

data class LineageWebLookupResult(
    val checkedAtMs: Long,
    val codename: String,
    val deviceSummary: String,
    val androidVersion: String,
    val officialFound: Boolean,
    val recommendedVersion: String,
    val recommendedAndroidVersion: String,
    val recommendedFileName: String,
    val recommendedRecoveryImage: String,
    val downloadPageUrl: String,
    val wikiPageUrl: String,
    val builds: List<LineageBuildInfo>,
    val recoveryFlashCommand: String,
    val sideloadCommand: String,
    val statusSummary: String,
    val notes: List<String>,
    val searchLinks: List<OfficialSourceLink>
)

data class RootWebLookupResult(
    val checkedAtMs: Long,
    val engine: RootEngine,
    val latestEngineVersion: String?,
    val latestEngineAssetName: String?,
    val latestEngineReleaseUrl: String,
    val latestEngineDownloadUrl: String?,
    val exactPixelBuildFound: Boolean?,
    val statusSummary: String,
    val isOfflineFallback: Boolean,
    val webSearchLinks: List<OfficialSourceLink>
)

data class TwrpBuildInfo(
    val fileName: String,
    val pageUrl: String,
    val directHint: String
)

data class TwrpWebLookupResult(
    val checkedAtMs: Long,
    val codename: String,
    val deviceSummary: String,
    val androidVersion: String,
    val officialFound: Boolean,
    val deviceIndexUrl: String,
    val builds: List<TwrpBuildInfo>,
    val recommendedFileName: String,
    val flashMethod: String,
    val installCommand: String,
    val altCommand: String,
    val statusSummary: String,
    val notes: List<String>,
    val searchLinks: List<OfficialSourceLink>
)

data class GuideWebMatchResult(
    val checkedAtMs: Long,
    val deviceSummary: String,
    val codename: String,
    val androidVersion: String,
    val buildId: String,
    val firmwareVersion: String,
    val kernelRelease: String,
    val detectedKmi: String?,
    val recommendedEngine: RootEngine,
    val oemFamily: String,
    val targetPartition: String,
    val flashMethod: String,
    val latestReleaseTag: String?,
    val latestReleaseUrl: String,
    val officialDocsUrl: String,
    val statusSummary: String,
    val isOfflineFallback: Boolean,
    val links: List<OfficialSourceLink>
)

sealed interface WebLookupState<out T> {
    data object Idle : WebLookupState<Nothing>
    data object Loading : WebLookupState<Nothing>
    data class Ready<T>(val data: T) : WebLookupState<T>
}

enum class BiosPaletteMode(val id: String, val label: String) {
    CLASSIC_BLUE("classic_blue", "VGA Blue"),
    PHOSPHOR_GREEN("phosphor_green", "IBM Green"),
    AMBER_CRT("amber_crt", "Amber CRT");

    companion object {
        fun fromId(id: String?): BiosPaletteMode =
            entries.firstOrNull { it.id == id } ?: CLASSIC_BLUE
    }
}

data class CpuBenchResult(
    val durationMs: Long,
    val hashesComputed: Int,
    val hashesPerSec: Long,
    val availableCores: Int
)

enum class MaterialTab(val label: String) {
    HOME("Home"),
    ROOT("Root"),
    SUPERUSER("Superuser"),
    MODULES("Store"),
    FINDER("Finder"),
    GUIDE("Guide"),
    LAB("Lab"),
    REMOTE("Remote"),
    HELP("Help")
}

enum class BiosScreen {
    MAIN_MENU,
    ROOT_MANAGER,
    SUPERUSER,
    MODULE_STORE,
    LIFE_SAVER_MENU,
    FILE_FINDER,
    TWRP_FINDER,
    RESCUE_KIT,
    PARTITION_VAULT,
    PRE_FLASH_HEALTH,
    EMERGENCY_KIT,
    BOOTLOOP_STOPPER,
    KERNEL_INSPECTOR,
    DEBLOATER,
    PROP_TWEAKER,
    LOG_VIEWER,
    SU_CONFLICT_DOCTOR,
    API_COMPAT,
    SYSTEM_SNAPSHOT,
    APP_AUDITOR,
    FILE_MANAGER,
    GAME_BOOSTER,
    BACKUP_SYSTEM,
    SAFEGUARD_SETTINGS,
    DEVICE_INFO,
    GUIDE_LIST,
    GUIDE_DETAIL,
    COMMANDS,
    PARTITION_MAP,
    SAFETY,
    TROUBLESHOOT,
    UNNECESSARY_LAB,
    REMOTE_CONTROL,
    ADB_TERMINAL,
    BENCHMARKS
}

// --- Real Root Manager & Local Module ZIP Inspector ---

enum class RootStatusLevel {
    UNKNOWN,
    CHECKING,
    GRANTED,
    DENIED_OR_UNAVAILABLE,
    NOT_ROOTED
}

data class RootAccessState(
    val status: RootStatusLevel = RootStatusLevel.UNKNOWN,
    val suPathFound: String? = null,
    val providerName: String = "None detected",
    val providerVersion: String? = null,
    val isStandaloneMaestroSu: Boolean = false,
    val legacySuCompatActive: Boolean = false,
    val maestroDaemonOnline: Boolean = false,
    val sbinSuTarget: String = "",
    val sbinSuIsMaestro: Boolean = false,
    val defaultSuVersion: String = "",
    val bootTakeoverInstalled: Boolean = false,
    val takeoverActive: Boolean = false,
    val magiskStillHandlingPrompts: Boolean = false,
    val moduleRootDir: String = "/data/adb/modules",
    val uidLine: String = "",
    val selinuxMode: String = "Unknown",
    val installerBinary: String? = null,
    val checkedPaths: List<String> = emptyList(),
    val diagnosticMessage: String = "Tap \"Check Root\" to probe maestro-su and external su binaries.",
    val lastCheckedMs: Long = 0L
)

enum class ShellExecutionBackend(val label: String, val shortTag: String, val promptPrefix: String) {
    AUTO("Auto", "AUTO", "$"),
    ROOT("Root (su)", "ROOT", "#"),
    SHIZUKU("Shizuku", "SHIZUKU", "S$"),
    USER("App Shell", "SH", "$")
}

data class ShizukuAccessState(
    val installed: Boolean = false,
    val binderAlive: Boolean = false,
    val permissionGranted: Boolean = false,
    val shizukuVersion: Int = -1,
    val serverUid: Int = -1,
    val statusMessage: String = "Tap \"Refresh\" to check Shizuku service status.",
    val lastCheckedMs: Long = 0L
) {
    val isReady: Boolean get() = binderAlive && permissionGranted
    val isRootBacked: Boolean get() = isReady && serverUid == 0
    val badgeLabel: String
        get() = when {
            !installed && !binderAlive -> "NOT INSTALLED"
            !binderAlive -> "STOPPED"
            !permissionGranted -> "NO PERM"
            serverUid == 0 -> "READY (ROOT)"
            serverUid == 2000 -> "READY (ADB)"
            else -> "READY (UID $serverUid)"
        }
    val modeSummary: String
        get() = when {
            !installed && !binderAlive -> "Install Shizuku to unlock ADB-privileged shell & file access without root."
            !binderAlive -> "Shizuku is installed but not running. Start it via Wireless Debugging or ADB."
            !permissionGranted -> "Shizuku service is running. Grant permission to Rooting Maestro."
            serverUid == 0 -> "Connected to Shizuku running with root privileges (uid=0)."
            serverUid == 2000 -> "Connected to Shizuku ADB shell (uid=2000) — ideal for non-rooted devices."
            else -> "Connected to Shizuku (uid=$serverUid)."
        }
}

data class MaestroSuBundleInfo(
    val version: String,
    val socketName: String,
    val homeDir: String,
    val sourceBytes: Long,
    val sourceSha256: String,
    val installScriptSha256: String,
    val environmentBootstrapped: Boolean,
    val deviceAbi: String = "arm64-v8a",
    val binaryAssetName: String? = null,
    val binaryBundled: Boolean = false,
    val binaryInstalledOnDevice: Boolean = false
)

enum class MaestroSuInstallHealth(val label: String) {
    COMPLETE("Installed & Active"),
    PARTIAL("Partially Missing"),
    COMPLETELY_MISSING("Completely Missing")
}

data class MaestroSuHealthReport(
    val health: MaestroSuInstallHealth,
    val binaryPresent: Boolean,
    val daemonOnline: Boolean,
    val sbinSuIsMaestro: Boolean,
    val bootHookInstalled: Boolean,
    val missingComponents: List<String>
)

enum class SuPolicyDecision(val id: String, val label: String) {
    ALLOW("allow", "Allow"),
    DENY("deny", "Deny"),
    ASK("ask", "Ask Every Time");

    companion object {
        fun fromId(raw: String?): SuPolicyDecision = when (raw?.trim()?.lowercase()) {
            "allow" -> ALLOW
            "deny" -> DENY
            else -> ASK
        }
    }
}

data class SuperuserAppPolicy(
    val uid: Int,
    val packageName: String,
    val appName: String,
    val decision: SuPolicyDecision,
    val rememberForever: Boolean,
    val lastUpdatedMs: Long
)

data class SuperuserRequestLog(
    val id: String,
    val timestampMs: Long,
    val uid: Int,
    val packageName: String,
    val appName: String,
    val granted: Boolean,
    val commandPreview: String
)

data class MaestroSuPolicyEntry(
    val uid: Int,
    val allow: Boolean
)

data class InstalledModule(
    val id: String,
    val name: String,
    val version: String,
    val versionCode: String,
    val author: String,
    val description: String,
    val isDisabled: Boolean,
    val isMarkedForRemoval: Boolean,
    val hasUpdate: Boolean
)

data class ShellHistoryEntry(
    val id: Long,
    val command: String,
    val asRoot: Boolean,
    val exitCode: Int,
    val stdout: String,
    val stderr: String,
    val durationMs: Long,
    val backendLabel: String = if (asRoot) "ROOT" else "SH"
)

data class ModuleZipInspection(
    val fileName: String,
    val fileSizeBytes: Long,
    val sha256Hex: String,
    val moduleId: String?,
    val moduleName: String?,
    val moduleVersion: String?,
    val moduleAuthor: String?,
    val moduleDescription: String?,
    val hasModuleProp: Boolean,
    val hasCustomizeScript: Boolean,
    val entryCount: Int,
    val uriString: String,
    val hasPostFsData: Boolean = false,
    val hasServiceScript: Boolean = false,
    val hasUninstallScript: Boolean = false,
    val hasSystemOverlay: Boolean = false,
    val hasZygisk: Boolean = false,
    val propLintErrors: Int = 0,
    val propLintWarnings: Int = 0,
    val propLintSummary: String? = null
)

enum class ModuleFilterMode(val label: String) {
    ALL("All"),
    ACTIVE("Active"),
    DISABLED("Disabled"),
    QUEUED("Queued")
}

enum class ModuleBulkAction {
    DISABLE_ALL,
    ENABLE_ALL,
    CLEAR_REMOVALS
}

sealed interface ModuleZipState {
    data object Idle : ModuleZipState
    data object Inspecting : ModuleZipState
    data class Inspected(val info: ModuleZipInspection) : ModuleZipState
    data class Installing(val info: ModuleZipInspection) : ModuleZipState
    data class InstallFinished(
        val info: ModuleZipInspection,
        val exitCode: Int,
        val output: String
    ) : ModuleZipState
    data class Error(val message: String) : ModuleZipState
}

enum class PowerAction(val label: String, val command: String, val warning: String) {
    REBOOT("Reboot System", "reboot", "Performs a normal device reboot."),
    RECOVERY("Reboot Recovery", "reboot recovery", "Reboots directly into recovery (TWRP / Lineage / stock)."),
    BOOTLOADER("Reboot Bootloader", "reboot bootloader", "Reboots into Fastboot / Bootloader mode.")
}

// --- Live Web Module Store ---

enum class ModuleStoreCategory(val label: String, val queryTerm: String) {
    ALL("All", "magisk module"),
    SYSTEM("System", "magisk module systemless"),
    ZYGISK("Zygisk", "zygisk module"),
    ADBLOCK("Adblock", "magisk hosts adblock"),
    AUDIO("Audio", "magisk audio mod"),
    PRIVACY("Privacy", "magisk play integrity shamiko")
}

data class StoreModuleItem(
    val repoFullName: String,
    val name: String,
    val author: String,
    val description: String,
    val stars: Int,
    val latestVersion: String,
    val assetName: String?,
    val directDownloadUrl: String?,
    val assetSizeBytes: Long,
    val releasePageUrl: String,
    val repoUrl: String,
    val updatedDate: String,
    val isFeatured: Boolean = false
)

sealed interface ModuleStoreLoadState {
    data object Idle : ModuleStoreLoadState
    data object Loading : ModuleStoreLoadState
    data class Ready(
        val items: List<StoreModuleItem>,
        val sourceSummary: String,
        val checkedAtMs: Long
    ) : ModuleStoreLoadState
    data class Error(val message: String) : ModuleStoreLoadState
}

