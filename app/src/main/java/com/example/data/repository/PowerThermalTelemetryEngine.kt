package com.example.data.repository

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.HardwarePropertiesManager
import java.io.File
import java.util.Locale
import kotlin.math.abs

/**
 * Snapshot of live battery power, charging state, voltage, current, wattage,
 * and multi-sensor thermal readings (CPU, GPU, and physical battery).
 * Works across Non-Root, Shizuku, ADB, and Root modes without throwing or cluttering UI with "N/A".
 */
data class PowerThermalSnapshot(
    val sampledAtMs: Long,
    val batteryPercent: Int? = null,
    val isCharging: Boolean = false,
    val isFull: Boolean = false,
    val isPluggedIn: Boolean = false,
    val plugType: String = "Battery",
    val chargingStatusLabel: String = "Discharging",
    val voltageMv: Int? = null,
    val currentMa: Double? = null,
    val wattageW: Double? = null,
    val batteryTempC: Float? = null,
    val cpuTempC: Float? = null,
    val gpuTempC: Float? = null,
    val cpuSource: String? = null,
    val gpuSource: String? = null
) {
    val voltageV: Double?
        get() = voltageMv?.let { it / 1000.0 }

    val hasAnyPowerDetail: Boolean
        get() = voltageV != null || currentMa != null || wattageW != null

    val hasAnyThermalDetail: Boolean
        get() = cpuTempC != null || gpuTempC != null || batteryTempC != null

    fun formatPowerLine(): String {
        val statusPrefix = when {
            isCharging || isPluggedIn -> "⚡ $chargingStatusLabel"
            else -> chargingStatusLabel
        }
        val parts = mutableListOf(statusPrefix)
        voltageV?.let { parts += String.format(Locale.US, "%.2fV", it) }
        if (currentMa != null && wattageW != null) {
            parts += String.format(
                Locale.US,
                "%s (%s)",
                PowerThermalTelemetryEngine.formatSignedCurrentMa(currentMa),
                PowerThermalTelemetryEngine.formatSignedWattage(wattageW)
            )
        } else if (currentMa != null) {
            parts += PowerThermalTelemetryEngine.formatSignedCurrentMa(currentMa)
        } else if (wattageW != null) {
            parts += PowerThermalTelemetryEngine.formatSignedWattage(wattageW)
        }
        return parts.joinToString(" | ")
    }
}

/**
 * Min/Max power and thermal delta summary captured during a benchmark run.
 */
data class BenchmarkTelemetrySummary(
    val startVoltageV: Double? = null,
    val minVoltageV: Double? = null,
    val endVoltageV: Double? = null,
    val startCpuTempC: Float? = null,
    val peakCpuTempC: Float? = null,
    val startGpuTempC: Float? = null,
    val peakGpuTempC: Float? = null,
    val startBatteryTempC: Float? = null,
    val peakBatteryTempC: Float? = null,
    val sampleCount: Int = 0
) {
    val voltageDropV: Double?
        get() = if (startVoltageV != null && minVoltageV != null) {
            minVoltageV - startVoltageV
        } else null

    val cpuRiseC: Float?
        get() = if (startCpuTempC != null && peakCpuTempC != null) {
            peakCpuTempC - startCpuTempC
        } else null

    val gpuRiseC: Float?
        get() = if (startGpuTempC != null && peakGpuTempC != null) {
            peakGpuTempC - startGpuTempC
        } else null

    val batteryRiseC: Float?
        get() = if (startBatteryTempC != null && peakBatteryTempC != null) {
            peakBatteryTempC - startBatteryTempC
        } else null

    fun formatVoltageDropLine(): String? {
        val start = startVoltageV ?: return null
        val min = minVoltageV ?: return null
        val delta = min - start
        return String.format(Locale.US, "Voltage Drop: %.2fV -> %.2fV (%+.2fV)", start, min, delta)
    }

    fun formatThermalRiseLine(): String? {
        val segs = mutableListOf<String>()
        cpuRiseC?.let { segs += String.format(Locale.US, "CPU %+.1f°C", it) }
        gpuRiseC?.let { segs += String.format(Locale.US, "GPU %+.1f°C", it) }
        batteryRiseC?.let { segs += String.format(Locale.US, "BAT %+.1f°C", it) }
        return if (segs.isEmpty()) null else "Thermal Rise: ${segs.joinToString(" | ")}"
    }

    val hasAnyMetric: Boolean
        get() = formatVoltageDropLine() != null || formatThermalRiseLine() != null
}

