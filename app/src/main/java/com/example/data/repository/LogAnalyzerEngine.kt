package com.example.data.repository

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class LogSeverity(val label: String) {
    ALL("All"),
    VERBOSE("V"),
    DEBUG("D"),
    INFO("I"),
    WARN("W"),
    ERROR("E/F")
}

enum class LogCategory(val label: String) {
    ALL("All"),
    SYSTEM("System"),
    ROOT_SECURITY("Root/SELinux"),
    STORAGE_IO("Storage"),
    NETWORK("Network"),
    CRASH("Crash/ANR")
}

data class ParsedLogLine(
    val raw: String,
    val timestamp: String?,
    val severity: LogSeverity,
    val category: LogCategory,
    val hint: String?
)

/**
 * Extends [LiveLogViewerEngine] with severity/category parsing, cautious plain-language hints,
 * search filtering, and sensitive-data redaction for exported diagnostic reports.
 */
object LogAnalyzerEngine {

    private val TIME_PREFIX_REGEX = Regex("""^(\d{2}-\d{2}\s+\d{2}:\d{2}:\d{2}\.\d{3})""")
    private val SEV_REGEX = Regex("""(?:\s|^)([VDIWEF])/""")
    private val BEARER_TOKEN_REGEX = Regex("""(?i)(bearer\s+)[A-Za-z0-9\-._~+/]+=*""")
    private val KEY_VALUE_SECRET_REGEX = Regex(
        """(?i)\b(password|passwd|pwd|token|access_token|refresh_token|api[_-]?key|secret|authorization|cookie|session[_-]?id)\s*([:=])\s*([^\s,;&"']+)"""
    )
    private val EMAIL_REGEX = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")
    private val IPV4_REGEX = Regex("""\b(?:\d{1,3}\.){3}\d{1,3}\b""")
    private val SERIAL_REGEX = Regex("""(?i)(ro\.serialno|serialno|imei|android_id)\s*([:=\s])\s*[A-Za-z0-9]{6,}""")

    fun parseLine(raw: String): ParsedLogLine {
        val ts = TIME_PREFIX_REGEX.find(raw)?.groupValues?.get(1)
        val sevChar = SEV_REGEX.find(raw)?.groupValues?.get(1)
        val severity = when (sevChar) {
            "V" -> LogSeverity.VERBOSE
            "D" -> LogSeverity.DEBUG
            "I" -> LogSeverity.INFO
            "W" -> LogSeverity.WARN
            "E", "F" -> LogSeverity.ERROR
            else -> when {
                raw.contains("FATAL EXCEPTION", ignoreCase = true) ||
                    raw.contains("avc: denied", ignoreCase = true) ||
                    raw.contains("segfault", ignoreCase = true) ||
                    raw.contains("kernel panic", ignoreCase = true) -> LogSeverity.ERROR
                raw.contains("warning", ignoreCase = true) -> LogSeverity.WARN
                else -> LogSeverity.INFO
            }
        }
        val category = classifyCategory(raw)
        val hint = explainError(raw)
        return ParsedLogLine(
            raw = raw,
            timestamp = ts,
            severity = severity,
            category = category,
            hint = hint
        )
    }

    internal fun classifyCategory(line: String): LogCategory = when {
        line.contains("FATAL EXCEPTION", ignoreCase = true) ||
            line.contains("ANR in ", ignoreCase = true) ||
            line.contains("tombstone", ignoreCase = true) ||
            line.contains("segfault", ignoreCase = true) -> LogCategory.CRASH
        line.contains("avc: denied", ignoreCase = true) ||
            line.contains("selinux", ignoreCase = true) ||
            line.contains("maestro", ignoreCase = true) ||
            line.contains("magisk", ignoreCase = true) ||
            line.contains("kernelsu", ignoreCase = true) ||
            line.contains("shizuku", ignoreCase = true) ||
            Regex("\\bsu\\b", RegexOption.IGNORE_CASE).containsMatchIn(line) -> LogCategory.ROOT_SECURITY
        line.contains("ENOSPC", ignoreCase = true) ||
            line.contains("EACCES", ignoreCase = true) ||
            line.contains("ext4", ignoreCase = true) ||
            line.contains("f2fs", ignoreCase = true) ||
            line.contains("I/O error", ignoreCase = true) ||
            line.contains("storage", ignoreCase = true) -> LogCategory.STORAGE_IO
        line.contains("Connectivity", ignoreCase = true) ||
            line.contains("DNS", ignoreCase = true) ||
            line.contains("UnknownHostException", ignoreCase = true) ||
            line.contains("SocketTimeout", ignoreCase = true) ||
            line.contains("Wifi", ignoreCase = true) -> LogCategory.NETWORK
        else -> LogCategory.SYSTEM
    }

