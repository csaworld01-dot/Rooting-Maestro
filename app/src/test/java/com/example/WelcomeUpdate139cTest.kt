package com.example

import android.os.BatteryManager
import com.example.data.model.DiagnosticCheckStatus
import com.example.data.model.TechnicianSection
import com.example.data.model.UserRole
import com.example.data.repository.BatteryDiagnosticsEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WelcomeUpdate139cTest {

    @Test
    fun batteryVoltageNormalization_rejectsBogusAndConvertsMicrovolts() {
        assertNull(BatteryDiagnosticsEngine.normalizeVoltageMv(null))
        assertNull(BatteryDiagnosticsEngine.normalizeVoltageMv(0))
        assertNull(BatteryDiagnosticsEngine.normalizeVoltageMv(-1))
        assertNull(BatteryDiagnosticsEngine.normalizeVoltageMv(3))
        assertNull(BatteryDiagnosticsEngine.normalizeVoltageMv(500))
        assertNull(BatteryDiagnosticsEngine.normalizeVoltageMv(20_000))

        assertEquals(3850, BatteryDiagnosticsEngine.normalizeVoltageMv(3850))
        assertEquals(4200, BatteryDiagnosticsEngine.normalizeVoltageMv(4200))
        assertEquals(4150, BatteryDiagnosticsEngine.normalizeVoltageMv(4_150_000))
    }

    @Test
    fun batteryCurrentNormalization_rejectsSentinelsAndTinyStubs() {
        assertNull(BatteryDiagnosticsEngine.normalizeCurrentMicroAmps(null))
        assertNull(BatteryDiagnosticsEngine.normalizeCurrentMicroAmps(0))
        assertNull(BatteryDiagnosticsEngine.normalizeCurrentMicroAmps(200))
        assertNull(BatteryDiagnosticsEngine.normalizeCurrentMicroAmps(-500))
        assertNull(BatteryDiagnosticsEngine.normalizeCurrentMicroAmps(Int.MIN_VALUE))
        assertNull(BatteryDiagnosticsEngine.normalizeCurrentMicroAmps(Int.MAX_VALUE))
        assertNull(BatteryDiagnosticsEngine.normalizeCurrentMicroAmps(50_000_000))

        assertEquals(-450_000, BatteryDiagnosticsEngine.normalizeCurrentMicroAmps(-450_000))
        assertEquals(1_200_000, BatteryDiagnosticsEngine.normalizeCurrentMicroAmps(1_200_000))
    }

    @Test
    fun batteryStatusEvaluation_reportsLowChargeClearlyWithoutPlainPass() {
        val (criticalStatus, criticalMsg) = BatteryDiagnosticsEngine.evaluateStatus(
            health = BatteryManager.BATTERY_HEALTH_GOOD,
            tempC = 30.0f,
            percent = 4
        )
        assertEquals(DiagnosticCheckStatus.WARN, criticalStatus)
        assertEquals("Health: Good - Charge Low, please plug in (4%).", criticalMsg)

        val (lowStatus, lowMsg) = BatteryDiagnosticsEngine.evaluateStatus(
            health = BatteryManager.BATTERY_HEALTH_GOOD,
            tempC = 30.0f,
            percent = 12
        )
        assertEquals(DiagnosticCheckStatus.INFO, lowStatus)
        assertTrue(lowMsg.contains("Health: Good - Charge Low, please plug in (12%)."))

        val (nominalStatus, nominalMsg) = BatteryDiagnosticsEngine.evaluateStatus(
            health = BatteryManager.BATTERY_HEALTH_GOOD,
            tempC = 30.0f,
            percent = 75
        )
        assertEquals(DiagnosticCheckStatus.PASS, nominalStatus)
        assertTrue(nominalMsg.startsWith("Health: Good"))
    }

    @Test
    fun userRole_roundTripsIdsAndDefaultsToExperienced() {
        UserRole.entries.forEach { role ->
            assertEquals(role, UserRole.fromId(role.id))
        }
        assertEquals(UserRole.EXPERIENCED, UserRole.fromId(null))
        assertEquals(UserRole.EXPERIENCED, UserRole.fromId("unknown_role"))
        assertEquals(17, TechnicianSection.entries.size)
    }
}
