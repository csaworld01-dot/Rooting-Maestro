package com.example.data.repository

import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import com.example.data.model.InstalledModule
import com.example.data.model.ModuleBulkAction
import com.example.data.model.ModuleFilterMode
import com.example.data.model.ModuleZipInspection
import com.example.data.model.PowerAction
import com.example.data.model.RootAccessState
import com.example.data.model.RootStatusLevel
import com.example.data.model.ShellHistoryEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.security.MessageDigest
import java.util.Properties
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

/**
 * Real root shell & module management backend.
 * Probes actual su binaries, executes real commands (never simulates root),
 * parses real /data/adb/modules/ directories when uid=0 is granted, and inspects
 * local module .zip archives via Android's zero-permission SAF picker.
 */
class RootShellManager(private val context: Context) {

    companion object {
        private val SU_CANDIDATE_PATHS = listOf(
            "/sbin/su",
            "/system/xbin/su",
            "/system/bin/su",
            "/debug_ramdisk/su",
            "/su/bin/su",
            "/system/su",
            "/data/local/xbin/su",
            "/data/local/bin/su",
            "/data/adb/ksu/bin/su",
            "/data/adb/ap/bin/su"
        )
        private val LEGACY_CWM_SU_PATHS = listOf(
            "/system/xbin/su",
            "/system/bin/su",
            "/sbin/su",
            "/system/bin/.ext/.su",
            "/su/bin/su",
            "/system/su"
        )
        private const val CWM_SUPERUSER_PKG = "com.koushikdutta.superuser"
        private const val COMMAND_TIMEOUT_SEC = 15L
        private const val INSTALL_TIMEOUT_SEC = 120L
        private const val MAX_OUTPUT_CHARS = 32_000

        const val DEFAULT_MODULE_DIR = "/data/adb/modules"
        val ALLOWED_MODULE_DIRS = listOf(
            DEFAULT_MODULE_DIR,
            MaestroSuEngine.MAESTRO_MODULES_DIR
        )

        fun resolveSafeModuleRootDir(candidate: String?): String {
            val cleaned = candidate?.trim()?.trimEnd('/')
            return if (cleaned != null && cleaned in ALLOWED_MODULE_DIRS) cleaned else DEFAULT_MODULE_DIR
        }

        fun filterModules(
            modules: List<InstalledModule>,
            query: String,
            mode: ModuleFilterMode
        ): List<InstalledModule> {
            val q = query.trim()
            return modules.filter { m ->
                val matchesMode = when (mode) {
                    ModuleFilterMode.ALL -> true
                    ModuleFilterMode.ACTIVE -> !m.isDisabled && !m.isMarkedForRemoval
                    ModuleFilterMode.DISABLED -> m.isDisabled && !m.isMarkedForRemoval
                    ModuleFilterMode.QUEUED -> m.isMarkedForRemoval
                }
                val matchesQuery = q.isEmpty() ||
                    m.name.contains(q, ignoreCase = true) ||
                    m.id.contains(q, ignoreCase = true) ||
                    m.author.contains(q, ignoreCase = true) ||
                    m.description.contains(q, ignoreCase = true)
                matchesMode && matchesQuery
            }
        }
    }

    private data class RawExecResult(
        val exitCode: Int,
        val stdout: String,
        val stderr: String,
        val durationMs: Long
    )

