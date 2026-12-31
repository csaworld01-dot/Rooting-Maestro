package com.example.data.repository

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class DebloatState {
    ACTIVE_SYSTEM,
    FROZEN,
    UNINSTALLED_FOR_USER
}

data class DebloatAppEntry(
    val packageName: String,
    val appLabel: String,
    val state: DebloatState,
    val isOemOrBloatCandidate: Boolean
)

/**
 * Rooted Debloater & Frozen App Manager.
 * Uses pm list packages (-s, -d, -u) plus root pm disable-user / uninstall / enable /
 * cmd package install-existing. Strictly validates package names before any shell command.
 */
object RootDebloaterManager {

    private val SAFE_PACKAGE_REGEX = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$")

    private val BLOAT_KEYWORDS = listOf(
        "facebook", "meta.", "tiktok", "netflix", "spotify", "amazon",
        "bloat", "promo", "telemetry", "analytics", "feedback",
        "bixby", "samsung.android.game", "samsung.android.ardrawing",
        "miui.analytics", "miui.msa", "xiaomi.mipicks", "xiaomi.joyose",
        "oppo.market", "heytap", "coloros.gamespace", "realme.",
        "oneplus.store", "qualcomm.qti.logkit", "carrier", "verizon", "att.", "tmobile"
    )

    internal fun isValidPackageName(pkg: String): Boolean = SAFE_PACKAGE_REGEX.matches(pkg)

    internal fun isLikelyBloatware(packageName: String): Boolean {
        val lower = packageName.lowercase()
        return BLOAT_KEYWORDS.any { lower.contains(it) }
    }

    internal fun parsePackageList(output: String): Set<String> =
        output.lineSequence()
            .map { it.trim() }
            .filter { it.startsWith("package:") }
            .map { it.removePrefix("package:").trim() }
            .filter { isValidPackageName(it) }
            .toSet()

    suspend fun loadSystemApps(context: Context, suPath: String?): Result<List<DebloatAppEntry>> =
        withContext(Dispatchers.IO) {
            val script = """
                echo "===SYS==="
                pm list packages -s 2>/dev/null
                echo "===DIS==="
                pm list packages -d 2>/dev/null
                echo "===ALL_WITH_U==="
                pm list packages -s -u 2>/dev/null
            """.trimIndent()
            val out = if (!suPath.isNullOrBlank()) {
                runSuScriptCompat(suPath, script, timeoutSec = 25L)
            } else {
                runShScriptCompat(script, timeoutSec = 20L)
            }
            if (out.stdout.isBlank()) {
                return@withContext Result.failure(
                    IllegalStateException(out.stderr.ifBlank { "Unable to query packages via pm." })
                )
            }

            val sections = mutableMapOf<String, StringBuilder>()
            var current = ""
            out.stdout.lineSequence().forEach { raw ->
                val line = raw.trim()
                when (line) {
                    "===SYS===" -> current = "SYS"
                    "===DIS===" -> current = "DIS"
                    "===ALL_WITH_U===" -> current = "ALL"
                    else -> if (current.isNotEmpty()) {
                        sections.getOrPut(current) { StringBuilder() }.appendLine(line)
                    }
                }
            }

            val installedSys = parsePackageList(sections["SYS"]?.toString().orEmpty())
            val disabledAll = parsePackageList(sections["DIS"]?.toString().orEmpty())
            val allSysInclUninstalled = parsePackageList(sections["ALL"]?.toString().orEmpty())
            val pm = context.packageManager

            val combinedPkgs = (installedSys + allSysInclUninstalled).filter { it != context.packageName }
            val entries = combinedPkgs.map { pkg ->
                val state = when {
                    pkg !in installedSys -> DebloatState.UNINSTALLED_FOR_USER
                    pkg in disabledAll -> DebloatState.FROZEN
                    else -> DebloatState.ACTIVE_SYSTEM
                }
                val label = resolveLabelCompat(pm, pkg)
                DebloatAppEntry(
                    packageName = pkg,
                    appLabel = label,
                    state = state,
                    isOemOrBloatCandidate = isLikelyBloatware(pkg)
                )
            }.sortedWith(
                compareByDescending<DebloatAppEntry> { it.isOemOrBloatCandidate }
                    .thenBy { it.appLabel.lowercase() }
            )

            Result.success(entries)
        }

