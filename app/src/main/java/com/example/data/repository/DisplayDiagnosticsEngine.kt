package com.example.data.repository

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.util.DisplayMetrics
import android.view.Display
import android.view.Surface
import com.example.data.model.DiagnosticCheckStatus
import java.util.Locale

data class DisplayDiagnosticReport(
    val sampledAtMs: Long,
    val accessMethod: String,
    val overallStatus: DiagnosticCheckStatus,
    val statusExplanation: String,
    val displayName: String,
    val widthPx: Int,
    val heightPx: Int,
    val densityDpi: Int,
    val xdpi: Float,
    val ydpi: Float,
    val refreshRateHz: Float,
    val supportedModesSummary: List<String>,
    val rotationLabel: String,
    val hdrSupportedTypes: List<String>,
    val wideColorGamutSupported: Boolean?,
    val aspectRatioLabel: String,
    val notes: List<String>
)

/**
 * Read-only Display Diagnostics using [DisplayManager] (API 24–37 safe).
 */
object DisplayDiagnosticsEngine {

    fun inspect(context: Context): DisplayDiagnosticReport {
        val dm = context.getSystemService(DisplayManager::class.java)
        val display = dm?.getDisplay(Display.DEFAULT_DISPLAY)
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        if (display != null) {
            display.getRealMetrics(metrics)
        } else {
            metrics.setTo(context.resources.displayMetrics)
        }

        val w = metrics.widthPixels
        val h = metrics.heightPixels
        val refresh = display?.refreshRate ?: 0f
        val modes = runCatching {
            display?.supportedModes?.map { m ->
                String.format(Locale.US, "%dx%d @ %.1f Hz", m.physicalWidth, m.physicalHeight, m.refreshRate)
            }.orEmpty().distinct()
        }.getOrDefault(emptyList())

        val rotation = when (display?.rotation ?: Surface.ROTATION_0) {
            Surface.ROTATION_90 -> "90° (Landscape)"
            Surface.ROTATION_180 -> "180° (Reverse Portrait)"
            Surface.ROTATION_270 -> "270° (Reverse Landscape)"
            else -> "0° (Portrait)"
        }

        val hdrTypes = runCatching {
            @Suppress("DEPRECATION")
            val arr = display?.hdrCapabilities?.supportedHdrTypes ?: IntArray(0)
            arr.map { formatHdrType(it) }.distinct()
        }.getOrDefault(emptyList())

        val wideColor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { display?.isWideColorGamut }.getOrNull()
        } else null

        val notes = mutableListOf<String>()
        if (hdrTypes.isEmpty()) {
            notes += "No HDR modes reported by Display.hdrCapabilities (standard SDR panel or API limitation)."
        }
        if (wideColor == null) {
            notes += "Wide-color gamut detection requires Android 8.0+ (API 26)."
        }

        val status = if (w > 0 && h > 0) DiagnosticCheckStatus.PASS else DiagnosticCheckStatus.UNAVAILABLE
        val explanation = if (status == DiagnosticCheckStatus.PASS) {
            "Display metrics read successfully. Use the interactive solid-color tester to inspect dead pixels or tint uniformity."
        } else {
            "Display metrics were unavailable."
        }

        return DisplayDiagnosticReport(
            sampledAtMs = System.currentTimeMillis(),
            accessMethod = "Standard DisplayManager API (Read-only; no root required)",
            overallStatus = status,
            statusExplanation = explanation,
            displayName = display?.name ?: "Default Display",
            widthPx = w,
            heightPx = h,
            densityDpi = metrics.densityDpi,
            xdpi = metrics.xdpi,
            ydpi = metrics.ydpi,
            refreshRateHz = refresh,
            supportedModesSummary = modes,
            rotationLabel = rotation,
            hdrSupportedTypes = hdrTypes,
            wideColorGamutSupported = wideColor,
            aspectRatioLabel = formatAspectRatio(w, h),
            notes = notes
        )
    }

    internal fun formatAspectRatio(w: Int, h: Int): String {
        if (w <= 0 || h <= 0) return "Unavailable"
        val longSide = maxOf(w, h).toDouble()
        val shortSide = minOf(w, h).toDouble()
        return String.format(Locale.US, "%.2f:1", longSide / shortSide)
    }

    private fun formatHdrType(type: Int): String = when (type) {
        Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION -> "Dolby Vision"
        Display.HdrCapabilities.HDR_TYPE_HDR10 -> "HDR10"
        Display.HdrCapabilities.HDR_TYPE_HLG -> "HLG"
        Display.HdrCapabilities.HDR_TYPE_HDR10_PLUS -> "HDR10+"
        else -> "HDR Type $type"
    }
}