/**
 * Thread-safe accumulator tracking baseline, minimum voltage (Vdroop), and peak
 * CPU/GPU/Battery temperatures across a benchmark run.
 */
class BenchmarkTelemetryTracker(baseline: PowerThermalSnapshot) {
    private val lock = Any()
    private var startVoltageV: Double? = baseline.voltageV
    private var minVoltageV: Double? = baseline.voltageV
    private var endVoltageV: Double? = baseline.voltageV
    private var startCpuTempC: Float? = baseline.cpuTempC
    private var peakCpuTempC: Float? = baseline.cpuTempC
    private var startGpuTempC: Float? = baseline.gpuTempC
    private var peakGpuTempC: Float? = baseline.gpuTempC
    private var startBatteryTempC: Float? = baseline.batteryTempC
    private var peakBatteryTempC: Float? = baseline.batteryTempC
    private var sampleCount: Int = 1

    fun recordSample(sample: PowerThermalSnapshot) = synchronized(lock) {
        sampleCount++
        sample.voltageV?.let { v ->
            if (startVoltageV == null) startVoltageV = v
            minVoltageV = if (minVoltageV == null) v else minOf(minVoltageV!!, v)
            endVoltageV = v
        }
        sample.cpuTempC?.let { t ->
            if (startCpuTempC == null) startCpuTempC = t
            peakCpuTempC = if (peakCpuTempC == null) t else maxOf(peakCpuTempC!!, t)
        }
        sample.gpuTempC?.let { t ->
            if (startGpuTempC == null) startGpuTempC = t
            peakGpuTempC = if (peakGpuTempC == null) t else maxOf(peakGpuTempC!!, t)
        }
        sample.batteryTempC?.let { t ->
            if (startBatteryTempC == null) startBatteryTempC = t
            peakBatteryTempC = if (peakBatteryTempC == null) t else maxOf(peakBatteryTempC!!, t)
        }
    }

    fun snapshotSummary(): BenchmarkTelemetrySummary = synchronized(lock) {
        BenchmarkTelemetrySummary(
            startVoltageV = startVoltageV,
            minVoltageV = minVoltageV,
            endVoltageV = endVoltageV,
            startCpuTempC = startCpuTempC,
            peakCpuTempC = peakCpuTempC,
            startGpuTempC = startGpuTempC,
            peakGpuTempC = peakGpuTempC,
            startBatteryTempC = startBatteryTempC,
            peakBatteryTempC = peakBatteryTempC,
            sampleCount = sampleCount
        )
    }
}

/**
 * Shared Power, Charging, Voltage, Current, Wattage & Multi-Sensor Thermal telemetry provider.
 * Reuses [BatteryDiagnosticsEngine.normalizeVoltageMv] and supports Root/Shizuku/ADB shell
 * sysfs reading plus unprivileged [HardwarePropertiesManager] fallback.
 */
object PowerThermalTelemetryEngine {

    private const val THERMAL_SCAN_CMD =
        "for z in /sys/class/thermal/thermal_zone*; do " +
            "t=$(cat \"\$z/type\" 2>/dev/null); v=$(cat \"\$z/temp\" 2>/dev/null); " +
            "if [ -n \"\$t\" ] && [ -n \"\$v\" ]; then echo \"\$t|\$v\"; fi; done"

    private val GPU_KEYWORDS = listOf("gpu", "mali", "kgsl", "gpuss", "adreno")
    private val CPU_KEYWORDS = listOf("cpu", "mtktscpu", "soc", "tsens_tz_sensor")

    fun sample(
        context: Context,
        execPrivileged: ((String) -> String?)? = null
    ): PowerThermalSnapshot {
        val intent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager

        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val percent = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else null

        val statusInt = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val pluggedInt = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val isPluggedAc = (pluggedInt and BatteryManager.BATTERY_PLUGGED_AC) != 0
        val isPluggedUsb = (pluggedInt and BatteryManager.BATTERY_PLUGGED_USB) != 0
        val isPluggedWireless = (pluggedInt and BatteryManager.BATTERY_PLUGGED_WIRELESS) != 0
        val isPlugged = isPluggedAc || isPluggedUsb || isPluggedWireless
        val isFull = statusInt == BatteryManager.BATTERY_STATUS_FULL
        val isCharging = statusInt == BatteryManager.BATTERY_STATUS_CHARGING || (isFull && isPlugged)
        val plugType = when {
            isPluggedAc -> "AC"
            isPluggedUsb -> "USB"
            isPluggedWireless -> "Wireless"
            else -> "Battery"
        }
        val statusLabel = when {
            statusInt == BatteryManager.BATTERY_STATUS_CHARGING -> "Charging ($plugType)"
            isFull && isPlugged -> "Full ($plugType)"
            isPlugged -> "Plugged ($plugType)"
            else -> "Discharging"
        }

        val rawTemp = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        val batteryTempC = if (rawTemp != Int.MIN_VALUE) {
            (rawTemp / 10.0f).takeIf { it > 0f && it <= 130f }
        } else null

        val rawVoltage = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1) ?: -1
        val voltageMv = BatteryDiagnosticsEngine.normalizeVoltageMv(rawVoltage)

