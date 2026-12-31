package com.example

import com.example.data.model.BackupManifest
import com.example.data.model.GameBoostProfile
import com.example.data.model.GameBoosterUiState
import com.example.data.model.ThermalGuardDecision
import com.example.data.repository.GameBoosterSafeguard
import com.example.ui.screens.aptio.AptioMenuBuilder
import com.example.ui.screens.aptio.AptioRowAction
import com.example.ui.screens.aptio.AptioTab
import com.example.ui.viewmodel.MaestroUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameBoosterSafeguardTest {

    @Test
    fun defaultState_safeguardEnabled_makeEasierDisabled() {
        val gb = GameBoosterUiState()
        assertTrue("Root Mode Safeguard must be enabled by default", gb.rootModeSafeguardEnabled)
        assertFalse("Make it easier shortcut must be disabled by default", gb.makeSafeguardEasier)
    }

    @Test
    fun versionMetadata_updatedTo1393() {
        assertEquals("1.3.9.3", BackupManifest().appVersion)
        val mainPairs = AptioMenuBuilder.headerPairs(MaestroUiState(), AptioTab.MAIN)
        val biosVersion = mainPairs.firstOrNull { it.label == "BIOS Version" }?.value
        assertEquals("1.3.9.3", biosVersion)
    }

    @Test
    fun thermalPaths_alwaysBlocked() {
        val blockedCmds = listOf(
            "echo 95000 > /sys/class/thermal/thermal_zone0/trip_point_0_temp",
            "echo disabled > /sys/devices/virtual/thermal/thermal_zone1/mode",
            "stop thermal-engine",
            "echo 0 > /sys/module/msm_thermal/core_control/enabled",
            "echo 0 > /sys/devices/system/cpu/cpu0/core_ctl/enable"
        )
        blockedCmds.forEach { cmd ->
            assertTrue("Expected thermal path blocked: $cmd", GameBoosterSafeguard.isProtectedThermalPath(cmd))
            val res = GameBoosterSafeguard.validatePrivilegedCommand(cmd)
            assertFalse("Command must be rejected: $cmd", res.allowed)
        }

        val safeCmd = "echo schedutil > /sys/devices/system/cpu/cpu0/cpufreq/scaling_governor"
        assertTrue(GameBoosterSafeguard.validatePrivilegedCommand(safeCmd).allowed)
    }

    @Test
    fun criticalProcessesAndPackages_alwaysProtected() {
        assertTrue(GameBoosterSafeguard.isProtectedSystemPackage("android"))
        assertTrue(GameBoosterSafeguard.isProtectedSystemPackage("com.android.systemui"))
        assertTrue(GameBoosterSafeguard.isProtectedSystemPackage("com.android.providers.telephony"))
        assertTrue(GameBoosterSafeguard.isProtectedSystemPackage("com.example.game", targetGamePkg = "com.example.game"))
        assertTrue(GameBoosterSafeguard.isProtectedSystemPackage("com.example.app", ownPkg = "com.example.app"))
        assertFalse(GameBoosterSafeguard.isProtectedSystemPackage("com.some.random.bgapp"))

        assertTrue(GameBoosterSafeguard.isCriticalProcess(pid = 1, cmdline = "/system/bin/init", currentOomScoreAdj = -1000))
        assertTrue(GameBoosterSafeguard.isCriticalProcess(pid = 1234, cmdline = "system_server", currentOomScoreAdj = -900))
        assertTrue(GameBoosterSafeguard.isCriticalProcess(pid = 1500, cmdline = "/system/bin/surfaceflinger", currentOomScoreAdj = -1000))
        assertTrue(GameBoosterSafeguard.isCriticalProcess(pid = 2200, cmdline = "/vendor/bin/thermal-engine", currentOomScoreAdj = 0))
        assertTrue(GameBoosterSafeguard.isCriticalProcess(pid = 2500, cmdline = "com.custom.service", currentOomScoreAdj = -950))
        assertFalse(GameBoosterSafeguard.isCriticalProcess(pid = 4812, cmdline = "com.example.mygame", currentOomScoreAdj = 0))
    }

    @Test
    fun validateOomScoreAdj_protectsCriticalProcesses_andAllowsGameBoost() {
        val criticalAttempt = GameBoosterSafeguard.validateOomScoreAdj(
            pid = 1000,
            cmdline = "system_server",
            currentOomScoreAdj = -900,
            desiredOomScoreAdj = 0,
            safeguardEnabled = false
        )
        assertFalse("Critical process must remain protected even when Safeguard is OFF", criticalAttempt.allowed)

        val gameSafeguardOn = GameBoosterSafeguard.validateOomScoreAdj(
            pid = 5432,
            cmdline = "com.robtop.geometryjump",
            currentOomScoreAdj = 0,
            desiredOomScoreAdj = -800,
            safeguardEnabled = true
        )
        assertTrue(gameSafeguardOn.allowed)
        assertEquals(-800, gameSafeguardOn.value)

        val tooAggressiveWithSafeguard = GameBoosterSafeguard.validateOomScoreAdj(
            pid = 5432,
            cmdline = "com.robtop.geometryjump",
            currentOomScoreAdj = 0,
            desiredOomScoreAdj = -900,
            safeguardEnabled = true
        )
        assertFalse(tooAggressiveWithSafeguard.allowed)

        val allowedWhenSafeguardOff = GameBoosterSafeguard.validateOomScoreAdj(
            pid = 5432,
            cmdline = "com.robtop.geometryjump",
            currentOomScoreAdj = 0,
            desiredOomScoreAdj = -900,
            safeguardEnabled = false
        )
        assertTrue(allowedWhenSafeguardOff.allowed)
    }

    @Test
    fun validateGovernorSelection_preservesStrengthAndThermalSafety() {
        val avail = listOf("conservative", "schedutil", "performance", "userspace")

        val maxFps = GameBoosterSafeguard.validateGovernorSelection(
            profile = GameBoostProfile.MAX_FPS,
            currentGovernor = "schedutil",
            availableGovernors = avail,
            thermalDecision = ThermalGuardDecision.KEEP,
            safeguardEnabled = true
        )
        assertTrue(maxFps.allowed)
        assertEquals("performance", maxFps.value)

        val throttled = GameBoosterSafeguard.validateGovernorSelection(
            profile = GameBoostProfile.MAX_FPS,
            currentGovernor = "performance",
            availableGovernors = avail,
            thermalDecision = ThermalGuardDecision.THROTTLE_TO_BALANCED,
            safeguardEnabled = true
        )
        assertTrue(throttled.allowed)
        assertEquals("schedutil", throttled.value)

        val emergency = GameBoosterSafeguard.validateGovernorSelection(
            profile = GameBoostProfile.MAX_FPS,
            currentGovernor = "schedutil",
            availableGovernors = avail,
            thermalDecision = ThermalGuardDecision.EMERGENCY_RESTORE,
            safeguardEnabled = false
        )
        assertFalse(emergency.allowed)

        val onlyUserspace = GameBoosterSafeguard.validateGovernorSelection(
            profile = GameBoostProfile.MAX_FPS,
            currentGovernor = "userspace",
            availableGovernors = listOf("userspace"),
            thermalDecision = ThermalGuardDecision.KEEP,
            safeguardEnabled = true
        )
        assertFalse("userspace governor must be blocked", onlyUserspace.allowed)
    }

    @Test
    fun validateSafeMinFreq_respectsStockMaxAndSafeguardCeiling() {
        val freqs = listOf(500_000L, 1_000_000L, 1_500_000L, 2_000_000L, 2_400_000L, 2_800_000L)

        // Overclock above stockMax ALWAYS rejected (even with Safeguard OFF)
        val overclock = GameBoosterSafeguard.validateSafeMinFreq(
            requestedMinKhz = 3_000_000L,
            stockMinKhz = 500_000L,
            stockMaxKhz = 2_800_000L,
            availableFreqs = freqs,
            safeguardEnabled = false
        )
        assertFalse(overclock.allowed)

        // With Safeguard ON, 85% of 2_800_000 = 2_380_000 -> snaps down to 2_000_000 step
        val clamped = GameBoosterSafeguard.validateSafeMinFreq(
            requestedMinKhz = 2_800_000L,
            stockMinKhz = 500_000L,
            stockMaxKhz = 2_800_000L,
            availableFreqs = freqs,
            safeguardEnabled = true
        )
        assertTrue(clamped.allowed)
        assertEquals(2_000_000L, clamped.value)

        // Thermal >45C clamps to 65% of 2_800_000 = 1_820_000 -> snaps to 1_500_000
        val throttled = GameBoosterSafeguard.validateSafeMinFreq(
            requestedMinKhz = 2_400_000L,
            stockMinKhz = 500_000L,
            stockMaxKhz = 2_800_000L,
            availableFreqs = freqs,
            thermalDecision = ThermalGuardDecision.THROTTLE_TO_BALANCED,
            safeguardEnabled = true
        )
        assertTrue(throttled.allowed)
        assertEquals(1_500_000L, throttled.value)

        // Thermal >48C rejects frequency lift completely
        val emergency = GameBoosterSafeguard.validateSafeMinFreq(
            requestedMinKhz = 1_500_000L,
            stockMinKhz = 500_000L,
            stockMaxKhz = 2_800_000L,
            availableFreqs = freqs,
            thermalDecision = ThermalGuardDecision.EMERGENCY_RESTORE,
            safeguardEnabled = false
        )
        assertFalse(emergency.allowed)
    }

    @Test
    fun aptioSecurityTab_shortcutVisibilityAndSyncReflectSinglePreference() {
        val defaultState = MaestroUiState()
        val defaultItems = AptioMenuBuilder.itemsForTab(defaultState, AptioTab.SECURITY)
        assertNotNull(defaultItems.firstOrNull { it.action == AptioRowAction.OPEN_SAFEGUARD_SETTINGS })
        assertNull(
            "Shortcut row must be hidden when Make it easier is disabled",
            defaultItems.firstOrNull { it.action == AptioRowAction.TOGGLE_ROOT_SAFEGUARD }
        )

        val shortcutOnState = defaultState.copy(
            gameBooster = defaultState.gameBooster.copy(
                makeSafeguardEasier = true,
                rootModeSafeguardEnabled = true
            )
        )
        val shortcutItems = AptioMenuBuilder.itemsForTab(shortcutOnState, AptioTab.SECURITY)
        val shortcut = shortcutItems.firstOrNull { it.action == AptioRowAction.TOGGLE_ROOT_SAFEGUARD }
        assertNotNull("Shortcut row must appear when Make it easier is enabled", shortcut)
        assertEquals("[Enabled]", shortcut?.valueText)
        assertEquals("[ON]", shortcutItems.first { it.action == AptioRowAction.OPEN_SAFEGUARD_SETTINGS }.valueText)

        // Disabling Safeguard updates both shortcut and nested entry + header pair
        val disabledState = shortcutOnState.copy(
            gameBooster = shortcutOnState.gameBooster.copy(rootModeSafeguardEnabled = false)
        )
        val disabledItems = AptioMenuBuilder.itemsForTab(disabledState, AptioTab.SECURITY)
        assertEquals("[Disabled!]", disabledItems.first { it.action == AptioRowAction.TOGGLE_ROOT_SAFEGUARD }.valueText)
        assertEquals("[WARN!]", disabledItems.first { it.action == AptioRowAction.OPEN_SAFEGUARD_SETTINGS }.valueText)
        val secPairs = AptioMenuBuilder.headerPairs(disabledState, AptioTab.SECURITY)
        assertEquals("DISABLED!", secPairs.first { it.label == "GB Safeguard" }.value)
    }

    @Test
    fun makeEasierToggle_doesNotAlterSafeguardPreference() {
        val initial = GameBoosterUiState(rootModeSafeguardEnabled = true, makeSafeguardEasier = false)
        val shortcutOn = initial.copy(makeSafeguardEasier = true)
        assertTrue(shortcutOn.rootModeSafeguardEnabled)
        assertTrue(shortcutOn.makeSafeguardEasier)

        val safeguardOff = shortcutOn.copy(rootModeSafeguardEnabled = false)
        val shortcutOff = safeguardOff.copy(makeSafeguardEasier = false)
        assertFalse("Turning off shortcut must not re-enable Safeguard", shortcutOff.rootModeSafeguardEnabled)
        assertFalse(shortcutOff.makeSafeguardEasier)
    }
}
