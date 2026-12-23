package com.example.data.repository

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class MountXRayFilter(val label: String) {
    FLAGGED("Flagged"),
    SYSTEM("System"),
    TEMP("Temp"),
    ALL("All")
}

enum class StealthSignalLevel(val label: String) {
    CLEAN("Clean Sandbox"),
    NOTABLE("Notable Mounts"),
    ELEVATED("Elevated Signals")
}

data class MountEntryInfo(
    val source: String,
    val mountPoint: String,
    val fsType: String,
    val options: String,
    val isReadWrite: Boolean,
    val isSystemPath: Boolean,
    val isTempOrOverlay: Boolean,
    val flagReason: String?
)

data class ProcessPosture(
    val name: String,
    val uid: String,
    val gid: String,
    val ppid: String,
    val threads: String,
    val tracerPid: Int,
    val seccompMode: Int,
    val noNewPrivs: Int,
    val capEffHex: String,
    val capEffBitCount: Int
) {
    val seccompLabel: String
        get() = when (seccompMode) {
            0 -> "Disabled (0)"
            1 -> "Strict (1)"
            2 -> "BPF Filter (2)"
            else -> "Mode $seccompMode"
        }

    val isTraced: Boolean get() = tracerPid > 0
    val hasElevatedCaps: Boolean get() = capEffBitCount > 0
}

data class FsSupportEntry(
    val name: String,
    val supported: Boolean,
    val nodev: Boolean
)

data class MountXRayReport(
    val timestampMs: Long,
    val kernelRelease: String,
    val totalMounts: Int,
    val flaggedMounts: List<MountEntryInfo>,
    val allMounts: List<MountEntryInfo>,
    val composition: Map<String, Int>,
    val posture: ProcessPosture,
    val supportedFsCount: Int,
    val trackedFilesystems: List<FsSupportEntry>,
    val signalLevel: StealthSignalLevel,
    val summaryNotes: List<String>,
    val unreadableSources: List<String>
) {
    fun filterMounts(filter: MountXRayFilter): List<MountEntryInfo> = when (filter) {
        MountXRayFilter.FLAGGED -> flaggedMounts
        MountXRayFilter.SYSTEM -> allMounts.filter { it.isSystemPath }
        MountXRayFilter.TEMP -> allMounts.filter { it.isTempOrOverlay }
        MountXRayFilter.ALL -> allMounts
    }

    fun formatPlainReport(): String = buildString {
        val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(timestampMs))
        appendLine("=== ROOTING MAESTRO MOUNT & STEALTH X-RAY (READ-ONLY) ===")
        appendLine("TIME=$ts")
        appendLine("KERNEL=$kernelRelease")
        appendLine("SIGNAL=${signalLevel.label}")
        appendLine("TOTAL_MOUNTS=$totalMounts | FLAGGED=${flaggedMounts.size}")
        appendLine("COMPOSITIONS=${composition.entries.joinToString(", ") { "${it.key}:${it.value}" }}")
        appendLine("PROCESS=${posture.name} UID=${posture.uid} GID=${posture.gid} PPID=${posture.ppid} THREADS=${posture.threads}")
        appendLine("TRACER_PID=${posture.tracerPid} SECCOMP=${posture.seccompMode} NO_NEW_PRIVS=${posture.noNewPrivs} CAP_EFF=0x${posture.capEffHex} (${posture.capEffBitCount} bits)")
        appendLine("KERNEL_FS_SUPPORTED=$supportedFsCount")
        appendLine("TRACKED_FS=${trackedFilesystems.joinToString(", ") { "${it.name}:${if (it.supported) "YES" else "NO"}" }}")
        if (summaryNotes.isNotEmpty()) {
            appendLine("--- NOTES ---")
            summaryNotes.forEach { appendLine("* $it") }
        }
        if (flaggedMounts.isNotEmpty()) {
            appendLine("--- FLAGGED MOUNTS ---")
            flaggedMounts.take(30).forEach { m ->
                val rw = if (m.isReadWrite) "rw" else "ro"
                appendLine("[${m.flagReason}] ${m.mountPoint} (${m.fsType}, $rw) <- ${m.source}")
            }
        }
        if (unreadableSources.isNotEmpty()) {
            appendLine("UNREADABLE=${unreadableSources.joinToString(", ")}")
        }
    }
}

/**
 * Pure read-only, unprivileged diagnostic scanner inspecting /proc/self/mounts,
 * /proc/self/status, and /proc/filesystems. Never invokes su or writes to disk.
 */
object MountXRayScanner {

    private val systemPrefixes = listOf(
        "/system",
        "/system_ext",
        "/vendor",
        "/product",
        "/odm",
        "/sbin",
        "/apex",
        "/debug_ramdisk"
    )

    private val criticalReadOnlyPaths = setOf(
        "/",
        "/system",
        "/system_ext",
        "/vendor",
        "/product",
        "/odm",
        "/sbin",
        "/debug_ramdisk"
    )