    /**
     * Checks Rooting Maestro's own standalone `maestro-su` binary FIRST, completely
     * separated from Magisk. Only falls back to external `su` providers if `maestro-su`
     * is not yet installed/running as uid=0.
     */
    suspend fun checkRootAccess(legacySuEnabled: Boolean = false): RootAccessState = withContext(Dispatchers.IO) {
        val candidatePaths = if (legacySuEnabled) {
            (LEGACY_CWM_SU_PATHS + SU_CANDIDATE_PATHS).distinct()
        } else {
            SU_CANDIDATE_PATHS
        }
        val checked = (MaestroSuEngine.MAESTRO_SU_PATHS + candidatePaths).distinct().toMutableList()
        val cwmPkgInstalled = isCwmSuperuserInstalled()
        val selinuxRaw = runCatching {
            execProcess(listOf("sh", "-c", "getenforce 2>/dev/null || cat /sys/fs/selinux/enforce 2>/dev/null"), 4L).stdout.trim()
        }.getOrDefault("")
        val selinux = when (selinuxRaw.lowercase()) {
            "enforcing", "1" -> "Enforcing"
            "permissive", "0" -> "Permissive"
            "" -> "Restricted"
            else -> selinuxRaw
        }

        // 1) Standalone maestro-su probe + HONEST takeover verification
        val maestroPath = MaestroSuEngine.MAESTRO_SU_PATHS.firstOrNull { path ->
            runCatching { File(path).exists() }.getOrDefault(false)
        }
        val daemonOnline = if (maestroPath != null) {
            runCatching {
                execProcess(listOf(maestroPath, "--status"), timeoutSec = 4L).exitCode == 0
            }.getOrDefault(false)
        } else false
        val sbinSuVer = runCatching {
            if (File("/sbin/su").exists()) {
                execProcess(listOf("/sbin/su", "-v"), timeoutSec = 4L).stdout.trim()
            } else ""
        }.getOrDefault("")
        val takeoverInfo = if (maestroPath != null) {
            parseKeyValueLines(
                runCatching {
                    execProcess(listOf(maestroPath, "--takeover-check"), timeoutSec = 4L).stdout
                }.getOrDefault("")
            )
        } else emptyMap()
        val sbinSuIsMaestro = sbinSuVer.contains("maestro-su", ignoreCase = true) ||
            takeoverInfo["sbin_su_is_maestro"] == "1"
        val pathSuIsMaestro = takeoverInfo["path_su_is_maestro"] == "1"
        val sbinSuTarget = takeoverInfo["sbin_su_target"].orEmpty().ifBlank {
            takeoverInfo["path_su_target"].orEmpty()
        }
        val bootHookInstalled = takeoverInfo["boot_script_installed"] == "1" ||
            runCatching { File("/data/adb/service.d/00-maestro-takeover.sh").exists() }.getOrDefault(false)
        val takeoverActive = daemonOnline && (sbinSuIsMaestro || pathSuIsMaestro)
        val resolvedMaestroSuPath = listOf("/sbin/su", "/system/xbin/su", "/system/bin/su", "/su/bin/su")
            .firstOrNull { candidate ->
                runCatching { File(candidate).exists() }.getOrDefault(false) &&
                    ((candidate == "/sbin/su" && sbinSuIsMaestro) ||
                        (candidate != "/sbin/su" && pathSuIsMaestro))
            } ?: maestroPath
        val magiskBinaryPresent = runCatching {
            File("/sbin/magisk").exists() || File("/data/adb/magisk").exists()
        }.getOrDefault(false)

        val maestroVer = if (maestroPath != null) {
            runCatching {
                execProcess(listOf(maestroPath, "-v"), timeoutSec = 4L).stdout.trim()
            }.getOrDefault("")
        } else ""
        val maestroIdProbe = if (maestroPath != null && daemonOnline) {
            runCatching {
                execProcess(listOf(maestroPath, "-c", "id"), timeoutSec = 8L)
            }.getOrNull()
        } else null
        val maestroUidOut = maestroIdProbe?.stdout?.trim().orEmpty()
        val maestroExitBug = maestroIdProbe != null && maestroIdProbe.exitCode != 0 && maestroUidOut.contains("uid=0")

        if (maestroPath != null && daemonOnline && takeoverActive) {
            if (maestroIdProbe != null && maestroIdProbe.exitCode == 0 && maestroUidOut.contains("uid=0")) {
                val mVer = maestroVer.ifBlank { MaestroSuEngine.MAESTRO_VERSION }
                val mSelinux = runCatching {
                    execProcess(listOf(maestroPath, "-c", "getenforce 2>/dev/null"), 5L).stdout.trim()
                }.getOrDefault("").ifBlank { selinux }
                return@withContext RootAccessState(
                    status = RootStatusLevel.GRANTED,
                    suPathFound = resolvedMaestroSuPath ?: maestroPath,
                    providerName = "maestro-su",
                    providerVersion = mVer,
                    isStandaloneMaestroSu = true,
                    maestroDaemonOnline = true,
                    sbinSuTarget = sbinSuTarget.ifBlank { maestroPath },
                    sbinSuIsMaestro = sbinSuIsMaestro || pathSuIsMaestro,
                    defaultSuVersion = sbinSuVer.ifBlank { mVer },
                    bootTakeoverInstalled = bootHookInstalled,
                    takeoverActive = true,
                    magiskStillHandlingPrompts = false,
                    moduleRootDir = MaestroSuEngine.MAESTRO_MODULES_DIR,
                    uidLine = maestroUidOut,
                    selinuxMode = mSelinux,
                    installerBinary = MaestroSuEngine.MAESTRO_MOD_BIN,
                    checkedPaths = checked,
                    diagnosticMessage = "Takeover ACTIVE: maestrod is online and /sbin/su routes to maestro-su. Root prompts appear in Rooting Maestro first.",
                    lastCheckedMs = System.currentTimeMillis()
                )
            }
        }

        // 2) Fallback probe for ALL existing external su providers (never stop at a broken/stub first binary!)
        val existingCandidates = candidatePaths.filter { path ->
            runCatching { File(path).exists() }.getOrDefault(false)
        }.toMutableList()

        val whichCandidate = runCatching {
            execProcess(listOf("sh", "-c", "command -v su"), timeoutSec = 4L)
                .stdout.trim().lineSequence().firstOrNull()?.takeIf { it.isNotBlank() }
        }.getOrNull()
        if (whichCandidate != null) {
            if (whichCandidate !in checked) checked.add(whichCandidate)
            if (whichCandidate !in existingCandidates) existingCandidates.add(whichCandidate)
        }
        if (existingCandidates.isEmpty()) {
            existingCandidates.add("su")
        }

        var foundPath: String? = existingCandidates.firstOrNull { it != "su" }
        var workingSu: String? = null
        var idAttempt: RawExecResult? = null
        val probeErrors = mutableListOf<String>()

        for (candidate in existingCandidates) {
            val attempt = execSuCommandCompat(candidate, "id", COMMAND_TIMEOUT_SEC, legacySuEnabled)
            val out = attempt?.stdout?.trim().orEmpty()
            if (attempt != null && attempt.exitCode == 0 && out.contains("uid=0")) {
                workingSu = candidate
                foundPath = candidate
                idAttempt = attempt
                break
            }
            if (idAttempt == null) idAttempt = attempt
            if (candidate != "su" || existingCandidates.size == 1) {
                val errHint = attempt?.stderr?.trim()?.replace('\n', ' ')?.take(60)
                    ?: "exec failed"
                val codeLabel = attempt?.exitCode?.toString() ?: "err"
                probeErrors.add("$candidate (exit $codeLabel${if (errHint.isNotBlank()) ": $errHint" else ""})")
            }
        }

        val suCmd = workingSu ?: foundPath ?: "su"
        val uidLine = idAttempt?.stdout?.trim().orEmpty()
        val isRootGranted = workingSu != null && uidLine.contains("uid=0")

        if (!isRootGranted) {
            val nonRootId = runCatching {
                execProcess(listOf("sh", "-c", "id"), 4L).stdout.trim()
            }.getOrDefault("")
            val hasAnySu = maestroPath != null || existingCandidates.any { it != "su" }
            val status = if (hasAnySu) RootStatusLevel.DENIED_OR_UNAVAILABLE else RootStatusLevel.NOT_ROOTED
            val probeDetail = probeErrors.joinToString(" | ").take(200)
            val magiskPresent = magiskBinaryPresent || sbinSuVer.contains("MAGISK", ignoreCase = true)
            val msg = when {
                maestroExitBug -> "maestro-su returned uid=0 but exit code ${maestroIdProbe?.exitCode} (old SIGCHLD bug in binary). Rebuild APK via GitHub Actions CI for v1.3.6 binary."
                maestroPath != null && daemonOnline && magiskPresent -> "maestrod is ONLINE, but external su denied UID (${probeDetail.ifBlank { "no details" }}). If Magisk previously denied Rooting Maestro, open Magisk → Superuser, switch Rooting Maestro ON, then tap Check Root again."
                maestroPath != null && daemonOnline && !sbinSuIsMaestro -> "maestro-su ($maestroPath) daemon is ONLINE, but /sbin/su still points to ${sbinSuVer.ifBlank { sbinSuTarget.ifBlank { "external su" } }}. Details: $probeDetail"
                maestroPath != null && daemonOnline -> "maestro-su is ONLINE and /sbin/su routes to it, but UID was denied (exit ${maestroIdProbe?.exitCode}: ${maestroIdProbe?.stderr?.trim().orEmpty().ifBlank { "check Superuser policy" }})."
                maestroPath != null && !daemonOnline -> "maestro-su binary found at $maestroPath (${maestroVer.ifBlank { "unknown version" }}), but maestrod daemon is offline. ${if (magiskPresent) "Grant root in Magisk → Superuser first, then tap Bootstrap & Take Over SU." else "Start maestrod via boot/recovery."}"
                cwmPkgInstalled && !legacySuEnabled -> "ClockworkMod Superuser ($CWM_SUPERUSER_PKG) detected. Enable Legacy SU in Settings or Root Manager to make it compatible with Rooting Maestro."
                cwmPkgInstalled && legacySuEnabled && foundPath != null -> "Legacy SU mode active: ClockworkMod Superuser ($foundPath) detected, but root prompt was denied ($probeDetail)."
                foundPath != null && magiskPresent -> "Magisk su detected at $foundPath, but root access was denied ($probeDetail). Open Magisk → Superuser and allow Rooting Maestro."
                foundPath != null -> "External su detected at $foundPath, but root access was denied ($probeDetail)."
                else -> "No maestro-su or external su binary found. Compile & integrate maestro-su into boot/ramdisk for standalone uid=0."
            }
            return@withContext RootAccessState(
                status = status,
                suPathFound = foundPath ?: maestroPath,
                providerName = when {
                    maestroPath != null && daemonOnline -> "maestro-su (online, denied/unrouted)"
                    maestroPath != null -> "maestro-su (offline)"
                    cwmPkgInstalled -> if (legacySuEnabled) "ClockworkMod Superuser (denied)" else "ClockworkMod Superuser (Legacy SU off)"
                    foundPath != null -> "su present (denied)"
                    else -> "Unrooted"
                },
                providerVersion = maestroVer.ifBlank { null },
                isStandaloneMaestroSu = false,
                legacySuCompatActive = legacySuEnabled && cwmPkgInstalled,
                maestroDaemonOnline = daemonOnline,
                sbinSuTarget = sbinSuTarget,
                sbinSuIsMaestro = sbinSuIsMaestro,
                defaultSuVersion = sbinSuVer,
                bootTakeoverInstalled = bootHookInstalled,
                takeoverActive = false,
                magiskStillHandlingPrompts = magiskPresent,
                moduleRootDir = MaestroSuEngine.MAESTRO_MODULES_DIR,
                uidLine = if (probeErrors.isNotEmpty()) "$nonRootId\n${probeErrors.first()}".trim() else nonRootId,
                selinuxMode = selinux,
                installerBinary = null,
                checkedPaths = checked,
                diagnosticMessage = msg,
                lastCheckedMs = System.currentTimeMillis()
            )
        }

        // External root granted — probe provider & installer binary
        val verOut = runCatching {
            val v1 = execProcess(listOf(suCmd, "-v"), 6L).stdout.trim()
            if (v1.isNotBlank() || !legacySuEnabled) v1
            else execProcess(listOf(suCmd, "--version"), 6L).stdout.trim()
        }.getOrDefault("")
        val magiskCheck = runCatching {
            execSuCommandCompat(suCmd, "command -v magisk && magisk -v 2>/dev/null", 6L, legacySuEnabled)?.stdout?.trim().orEmpty()
        }.getOrDefault("")
        val ksuCheck = runCatching {
            execSuCommandCompat(suCmd, "command -v ksud || ([ -x /data/adb/ksud ] && echo /data/adb/ksud)", 6L, legacySuEnabled)?.stdout?.trim().orEmpty()
        }.getOrDefault("")
        val apatchCheck = runCatching {
            execSuCommandCompat(suCmd, "command -v apd || ([ -x /data/adb/apd ] && echo /data/adb/apd)", 6L, legacySuEnabled)?.stdout?.trim().orEmpty()
        }.getOrDefault("")
        val rootSelinux = runCatching {
            execSuCommandCompat(suCmd, "getenforce 2>/dev/null", 5L, legacySuEnabled)?.stdout?.trim().orEmpty()
        }.getOrDefault("").ifBlank { selinux }

        val isCwmBinary = cwmPkgInstalled ||
            verOut.contains("koushikdutta", ignoreCase = true) ||
            verOut.contains("cm-su", ignoreCase = true) ||
            verOut.contains("clockworkmod", ignoreCase = true) ||
            verOut.contains("superuser", ignoreCase = true)

        val (providerName, providerVer, installerBin) = when {
            magiskCheck.isNotBlank() || verOut.contains("MAGISK", ignoreCase = true) -> {
                val lines = magiskCheck.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
                Triple("Magisk", lines.getOrNull(1) ?: verOut.ifBlank { "Detected" }, lines.firstOrNull { it.contains("magisk") } ?: "magisk")
            }
            ksuCheck.isNotBlank() || verOut.contains("KernelSU", ignoreCase = true) -> {
                Triple("KernelSU", verOut.ifBlank { "Detected" }, ksuCheck.lineSequence().firstOrNull()?.trim() ?: "/data/adb/ksud")
            }
            apatchCheck.isNotBlank() || verOut.contains("APatch", ignoreCase = true) -> {
                Triple("APatch", verOut.ifBlank { "Detected" }, apatchCheck.lineSequence().firstOrNull()?.trim() ?: "/data/adb/apd")
            }
            isCwmBinary -> {
                Triple(
                    if (legacySuEnabled) "ClockworkMod Superuser (Legacy)" else "ClockworkMod Superuser",
                    verOut.ifBlank { "Legacy su" },
                    null
                )
            }
            else -> Triple("Superuser (su)", verOut.ifBlank { null }, null)
        }

        val stillOnMagisk = providerName == "Magisk" || magiskBinaryPresent || sbinSuVer.contains("MAGISK", ignoreCase = true)
        val cwmCompatActive = legacySuEnabled && isCwmBinary
        val diagMessage = when {
            stillOnMagisk && maestroPath != null -> "WARNING: Still on Magisk's Superuser. maestro-su is installed, but /sbin/su still routes to Magisk (or maestrod is offline). Tap Bootstrap & Take Over SU."
            stillOnMagisk -> "WARNING: Still on Magisk's Superuser. Tap Bootstrap & Take Over SU so Rooting Maestro handles prompts instead of Magisk."
            cwmCompatActive -> "Legacy SU compatibility active for ClockworkMod Superuser ($suCmd). Shell commands, power controls, and root checks use legacy su fallback."
            isCwmBinary && !legacySuEnabled -> "ClockworkMod Superuser detected at $suCmd. Enable Legacy SU in Safety & Settings or Root Manager for full compatibility."
            else -> "External root ($providerName) active. Tap Bootstrap & Take Over SU to hand prompt control to maestro-su."
        }

        RootAccessState(
            status = RootStatusLevel.GRANTED,
            suPathFound = foundPath ?: suCmd,
            providerName = providerName,
            providerVersion = providerVer,
            isStandaloneMaestroSu = false,
            legacySuCompatActive = cwmCompatActive,
            maestroDaemonOnline = daemonOnline,
            sbinSuTarget = sbinSuTarget,
            sbinSuIsMaestro = sbinSuIsMaestro,
            defaultSuVersion = sbinSuVer.ifBlank { verOut },
            bootTakeoverInstalled = bootHookInstalled,
            takeoverActive = false,
            magiskStillHandlingPrompts = stillOnMagisk,
            moduleRootDir = "/data/adb/modules",
            uidLine = uidLine,
            selinuxMode = rootSelinux,
            installerBinary = installerBin,
            checkedPaths = checked,
            diagnosticMessage = diagMessage,
            lastCheckedMs = System.currentTimeMillis()
        )
    }

