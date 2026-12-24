package com.example.data.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class SuBinaryType(val label: String) {
    MAESTRO_SU("maestro-su"),
    MAGISK("Magisk"),
    KERNEL_SU("KernelSU"),
    APATCH("APatch"),
    LEGACY_CWM("Legacy/CWM"),
    UNKNOWN("Unknown")
}

data class SuBinaryDiagnostic(
    val path: String,
    val permissions: String,
    val symlinkTarget: String?,
    val versionText: String,
    val type: SuBinaryType,
    val isActivePathWinner: Boolean,
    val daemonStatus: String?
)

data class SuConflictReport(
    val activePathWinner: String,
    val pathEnv: String,
    val binaries: List<SuBinaryDiagnostic>,
    val daemonStates: Map<String, Boolean>,
    val warnings: List<String>,
    val scannedWithRoot: Boolean
)

/**
 * Root & su Binary Conflict Doctor.
 * Scans standard and root-manager-specific directories for all su binaries and daemons,
 * resolves active $PATH winner, classifies provider types, and flags conflicts or offline daemons.
 */
object SuConflictDoctor {

    val SCAN_DIRS = listOf(
        "/system/bin",
        "/system/xbin",
        "/sbin",
        "/su/bin",
        "/data/adb/maestro/bin",
        "/data/adb/ksu/bin",
        "/data/adb/ap/bin",
        "/debug_ramdisk"
    )

    internal fun classifyBinary(path: String, versionText: String, symlinkTarget: String?): SuBinaryType {
        val combined = "$path $versionText ${symlinkTarget.orEmpty()}".lowercase()
        return when {
            combined.contains("maestro") -> SuBinaryType.MAESTRO_SU
            combined.contains("magisk") -> SuBinaryType.MAGISK
            combined.contains("kernelsu") || combined.contains("ksu") || combined.contains("ksud") -> SuBinaryType.KERNEL_SU
            combined.contains("apatch") || combined.contains("/ap/bin") || combined.contains("apd") -> SuBinaryType.APATCH
            combined.contains("clockworkmod") || combined.contains("cwm") || combined.contains("supersu") ||
                combined.contains("koush") || combined.contains("/su/bin") -> SuBinaryType.LEGACY_CWM
            else -> SuBinaryType.UNKNOWN
        }
    }

    internal fun evaluateConflicts(
        activeWinner: String,
        binaries: List<SuBinaryDiagnostic>,
        daemonStates: Map<String, Boolean>
    ): List<String> {
        val warnings = mutableListOf<String>()
        val distinctTypes = binaries.map { it.type }.filter { it != SuBinaryType.UNKNOWN }.distinct()
        if (distinctTypes.size > 1) {
            warnings.add(
                "Multiple root providers detected (${distinctTypes.joinToString(", ") { it.label }}). Conflicting su binaries can cause random root prompt failures."
            )
        }
        val legacyBins = binaries.filter { it.path.startsWith("/system/bin/") || it.path.startsWith("/system/xbin/") }
        if (legacyBins.isNotEmpty() && binaries.any { it.type != SuBinaryType.LEGACY_CWM && it.path.startsWith("/data/adb/") }) {
            warnings.add(
                "System partition su found (${legacyBins.joinToString { it.path }}) alongside systemless root. Remove leftover su to prevent SafetyNet/Play Integrity flags."
            )
        }
        if (activeWinner.isNotBlank() && binaries.none { it.path == activeWinner }) {
            warnings.add("Active \$PATH winner ($activeWinner) sits outside standard scanned directories.")
        }
        if (binaries.any { it.type == SuBinaryType.MAESTRO_SU } && daemonStates["maestrod"] == false) {
            warnings.add("maestro-su binary is present, but maestrod daemon appears offline.")
        }
        if (binaries.any { it.type == SuBinaryType.MAGISK } && daemonStates["magiskd"] == false) {
            warnings.add("Magisk su binary is present, but magiskd daemon appears offline.")
        }
        if (binaries.any { it.type == SuBinaryType.KERNEL_SU } && daemonStates["ksud"] == false) {
            warnings.add("KernelSU binary is present, but ksud daemon appears offline.")
        }
        if (binaries.any { it.type == SuBinaryType.APATCH } && daemonStates["apd"] == false) {
            warnings.add("APatch binary is present, but apd daemon appears offline.")
        }
        if (binaries.isEmpty()) {
            warnings.add("No su binaries found in scanned paths. Device may be unrooted or hidden by mount namespace.")
        }
        return warnings
    }

