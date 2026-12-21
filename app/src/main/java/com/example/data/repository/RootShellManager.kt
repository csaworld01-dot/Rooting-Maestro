package com.example.data.repository

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.model.InstalledModule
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
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su",
            "/debug_ramdisk/su",
            "/system/su",
            "/data/local/xbin/su",
            "/data/local/bin/su",
            "/data/adb/ksu/bin/su",
            "/data/adb/ap/bin/su"
        )
        private const val COMMAND_TIMEOUT_SEC = 15L
        private const val INSTALL_TIMEOUT_SEC = 120L
        private const val MAX_OUTPUT_CHARS = 32_000
    }

    private data class RawExecResult(
        val exitCode: Int,
        val stdout: String,
        val stderr: String,
        val durationMs: Long
    )

    /**
     * Checks filesystem candidates and attempts a real `su -c id` call.
     * On unrooted devices this honestly reports NOT_ROOTED or DENIED_OR_UNAVAILABLE.
     */
    suspend fun checkRootAccess(): RootAccessState = withContext(Dispatchers.IO) {
        val checked = SU_CANDIDATE_PATHS.toMutableList()
        var foundPath = SU_CANDIDATE_PATHS.firstOrNull { path ->
            runCatching { File(path).exists() }.getOrDefault(false)
        }

        if (foundPath == null) {
            val whichRes = execProcess(listOf("sh", "-c", "command -v su"), timeoutSec = 4L)
            val candidate = whichRes.stdout.trim().lineSequence().firstOrNull()?.takeIf { it.isNotBlank() }
            if (candidate != null) {
                foundPath = candidate
                if (candidate !in checked) checked.add(candidate)
            }
        }

        val selinuxRaw = execProcess(listOf("sh", "-c", "getenforce 2>/dev/null || cat /sys/fs/selinux/enforce 2>/dev/null"), 4L)
            .stdout.trim()
        val selinux = when (selinuxRaw.lowercase()) {
            "enforcing", "1" -> "Enforcing"
            "permissive", "0" -> "Permissive"
            "" -> "Restricted"
            else -> selinuxRaw
        }

        val suCmd = foundPath ?: "su"
        val idAttempt = runCatching {
            execProcess(listOf(suCmd, "-c", "id"), timeoutSec = COMMAND_TIMEOUT_SEC)
        }.getOrNull()

        val uidLine = idAttempt?.stdout?.trim().orEmpty()
        val isRootGranted = idAttempt != null && idAttempt.exitCode == 0 && uidLine.contains("uid=0")

        if (!isRootGranted) {
            val nonRootId = execProcess(listOf("sh", "-c", "id"), 4L).stdout.trim()
            val status = if (foundPath != null) RootStatusLevel.DENIED_OR_UNAVAILABLE else RootStatusLevel.NOT_ROOTED
            val msg = if (foundPath != null) {
                "su binary detected at $foundPath, but root access was denied, timed out, or not granted by your superuser daemon."
            } else {
                "No su binary found in standard paths or PATH. Flash Magisk, KernelSU, or APatch to grant uid=0 access for live module flashing and root shell actions."
            }
            return@withContext RootAccessState(
                status = status,
                suPathFound = foundPath,
                providerName = if (foundPath != null) "su present (denied)" else "Unrooted",
                providerVersion = null,
                uidLine = nonRootId.ifBlank { idAttempt?.stderr?.trim().orEmpty() },
                selinuxMode = selinux,
                installerBinary = null,
                checkedPaths = checked,
                diagnosticMessage = msg,
                lastCheckedMs = System.currentTimeMillis()
            )
        }

        // Real root granted — probe exact provider & module installer binary
        val verOut = execProcess(listOf(suCmd, "-v"), 6L).stdout.trim()
        val magiskCheck = execProcess(listOf(suCmd, "-c", "command -v magisk && magisk -v 2>/dev/null"), 6L).stdout.trim()
        val ksuCheck = execProcess(listOf(suCmd, "-c", "command -v ksud || [ -x /data/adb/ksud ] && echo /data/adb/ksud"), 6L).stdout.trim()
        val apatchCheck = execProcess(listOf(suCmd, "-c", "command -v apd || [ -x /data/adb/apd ] && echo /data/adb/apd"), 6L).stdout.trim()
        val rootSelinux = execProcess(listOf(suCmd, "-c", "getenforce 2>/dev/null"), 5L).stdout.trim().ifBlank { selinux }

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
            else -> Triple("Superuser (su)", verOut.ifBlank { null }, null)
        }

        RootAccessState(
            status = RootStatusLevel.GRANTED,
            suPathFound = foundPath ?: suCmd,
            providerName = providerName,
            providerVersion = providerVer,
            uidLine = uidLine,
            selinuxMode = rootSelinux,
            installerBinary = installerBin,
            checkedPaths = checked,
            diagnosticMessage = "Live superuser access verified ($providerName). Privileged shell and /data/adb/modules management unlocked.",
            lastCheckedMs = System.currentTimeMillis()
        )
    }

    /**
     * Reads real installed modules from /data/adb/modules via su.
     * Returns an empty list if root is not granted or directory is empty.
     */
    suspend fun loadInstalledModules(suPath: String?): Result<List<InstalledModule>> = withContext(Dispatchers.IO) {
        val su = suPath ?: "su"
        val script = """
            if [ ! -d /data/adb/modules ]; then exit 0; fi
            for d in /data/adb/modules/*; do
              [ -d "${'$'}d" ] || continue
              id="${'$'}(basename "${'$'}d")"
              echo "===MOD_BEGIN:${'$'}id==="
              [ -f "${'$'}d/disable" ] && echo "__disabled=1"
              [ -f "${'$'}d/remove" ] && echo "__remove=1"
              [ -f "${'$'}d/update" ] && echo "__update=1"
              [ -f "${'$'}d/module.prop" ] && cat "${'$'}d/module.prop"
              echo "===MOD_END==="
            done
        """.trimIndent()
        val res = runCatching { execProcess(listOf(su, "-c", script), timeoutSec = COMMAND_TIMEOUT_SEC) }
            .getOrElse { return@withContext Result.failure(it) }

        if (res.exitCode != 0) {
            return@withContext Result.failure(
                IllegalStateException(res.stderr.ifBlank { "Unable to list /data/adb/modules (exit ${res.exitCode})" })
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

    suspend fun toggleModuleDisabled(suPath: String?, moduleId: String, disable: Boolean): Result<String> =
        withContext(Dispatchers.IO) {
            val safeId = sanitizeModuleId(moduleId)
                ?: return@withContext Result.failure(IllegalArgumentException("Invalid module id"))
            val cmd = if (disable) {
                "touch /data/adb/modules/$safeId/disable"
            } else {
                "rm -f /data/adb/modules/$safeId/disable"
            }
            val res = execProcess(listOf(suPath ?: "su", "-c", cmd), COMMAND_TIMEOUT_SEC)
            if (res.exitCode == 0) {
                Result.success(if (disable) "Disabled '$safeId'. Reboot to apply." else "Enabled '$safeId'. Reboot to apply.")
            } else {
                Result.failure(IllegalStateException(res.stderr.ifBlank { "Exit ${res.exitCode}" }))
            }
        }

    suspend fun toggleModuleRemoval(suPath: String?, moduleId: String, markRemove: Boolean): Result<String> =
        withContext(Dispatchers.IO) {
            val safeId = sanitizeModuleId(moduleId)
                ?: return@withContext Result.failure(IllegalArgumentException("Invalid module id"))
            val cmd = if (markRemove) {
                "touch /data/adb/modules/$safeId/remove"
            } else {
                "rm -f /data/adb/modules/$safeId/remove"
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

    suspend fun executeCommand(
        command: String,
        asRoot: Boolean,
        suPath: String?
    ): ShellHistoryEntry = withContext(Dispatchers.IO) {
        val clean = command.trim()
        val cmdList = if (asRoot) {
            listOf(suPath ?: "su", "-c", clean)
        } else {
            listOf("sh", "-c", clean)
        }
        val res = runCatching { execProcess(cmdList, timeoutSec = COMMAND_TIMEOUT_SEC) }
            .getOrElse { err ->
                RawExecResult(
                    exitCode = -1,
                    stdout = "",
                    stderr = err.message ?: "Process launch failed",
                    durationMs = 0L
                )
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

            // Inspect ZIP entries & module.prop
            var entryCount = 0
            var hasModuleProp = false
            var hasCustomize = false
            val props = Properties()
            resolver.openInputStream(uri)?.use { stream ->
                ZipInputStream(stream).use { zis ->
                    while (entryCount < 2000) {
                        val entry = zis.nextEntry ?: break
                        entryCount++
                        val normalized = entry.name.replace('\\', '/').trimStart('/')
                        if (normalized == "module.prop" && !entry.isDirectory) {
                            hasModuleProp = true
                            val content = zis.bufferedReader(Charsets.UTF_8).readText()
                            props.load(content.reader())
                        } else if (normalized == "customize.sh") {
                            hasCustomize = true
                        }
                        zis.closeEntry()
                    }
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
                uriString = uri.toString()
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
                    while (stdoutBuf.length < MAX_OUTPUT_CHARS) {
                        val n = reader.read(buf)
                        if (n <= 0) break
                        stdoutBuf.append(buf, 0, n)
                    }
                }
            }
        }
        val errThread = Thread {
            runCatching {
                BufferedReader(InputStreamReader(process.errorStream)).use { reader ->
                    val buf = CharArray(2048)
                    while (stderrBuf.length < MAX_OUTPUT_CHARS) {
                        val n = reader.read(buf)
                        if (n <= 0) break
                        stderrBuf.append(buf, 0, n)
                    }
                }
            }
        }
        outThread.start()
        errThread.start()

        val finished = process.waitFor(timeoutSec, TimeUnit.SECONDS)
        if (!finished) {
            process.destroyForcibly()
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
