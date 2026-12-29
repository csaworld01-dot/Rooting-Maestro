package com.example.data.model

/**
 * Dedicated in-app sub-screens launched from the Home Technician Dashboard.
 */
enum class TechnicianSection(
    val title: String,
    val shortTitle: String,
    val subtitle: String,
    val privilegeLabel: String
) {
    TECHNICIAN_REPORT(
        title = "Technician Report Generator",
        shortTitle = "Health Report",
        subtitle = "Unified report & export",
        privilegeLabel = "Standard APIs (Read-only)"
    ),
    BATTERY_DIAGNOSTICS(
        title = "Battery Diagnostics",
        shortTitle = "Battery",
        subtitle = "Health, temp, current",
        privilegeLabel = "BatteryManager (No root)"
    ),
    CPU_GPU_MONITOR(
        title = "CPU & GPU Monitor",
        shortTitle = "CPU & GPU",
        subtitle = "Clocks, load & GLES",
        privilegeLabel = "API + EGL + Sysfs (RO)"
    ),
    DISPLAY_DIAGNOSTICS(
        title = "Display Diagnostics",
        shortTitle = "Display",
        subtitle = "Hz, HDR & pixel test",
        privilegeLabel = "DisplayManager (No root)"
    ),
    USB_PERIPHERALS(
        title = "USB & Peripherals",
        shortTitle = "USB & I/O",
        subtitle = "USB, input & audio",
        privilegeLabel = "USB/Input/Audio (RO)"
    ),
    THERMAL_DIAGNOSTICS(
        title = "Thermal Diagnostics",
        shortTitle = "Thermals",
        subtitle = "Zones & headroom",
        privilegeLabel = "PowerManager + Sysfs"
    ),
    SENSOR_DIAGNOSTICS(
        title = "Hardware Sensor Tester",
        shortTitle = "Sensor Tester",
        subtitle = "Live tests & status",
        privilegeLabel = "SensorManager (No root)"
    ),
    SYSTEM_PROPERTIES(
        title = "System Properties Explorer",
        shortTitle = "System Props",
        subtitle = "Searchable getprop",
        privilegeLabel = "getprop (RO; opt. SU)"
    ),
    PERMISSION_AUDITOR(
        title = "Permission Auditor",
        shortTitle = "Permissions",
        subtitle = "Sensitive grants audit",
        privilegeLabel = "PackageManager (RO)"
    ),
    WIFI_DIAGNOSTICS(
        title = "Wi-Fi Diagnostics",
        shortTitle = "Wi-Fi",
        subtitle = "Band, link & Wi-Fi std",
        privilegeLabel = "WifiManager (No root)"
    ),
    BENCHMARKS(
        title = "Maestro Benchmarks",
        shortTitle = "Benchmarks",
        subtitle = "CPU, RAM & storage",
        privilegeLabel = "Standard / Opt. mode"
    ),
    DEVICE_HEALTH(
        title = "Device Health Monitor",
        shortTitle = "Device Health",
        subtitle = "RAM, battery, thermals",
        privilegeLabel = "Standard APIs (No root)"
    ),
    LOG_ANALYZER(
        title = "Log Analyzer",
        shortTitle = "Log Analyzer",
        subtitle = "Search, filter & redact",
        privilegeLabel = "logcat (Opt. Root)"
    ),
    STORAGE_ANALYZER(
        title = "Storage Analyzer",
        shortTitle = "Storage",
        subtitle = "Folders, cache & large",
        privilegeLabel = "Scoped Storage (RO)"
    ),
    NETWORK_DIAGNOSTICS(
        title = "Network Diagnostics",
        shortTitle = "Network",
        subtitle = "Transport, DNS & RTT",
        privilegeLabel = "Connectivity API (RO)"
    ),
    APP_INSPECTOR(
        title = "App Inspector",
        shortTitle = "App Inspector",
        subtitle = "Versions & permissions",
        privilegeLabel = "PackageManager (RO)"
    ),
    COMPATIBILITY_CHECKER(
        title = "Compatibility Checker",
        shortTitle = "Compatibility",
        subtitle = "Match vs device specs",
        privilegeLabel = "Local specs (No root)"
    )
}

/**
 * Verified effective privilege level derived strictly from an executed shell probe (`id`),
 * never inferred merely from installed root managers or running background services.
 */
enum class VerifiedPrivilegeLevel(val badgeLabel: String) {
    UNVERIFIED("CHECKING"),
    NON_ROOT("NON-ROOT"),
    SHIZUKU("SHIZUKU"),
    ROOT("ROOT")
}

data class VerifiedShellSession(
    val level: VerifiedPrivilegeLevel = VerifiedPrivilegeLevel.UNVERIFIED,
    val uid: Int? = null,
    val idOutput: String = "",
    val backendUsed: ShellExecutionBackend = ShellExecutionBackend.USER,
    val verifiedAtMs: Long = 0L,
    val note: String = "Tap verify or run a command to confirm active session UID."
) {
    val displayBadge: String
        get() = when {
            level == VerifiedPrivilegeLevel.UNVERIFIED -> "UNVERIFIED"
            uid != null -> "${level.badgeLabel} (uid=$uid)"
            else -> level.badgeLabel
        }
}

/**
 * Standardized diagnostic status for individual checks and unified report sections.
 */
enum class DiagnosticCheckStatus(val label: String) {
    PASS("PASS"),
    INFO("INFO"),
    WARN("WARN"),
    UNAVAILABLE("UNAVAILABLE"),
    RESTRICTED("RESTRICTED")
}

/**
 * User experience persona chosen during the first-run Setup Wizard and editable in Settings.
 */
enum class UserRole(
    val id: String,
    val title: String,
    val description: String
) {
    BEGINNER(
        id = "beginner",
        title = "New to rooting",
        description = "Shows Guide first and hides advanced tools by default"
    ),
    EXPERIENCED(
        id = "experienced",
        title = "Experienced",
        description = "Shows normal Home + Root layout"
    ),
    TECHNICIAN(
        id = "technician",
        title = "Technician",
        description = "Shows Technician Toolkit front and center, all 17 tools visible"
    );

    companion object {
        fun fromId(id: String?): UserRole =
            entries.firstOrNull { it.id == id } ?: EXPERIENCED
    }
}
