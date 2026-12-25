package com.example.data.repository

import android.os.Build
import java.io.File

data class ToolchainBinaryResult(
    val name: String,
    val foundPath: String?,
    val category: String
) {
    val found: Boolean get() = foundPath != null
}

data class ToolchainRadarReport(
    val abisAll: String,
    val abis64: String,
    val abis32: String,
    val vndkVersion: String,
    val zygoteMode: String,
    val pathDirsChecked: List<String>,
    val binaries: List<ToolchainBinaryResult>
) {
    val foundCount: Int get() = binaries.count { it.found }

    fun formatPlainReport(): String = buildString {
        appendLine("=== ROOTING MAESTRO TOOLCHAIN & PATH RADAR (READ-ONLY) ===")
        appendLine("ABIS=$abisAll (64=$abis64 | 32=$abis32)")
        appendLine("VNDK=$vndkVersion | ZYGOTE=$zygoteMode")
        appendLine("FOUND=$foundCount / ${binaries.size}")
        binaries.forEach { b ->
            appendLine("${if (b.found) "[OK]" else "[--]"} ${b.name} (${b.category}) -> ${b.foundPath ?: "not in scanned dirs"}")
        }
    }
}

/**
 * Secret Lab Feature 9 (v1.3.8a): Read-only System Toolchain, ABI & PATH Radar.
 * Checks standard binary directories without invoking su or executing any binaries.
 */
object ToolchainPathScanner {

    private val defaultDirs = listOf(
        "/sbin",
        "/debug_ramdisk",
        "/data/adb/maestro/bin",
        "/data/adb/magisk",
        "/system/bin",
        "/system/xbin",
        "/vendor/bin"
    )

    private val targets = listOf(
        "su" to "root",
        "maestro-su" to "root",
        "maestro-mod" to "root",
        "magisk" to "root",
        "ksud" to "root",
        "resetprop" to "root",
        "busybox" to "shell",
        "toybox" to "shell",
        "sh" to "shell",
        "dd" to "disk",
        "sha256sum" to "crypto",
        "tar" to "archive",
        "unzip" to "archive",
        "gzip" to "archive",
        "curl" to "net",
        "wget" to "net",
        "getprop" to "diag",
        "logcat" to "diag"
    )

    fun scanLive(): ToolchainRadarReport {
        val envPath = System.getenv("PATH").orEmpty()
            .split(':')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val dirs = (defaultDirs + envPath).distinct()

        val foundResults = targets.map { (name, category) ->
            val hit = dirs.firstNotNullOfOrNull { dir ->
                val f = File(dir, name)
                if (runCatching { f.exists() }.getOrDefault(false)) f.absolutePath else null
            }
            ToolchainBinaryResult(name = name, foundPath = hit, category = category)
        }

        return ToolchainRadarReport(
            abisAll = Build.SUPPORTED_ABIS.joinToString(", ").ifBlank { "unknown" },
            abis64 = Build.SUPPORTED_64_BIT_ABIS.joinToString(", ").ifBlank { "none" },
            abis32 = Build.SUPPORTED_32_BIT_ABIS.joinToString(", ").ifBlank { "none" },
            vndkVersion = readSingleProp("ro.vndk.version").ifBlank { "n/a" },
            zygoteMode = readSingleProp("ro.zygote").ifBlank { "n/a" },
            pathDirsChecked = dirs,
            binaries = foundResults
        )
    }

    internal fun scanFromLookup(
        pathDirs: List<String>,
        existingFiles: Set<String>
    ): List<ToolchainBinaryResult> {
        val uniqueDirs = pathDirs.distinct()
        return targets.map { (name, category) ->
            val hit = uniqueDirs.firstNotNullOfOrNull { dir ->
                val candidate = "${dir.trimEnd('/')}/$name"
                if (candidate in existingFiles) candidate else null
            }
            ToolchainBinaryResult(name = name, foundPath = hit, category = category)
        }
    }

    private fun readSingleProp(key: String): String = runCatching {
        val proc = ProcessBuilder("getprop", key)
            .redirectErrorStream(true)
            .start()
        try {
            val out = proc.inputStream.bufferedReader().use { it.readText().trim() }
            if (!proc.waitForCompat(4L)) {
                proc.destroyCompat()
                return@runCatching ""
            }
            out
        } finally {
            proc.destroyCompat()
        }
    }.getOrDefault("")
}
