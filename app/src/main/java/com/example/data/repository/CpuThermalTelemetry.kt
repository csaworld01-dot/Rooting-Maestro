package com.example.data.repository

import java.io.File
import java.util.Locale

data class CpuCoreSample(
    val coreIndex: Int,
    val online: Boolean,
    val curMhz: Int?,
    val maxMhz: Int?,
    val governor: String?
) {
    val utilizationRatio: Float
        get() = if (curMhz != null && maxMhz != null && maxMhz > 0) {
            (curMhz.toFloat() / maxMhz.toFloat()).coerceIn(0f, 1f)
        } else 0f
}

data class ThermalZoneSample(
    val label: String,
    val celsius: Float
)

data class CpuThermalSnapshot(
    val totalCores: Int,
    val onlineCores: Int,
    val avgMhz: Int?,
    val peakMhz: Int?,
    val primaryGovernor: String?,
    val cores: List<CpuCoreSample>,
    val peakThermalC: Float?,
    val thermals: List<ThermalZoneSample>,
    val restrictedNote: String?
)

/**
 * Home Feature: Live read-only SoC CPU Frequency & Thermal Pulse.
 * Reads /sys/devices/system/cpu and /sys/class/thermal safely with SELinux fallbacks.
 */
object CpuThermalTelemetry {

    fun sampleLive(): CpuThermalSnapshot {
        val declaredCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val cpuRoot = File("/sys/devices/system/cpu")
        val indexedDirs = runCatching {
            cpuRoot.listFiles { f -> f.isDirectory && f.name.matches(Regex("cpu\\d+")) }
                ?.sortedBy { it.name.removePrefix("cpu").toIntOrNull() ?: 0 }
        }.getOrNull().orEmpty()

        val coreCount = maxOf(declaredCores, indexedDirs.size).coerceAtMost(16)
        val cores = mutableListOf<CpuCoreSample>()
        var freqReadable = false

        for (i in 0 until coreCount) {
            val dir = File(cpuRoot, "cpu$i")
            val online = readInt(File(dir, "online"))?.let { it != 0 } ?: true
            val curKhz = readInt(File(dir, "cpufreq/scaling_cur_freq"))
            val maxKhz = readInt(File(dir, "cpufreq/cpuinfo_max_freq"))
                ?: readInt(File(dir, "cpufreq/scaling_max_freq"))
            val gov = readText(File(dir, "cpufreq/scaling_governor"))
            if (curKhz != null || maxKhz != null) freqReadable = true
            cores += CpuCoreSample(
                coreIndex = i,
                online = online,
                curMhz = curKhz?.div(1000),
                maxMhz = maxKhz?.div(1000),
                governor = gov
            )
        }

        val thermals = mutableListOf<ThermalZoneSample>()
        val thermalRoot = File("/sys/class/thermal")
        val zoneDirs = runCatching {
            thermalRoot.listFiles { f -> f.isDirectory && f.name.startsWith("thermal_zone") }
                ?.sortedBy { it.name.removePrefix("thermal_zone").toIntOrNull() ?: 99 }
                ?.take(12)
        }.getOrNull().orEmpty()

        for (zone in zoneDirs) {
            val rawTemp = readInt(File(zone, "temp")) ?: continue
            val c = normalizeThermalCelsius(rawTemp) ?: continue
            val type = readText(File(zone, "type")) ?: zone.name
            thermals += ThermalZoneSample(label = type, celsius = c)
        }

        val curList = cores.mapNotNull { it.curMhz }
        val avgMhz = if (curList.isNotEmpty()) curList.average().toInt() else null
        val peakMhz = curList.maxOrNull()
        val gov = cores.firstNotNullOfOrNull { it.governor }
        val peakThermal = thermals.maxOfOrNull { it.celsius }

        val note = when {
            !freqReadable && thermals.isEmpty() ->
                "Sysfs cpufreq/thermal nodes are SELinux-restricted on this Android build (showing core online topology)."
            !freqReadable ->
                "Per-core clock nodes are SELinux-restricted; thermal readings remain live."
            thermals.isEmpty() ->
                "Thermal zone sysfs is restricted; live core clocks active."
            else -> null
        }

        return CpuThermalSnapshot(
            totalCores = coreCount,
            onlineCores = cores.count { it.online },
            avgMhz = avgMhz,
            peakMhz = peakMhz,
            primaryGovernor = gov,
            cores = cores,
            peakThermalC = peakThermal,
            thermals = thermals.sortedByDescending { it.celsius }.take(4),
            restrictedNote = note
        )
    }

    internal fun normalizeThermalCelsius(raw: Int): Float? {
        val c = when {
            raw in -20_000..150_000 && kotlin.math.abs(raw) >= 1000 -> raw / 1000f
            raw in -200..150 -> raw.toFloat()
            else -> return null
        }
        return if (c in -20f..135f) c else null
    }

    fun formatMhz(mhz: Int?): String = when {
        mhz == null -> "--"
        mhz >= 1000 -> String.format(Locale.US, "%.2f GHz", mhz / 1000f)
        else -> "$mhz MHz"
    }

    private fun readText(file: File): String? = runCatching {
        file.takeIf { it.canRead() }?.readText()?.trim()?.takeIf { it.isNotEmpty() }
    }.getOrNull()

    private fun readInt(file: File): Int? = readText(file)?.toIntOrNull()
}
