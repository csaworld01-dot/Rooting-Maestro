package com.example.data.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class SelinuxMode(val label: String) {
    ENFORCING("Enforcing"),
    PERMISSIVE("Permissive"),
    DISABLED("Disabled"),
    UNKNOWN("Unknown")
}

data class KernelSelinuxSnapshot(
    val selinuxMode: SelinuxMode,
    val selinuxRaw: String,
    val kernelUname: String,
    val avbDeviceState: String,
    val verifiedBootState: String,
    val dmVerityMode: String,
    val buildProperties: List<Pair<String, String>>,
    val inspectedWithRoot: Boolean,
    val timestampMs: Long = System.currentTimeMillis()
)

/**
 * Live Kernel & SELinux Inspector.
 * Works read-only without root via /system/bin/sh + getprop/uname, and upgrades to root
 * when available to read /sys/fs/selinux/enforce reliably and toggle setenforce 0/1.
 */
object KernelSelinuxInspector {

    private val KEY_BUILD_PROPS = listOf(
        "ro.build.display.id",
        "ro.build.version.release",
        "ro.build.version.sdk",
        "ro.build.version.security_patch",
        "ro.build.fingerprint",
        "ro.build.type",
        "ro.build.tags",
        "ro.product.device",
        "ro.boot.slot_suffix",
        "ro.boot.hardware"
    )

    internal fun parseSelinuxMode(raw: String): SelinuxMode {
        val norm = raw.trim().lowercase()
        return when {
            norm == "1" || norm.contains("enforcing") -> SelinuxMode.ENFORCING
            norm == "0" || norm.contains("permissive") -> SelinuxMode.PERMISSIVE
            norm.contains("disabled") -> SelinuxMode.DISABLED
            else -> SelinuxMode.UNKNOWN
        }
    }

    internal fun parseSnapshotOutput(stdout: String, withRoot: Boolean): KernelSelinuxSnapshot {
        var selinuxRaw = ""
        var uname = ""
        var avbDevice = ""
        var vboot = ""
        var verity = ""
        val props = mutableListOf<Pair<String, String>>()

        stdout.lineSequence().forEach { line ->
            val trimmed = line.trim()
            when {
                trimmed.startsWith("SELINUX=") -> selinuxRaw = trimmed.removePrefix("SELINUX=").trim()
                trimmed.startsWith("UNAME=") -> uname = trimmed.removePrefix("UNAME=").trim()
                trimmed.startsWith("AVB_DEV=") -> avbDevice = trimmed.removePrefix("AVB_DEV=").trim()
                trimmed.startsWith("VBOOT=") -> vboot = trimmed.removePrefix("VBOOT=").trim()
                trimmed.startsWith("VERITY=") -> verity = trimmed.removePrefix("VERITY=").trim()
                trimmed.startsWith("PROP|") -> {
                    val idx = trimmed.indexOf('=', startIndex = 5)
                    if (idx > 5) {
                        val k = trimmed.substring(5, idx).trim()
                        val v = trimmed.substring(idx + 1).trim()
                        if (k.isNotBlank()) props.add(k to v.ifBlank { "(empty)" })
                    }
                }
            }
        }

        return KernelSelinuxSnapshot(
            selinuxMode = parseSelinuxMode(selinuxRaw),
            selinuxRaw = selinuxRaw.ifBlank { "Unavailable" },
            kernelUname = uname.ifBlank { System.getProperty("os.version") ?: "Unknown" },
            avbDeviceState = avbDevice.ifBlank { "not reported" },
            verifiedBootState = vboot.ifBlank { "not reported" },
            dmVerityMode = verity.ifBlank { "not reported" },
            buildProperties = props,
            inspectedWithRoot = withRoot
        )
    }

    suspend fun inspect(suPath: String?): KernelSelinuxSnapshot = withContext(Dispatchers.IO) {
        val propCommands = KEY_BUILD_PROPS.joinToString("\n") { key ->
            "echo \"PROP|$key=\$(getprop $key 2>/dev/null | tr -d '\\r\\n')\""
        }
        val script = """
            SE="${'$'}(getenforce 2>/dev/null | tr -d '\r\n')"
            if [ -z "${'$'}SE" ] && [ -r /sys/fs/selinux/enforce ]; then
              SE="${'$'}(cat /sys/fs/selinux/enforce 2>/dev/null | tr -d '\r\n')"
            fi
            echo "SELINUX=${'$'}SE"
            echo "UNAME=${'$'}(uname -a 2>/dev/null | tr -d '\r\n')"
            echo "AVB_DEV=${'$'}(getprop ro.boot.vbmeta.device_state 2>/dev/null | tr -d '\r\n')"
            echo "VBOOT=${'$'}(getprop ro.boot.verifiedbootstate 2>/dev/null | tr -d '\r\n')"
            echo "VERITY=${'$'}(getprop ro.boot.veritymode 2>/dev/null | tr -d '\r\n')"
            $propCommands
        """.trimIndent()

        val useRoot = !suPath.isNullOrBlank()
        val out = if (!suPath.isNullOrBlank()) {
            runSuScriptCompat(suPath, script, timeoutSec = 12L)
        } else {
            runShScriptCompat(script, timeoutSec = 12L)
        }
        parseSnapshotOutput(out.stdout, withRoot = useRoot && out.exitCode == 0)
    }

    suspend fun setSelinuxMode(suPath: String, permissive: Boolean): Result<SelinuxMode> =
        withContext(Dispatchers.IO) {
            val targetArg = if (permissive) "0" else "1"
            val script = """
                setenforce $targetArg 2>&1
                RC=${'$'}?
                echo "RC=${'$'}RC"
                echo "NOW=${'$'}(getenforce 2>/dev/null | tr -d '\r\n')"
                if [ "${'$'}RC" -ne 0 ] && [ -w /sys/fs/selinux/enforce ]; then
                  echo -n "$targetArg" > /sys/fs/selinux/enforce 2>/dev/null
                  echo "NOW=${'$'}(cat /sys/fs/selinux/enforce 2>/dev/null | tr -d '\r\n')"
                fi
            """.trimIndent()
            val out = runSuScriptCompat(suPath, script, timeoutSec = 10L)
            val nowRaw = out.stdout.lineSequence()
                .lastOrNull { it.trim().startsWith("NOW=") }
                ?.trim()
                ?.removePrefix("NOW=")
                .orEmpty()
            val mode = parseSelinuxMode(nowRaw)
            val expected = if (permissive) SelinuxMode.PERMISSIVE else SelinuxMode.ENFORCING
            if (mode == expected) {
                Result.success(mode)
            } else {
                Result.failure(
                    IllegalStateException(
                        out.stderr.ifBlank {
                            "Kernel refused setenforce $targetArg (current: ${mode.label}). Some kernels compile SELinux enforcing-only."
                        }
                    )
                )
            }
        }
}
