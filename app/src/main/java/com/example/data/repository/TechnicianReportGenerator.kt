package com.example.data.repository

import android.content.Context
import com.example.data.model.DeviceReadinessReport
import com.example.data.model.DiagnosticCheckStatus
import com.example.data.model.ExactFlashMatch
import com.example.data.model.RootEngine
import com.example.data.model.VerifiedShellSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ReportSection(
    val title: String,
    val status: DiagnosticCheckStatus,
    val privilegeUsed: String,
    val summary: String,
    val explanation: String,
    val details: List<Pair<String, String>>
)

data class UnifiedTechnicianReport(
    val generatedAtMs: Long,
    val deviceSummary: String,
    val androidSummary: String,
    val sessionBadge: String,
    val sections: List<ReportSection>
) {
    val passCount: Int get() = sections.count { it.status == DiagnosticCheckStatus.PASS }
    val warnCount: Int get() = sections.count { it.status == DiagnosticCheckStatus.WARN }
    val unavailableCount: Int
        get() = sections.count { it.status == DiagnosticCheckStatus.UNAVAILABLE || it.status == DiagnosticCheckStatus.RESTRICTED }

    fun toPlainText(redactSensitive: Boolean): String = buildString {
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US).format(Date(generatedAtMs))
        appendLine("====================================================")
        appendLine("  ROOTING MAESTRO — UNIFIED TECHNICIAN REPORT")
        appendLine("====================================================")
        appendLine("Generated: $stamp")
        appendLine("Device: $deviceSummary")
        appendLine("OS: $androidSummary")
        appendLine("Verified Shell Session: $sessionBadge")
        appendLine("Section Summary: $passCount PASS | $warnCount WARN | $unavailableCount UNAVAILABLE/RESTRICTED")
        appendLine("Privacy Redaction: ${if (redactSensitive) "ENABLED" else "OFF"}")
        appendLine("Note: UNAVAILABLE/RESTRICTED reflects Android/OEM limits, not necessarily hardware faults.")
        appendLine()
        sections.forEach { s ->
            appendLine("[${s.status.label}] ${s.title}")
            appendLine("  Access: ${s.privilegeUsed}")
            appendLine("  Summary: ${s.summary}")
            appendLine("  Why: ${s.explanation}")
            s.details.forEach { (k, v) ->
                val line = "    - $k: $v"
                appendLine(if (redactSensitive) LogAnalyzerEngine.redactSensitiveData(line) else line)
            }
            appendLine()
        }
    }
}

/**
 * Generates a unified read-only Device Health Report combining all diagnostic modules.
 * Exports safely to `Android/media/com.aistudio.rootingmaestro.xkmvqp/exports/` via [MaestroStorage].
 */
object TechnicianReportGenerator {

