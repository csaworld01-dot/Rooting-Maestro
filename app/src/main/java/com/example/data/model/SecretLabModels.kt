package com.example.data.model

import com.example.data.repository.DisplayDiagnosticReport
import com.example.data.repository.NetworkDiagnosticReport
import com.example.data.repository.StorageAnalysisReport

enum class SecretLabToolId(val title: String, val shortTitle: String, val summary: String) {
    STORAGE_ANALYZER("Storage Analyzer", "Storage", "Scoped-storage safe breakdown & large files"),
    APP_COMPAT_MATRIX("App Compatibility Matrix", "Compat", "Target SDK, ABI & version warnings"),
    BATTERY_HISTORY("Battery History Lab", "Battery", "Voltage, temp, health & live history"),
    THERMAL_HISTORY("Thermal History Recorder", "Thermal", "Sensor timeline & throttling events"),
    PERMISSION_MONITOR("Permission Change Monitor", "Perms", "Snapshot diff for runtime permissions"),
    PROCESS_OBSERVER("Process Observer", "Processes", "Accessible PIDs, RAM & system guards"),
    NETWORK_LAB("Network Diagnostics Lab", "Network", "Interfaces, IP/DNS & safe checks"),
    DISPLAY_INSPECTOR("Display Capability Inspector", "Display", "Modes, refresh rates, DPI & HDR"),
    BACKUP_VERIFIER("Backup Integrity Verifier", "BackupChk", "Read-only ZIP & manifest validation"),
    MODULE_INSPECTOR("Module Package Inspector", "ModInspect", "Static ZIP/script safety analysis")
}

// 1. Storage Analyzer wrapper
data class StorageLabReport(
    val base: StorageAnalysisReport,
    val categoryPercentages: Map<String, Float>,
    val largeDirectoryHints: List<Pair<String, Long>>
)

// 2. App Compatibility Matrix
enum class AppCompatSeverity(val label: String) {
    OK("OK"),
    WARNING("WARN"),
    INCOMPATIBLE("INCOMPATIBLE")
}

data class AppCompatFinding(
    val severity: AppCompatSeverity,
    val reason: String
)

data class AppCompatEntry(
    val packageName: String,
    val appLabel: String,
    val versionName: String,
    val targetSdk: Int,
    val minSdk: Int,
    val isSystemApp: Boolean,
    val isDebuggable: Boolean,
    val nativeAbis: List<String>,
    val severity: AppCompatSeverity,
    val findings: List<AppCompatFinding>
)

data class AppCompatMatrixReport(
    val sampledAtMs: Long,
    val deviceSdk: Int,
    val deviceAbis: List<String>,
    val entries: List<AppCompatEntry>,
    val incompatibleCount: Int,
    val warningCount: Int,
    val okCount: Int
)

// 3. Battery History Lab
data class BatteryHistorySample(
    val timestampMs: Long,
    val levelPercent: Int?,
    val voltageMv: Int?,
    val temperatureC: Float?,
    val currentMa: Float?,
    val chargingState: String,
    val plugSource: String,
    val healthLabel: String
)

data class BatteryHistoryReport(
    val recording: Boolean = false,
    val samples: List<BatteryHistorySample> = emptyList(),
    val minTempC: Float? = null,
    val maxTempC: Float? = null,
    val avgTempC: Float? = null,
    val minVoltageMv: Int? = null,
    val maxVoltageMv: Int? = null,
    val unavailableMetrics: List<String> = emptyList(),
    val lastError: String? = null
)

// 4. Thermal History Recorder
data class ThermalHistorySample(
    val timestampMs: Long,
    val osThermalStatusLabel: String,
    val osThermalCode: Int,
    val peakZoneTempC: Float?,
    val batteryTempC: Float?,
    val zoneCount: Int
)

data class ThermalThrottleEvent(
    val timestampMs: Long,
    val label: String,
    val detail: String,
    val tempC: Float?
)

data class ThermalHistoryReport(
    val recording: Boolean = false,
    val samples: List<ThermalHistorySample> = emptyList(),
    val throttleEvents: List<ThermalThrottleEvent> = emptyList(),
    val peakRecordedC: Float? = null,
    val note: String? = null
)

// 5. Permission Change Monitor
data class AppPermissionSnapshot(
    val packageName: String,
    val appLabel: String,
    val grantedPermissions: Set<String>
)

data class PermissionBaselineSnapshot(
    val capturedAtMs: Long,
    val apps: Map<String, AppPermissionSnapshot>
)

