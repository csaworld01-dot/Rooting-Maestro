package com.example

import com.example.data.model.BoostLogEntry
import com.example.data.model.BoostRestoreSnapshot
import com.example.data.model.GameBoostMethod
import com.example.data.model.GameBoostProfile
import com.example.data.model.GameProfileConfig
import com.example.data.model.ThermalGuardDecision
import com.example.data.repository.GameBoosterEngine
import com.example.data.repository.ShellExecOut
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GameBoosterEngineTest {

    @Test
    fun profileSaveAndLoad_roundTripsAllFieldsIncludingCustomMethods() {
        val original = linkedMapOf(
            "com.tencent.ig" to GameProfileConfig(
                packageName = "com.tencent.ig",
                appLabel = "BGMI",
                profile = GameBoostProfile.MAX_FPS
            ),
            "com.example.puzzle" to GameProfileConfig(
                packageName = "com.example.puzzle",
                appLabel = "Puzzle",
                profile = GameBoostProfile.CUSTOM,
                customMethods = setOf(
                    GameBoostMethod.RAM_KILL_BG.id,
                    GameBoostMethod.SYS_AUTO_DND.id
                )
            )
        )

        val json = GameBoosterEngine.encodeProfiles(original)
        val decoded = GameBoosterEngine.decodeProfiles(json)

        assertEquals(2, decoded.size)
        assertEquals(GameBoostProfile.MAX_FPS, decoded["com.tencent.ig"]?.profile)
        assertEquals("BGMI", decoded["com.tencent.ig"]?.appLabel)
        assertEquals(GameBoostProfile.CUSTOM, decoded["com.example.puzzle"]?.profile)
        assertEquals(
            setOf(GameBoostMethod.RAM_KILL_BG.id, GameBoostMethod.SYS_AUTO_DND.id),
            decoded["com.example.puzzle"]?.customMethods
        )
    }

    @Test
    fun snapshotSaveAndLoad_andAutoRestore_restoresAllOriginalValues() = runBlocking {
        val recordedRootCmds = mutableListOf<String>()
        val snapshot = BoostRestoreSnapshot(
            packageName = "com.activision.callofduty.shooter",
            appLabel = "CODM",
            profile = GameBoostProfile.MAX_FPS,
            backendLabel = "Magisk",
            appliedAtMs = 1700000000000L,
            savedValues = mapOf(
                "cpu_governor" to "schedutil",
                "cpu_min_freq" to "576000",
                "gpu_min_freq" to "220000000",
                "gpu_hwui_renderer" to "opengl",
                "private_dns_mode" to "opportunistic",
                "private_dns_specifier" to "",
                "auto_sync" to "1",
                "zen_mode" to "0",
                "doze_pkg" to "com.activision.callofduty.shooter",
                "peak_refresh_rate" to "60.0",
                "min_refresh_rate" to "60.0"
            ),
            appliedMethods = setOf(
                GameBoostMethod.CPU_GOVERNOR.id,
                GameBoostMethod.CPU_MIN_FREQ.id,
                GameBoostMethod.GPU_MIN_FREQ.id,
                GameBoostMethod.SYS_AUTO_DND.id
            )
        )

        val encoded = GameBoosterEngine.encodeSnapshot(snapshot)
        val restoredSnap = GameBoosterEngine.decodeSnapshot(encoded)
        assertNotNull(restoredSnap)
        assertEquals("CODM", restoredSnap?.appLabel)
        assertEquals("schedutil", restoredSnap?.savedValues?.get("cpu_governor"))

        val logs = GameBoosterEngine.restoreBoost(
            snapshot = restoredSnap!!,
            reason = "Game closed",
            isRooted = true,
            shizukuReady = false,
            execRoot = { cmd ->
                recordedRootCmds += cmd
                ShellExecOut(exitCode = 0, stdout = "", stderr = "")
            },
            execShizuku = { ShellExecOut(exitCode = 0, stdout = "", stderr = "") }
        )

        assertTrue(logs.isNotEmpty())
        assertTrue(logs.all { it.action.contains("RESTORED") })
        assertTrue(recordedRootCmds.any { it.contains("schedutil") && it.contains("scaling_governor") })
        assertTrue(recordedRootCmds.any { it.contains("576000") && it.contains("scaling_min_freq") })
        assertTrue(recordedRootCmds.any { it.contains("220000000") && it.contains("min_freq") })
        assertTrue(recordedRootCmds.any { it.contains("deviceidle whitelist -") })
        assertTrue(recordedRootCmds.any { it.contains("set_dnd off") })
        assertTrue(recordedRootCmds.any { it.contains("peak_refresh_rate") })
    }

    @Test
    fun thermalGuard_enforcesExactHardCutoffs() {
        assertEquals(ThermalGuardDecision.KEEP, GameBoosterEngine.evaluateThermalGuard(null))
        assertEquals(ThermalGuardDecision.KEEP, GameBoosterEngine.evaluateThermalGuard(39.0f))
        assertEquals(ThermalGuardDecision.KEEP, GameBoosterEngine.evaluateThermalGuard(45.0f))
        assertEquals(ThermalGuardDecision.THROTTLE_TO_BALANCED, GameBoosterEngine.evaluateThermalGuard(45.1f))
        assertEquals(ThermalGuardDecision.THROTTLE_TO_BALANCED, GameBoosterEngine.evaluateThermalGuard(48.0f))
        assertEquals(ThermalGuardDecision.EMERGENCY_RESTORE, GameBoosterEngine.evaluateThermalGuard(48.1f))
        assertEquals(ThermalGuardDecision.EMERGENCY_RESTORE, GameBoosterEngine.evaluateThermalGuard(52.5f))
    }

    @Test
    fun shizukuMode_excludesAllRootOnlyMethods() {
        val shizukuMethods = GameBoosterEngine.effectiveMethods(
            profile = GameBoostProfile.MAX_FPS,
            customMethodIds = emptySet(),
            isRooted = false
        )
        assertTrue(shizukuMethods.none { it.requiresRoot })
        assertFalse(GameBoostMethod.CPU_GOVERNOR in shizukuMethods)
        assertFalse(GameBoostMethod.GPU_MIN_FREQ in shizukuMethods)
        assertFalse(GameBoostMethod.THERMAL_GUARD in shizukuMethods)
        assertTrue(GameBoostMethod.RAM_KILL_BG in shizukuMethods)
        assertTrue(GameBoostMethod.SYS_AUTO_DND in shizukuMethods)
    }

    @Test
    fun safeBoostMinFreq_neverExceedsStockMax() {
        val stockMin = 500_000L
        val stockMax = 2_400_000L
        val boosted = GameBoosterEngine.computeSafeBoostMinFreq(stockMin, stockMax, GameBoostProfile.MAX_FPS)
        assertTrue(boosted >= stockMin)
        assertTrue(boosted < stockMax)
        assertTrue(boosted <= (stockMax * 0.85).toLong())
        assertEquals(stockMin, GameBoosterEngine.computeSafeBoostMinFreq(stockMin, stockMax, GameBoostProfile.BATTERY_SAVER))
    }

    @Test
    fun logsEncodeDecode_andApplyBoostUnderShizuku_worksSafely() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val cfg = GameProfileConfig("com.example.game", "Demo Game", GameBoostProfile.MAX_FPS)
        val shizukuCmds = mutableListOf<String>()
        val result = GameBoosterEngine.applyBoost(
            context = context,
            config = cfg,
            isRooted = false,
            shizukuReady = true,
            backendLabel = "Shizuku",
            execRoot = { error("Root must not be called in Shizuku mode") },
            execShizuku = { cmd ->
                shizukuCmds += cmd
                ShellExecOut(exitCode = 0, stdout = "0", stderr = "")
            }
        )
        assertTrue(shizukuCmds.any { it.contains("pm trim-caches") })
        assertTrue(shizukuCmds.any { it.contains("am kill-all") })
        val decodedLogs = GameBoosterEngine.decodeLogs(GameBoosterEngine.encodeLogs(result.logEntries))
        assertEquals(result.logEntries.size, decodedLogs.size)
        assertNull(GameBoosterEngine.decodeSnapshot(""))
        assertEquals(
            1,
            GameBoosterEngine.decodeLogs(
                GameBoosterEngine.encodeLogs(
                    listOf(BoostLogEntry(1L, 100L, "pkg", "CPU", "gov", "schedutil", "performance", "APPLIED", "SU"))
                )
            ).size
        )
    }
}
