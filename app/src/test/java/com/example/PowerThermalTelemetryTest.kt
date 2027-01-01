package com.example

import com.example.data.repository.BenchmarkRunRecord
import com.example.data.repository.BenchmarkTelemetrySummary
import com.example.data.repository.BenchmarkTelemetryTracker
import com.example.data.repository.BenchmarkTestResult
import com.example.data.repository.GameHudOverlayController
import com.example.data.repository.MeasurementKind
import com.example.data.repository.PowerThermalSnapshot
import com.example.data.repository.PowerThermalTelemetryEngine
import com.example.data.repository.TechnicianBenchmarksEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PowerThermalTelemetryTest {

    @Test
    fun normalizeCurrentMa_handlesMicroampsAndMilliampsAndSignAlignment() {
        // Standard Android microamps (positive or negative raw from OEM)
        assertEquals(1500.0, PowerThermalTelemetryEngine.normalizeCurrentMa(1_500_000, isCharging = true)!!, 0.01)
        assertEquals(1500.0, PowerThermalTelemetryEngine.normalizeCurrentMa(-1_500_000, isCharging = true)!!, 0.01)
        assertEquals(-820.0, PowerThermalTelemetryEngine.normalizeCurrentMa(820_000, isCharging = false)!!, 0.01)

        // OEM milliamps directly
        assertEquals(2100.0, PowerThermalTelemetryEngine.normalizeCurrentMa(2_100, isCharging = true)!!, 0.01)
        assertEquals(-650.0, PowerThermalTelemetryEngine.normalizeCurrentMa(-650, isCharging = false)!!, 0.01)

        // Reject zeros, sentinels, and implausible outliers
        assertNull(PowerThermalTelemetryEngine.normalizeCurrentMa(null, isCharging = false))
        assertNull(PowerThermalTelemetryEngine.normalizeCurrentMa(0, isCharging = true))
        assertNull(PowerThermalTelemetryEngine.normalizeCurrentMa(Int.MIN_VALUE, isCharging = false))
        assertNull(PowerThermalTelemetryEngine.normalizeCurrentMa(Int.MAX_VALUE, isCharging = true))
        assertNull(PowerThermalTelemetryEngine.normalizeCurrentMa(10, isCharging = false))
        assertNull(PowerThermalTelemetryEngine.normalizeCurrentMa(50_000_000, isCharging = true))
    }

    @Test
    fun computeWattageW_signsPositiveOnChargeAndNegativeOnDischarge() {
        // 4.0V * 2.0A = +8.0W charging
        assertEquals(8.0, PowerThermalTelemetryEngine.computeWattageW(4000, 2000.0, isCharging = true)!!, 0.01)
        // 3.85V * 0.5A = -1.925W discharging
        assertEquals(-1.925, PowerThermalTelemetryEngine.computeWattageW(3850, -500.0, isCharging = false)!!, 0.01)
        assertNull(PowerThermalTelemetryEngine.computeWattageW(null, 500.0, isCharging = true))
        assertNull(PowerThermalTelemetryEngine.computeWattageW(3850, null, isCharging = false))
    }

    @Test
    fun parseThermalPairsText_matchesCpuGpuAndFiltersInvalidRanges() {
        val raw = """
            cpu-0-0-usr|62500
            mtktscpu|67
            gpuss-0-usr|54200
            mali-gpu|58100
            bogus-cold-cpu|-40000
            bogus-zero-gpu|0
            bogus-hot-cpu|155000
            battery|34200
            skin-temp|39000
        """.trimIndent()

        val (cpu, gpu) = PowerThermalTelemetryEngine.parseThermalPairsText(raw)
        assertEquals(67.0f, cpu!!, 0.01f)
        assertEquals(58.1f, gpu!!, 0.01f)

        assertNull(PowerThermalTelemetryEngine.normalizeZoneCelsius(0))
        assertNull(PowerThermalTelemetryEngine.normalizeZoneCelsius(-5000))
        assertNull(PowerThermalTelemetryEngine.normalizeZoneCelsius(131_000))
        assertEquals(42.5f, PowerThermalTelemetryEngine.normalizeZoneCelsius(42_500)!!, 0.01f)
        assertEquals(42.0f, PowerThermalTelemetryEngine.normalizeZoneCelsius(42)!!, 0.01f)
    }

    @Test
    fun benchmarkTelemetryTracker_tracksVdroopAndPeakThermalRise() {
        val baseline = PowerThermalSnapshot(
            sampledAtMs = 1_000L,
            voltageMv = 3880,
            cpuTempC = 40.0f,
            gpuTempC = 38.0f,
            batteryTempC = 32.0f
        )
        val tracker = BenchmarkTelemetryTracker(baseline)
        tracker.recordSample(
            PowerThermalSnapshot(
                sampledAtMs = 2_000L,
                voltageMv = 3620,
                cpuTempC = 49.4f,
                gpuTempC = 45.1f,
                batteryTempC = 34.3f
            )
        )
        tracker.recordSample(
            PowerThermalSnapshot(
                sampledAtMs = 3_000L,
                voltageMv = 3740,
                cpuTempC = 47.0f,
                gpuTempC = 43.0f,
                batteryTempC = 34.0f
            )
        )

        val summary = tracker.snapshotSummary()
        assertEquals(3, summary.sampleCount)
        assertEquals(3.88, summary.startVoltageV!!, 0.001)
        assertEquals(3.62, summary.minVoltageV!!, 0.001)
        assertEquals(-0.26, summary.voltageDropV!!, 0.001)
        assertEquals(9.4f, summary.cpuRiseC!!, 0.05f)
        assertEquals(7.1f, summary.gpuRiseC!!, 0.05f)
        assertEquals(2.3f, summary.batteryRiseC!!, 0.05f)

        val vLine = summary.formatVoltageDropLine()!!
        val tLine = summary.formatThermalRiseLine()!!
        assertEquals("Voltage Drop: 3.88V -> 3.62V (-0.26V)", vLine)
        assertEquals("Thermal Rise: CPU +9.4°C | GPU +7.1°C | BAT +2.3°C", tLine)
    }

    @Test
    fun formatHudLine_showsChargingBoltAndOmitsUnavailableCpuGpuWithoutNaClutter() {
        val fullLine = GameHudOverlayController.formatHudLine(
            tierShortLabel = "ROOT",
            fpsEstimate = 60,
            ramText = "3.4/8.0G",
            cpuTempC = 54.2f,
            gpuTempC = 48.9f,
            batteryTempC = 35.4f,
            batteryPercent = 82,
            isChargingOrPlugged = true
        )
        assertTrue(fullLine.contains("ROOT"))
        assertTrue(fullLine.contains("60fps*"))
        assertTrue(fullLine.contains("CPU 54°C"))
        assertTrue(fullLine.contains("GPU 49°C"))
        assertTrue(fullLine.contains("BAT 35.4°C"))
        assertTrue(fullLine.contains("⚡82%"))
        assertFalse(fullLine.contains("N/A"))

        val unprivLine = GameHudOverlayController.formatHudLine(
            tierShortLabel = "NO-ROOT",
            fpsEstimate = null,
            ramText = "4.0/8.0G",
            cpuTempC = null,
            gpuTempC = null,
            batteryTempC = 33.1f,
            batteryPercent = 65,
            isChargingOrPlugged = false
        )
        assertFalse(unprivLine.contains("CPU"))
        assertFalse(unprivLine.contains("GPU"))
        assertFalse(unprivLine.contains("N/A"))
        assertFalse(unprivLine.contains("⚡"))
        assertTrue(unprivLine.contains("BAT 33.1°C"))
        assertTrue(unprivLine.contains("65%"))
    }

    @Test
    fun benchmarksHistoryJson_roundTripsTelemetrySummaryAndHandlesLegacyRecords() {
        val recordWithTelemetry = BenchmarkRunRecord(
            id = "run_1",
            timestampMs = 1_700_000_000_000L,
            modeLabel = "Root Mode (uid=0)",
            conditionSignature = "v1|test",
            deviceLabel = "Pixel 8",
            androidVersion = "14",
            sdkInt = 34,
            kernelVersion = "5.15",
            primaryAbi = "arm64-v8a",
            cpuCores = 8,
            totalRamMb = 8192L,
            overallScore = 1234,
            overallKind = MeasurementKind.ESTIMATED,
            methodologyNote = "Test note",
            tests = listOf(
                BenchmarkTestResult(
                    id = "t1",
                    name = "CPU SC",
                    category = "CPU",
                    score = 100.0,
                    unit = "ops/ms",
                    durationMs = 250L,
                    measurementKind = MeasurementKind.DIRECTLY_MEASURED,
                    notes = "ok"
                )
            ),
            telemetrySummary = BenchmarkTelemetrySummary(
                startVoltageV = 3.92,
                minVoltageV = 3.71,
                endVoltageV = 3.80,
                startCpuTempC = 39.0f,
                peakCpuTempC = 47.5f,
                startGpuTempC = 36.5f,
                peakGpuTempC = 42.0f,
                startBatteryTempC = 31.0f,
                peakBatteryTempC = 32.8f,
                sampleCount = 6
            )
        )

        val encoded = TechnicianBenchmarksEngine.encodeHistoryJson(listOf(recordWithTelemetry))
        val decoded = TechnicianBenchmarksEngine.decodeHistoryJson(encoded)
        assertEquals(1, decoded.size)
        val ts = decoded.first().telemetrySummary
        assertNotNull(ts)
        assertEquals(3.92, ts!!.startVoltageV!!, 0.001)
        assertEquals(3.71, ts.minVoltageV!!, 0.001)
        assertEquals(47.5f, ts.peakCpuTempC!!, 0.05f)
        assertEquals(42.0f, ts.peakGpuTempC!!, 0.05f)
        assertEquals(32.8f, ts.peakBatteryTempC!!, 0.05f)
        assertEquals(6, ts.sampleCount)

        // Legacy record without telemetrySummary decodes cleanly
        val legacyEncoded = encoded.replace(Regex(",\"telemetrySummary\":\\{[^}]+\\}"), "")
        val legacyDecoded = TechnicianBenchmarksEngine.decodeHistoryJson(legacyEncoded)
        assertEquals(1, legacyDecoded.size)
        assertNull(legacyDecoded.first().telemetrySummary)
    }

    @Test
    fun powerLine_showsChargingPlugTypeVoltageCurrentAndWattage() {
        val snap = PowerThermalSnapshot(
            sampledAtMs = 1_000L,
            batteryPercent = 55,
            isCharging = true,
            isPluggedIn = true,
            plugType = "AC",
            chargingStatusLabel = "Charging (AC)",
            voltageMv = 4100,
            currentMa = 2000.0,
            wattageW = 8.2
        )
        assertEquals("⚡ Charging (AC) | 4.10V | +2,000 mA (+8.2W)", snap.formatPowerLine())
    }
}
