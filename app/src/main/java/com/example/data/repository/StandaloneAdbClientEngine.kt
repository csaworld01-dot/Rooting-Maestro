package com.example.data.repository

import android.content.Context
import android.os.Build
import com.example.data.model.AdbBinaryInfo
import com.example.data.model.AdbBinarySource
import com.example.data.model.AdbConnectStrategy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Result of normalizing user input entered into the dedicated ADB-only Terminal.
 */
sealed class NormalizedAdbCommand {
    data class BuiltIn(val name: String, val args: List<String>) : NormalizedAdbCommand()
    data class AdbExec(val args: List<String>, val displayCommand: String) : NormalizedAdbCommand()
    data class Rejected(val reason: String) : NormalizedAdbCommand()
}

data class AdbEnvironmentPaths(
    val homeDir: File,
    val tmpDir: File,
    val vendorKeysDir: File,
    val nativeLibraryDir: String
)

/**
 * Standalone native `adb` client execution engine (`libadb.so`).
 *
 * Designed for Android 10+ W^X compliance by executing `libadb.so` strictly from
 * `context.applicationInfo.nativeLibraryDir` (extracted via `jniLibs` +
 * `useLegacyPackaging = true`), with isolated `HOME`, `TMPDIR`, and `ADB_VENDOR_KEYS`
 * inside private app storage so RSA keypair generation never fails with EACCES.
 *
 * Supports Android 7.1.2 (API 25) through Android 16+ via [AndroidApiCompatEngine]:
 * - API 30+: Wireless Debugging pairing (`adb pair`) + `adb connect`
 * - API 25–29: Standard TCP/IP `adb connect`
 */
