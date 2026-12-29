package com.example.data.repository

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class InspectedAppDetails(
    val appName: String,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val targetSdk: Int,
    val minSdk: Int?,
    val isSystemApp: Boolean,
    val installSource: String?,
    val firstInstallTimeMs: Long,
    val lastUpdateTimeMs: Long,
    val requestedPermissions: List<String>,
    val grantedPermissions: List<String>
)

/**
 * Read-only Installed App Inspector extending [RootAppAuditor]'s PackageManager conventions.
 * Respects Android 11+ package visibility restrictions and separates requested vs granted permissions.
 */
object AppInspectorEngine {

    @Suppress("DEPRECATION")
    suspend fun inspectInstalledApps(
        context: Context,
        includeSystemApps: Boolean = false
    ): List<InspectedAppDetails> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val packages: List<PackageInfo> = runCatching {
            if (AndroidApiCompatEngine.usePackageInfoFlagsApi33() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()))
            } else {
                pm.getInstalledPackages(PackageManager.GET_PERMISSIONS)
            }
        }.getOrDefault(emptyList())

        packages.mapNotNull { pkgInfo ->
            val appInfo = pkgInfo.applicationInfo ?: return@mapNotNull null
            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            if (isSystem && !includeSystemApps) return@mapNotNull null

            val label = runCatching { pm.getApplicationLabel(appInfo).toString() }
                .getOrDefault(pkgInfo.packageName)
            val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pkgInfo.longVersionCode
            } else {
                pkgInfo.versionCode.toLong()
            }
            val minSdk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                appInfo.minSdkVersion.takeIf { it > 0 }
            } else null

            val installer = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && AndroidApiCompatEngine.currentEffectiveApi() >= Build.VERSION_CODES.R) {
                    pm.getInstallSourceInfo(pkgInfo.packageName).installingPackageName
                } else {
                    pm.getInstallerPackageName(pkgInfo.packageName)
                }
            }.getOrNull()

            val (requested, granted) = extractPermissionSplit(
                names = pkgInfo.requestedPermissions,
                flags = pkgInfo.requestedPermissionsFlags
            )

            InspectedAppDetails(
                appName = label,
                packageName = pkgInfo.packageName,
                versionName = pkgInfo.versionName ?: "Unknown",
                versionCode = versionCode,
                targetSdk = appInfo.targetSdkVersion,
                minSdk = minSdk,
                isSystemApp = isSystem,
                installSource = installer,
                firstInstallTimeMs = pkgInfo.firstInstallTime,
                lastUpdateTimeMs = pkgInfo.lastUpdateTime,
                requestedPermissions = requested,
                grantedPermissions = granted
            )
        }.sortedBy { it.appName.lowercase(Locale.US) }
    }

    internal fun extractPermissionSplit(
        names: Array<String>?,
        flags: IntArray?
    ): Pair<List<String>, List<String>> {
        if (names == null || names.isEmpty()) return emptyList<String>() to emptyList()
        val granted = mutableListOf<String>()
        names.forEachIndexed { idx, perm ->
            val f = flags?.getOrNull(idx) ?: 0
            if ((f and PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0) {
                granted += perm
            }
        }
        return names.toList().sorted() to granted.sorted()
    }

    fun formatTimestamp(ms: Long): String {
        if (ms <= 0L) return "Unavailable"
        return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(ms))
    }

    fun filterApps(
        apps: List<InspectedAppDetails>,
        query: String
    ): List<InspectedAppDetails> {
        val q = query.trim().lowercase(Locale.US)
        if (q.isEmpty()) return apps
        return apps.filter {
            it.appName.lowercase(Locale.US).contains(q) ||
                it.packageName.lowercase(Locale.US).contains(q)
        }
    }
}