    private val rootTokens = listOf(
        "magisk",
        "kernelsu",
        "ksu",
        "apatch",
        "maestro",
        "zygisk",
        "shamiko",
        "lsposed",
        "riru",
        "supersu"
    )

    private val trackedFsNames = listOf(
        "overlay",
        "erofs",
        "f2fs",
        "ext4",
        "squashfs",
        "tmpfs",
        "fuse",
        "bpf",
        "binder",
        "exfat",
        "ntfs3"
    )

    fun scanLive(): MountXRayReport {
        val unreadable = mutableListOf<String>()

        val mountsRaw = readProcFile("/proc/self/mounts", unreadable)
        val statusRaw = readProcFile("/proc/self/status", unreadable)
        val fsRaw = readProcFile("/proc/filesystems", unreadable)
        val kernelRelease = runCatching {
            File("/proc/sys/kernel/osrelease").takeIf { it.canRead() }?.readText()?.trim()
        }.getOrNull().orEmpty().ifBlank { System.getProperty("os.version") ?: "unknown" }

        return analyzeSnapshot(
            mountsRaw = mountsRaw,
            statusRaw = statusRaw,
            filesystemsRaw = fsRaw,
            kernelRelease = kernelRelease,
            timestampMs = System.currentTimeMillis(),
            unreadableSources = unreadable
        )
    }

    fun analyzeSnapshot(
        mountsRaw: String,
        statusRaw: String,
        filesystemsRaw: String,
        kernelRelease: String = "unknown",
        timestampMs: Long = 0L,
        unreadableSources: List<String> = emptyList()
    ): MountXRayReport {
        val allMounts = parseMounts(mountsRaw)
        val flagged = allMounts.filter { it.flagReason != null }
        val posture = parseProcessPosture(statusRaw)
        val (supportedCount, trackedFs) = parseFilesystems(filesystemsRaw)

        val comp = linkedMapOf<String, Int>()
        for (entry in allMounts) {
            val bucket = when (entry.fsType.lowercase(Locale.US)) {
                "ext4" -> "ext4"
                "erofs" -> "erofs"
                "f2fs" -> "f2fs"
                "tmpfs" -> "tmpfs"
                "overlay", "overlayfs" -> "overlay"
                else -> "other"
            }
            comp[bucket] = (comp[bucket] ?: 0) + 1
        }

        val notes = mutableListOf<String>()
        val rootTokenHit = flagged.any { m ->
            val reason = m.flagReason.orEmpty().lowercase(Locale.US)
            reason.contains("root") || reason.contains("overlay") || reason.contains("/data/adb")
        }
        val rwSysCount = flagged.count { it.flagReason?.contains("writable system") == true }
        val tmpfsOverSysCount = flagged.count { it.flagReason?.contains("tmpfs over") == true }

        if (posture.isTraced) {
            notes += "Process is being ptrace-attached (TracerPid=${posture.tracerPid})."
        }
        if (posture.hasElevatedCaps) {
            notes += "Process holds ${posture.capEffBitCount} effective Linux capability bit(s) (CapEff=0x${posture.capEffHex})."
        }
        if (rootTokenHit) {
            notes += "Root-framework or overlay mount signature visible in /proc/self/mounts."
        }
        if (rwSysCount > 0) {
            notes += "$rwSysCount read-write system partition mount(s) detected."
        }
        if (tmpfsOverSysCount > 0) {
            notes += "$tmpfsOverSysCount tmpfs mount(s) overlaid on core system/bin paths."
        }
        if (posture.seccompMode == 0) {
            notes += "Seccomp filtering is disabled (common on older Android 7.x kernels or custom VMs)."
        }
        if (notes.isEmpty()) {
            notes += "No root overlays, rw system mounts, debuggers, or elevated capabilities visible in this sandbox."
        }

        val signal = when {
            posture.isTraced || posture.hasElevatedCaps || rootTokenHit || flagged.size >= 3 -> StealthSignalLevel.ELEVATED
            flagged.isNotEmpty() -> StealthSignalLevel.NOTABLE
            else -> StealthSignalLevel.CLEAN
        }

        return MountXRayReport(
            timestampMs = timestampMs,
            kernelRelease = kernelRelease,
            totalMounts = allMounts.size,
            flaggedMounts = flagged,
            allMounts = allMounts,
            composition = comp,
            posture = posture,
            supportedFsCount = supportedCount,
            trackedFilesystems = trackedFs,
            signalLevel = signal,
            summaryNotes = notes,
            unreadableSources = unreadableSources
        )
    }

