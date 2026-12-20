package com.example.data.model

enum class UiDesignMode(val id: String, val displayName: String, val shortLabel: String) {
    MATERIAL3("material3", "Material 3", "M3"),
    AWARD_BIOS("award_bios", "Award BIOS", "BIOS");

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
    POST("Post-Root", "PHASE 4: POST")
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

enum class MaterialTab(val label: String) {
    HOME("Home"),
    FINDER("Finder"),
    GUIDE("Guide"),
    COMMANDS("Cmds"),
    HELP("Help")
}

enum class BiosScreen {
    MAIN_MENU,
    FILE_FINDER,
    DEVICE_INFO,
    GUIDE_LIST,
    GUIDE_DETAIL,
    COMMANDS,
    PARTITION_MAP,
    SAFETY,
    TROUBLESHOOT
}
