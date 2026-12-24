package com.example.data.repository

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import com.example.data.model.SuPolicyDecision
import com.example.data.model.SuperuserAppPolicy

enum class AppAuditFilter(val label: String) {
    ALL("All"),
    HIGH_RISK("High Risk"),
    SUPERUSER("Superuser"),
    DEBUGGABLE("Debuggable"),
    SIDELOADED("Sideloaded")
}

data class AuditedAppEntry(
    val packageName: String,
    val appName: String,
    val uid: Int,
    val versionName: String,
    val riskScore: Int,
    val riskFlags: List<String>,
    val isDebuggable: Boolean,
    val isSideloaded: Boolean,
    val installerPackage: String?,
    val superuserDecision: SuPolicyDecision?
) {
    val isHighRisk: Boolean get() = riskScore >= 3 || superuserDecision == SuPolicyDecision.ALLOW
}

/**
 * Real PackageManager-based Root App & Permission Auditor (API 24+ safe).
 * Routes PackageInfo flag calls through [AndroidApiCompatEngine] so devices
 * capped below API 33 always use the legacy bitmask overload.
 */
object RootAppAuditor {

    private val SENSITIVE_PERMS = mapOf(
        "android.permission.SYSTEM_ALERT_WINDOW" to 1,
        "android.permission.REQUEST_INSTALL_PACKAGES" to 2,
        "android.permission.BIND_ACCESSIBILITY_SERVICE" to 2,
        "android.permission.QUERY_ALL_PACKAGES" to 1,
        "android.permission.READ_SMS" to 2,
        "android.permission.RECEIVE_SMS" to 2,
        "android.permission.WRITE_SECURE_SETTINGS" to 2,
        "android.permission.READ_LOGS" to 1
    )

    private val KNOWN_STORES = setOf(
        "com.android.vending",
        "com.amazon.venezuela",
        "org.fdroid.fdroid",
        "com.google.android.feedback",
        "com.sec.android.app.samsungapps"
    )

    fun scoreRisk(
        requestedPermissions: List<String>,
        isDebuggable: Boolean,
        isSideloaded: Boolean,
        suDecision: SuPolicyDecision?
    ): Pair<Int, List<String>> {
        var score = 0
        val flags = mutableListOf<String>()
        requestedPermissions.forEach { perm ->
            val weight = SENSITIVE_PERMS[perm]
            if (weight != null) {
                score += weight
                flags.add(perm.substringAfterLast('.'))
            }
        }
        if (isDebuggable) {
            score += 2
            flags.add("DEBUGGABLE")
        }
        if (isSideloaded) {
            score += 1
            flags.add("SIDELOADED")
        }
        if (suDecision == SuPolicyDecision.ALLOW) {
            score += 3
            flags.add("ROOT ALLOWED")
        } else if (suDecision == SuPolicyDecision.DENY) {
            flags.add("ROOT DENIED")
        }
        return score to flags.distinct()
    }

    fun filterApps(
        apps: List<AuditedAppEntry>,
        query: String,
        filter: AppAuditFilter
    ): List<AuditedAppEntry> {
        val q = query.trim().lowercase()
        return apps.filter { app ->
            val matchesQuery = q.isEmpty() ||
                app.appName.lowercase().contains(q) ||
                app.packageName.lowercase().contains(q)
            val matchesFilter = when (filter) {
                AppAuditFilter.ALL -> true
                AppAuditFilter.HIGH_RISK -> app.isHighRisk
                AppAuditFilter.SUPERUSER -> app.superuserDecision != null
                AppAuditFilter.DEBUGGABLE -> app.isDebuggable
                AppAuditFilter.SIDELOADED -> app.isSideloaded
            }
            matchesQuery && matchesFilter
        }
    }

    @Suppress("DEPRECATION")
    fun scanInstalledUserApps(
        context: Context,
        superuserPolicies: List<SuperuserAppPolicy>
    ): List<AuditedAppEntry> {
        val pm = context.packageManager
        val suByUid = superuserPolicies.associateBy { it.uid }

        val packages: List<PackageInfo> = runCatching {
            if (AndroidApiCompatEngine.usePackageInfoFlagsApi33() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()))
            } else {
                pm.getInstalledPackages(PackageManager.GET_PERMISSIONS)
            }
        }.getOrDefault(emptyList())

        return packages.mapNotNull { pkgInfo ->
            val appInfo = pkgInfo.applicationInfo ?: return@mapNotNull null
            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            if (isSystem && !suByUid.containsKey(appInfo.uid)) return@mapNotNull null

            val label = runCatching { pm.getApplicationLabel(appInfo).toString() }
                .getOrDefault(pkgInfo.packageName)
            val isDebuggable = (appInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
            val installer = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && AndroidApiCompatEngine.currentEffectiveApi() >= Build.VERSION_CODES.R) {
                    pm.getInstallSourceInfo(pkgInfo.packageName).installingPackageName
                } else {
                    pm.getInstallerPackageName(pkgInfo.packageName)
                }
            }.getOrNull()
            val isSideloaded = installer == null || installer !in KNOWN_STORES
            val suDecision = suByUid[appInfo.uid]?.decision
            val perms = pkgInfo.requestedPermissions?.toList().orEmpty()
            val (score, flags) = scoreRisk(perms, isDebuggable, isSideloaded, suDecision)

            AuditedAppEntry(
                packageName = pkgInfo.packageName,
                appName = label,
                uid = appInfo.uid,
                versionName = pkgInfo.versionName ?: "?",
                riskScore = score,
                riskFlags = flags,
                isDebuggable = isDebuggable,
                isSideloaded = isSideloaded,
                installerPackage = installer,
                superuserDecision = suDecision
            )
        }.sortedWith(compareByDescending<AuditedAppEntry> { it.riskScore }.thenBy { it.appName.lowercase() })
    }
}
