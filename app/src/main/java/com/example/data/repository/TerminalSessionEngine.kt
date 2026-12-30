package com.example.data.repository

import androidx.compose.ui.graphics.Color

enum class TerminalLineKind {
    PROMPT,
    STDOUT,
    STDERR,
    SYSTEM,
    EXIT_ERROR
}

data class TerminalLine(
    val id: Long,
    val text: String,
    val kind: TerminalLineKind
)

data class AnsiSegment(
    val text: String,
    val color: Color? = null,
    val bold: Boolean = false
)

data class TerminalSessionState(
    val cwd: String = "/storage/emulated/0",
    val previousCwd: String? = null,
    val envVars: Map<String, String> = emptyMap(),
    val lines: List<TerminalLine> = initialBanner(),
    val commandHistory: List<String> = emptyList(),
    val running: Boolean = false,
    val lastExitCode: Int? = null,
    val activeBackendLabel: String = "SH",
    val isRootBacked: Boolean = false,
    val isShizukuBacked: Boolean = false
) {
    companion object {
        const val MAX_SCROLLBACK_LINES = 600
        const val MAX_COMMAND_HISTORY = 100

        fun initialBanner(): List<TerminalLine> = listOf(
            TerminalLine(
                id = 1L,
                text = "Rooting Maestro Interactive Terminal v1.3.9 Stable",
                kind = TerminalLineKind.SYSTEM
            ),
            TerminalLine(
                id = 2L,
                text = "Stateful cwd & env over real sh / Shizuku / su. Type 'help' for built-ins.",
                kind = TerminalLineKind.SYSTEM
            )
        )
    }
}

data class ParsedTerminalResult(
    val stdout: String,
    val stderr: String,
    val exitCode: Int,
    val newCwd: String
)

enum class EnvMutation {
    SET,
    UNSET
}

data class ParsedEnvMutation(
    val type: EnvMutation,
    val key: String,
    val value: String? = null
)

/**
 * Pure, stateful POSIX terminal helper engine reused across Local sh, Shizuku, and Root backends.
 * Never fabricates output — every non-builtin command runs via real device shell execution.
 */
object TerminalSessionEngine {

    private val ENV_KEY_REGEX = Regex("^[A-Za-z_][A-Za-z0-9_]*$")
    private val ANSI_SGR_REGEX = Regex("\u001B\\[([0-9;]*)m")
    private val OTHER_ANSI_REGEX = Regex("\u001B\\[[0-9;?]*[ -/]*[@-~]")

    fun shortDisplayPath(cwd: String): String {
        val normalized = cwd.trim().ifEmpty { "/" }
        return when {
            normalized == "/storage/emulated/0" -> "/sdcard"
            normalized.startsWith("/storage/emulated/0/") ->
                "/sdcard/" + normalized.removePrefix("/storage/emulated/0/")
            else -> normalized
        }
    }

    fun formatPrompt(
        cwd: String,
        isRoot: Boolean,
        isShizuku: Boolean
    ): String {
        val user = when {
            isRoot -> "root"
            isShizuku -> "shell"
            else -> "user"
        }
        val sigil = if (isRoot) "#" else "$"
        return "$user@maestro:${shortDisplayPath(cwd)} $sigil"
    }

    fun parseExportOrUnset(rawCommand: String): ParsedEnvMutation? {
        val trimmed = rawCommand.trim()
        if (trimmed.startsWith("export ")) {
            val rest = trimmed.removePrefix("export ").trim()
            val eqIdx = rest.indexOf('=')
            if (eqIdx <= 0) return null
            val key = rest.substring(0, eqIdx).trim()
            if (!ENV_KEY_REGEX.matches(key)) return null
            val rawVal = rest.substring(eqIdx + 1).trim()
            val unquoted = when {
                rawVal.length >= 2 && rawVal.startsWith("\"") && rawVal.endsWith("\"") ->
                    rawVal.substring(1, rawVal.length - 1)
                rawVal.length >= 2 && rawVal.startsWith("'") && rawVal.endsWith("'") ->
                    rawVal.substring(1, rawVal.length - 1)
                else -> rawVal
            }
            return ParsedEnvMutation(EnvMutation.SET, key, unquoted)
        }
        if (trimmed.startsWith("unset ")) {
            val key = trimmed.removePrefix("unset ").trim()
            if (!ENV_KEY_REGEX.matches(key)) return null
            return ParsedEnvMutation(EnvMutation.UNSET, key, null)
        }
        return null
    }

    /**
     * Wraps a user command so working directory changes (`cd`) and session `export` variables
     * persist accurately across separate process invocations on sh, Shizuku, and su.
     */
    fun buildWrappedCommand(
        command: String,
        cwd: String,
        previousCwd: String?,
        envVars: Map<String, String>,
        markerToken: String
    ): String {
        val sb = StringBuilder()
        if (previousCwd != null) {
            sb.append("OLDPWD=").append(shellSingleQuote(previousCwd)).append("; ")
        }
        envVars.forEach { (k, v) ->
            if (ENV_KEY_REGEX.matches(k)) {
                sb.append("export ").append(k).append('=').append(shellSingleQuote(v)).append("; ")
            }
        }
        val safeCwd = shellSingleQuote(cwd.ifBlank { "/" })
        sb.append("cd ").append(safeCwd).append(" 2>/dev/null || cd / 2>/dev/null; ")
        sb.append(command).append("; ")
        sb.append("__m_rc=\$?; ")
        sb.append("printf '\\n").append(markerToken).append("_PWD=%s\\n").append(markerToken).append("_RC=%d\\n' \"\$(pwd 2>/dev/null || echo '/')\" \"\$__m_rc\"")
        return sb.toString()
    }

