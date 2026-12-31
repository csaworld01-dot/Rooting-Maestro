package com.example.data.repository

import android.content.Context
import com.example.data.model.BatteryHistoryReport
import com.example.data.model.BatteryHistorySample
import com.example.data.model.ThermalHistoryReport
import com.example.data.model.ThermalHistorySample
import com.example.data.model.ThermalThrottleEvent

/**
 * Secret Lab 3: Battery History Lab.
 * Reuses [BatteryDiagnosticsEngine] with a bounded ring buffer and honest unavailable-metric reporting.
 */
object BatteryHistoryEngine {

    const val MAX_SAMPLES = 120

    fun captureSample(context: Context): BatteryHistorySample {
        val r = BatteryDiagnosticsEngine.inspect(context)
        return BatteryHistorySample(
            timestampMs = r.sampledAtMs,
            levelPercent = r.levelPercent,
            voltageMv = r.voltageMv,
            temperatureC = r.temperatureC,
            currentMa = r.currentNowMicroAmps?.let { it / 1000f },
            chargingState = r.chargingState,
            plugSource = r.plugSource,
            healthLabel = r.healthLabel
        )
    }

    fun appendAndSummarize(
        existing: List<BatteryHistorySample>,
        newSample: BatteryHistorySample,
        recording: Boolean,
        maxSamples: Int = MAX_SAMPLES
    ): BatteryHistoryReport {
        val bounded = (existing + newSample).takeLast(maxSamples.coerceAtLeast(1))
        val temps = bounded.mapNotNull { it.temperatureC }
        val volts = bounded.mapNotNull { it.voltageMv }
        val unavailable = buildList {
            if (newSample.levelPercent == null) add("Battery level %")
            if (newSample.voltageMv == null) add("Voltage (mV)")
            if (newSample.temperatureC == null) add("Temperature (°C)")
            if (newSample.currentMa == null) add("Current (mA)")
            if (newSample.healthLabel.startsWith("Unknown")) add("Battery health")
        }
        return BatteryHistoryReport(
            recording = recording,
            samples = bounded,
            minTempC = temps.minOrNull(),
            maxTempC = temps.maxOrNull(),
            avgTempC = if (temps.isNotEmpty()) temps.average().toFloat() else null,
            minVoltageMv = volts.minOrNull(),
            maxVoltageMv = volts.maxOrNull(),
            unavailableMetrics = unavailable
        )
    }
}

/**
 * Secret Lab 4: Thermal History Recorder.
 * Reuses [ThermalDiagnosticsEngine] read-only. Never modifies or disables thermal protections.
 */
object ThermalHistoryRecorderEngine {

    const val MAX_SAMPLES = 120
    const val MAX_EVENTS = 60
    const val ZONE_HOT_THRESHOLD_C = 75f
    const val BATTERY_HOT_THRESHOLD_C = 43f
    const val SPIKE_DELTA_C = 6f

    fun captureSample(context: Context): Pair<ThermalHistorySample, String?> {
        val r = ThermalDiagnosticsEngine.inspect(context)
        val code = labelToCode(r.osThermalStatusLabel)
        val sample = ThermalHistorySample(
            timestampMs = r.sampledAtMs,
            osThermalStatusLabel = r.osThermalStatusLabel,
            osThermalCode = code,
            peakZoneTempC = r.peakZoneTempC,
            batteryTempC = r.batteryTempC,
            zoneCount = r.zones.size
        )
        return sample to r.restrictionNote
    }

    fun appendAndDetectThrottling(
        existingSamples: List<ThermalHistorySample>,
        existingEvents: List<ThermalThrottleEvent>,
        newSample: ThermalHistorySample,
        recording: Boolean,
        note: String? = null,
        maxSamples: Int = MAX_SAMPLES
    ): ThermalHistoryReport {
        val prev = existingSamples.lastOrNull()
        val boundedSamples = (existingSamples + newSample).takeLast(maxSamples.coerceAtLeast(1))
        val newEvents = existingEvents.toMutableList()

        if (newSample.osThermalCode >= 3 && (prev == null || prev.osThermalCode < 3 || newSample.osThermalCode > prev.osThermalCode)) {
            newEvents += ThermalThrottleEvent(
                timestampMs = newSample.timestampMs,
                label = "OS Thermal ${newSample.osThermalStatusLabel}",
                detail = "Android PowerManager reported throttling-level thermal state (${newSample.osThermalCode}).",
                tempC = newSample.peakZoneTempC ?: newSample.batteryTempC
            )
        }
        val prevPeak = prev?.peakZoneTempC
        val curPeak = newSample.peakZoneTempC
        if (curPeak != null && curPeak >= ZONE_HOT_THRESHOLD_C && (prevPeak == null || prevPeak < ZONE_HOT_THRESHOLD_C)) {
            newEvents += ThermalThrottleEvent(
                timestampMs = newSample.timestampMs,
                label = "Peak Zone High",
                detail = "Thermal zone reached ${"%.1f".format(curPeak)}°C (>= ${ZONE_HOT_THRESHOLD_C.toInt()}°C).",
                tempC = curPeak
            )
        } else if (prevPeak != null && curPeak != null && (curPeak - prevPeak) >= SPIKE_DELTA_C) {
            newEvents += ThermalThrottleEvent(
                timestampMs = newSample.timestampMs,
                label = "Rapid Thermal Rise",
                detail = "Zone jumped +${"%.1f".format(curPeak - prevPeak)}°C between samples.",
                tempC = curPeak
            )
        }
        val prevBat = prev?.batteryTempC
        val curBat = newSample.batteryTempC
        if (curBat != null && curBat >= BATTERY_HOT_THRESHOLD_C && (prevBat == null || prevBat < BATTERY_HOT_THRESHOLD_C)) {
            newEvents += ThermalThrottleEvent(
                timestampMs = newSample.timestampMs,
                label = "Battery Warm Warning",
                detail = "Battery sensor reached ${"%.1f".format(curBat)}°C.",
                tempC = curBat
            )
        }

        val allTemps = boundedSamples.flatMap { listOfNotNull(it.peakZoneTempC, it.batteryTempC) }
        return ThermalHistoryReport(
            recording = recording,
            samples = boundedSamples,
            throttleEvents = newEvents.takeLast(MAX_EVENTS),
            peakRecordedC = allTemps.maxOrNull(),
            note = note
        )
    }

    internal fun labelToCode(label: String): Int = when {
        label.startsWith("Shutdown") -> 6
        label.startsWith("Emergency") -> 5
        label.startsWith("Critical") -> 4
        label.startsWith("Severe") -> 3
        label.startsWith("Moderate") -> 2
        label.startsWith("Light") -> 1
        label.startsWith("None") -> 0
        else -> -1
    }
}