enum class PermissionChangeKind(val label: String) {
    GRANTED("GRANTED"),
    REVOKED("REVOKED"),
    APP_ADDED("APP ADDED"),
    APP_REMOVED("APP REMOVED")
}

data class PermissionChangeItem(
    val packageName: String,
    val appLabel: String,
    val permission: String,
    val kind: PermissionChangeKind,
    val detectedAtMs: Long
)

data class PermissionMonitorReport(
    val baselineCapturedAtMs: Long? = null,
    val lastCheckedAtMs: Long? = null,
    val trackedAppCount: Int = 0,
    val changes: List<PermissionChangeItem> = emptyList(),
    val note: String? = null
)

// 6. Process Observer
data class ObservedProcessEntry(
    val pid: Int,
    val processName: String,
    val uid: Int?,
    val rssKb: Long?,
    val importanceLabel: String,
    val isProtectedSystem: Boolean,
    val protectionReason: String? = null
)

data class ProcessObserverReport(
    val sampledAtMs: Long,
    val processes: List<ObservedProcessEntry>,
    val totalRamMb: Long,
    val availRamMb: Long,
    val visibilityNote: String
)

// 7. Network Diagnostics Lab
data class NetworkLabReport(
    val base: NetworkDiagnosticReport,
    val localOnlyMode: Boolean,
    val ipv4Count: Int,
    val ipv6Count: Int,
    val upInterfaceCount: Int
)

// 8. Display Capability Inspector
data class DisplayCapabilityReport(
    val base: DisplayDiagnosticReport,
    val maxRefreshRateHz: Float,
    val minRefreshRateHz: Float,
    val uniqueResolutions: List<String>,
    val physicalDiagonalInches: Float?,
    val densityBucket: String
)

// 9. Backup Integrity Verifier
enum class IntegrityVerdict(val label: String) {
    VALID("VALID"),
    VALID_WITH_WARNINGS("WARNINGS"),
    INVALID("INVALID")
}

data class BackupIntegrityReport(
    val fileName: String,
    val fileSizeBytes: Long,
    val verdict: IntegrityVerdict,
    val entryCount: Int,
    val scopeLabel: String?,
    val appVersion: String?,
    val createdAtMs: Long?,
    val sha256Hex: String,
    val verifiedEntries: List<String>,
    val missingEntries: List<String>,
    val malformedEntries: List<String>,
    val warnings: List<String>,
    val errorSummary: String? = null
)

// 10. Module Package Inspector
enum class StaticFindingSeverity(val label: String) {
    INFO("INFO"),
    WARN("WARN"),
    HIGH("HIGH"),
    CRITICAL("CRITICAL")
}

data class ModuleStaticFinding(
    val entryName: String,
    val lineNumber: Int,
    val severity: StaticFindingSeverity,
    val rule: String,
    val snippet: String
)

data class ModulePackageInspectionReport(
    val fileName: String,
    val fileSizeBytes: Long,
    val sha256Hex: String,
    val entryCount: Int,
    val moduleId: String?,
    val moduleName: String?,
    val moduleVersion: String?,
    val moduleVersionCode: String?,
    val moduleAuthor: String?,
    val moduleDescription: String?,
    val minMagisk: String?,
    val hasModuleProp: Boolean,
    val hasCustomizeScript: Boolean,
    val hasPostFsData: Boolean,
    val hasServiceScript: Boolean,
    val hasUninstallScript: Boolean,
    val hasZygisk: Boolean,
    val hasSystemOverlay: Boolean,
    val propErrors: Int,
    val propWarnings: Int,
    val zipSafetyWarnings: List<String>,
    val compatibilityWarnings: List<String>,
    val scriptFindings: List<ModuleStaticFinding>,
    val entriesPreview: List<String>,
    val overallRisk: StaticFindingSeverity
)

data class SecretLabState(
    val selectedTool: SecretLabToolId = SecretLabToolId.STORAGE_ANALYZER,
    val busyTool: SecretLabToolId? = null,
    val lastError: String? = null,
    val storageReport: StorageLabReport? = null,
    val appCompatReport: AppCompatMatrixReport? = null,
    val batteryHistory: BatteryHistoryReport = BatteryHistoryReport(),
    val thermalHistory: ThermalHistoryReport = ThermalHistoryReport(),
    val permissionReport: PermissionMonitorReport = PermissionMonitorReport(),
    val processReport: ProcessObserverReport? = null,
    val networkReport: NetworkLabReport? = null,
    val displayReport: DisplayCapabilityReport? = null,
    val backupVerifyReport: BackupIntegrityReport? = null,
    val moduleInspectReport: ModulePackageInspectionReport? = null
)