class StandaloneAdbClientEngine(
    private val binaryOverride: AdbBinaryInfo? = null,
    private val envPathsProvider: (() -> AdbEnvironmentPaths)? = null
) {
    private val activeProcessRef = AtomicReference<Process?>(null)

    fun resolveBinary(context: Context? = null): AdbBinaryInfo {
        binaryOverride?.let { return it }
        val nativeDir = context?.applicationInfo?.nativeLibraryDir.orEmpty()
        val abiLabel = runCatching { Build.SUPPORTED_ABIS?.firstOrNull().orEmpty() }.getOrDefault("")

        if (nativeDir.isNotBlank()) {
            val bundled = File(nativeDir, LIB_ADB_NAME)
            if (bundled.exists() && bundled.canExecute()) {
                return AdbBinaryInfo(
                    path = bundled.absolutePath,
                    source = AdbBinarySource.BUNDLED_LIBADB,
                    nativeLibraryDir = nativeDir,
                    abiLabel = abiLabel
                )
            }
        }

        val candidates = listOf(
            "/system/bin/adb" to AdbBinarySource.SYSTEM_ADB,
            "/system/xbin/adb" to AdbBinarySource.SYSTEM_ADB,
            "/data/data/com.termux/files/usr/bin/adb" to AdbBinarySource.TERMUX_ADB
        )
        for ((path, source) in candidates) {
            val f = File(path)
            if (f.exists() && f.canExecute()) {
                return AdbBinaryInfo(
                    path = path,
                    source = source,
                    nativeLibraryDir = nativeDir,
                    abiLabel = abiLabel
                )
            }
        }

        val pathProbe = runCatching {
            val pb = ProcessBuilder("adb", "version")
            val p = pb.start()
            val ok = waitForProcess(p, 3L) && p.exitValue() == 0
            if (!ok) destroyProcess(p)
            ok
        }.getOrDefault(false)
        if (pathProbe) {
            return AdbBinaryInfo(
                path = "adb",
                source = AdbBinarySource.PATH_ADB,
                nativeLibraryDir = nativeDir,
                abiLabel = abiLabel
            )
        }

        return AdbBinaryInfo(
            path = null,
            source = AdbBinarySource.MISSING,
            nativeLibraryDir = nativeDir,
            abiLabel = abiLabel
        )
    }

    fun prepareEnvironment(context: Context): AdbEnvironmentPaths {
        envPathsProvider?.let { return it() }
        val homeDir = File(context.filesDir, "adb_home")
        val androidDir = File(homeDir, ".android")
        val tmpDir = File(context.cacheDir, "adb_tmp")
        listOf(homeDir, androidDir, tmpDir).forEach { dir ->
            if (!dir.exists()) dir.mkdirs()
            runCatching {
                dir.setReadable(false, false)
                dir.setWritable(false, false)
                dir.setExecutable(false, false)
                dir.setReadable(true, true)
                dir.setWritable(true, true)
                dir.setExecutable(true, true)
            }
        }
        return AdbEnvironmentPaths(
            homeDir = homeDir,
            tmpDir = tmpDir,
            vendorKeysDir = androidDir,
            nativeLibraryDir = context.applicationInfo?.nativeLibraryDir.orEmpty()
        )
    }

    fun hasAdbKeyPair(paths: AdbEnvironmentPaths): Boolean {
        val priv = File(paths.vendorKeysDir, "adbkey")
        val pub = File(paths.vendorKeysDir, "adbkey.pub")
        return priv.exists() && priv.length() > 0L && pub.exists() && pub.length() > 0L
    }

    fun stopActiveCommand() {
        activeProcessRef.getAndSet(null)?.let { proc ->
            destroyProcess(proc)
        }
    }

    /**
     * Executes an `adb` command synchronously with strict argument-list isolation and
     * app-private `HOME`, `TMPDIR`, and `ADB_VENDOR_KEYS`.
     */
    fun runAdbBlocking(
        context: Context?,
        args: List<String>,
        timeoutSec: Long = 20L
    ): AdbCommandOutput {
        val bin = resolveBinary(context)
        val binaryPath = bin.path
            ?: return AdbCommandOutput(
                exitCode = -1,
                stdout = "",
                stderr = buildMissingBinaryMessage(bin)
            )
        val paths = context?.let { prepareEnvironment(it) }
        return executeProcessBlocking(
            command = listOf(binaryPath) + args,
            paths = paths,
            timeoutSec = timeoutSec
        )
    }

    /**
     * Executes an `adb` command while streaming stdout and stderr lines asynchronously
     * without blocking the calling thread or UI.
     */
    suspend fun runAdbStreaming(
        context: Context?,
        args: List<String>,
        timeoutSec: Long = 45L,
        onLine: (text: String, isStderr: Boolean) -> Unit
    ): AdbCommandOutput = withContext(Dispatchers.IO) {
        val bin = resolveBinary(context)
        val binaryPath = bin.path ?: run {
            val msg = buildMissingBinaryMessage(bin)
            onLine(msg, true)
            return@withContext AdbCommandOutput(-1, "", msg)
        }
        val paths = context?.let { prepareEnvironment(it) }
        val fullCmd = listOf(binaryPath) + args
        val stdoutBuf = StringBuilder()
        val stderrBuf = StringBuilder()

        runCatching {
            val pb = ProcessBuilder(fullCmd)
            applyAdbEnv(pb.environment(), paths)
            val proc = pb.start()
            activeProcessRef.set(proc)

            val outThread = Thread({
                runCatching {
                    BufferedReader(InputStreamReader(proc.inputStream, Charsets.UTF_8)).use { reader ->
                        var line: String?
                        while (reader.readLine().also { line = it } != null) {
                            val text = line.orEmpty()
                            synchronized(stdoutBuf) {
                                if (stdoutBuf.length < MAX_CAPTURE_CHARS) {
                                    stdoutBuf.append(text).append('\n')
                                }
                            }
                            onLine(text, false)
                        }
                    }
                }
            }, "maestro-adb-out").apply { isDaemon = true; start() }

            val errThread = Thread({
                runCatching {
                    BufferedReader(InputStreamReader(proc.errorStream, Charsets.UTF_8)).use { reader ->
                        var line: String?
                        while (reader.readLine().also { line = it } != null) {
                            val text = line.orEmpty()
                            synchronized(stderrBuf) {
                                if (stderrBuf.length < MAX_CAPTURE_CHARS) {
                                    stderrBuf.append(text).append('\n')
                                }
                            }
                            onLine(text, true)
                        }
                    }
                }
            }, "maestro-adb-err").apply { isDaemon = true; start() }

            val finished = waitForProcess(proc, timeoutSec)
            if (!finished) {
                destroyProcess(proc)
            }
            activeProcessRef.compareAndSet(proc, null)
            outThread.join(1_500L)
            errThread.join(1_500L)

            val outText = synchronized(stdoutBuf) { stdoutBuf.toString().trimEnd() }
            val errRaw = synchronized(stderrBuf) { stderrBuf.toString().trimEnd() }
            if (!finished) {
                val timeoutMsg = "ADB command timed out after ${timeoutSec}s. Verify adbd is reachable and Wireless Debugging is enabled."
                onLine(timeoutMsg, true)
                AdbCommandOutput(-1, outText, if (errRaw.isBlank()) timeoutMsg else "$errRaw\n$timeoutMsg")
            } else {
                val exit = runCatching { proc.exitValue() }.getOrDefault(-1)
                AdbCommandOutput(exit, outText, errRaw)
            }
        }.getOrElse { err ->
            activeProcessRef.set(null)
            val msg = formatLaunchError(err, binaryPath)
            onLine(msg, true)
            AdbCommandOutput(-1, "", msg)
        }
    }

    /**
     * Convenience wrapper for Game Booster ADB tier (non-root uid=2000 shell commands).
     */
    internal fun runShellSync(
        context: Context?,
        serial: String,
        shellCommand: String,
        timeoutSec: Long = 15L
    ): ShellExecOut {
        if (serial.isBlank()) {
            return ShellExecOut(exitCode = -1, stdout = "", stderr = "No active ADB connection.")
        }
        val args = listOf("-s", serial, "shell", shellCommand)
        val out = runAdbBlocking(context, args, timeoutSec)
        return ShellExecOut(exitCode = out.exitCode, stdout = out.stdout, stderr = out.stderr)
    }

    private fun executeProcessBlocking(
        command: List<String>,
        paths: AdbEnvironmentPaths?,
        timeoutSec: Long
    ): AdbCommandOutput = runCatching {
        val pb = ProcessBuilder(command)
        applyAdbEnv(pb.environment(), paths)
        val proc = pb.start()
        val stdoutBuf = StringBuilder()
        val stderrBuf = StringBuilder()

        val outThread = Thread({
            runCatching {
                proc.inputStream.bufferedReader(Charsets.UTF_8).use { r ->
                    val text = r.readText()
                    synchronized(stdoutBuf) { stdoutBuf.append(text.take(MAX_CAPTURE_CHARS)) }
                }
            }
        }, "maestro-adb-blk-out").apply { isDaemon = true; start() }

        val errThread = Thread({
            runCatching {
                proc.errorStream.bufferedReader(Charsets.UTF_8).use { r ->
                    val text = r.readText()
                    synchronized(stderrBuf) { stderrBuf.append(text.take(MAX_CAPTURE_CHARS)) }
                }
            }
        }, "maestro-adb-blk-err").apply { isDaemon = true; start() }

        val finished = waitForProcess(proc, timeoutSec)
        if (!finished) destroyProcess(proc)
        outThread.join(1_000L)
        errThread.join(1_000L)

        val out = synchronized(stdoutBuf) { stdoutBuf.toString() }
        val err = synchronized(stderrBuf) { stderrBuf.toString() }
        if (!finished) {
            AdbCommandOutput(-1, out, if (err.isBlank()) "Command timed out after ${timeoutSec}s" else err)
        } else {
            AdbCommandOutput(proc.exitValue(), out, err)
        }
    }.getOrElse { err ->
        AdbCommandOutput(-1, "", formatLaunchError(err, command.firstOrNull().orEmpty()))
    }

    companion object {
        const val LIB_ADB_NAME = "libadb.so"
        const val LOOPBACK_HOST = "127.0.0.1"
        private const val MAX_CAPTURE_CHARS = 128_000

        private val BUILTINS = setOf("help", "clear", "cls", "history", "status", "reset")
        private val ALLOWED_ADB_SUBCOMMANDS = setOf(
            "version",
            "devices",
            "pair",
            "connect",
            "disconnect",
            "kill-server",
            "start-server",
            "reconnect",
            "get-state",
            "get-serialno",
            "shell"
        )
        private val ROOT_ONLY_COMMANDS = setOf("su", "sudo", "magisk", "maestro-su", "ksu", "ksud", "apatch", "apd")
        private val HOST_REGEX = Regex("""^[A-Za-z0-9.\-:\[\]]{1,128}$""")
        private val SERIAL_REGEX = Regex("""^[A-Za-z0-9._\-:\[\]]{1,128}$""")
        private val PAIR_CODE_REGEX = Regex("""^\d{6}$""")

        /**
         * Dynamic API matcher:
         * - API 30+ (Android 11+): Wireless Debugging pairing code + connect
         * - API 25–29 (Android 7.1.2–10): standard TCP/IP `adb connect`
         */
        fun recommendedConnectStrategy(
            effectiveApi: Int = AndroidApiCompatEngine.currentEffectiveApi()
        ): AdbConnectStrategy = if (effectiveApi >= 30) {
            AdbConnectStrategy.WIRELESS_PAIR_AND_CONNECT
        } else {
            AdbConnectStrategy.LEGACY_TCPIP_CONNECT
        }

        fun validateHost(host: String): String? {
            val h = host.trim()
            if (h.isEmpty() || h.contains("..") || h.startsWith("-")) return null
            return if (HOST_REGEX.matches(h)) h else null
        }

        fun validatePort(raw: String): Int? {
            val p = raw.trim().toIntOrNull() ?: return null
            return p.takeIf { it in 1..65535 }
        }

        fun validatePairingCode(code: String): String? {
            val c = code.trim()
            return if (PAIR_CODE_REGEX.matches(c)) c else null
        }

        fun validateSerial(serial: String): String? {
            val s = serial.trim()
            if (s.isEmpty() || s.startsWith("-")) return null
            return if (SERIAL_REGEX.matches(s)) s else null
        }

        fun applyAdbEnv(env: MutableMap<String, String>, paths: AdbEnvironmentPaths?) {
            if (paths == null) return
            env["HOME"] = paths.homeDir.absolutePath
            env["TMPDIR"] = paths.tmpDir.absolutePath
            env["ADB_VENDOR_KEYS"] = paths.vendorKeysDir.absolutePath
            if (paths.nativeLibraryDir.isNotBlank()) {
                val existingLd = env["LD_LIBRARY_PATH"].orEmpty()
                env["LD_LIBRARY_PATH"] = if (existingLd.isBlank()) {
                    paths.nativeLibraryDir
                } else {
                    "${paths.nativeLibraryDir}:$existingLd"
                }
            }
        }

        /**
         * Normalizes user input strictly for the ADB-only Terminal:
         * - Handles built-ins locally (`help`, `clear`, `status`, `history`, `reset`).
         * - Rejects root/su commands with an explicit scope message.
         * - Accepts commands with or without a leading `adb` prefix.
         * - Preserves pipes/quotes inside `shell <cmd>` as a single argument passed to `adbd`.
         * - Auto-injects `-s <activeSerial>` for `shell` / `get-state` / `get-serialno` when connected
         *   and the user didn't specify `-s`.
         */
        fun normalizeAdbCommand(
            rawInput: String,
            activeSerial: String = ""
        ): NormalizedAdbCommand {
            val trimmed = rawInput.trim()
            if (trimmed.isEmpty()) return NormalizedAdbCommand.Rejected("Enter an ADB command or type 'help'.")

            val firstWord = trimmed.substringBefore(' ').lowercase()
            if (firstWord in BUILTINS) {
                val rest = if (trimmed.contains(' ')) tokenizeQuoted(trimmed.substringAfter(' ')) else emptyList()
                return NormalizedAdbCommand.BuiltIn(firstWord, rest)
            }
            if (firstWord in ROOT_ONLY_COMMANDS) {
                return NormalizedAdbCommand.Rejected(
                    "Blocked: '$firstWord' is outside ADB-only Terminal scope. Use the Root Terminal for su / maestro-su commands."
                )
            }

            // Strip optional leading "adb"
            val stripped = if (firstWord == "adb") {
                trimmed.substringAfter(' ', missingDelimiterValue = "").trim()
            } else {
                trimmed
            }
            if (stripped.isEmpty()) {
                return NormalizedAdbCommand.AdbExec(listOf("version"), "adb version")
            }

            // Handle optional "-s <serial>" prefix provided by the user
            val hasExplicitSerial = stripped.startsWith("-s ")
            val explicitSerial: String?
            val bodyAfterSerial: String
            if (hasExplicitSerial) {
                val afterFlag = stripped.removePrefix("-s").trim()
                val rawSer = afterFlag.substringBefore(' ')
                val safeSer = validateSerial(rawSer)
                    ?: return NormalizedAdbCommand.Rejected("Invalid ADB serial '$rawSer'.")
                explicitSerial = safeSer
                bodyAfterSerial = afterFlag.substringAfter(' ', missingDelimiterValue = "").trim()
            } else {
                explicitSerial = null
                bodyAfterSerial = stripped
            }

            val subcmd = bodyAfterSerial.substringBefore(' ').lowercase()
            if (subcmd in ROOT_ONLY_COMMANDS) {
                return NormalizedAdbCommand.Rejected(
                    "Blocked: '$subcmd' is outside ADB-only Terminal scope. Use the Root Terminal for su / maestro-su commands."
                )
            }

            // Preserve piped/quoted `shell ...` intact so pipes run on target adbd
            if (subcmd == "shell") {
                val shellCmd = bodyAfterSerial.substringAfter(' ', missingDelimiterValue = "").trim()
                val targetSerial = explicitSerial ?: validateSerial(activeSerial)
                if (shellCmd.isEmpty()) {
                    return NormalizedAdbCommand.Rejected(
                        "Interactive TTY shell is not supported here — provide a command, e.g. 'shell id' or 'shell pm list packages | grep game'."
                    )
                }
                val args = buildList {
                    if (targetSerial != null) {
                        add("-s"); add(targetSerial)
                    }
                    add("shell")
                    add(shellCmd)
                }
                val display = if (targetSerial != null) "adb -s $targetSerial shell $shellCmd" else "adb shell $shellCmd"
                return NormalizedAdbCommand.AdbExec(args, display)
            }

            if (subcmd !in ALLOWED_ADB_SUBCOMMANDS) {
                // Allow bare piped/simple shell commands to route cleanly through `adb shell`
                // while clearly displaying the normalized `adb shell ...` command.
                val targetSerial = explicitSerial ?: validateSerial(activeSerial)
                if (targetSerial == null) {
                    return NormalizedAdbCommand.Rejected(
                        "Unknown ADB subcommand '$subcmd'. Connect first to run shell commands, or type 'help'."
                    )
                }
                val args = listOf("-s", targetSerial, "shell", bodyAfterSerial)
                return NormalizedAdbCommand.AdbExec(args, "adb -s $targetSerial shell $bodyAfterSerial")
            }

            val tokens = tokenizeQuoted(bodyAfterSerial)
            val needsTargetSerial = subcmd == "get-state" || subcmd == "get-serialno"
            val targetSerial = explicitSerial ?: if (needsTargetSerial) validateSerial(activeSerial) else null
            val finalArgs = buildList {
                if (targetSerial != null) {
                    add("-s"); add(targetSerial)
                }
                addAll(tokens)
            }
            return NormalizedAdbCommand.AdbExec(finalArgs, "adb ${finalArgs.joinToString(" ")}")
        }

        fun tokenizeQuoted(input: String): List<String> {
            val result = mutableListOf<String>()
            val current = StringBuilder()
            var inSingle = false
            var inDouble = false
            var escaped = false
            for (ch in input) {
                when {
                    escaped -> {
                        current.append(ch)
                        escaped = false
                    }
                    ch == '\\' && !inSingle -> escaped = true
                    ch == '\'' && !inDouble -> inSingle = !inSingle
                    ch == '"' && !inSingle -> inDouble = !inDouble
                    ch.isWhitespace() && !inSingle && !inDouble -> {
                        if (current.isNotEmpty()) {
                            result += current.toString()
                            current.clear()
                        }
                    }
                    else -> current.append(ch)
                }
            }
            if (current.isNotEmpty()) result += current.toString()
            return result
        }

        fun interpretAdbError(output: AdbCommandOutput): String {
            val combined = (output.stderr + "\n" + output.stdout).lowercase()
            return when {
                "connection refused" in combined ->
                    "Connection refused — verify Wireless Debugging is ON and the port matches the active dialog."
                "failed to authenticate" in combined || "unauthorized" in combined ->
                    "Unauthorized — re-pair with the 6-digit code in Wireless Debugging or accept the RSA prompt."
                "no devices" in combined || "device offline" in combined || "not found" in combined ->
                    "No authorized adbd target connected. Pair & connect to 127.0.0.1 first."
                "failed to pair" in combined || "wrong password" in combined ->
                    "Pairing failed — check that the 6-digit code and pairing port are still active in split-screen."
                "permission denied" in combined ->
                    "Permission denied while executing adb binary. Ensure libadb.so is bundled in jniLibs (nativeLibraryDir)."
                else -> output.stderr.ifBlank { output.stdout }.ifBlank { "ADB exited with code ${output.exitCode}." }
            }
        }

        fun buildMissingBinaryMessage(info: AdbBinaryInfo): String =
            "Standalone adb binary (libadb.so) not found in nativeLibraryDir" +
                (if (info.abiLabel.isNotBlank()) " [${info.abiLabel}]" else "") +
                ". Bundle compiled Android Bionic adb binaries under app/src/main/jniLibs/{arm64-v8a,armeabi-v7a,x86,x86_64}/libadb.so."

        fun buildHelpText(strategy: AdbConnectStrategy): String = buildString {
            appendLine("ADB-Only Terminal (Scoped strictly to libadb.so — no su / maestro-su)")
            appendLine("Active mode: ${strategy.label}")
            appendLine("Built-ins: help | status | history | clear | reset")
            appendLine("ADB commands (leading 'adb' optional):")
            appendLine("  devices [-l]                       List authorized targets")
            appendLine("  pair 127.0.0.1:<pairPort> <code>   Pair Wireless Debugging (API 30+)")
            appendLine("  connect 127.0.0.1:<port>           Connect to local or LAN adbd")
            appendLine("  shell <cmd | pipe>                 Run command on connected adbd (uid=2000)")
            appendLine("  disconnect [serial]                Disconnect target")
            appendLine("  kill-server / start-server         Manage local adb daemon")
            appendLine("  version                            Print adb client version")
        }.trimEnd()

        private fun formatLaunchError(err: Throwable, binaryPath: String): String {
            val msg = err.message ?: err.javaClass.simpleName
            return if (msg.contains("error=13", ignoreCase = true) || msg.contains("Permission denied", ignoreCase = true)) {
                "W^X blocked execution of '$binaryPath'. Place libadb.so in jniLibs so Android runs it from nativeLibraryDir."
            } else {
                "Failed to launch adb ($binaryPath): $msg"
            }
        }

        private fun waitForProcess(proc: Process, timeoutSec: Long): Boolean {
            return if (AndroidApiCompatEngine.useProcessWaitForTimeout() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                proc.waitFor(timeoutSec, TimeUnit.SECONDS)
            } else {
                val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(timeoutSec)
                while (System.nanoTime() < deadline) {
                    try {
                        proc.exitValue()
                        return true
                    } catch (_: IllegalThreadStateException) {
                        try {
                            Thread.sleep(25L)
                        } catch (_: InterruptedException) {
                            Thread.currentThread().interrupt()
                            return false
                        }
                    }
                }
                false
            }
        }

        private fun destroyProcess(proc: Process) {
            runCatching {
                if (AndroidApiCompatEngine.useProcessDestroyForcibly() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    proc.destroyForcibly()
                } else {
                    proc.destroy()
                }
            }
        }
    }
}
