package com.example.data.repository

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class HealthCheckSeverity(val label: String) {
    PASS("PASS"),
    WARN("WARN"),
    FAIL("RISK"),
    INFO("INFO")
}

data class HealthCheckRow(
    val id: String,
    val title: String,
    val value: String,
    val detail: String,
    val severity: HealthCheckSeverity
)

data class PreFlashHealthReport(
    val timestampMs: Long,
    val readinessLabel: String,
    val passCount: Int,
    val warnCount: Int,
    val failCount: Int,
    val activeSlot: String,
    val isAbDevice: Boolean,
    val isVirtualAb: Boolean,
    val isDynamicPartitions: Boolean,
    val targetPartition: String,
    val kmiVersion: String?,
    val batteryPercent: Int,
    val isCharging: Boolean,
    val freeStorageGb: Double,
    val verifiedBootState: String,
    val flashLocked: String,
    val checks: List<HealthCheckRow>,
    val suggestedCommands: List<Pair<String, String>>
) {
    fun formatPlainReport(): String = buildString {
        val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(timestampMs))
        appendLine("=== ROOTING MAESTRO PRE-FLASH HEALTH REPORT (v1.3.9.1) ===")
        appendLine("TIME=$ts | VERDICT=$readinessLabel")
        appendLine("PASS=$passCount WARN=$warnCount RISK=$failCount")
        appendLine("SLOT=${activeSlot.ifBlank { "A-only" }} AB=$isAbDevice VAB=$isVirtualAb DYNAMIC=$isDynamicPartitions")
        appendLine("TARGET_PARTITION=$targetPartition | KMI=${kmiVersion ?: "n/a"}")
        appendLine("VERIFIED_BOOT=$verifiedBootState | FLASH_LOCKED=$flashLocked")
        appendLine("BATTERY=$batteryPercent% (charging=$isCharging) | FREE_DATA=${String.format(Locale.US, "%.2f GB", freeStorageGb)}")
        appendLine("--- CHECKS ---")
        checks.forEach { c ->
            appendLine("[${c.severity.label}] ${c.title}: ${c.value} — ${c.detail}")
        }
    }
}

/**
 * Life Saver Feature 5: Read-only Pre-Flash Boot & Partition Health Auditor.
 * Uses getprop, BatteryManager sticky intent, and StatFs. Never invokes su or writes to disk.
 */
object PreFlashHealthAuditor {

    fun auditLive(context: Context): PreFlashHealthReport {
        val props = readPropsMap()
        val (batteryPct, charging) = readBattery(context)
        val freeGb = readFreeDataGb()
        val kernelRelease = runCatching {
            File("/proc/sys/kernel/osrelease").takeIf { it.canRead() }?.readText()?.trim()
        }.getOrNull().orEmpty().ifBlank { System.getProperty("os.version") ?: "unknown" }

        return evaluate(
            props = props,
            sdkInt = Build.VERSION.SDK_INT,
            kernelRelease = kernelRelease,
            batteryPercent = batteryPct,
            isCharging = charging,
            freeStorageGb = freeGb,
            timestampMs = System.currentTimeMillis()
        )
    }

