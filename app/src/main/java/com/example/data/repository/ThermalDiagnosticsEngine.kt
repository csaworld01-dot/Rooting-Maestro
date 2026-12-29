package com.example.data.repository

import android.content.Context
import android.os.Build
import android.os.PowerManager
import com.example.data.model.DiagnosticCheckStatus
import java.util.Locale

data class ThermalDiagnosticReport(
    val sampledAtMs: Long,
    val accessMethod: String,
    val overallStatus: DiagnosticCheckStatus,
    val statusExplanation: String,
    val osThermalStatusLabel: String,
    val osThermalStatusSupported: Boolean,
    val thermalHeadroomForecast: Float?,
    val batteryTempC: Float?,
    val peakZoneTempC: Float?,
    val zones: List<ThermalZoneSample>,
    val restrictionNote: String?
)

/**
 * Read-only Thermal Diagnostics reusing [CpuThermalTelemetry] and [BatteryDiagnosticsEngine],
 * enhanced with API 29+ [PowerManager.getCurrentThermalStatus] and API 30+ [PowerManager.getThermalHeadroom].
 */
object ThermalDiagnosticsEngine {

    fun inspect(context: Context): ThermalDiagnosticReport {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val cpuThermal = CpuThermalTelemetry.sampleLive()
        val battery = BatteryDiagnosticsEngine.inspect(context)

        val (osThermalLabel, osThermalSupported, thermalCode) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && pm != null) {
            val code = runCatching { pm.currentThermalStatus }.getOrDefault(-1)
            Triple(formatThermalStatus(code), code >= 0, code)
        } else {
            Triple("Unavailable (requires Android 10+ / API 29)", false, -1)
        }

        val headroom = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && pm != null) {
            runCatching { pm.getThermalHeadroom(10) }.getOrNull()?.takeIf { !it.isNaN() && it > 0f }
        } else null

        val (status, explanation) = evaluateThermalState(
            thermalCode = thermalCode,
            peakZoneC = cpuThermal.peakThermalC,
            batteryTempC = battery.temperatureC,
            hasAnyData = osThermalSupported || cpuThermal.thermals.isNotEmpty() || battery.temperatureC != null
        )

        return ThermalDiagnosticReport(
            sampledAtMs = System.currentTimeMillis(),
            accessMethod = "PowerManager Thermal API (API 29+/30+) + BatteryManager + read-only /sys/class/thermal",
            overallStatus = status,
            statusExplanation = explanation,
            osThermalStatusLabel = osThermalLabel,
            osThermalStatusSupported = osThermalSupported,
            thermalHeadroomForecast = headroom,
            batteryTempC = battery.temperatureC,
            peakZoneTempC = cpuThermal.peakThermalC,
            zones = cpuThermal.thermals,
            restrictionNote = cpuThermal.restrictedNote
        )
    }

    internal fun formatThermalStatus(code: Int): String = when (code) {
        PowerManager.THERMAL_STATUS_NONE -> "None (Nominal)"
        PowerManager.THERMAL_STATUS_LIGHT -> "Light"
        PowerManager.THERMAL_STATUS_MODERATE -> "Moderate"
        PowerManager.THERMAL_STATUS_SEVERE -> "Severe (Throttling likely)"
        PowerManager.THERMAL_STATUS_CRITICAL -> "Critical"
        PowerManager.THERMAL_STATUS_EMERGENCY -> "Emergency"
        PowerManager.THERMAL_STATUS_SHUTDOWN -> "Shutdown"
        else -> "Unavailable"
    }

    internal fun evaluateThermalState(
        thermalCode: Int,
        peakZoneC: Float?,
        batteryTempC: Float?,
        hasAnyData: Boolean
    ): Pair<DiagnosticCheckStatus, String> = when {
        thermalCode >= PowerManager.THERMAL_STATUS_SEVERE ->
            DiagnosticCheckStatus.WARN to "Android reports '${formatThermalStatus(thermalCode)}'. Expect performance throttling; let the device cool down."
        peakZoneC != null && peakZoneC >= 80f ->
            DiagnosticCheckStatus.WARN to String.format(Locale.US, "Peak thermal zone is hot (%.1f °C).", peakZoneC)
        batteryTempC != null && batteryTempC >= 45f ->
            DiagnosticCheckStatus.WARN to String.format(Locale.US, "Battery sensor reports %.1f °C (elevated).", batteryTempC)
        !hasAnyData ->
            DiagnosticCheckStatus.RESTRICTED to "Thermal APIs and sysfs zones are restricted or unavailable on this Android build."
        thermalCode in PowerManager.THERMAL_STATUS_LIGHT..PowerManager.THERMAL_STATUS_MODERATE ->
            DiagnosticCheckStatus.INFO to "Device reports '${formatThermalStatus(thermalCode)}' thermal load (normal under heavy tasks)."
        else ->
            DiagnosticCheckStatus.PASS to "Available thermal readings are within nominal operating range."
    }
}
