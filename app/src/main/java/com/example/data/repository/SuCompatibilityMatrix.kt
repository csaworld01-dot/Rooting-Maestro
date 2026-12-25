package com.example.data.repository

import android.os.Build
import java.io.File
import java.util.Locale

enum class SuFitLevel(val label: String) {
    FIT("BEST FIT"),
    PARTIAL("PARTIAL"),
    UNSUPPORTED("NO FIT")
}

data class SuEngineCompatEntry(
    val engineName: String,
    val fit: SuFitLevel,
    val targetImage: String,
    val reason: String
)

data class SuCompatMatrixReport(
    val sdkInt: Int,
    val androidRelease: String,
    val primaryAbi: String,
    val kernelRelease: String,
    val detectedKmi: String?,
    val selinuxMode: String,
    val isGkiKernel: Boolean,
    val isAbDevice: Boolean,
    val entries: List<SuEngineCompatEntry>
) {
    fun formatPlainReport(): String = buildString {
        appendLine("=== ROOTING MAESTRO SU COMPATIBILITY MATRIX (READ-ONLY) ===")
        appendLine("ANDROID=$androidRelease (API $sdkInt) | ABI=$primaryAbi")
        appendLine("KERNEL=$kernelRelease | KMI=${detectedKmi ?: "non-GKI/legacy"} | GKI=$isGkiKernel")
        appendLine("SELINUX=$selinuxMode | A/B=$isAbDevice")
        entries.forEach { e ->
            appendLine("[${e.fit.label}] ${e.engineName} (${e.targetImage}) — ${e.reason}")
        }
    }
}

/**
 * Lab 11 (v1.3.8a): Read-only SU Engine & Kernel Compatibility Matrix.
 * Scores Magisk, KernelSU, APatch, and Maestro-su against real device facts without invoking su.
 */
object SuCompatibilityMatrix {

    fun analyzeLive(): SuCompatMatrixReport {
        val kernel = runCatching {
            File("/proc/sys/kernel/osrelease").takeIf { it.canRead() }?.readText()?.trim()
        }.getOrNull().orEmpty().ifBlank { System.getProperty("os.version") ?: "unknown" }
        val selinux = readSelinuxReadOnly()
        val slot = readProp("ro.boot.slot_suffix")
        val abUpdate = readProp("ro.build.ab_update").equals("true", ignoreCase = true)
        return evaluate(
            sdkInt = Build.VERSION.SDK_INT,
            androidRelease = Build.VERSION.RELEASE ?: "?",
            primaryAbi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty().ifBlank { "unknown" },
            kernelRelease = kernel,
            selinuxMode = selinux,
            isAbDevice = slot.isNotBlank() || abUpdate
        )
    }