    fun evaluate(
        props: Map<String, String>,
        sdkInt: Int,
        kernelRelease: String,
        batteryPercent: Int,
        isCharging: Boolean,
        freeStorageGb: Double,
        timestampMs: Long = 0L
    ): PreFlashHealthReport {
        val slotSuffix = props["ro.boot.slot_suffix"].orEmpty()
        val abUpdate = props["ro.build.ab_update"].equals("true", ignoreCase = true)
        val isAb = slotSuffix.isNotBlank() || abUpdate
        val isVirtualAb = props["ro.virtual_ab.enabled"].equals("true", ignoreCase = true)
        val isDynamic = props["ro.boot.dynamic_partitions"].equals("true", ignoreCase = true)
        val verifiedState = props["ro.boot.verifiedbootstate"].orEmpty().ifBlank { "unknown" }.lowercase(Locale.US)
        val flashLocked = props["ro.boot.flash.locked"].orEmpty().ifBlank { "unknown" }
        val vbmetaState = props["ro.boot.vbmeta.device_state"].orEmpty().ifBlank { "unknown" }.lowercase(Locale.US)
        val verityMode = props["ro.boot.veritymode"].orEmpty().ifBlank { "unknown" }.lowercase(Locale.US)
        val warrantyBit = props["ro.boot.warranty_bit"].orEmpty()
        val oemUnlockSupported = props["ro.boot.oem_unlock_support"].orEmpty()

        val kmi = extractKmi(kernelRelease)
        val targetPartition = if (sdkInt >= 33) "init_boot" else "boot"
        val flashTarget = if (slotSuffix.isNotBlank()) "${targetPartition}${slotSuffix}" else targetPartition

        val checks = mutableListOf<HealthCheckRow>()

        // 1. Battery Safety Gate
        checks += when {
            batteryPercent < 0 -> HealthCheckRow(
                "battery", "Battery Safety Gate", "Unknown",
                "Could not read battery level; keep cable plugged in while flashing.",
                HealthCheckSeverity.INFO
            )
            batteryPercent < 30 && !isCharging -> HealthCheckRow(
                "battery", "Battery Safety Gate", "$batteryPercent%",
                "Too low for flashing! Charge above 50% or keep USB power connected.",
                HealthCheckSeverity.FAIL
            )
            batteryPercent < 50 && !isCharging -> HealthCheckRow(
                "battery", "Battery Safety Gate", "$batteryPercent%",
                "Moderate charge. Recommended 50%+ before touching boot partitions.",
                HealthCheckSeverity.WARN
            )
            else -> HealthCheckRow(
                "battery", "Battery Safety Gate",
                "$batteryPercent%${if (isCharging) " (Charging)" else ""}",
                "Safe power margin for Fastboot / recovery flashing.",
                HealthCheckSeverity.PASS
            )
        }

        // 2. Storage Margin
        checks += when {
            freeStorageGb < 1.0 -> HealthCheckRow(
                "storage", "Free /data Storage",
                String.format(Locale.US, "%.2f GB", freeStorageGb),
                "Low storage! Free at least 2 GB for stock backups & patched images.",
                HealthCheckSeverity.FAIL
            )
            freeStorageGb < 2.5 -> HealthCheckRow(
                "storage", "Free /data Storage",
                String.format(Locale.US, "%.2f GB", freeStorageGb),
                "Tight margin. Keep extra room for firmware ZIP extraction.",
                HealthCheckSeverity.WARN
            )
            else -> HealthCheckRow(
                "storage", "Free /data Storage",
                String.format(Locale.US, "%.2f GB", freeStorageGb),
                "Sufficient room for stock partition dumps and patching.",
                HealthCheckSeverity.PASS
            )
        }

        // 3. Verified Boot / Lock State
        checks += when {
            verifiedState == "orange" || flashLocked == "0" || vbmetaState == "unlocked" -> HealthCheckRow(
                "bootloader", "Bootloader & AVB State",
                "Unlocked ($verifiedState / lock=$flashLocked)",
                "Ready for custom boot/init_boot flashing. Do NOT relock with modified images.",
                HealthCheckSeverity.PASS
            )
            verifiedState == "green" || flashLocked == "1" -> HealthCheckRow(
                "bootloader", "Bootloader & AVB State",
                "Locked ($verifiedState / lock=$flashLocked)",
                "Bootloader appears locked; OEM unlock + wipe is required before flashing.",
                HealthCheckSeverity.WARN
            )
            verifiedState == "yellow" -> HealthCheckRow(
                "bootloader", "Bootloader & AVB State",
                "Custom Key (yellow)",
                "AVB signed with a custom key; verify matching vbmeta before updates.",
                HealthCheckSeverity.INFO
            )
            else -> HealthCheckRow(
                "bootloader", "Bootloader & AVB State",
                "Unreported ($verifiedState)",
                "Verify lock state via 'fastboot getvar unlocked'.",
                HealthCheckSeverity.INFO
            )
        }

        // 4. Slot Layout & Virtual A/B
        checks += HealthCheckRow(
            "slots", "Partition Slot Scheme",
            when {
                isVirtualAb -> "Virtual A/B (${slotSuffix.ifBlank { "active" }})"
                isAb -> "A/B Seamless (${slotSuffix.ifBlank { "active" }})"
                else -> "A-Only (Legacy)"
            },
            if (isDynamic) "Dynamic super partition active — never flash system.img directly in legacy fastboot."
            else "Standard static partition layout detected.",
            HealthCheckSeverity.INFO
        )

        // 5. dm-verity
        checks += HealthCheckRow(
            "verity", "dm-verity Mode",
            verityMode,
            if (verityMode == "disabled" || verityMode == "logging") {
                "Verification is relaxed/logging; OTA increments may fail until stock is restored."
            } else {
                "Standard enforcing verification. Systemless root keeps /system untouched."
            },
            if (verityMode == "enforcing" || verityMode == "unknown") HealthCheckSeverity.PASS else HealthCheckSeverity.WARN
        )

        // 6. Kernel / KMI
        checks += HealthCheckRow(
            "kernel", "Kernel & Target Image",
            "/$targetPartition (${kmi ?: kernelRelease.take(24)})",
            if (kmi != null) "GKI KMI detected ($kmi). Match this exact KMI for KernelSU/LKM images."
            else "API $sdkInt → typical ramdisk lives in $targetPartition.img.",
            HealthCheckSeverity.INFO
        )

        // Optional OEM signals
        if (warrantyBit.isNotBlank()) {
            checks += HealthCheckRow(
                "knox", "Knox / Warranty Bit",
                if (warrantyBit == "0") "0x0 (Intact)" else "0x$warrantyBit (Tripped)",
                if (warrantyBit == "0") "Hardware fuse intact. Flashing custom images trips Knox permanently."
                else "Warranty fuse already tripped (irreversible on Samsung hardware).",
                if (warrantyBit == "0") HealthCheckSeverity.INFO else HealthCheckSeverity.WARN
            )
        }
        if (oemUnlockSupported == "0") {
            checks += HealthCheckRow(
                "oem_unlock", "OEM Unlock Flag",
                "Unsupported (0)",
                "Vendor reports ro.boot.oem_unlock_support=0; bootloader unlock may be carrier-blocked.",
                HealthCheckSeverity.WARN
            )
        }

        val passCount = checks.count { it.severity == HealthCheckSeverity.PASS }
        val warnCount = checks.count { it.severity == HealthCheckSeverity.WARN }
        val failCount = checks.count { it.severity == HealthCheckSeverity.FAIL }

        val verdict = when {
            failCount > 0 -> "HOLD — FIX RISK ITEMS FIRST"
            warnCount > 0 -> "CAUTION — REVIEW WARNINGS"
            else -> "READY FOR SAFE FLASHING"
        }

        val suggested = buildList {
            add("Check Fastboot Lock" to "fastboot getvar unlocked")
            add("Backup Active Slot Info" to "fastboot getvar current-slot")
            add("Flash Patched $targetPartition" to "fastboot flash $flashTarget patched_$targetPartition.img")
            if (slotSuffix.isNotBlank()) {
                val other = if (slotSuffix == "_a") "b" else "a"
                add("Switch to Other Slot" to "fastboot set_active $other")
            }
            add("Disable AVB (vbmeta)" to "fastboot --disable-verity --disable-verification flash vbmeta vbmeta.img")
        }

        return PreFlashHealthReport(
            timestampMs = timestampMs,
            readinessLabel = verdict,
            passCount = passCount,
            warnCount = warnCount,
            failCount = failCount,
            activeSlot = slotSuffix,
            isAbDevice = isAb,
            isVirtualAb = isVirtualAb,
            isDynamicPartitions = isDynamic,
            targetPartition = targetPartition,
            kmiVersion = kmi,
            batteryPercent = batteryPercent,
            isCharging = isCharging,
            freeStorageGb = freeStorageGb,
            verifiedBootState = verifiedState,
            flashLocked = flashLocked,
            checks = checks,
            suggestedCommands = suggested
        )
    }

