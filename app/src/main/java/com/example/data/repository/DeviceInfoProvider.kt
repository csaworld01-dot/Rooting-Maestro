package com.example.data.repository

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.StatFs
import com.example.data.model.DeviceReadinessReport
import com.example.data.model.DeviceSpecItem
import com.example.data.model.ReadinessStatus
import java.io.File
import java.util.Locale

class DeviceInfoProvider(private val context: Context) {

    fun inspectDevice(): DeviceReadinessReport {
        val sdkInt = Build.VERSION.SDK_INT
        val androidRelease = Build.VERSION.RELEASE ?: "Unknown"
        val securityPatch = Build.VERSION.SECURITY_PATCH ?: "Unknown"
        val supportedAbis = Build.SUPPORTED_ABIS ?: emptyArray()
        val primaryAbi = supportedAbis.firstOrNull() ?: "Unknown"
        val kernelVersion = readKernelVersion()
        val buildTags = Build.TAGS ?: "unknown"
        val testKeys = buildTags.contains("test-keys", ignoreCase = true)
        val suDetected = checkReadOnlySuPresence()

        val ramMb = readTotalRamMb()
        val (totalGb, freeGb) = readStorageGb()

        val isModernGki = sdkInt >= Build.VERSION_CODES.TIRAMISU
        val targetPartition = if (isModernGki) "init_boot.img" else "boot.img"
        val targetReason = if (isModernGki) {
            "Android 13+ (API $sdkInt) typically stores the generic ramdisk in init_boot. Verify /dev/block/by-name before flashing."
        } else {
            "Android $androidRelease (API $sdkInt) typically embeds the ramdisk inside boot.img."
        }

        val specs = listOf(
            DeviceSpecItem(
                label = "Target Partition",
                value = targetPartition,
                status = ReadinessStatus.INFO,
                hint = targetReason
            ),
            DeviceSpecItem(
                label = "Android API / OS",
                value = "Android $androidRelease (API $sdkInt)",
                status = ReadinessStatus.OK,
                hint = "Security patch: $securityPatch"
            ),
            DeviceSpecItem(
                label = "CPU ABI Architecture",
                value = primaryAbi,
                status = if (primaryAbi.contains("64")) ReadinessStatus.OK else ReadinessStatus.WARN,
                hint = "All ABIs: ${supportedAbis.joinToString(", ").ifEmpty { "Unknown" }}"
            ),
            DeviceSpecItem(
                label = "Bootloader String",
                value = Build.BOOTLOADER.takeIf { !it.isNullOrBlank() } ?: "Unknown",
                status = ReadinessStatus.INFO,
                hint = "Match your exact firmware build before downloading stock images."
            ),
            DeviceSpecItem(
                label = "Build Signature Tags",
                value = buildTags,
                status = if (testKeys) ReadinessStatus.WARN else ReadinessStatus.OK,
                hint = if (testKeys) "Test-keys build detected (custom ROM or emulator)." else "Standard release-keys production build."
            ),
            DeviceSpecItem(
                label = "su Binary Check",
                value = if (suDetected) "Present (Read-only)" else "Not detected",
                status = if (suDetected) ReadinessStatus.DETECTED else ReadinessStatus.INFO,
                hint = "Passive check of standard binary paths; does not invoke su."
            ),
            DeviceSpecItem(
                label = "Free Internal Storage",
                value = String.format(Locale.US, "%.1f GB / %.1f GB", freeGb, totalGb),
                status = if (freeGb >= 2.0) ReadinessStatus.OK else ReadinessStatus.WARN,
                hint = "Keep at least 2 GB free for downloading firmware and patched images."
            )
        )

        return DeviceReadinessReport(
            manufacturer = Build.MANUFACTURER?.replaceFirstChar { it.titlecase(Locale.US) } ?: "Unknown",
            model = Build.MODEL ?: "Unknown",
            deviceCode = Build.DEVICE ?: "Unknown",
            androidVersion = androidRelease,
            sdkInt = sdkInt,
            securityPatch = securityPatch,
            primaryAbi = primaryAbi,
            supportedAbis = supportedAbis.joinToString(", "),
            bootloaderVersion = Build.BOOTLOADER ?: "Unknown",
            kernelVersion = kernelVersion,
            buildTags = buildTags,
            buildType = Build.TYPE ?: "unknown",
            hardware = Build.HARDWARE ?: "Unknown",
            totalRamMb = ramMb,
            totalStorageGb = totalGb,
            freeStorageGb = freeGb,
            likelyTargetPartition = targetPartition,
            targetPartitionReason = targetReason,
            suBinaryDetected = suDetected,
            testKeysBuild = testKeys,
            specs = specs
        )
    }

    private fun readKernelVersion(): String {
        return runCatching {
            File("/proc/version").takeIf { it.canRead() }?.readText()?.trim()?.let { line ->
                val parts = line.split(" ")
                if (parts.size >= 3) parts[2] else line.take(42)
            }
        }.getOrNull() ?: System.getProperty("os.version") ?: "Unknown"
    }

    private fun checkReadOnlySuPresence(): Boolean {
        val candidatePaths = listOf(
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su",
            "/system/su",
            "/system/bin/.ext/.su"
        )
        return candidatePaths.any { path ->
            runCatching { File(path).exists() }.getOrDefault(false)
        }
    }

    private fun readTotalRamMb(): Long {
        return runCatching {
            val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            activityManager?.getMemoryInfo(memInfo)
            memInfo.totalMem / (1024L * 1024L)
        }.getOrDefault(0L)
    }

    private fun readStorageGb(): Pair<Double, Double> {
        return runCatching {
            val stat = StatFs(Environment.getDataDirectory().path)
            val bytesPerGb = 1024.0 * 1024.0 * 1024.0
            val total = stat.totalBytes / bytesPerGb
            val free = stat.availableBytes / bytesPerGb
            total to free
        }.getOrDefault(0.0 to 0.0)
    }
}
