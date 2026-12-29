package com.example

import android.net.wifi.ScanResult
import android.os.BatteryManager
import android.os.PowerManager
import android.view.InputDevice
import com.example.data.model.DiagnosticCheckStatus
import com.example.data.model.TechnicianSection
import com.example.data.repository.BatteryDiagnosticsEngine
import com.example.data.repository.ClassifiedSystemProp
import com.example.data.repository.DisplayDiagnosticsEngine
import com.example.data.repository.InspectedAppDetails
import com.example.data.repository.PermissionAuditorEngine
import com.example.data.repository.PropCategory
import com.example.data.repository.ReportSection
import com.example.data.repository.SystemPropertiesExplorerEngine
import com.example.data.repository.ThermalDiagnosticsEngine
import com.example.data.repository.UnifiedTechnicianReport
import com.example.data.repository.UsbPeripheralDiagnosticsEngine
import com.example.data.repository.WifiDiagnosticsEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExpandedTechnicianModulesTest {

    @Test
    fun batteryDiagnostics_formatsHealthPlugAndCurrent() {
        assertEquals("Good", BatteryDiagnosticsEngine.formatHealth(BatteryManager.BATTERY_HEALTH_GOOD))
        assertEquals("Overheat", BatteryDiagnosticsEngine.formatHealth(BatteryManager.BATTERY_HEALTH_OVERHEAT))
        assertEquals("Unknown / Unavailable", BatteryDiagnosticsEngine.formatHealth(BatteryManager.BATTERY_HEALTH_UNKNOWN))

        assertEquals("AC Adapter", BatteryDiagnosticsEngine.formatPlugSource(BatteryManager.BATTERY_PLUGGED_AC))
        assertEquals("USB", BatteryDiagnosticsEngine.formatPlugSource(BatteryManager.BATTERY_PLUGGED_USB))
        assertEquals("Wireless", BatteryDiagnosticsEngine.formatPlugSource(BatteryManager.BATTERY_PLUGGED_WIRELESS))
        assertEquals("On Battery", BatteryDiagnosticsEngine.formatPlugSource(0))

        assertEquals("Unavailable", BatteryDiagnosticsEngine.formatMicroAmps(null))
        assertEquals("450.5 mA", BatteryDiagnosticsEngine.formatMicroAmps(450_500))
    }

    @Test
    fun batteryDiagnostics_distinguishesUnavailableFromFault() {
        val (missingStatus, _) = BatteryDiagnosticsEngine.evaluateStatus(
            health = BatteryManager.BATTERY_HEALTH_UNKNOWN,
            tempC = null,
            percent = null
        )
        assertEquals(DiagnosticCheckStatus.UNAVAILABLE, missingStatus)

        val (hotStatus, _) = BatteryDiagnosticsEngine.evaluateStatus(
            health = BatteryManager.BATTERY_HEALTH_GOOD,
            tempC = 46.5f,
            percent = 80
        )
        assertEquals(DiagnosticCheckStatus.WARN, hotStatus)

        val (deadStatus, _) = BatteryDiagnosticsEngine.evaluateStatus(
            health = BatteryManager.BATTERY_HEALTH_DEAD,
            tempC = 28.0f,
            percent = 5
        )
        assertEquals(DiagnosticCheckStatus.WARN, deadStatus)

        val (nominalStatus, _) = BatteryDiagnosticsEngine.evaluateStatus(
            health = BatteryManager.BATTERY_HEALTH_GOOD,
            tempC = 32.0f,
            percent = 75
        )
        assertEquals(DiagnosticCheckStatus.PASS, nominalStatus)
    }

    @Test
    fun displayDiagnostics_formatsAspectRatioSafely() {
        assertEquals("2.22:1", DisplayDiagnosticsEngine.formatAspectRatio(1080, 2400))
        assertEquals("1.78:1", DisplayDiagnosticsEngine.formatAspectRatio(1920, 1080))
        assertEquals("Unavailable", DisplayDiagnosticsEngine.formatAspectRatio(0, 1080))
    }

    @Test
    fun usbPeripherals_formatsCombinedInputSources() {
        val touchAndKeyboard = InputDevice.SOURCE_TOUCHSCREEN or InputDevice.SOURCE_KEYBOARD
        val label = UsbPeripheralDiagnosticsEngine.formatInputSources(touchAndKeyboard)
        assertTrue(label.contains("Touch"))
        assertTrue(label.contains("Keyboard"))
        assertEquals("Other", UsbPeripheralDiagnosticsEngine.formatInputSources(0))
    }

    @Test
    fun thermalDiagnostics_distinguishesRestrictedFromOverheating() {
        assertEquals("None (Nominal)", ThermalDiagnosticsEngine.formatThermalStatus(PowerManager.THERMAL_STATUS_NONE))
        assertEquals("Severe (Throttling likely)", ThermalDiagnosticsEngine.formatThermalStatus(PowerManager.THERMAL_STATUS_SEVERE))

        val (restrictedStatus, _) = ThermalDiagnosticsEngine.evaluateThermalState(
            thermalCode = -1,
            peakZoneC = null,
            batteryTempC = null,
            hasAnyData = false
        )
        assertEquals(DiagnosticCheckStatus.RESTRICTED, restrictedStatus)

        val (severeStatus, _) = ThermalDiagnosticsEngine.evaluateThermalState(
            thermalCode = PowerManager.THERMAL_STATUS_SEVERE,
            peakZoneC = 72f,
            batteryTempC = 39f,
            hasAnyData = true
        )
        assertEquals(DiagnosticCheckStatus.WARN, severeStatus)

        val (infoStatus, _) = ThermalDiagnosticsEngine.evaluateThermalState(
            thermalCode = PowerManager.THERMAL_STATUS_LIGHT,
            peakZoneC = 45f,
            batteryTempC = 34f,
            hasAnyData = true
        )
        assertEquals(DiagnosticCheckStatus.INFO, infoStatus)

        val (passStatus, _) = ThermalDiagnosticsEngine.evaluateThermalState(
            thermalCode = PowerManager.THERMAL_STATUS_NONE,
            peakZoneC = 38f,
            batteryTempC = 31f,
            hasAnyData = true
        )
        assertEquals(DiagnosticCheckStatus.PASS, passStatus)
    }

    @Test
    fun systemPropertiesExplorer_classifiesFiltersAndRedactsExports() {
        assertEquals(PropCategory.SECURITY_AVB, SystemPropertiesExplorerEngine.classifyCategory("ro.boot.verifiedbootstate"))
        assertEquals(PropCategory.DALVIK_VM, SystemPropertiesExplorerEngine.classifyCategory("dalvik.vm.heapsize"))
        assertEquals(PropCategory.NETWORK, SystemPropertiesExplorerEngine.classifyCategory("net.dns1"))
        assertEquals(PropCategory.HARDWARE, SystemPropertiesExplorerEngine.classifyCategory("ro.soc.model"))
        assertEquals(PropCategory.VENDOR, SystemPropertiesExplorerEngine.classifyCategory("vendor.camera.aux"))
        assertEquals(PropCategory.DISPLAY_MEDIA, SystemPropertiesExplorerEngine.classifyCategory("ro.sf.lcd_density"))

        val props = listOf(
            ClassifiedSystemProp("ro.boot.verifiedbootstate", "green", PropCategory.SECURITY_AVB),
            ClassifiedSystemProp("net.dns1", "192.168.1.10", PropCategory.NETWORK),
            ClassifiedSystemProp("ro.debug.token", "password=supersecret", PropCategory.BUILD)
        )
        val filtered = SystemPropertiesExplorerEngine.filter(props, "dns", PropCategory.NETWORK)
        assertEquals(1, filtered.size)
        assertEquals("net.dns1", filtered.first().key)

        val exported = SystemPropertiesExplorerEngine.formatExport(props, redact = true)
        assertFalse(exported.contains("192.168.1.10"))
        assertFalse(exported.contains("supersecret"))
        assertTrue(exported.contains("[REDACTED_IP]"))
        assertTrue(exported.contains("[REDACTED]"))
    }

    @Test
    fun permissionAuditor_splitsGrantedAndRequestedOnlyNeutrally() {
        val sampleApps = listOf(
            InspectedAppDetails(
                appName = "Overlay Tool",
                packageName = "com.test.overlay",
                versionName = "1.0",
                versionCode = 1L,
                targetSdk = 34,
                minSdk = 24,
                isSystemApp = false,
                installSource = "com.android.vending",
                firstInstallTimeMs = 0L,
                lastUpdateTimeMs = 0L,
                requestedPermissions = listOf("android.permission.SYSTEM_ALERT_WINDOW", "android.permission.CAMERA"),
                grantedPermissions = listOf("android.permission.SYSTEM_ALERT_WINDOW")
            ),
            InspectedAppDetails(
                appName = "Photo App",
                packageName = "com.test.photo",
                versionName = "2.0",
                versionCode = 2L,
                targetSdk = 34,
                minSdk = 24,
                isSystemApp = false,
                installSource = null,
                firstInstallTimeMs = 0L,
                lastUpdateTimeMs = 0L,
                requestedPermissions = listOf("android.permission.CAMERA"),
                grantedPermissions = listOf("android.permission.CAMERA")
            )
        )

        val report = PermissionAuditorEngine.buildReport(sampleApps, includeSystemApps = false)
        assertEquals(2, report.visibleAppCount)
        assertEquals(2, report.totalSensitiveGrants)
        assertEquals(DiagnosticCheckStatus.INFO, report.overallStatus)

        val cameraGroup = report.groups.first { it.shortName == "CAMERA" }
        assertEquals(1, cameraGroup.grantedApps.size)
        assertEquals(1, cameraGroup.requestedOnlyApps.size)
        assertTrue(cameraGroup.grantedApps.first().contains("Photo App"))
        assertTrue(cameraGroup.requestedOnlyApps.first().contains("Overlay Tool"))

        val emptyReport = PermissionAuditorEngine.buildReport(emptyList(), includeSystemApps = false)
        assertEquals(DiagnosticCheckStatus.UNAVAILABLE, emptyReport.overallStatus)
    }

    @Test
    fun wifiDiagnostics_formatsSignalBandChannelAndStandard() {
        assertEquals("Excellent", WifiDiagnosticsEngine.formatSignalQuality(-50))
        assertEquals("Good", WifiDiagnosticsEngine.formatSignalQuality(-62))
        assertEquals("Fair", WifiDiagnosticsEngine.formatSignalQuality(-75))
        assertEquals("Weak", WifiDiagnosticsEngine.formatSignalQuality(-88))
        assertEquals("Unavailable", WifiDiagnosticsEngine.formatSignalQuality(null))

        assertEquals("2.4 GHz (Ch 6)", WifiDiagnosticsEngine.formatBandAndChannel(2437))
        assertEquals("2.4 GHz (Ch 14)", WifiDiagnosticsEngine.formatBandAndChannel(2484))
        assertEquals("5 GHz (Ch 36)", WifiDiagnosticsEngine.formatBandAndChannel(5180))
        assertEquals("6 GHz (Ch 37)", WifiDiagnosticsEngine.formatBandAndChannel(6135))
        assertEquals("Unavailable", WifiDiagnosticsEngine.formatBandAndChannel(null))

        assertEquals("Wi-Fi 6/6E (802.11ax)", WifiDiagnosticsEngine.formatWifiStandard(ScanResult.WIFI_STANDARD_11AX))
        assertEquals("Wi-Fi 5 (802.11ac)", WifiDiagnosticsEngine.formatWifiStandard(ScanResult.WIFI_STANDARD_11AC))
    }

    @Test
    fun technicianReport_includesMetadataCountsAndRedactsSensitiveData() {
        val report = UnifiedTechnicianReport(
            generatedAtMs = 1_700_000_000_000L,
            deviceSummary = "TestPhone (tp01)",
            androidSummary = "Android 14 (API 34)",
            sessionBadge = "NON-ROOT (uid=10234)",
            sections = listOf(
                ReportSection(
                    title = "Battery Diagnostics",
                    status = DiagnosticCheckStatus.PASS,
                    privilegeUsed = "BatteryManager (No root)",
                    summary = "80% • Good",
                    explanation = "Nominal",
                    details = listOf("Account" to "user@example.com")
                ),
                ReportSection(
                    title = "Thermal Diagnostics",
                    status = DiagnosticCheckStatus.RESTRICTED,
                    privilegeUsed = "PowerManager + Sysfs",
                    summary = "Restricted",
                    explanation = "SELinux limited",
                    details = listOf("Server" to "192.168.0.5")
                )
            )
        )
        assertEquals(1, report.passCount)
        assertEquals(0, report.warnCount)
        assertEquals(1, report.unavailableCount)

        val redactedText = report.toPlainText(redactSensitive = true)
        assertTrue(redactedText.contains("ROOTING MAESTRO — UNIFIED TECHNICIAN REPORT"))
        assertTrue(redactedText.contains("[PASS] Battery Diagnostics"))
        assertTrue(redactedText.contains("[RESTRICTED] Thermal Diagnostics"))
        assertTrue(redactedText.contains("Access: BatteryManager (No root)"))
        assertTrue(redactedText.contains("NON-ROOT (uid=10234)"))
        assertFalse(redactedText.contains("user@example.com"))
        assertFalse(redactedText.contains("192.168.0.5"))
        assertTrue(redactedText.contains("[REDACTED_EMAIL]"))
        assertTrue(redactedText.contains("[REDACTED_IP]"))
    }

    @Test
    fun technicianSections_allSeventeenDeclarePrivilegeLabel() {
        assertEquals(17, TechnicianSection.entries.size)
        TechnicianSection.entries.forEach { section ->
            assertTrue("${section.name} missing privilegeLabel", section.privilegeLabel.isNotBlank())
            assertTrue("${section.name} missing shortTitle", section.shortTitle.isNotBlank())
        }
    }
}