    fun parseMounts(raw: String): List<MountEntryInfo> {
        if (raw.isBlank()) return emptyList()
        return raw.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapNotNull { line ->
                val parts = line.split(Regex("\\s+"))
                if (parts.size < 4) return@mapNotNull null
                val source = unescapeMountField(parts[0])
                val mountPoint = unescapeMountField(parts[1])
                val fsType = parts[2]
                val options = parts[3]
                val optTokens = options.split(',')
                val isRw = "rw" in optTokens
                val isSys = systemPrefixes.any { prefix ->
                    mountPoint == prefix || mountPoint.startsWith("$prefix/")
                } || mountPoint == "/"
                val lowerFs = fsType.lowercase(Locale.US)
                val isTemp = lowerFs == "tmpfs" || lowerFs == "overlay" || lowerFs == "overlayfs" ||
                    lowerFs == "ramfs" || lowerFs == "rootfs"
                val reason = detectMountAnomaly(source, mountPoint, lowerFs, isRw)
                MountEntryInfo(
                    source = source,
                    mountPoint = mountPoint,
                    fsType = fsType,
                    options = options,
                    isReadWrite = isRw,
                    isSystemPath = isSys,
                    isTempOrOverlay = isTemp,
                    flagReason = reason
                )
            }
            .toList()
    }

    fun parseProcessPosture(raw: String): ProcessPosture {
        val map = mutableMapOf<String, String>()
        raw.lineSequence().forEach { line ->
            val idx = line.indexOf(':')
            if (idx > 0) {
                map[line.substring(0, idx).trim()] = line.substring(idx + 1).trim()
            }
        }
        val capHex = map["CapEff"].orEmpty().ifBlank { "0" }
        val capBits = countHexBits(capHex)
        val uidFirst = map["Uid"]?.split(Regex("\\s+"))?.firstOrNull().orEmpty().ifBlank { "?" }
        val gidFirst = map["Gid"]?.split(Regex("\\s+"))?.firstOrNull().orEmpty().ifBlank { "?" }
        return ProcessPosture(
            name = map["Name"].orEmpty().ifBlank { "app" },
            uid = uidFirst,
            gid = gidFirst,
            ppid = map["PPid"].orEmpty().ifBlank { "?" },
            threads = map["Threads"].orEmpty().ifBlank { "?" },
            tracerPid = map["TracerPid"]?.toIntOrNull() ?: 0,
            seccompMode = map["Seccomp"]?.toIntOrNull() ?: -1,
            noNewPrivs = map["NoNewPrivs"]?.toIntOrNull() ?: -1,
            capEffHex = capHex,
            capEffBitCount = capBits
        )
    }

    fun parseFilesystems(raw: String): Pair<Int, List<FsSupportEntry>> {
        val found = linkedMapOf<String, Boolean>()
        raw.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .forEach { line ->
                val parts = line.split(Regex("\\s+"))
                if (parts.size >= 2 && parts[0] == "nodev") {
                    found[parts[1].lowercase(Locale.US)] = true
                } else if (parts.isNotEmpty()) {
                    found[parts[0].lowercase(Locale.US)] = false
                }
            }
        val tracked = trackedFsNames.map { name ->
            val isNodev = found[name]
            FsSupportEntry(
                name = name,
                supported = isNodev != null,
                nodev = isNodev == true
            )
        }
        return found.size to tracked
    }

    private fun detectMountAnomaly(
        source: String,
        mountPoint: String,
        lowerFs: String,
        isRw: Boolean
    ): String? {
        val haystack = "$source $mountPoint".lowercase(Locale.US)
        val matchedToken = rootTokens.firstOrNull { token -> haystack.contains(token) }
        if (matchedToken != null) {
            return "root token: $matchedToken"
        }
        if (mountPoint == "/data/adb" || mountPoint.startsWith("/data/adb/")) {
            return "/data/adb exposure"
        }
        if (mountPoint == "/debug_ramdisk" || mountPoint.startsWith("/debug_ramdisk/")) {
            return "debug_ramdisk mount"
        }
        if (lowerFs == "overlay" || lowerFs == "overlayfs") {
            return "overlay filesystem"
        }
        if (lowerFs == "tmpfs" && criticalReadOnlyPaths.any { mountPoint == it || mountPoint.startsWith("$it/") }) {
            // /apex and /storage tmpfs mounts are standard; /sbin, /system, /vendor, /product are notable.
            if (mountPoint != "/" && !mountPoint.startsWith("/apex")) {
                return "tmpfs over $mountPoint"
            }
        }
        if (isRw && criticalReadOnlyPaths.any { mountPoint == it && it != "/" }) {
            return "writable system mount"
        }
        return null
    }

    private fun readProcFile(path: String, unreadable: MutableList<String>): String {
        return runCatching {
            val file = File(path)
            if (!file.canRead()) {
                unreadable += path
                ""
            } else {
                file.bufferedReader().use { it.readText() }
            }
        }.getOrElse {
            unreadable += path
            ""
        }
    }

    private fun unescapeMountField(field: String): String {
        if (!field.contains('\\')) return field
        return field
            .replace("\\040", " ")
            .replace("\\011", "\t")
            .replace("\\012", "\n")
            .replace("\\134", "\\")
    }

    private fun countHexBits(hex: String): Int {
        var bits = 0
        for (ch in hex.trim().removePrefix("0x").removePrefix("0X")) {
            val nibble = ch.digitToIntOrNull(16) ?: continue
            bits += Integer.bitCount(nibble)
        }
        return bits
    }
}
