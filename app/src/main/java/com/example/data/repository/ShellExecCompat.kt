package com.example.data.repository

/**
 * Shared, API 25+ compatible shell execution helper used by the v1.3.8b diagnostic tools.
 * Reuses [waitForCompat] and [destroyCompat] from RootShellManager.kt.
 */
internal data class ShellExecOut(
    val exitCode: Int,
    val stdout: String,
    val stderr: String
)

internal fun runShellCommandCompat(command: List<String>, timeoutSec: Long = 15L): ShellExecOut {
    return runCatching {
        val proc = ProcessBuilder(command).start()
        val outBuf = StringBuilder()
        val errBuf = StringBuilder()
        val tOut = Thread {
            runCatching { outBuf.append(proc.inputStream.bufferedReader().use { it.readText() }) }
        }.apply { start() }
        val tErr = Thread {
            runCatching { errBuf.append(proc.errorStream.bufferedReader().use { it.readText() }) }
        }.apply { start() }
        val ok = proc.waitForCompat(timeoutSec)
        if (!ok) {
            proc.destroyCompat()
            tOut.join(300)
            tErr.join(300)
            return ShellExecOut(
                exitCode = 124,
                stdout = outBuf.toString(),
                stderr = errBuf.toString().ifBlank { "Timed out after ${timeoutSec}s" }
            )
        }
        tOut.join(500)
        tErr.join(500)
        ShellExecOut(proc.exitValue(), outBuf.toString(), errBuf.toString())
    }.getOrElse { err ->
        ShellExecOut(-1, "", err.message ?: "Failed executing command")
    }
}

internal fun runSuScriptCompat(suPath: String, script: String, timeoutSec: Long = 20L): ShellExecOut =
    runShellCommandCompat(listOf(suPath, "-c", script), timeoutSec)

internal fun runShScriptCompat(script: String, timeoutSec: Long = 15L): ShellExecOut =
    runShellCommandCompat(listOf("/system/bin/sh", "-c", script), timeoutSec)

internal fun shellSingleQuote(value: String): String =
    "'" + value.replace("'", "'\\''") + "'"
