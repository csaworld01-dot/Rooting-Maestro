package com.example.data.repository

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import java.io.File
import java.util.Locale

data class DeviceHealthSnapshot(
    val sampledAtMs: Long,
    val deviceModel: String,
    val manufacturer: String,
    val androidVersion: String,
    val sdkInt: Int,
    val securityPatch: String,
    val kernelVersion: String,
    val uptimeMs: Long,
    val totalRamMb: Long,
    val availableRamMb: Long,
    val lowMemory: Boolean,
    val totalStorageBytes: Long,
    val availableStorageBytes: Long,
    val batteryPercent: Int?,
    val batteryChargingState: String,
    val batteryTempC: Float?,
    val batteryVoltageMv: Int?,
    val batteryTechnology: String?,
    val cpuUtilizationPercent: Float?,
    val cpuUtilizationNote: String?,
    val cpuThermal: CpuThermalSnapshot
) {
    val usedRamMb: Long get() = (totalRamMb - availableRamMb).coerceAtLeast(0L)
    val ramUsedFraction: Float
        get() = if (totalRamMb > 0L) (usedRamMb.toFloat() / totalRamMb.toFloat()).coerceIn(0f, 1f) else 0f
    val usedStorageBytes: Long get() = (totalStorageBytes - availableStorageBytes).coerceAtLeast(0L)
    val storageUsedFraction: Float
        get() = if (totalStorageBytes > 0L) {
            (usedStorageBytes.toDouble() / totalStorageBytes.toDouble()).toFloat().coerceIn(0f, 1f)
        } else 0f
}

/**
 * Manual-refresh Device Health Monitor reusing [CpuThermalTelemetry] and standard Android APIs.
 * Never invents unavailable readings; explicitly flags SELinux/OS-restricted CPU & thermal metrics.
 */
object DeviceHealthEngine {

    fun sample(context: Context): DeviceHealthSnapshot {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        val hasMem = runCatching {
            if (am != null) {
                am.getMemoryInfo(memInfo)
                true
            } else false
        }.getOrDefault(false)
        val totalRamMb = if (hasMem) memInfo.totalMem / (1024L * 1024L) else 0L
        val availRamMb = if (hasMem) memInfo.availMem / (1024L * 1024L) else 0L

        val (totalStorage, availStorage) = runCatching {
            val stat = StatFs(Environment.getDataDirectory().path)
            stat.totalBytes to stat.availableBytes
        }.getOrDefault(0L to 0L)

        val batteryIntent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val pct = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else null
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val plugged = batteryIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val chargingLabel = formatChargingState(status, plugged)
        val rawTempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        val batteryTempC = if (rawTempTenths != Int.MIN_VALUE && rawTempTenths > -200 && rawTempTenths < 1200) {
            rawTempTenths / 10f
        } else null
        val voltageMv = batteryIntent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1)?.takeIf { it > 0 }
        val tech = batteryIntent?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY)?.takeIf { it.isNotBlank() }

        val (cpuUtilPct, cpuUtilNote) = sampleProcStatCpuUtilization()
        val cpuThermal = CpuThermalTelemetry.sampleLive()

        val kernel = runCatching {
            File("/proc/version").takeIf { it.canRead() }?.readText()?.trim()?.let { line ->
                val parts = line.split(" ")
                if (parts.size >= 3) parts[2] else line.take(48)
            }
        }.getOrNull() ?: System.getProperty("os.version") ?: "Unknown"

        return DeviceHealthSnapshot(
            sampledAtMs = System.currentTimeMillis(),
            deviceModel = Build.MODEL ?: "Unknown",
            manufacturer = Build.MANUFACTURER?.replaceFirstChar { it.titlecase(Locale.US) } ?: "Unknown",
            androidVersion = Build.VERSION.RELEASE ?: "Unknown",
            sdkInt = Build.VERSION.SDK_INT,
            securityPatch = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Build.VERSION.SECURITY_PATCH ?: "Unknown"
            } else "Unavailable",
            kernelVersion = kernel,
            uptimeMs = SystemClock.elapsedRealtime(),
            totalRamMb = totalRamMb,
            availableRamMb = availRamMb,
            lowMemory = hasMem && memInfo.lowMemory,
            totalStorageBytes = totalStorage,
            availableStorageBytes = availStorage,
            batteryPercent = pct,
            batteryChargingState = chargingLabel,
            batteryTempC = batteryTempC,
            batteryVoltageMv = voltageMv,
            batteryTechnology = tech,
            cpuUtilizationPercent = cpuUtilPct,
            cpuUtilizationNote = cpuUtilNote,
            cpuThermal = cpuThermal
        )
    }

    internal fun formatChargingState(status: Int, plugged: Int): String {
        val source = when (plugged) {
            BatteryManager.BATTERY_PLUGGED_AC -> "AC"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"
            else -> null
        }
        return when (status) {
            BatteryManager.BATTERY_STATUS_CHARGING -> if (source != null) "Charging ($source)" else "Charging"
            BatteryManager.BATTERY_STATUS_FULL -> if (source != null) "Full ($source)" else "Full"
            BatteryManager.BATTERY_STATUS_DISCHARGING -> "Discharging"
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "Not charging"
            else -> "Unavailable"
        }
    }

    internal fun formatUptime(uptimeMs: Long): String {
        val totalSec = (uptimeMs / 1000L).coerceAtLeast(0L)
        val days = totalSec / 86_400L
        val hours = (totalSec % 86_400L) / 3_600L
        val mins = (totalSec % 3_600L) / 60L
        val secs = totalSec % 60L
        return when {
            days > 0 -> "${days}d ${hours}h ${mins}m"
            hours > 0 -> "${hours}h ${mins}m ${secs}s"
            else -> "${mins}m ${secs}s"
        }
    }

    internal fun formatBytes(bytes: Long): String = when {
        bytes >= 1024L * 1024L * 1024L -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
        bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        bytes >= 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        else -> "$bytes B"
    }

    private fun sampleProcStatCpuUtilization(): Pair<Float?, String?> {
        val statFile = File("/proc/stat")
        if (!statFile.canRead()) {
            return null to "Restricted by Android SELinux policy (/proc/stat unreadable without root/ADB on Android 8+)."
        }
        return runCatching {
            val s1 = parseCpuStatLine(statFile.bufferedReader().use { it.readLine() })
                ?: return@runCatching null to "Unexpected /proc/stat format."
            Thread.sleep(120L)
            val s2 = parseCpuStatLine(statFile.bufferedReader().use { it.readLine() })
                ?: return@runCatching null to "Unable to complete second /proc/stat sample."
            val dTotal = (s2.first - s1.first).coerceAtLeast(1L)
            val dIdle = (s2.second - s1.second).coerceAtLeast(0L)
            val pct = (((dTotal - dIdle).toFloat() / dTotal.toFloat()) * 100f).coerceIn(0f, 100f)
            pct to "Measured via /proc/stat 120 ms delta."
        }.getOrElse {
            null to "Restricted or unavailable on this Android build."
        }
    }

    internal fun parseCpuStatLine(line: String?): Pair<Long, Long>? {
        if (line == null || !line.startsWith("cpu ")) return null
        val parts = line.trim().split(Regex("\\s+")).drop(1).mapNotNull { it.toLongOrNull() }
        if (parts.size < 4) return null
        val total = parts.sum()
        val idle = parts[3] + (parts.getOrNull(4) ?: 0L)
        return total to idle
    }
}
