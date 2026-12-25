package com.example.data.repository

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class LogSource(val label: String) {
    LOGCAT("logcat"),
    DMESG("dmesg")
}

enum class LogFilter(val label: String) {
    ALL("All"),
    ERRORS("Errors Only"),
    MAESTRO_ROOT("Maestro/Root")
}

/**
 * Real-time logcat & dmesg viewer engine with bounded filtering and .txt export
 * to /sdcard/RootingMaestro/logs/ (with app-external fallback when non-root).
 */
object LiveLogViewerEngine {

    const val EXPORT_DIR = "/sdcard/RootingMaestro/logs"
    const val MAX_BUFFERED_LINES = 600

    private val ERROR_REGEX = Regex("(\\sE/|\\sF/|\\berror\\b|\\bfail(ed)?\\b|\\bpanic\\b|\\boops\\b|avc:\\s*denied|segfault)", RegexOption.IGNORE_CASE)
    private val MAESTRO_ROOT_REGEX = Regex("(maestro|magisk|kernelsu|ksud|apatch|\\bapd\\b|\\bsu\\b|selinux|bootloop|resetprop|zygisk|moduleroot)", RegexOption.IGNORE_CASE)

    internal fun matchesFilter(line: String, filter: LogFilter): Boolean = when (filter) {
        LogFilter.ALL -> true
        LogFilter.ERRORS -> ERROR_REGEX.containsMatchIn(line)
        LogFilter.MAESTRO_ROOT -> MAESTRO_ROOT_REGEX.containsMatchIn(line)
    }

    internal fun filterLines(lines: List<String>, filter: LogFilter): List<String> =
        if (filter == LogFilter.ALL) lines else lines.filter { matchesFilter(it, filter) }

    fun streamLogs(source: LogSource, suPath: String?): Flow<String> = flow {
        val cmd = when (source) {
            LogSource.LOGCAT -> {
                if (!suPath.isNullOrBlank()) {
                    listOf(suPath, "-c", "logcat -v time -T 180")
                } else {
                    listOf("logcat", "-v", "time", "-T", "180")
                }
            }
            LogSource.DMESG -> {
                if (!suPath.isNullOrBlank()) {
                    listOf(suPath, "-c", "dmesg -T 2>/dev/null || dmesg")
                } else {
                    listOf("/system/bin/sh", "-c", "dmesg 2>&1")
                }
            }
        }

        val proc = runCatching { ProcessBuilder(cmd).redirectErrorStream(true).start() }.getOrElse { err ->
            emit("[ERROR] Unable to launch ${source.label}: ${err.message ?: "unknown error"}")
            return@flow
        }

        val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion {
            proc.destroyCompat()
        }
        try {
            proc.inputStream.bufferedReader().use { reader ->
                while (currentCoroutineContext().isActive) {
                    val line = reader.readLine() ?: break
                    if (line.isNotEmpty()) emit(line)
                }
            }
            if (currentCoroutineContext().isActive) {
                val finished = runCatching { proc.waitForCompat(5L) }.getOrDefault(false)
                val code = if (finished) runCatching { proc.exitValue() }.getOrDefault(0) else 0
                if (source == LogSource.DMESG && code != 0) {
                    emit("[INFO] dmesg exited with code $code (root required on most Android builds).")
                }
            }
        } finally {
            cancelHandle?.dispose()
            proc.destroyCompat()
        }
    }.flowOn(Dispatchers.IO)

    suspend fun exportLogs(
        context: Context,
        suPath: String?,
        source: LogSource,
        lines: List<String>
    ): Result<String> = withContext(Dispatchers.IO) {
        if (lines.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("No log lines to export yet."))
        }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "maestro_${source.label}_$stamp.txt"
        val content = lines.joinToString("\n") + "\n"

        // Always write to app-private cache first so root can move/copy without shell injection.
        val tempFile = File(context.cacheDir, fileName)
        runCatching { tempFile.writeText(content) }.getOrElse { err ->
            return@withContext Result.failure(IllegalStateException("Failed staging export: ${err.message}"))
        }

        val targetPath = "$EXPORT_DIR/$fileName"
        try {
            if (!suPath.isNullOrBlank()) {
                val out = runSuScriptCompat(
                    suPath,
                    "mkdir -p '$EXPORT_DIR' && cp ${shellSingleQuote(tempFile.absolutePath)} '$targetPath' && chmod 644 '$targetPath'",
                    timeoutSec = 15L
                )
                if (out.exitCode == 0) {
                    return@withContext Result.success(targetPath)
                }
            }

            // Non-root fallback: app-specific external directory (zero storage permission required).
            val extDir = File(context.getExternalFilesDir(null) ?: context.filesDir, "logs")
            return@withContext runCatching {
                extDir.mkdirs()
                val fallbackFile = File(extDir, fileName)
                tempFile.copyTo(fallbackFile, overwrite = true)
                fallbackFile.absolutePath
            }
        } finally {
            runCatching { tempFile.delete() }
        }
    }
}