    /**
     * Cautious plain-language hints for common errors. Never asserts definitive root cause.
     */
    internal fun explainError(line: String): String? = when {
        line.contains("avc: denied", ignoreCase = true) ->
            "Possible SELinux denial logged. This can block access, though many apps continue normally; correlate with timestamps before changing policy."
        line.contains("FATAL EXCEPTION", ignoreCase = true) ->
            "An app process threw an uncaught exception. Check the stack trace lines immediately below for the failing component."
        line.contains("ANR in ", ignoreCase = true) ->
            "An app's main thread stopped responding briefly. Heavy I/O, low RAM, or background lock contention may contribute."
        line.contains("ENOSPC", ignoreCase = true) ->
            "Indicates insufficient free storage space was reported during a write attempt."
        line.contains("EACCES", ignoreCase = true) || line.contains("Permission denied", ignoreCase = true) ->
            "Access was denied to a file, socket, or command. Scoped Storage or SELinux restrictions may apply."
        line.contains("UnknownHostException", ignoreCase = true) ->
            "Hostname lookup failed. Could relate to DNS configuration, offline status, or captive portals."
        line.contains("OutOfMemoryError", ignoreCase = true) || line.contains("lowmemorykiller", ignoreCase = true) ->
            "Memory pressure event recorded. Check Device Health RAM usage before drawing conclusions."
        line.contains("SIGSEGV", ignoreCase = true) || line.contains("segfault", ignoreCase = true) ->
            "Native memory fault signal reported. May reflect a binary ABI mismatch or library bug."
        else -> null
    }

    fun filter(
        lines: List<ParsedLogLine>,
        query: String,
        severity: LogSeverity,
        category: LogCategory
    ): List<ParsedLogLine> {
        val q = query.trim().lowercase(Locale.US)
        return lines.filter { item ->
            val okSev = severity == LogSeverity.ALL || item.severity == severity
            val okCat = category == LogCategory.ALL || item.category == category
            val okQ = q.isEmpty() || item.raw.lowercase(Locale.US).contains(q) ||
                (item.hint?.lowercase(Locale.US)?.contains(q) == true)
            okSev && okCat && okQ
        }
    }

    /**
     * Redacts likely secrets, tokens, passwords, emails, serials, and IPv4 addresses prior to export.
     */
    internal fun redactSensitiveData(input: String): String {
        var out = input
        out = BEARER_TOKEN_REGEX.replace(out) { "${it.groupValues[1]}[REDACTED]" }
        out = KEY_VALUE_SECRET_REGEX.replace(out) { "${it.groupValues[1]}${it.groupValues[2]}[REDACTED]" }
        out = EMAIL_REGEX.replace(out, "[REDACTED_EMAIL]")
        out = SERIAL_REGEX.replace(out) { "${it.groupValues[1]}${it.groupValues[2]}[REDACTED_ID]" }
        out = IPV4_REGEX.replace(out, "[REDACTED_IP]")
        return out
    }

    suspend fun exportRedactedReport(
        context: Context,
        source: LogSource,
        sessionPrivilegeLabel: String,
        lines: List<ParsedLogLine>,
        suPath: String?,
        shizukuReady: Boolean
    ): Result<String> = withContext(Dispatchers.IO) {
        if (lines.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("No filtered log lines to export."))
        }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val body = buildString {
            appendLine("=== MAESTRO LOG ANALYZER REPORT (REDACTED) ===")
            appendLine("Exported: $stamp")
            appendLine("Source: ${source.label}")
            appendLine("Session Privilege: $sessionPrivilegeLabel")
            appendLine("Lines Included: ${lines.size}")
            appendLine("Privacy Notice: Tokens, passwords, emails, serials, and IPv4 addresses were redacted automatically.")
            appendLine("Diagnostic Note: Highlighted entries may indicate symptoms rather than definitive root causes.")
            appendLine()
            lines.forEach { entry ->
                appendLine(redactSensitiveData(entry.raw))
            }
        }
        MaestroStorage.writeTextWithPrivilegedFallback(
            context = context,
            subDir = MaestroStorage.SUB_EXPORTS,
            fileName = "maestro_log_report_${source.label}_$stamp.txt",
            content = body,
            suPath = suPath,
            shizukuReady = shizukuReady
        ).map { (path, warning) ->
            if (warning != null) "$path (WARNING: $warning)" else path
        }
    }
}
