package com.example.data.repository

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import com.example.data.model.DiagnosticCheckStatus
import java.util.Locale

data class BatteryDiagnosticReport(
    val sampledAtMs: Long,
    val accessMethod: String,
    val overallStatus: DiagnosticCheckStatus,
    val statusExplanation: String,
    val levelPercent: Int?,
    val healthLabel: String,
    val chargingState: String,
    val plugSource: String,
    val temperatureC: Float?,
    val voltageMv: Int?,
    val technology: String?,
    val currentNowMicroAmps: Int?,
    val currentAverageMicroAmps: Int?,
    val chargeCounterMicroAh: Int?,
    val energyCounterNwh: Long?,
    val powerSaveMode: Boolean?,
    val cycleCountHint: Int?,
    val notes: List<String>
)

/**
 * Read-only Battery Diagnostics reusing [DeviceHealthEngine.formatChargingState]
 * and official [BatteryManager] sticky broadcast + property APIs (API 24–37 safe).
 * Never treats unsupported battery counters as hardware faults.
 */
object BatteryDiagnosticsEngine {

    fun inspect(context: Context): BatteryDiagnosticReport {
        val intent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager

        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val percent = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else null
        val statusInt = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val pluggedInt = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val healthInt = intent?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)
            ?: BatteryManager.BATTERY_HEALTH_UNKNOWN
        val rawTemp = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        val tempC = if (rawTemp != Int.MIN_VALUE && rawTemp in -200..1200) rawTemp / 10f else null
        val rawVoltage = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1) ?: -1
        val voltageMv = normalizeVoltageMv(rawVoltage)
        val tech = intent?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY)?.takeIf { it.isNotBlank() }

        val rawCurrentNow = readRawIntProp(bm, BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        val currentNow = normalizeCurrentMicroAmps(rawCurrentNow)
        val rawCurrentAvg = readRawIntProp(bm, BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE)
        val currentAvg = normalizeCurrentMicroAmps(rawCurrentAvg)
        val chargeCounter = readRawIntProp(bm, BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
            ?.takeIf { it > 0 }
        val energyCounter = runCatching {
            bm?.getLongProperty(BatteryManager.BATTERY_PROPERTY_ENERGY_COUNTER)
        }.getOrNull()?.takeIf { it != Long.MIN_VALUE && it > 0L }

        val cycleCount = if (Build.VERSION.SDK_INT >= 34 && intent != null) {
            intent.getIntExtra("android.os.extra.CYCLE_COUNT", -1).takeIf { it >= 0 }
        } else null

        val powerSave = runCatching { pm?.isPowerSaveMode }.getOrNull()

        val notes = mutableListOf<String>()
        if (voltageMv == null) {
            notes += if (rawVoltage > 0) {
                "Raw voltage reading ($rawVoltage) is outside realistic smartphone battery bounds (1000–15000 mV) and was hidden as Unavailable."
            } else {
                "Battery voltage was not reported by this device/firmware."
            }
        }
        if (currentNow == null) {
            notes += if (rawCurrentNow != null && rawCurrentNow != 0 && rawCurrentNow != Int.MIN_VALUE) {
                "Instantaneous current reading appears invalid/implausible for a running device and was marked Unavailable."
            } else {
                "Instantaneous current (CURRENT_NOW) is not reported by this device firmware — this is a platform limitation, not a battery fault."
            }
        }
        if (chargeCounter == null) {
            notes += "Coulomb charge counter is unavailable or unsupported by this OEM."
        }
        if (cycleCount == null) {
            notes += "Battery cycle count extra requires Android 14+ (API 34) and OEM support."
        }

        val (status, explanation) = evaluateStatus(healthInt, tempC, percent)
        return BatteryDiagnosticReport(
            sampledAtMs = System.currentTimeMillis(),
            accessMethod = "Standard BatteryManager + PowerManager API (Read-only; no root required)",
            overallStatus = status,
            statusExplanation = explanation,
            levelPercent = percent,
            healthLabel = formatHealth(healthInt),
            chargingState = DeviceHealthEngine.formatChargingState(statusInt, pluggedInt),
            plugSource = formatPlugSource(pluggedInt),
            temperatureC = tempC,
            voltageMv = voltageMv,
            technology = tech,
            currentNowMicroAmps = currentNow,
            currentAverageMicroAmps = currentAvg,
            chargeCounterMicroAh = chargeCounter,
            energyCounterNwh = energyCounter,
            powerSaveMode = powerSave,
            cycleCountHint = cycleCount,
            notes = notes
        )
    }

    internal fun formatHealth(health: Int): String = when (health) {
        BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
        BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheat"
        BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"
        BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over Voltage"
        BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> "Unspecified Failure"
        BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
        else -> "Unknown / Unavailable"
    }

    internal fun formatPlugSource(plugged: Int): String = when (plugged) {
        BatteryManager.BATTERY_PLUGGED_AC -> "AC Adapter"
        BatteryManager.BATTERY_PLUGGED_USB -> "USB"
        BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"
        else -> "On Battery"
    }

    /**
     * Filters bogus battery voltage readings (e.g., 3 mV stub readings on some devices/ROMs).
     * Handles standard millivolts (1000..15000 mV) and microvolts (1_000_000..15_000_000 µV).
     */
    internal fun normalizeVoltageMv(rawVoltage: Int?): Int? {
        if (rawVoltage == null || rawVoltage <= 0) return null
        return when {
            rawVoltage in 1_000..15_000 -> rawVoltage
            rawVoltage in 1_000_000..15_000_000 -> rawVoltage / 1_000
            else -> null
        }
    }

    /**
     * Filters physically implausible CURRENT_NOW/CURRENT_AVERAGE readings (e.g. 0.2 mA stub values
     * or integer sentinel constants). Valid range: 1 mA .. 30 A (1_000 .. 30_000_000 µA).
     */
    internal fun normalizeCurrentMicroAmps(rawUa: Int?): Int? {
        if (rawUa == null || rawUa == 0 || rawUa == Int.MIN_VALUE || rawUa == Int.MAX_VALUE) return null
        val absUa = kotlin.math.abs(rawUa.toLong())
        return if (absUa in 1_000L..30_000_000L) rawUa else null
    }

    internal fun evaluateStatus(
        health: Int,
        tempC: Float?,
        percent: Int?
    ): Pair<DiagnosticCheckStatus, String> {
        val healthText = formatHealth(health)
        return when {
            health == BatteryManager.BATTERY_HEALTH_DEAD ||
                health == BatteryManager.BATTERY_HEALTH_OVERHEAT ||
                health == BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE ||
                health == BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE ->
                DiagnosticCheckStatus.WARN to "Health: $healthText. Inspect charging hardware and let the device cool if warm."
            tempC != null && tempC >= 45f ->
                DiagnosticCheckStatus.WARN to String.format(Locale.US, "Health: %s — Battery temperature is elevated (%.1f °C).", healthText, tempC)
            percent == null && health == BatteryManager.BATTERY_HEALTH_UNKNOWN ->
                DiagnosticCheckStatus.UNAVAILABLE to "Battery telemetry was not exposed by this device/emulator."
            percent != null && percent <= 5 ->
                DiagnosticCheckStatus.WARN to "Health: $healthText - Charge Low, please plug in ($percent%)."
            percent != null && percent <= 15 ->
                DiagnosticCheckStatus.INFO to "Health: $healthText - Charge Low, please plug in ($percent%)."
            tempC != null && tempC >= 40f ->
                DiagnosticCheckStatus.INFO to String.format(Locale.US, "Health: %s — Battery is mildly warm (%.1f °C), common during fast charging or heavy load.", healthText, tempC)
            else ->
                DiagnosticCheckStatus.PASS to "Health: $healthText — Battery telemetry appears within nominal operating bounds."
        }
    }

    internal fun formatMicroAmps(ua: Int?): String {
        if (ua == null) return "Unavailable"
        return String.format(Locale.US, "%.1f mA", ua / 1000.0)
    }

    private fun readRawIntProp(bm: BatteryManager?, propId: Int): Int? = runCatching {
        bm?.getIntProperty(propId)
    }.getOrNull()
}