    fun evaluate(
        sdkInt: Int,
        androidRelease: String,
        primaryAbi: String,
        kernelRelease: String,
        selinuxMode: String,
        isAbDevice: Boolean
    ): SuCompatMatrixReport {
        val kmi = PreFlashHealthAuditor.extractKmi(kernelRelease)
        val (maj, min) = parseKernelMajorMinor(kernelRelease)
        val isArm64 = primaryAbi.contains("arm64", ignoreCase = true)
        val isGki = kmi != null && (maj > 5 || (maj == 5 && min >= 10))
        val targetRamdisk = if (sdkInt >= 33) "init_boot.img" else "boot.img"

        val magisk = SuEngineCompatEntry(
            engineName = "Magisk",
            fit = when {
                sdkInt >= 23 -> SuFitLevel.FIT
                else -> SuFitLevel.UNSUPPORTED
            },
            targetImage = targetRamdisk,
            reason = if (sdkInt >= 33) {
                "Patches $targetRamdisk ramdisk cleanly across Android 13+ with widest module support."
            } else {
                "Broadest compatibility on Android $androidRelease (API $sdkInt) and non-GKI kernels."
            }
        )

        val kernelSu = SuEngineCompatEntry(
            engineName = "KernelSU (GKI)",
            fit = when {
                isGki && isArm64 -> SuFitLevel.FIT
                isArm64 && (maj == 4 && min >= 14 || maj == 5) -> SuFitLevel.PARTIAL
                else -> SuFitLevel.UNSUPPORTED
            },
            targetImage = if (sdkInt >= 33) "init_boot.img (LKM) / boot.img" else "boot.img",
            reason = when {
                isGki && isArm64 -> "GKI $kmi on arm64 — officially eligible for KernelSU LKM or AnyKernel3."
                isArm64 && (maj == 4 && min >= 14 || maj == 5) -> "Non-GKI kernel ($maj.$min): requires community-compiled kernel with KSU hooks."
                else -> "Requires arm64-v8a & Linux 4.14+ (detected $maj.$min, $primaryAbi)."
            }
        )

        val aPatch = SuEngineCompatEntry(
            engineName = "APatch",
            fit = when {
                isArm64 && (maj > 3 || (maj == 3 && min >= 18)) -> SuFitLevel.FIT
                isArm64 -> SuFitLevel.PARTIAL
                else -> SuFitLevel.UNSUPPORTED
            },
            targetImage = "boot.img (KernelPatch)",
            reason = when {
                isArm64 && (maj > 3 || (maj == 3 && min >= 18)) -> "Supports arm64 kernels 3.18–6.x via KernelPatch supercall (always patch boot.img, not init_boot)."
                isArm64 -> "Kernel $maj.$min is below typical APatch 3.18 baseline."
                else -> "APatch requires arm64-v8a hardware."
            }
        )

        val maestroSu = SuEngineCompatEntry(
            engineName = "maestro-su Takeover",
            fit = if (sdkInt >= 24) SuFitLevel.FIT else SuFitLevel.UNSUPPORTED,
            targetImage = "/sbin/su + @maestro_su_daemon",
            reason = if (selinuxMode.equals("Permissive", ignoreCase = true) || selinuxMode.equals("Disabled", ignoreCase = true)) {
                "SELinux is $selinuxMode — ideal for standalone socket takeover on Android $androidRelease."
            } else {
                "Works alongside an active su provider; bootstrap routes /sbin/su to maestro-su first."
            }
        )

        return SuCompatMatrixReport(
            sdkInt = sdkInt,
            androidRelease = androidRelease,
            primaryAbi = primaryAbi,
            kernelRelease = kernelRelease,
            detectedKmi = kmi,
            selinuxMode = selinuxMode,
            isGkiKernel = isGki,
            isAbDevice = isAbDevice,
            entries = listOf(magisk, kernelSu, aPatch, maestroSu)
        )
    }

    internal fun parseKernelMajorMinor(kernel: String): Pair<Int, Int> {
        val m = Regex("""(\d+)\.(\d+)""").find(kernel) ?: return 0 to 0
        return (m.groupValues[1].toIntOrNull() ?: 0) to (m.groupValues[2].toIntOrNull() ?: 0)
    }

    private fun readSelinuxReadOnly(): String {
        val raw = runCatching {
            File("/sys/fs/selinux/enforce").takeIf { it.canRead() }?.readText()?.trim()
        }.getOrNull().orEmpty()
        return when (raw) {
            "1" -> "Enforcing"
            "0" -> "Permissive"
            else -> runCatching {
                val p = ProcessBuilder("getenforce")
                    .redirectErrorStream(true)
                    .start()
                try {
                    val out = p.inputStream.bufferedReader().use { it.readText().trim() }
                    if (!p.waitForCompat(4L)) {
                        p.destroyCompat()
                        return@runCatching ""
                    }
                    out
                } finally {
                    p.destroyCompat()
                }
            }.getOrDefault("").ifBlank { "Restricted" }
        }
    }

    private fun readProp(key: String): String = runCatching {
        val p = ProcessBuilder("getprop", key)
            .redirectErrorStream(true)
            .start()
        try {
            val out = p.inputStream.bufferedReader().use { it.readText().trim() }
            if (!p.waitForCompat(4L)) {
                p.destroyCompat()
                return@runCatching ""
            }
            out
        } finally {
            p.destroyCompat()
        }
    }.getOrDefault("")
}