    suspend fun scan(suPath: String?): SuConflictReport = withContext(Dispatchers.IO) {
        val dirList = SCAN_DIRS.joinToString(" ")
        val script = """
            echo "PATH_ENV=${'$'}PATH"
            WIN="${'$'}(command -v su 2>/dev/null || which su 2>/dev/null || echo '')"
            echo "WINNER=${'$'}WIN"
            for D in $dirList; do
              for NAME in su maestro-su magisk ksud apd; do
                P="${'$'}D/${'$'}NAME"
                if [ -e "${'$'}P" ] || [ -L "${'$'}P" ]; then
                  LS="${'$'}(ls -ld "${'$'}P" 2>/dev/null | awk '{print ${'$'}1}')"
                  TGT="${'$'}(readlink "${'$'}P" 2>/dev/null || echo '')"
                  VER=""
                  if [ "${'$'}NAME" = "su" ] || [ "${'$'}NAME" = "maestro-su" ]; then
                    VER="${'$'}("${'$'}P" -v 2>/dev/null | head -n 1 | tr -d '\r\n')"
                    if [ -z "${'$'}VER" ]; then
                      VER="${'$'}("${'$'}P" --version 2>/dev/null | head -n 1 | tr -d '\r\n')"
                    fi
                  fi
                  echo "BIN|${'$'}P|${'$'}LS|${'$'}TGT|${'$'}VER"
                fi
              done
            done
            PS_OUT="${'$'}(ps -A 2>/dev/null || ps 2>/dev/null)"
            for DM in maestrod magiskd ksud apd; do
              if echo "${'$'}PS_OUT" | grep -q "${'$'}DM"; then
                echo "DAEMON|${'$'}DM|1"
              else
                echo "DAEMON|${'$'}DM|0"
              fi
            done
        """.trimIndent()

        val useRoot = !suPath.isNullOrBlank()
        val out = if (useRoot) {
            runSuScriptCompat(suPath!!, script, timeoutSec = 15L)
        } else {
            runShScriptCompat(script, timeoutSec = 15L)
        }

        var pathEnv = ""
        var winner = ""
        val daemons = linkedMapOf<String, Boolean>()
        val rawBins = mutableListOf<List<String>>()

        out.stdout.lineSequence().forEach { raw ->
            val line = raw.trim()
            when {
                line.startsWith("PATH_ENV=") -> pathEnv = line.removePrefix("PATH_ENV=").trim()
                line.startsWith("WINNER=") -> winner = line.removePrefix("WINNER=").trim()
                line.startsWith("DAEMON|") -> {
                    val cols = line.split('|')
                    if (cols.size >= 3) {
                        daemons[cols[1]] = cols[2] == "1"
                    }
                }
                line.startsWith("BIN|") -> rawBins.add(line.split('|', limit = 5))
            }
        }

        val binaries = rawBins.mapNotNull { cols ->
            if (cols.size < 5) return@mapNotNull null
            val path = cols[1].trim()
            val perms = cols[2].trim().ifBlank { "----------" }
            val tgt = cols[3].trim().takeIf { it.isNotBlank() }
            val ver = cols[4].trim().ifBlank { "no version output" }
            val type = classifyBinary(path, ver, tgt)
            val daemonKey = when (type) {
                SuBinaryType.MAESTRO_SU -> "maestrod"
                SuBinaryType.MAGISK -> "magiskd"
                SuBinaryType.KERNEL_SU -> "ksud"
                SuBinaryType.APATCH -> "apd"
                else -> null
            }
            val daemonLabel = daemonKey?.let { key ->
                val online = daemons[key] == true
                "$key: ${if (online) "ONLINE" else "OFFLINE"}"
            }
            SuBinaryDiagnostic(
                path = path,
                permissions = perms,
                symlinkTarget = tgt,
                versionText = ver,
                type = type,
                isActivePathWinner = winner.isNotBlank() && path == winner,
                daemonStatus = daemonLabel
            )
        }

        SuConflictReport(
            activePathWinner = winner.ifBlank { "none in \$PATH" },
            pathEnv = pathEnv.ifBlank { System.getenv("PATH").orEmpty() },
            binaries = binaries,
            daemonStates = daemons,
            warnings = evaluateConflicts(winner, binaries, daemons),
            scannedWithRoot = useRoot && out.exitCode == 0
        )
    }
}