    internal fun extractKmi(kernelRelease: String): String? {
        val match = Regex("""(\d+\.\d+)(?:\.\d+)?-(android\d+)""").find(kernelRelease) ?: return null
        return "${match.groupValues[1]}-${match.groupValues[2]}"
    }

    private fun readPropsMap(): Map<String, String> = runCatching {
        val proc = ProcessBuilder("getprop")
            .redirectErrorStream(true)
            .start()
        try {
            val lines = proc.inputStream.bufferedReader().useLines { it.take(1500).toList() }
            if (!proc.waitForCompat(6L)) {
                proc.destroyCompat()
            }
            val regex = Regex("""^\[([^\]]+)\]:\s*\[(.*)]$""")
            buildMap {
                lines.forEach { line ->
                    regex.matchEntire(line.trim())?.let { m ->
                        put(m.groupValues[1], m.groupValues[2])
                    }
                }
            }
        } finally {
            proc.destroyCompat()
        }
    }.getOrDefault(emptyMap())

    private fun readBattery(context: Context): Pair<Int, Boolean> = runCatching {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        pct to charging
    }.getOrDefault(-1 to false)

    private fun readFreeDataGb(): Double = runCatching {
        val stat = StatFs(Environment.getDataDirectory().path)
        stat.availableBytes / (1024.0 * 1024.0 * 1024.0)
    }.getOrDefault(0.0)
}