    private fun resolveLabelCompat(pm: PackageManager, pkg: String): String {
        return runCatching {
            val info = if (AndroidApiCompatEngine.usePackageInfoFlagsApi33() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(PackageManager.MATCH_UNINSTALLED_PACKAGES.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(pkg, PackageManager.GET_UNINSTALLED_PACKAGES)
            }
            pm.getApplicationLabel(info).toString().ifBlank { pkg.substringAfterLast('.') }
        }.getOrElse { pkg.substringAfterLast('.') }
    }

    suspend fun freezeApp(suPath: String, packageName: String): Result<String> = withContext(Dispatchers.IO) {
        if (!isValidPackageName(packageName)) {
            return@withContext Result.failure(IllegalArgumentException("Invalid package name"))
        }
        val out = runSuScriptCompat(suPath, "pm disable-user --user 0 $packageName 2>&1", timeoutSec = 15L)
        if (out.exitCode == 0 || out.stdout.contains("disabled-user", ignoreCase = true)) {
            Result.success("Frozen $packageName")
        } else {
            Result.failure(IllegalStateException(out.stdout.ifBlank { out.stderr.ifBlank { "Freeze failed" } }))
        }
    }

    suspend fun uninstallAppForUser(suPath: String, packageName: String): Result<String> = withContext(Dispatchers.IO) {
        if (!isValidPackageName(packageName)) {
            return@withContext Result.failure(IllegalArgumentException("Invalid package name"))
        }
        val out = runSuScriptCompat(suPath, "pm uninstall --user 0 $packageName 2>&1", timeoutSec = 20L)
        val combined = "${out.stdout}\n${out.stderr}"
        val hasFailure = combined.contains("Failure", ignoreCase = true) ||
            combined.contains("Error", ignoreCase = true) ||
            combined.contains("not installed for", ignoreCase = true)
        if (!hasFailure && (out.stdout.contains("Success", ignoreCase = true) || out.exitCode == 0)) {
            Result.success("Uninstalled $packageName for user 0")
        } else {
            Result.failure(IllegalStateException(out.stdout.ifBlank { out.stderr.ifBlank { "Uninstall failed" } }))
        }
    }

    suspend fun restoreApp(suPath: String, entry: DebloatAppEntry): Result<String> = withContext(Dispatchers.IO) {
        if (!isValidPackageName(entry.packageName)) {
            return@withContext Result.failure(IllegalArgumentException("Invalid package name"))
        }
        val cmd = if (entry.state == DebloatState.UNINSTALLED_FOR_USER) {
            "cmd package install-existing --user 0 ${entry.packageName} 2>&1 || pm install-existing ${entry.packageName} 2>&1"
        } else {
            "pm enable --user 0 ${entry.packageName} 2>&1 || pm enable ${entry.packageName} 2>&1"
        }
        val out = runSuScriptCompat(suPath, cmd, timeoutSec = 20L)
        val combined = "${out.stdout}\n${out.stderr}"
        val hasFailure = combined.contains("Failure", ignoreCase = true) ||
            combined.contains("could not be enabled", ignoreCase = true) ||
            combined.contains("not enabled", ignoreCase = true) ||
            combined.contains("Exception", ignoreCase = true) ||
            combined.contains("doesn't exist", ignoreCase = true)
        val ok = !hasFailure && (
            out.exitCode == 0 ||
                out.stdout.contains("new state: enabled", ignoreCase = true) ||
                out.stdout.contains("installed for user", ignoreCase = true)
            )
        if (ok) {
            Result.success("Restored ${entry.packageName}")
        } else {
            Result.failure(
                IllegalStateException(
                    out.stdout.ifBlank {
                        out.stderr.ifBlank { "Restore failed (on Android 7.1.2, pm enable works for frozen apps)" }
                    }
                )
            )
        }
    }
}