    private fun parseKeyValueLines(raw: String): Map<String, String> {
        val map = mutableMapOf<String, String>()
        raw.lineSequence().forEach { line ->
            val idx = line.indexOf('=')
            if (idx > 0) {
                map[line.substring(0, idx).trim()] = line.substring(idx + 1).trim()
            }
        }
        return map
    }

    /**
     * Reads real installed modules from either `/data/adb/maestro/modules` (standalone maestro-su)
     * or `/data/adb/modules` (external root provider).
     */
    suspend fun loadInstalledModules(
        suPath: String?,
        moduleRootDir: String = DEFAULT_MODULE_DIR
    ): Result<List<InstalledModule>> = withContext(Dispatchers.IO) {
        val su = suPath ?: "su"
        val safeDir = resolveSafeModuleRootDir(moduleRootDir)
        val script = """
            if [ ! -d "$safeDir" ]; then exit 0; fi
            for d in "$safeDir"/*; do
              [ -d "${'$'}d" ] || continue
              id="${'$'}(basename "${'$'}d" 2>/dev/null)" || continue
              [ -n "${'$'}id" ] || continue
              echo "===MOD_BEGIN:${'$'}id==="
              [ -f "${'$'}d/disable" ] && echo "__disabled=1"
              [ -f "${'$'}d/remove" ] && echo "__remove=1"
              [ -f "${'$'}d/update" ] && echo "__update=1"
              [ -f "${'$'}d/module.prop" ] && cat "${'$'}d/module.prop" 2>/dev/null
              echo "===MOD_END==="
            done
            exit 0
        """.trimIndent()
        val res = runCatching { execProcess(listOf(su, "-c", script), timeoutSec = COMMAND_TIMEOUT_SEC) }
            .getOrElse { return@withContext Result.failure(it) }

        if (res.exitCode != 0 && res.stdout.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException(res.stderr.ifBlank { "Unable to list $safeDir (exit ${res.exitCode})" })
            )
        }
        Result.success(parseModulesDump(res.stdout))
    }

    private fun parseModulesDump(output: String): List<InstalledModule> {
        val modules = mutableListOf<InstalledModule>()
        var currentId: String? = null
        val fields = mutableMapOf<String, String>()

        output.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            when {
                line.startsWith("===MOD_BEGIN:") && line.endsWith("===") -> {
                    currentId = line.removePrefix("===MOD_BEGIN:").removeSuffix("===").trim()
                    fields.clear()
                }
                line == "===MOD_END===" -> {
                    val id = currentId
                    if (!id.isNullOrBlank()) {
                        modules.add(
                            InstalledModule(
                                id = fields["id"]?.ifBlank { id } ?: id,
                                name = fields["name"]?.ifBlank { id } ?: id,
                                version = fields["version"] ?: "?",
                                versionCode = fields["versionCode"] ?: "?",
                                author = fields["author"] ?: "Unknown",
                                description = fields["description"] ?: "No description in module.prop",
                                isDisabled = fields["__disabled"] == "1",
                                isMarkedForRemoval = fields["__remove"] == "1",
                                hasUpdate = fields["__update"] == "1"
                            )
                        )
                    }
                    currentId = null
                    fields.clear()
                }
                currentId != null && line.contains('=') && !line.startsWith("#") -> {
                    val idx = line.indexOf('=')
                    val k = line.substring(0, idx).trim()
                    val v = line.substring(idx + 1).trim()
                    fields[k] = v
                }
            }
        }
        return modules.sortedBy { it.name.lowercase() }
    }

    suspend fun toggleModuleDisabled(
        suPath: String?,
        moduleId: String,
        disable: Boolean,
        moduleRootDir: String = DEFAULT_MODULE_DIR
    ): Result<String> =
        withContext(Dispatchers.IO) {
            val safeDir = resolveSafeModuleRootDir(moduleRootDir)
            val safeId = sanitizeModuleId(moduleId)
                ?: return@withContext Result.failure(IllegalArgumentException("Invalid module id"))
            val cmd = if (disable) {
                "touch '$safeDir/$safeId/disable'"
            } else {
                "rm -f '$safeDir/$safeId/disable'"
            }
            val res = execProcess(listOf(suPath ?: "su", "-c", cmd), COMMAND_TIMEOUT_SEC)
            if (res.exitCode == 0) {
                Result.success(if (disable) "Disabled '$safeId'. Reboot to apply." else "Enabled '$safeId'. Reboot to apply.")
            } else {
                Result.failure(IllegalStateException(res.stderr.ifBlank { "Exit ${res.exitCode}" }))
            }
        }

    suspend fun toggleModuleRemoval(
        suPath: String?,
        moduleId: String,
        markRemove: Boolean,
        moduleRootDir: String = DEFAULT_MODULE_DIR
    ): Result<String> =
        withContext(Dispatchers.IO) {
            val safeDir = resolveSafeModuleRootDir(moduleRootDir)
            val safeId = sanitizeModuleId(moduleId)
                ?: return@withContext Result.failure(IllegalArgumentException("Invalid module id"))
            val cmd = if (markRemove) {
                "touch '$safeDir/$safeId/remove'"
            } else {
                "rm -f '$safeDir/$safeId/remove'"
            }
            val res = execProcess(listOf(suPath ?: "su", "-c", cmd), COMMAND_TIMEOUT_SEC)
            if (res.exitCode == 0) {
                Result.success(
                    if (markRemove) "Queued '$safeId' for removal on next reboot."
                    else "Cancelled removal for '$safeId'."
                )
            } else {
                Result.failure(IllegalStateException(res.stderr.ifBlank { "Exit ${res.exitCode}" }))
            }
        }

    /**
     * Immediately removes a broken module directory from an allowlisted module root
     * (`/data/adb/modules` or `/data/adb/maestro/modules`) using strict ID sanitization.
     */
    suspend fun deleteModuleImmediately(
        suPath: String?,
        moduleId: String,
        moduleRootDir: String = DEFAULT_MODULE_DIR
    ): Result<String> = withContext(Dispatchers.IO) {
        val safeDir = resolveSafeModuleRootDir(moduleRootDir)
        val safeId = sanitizeModuleId(moduleId)
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid module id"))
        val cmd = "if [ -d '$safeDir/$safeId' ]; then rm -rf '$safeDir/$safeId'; else echo 'Module folder not found'; exit 1; fi"
        val res = execProcess(listOf(suPath ?: "su", "-c", cmd), COMMAND_TIMEOUT_SEC)
        if (res.exitCode == 0) {
            Result.success("Deleted '$safeId' immediately from $safeDir. Reboot recommended.")
        } else {
            Result.failure(IllegalStateException(res.stderr.ifBlank { res.stdout.ifBlank { "Exit ${res.exitCode}" } }))
        }
    }

    /**
     * One-tap module rescue operations across an allowlisted module directory.
     */
    suspend fun bulkUpdateModules(
        suPath: String?,
        moduleRootDir: String = DEFAULT_MODULE_DIR,
        action: ModuleBulkAction
    ): Result<String> = withContext(Dispatchers.IO) {
        val safeDir = resolveSafeModuleRootDir(moduleRootDir)
        val body = when (action) {
            ModuleBulkAction.DISABLE_ALL -> """
                count=0
                for d in "$safeDir"/*; do
                  [ -d "${'$'}d" ] || continue
                  touch "${'$'}d/disable" && count=${'$'}((count + 1))
                done
                echo "Disabled ${'$'}count module(s) in $safeDir."
            """.trimIndent()
            ModuleBulkAction.ENABLE_ALL -> """
                count=0
                for d in "$safeDir"/*; do
                  [ -d "${'$'}d" ] || continue
                  if [ -f "${'$'}d/disable" ]; then rm -f "${'$'}d/disable" && count=${'$'}((count + 1)); fi
                done
                echo "Re-enabled ${'$'}count module(s) in $safeDir."
            """.trimIndent()
            ModuleBulkAction.CLEAR_REMOVALS -> """
                count=0
                for d in "$safeDir"/*; do
                  [ -d "${'$'}d" ] || continue
                  if [ -f "${'$'}d/remove" ]; then rm -f "${'$'}d/remove" && count=${'$'}((count + 1)); fi
                done
                echo "Cancelled removal for ${'$'}count module(s) in $safeDir."
            """.trimIndent()
        }
        val script = "if [ ! -d \"$safeDir\" ]; then echo \"Directory $safeDir not found.\"; exit 0; fi\n$body"
        val res = runCatching { execProcess(listOf(suPath ?: "su", "-c", script), COMMAND_TIMEOUT_SEC) }
            .getOrElse { return@withContext Result.failure(it) }
        val msg = res.stdout.trim().ifBlank {
            res.stderr.trim().ifBlank { "Exit ${res.exitCode}" }
        }
        if (res.exitCode == 0) {
            Result.success("$msg Reboot to apply.")
        } else {
            Result.failure(IllegalStateException(msg))
        }
    }

    suspend fun executeCommand(
        command: String,
        asRoot: Boolean,
        suPath: String?,
        legacySuEnabled: Boolean = false
    ): ShellHistoryEntry = withContext(Dispatchers.IO) {
        val clean = command.trim()
        val res = if (asRoot) {
            execSuCommandCompat(suPath ?: "su", clean, COMMAND_TIMEOUT_SEC, legacySuEnabled)
                ?: RawExecResult(
                    exitCode = -1,
                    stdout = "",
                    stderr = "Process launch failed",
                    durationMs = 0L
                )
        } else {
            runCatching { execProcess(listOf("sh", "-c", clean), timeoutSec = COMMAND_TIMEOUT_SEC) }
                .getOrElse { err ->
                    RawExecResult(
                        exitCode = -1,
                        stdout = "",
                        stderr = err.message ?: "Process launch failed",
                        durationMs = 0L
                    )
                }
        }
        ShellHistoryEntry(
            id = System.nanoTime(),
            command = clean,
            asRoot = asRoot,
            exitCode = res.exitCode,
            stdout = res.stdout.trimEnd(),
            stderr = res.stderr.trimEnd(),
            durationMs = res.durationMs
        )
    }

    suspend fun executePowerAction(action: PowerAction, suPath: String?): Result<String> =
        withContext(Dispatchers.IO) {
            val res = execProcess(listOf(suPath ?: "su", "-c", action.command), 10L)
            if (res.exitCode == 0) {
                Result.success("${action.label} command sent.")
            } else {
                Result.failure(IllegalStateException(res.stderr.ifBlank { "Failed (exit ${res.exitCode})" }))
            }
        }

    /**
     * Attempts a real, provider-aware unroot cleanup when uid=0 is granted.
     * Avoids blindly wiping /data/adb/magisk without stock boot restoration so devices
     * are not left in a broken ramdisk state; runs real module removal / uninstall
     * commands where supported and reports exact output and remaining manual steps.
     */
    suspend fun unrootDevice(rootState: RootAccessState): Result<String> = withContext(Dispatchers.IO) {
        if (rootState.status != RootStatusLevel.GRANTED) {
            return@withContext Result.failure(
                IllegalStateException("Device is not rooted (uid=0 required).")
            )
        }
        val su = rootState.suPathFound ?: "su"
        val script = when (rootState.providerName) {
            "maestro-su" -> """
                echo "=== Standalone maestro-su Unroot Helper ==="
                if [ -d ${MaestroSuEngine.MAESTRO_HOME} ]; then
                  echo "Listing ${MaestroSuEngine.MAESTRO_HOME}:"
                  ls -la ${MaestroSuEngine.MAESTRO_HOME} 2>&1 || true
                  rm -rf ${MaestroSuEngine.MAESTRO_MODULES_DIR}/* 2>/dev/null || true
                  echo "Cleared standalone modules. To finish removing maestrod, restore stock boot.img/init_boot.img via Fastboot and delete ${MaestroSuEngine.MAESTRO_HOME}."
                else
                  echo "${MaestroSuEngine.MAESTRO_HOME} not present."
                fi
            """.trimIndent()
            "Magisk" -> """
                echo "=== Magisk Unroot Helper ==="
                if command -v magisk >/dev/null 2>&1; then
                  magisk --remove-modules 2>&1 || true
                  echo "Modules queued/removed."
                fi
                if [ -d /data/magisk_backup_* ] 2>/dev/null || ls /data/magisk_backup_* >/dev/null 2>&1; then
                  echo "Stock boot backup(s) detected:"
                  ls -d /data/magisk_backup_* 2>/dev/null
                else
                  echo "No /data/magisk_backup_* directory found."
                fi
                echo "To finish removing the Magisk ramdisk patch safely, use Magisk app -> Uninstall Magisk -> Complete Uninstall, or flash stock boot.img/init_boot.img via Fastboot."
            """.trimIndent()
            "KernelSU" -> """
                echo "=== KernelSU Unroot Helper ==="
                if [ -x /data/adb/ksud ]; then
                  /data/adb/ksud module list 2>&1 || true
                  /data/adb/ksud uninstall 2>&1 || echo "ksud uninstall requires KernelSU manager or flashing stock boot.img/init_boot.img."
                elif command -v ksud >/dev/null 2>&1; then
                  ksud uninstall 2>&1 || echo "ksud uninstall requires KernelSU manager or flashing stock boot.img/init_boot.img."
                else
                  echo "ksud binary not found. Flash stock boot.img/init_boot.img via Fastboot to fully remove KernelSU."
                fi
            """.trimIndent()
            "APatch" -> """
                echo "=== APatch Unroot Helper ==="
                if [ -x /data/adb/apd ]; then
                  /data/adb/apd uninstall 2>&1 || echo "Flash stock boot.img via Fastboot or use APatch manager -> Uninstall to restore stock kernel."
                elif command -v apd >/dev/null 2>&1; then
                  apd uninstall 2>&1 || echo "Flash stock boot.img via Fastboot or use APatch manager -> Uninstall to restore stock kernel."
                else
                  echo "apd binary not found. Flash stock boot.img via Fastboot to fully remove APatch."
                fi
            """.trimIndent()
            "ClockworkMod Superuser (Legacy)", "ClockworkMod Superuser" -> """
                echo "=== ClockworkMod Superuser (Legacy SU) Unroot Check ==="
                echo "Detected su binary: $su"
                ls -la "$su" 2>&1 || true
                [ -f /system/app/Superuser.apk ] && echo "Found /system/app/Superuser.apk"
                [ -d /data/data/$CWM_SUPERUSER_PKG ] && echo "Found /data/data/$CWM_SUPERUSER_PKG"
                echo "Legacy system-partition su requires flashing a matched stock system/boot image or using Superuser app cleanup. Refusing destructive rm without backup."
            """.trimIndent()
            else -> """
                echo "=== Generic su Unroot Check ==="
                echo "Detected su: $su"
                echo "Removing legacy writable su requires a matched stock system/boot image. Refusing destructive rm without backup."
                ls -la "$su" 2>&1 || true
            """.trimIndent()
        }

        val res = runCatching { execProcess(listOf(su, "-c", script), timeoutSec = 30L) }
            .getOrElse { return@withContext Result.failure(it) }

        val output = buildString {
            if (res.stdout.isNotBlank()) appendLine(res.stdout.trim())
            if (res.stderr.isNotBlank()) appendLine(res.stderr.trim())
        }.trim().ifBlank { "Exit code ${res.exitCode}" }

        if (res.exitCode == 0) {
            Result.success(output)
        } else {
            Result.failure(IllegalStateException(output))
        }
    }

    /**
     * Zero-permission SAF inspection of a downloaded Magisk/KernelSU/APatch module ZIP.
     * Computes real SHA-256 and parses real module.prop metadata if present.
     */
    suspend fun inspectModuleZip(uri: Uri): Result<ModuleZipInspection> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            var displayName = "module.zip"
            var sizeHint = 0L
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) c.getString(nameIdx)?.let { displayName = it }
                    if (sizeIdx >= 0 && !c.isNull(sizeIdx)) sizeHint = c.getLong(sizeIdx)
                }
            }

            // Stream SHA-256
            val digest = MessageDigest.getInstance("SHA-256")
            var totalBytes = 0L
            resolver.openInputStream(uri)?.use { stream ->
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val read = stream.read(buf)
                    if (read <= 0) break
                    digest.update(buf, 0, read)
                    totalBytes += read
                }
            } ?: error("Cannot open selected ZIP stream.")

            val sha256Hex = digest.digest().joinToString("") { "%02x".format(it) }

            // Inspect ZIP entries & module.prop + run offline ModulePropLinter
            var entryCount = 0
            var hasModuleProp = false
            var hasCustomize = false
            var hasPostFsData = false
            var hasService = false
            var hasUninstall = false
            var hasSystemOverlay = false
            var hasZygisk = false
            var rawPropText = ""
            val props = Properties()
            resolver.openInputStream(uri)?.use { stream ->
                ZipInputStream(stream).use { zis ->
                    while (entryCount < 2000) {
                        val entry = zis.nextEntry ?: break
                        entryCount++
                        val normalized = entry.name.replace('\\', '/').trimStart('/')
                        when {
                            normalized == "module.prop" && !entry.isDirectory -> {
                                hasModuleProp = true
                                val buf = ByteArray(4096)
                                val baos = java.io.ByteArrayOutputStream()
                                var readTotal = 0
                                val maxPropBytes = 256 * 1024
                                while (readTotal < maxPropBytes) {
                                    val n = zis.read(buf, 0, minOf(buf.size, maxPropBytes - readTotal))
                                    if (n <= 0) break
                                    baos.write(buf, 0, n)
                                    readTotal += n
                                }
                                val content = String(baos.toByteArray(), Charsets.UTF_8)
                                rawPropText = content
                                runCatching { props.load(content.reader()) }
                            }
                            normalized == "customize.sh" -> hasCustomize = true
                            normalized == "post-fs-data.sh" -> hasPostFsData = true
                            normalized == "service.sh" -> hasService = true
                            normalized == "uninstall.sh" -> hasUninstall = true
                            normalized.startsWith("system/") -> hasSystemOverlay = true
                            normalized.startsWith("zygisk/") -> hasZygisk = true
                        }
                        zis.closeEntry()
                    }
                }
            }

            val lintResult = if (hasModuleProp && rawPropText.isNotBlank()) {
                ModulePropLinter.lint(rawPropText)
            } else null
            val lintSummary = lintResult?.let { lr ->
                when {
                    lr.errorCount > 0 -> "${lr.errorCount} error(s), ${lr.warnCount} warn(s)"
                    lr.warnCount > 0 -> "Valid (${lr.warnCount} warning(s))"
                    else -> "Manifest clean"
                }
            }

            ModuleZipInspection(
                fileName = displayName,
                fileSizeBytes = if (totalBytes > 0L) totalBytes else sizeHint,
                sha256Hex = sha256Hex,
                moduleId = props.getProperty("id")?.trim()?.takeIf { it.isNotEmpty() },
                moduleName = props.getProperty("name")?.trim()?.takeIf { it.isNotEmpty() },
                moduleVersion = props.getProperty("version")?.trim()?.takeIf { it.isNotEmpty() },
                moduleAuthor = props.getProperty("author")?.trim()?.takeIf { it.isNotEmpty() },
                moduleDescription = props.getProperty("description")?.trim()?.takeIf { it.isNotEmpty() },
                hasModuleProp = hasModuleProp,
                hasCustomizeScript = hasCustomize,
                entryCount = entryCount,
                uriString = uri.toString(),
                hasPostFsData = hasPostFsData,
                hasServiceScript = hasService,
                hasUninstallScript = hasUninstall,
                hasSystemOverlay = hasSystemOverlay,
                hasZygisk = hasZygisk,
                propLintErrors = lintResult?.errorCount ?: 0,
                propLintWarnings = lintResult?.warnCount ?: 0,
                propLintSummary = lintSummary
            )
        }
    }

    /**
     * Copies the picked .zip into cacheDir and invokes the device's real root module installer
     * (magisk --install-module, ksud module install, or apd module install).
     */
    suspend fun installModuleZip(
        info: ModuleZipInspection,
        rootState: RootAccessState
    ): Pair<Int, String> = withContext(Dispatchers.IO) {
        if (rootState.status != RootStatusLevel.GRANTED) {
            return@withContext -1 to "Root access (uid=0) is required to install modules."
        }
        val bin = rootState.installerBinary
            ?: return@withContext -1 to "No compatible module installer binary (magisk / ksud / apd) found on device."

        val tempZip = File(context.cacheDir, "install_module_${System.currentTimeMillis()}.zip")
        return@withContext try {
            val uri = Uri.parse(info.uriString)
            context.contentResolver.openInputStream(uri)?.use { input ->
                tempZip.outputStream().use { output -> input.copyTo(output) }
            } ?: return@withContext -1 to "Could not read selected ZIP file."

            val escapedPath = tempZip.absolutePath.replace("'", "'\\''")
            val installCmd = when {
                bin.contains("maestro-mod") -> "sh '$bin' '$escapedPath'"
                bin.contains("ksud") -> "'$bin' module install '$escapedPath'"
                bin.contains("apd") -> "'$bin' module install '$escapedPath'"
                else -> "'$bin' --install-module '$escapedPath'"
            }
            val res = execProcess(listOf(rootState.suPathFound ?: "su", "-c", installCmd), timeoutSec = INSTALL_TIMEOUT_SEC)
            val combined = buildString {
                if (res.stdout.isNotBlank()) appendLine(res.stdout.trim())
                if (res.stderr.isNotBlank()) appendLine(res.stderr.trim())
            }.trim().ifBlank { "Exit code ${res.exitCode}" }
            res.exitCode to combined
        } catch (e: Exception) {
            -1 to (e.message ?: "Module installation failed.")
        } finally {
            runCatching { tempZip.delete() }
        }
    }

    private fun isCwmSuperuserInstalled(): Boolean {
        val hasPkg = runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(CWM_SUPERUSER_PKG, 0)
            true
        }.getOrDefault(false)
        if (hasPkg) return true
        return runCatching {
            File("/system/app/Superuser.apk").exists() || File("/system/priv-app/Superuser.apk").exists()
        }.getOrDefault(false)
    }

    /**
     * Runs a root command via `su -c <cmd>`. When Legacy SU compatibility is enabled
     * for older ClockworkMod Superuser builds, falls back to `su 0 sh -c <cmd>` if `-c`
     * rejects or prints a usage error.
     */
    private fun execSuCommandCompat(
        suCmd: String,
        command: String,
        timeoutSec: Long,
        legacySuEnabled: Boolean
    ): RawExecResult? {
        val primary = runCatching {
            execProcess(listOf(suCmd, "-c", command), timeoutSec = timeoutSec)
        }.getOrNull()
        if (!legacySuEnabled || primary == null || primary.exitCode == 0) return primary

        val looksLikeFlagError = primary.stderr.contains("usage", ignoreCase = true) ||
            primary.stderr.contains("unknown option", ignoreCase = true) ||
            primary.stderr.contains("invalid option", ignoreCase = true)
        if (!looksLikeFlagError && primary.stdout.isNotBlank()) return primary

        return runCatching {
            execProcess(listOf(suCmd, "0", "sh", "-c", command), timeoutSec = timeoutSec)
        }.getOrNull()?.takeIf { it.exitCode == 0 } ?: primary
    }

    private fun sanitizeModuleId(raw: String): String? =
        raw.trim().takeIf { it.isNotEmpty() && it.matches(Regex("[A-Za-z0-9._-]+")) }

    private fun execProcess(cmd: List<String>, timeoutSec: Long): RawExecResult {
        val start = System.currentTimeMillis()
        val pb = ProcessBuilder(cmd)
        val process = pb.start()
        val stdoutBuf = StringBuilder()
        val stderrBuf = StringBuilder()

        val outThread = Thread {
            runCatching {
                BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                    val buf = CharArray(2048)
                    while (true) {
                        val n = reader.read(buf)
                        if (n <= 0) break
                        val remaining = MAX_OUTPUT_CHARS - stdoutBuf.length
                        if (remaining > 0) {
                            stdoutBuf.append(buf, 0, minOf(n, remaining))
                        }
                    }
                }
            }
        }
        val errThread = Thread {
            runCatching {
                BufferedReader(InputStreamReader(process.errorStream)).use { reader ->
                    val buf = CharArray(2048)
                    while (true) {
                        val n = reader.read(buf)
                        if (n <= 0) break
                        val remaining = MAX_OUTPUT_CHARS - stderrBuf.length
                        if (remaining > 0) {
                            stderrBuf.append(buf, 0, minOf(n, remaining))
                        }
                    }
                }
            }
        }
        outThread.start()
        errThread.start()

        val finished = process.waitForCompat(timeoutSec)
        if (!finished) {
            process.destroyCompat()
            outThread.join(300)
            errThread.join(300)
            return RawExecResult(
                exitCode = 124,
                stdout = stdoutBuf.toString(),
                stderr = stderrBuf.toString().ifBlank { "Command timed out after ${timeoutSec}s." },
                durationMs = System.currentTimeMillis() - start
            )
        }
        outThread.join(500)
        errThread.join(500)
        return RawExecResult(
            exitCode = process.exitValue(),
            stdout = stdoutBuf.toString(),
            stderr = stderrBuf.toString(),
            durationMs = System.currentTimeMillis() - start
        )
    }
}

/**
 * API 24+ (Android 7.0 / 7.1.2) compatible Process.waitFor(timeout, TimeUnit).
 * Process.waitFor(long, TimeUnit) was added in API 26 (Android 8.0) and throws
 * NoSuchMethodError on Android 7.x devices.
 */
fun Process.waitForCompat(timeoutSec: Long): Boolean {
    if (AndroidApiCompatEngine.useProcessWaitForTimeout() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        return waitFor(timeoutSec, TimeUnit.SECONDS)
    }
    val deadlineMs = System.currentTimeMillis() + (timeoutSec * 1000L)
    while (true) {
        try {
            exitValue()
            return true
        } catch (_: IllegalThreadStateException) {
            if (System.currentTimeMillis() >= deadlineMs) {
                return false
            }
            try {
                Thread.sleep(25L)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                return false
            }
        }
    }
}

/**
 * API 24+ compatible Process.destroyForcibly() (added in API 26).
 */
fun Process.destroyCompat() {
    if (AndroidApiCompatEngine.useProcessDestroyForcibly() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        destroyForcibly()
    } else {
        destroy()
    }
}