    suspend fun generate(
        context: Context,
        deviceReport: DeviceReadinessReport?,
        exactMatch: ExactFlashMatch?,
        selectedEngine: RootEngine,
        verifiedSession: VerifiedShellSession
    ): UnifiedTechnicianReport = withContext(Dispatchers.IO) {
        val health = DeviceHealthEngine.sample(context)
        val battery = BatteryDiagnosticsEngine.inspect(context)
        val cpuGpu = CpuGpuMonitorEngine.sample()
        val display = DisplayDiagnosticsEngine.inspect(context)
        val usb = UsbPeripheralDiagnosticsEngine.inspect(context)
        val thermal = ThermalDiagnosticsEngine.inspect(context)
        val sensors = SensorDiagnosticsEngine.inspectInventory(context)
        val wifi = WifiDiagnosticsEngine.inspect(context)
        val network = NetworkDiagnosticsEngine.runDiagnostics(context)
        val storage = StorageAnalyzerEngine.analyze(context)
        val compat = CompatibilityCheckerEngine.evaluate(deviceReport, exactMatch, selectedEngine)

        val sections = listOf(
            ReportSection(
                title = "System & Memory Health",
                status = if (health.lowMemory) DiagnosticCheckStatus.WARN else DiagnosticCheckStatus.PASS,
                privilegeUsed = "ActivityManager + StatFs (No root)",
                summary = "RAM ${health.usedRamMb}/${health.totalRamMb} MB used | Storage ${DeviceHealthEngine.formatBytes(health.availableStorageBytes)} free",
                explanation = if (health.lowMemory) "System currently flags low-memory pressure." else "Memory and data-partition capacity read normally.",
                details = listOf(
                    "Model" to "${health.manufacturer} ${health.deviceModel}",
                    "Kernel" to health.kernelVersion,
                    "Security Patch" to health.securityPatch,
                    "Uptime" to DeviceHealthEngine.formatUptime(health.uptimeMs)
                )
            ),
            ReportSection(
                title = "Battery Diagnostics",
                status = battery.overallStatus,
                privilegeUsed = battery.accessMethod,
                summary = "${battery.levelPercent?.let { "$it%" } ?: "N/A"} • ${battery.healthLabel} • ${battery.chargingState}",
                explanation = battery.statusExplanation,
                details = listOf(
                    "Temperature" to (battery.temperatureC?.let { String.format(Locale.US, "%.1f °C", it) } ?: "Unavailable"),
                    "Voltage" to (battery.voltageMv?.let { "$it mV" } ?: "Unavailable"),
                    "Current Now" to BatteryDiagnosticsEngine.formatMicroAmps(battery.currentNowMicroAmps),
                    "Power Save" to (battery.powerSaveMode?.toString() ?: "Unavailable")
                )
            ),
            ReportSection(
                title = "CPU & GPU Monitor",
                status = cpuGpu.overallStatus,
                privilegeUsed = cpuGpu.accessMethod,
                summary = "${cpuGpu.cpuSnapshot.onlineCores}/${cpuGpu.cpuSnapshot.totalCores} cores • GPU: ${cpuGpu.gpu.renderer ?: "Unavailable"}",
                explanation = cpuGpu.statusExplanation,
                details = listOf(
                    "SoC / Hardware" to cpuGpu.socLabel,
                    "ABIs" to cpuGpu.supportedAbis,
                    "Avg CPU Clock" to CpuThermalTelemetry.formatMhz(cpuGpu.cpuSnapshot.avgMhz),
                    "GLES Version" to (cpuGpu.gpu.glVersion ?: "Unavailable")
                )
            ),
            ReportSection(
                title = "Display Diagnostics",
                status = display.overallStatus,
                privilegeUsed = display.accessMethod,
                summary = "${display.widthPx}x${display.heightPx} @ ${String.format(Locale.US, "%.1f Hz", display.refreshRateHz)} (${display.densityDpi} dpi)",
                explanation = display.statusExplanation,
                details = listOf(
                    "HDR Types" to display.hdrSupportedTypes.ifEmpty { listOf("None reported") }.joinToString(", "),
                    "Wide Color" to (display.wideColorGamutSupported?.toString() ?: "Unavailable"),
                    "Rotation" to display.rotationLabel
                )
            ),
            ReportSection(
                title = "USB & Peripherals",
                status = usb.overallStatus,
                privilegeUsed = usb.accessMethod,
                summary = "USB Host=${usb.usbHostSupported} • ${usb.connectedUsbDevices.size} USB dev • ${usb.inputPeripherals.size} input • ${usb.audioRoutes.size} audio",
                explanation = usb.statusExplanation,
                details = listOf(
                    "Connected USB" to if (usb.connectedUsbDevices.isEmpty()) "None" else usb.connectedUsbDevices.joinToString { "${it.name} (${it.vendorIdHex}:${it.productIdHex})" },
                    "Accessories" to usb.connectedAccessoryCount.toString()
                )
            ),
            ReportSection(
                title = "Thermal Diagnostics",
                status = thermal.overallStatus,
                privilegeUsed = thermal.accessMethod,
                summary = "OS Thermal: ${thermal.osThermalStatusLabel}",
                explanation = thermal.statusExplanation,
                details = listOf(
                    "Battery Temp" to (thermal.batteryTempC?.let { String.format(Locale.US, "%.1f °C", it) } ?: "Unavailable"),
                    "Peak Sysfs Zone" to (thermal.peakZoneTempC?.let { String.format(Locale.US, "%.1f °C", it) } ?: "Restricted / N/A"),
                    "Headroom (10s)" to (thermal.thermalHeadroomForecast?.let { String.format(Locale.US, "%.2f", it) } ?: "Unavailable")
                )
            ),
            ReportSection(
                title = "Hardware Sensor Inventory",
                status = if (sensors.totalCount > 0) DiagnosticCheckStatus.PASS else DiagnosticCheckStatus.UNAVAILABLE,
                privilegeUsed = "SensorManager (Read-only; no root)",
                summary = "${sensors.totalCount} total sensors; ${sensors.coreSlots.count { it.available }}/${sensors.coreSlots.size} core sensors present",
                explanation = "Core availability reflects hardware reported by Android SensorManager.",
                details = sensors.coreSlots.map { it.keyName to if (it.available) "${it.sensorName}" else "Unsupported" }
            ),
            ReportSection(
                title = "Wi-Fi & Network Diagnostics",
                status = wifi.overallStatus,
                privilegeUsed = wifi.accessMethod,
                summary = "${network.connectionSummary} • ${wifi.bandAndChannel} • ${wifi.signalQualityLabel}",
                explanation = "${wifi.statusExplanation} ${network.diagnosticConclusion}",
                details = listOf(
                    "Wi-Fi Standard" to wifi.wifiStandardLabel,
                    "Link Speed" to (wifi.linkSpeedMbps?.let { "$it Mbps" } ?: "Unavailable"),
                    "DNS Servers" to network.dnsServers.ifEmpty { listOf("Unavailable") }.joinToString(", ")
                )
            ),
            ReportSection(
                title = "Storage Scope Summary",
                status = DiagnosticCheckStatus.INFO,
                privilegeUsed = "StatFs + Scoped Storage (Read-only)",
                summary = "${DeviceHealthEngine.formatBytes(storage.availableBytes)} free / ${DeviceHealthEngine.formatBytes(storage.totalBytes)} total",
                explanation = "Bounded read-only scan (${storage.scannedFiles} visible files, ${storage.symlinksSkipped} symlinks skipped).",
                details = storage.folders.take(4).map { it.label to it.accessStatus.label }
            ),
            ReportSection(
                title = "Root Compatibility Summary",
                status = DiagnosticCheckStatus.INFO,
                privilegeUsed = "Local device specs (Read-only)",
                summary = "Verified=${compat.verifiedCount}, Probable=${compat.probableCount}, Unknown=${compat.unknownCount}",
                explanation = "Model match alone never marks external images as verified.",
                details = listOf(
                    "Device" to compat.deviceSummary,
                    "Primary ABI" to compat.abiLabel,
                    "Kernel" to compat.kernelLabel
                )
            )
        )

        UnifiedTechnicianReport(
            generatedAtMs = System.currentTimeMillis(),
            deviceSummary = if (deviceReport != null) "${deviceReport.manufacturer} ${deviceReport.model} (${deviceReport.deviceCode})"
            else "${health.manufacturer} ${health.deviceModel}",
            androidSummary = "Android ${health.androidVersion} (API ${health.sdkInt})",
            sessionBadge = verifiedSession.displayBadge,
            sections = sections
        )
    }

    suspend fun exportReport(
        context: Context,
        report: UnifiedTechnicianReport,
        redactSensitive: Boolean,
        suPath: String?,
        shizukuReady: Boolean
    ): Result<String> = withContext(Dispatchers.IO) {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(report.generatedAtMs))
        MaestroStorage.writeTextWithPrivilegedFallback(
            context = context,
            subDir = MaestroStorage.SUB_EXPORTS,
            fileName = "maestro_technician_report_$stamp.txt",
            content = report.toPlainText(redactSensitive),
            suPath = suPath,
            shizukuReady = shizukuReady
        ).map { (path, warning) ->
            if (warning != null) "$path (WARNING: $warning)" else path
        }
    }
}
