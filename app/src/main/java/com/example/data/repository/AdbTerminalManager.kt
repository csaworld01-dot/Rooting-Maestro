package com.example.data.repository

import android.content.Context
import com.example.data.model.AdbConnectStrategy
import com.example.data.model.AdbConnectionState
import com.example.data.model.AdbTerminalUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

/**
 * Coordinates the dedicated ADB-only Terminal (3rd execution surface alongside the
 * Root/Main Terminal and quick Shell card). Strictly scoped to standalone `libadb.so`
 * operations (`adb` and piped `adb shell`), with zero root/su fallback.
 */
class AdbTerminalManager(
    private val context: Context,
    private val scope: CoroutineScope,
    internal val engine: StandaloneAdbClientEngine = StandaloneAdbClientEngine()
) {
    private val lineSeq = AtomicLong(10L)
    private var activeJob: Job? = null

    private val _state = MutableStateFlow(AdbTerminalUiState())
    val state: StateFlow<AdbTerminalUiState> = _state.asStateFlow()

    init {
        refreshEnvironment(silent = true)
    }

    fun updatePairHost(value: String) {
        _state.update { it.copy(pairHost = value.take(64)) }
    }

    fun updatePairPort(value: String) {
        _state.update { it.copy(pairPort = value.filter { ch -> ch.isDigit() }.take(5)) }
    }

    fun updatePairCode(value: String) {
        _state.update { it.copy(pairCode = value.filter { ch -> ch.isDigit() }.take(6)) }
    }

    fun updateConnectPort(value: String) {
        _state.update { it.copy(connectPort = value.filter { ch -> ch.isDigit() }.take(5)) }
    }

    fun refreshEnvironment(silent: Boolean = false) {
        scope.launch(Dispatchers.IO) {
            val env = engine.prepareEnvironment(context)
            val bin = engine.resolveBinary(context)
            val strategy = StandaloneAdbClientEngine.recommendedConnectStrategy()
            val keysReady = engine.hasAdbKeyPair(env)

            _state.update {
                it.copy(
                    binaryInfo = bin,
                    adbHomeDir = env.homeDir.absolutePath,
                    adbKeysReady = keysReady,
                    connectStrategy = strategy
                )
            }

            if (!silent) {
                if (bin.isAvailable) {
                    appendLine("Probe: ${bin.source.label} (${bin.path}) • Mode: ${strategy.shortLabel}", TerminalLineKind.SYSTEM)
                    val devOut = engine.runAdbBlocking(context, listOf("devices", "-l"), 8L)
                    val serials = AdbConnectionManager.parseAdbDeviceSerials(devOut.stdout)
                    if (serials.isNotEmpty()) {
                        val primary = serials.first()
                        val uidLabel = fetchUidLabel(primary)
                        _state.update {
                            it.copy(
                                connectionState = AdbConnectionState.CONNECTED,
                                activeTarget = primary,
                                activeUidLabel = uidLabel,
                                adbKeysReady = engine.hasAdbKeyPair(env),
                                errorMessage = null
                            )
                        }
                        appendLine("Active target detected: $primary ($uidLabel)", TerminalLineKind.SYSTEM)
                    } else {
                        if (!devOut.stdout.isBlank()) {
                            appendLine(devOut.stdout.trim(), TerminalLineKind.STDOUT)
                        }
                        val hasUnauth = devOut.stdout.contains("unauthorized", ignoreCase = true)
                        _state.update {
                            it.copy(
                                connectionState = if (hasUnauth) AdbConnectionState.UNAUTHORIZED else AdbConnectionState.DISCONNECTED,
                                activeTarget = if (hasUnauth) it.activeTarget else "",
                                activeUidLabel = if (hasUnauth) "unauthorized" else ""
                            )
                        }
                    }
                } else {
                    appendLine(StandaloneAdbClientEngine.buildMissingBinaryMessage(bin), TerminalLineKind.STDERR)
                    _state.update {
                        it.copy(
                            connectionState = AdbConnectionState.DISCONNECTED,
                            errorMessage = "libadb.so missing for ${bin.abiLabel.ifBlank { "this ABI" }}"
                        )
                    }
                }
            }
        }
    }

    /**
     * One-tap loopback pairing & connection flow designed for Android split-screen alongside
     * Developer Options -> Wireless Debugging.
     * - On API 30+: runs `adb pair <host>:<pairPort> <code>`, then `adb connect <host>:<connectPort>`
     *   if connectPort is provided.
     * - On API 25–29: skips pairing code and runs standard TCP/IP `adb connect <host>:<connectPort>`.
     */
    fun pairAndConnect(
        rawHost: String = _state.value.pairHost,
        rawPairPort: String = _state.value.pairPort,
        rawPairCode: String = _state.value.pairCode,
        rawConnectPort: String = _state.value.connectPort
    ) {
        if (_state.value.running) return
        val host = StandaloneAdbClientEngine.validateHost(rawHost.ifBlank { StandaloneAdbClientEngine.LOOPBACK_HOST })
        if (host == null) {
            appendLine("Invalid host address '$rawHost'. Use 127.0.0.1 or a valid IP.", TerminalLineKind.STDERR)
            _state.update { it.copy(connectionState = AdbConnectionState.ERROR, errorMessage = "Invalid host address.") }
            return
        }

        val strategy = StandaloneAdbClientEngine.recommendedConnectStrategy()
        val connectPort = StandaloneAdbClientEngine.validatePort(rawConnectPort)

        activeJob?.cancel()
        activeJob = scope.launch(Dispatchers.IO) {
            val env = engine.prepareEnvironment(context)
            val bin = engine.resolveBinary(context)
            _state.update {
                it.copy(
                    binaryInfo = bin,
                    adbHomeDir = env.homeDir.absolutePath,
                    connectStrategy = strategy,
                    errorMessage = null
                )
            }
            if (!bin.isAvailable) {
                val msg = StandaloneAdbClientEngine.buildMissingBinaryMessage(bin)
                appendLine(msg, TerminalLineKind.STDERR)
                _state.update { it.copy(running = false, connectionState = AdbConnectionState.ERROR, errorMessage = "libadb.so missing") }
                return@launch
            }

            if (strategy == AdbConnectStrategy.WIRELESS_PAIR_AND_CONNECT &&
                (rawPairPort.isNotBlank() || rawPairCode.isNotBlank())
            ) {
                val pairPort = StandaloneAdbClientEngine.validatePort(rawPairPort)
                val pairCode = StandaloneAdbClientEngine.validatePairingCode(rawPairCode)
                if (pairPort == null || pairCode == null) {
                    val msg = "Enter a valid Pairing Port (1–65535) and 6-digit Pairing Code."
                    appendLine(msg, TerminalLineKind.STDERR)
                    _state.update { it.copy(running = false, connectionState = AdbConnectionState.ERROR, errorMessage = msg) }
                    return@launch
                }

                _state.update {
                    it.copy(
                        running = true,
                        connectionState = AdbConnectionState.PAIRING,
                        activeTarget = "$host:$pairPort",
                        errorMessage = null
                    )
                }
                appendLine("$ adb pair $host:$pairPort ******", TerminalLineKind.PROMPT)
                val pairOut = engine.runAdbStreaming(
                    context = context,
                    args = listOf("pair", "$host:$pairPort", pairCode),
                    timeoutSec = 20L,
                    onLine = { line, isErr -> appendLine(line, if (isErr) TerminalLineKind.STDERR else TerminalLineKind.STDOUT) }
                )
                _state.update { it.copy(adbKeysReady = engine.hasAdbKeyPair(env), lastExitCode = pairOut.exitCode) }
                if (!pairOut.ok || pairOut.stdout.contains("failed", ignoreCase = true)) {
                    val err = StandaloneAdbClientEngine.interpretAdbError(pairOut)
                    appendLine(err, TerminalLineKind.EXIT_ERROR)
                    _state.update {
                        it.copy(
                            running = false,
                            connectionState = AdbConnectionState.ERROR,
                            errorMessage = err
                        )
                    }
                    return@launch
                }
                appendLine("Pairing succeeded. Keys persisted in private app storage.", TerminalLineKind.SYSTEM)
                if (connectPort == null) {
                    _state.update {
                        it.copy(
                            running = false,
                            connectionState = AdbConnectionState.DISCONNECTED,
                            activeTarget = "",
                            activeUidLabel = ""
                        )
                    }
                    appendLine("Now enter the main Wireless Debugging Connect Port and tap Connect.", TerminalLineKind.SYSTEM)
                    return@launch
                }
            }

            if (connectPort == null) {
                val msg = if (strategy == AdbConnectStrategy.LEGACY_TCPIP_CONNECT) {
                    "Enter TCP/IP port (e.g. 5555 after 'adb tcpip 5555')."
                } else {
                    "Enter the main Wireless Debugging Connect Port (1–65535)."
                }
                appendLine(msg, TerminalLineKind.STDERR)
                _state.update { it.copy(running = false, connectionState = AdbConnectionState.ERROR, errorMessage = msg) }
                return@launch
            }

            connectInternal(host, connectPort, env)
        }
    }

    private suspend fun connectInternal(host: String, port: Int, env: AdbEnvironmentPaths) {
        val target = "$host:$port"
        _state.update {
            it.copy(
                running = true,
                connectionState = AdbConnectionState.CONNECTING,
                activeTarget = target,
                errorMessage = null
            )
        }
        appendLine("$ adb connect $target", TerminalLineKind.PROMPT)
        val out = engine.runAdbStreaming(
            context = context,
            args = listOf("connect", target),
            timeoutSec = 15L,
            onLine = { line, isErr -> appendLine(line, if (isErr) TerminalLineKind.STDERR else TerminalLineKind.STDOUT) }
        )
        val combined = out.stdout + "\n" + out.stderr
        val unauthorized = combined.contains("unauthorized", ignoreCase = true) ||
            combined.contains("failed to authenticate", ignoreCase = true)
        val failed = !out.ok ||
            combined.contains("failed to connect", ignoreCase = true) ||
            combined.contains("cannot connect", ignoreCase = true) ||
            combined.contains("connection refused", ignoreCase = true)

        if (unauthorized) {
            val err = StandaloneAdbClientEngine.interpretAdbError(out)
            appendLine(err, TerminalLineKind.EXIT_ERROR)
            _state.update {
                it.copy(
                    running = false,
                    connectionState = AdbConnectionState.UNAUTHORIZED,
                    activeUidLabel = "unauthorized",
                    adbKeysReady = engine.hasAdbKeyPair(env),
                    lastExitCode = out.exitCode,
                    errorMessage = err
                )
            }
            return
        }
        if (failed) {
            val err = StandaloneAdbClientEngine.interpretAdbError(out)
            appendLine(err, TerminalLineKind.EXIT_ERROR)
            _state.update {
                it.copy(
                    running = false,
                    connectionState = AdbConnectionState.ERROR,
                    activeTarget = "",
                    activeUidLabel = "",
                    adbKeysReady = engine.hasAdbKeyPair(env),
                    lastExitCode = out.exitCode,
                    errorMessage = err
                )
            }
            return
        }

        val uidLabel = fetchUidLabel(target)
        _state.update {
            it.copy(
                running = false,
                connectionState = AdbConnectionState.CONNECTED,
                activeTarget = target,
                activeUidLabel = uidLabel,
                adbKeysReady = engine.hasAdbKeyPair(env),
                lastExitCode = 0,
                errorMessage = null
            )
        }
        appendLine("Connected to $target ($uidLabel). Game Booster ADB Mode is now ready.", TerminalLineKind.SYSTEM)
    }

    fun runCommand(rawInput: String) {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty() || _state.value.running) return

        val snap = _state.value
        val normalized = StandaloneAdbClientEngine.normalizeAdbCommand(trimmed, snap.activeTarget)
        val nextHistory = TerminalSessionEngine.pushHistory(snap.commandHistory, trimmed, AdbTerminalUiState.MAX_COMMAND_HISTORY)
        _state.update { it.copy(commandHistory = nextHistory, errorMessage = null) }

        when (normalized) {
            is NormalizedAdbCommand.Rejected -> {
                appendLine("$ $trimmed", TerminalLineKind.PROMPT)
                appendLine(normalized.reason, TerminalLineKind.EXIT_ERROR)
                _state.update { it.copy(lastExitCode = 1, errorMessage = normalized.reason) }
            }
            is NormalizedAdbCommand.BuiltIn -> handleBuiltIn(normalized.name)
            is NormalizedAdbCommand.AdbExec -> {
                appendLine("$ ${normalized.displayCommand}", TerminalLineKind.PROMPT)
                activeJob?.cancel()
                activeJob = scope.launch(Dispatchers.IO) {
                    val env = engine.prepareEnvironment(context)
                    _state.update { it.copy(running = true, adbHomeDir = env.homeDir.absolutePath) }
                    val out = engine.runAdbStreaming(
                        context = context,
                        args = normalized.args,
                        timeoutSec = 45L,
                        onLine = { line, isErr ->
                            appendLine(line, if (isErr) TerminalLineKind.STDERR else TerminalLineKind.STDOUT)
                        }
                    )
                    val firstSub = normalized.args.firstOrNull { !it.startsWith("-") }.orEmpty().lowercase()
                    if (!out.ok) {
                        val hint = StandaloneAdbClientEngine.interpretAdbError(out)
                        appendLine("[exit ${out.exitCode}] $hint", TerminalLineKind.EXIT_ERROR)
                        val isUnauth = hint.startsWith("Unauthorized")
                        _state.update {
                            it.copy(
                                running = false,
                                lastExitCode = out.exitCode,
                                adbKeysReady = engine.hasAdbKeyPair(env),
                                connectionState = if (isUnauth) AdbConnectionState.UNAUTHORIZED else it.connectionState,
                                errorMessage = hint
                            )
                        }
                    } else {
                        handlePostSuccessState(firstSub, normalized.args, out.stdout, env)
                    }
                }
            }
        }
    }

    private suspend fun handlePostSuccessState(
        subcommand: String,
        args: List<String>,
        stdout: String,
        env: AdbEnvironmentPaths
    ) {
        when (subcommand) {
            "kill-server", "disconnect" -> {
                _state.update {
                    it.copy(
                        running = false,
                        connectionState = AdbConnectionState.DISCONNECTED,
                        activeTarget = "",
                        activeUidLabel = "",
                        adbKeysReady = engine.hasAdbKeyPair(env),
                        lastExitCode = 0
                    )
                }
            }
            "connect" -> {
                val target = args.getOrNull(args.indexOf("connect") + 1).orEmpty()
                val okConnect = !stdout.contains("failed", ignoreCase = true) && !stdout.contains("cannot", ignoreCase = true)
                if (okConnect && target.isNotBlank()) {
                    val uid = fetchUidLabel(target)
                    _state.update {
                        it.copy(
                            running = false,
                            connectionState = AdbConnectionState.CONNECTED,
                            activeTarget = target,
                            activeUidLabel = uid,
                            adbKeysReady = engine.hasAdbKeyPair(env),
                            lastExitCode = 0
                        )
                    }
                } else {
                    _state.update {
                        it.copy(
                            running = false,
                            connectionState = AdbConnectionState.ERROR,
                            adbKeysReady = engine.hasAdbKeyPair(env),
                            lastExitCode = 1
                        )
                    }
                }
            }
            "devices" -> {
                val serials = AdbConnectionManager.parseAdbDeviceSerials(stdout)
                if (serials.isNotEmpty()) {
                    val primary = serials.first()
                    val uid = fetchUidLabel(primary)
                    _state.update {
                        it.copy(
                            running = false,
                            connectionState = AdbConnectionState.CONNECTED,
                            activeTarget = primary,
                            activeUidLabel = uid,
                            adbKeysReady = engine.hasAdbKeyPair(env),
                            lastExitCode = 0
                        )
                    }
                } else {
                    _state.update {
                        it.copy(
                            running = false,
                            connectionState = AdbConnectionState.DISCONNECTED,
                            activeTarget = "",
                            activeUidLabel = "",
                            adbKeysReady = engine.hasAdbKeyPair(env),
                            lastExitCode = 0
                        )
                    }
                }
            }
            else -> {
                _state.update {
                    it.copy(
                        running = false,
                        adbKeysReady = engine.hasAdbKeyPair(env),
                        lastExitCode = 0
                    )
                }
            }
        }
    }

    private fun handleBuiltIn(name: String) {
        val snap = _state.value
        when (name) {
            "help" -> {
                appendLine("$ help", TerminalLineKind.PROMPT)
                appendLine(StandaloneAdbClientEngine.buildHelpText(snap.connectStrategy), TerminalLineKind.SYSTEM)
            }
            "clear", "cls" -> clearTerminal()
            "history" -> {
                appendLine("$ history", TerminalLineKind.PROMPT)
                if (snap.commandHistory.isEmpty()) {
                    appendLine("(no commands yet)", TerminalLineKind.SYSTEM)
                } else {
                    snap.commandHistory.forEachIndexed { idx, cmd ->
                        appendLine("  ${idx + 1}  $cmd", TerminalLineKind.STDOUT)
                    }
                }
            }
            "status" -> {
                appendLine("$ status", TerminalLineKind.PROMPT)
                appendLine(
                    "State: ${snap.statusBadgeText} | Target: ${snap.activeTarget.ifBlank { "none" }} | " +
                        "Binary: ${snap.binaryInfo.source.label} | Keys: ${if (snap.adbKeysReady) "persisted" else "pending"} | " +
                        "Mode: ${snap.connectStrategy.label}",
                    TerminalLineKind.SYSTEM
                )
            }
            "reset" -> resetTerminal()
        }
    }

    fun disconnect() {
        val target = _state.value.activeTarget
        if (target.isBlank()) {
            runCommand("disconnect")
        } else {
            runCommand("disconnect $target")
        }
    }

    fun killServer() = runCommand("kill-server")

    fun stopCommand() {
        engine.stopActiveCommand()
        activeJob?.cancel()
        appendLine("^C (stopped active adb command)", TerminalLineKind.SYSTEM)
        _state.update { it.copy(running = false) }
    }

    fun clearTerminal() {
        _state.update { it.copy(lines = emptyList(), errorMessage = null) }
    }

    fun resetTerminal() {
        stopCommand()
        _state.update {
            it.copy(
                lines = AdbTerminalUiState.initialBanner(),
                commandHistory = emptyList(),
                lastExitCode = null,
                errorMessage = null
            )
        }
    }

    internal fun runShellSyncForGameBooster(shellCommand: String, timeoutSec: Long = 15L): ShellExecOut {
        val target = _state.value.activeTarget
        return engine.runShellSync(context, target, shellCommand, timeoutSec)
    }

    fun cancelAll() {
        engine.stopActiveCommand()
        activeJob?.cancel()
    }

    private fun fetchUidLabel(serial: String): String {
        val idOut = engine.runAdbBlocking(context, listOf("-s", serial, "shell", "id"), 5L)
        if (!idOut.ok) return "uid=?"
        val match = Regex("""uid=(\d+)(?:\(([^)]+)\))?""").find(idOut.stdout) ?: return "uid=2000"
        val uidNum = match.groupValues[1]
        val uidName = match.groupValues[2].ifBlank { if (uidNum == "2000") "shell" else "" }
        return if (uidName.isNotBlank()) "uid=$uidNum ($uidName)" else "uid=$uidNum"
    }

    private fun appendLine(text: String, kind: TerminalLineKind) {
        val split = text.replace("\r\n", "\n").split('\n')
        val entries = split.map { TerminalLine(id = lineSeq.getAndIncrement(), text = it, kind = kind) }
        _state.update { s ->
            val combined = s.lines + entries
            s.copy(
                lines = if (combined.size <= AdbTerminalUiState.MAX_SCROLLBACK_LINES) combined
                else combined.takeLast(AdbTerminalUiState.MAX_SCROLLBACK_LINES)
            )
        }
    }
}
