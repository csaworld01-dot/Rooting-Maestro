package com.example

import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.os.Build
import com.example.data.model.BoostLogEntry
import com.example.data.model.BoostRestoreSnapshot
import com.example.data.model.GameBoostMethod
import com.example.data.model.GameBoostProfile
import com.example.data.model.GameBoosterSettings
import com.example.data.model.GameBoosterTier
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
import org.robolectric.Shadows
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
        assertTrue(shizukuCmds.any { it.contains("am kill ") && !it.contains("am kill-all") && it.contains(cfg.packageName) })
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

    @Test
    fun isAndroidGame_usesCategoryAndLegacyFlag_neverHardcodedHints() {
        val catGame = ApplicationInfo().apply {
            packageName = "com.studio.realrace"
            name = "Real Race"
            category = ApplicationInfo.CATEGORY_GAME
        }
        assertTrue(GameBoosterEngine.isAndroidGame(catGame, sdkInt = Build.VERSION_CODES.O))

        val legacyFlagGame = ApplicationInfo().apply {
            packageName = "com.studio.oldgame"
            @Suppress("DEPRECATION")
            flags = ApplicationInfo.FLAG_IS_GAME
        }
        assertTrue(GameBoosterEngine.isAndroidGame(legacyFlagGame, sdkInt = Build.VERSION_CODES.N))

        // App whose name/package matches old hardcoded hints must NOT be marked as a game without Android flags
        val hintOnlyApp = ApplicationInfo().apply {
            packageName = "com.example.pubg.game.unity.guide"
            category = ApplicationInfo.CATEGORY_UNDEFINED
            flags = 0
        }
        assertFalse(GameBoosterEngine.isAndroidGame(hintOnlyApp, sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE))
    }

    @Test
    fun loadLaunchableApps_showsUserAppsAndRealGames_excludesCameraAndPlayStore() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val shadowPm = Shadows.shadowOf(context.packageManager)

        fun registerApp(
            pkg: String,
            label: String,
            category: Int = ApplicationInfo.CATEGORY_UNDEFINED,
            flags: Int = 0,
            launchable: Boolean = true
        ) {
            val appInfo = ApplicationInfo().apply {
                packageName = pkg
                nonLocalizedLabel = label
                this.category = category
                this.flags = flags
            }
            val launcherActivity = if (launchable) {
                ActivityInfo().apply {
                    packageName = pkg
                    name = "$pkg.MainActivity"
                    applicationInfo = appInfo
                    exported = true
                }
            } else null
            val pkgInfo = PackageInfo().apply {
                packageName = pkg
                applicationInfo = appInfo
                if (launcherActivity != null) {
                    activities = arrayOf(launcherActivity)
                }
            }
            shadowPm.installPackage(pkgInfo)
            if (launcherActivity != null) {
                val resolve = android.content.pm.ResolveInfo().apply {
                    activityInfo = launcherActivity
                }
                val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_LAUNCHER)
                    setPackage(pkg)
                }
                @Suppress("DEPRECATION")
                shadowPm.addResolveInfoForIntent(launcherIntent, resolve)
            }
        }

        // System apps that MUST NOT appear
        registerApp("com.android.camera", "Camera", flags = ApplicationInfo.FLAG_SYSTEM)
        registerApp("com.android.vending", "Play Store", flags = ApplicationInfo.FLAG_SYSTEM)
        registerApp("com.oplus.phonemanager", "Phone Manager", flags = ApplicationInfo.FLAG_SYSTEM)

        // User-installed non-game app (even with "game" in name -> NOT a game!)
        registerApp("com.example.gamelauncher.notes", "Game Notes")

        // Real user-installed Android game (CATEGORY_GAME)
        registerApp("com.example.realgame", "Real Racing Arena", category = ApplicationInfo.CATEGORY_GAME)

        // Real user-installed legacy game (FLAG_IS_GAME)
        @Suppress("DEPRECATION")
        registerApp("com.example.classic", "Classic Chess", flags = ApplicationInfo.FLAG_IS_GAME)

        // Non-launchable service app (MUST NOT appear)
        registerApp("com.example.headless", "Headless Service", launchable = false)

        val allApps = GameBoosterEngine.loadLaunchableApps(context)
        val pkgNames = allApps.map { it.packageName }

        assertTrue("Real game should appear in All Apps", "com.example.realgame" in pkgNames)
        assertTrue("Legacy game should appear in All Apps", "com.example.classic" in pkgNames)
        assertTrue("User non-game app should appear in All Apps", "com.example.gamelauncher.notes" in pkgNames)
        assertFalse("Camera system app must not appear", "com.android.camera" in pkgNames)
        assertFalse("Play Store system app must not appear", "com.android.vending" in pkgNames)
        assertFalse("Phone Manager system app must not appear", "com.oplus.phonemanager" in pkgNames)
        assertFalse("Non-launchable app must not appear", "com.example.headless" in pkgNames)

        val gamesOnly = allApps.filter { it.isGame }.map { it.packageName }
        assertEquals(setOf("com.example.realgame", "com.example.classic"), gamesOnly.toSet())
        assertFalse("Hint-only app must not appear in Games Only", "com.example.gamelauncher.notes" in gamesOnly)
        assertFalse("Camera must not appear in Games Only", "com.android.camera" in gamesOnly)
        assertFalse("Play Store must not appear in Games Only", "com.android.vending" in gamesOnly)
    }

    @Test
    fun detectTier_prioritizesRootThenShizukuThenNoRoot() {
        assertEquals(GameBoosterTier.ROOT, GameBoosterEngine.detectTier(isRooted = true, shizukuReady = true))
        assertEquals(GameBoosterTier.ROOT, GameBoosterEngine.detectTier(isRooted = true, shizukuReady = false))
        assertEquals(GameBoosterTier.SHIZUKU, GameBoosterEngine.detectTier(isRooted = false, shizukuReady = true))
        assertEquals(GameBoosterTier.NO_ROOT, GameBoosterEngine.detectTier(isRooted = false, shizukuReady = false))
        assertEquals("No-Root Mode - Basic Optimizations Only", GameBoosterTier.NO_ROOT.badgeLabel)
    }

    @Test
    fun noRootMode_appliesAndRestoresSafelyWithoutRootOrShizuku() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val cfg = GameProfileConfig("com.example.demo", "Demo Game", GameBoostProfile.MAX_FPS)
        val result = GameBoosterEngine.applyBoost(
            context = context,
            config = cfg,
            isRooted = false,
            shizukuReady = false,
            backendLabel = "No-Root",
            settings = GameBoosterSettings(
                hudEnabled = true,
                dndEnabled = true,
                displayLockEnabled = true,
                freezeBackgroundApps = true,
                aotCompileGame = true
            ),
            execRoot = { error("Root must not be called in No-Root mode") },
            execShizuku = { error("Shizuku must not be called in No-Root mode") }
        )
        assertEquals(GameBoosterTier.NO_ROOT, result.snapshot.tier)
        assertTrue(result.summary.contains("No-Root"))
        assertTrue(result.logEntries.any { it.action == "SKIPPED" }) // denied DND/WriteSettings handled gracefully

        val decoded = GameBoosterEngine.decodeSnapshot(GameBoosterEngine.encodeSnapshot(result.snapshot))
        assertEquals(GameBoosterTier.NO_ROOT, decoded?.tier)

        val restoreLogs = GameBoosterEngine.restoreBoost(
            snapshot = decoded!!,
            reason = "Game closed",
            isRooted = false,
            shizukuReady = false,
            execRoot = { error("Root must not be called in No-Root restore") },
            execShizuku = { error("Shizuku must not be called in No-Root restore") },
            context = context
        )
        assertNotNull(restoreLogs)
    }

    @Test
    fun shizukuMode_gameModeAnimationScalesSuspendAndAot_saveAndRestoreSafely() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val cfg = GameProfileConfig("com.example.shooter", "Shooter", GameBoostProfile.MAX_FPS)
        val cmds = mutableListOf<String>()
        val result = GameBoosterEngine.applyBoost(
            context = context,
            config = cfg,
            isRooted = false,
            shizukuReady = true,
            backendLabel = "Shizuku",
            settings = GameBoosterSettings(
                dndEnabled = true,
                displayLockEnabled = false,
                freezeBackgroundApps = true,
                aotCompileGame = true
            ),
            suspendableApps = listOf(
                context.packageName, // MUST be excluded
                cfg.packageName, // MUST be excluded
                GameBoosterEngine.SHIZUKU_PACKAGE, // MUST be excluded
                "com.example.social" // allowed 3rd-party app
            ),
            execRoot = { error("Root must not be called in Shizuku mode") },
            execShizuku = { cmd ->
                cmds += cmd
                val out = if (cmd.contains("settings get global") && cmd.contains("animation_scale")) "1.0"
                else if (cmd.contains("settings get global animator_duration_scale")) "1.0"
                else "0"
                ShellExecOut(exitCode = 0, stdout = out, stderr = "")
            }
        )

        assertEquals(GameBoosterTier.SHIZUKU, result.snapshot.tier)
        assertTrue(cmds.any { it.contains("cmd game mode performance 'com.example.shooter'") })
        assertTrue(cmds.any { it.contains("settings put global window_animation_scale 0.5") })
        assertTrue(cmds.any { it.contains("cmd package compile -m speed 'com.example.shooter'") })
        assertTrue(cmds.any { it.contains("pm suspend --user 0 'com.example.social'") })
        assertFalse(cmds.any { it.contains("pm suspend --user 0 '${context.packageName}'") })
        assertFalse(cmds.any { it.contains("pm suspend --user 0 'com.example.shooter'") })
        assertFalse(cmds.any { it.contains("pm suspend --user 0 '${GameBoosterEngine.SHIZUKU_PACKAGE}'") })

        val restoreCmds = mutableListOf<String>()
        GameBoosterEngine.restoreBoost(
            snapshot = result.snapshot,
            reason = "Game closed",
            isRooted = false,
            shizukuReady = true,
            execRoot = { error("Root must not be called") },
            execShizuku = { cmd ->
                restoreCmds += cmd
                ShellExecOut(exitCode = 0, stdout = "", stderr = "")
            },
            context = context
        )
        assertTrue(restoreCmds.any { it.contains("cmd game mode standard 'com.example.shooter'") })
        assertTrue(restoreCmds.any { it.contains("settings put global window_animation_scale '1.0'") })
        assertTrue(restoreCmds.any { it.contains("pm unsuspend --user 0 'com.example.social'") })
    }

    @Test
    fun clearMaestroCache_deletesOwnCacheFilesOnly() {
        val context = RuntimeEnvironment.getApplication()
        val tempFile = java.io.File(context.cacheDir, "test_gb_cache.tmp").apply {
            writeBytes(ByteArray(2048))
        }
        assertTrue(tempFile.exists())
        val freed = GameBoosterEngine.clearMaestroCache(context)
        assertTrue(freed >= 2048L)
        assertFalse(tempFile.exists())
    }
}
