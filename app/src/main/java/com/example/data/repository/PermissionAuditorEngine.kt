package com.example.data.repository

import android.content.Context
import com.example.data.model.DiagnosticCheckStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class PermissionSensitivity(val label: String) {
    SPECIAL_HIGH("Special / High Impact"),
    PRIVACY("Privacy Sensitive"),
    DIAGNOSTIC("System / Diagnostic")
}

data class AuditedPermissionGroup(
    val permissionName: String,
    val shortName: String,
    val sensitivity: PermissionSensitivity,
    val explanation: String,
    val grantedApps: List<String>,
    val requestedOnlyApps: List<String>
)

data class PermissionAuditReport(
    val sampledAtMs: Long,
    val accessMethod: String,
    val overallStatus: DiagnosticCheckStatus,
    val statusExplanation: String,
    val visibleAppCount: Int,
    val includeSystemApps: Boolean,
    val totalSensitiveGrants: Int,
    val groups: List<AuditedPermissionGroup>
)

/**
 * Read-only Permission Auditor reusing [AppInspectorEngine.inspectInstalledApps].
 * Groups sensitive permissions across visible apps with neutral explanations (no false alarms).
 */
object PermissionAuditorEngine {

    private data class PermRule(
        val name: String,
        val sensitivity: PermissionSensitivity,
        val explanation: String
    )

    private val TRACKED_RULES = listOf(
        PermRule(
            "android.permission.SYSTEM_ALERT_WINDOW",
            PermissionSensitivity.SPECIAL_HIGH,
            "Allows drawing overlays above other apps. Legitimate for floating tools or chat heads, but noteworthy when granted broadly."
        ),
        PermRule(
            "android.permission.REQUEST_INSTALL_PACKAGES",
            PermissionSensitivity.SPECIAL_HIGH,
            "Allows prompting to install APK packages from outside an app store (normal for browsers, file managers, F-Droid)."
        ),
        PermRule(
            "android.permission.BIND_ACCESSIBILITY_SERVICE",
            PermissionSensitivity.SPECIAL_HIGH,
            "Grants deep screen/input accessibility control when enabled in system settings."
        ),
        PermRule(
            "android.permission.WRITE_SECURE_SETTINGS",
            PermissionSensitivity.DIAGNOSTIC,
            "Allows changing protected Android system settings; typically granted only to system apps or via ADB/Shizuku/Root."
        ),
        PermRule(
            "android.permission.READ_LOGS",
            PermissionSensitivity.DIAGNOSTIC,
            "Allows reading system log buffers beyond the app's own PID."
        ),
        PermRule(
            "android.permission.QUERY_ALL_PACKAGES",
            PermissionSensitivity.PRIVACY,
            "Allows querying the full list of installed apps (normal for launchers, security tools, and auditors)."
        ),
        PermRule(
            "android.permission.READ_SMS",
            PermissionSensitivity.PRIVACY,
            "Grants read access to SMS messages (normal for messaging or backup apps)."
        ),
        PermRule(
            "android.permission.CAMERA",
            PermissionSensitivity.PRIVACY,
            "Grants access to device cameras."
        ),
        PermRule(
            "android.permission.RECORD_AUDIO",
            PermissionSensitivity.PRIVACY,
            "Grants access to the microphone."
        ),
        PermRule(
            "android.permission.ACCESS_FINE_LOCATION",
            PermissionSensitivity.PRIVACY,
            "Grants precise GPS/network location access."
        )
    )

    suspend fun audit(
        context: Context,
        includeSystemApps: Boolean = false
    ): PermissionAuditReport = withContext(Dispatchers.IO) {
        val apps = AppInspectorEngine.inspectInstalledApps(context, includeSystemApps = includeSystemApps)
        buildReport(apps, includeSystemApps)
    }

    internal fun buildReport(
        apps: List<InspectedAppDetails>,
        includeSystemApps: Boolean
    ): PermissionAuditReport {
        val groups = TRACKED_RULES.mapNotNull { rule ->
            val granted = mutableListOf<String>()
            val requestedOnly = mutableListOf<String>()
            apps.forEach { app ->
                val isGranted = rule.name in app.grantedPermissions
                val isRequested = rule.name in app.requestedPermissions
                if (isGranted) {
                    granted += "${app.appName} (${app.packageName})"
                } else if (isRequested) {
                    requestedOnly += "${app.appName} (${app.packageName})"
                }
            }
            if (granted.isEmpty() && requestedOnly.isEmpty()) null
            else AuditedPermissionGroup(
                permissionName = rule.name,
                shortName = rule.name.substringAfterLast('.'),
                sensitivity = rule.sensitivity,
                explanation = rule.explanation,
                grantedApps = granted.sorted(),
                requestedOnlyApps = requestedOnly.sorted()
            )
        }.sortedWith(compareByDescending<AuditedPermissionGroup> { it.grantedApps.size }.thenBy { it.shortName })

        val totalGrants = groups.sumOf { it.grantedApps.size }
        val highImpactGrants = groups.filter { it.sensitivity == PermissionSensitivity.SPECIAL_HIGH }
            .sumOf { it.grantedApps.size }

        val status = when {
            apps.isEmpty() -> DiagnosticCheckStatus.UNAVAILABLE
            highImpactGrants > 0 -> DiagnosticCheckStatus.INFO
            else -> DiagnosticCheckStatus.PASS
        }
        val explanation = when {
            apps.isEmpty() -> "No visible packages returned (Android 11+ package visibility rules may apply)."
            highImpactGrants > 0 -> "Found $totalGrants tracked permission grant(s) across ${apps.size} visible app(s), including $highImpactGrants high-impact grant(s). Review individually — many are legitimate."
            else -> "Scanned ${apps.size} visible app(s). No special high-impact grants detected among tracked permissions."
        }

        return PermissionAuditReport(
            sampledAtMs = System.currentTimeMillis(),
            accessMethod = "Standard PackageManager API (Read-only; respects Android 11+ package visibility)",
            overallStatus = status,
            statusExplanation = explanation,
            visibleAppCount = apps.size,
            includeSystemApps = includeSystemApps,
            totalSensitiveGrants = totalGrants,
            groups = groups
        )
    }
}
