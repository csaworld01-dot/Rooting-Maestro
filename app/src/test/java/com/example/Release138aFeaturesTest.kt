package com.example

import com.example.data.repository.CpuThermalTelemetry
import com.example.data.repository.EmergencySafeModeKit
import com.example.data.repository.FlashCommandComposer
import com.example.data.repository.FlashPartitionTarget
import com.example.data.repository.FlashSlotOption
import com.example.data.repository.PreFlashHealthAuditor
import com.example.data.repository.RecoveryScenario
import com.example.data.repository.ToolchainPathScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Release138aFeaturesTest {

    @Test
    fun preFlashHealthAuditor_detectsRisksAndReadyState() {
        val ready = PreFlashHealthAuditor.evaluate(
            props = mapOf(
                "ro.boot.slot_suffix" to "_a",
                "ro.virtual_ab.enabled" to "true",
                "ro.boot.dynamic_partitions" to "true",
                "ro.boot.verifiedbootstate" to "orange",
                "ro.boot.flash.locked" to "0",
                "ro.boot.veritymode" to "enforcing"
            ),
            sdkInt = 34,
            kernelRelease = "6.1.75-android14-11-g1234",
            batteryPercent = 84,
            isCharging = false,
            freeStorageGb = 14.5
        )
        assertEquals(0, ready.failCount)
        assertEquals(0, ready.warnCount)
        assertEquals("READY FOR SAFE FLASHING", ready.readinessLabel)
        assertEquals("init_boot", ready.targetPartition)
        assertEquals("6.1-android14", ready.kmiVersion)
        assertTrue(ready.isVirtualAb)

        val risky = PreFlashHealthAuditor.evaluate(
            props = mapOf("ro.boot.verifiedbootstate" to "green", "ro.boot.flash.locked" to "1"),
            sdkInt = 30,
            kernelRelease = "4.19.191",
            batteryPercent = 18,
            isCharging = false,
            freeStorageGb = 0.5
        )
        assertEquals(2, risky.failCount)
        assertEquals("HOLD — FIX RISK ITEMS FIRST", risky.readinessLabel)
        assertEquals("boot", risky.targetPartition)
        assertNull(risky.kmiVersion)
    }

    @Test
    fun emergencySafeModeKit_buildsOemAndModuleSpecificRescuePlans() {
        val modPlan = EmergencySafeModeKit.buildPlan(
            scenario = RecoveryScenario.BAD_MODULE,
            manufacturer = "Samsung",
            targetPartition = "boot",
            activeSlotSuffix = "_a",
            moduleIdRaw = "bad_mod; rm -rf /"
        )
        assertEquals("Samsung Galaxy", modPlan.hardwareKeys.oemName)
        assertTrue(modPlan.rescueShellScript.contains("/data/adb/modules/bad_modrm-rf/disable"))
        assertFalse(modPlan.rescueShellScript.contains(";"))

        val logoPlan = EmergencySafeModeKit.buildPlan(
            scenario = RecoveryScenario.STUCK_LOGO,
            manufacturer = "Google",
            targetPartition = "init_boot",
            activeSlotSuffix = "_b"
        )
        assertTrue(logoPlan.primaryCommand.contains("fastboot set_active a"))
        assertEquals("Google Pixel", logoPlan.hardwareKeys.oemName)
    }

    @Test
    fun cpuThermalTelemetry_normalizesMillidegreesAndRejectsGarbage() {
        assertEquals(42.5f, CpuThermalTelemetry.normalizeThermalCelsius(42500))
        assertEquals(39f, CpuThermalTelemetry.normalizeThermalCelsius(39))
        assertNull(CpuThermalTelemetry.normalizeThermalCelsius(999_999))
        assertEquals("2.40 GHz", CpuThermalTelemetry.formatMhz(2400))
        assertEquals("850 MHz", CpuThermalTelemetry.formatMhz(850))
    }

    @Test
    fun flashCommandComposer_sanitizesAndFlagsHighRiskCommands() {
        val vbmeta = FlashCommandComposer.compose(
            partition = FlashPartitionTarget.VBMETA,
            slot = FlashSlotOption.SLOT_B,
            imageNameRaw = "vbmeta.img && evil",
            disableVerity = true,
            disableVerification = true,
            autoReboot = true
        )
        assertEquals(
            "fastboot --disable-verity --disable-verification flash vbmeta_b vbmeta.imgevil && fastboot reboot",
            vbmeta.command
        )
        assertEquals("HIGH RISK", vbmeta.riskTag)

        val allSlot = FlashCommandComposer.compose(
            partition = FlashPartitionTarget.INIT_BOOT,
            slot = FlashSlotOption.ALL,
            imageNameRaw = "",
            disableVerity = false,
            disableVerification = false,
            autoReboot = false
        )
        assertEquals("fastboot --slot=all flash init_boot patched_init_boot.img", allSlot.command)
        assertEquals("HIGH RISK", allSlot.riskTag)
    }

    @Test
    fun toolchainPathScanner_findsExistingBinariesDeterministically() {
        val results = ToolchainPathScanner.scanFromLookup(
            pathDirs = listOf("/sbin", "/system/bin", "/data/adb/maestro/bin"),
            existingFiles = setOf("/sbin/su", "/data/adb/maestro/bin/maestro-su", "/system/bin/toybox")
        )
        assertEquals("/sbin/su", results.first { it.name == "su" }.foundPath)
        assertEquals("/data/adb/maestro/bin/maestro-su", results.first { it.name == "maestro-su" }.foundPath)
        assertEquals("/system/bin/toybox", results.first { it.name == "toybox" }.foundPath)
        assertNull(results.first { it.name == "busybox" }.foundPath)
    }
}