    fun parseWrappedOutput(
        rawStdout: String,
        rawStderr: String,
        rawExitCode: Int,
        fallbackCwd: String,
        markerToken: String
    ): ParsedTerminalResult {
        val pwdPrefix = "${markerToken}_PWD="
        val rcPrefix = "${markerToken}_RC="
        val lines = rawStdout.replace("\r\n", "\n").split('\n').toMutableList()

        var parsedCwd: String? = null
        var parsedRc: Int? = null

        var i = lines.lastIndex
        while (i >= 0 && (parsedCwd == null || parsedRc == null)) {
            val line = lines[i]
            when {
                parsedRc == null && line.startsWith(rcPrefix) -> {
                    parsedRc = line.removePrefix(rcPrefix).trim().toIntOrNull()
                    lines.removeAt(i)
                }
                parsedCwd == null && line.startsWith(pwdPrefix) -> {
                    val candidate = line.removePrefix(pwdPrefix).trim()
                    if (candidate.startsWith("/")) parsedCwd = candidate
                    lines.removeAt(i)
                }
                line.isEmpty() && i == lines.lastIndex -> {
                    lines.removeAt(i)
                }
                else -> break
            }
            i--
        }
        while (lines.isNotEmpty() && lines.last().isEmpty()) {
            lines.removeAt(lines.lastIndex)
        }

        return ParsedTerminalResult(
            stdout = lines.joinToString("\n"),
            stderr = rawStderr.replace("\r\n", "\n").trimEnd(),
            exitCode = parsedRc ?: rawExitCode,
            newCwd = parsedCwd ?: fallbackCwd
        )
    }

    fun appendLines(
        existing: List<TerminalLine>,
        newEntries: List<TerminalLine>,
        maxLines: Int = TerminalSessionState.MAX_SCROLLBACK_LINES
    ): List<TerminalLine> {
        val combined = existing + newEntries
        return if (combined.size <= maxLines) combined else combined.takeLast(maxLines)
    }

    fun pushHistory(
        existing: List<String>,
        command: String,
        maxHistory: Int = TerminalSessionState.MAX_COMMAND_HISTORY
    ): List<String> {
        val trimmed = command.trim()
        if (trimmed.isEmpty()) return existing
        if (existing.lastOrNull() == trimmed) return existing
        val updated = existing + trimmed
        return if (updated.size <= maxHistory) updated else updated.takeLast(maxHistory)
    }

    fun buildHelpText(): String = """
        Built-in commands:
          help              Show this help message
          clear / cls       Clear terminal scrollback
          history           Show command history for this session
          cd [dir | - | ~]  Change working directory (persists across commands)
          export KEY=VAL    Set a session environment variable
          unset KEY         Remove a session environment variable
          reset / exit      Reset session directory, env vars, and banner
        Any other command runs on the real selected backend (Auto / Root / Shizuku / User).
    """.trimIndent()

    /**
     * Parses basic ANSI SGR escape sequences into Compose-friendly colored/bold segments.
     * Strips non-SGR control codes so terminal output remains clean and legible.
     */
    fun parseAnsiSegments(input: String): List<AnsiSegment> {
        if (!input.contains('\u001B')) return listOf(AnsiSegment(input))
        val cleaned = OTHER_ANSI_REGEX.replace(input) { m ->
            if (m.value.endsWith("m")) m.value else ""
        }
        val segments = mutableListOf<AnsiSegment>()
        var currentColor: Color? = null
        var currentBold = false
        var lastIndex = 0

        for (match in ANSI_SGR_REGEX.findAll(cleaned)) {
            if (match.range.first > lastIndex) {
                segments += AnsiSegment(
                    text = cleaned.substring(lastIndex, match.range.first),
                    color = currentColor,
                    bold = currentBold
                )
            }
            val codes = match.groupValues[1]
                .split(';')
                .filter { it.isNotEmpty() }
                .mapNotNull { it.toIntOrNull() }
                .ifEmpty { listOf(0) }
            for (code in codes) {
                when (code) {
                    0 -> {
                        currentColor = null
                        currentBold = false
                    }
                    1 -> currentBold = true
                    22 -> currentBold = false
                    39 -> currentColor = null
                    30 -> currentColor = Color(0xFF6B7280)
                    31 -> currentColor = Color(0xFFF87171)
                    32 -> currentColor = Color(0xFF34D399)
                    33 -> currentColor = Color(0xFFFBBF24)
                    34 -> currentColor = Color(0xFF60A5FA)
                    35 -> currentColor = Color(0xFFC084FC)
                    36 -> currentColor = Color(0xFF22D3EE)
                    37 -> currentColor = Color(0xFFE5E7EB)
                    90 -> currentColor = Color(0xFF9CA3AF)
                    91 -> currentColor = Color(0xFFFCA5A5)
                    92 -> currentColor = Color(0xFF6EE7B7)
                    93 -> currentColor = Color(0xFFFDE68A)
                    94 -> currentColor = Color(0xFF93C5FD)
                    95 -> currentColor = Color(0xFFD8B4FE)
                    96 -> currentColor = Color(0xFF67E8F9)
                    97 -> currentColor = Color(0xFFFFFFFF)
                }
            }
            lastIndex = match.range.last + 1
        }
        if (lastIndex < cleaned.length) {
            segments += AnsiSegment(
                text = cleaned.substring(lastIndex),
                color = currentColor,
                bold = currentBold
            )
        }
        return segments.ifEmpty { listOf(AnsiSegment("")) }
    }
}