        val rawCurrent = runCatching { bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) }.getOrNull()
        val currentMa = normalizeCurrentMa(rawCurrent, isCharging = isCharging)
        val wattageW = computeWattageW(voltageMv, currentMa, isCharging = isCharging)

        // Multi-sensor thermal read: 1) direct sysfs, 2) optional privileged shell, 3) HardwarePropertiesManager
        var (cpuTemp, gpuTemp) = readThermalZonesDirect()
        var cpuSource: String? = if (cpuTemp != null) "sysfs" else null
        var gpuSource: String? = if (gpuTemp != null) "sysfs" else null

        if ((cpuTemp == null || gpuTemp == null) && execPrivileged != null) {
            val out = runCatching { execPrivileged(THERMAL_SCAN_CMD) }.getOrNull()
            if (!out.isNullOrBlank()) {
                val (pCpu, pGpu) = parseThermalPairsText(out)
                if (cpuTemp == null && pCpu != null) {
                    cpuTemp = pCpu
                    cpuSource = "shell sysfs"
                }
                if (gpuTemp == null && pGpu != null) {
                    gpuTemp = pGpu
                    gpuSource = "shell sysfs"
                }
            }
        }

        if (cpuTemp == null || gpuTemp == null) {
            val (hCpu, hGpu) = readHardwarePropertiesTemps(context)
            if (cpuTemp == null && hCpu != null) {
                cpuTemp = hCpu
                cpuSource = "HardwareProperties"
            }
            if (gpuTemp == null && hGpu != null) {
                gpuTemp = hGpu
                gpuSource = "HardwareProperties"
            }
        }

        return PowerThermalSnapshot(
            sampledAtMs = System.currentTimeMillis(),
            batteryPercent = percent,
            isCharging = isCharging,
            isFull = isFull,
            isPluggedIn = isPlugged,
            plugType = plugType,
            chargingStatusLabel = statusLabel,
            voltageMv = voltageMv,
            currentMa = currentMa,
            wattageW = wattageW,
            batteryTempC = batteryTempC,
            cpuTempC = cpuTemp,
            gpuTempC = gpuTemp,
            cpuSource = cpuSource,
            gpuSource = gpuSource
        )
    }

    /**
     * Normalizes OEM-inconsistent `BATTERY_PROPERTY_CURRENT_NOW` readings to signed milliamps (mA):
     * - Standard Android reports microamps (µA): `|raw| >= 25_000` -> divide by 1000.0
     * - Some OEMs report milliamps (mA) directly: `|raw| in 50..24_999` -> treat as mA
     * - Filters `0`, sentinel constants, and implausible outliers (`> 30_000 mA`).
     * - Aligns sign consistently: `+mA` while charging, `-mA` while discharging.
     */
    internal fun normalizeCurrentMa(rawValue: Int?, isCharging: Boolean): Double? {
        if (rawValue == null || rawValue == 0 || rawValue == Int.MIN_VALUE || rawValue == Int.MAX_VALUE) {
            return null
        }
        val absRaw = abs(rawValue.toLong())
        val magnitudeMa = when {
            absRaw in 25_000L..30_000_000L -> absRaw / 1000.0
            absRaw in 50L..24_999L -> absRaw.toDouble()
            else -> return null
        }
        if (magnitudeMa <= 0.0 || magnitudeMa > 30_000.0) return null
        return if (isCharging) magnitudeMa else -magnitudeMa
    }

    internal fun computeWattageW(voltageMv: Int?, currentMa: Double?, isCharging: Boolean): Double? {
        if (voltageMv == null || currentMa == null) return null
        val voltageV = voltageMv / 1000.0
        val currentA = abs(currentMa) / 1000.0
        val watts = voltageV * currentA
        if (watts.isNaN() || watts.isInfinite()) return null
        return if (isCharging) watts else -watts
    }

    internal fun normalizeZoneCelsius(raw: Int?): Float? {
        if (raw == null) return null
        val c = when {
            abs(raw) >= 1_000 -> raw / 1000.0f
            else -> raw.toFloat()
        }
        return if (c > 0f && c <= 130f) c else null
    }

    internal fun isGpuZoneType(type: String): Boolean {
        val low = type.lowercase(Locale.US)
        return GPU_KEYWORDS.any { low.contains(it) }
    }

    internal fun isCpuZoneType(type: String): Boolean {
        val low = type.lowercase(Locale.US)
        if (isGpuZoneType(low)) return false
        return CPU_KEYWORDS.any { low.contains(it) }
    }

    /**
     * Parses `type|rawTemp` lines from `/sys/class/thermal/thermal_zone*` and extracts
     * peak valid CPU and GPU readings (filtering `<= 0` or `> 130°C`).
     */
    internal fun parseThermalPairsText(output: String): Pair<Float?, Float?> {
        var cpuPeak: Float? = null
        var gpuPeak: Float? = null
        output.lineSequence().forEach { line ->
            val sep = line.indexOf('|')
            if (sep <= 0) return@forEach
            val type = line.substring(0, sep).trim()
            val raw = line.substring(sep + 1).trim().toIntOrNull()
            val tempC = normalizeZoneCelsius(raw) ?: return@forEach
            when {
                isGpuZoneType(type) -> gpuPeak = maxOrSet(gpuPeak, tempC)
                isCpuZoneType(type) -> cpuPeak = maxOrSet(cpuPeak, tempC)
            }
        }
        return cpuPeak to gpuPeak
    }

    private fun readThermalZonesDirect(): Pair<Float?, Float?> {
        val root = File("/sys/class/thermal")
        val zones = runCatching {
            root.listFiles { f -> f.isDirectory && f.name.startsWith("thermal_zone") }
        }.getOrNull() ?: return null to null

        var cpuPeak: Float? = null
        var gpuPeak: Float? = null
        for (zone in zones) {
            val type = runCatching { File(zone, "type").takeIf { it.canRead() }?.readText()?.trim() }.getOrNull()
                ?: continue
            val rawTemp = runCatching { File(zone, "temp").takeIf { it.canRead() }?.readText()?.trim()?.toIntOrNull() }
                .getOrNull()
            val tempC = normalizeZoneCelsius(rawTemp) ?: continue
            when {
                isGpuZoneType(type) -> gpuPeak = maxOrSet(gpuPeak, tempC)
                isCpuZoneType(type) -> cpuPeak = maxOrSet(cpuPeak, tempC)
            }
        }
        return cpuPeak to gpuPeak
    }

    private fun readHardwarePropertiesTemps(context: Context): Pair<Float?, Float?> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return null to null
        return runCatching {
            val hpm = context.getSystemService(Context.HARDWARE_PROPERTIES_SERVICE) as? HardwarePropertiesManager
                ?: return null to null
            val cpuArr = runCatching {
                hpm.getDeviceTemperatures(
                    HardwarePropertiesManager.DEVICE_TEMPERATURE_CPU,
                    HardwarePropertiesManager.TEMPERATURE_CURRENT
                )
            }.getOrNull()
            val gpuArr = runCatching {
                hpm.getDeviceTemperatures(
                    HardwarePropertiesManager.DEVICE_TEMPERATURE_GPU,
                    HardwarePropertiesManager.TEMPERATURE_CURRENT
                )
            }.getOrNull()
            val cpuMax = cpuArr?.filter { it > 0f && it <= 130f && !it.isNaN() }?.maxOrNull()
            val gpuMax = gpuArr?.filter { it > 0f && it <= 130f && !it.isNaN() }?.maxOrNull()
            cpuMax to gpuMax
        }.getOrDefault(null to null)
    }

    private fun maxOrSet(current: Float?, candidate: Float): Float =
        if (current == null || candidate > current) candidate else current

    fun formatSignedCurrentMa(currentMa: Double): String {
        val rounded = kotlin.math.round(currentMa).toLong()
        return String.format(Locale.US, "%+,d mA", rounded)
    }

    fun formatSignedWattage(wattageW: Double): String =
        String.format(Locale.US, "%+.1fW", wattageW)

    fun formatCompactTemp(tempC: Float?, decimals: Int = 0): String =
        if (tempC == null) "" else if (decimals > 0) {
            String.format(Locale.US, "%.${decimals}f°C", tempC)
        } else {
            String.format(Locale.US, "%.0f°C", tempC)
        }
}
