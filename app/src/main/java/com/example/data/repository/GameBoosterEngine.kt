package com.example.data.repository

import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.NotificationManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.media.AudioManager
import android.os.Build
import android.os.Environment
import android.os.Process
import android.os.StatFs
import android.provider.Settings
import android.view.Display
import com.example.data.model.BackgroundAppInfo
import com.example.data.model.BoostLogEntry
import com.example.data.model.BoostRestoreSnapshot
import com.example.data.model.DeviceQuickStats
import com.example.data.model.GameBoostMethod
import com.example.data.model.GameBoostProfile
import com.example.data.model.GameBoosterPermissionStatus
import com.example.data.model.GameBoosterSettings
import com.example.data.model.GameBoosterTier
import com.example.data.model.GameProfileConfig
import com.example.data.model.InstalledBoostApp
import com.example.data.model.ThermalGuardDecision
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Built-in real Game Booster engine (NOT a Magisk/KernelSU/APatch module).
 * Supports Maestro-SU, Magisk SU, KernelSU SU, APatch SU, ClockworkMod SU,
 * and limited non-root Shizuku fallback. Never overclocks above stock max.
 */
object GameBoosterEngine {

    const val THERMAL_THROTTLE_C = 45.0f
    const val THERMAL_CUTOFF_C = 48.0f
    const val MAX_LOG_ENTRIES = 150
    const val NO_ROOT_BADGE = "No-Root Mode - Basic Optimizations Only"
    const val SHIZUKU_ROOT_BANNER = "Root for FULL Booster - CPU/GPU/Thermal require Root"
    const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    const val SHIZUKU_MARKET_URI = "market://details?id=$SHIZUKU_PACKAGE"
    const val SHIZUKU_HTTPS_URI = "https://play.google.com/store/apps/details?id=$SHIZUKU_PACKAGE"
    private const val SESSION_TIMEOUT_MS = 600_000 // 10 minutes while gaming

    fun detectTier(
        isRooted: Boolean,
        shizukuReady: Boolean,
        adbReady: Boolean = false
    ): GameBoosterTier = when {
        isRooted -> GameBoosterTier.ROOT
        shizukuReady -> GameBoosterTier.SHIZUKU
        adbReady -> GameBoosterTier.ADB
        else -> GameBoosterTier.NO_ROOT
    }

    fun isShizukuInstalled(context: Context): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= 33) {
            context.packageManager.getPackageInfo(
                SHIZUKU_PACKAGE,
                PackageManager.PackageInfoFlags.of(0)
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
        }
        true
    }.getOrDefault(false)

    fun checkPermissions(context: Context): GameBoosterPermissionStatus {
        val canOverlay = runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)
        val dndGranted = runCatching {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm?.isNotificationPolicyAccessGranted == true
        }.getOrDefault(false)
        val canWriteSettings = runCatching { Settings.System.canWrite(context) }.getOrDefault(false)
        val usageGranted = hasUsageStatsPermission(context)
        return GameBoosterPermissionStatus(
            canDrawOverlays = canOverlay,
            dndAccessGranted = dndGranted,
            canWriteSettings = canWriteSettings,
            usageAccessGranted = usageGranted
        )
    }

    fun hasUsageStatsPermission(context: Context): Boolean = runCatching {
        val appOps = context.getSystemService(AppOpsManager::class.java) ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        mode == AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    fun readDeviceQuickStats(context: Context): DeviceQuickStats {
        var availRam = 0L
        var totalRam = 0L
        runCatching {
            val am = context.getSystemService(ActivityManager::class.java)
            val mi = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(mi)
            availRam = (mi.availMem / (1024L * 1024L)).coerceAtLeast(0L)
            totalRam = (mi.totalMem / (1024L * 1024L)).coerceAtLeast(0L)
        }
        var freeStorage = 0L
        var totalStorage = 0L
        runCatching {
            val stat = StatFs(Environment.getDataDirectory().path)
            freeStorage = (stat.availableBytes / (1024L * 1024L)).coerceAtLeast(0L)
            totalStorage = (stat.totalBytes / (1024L * 1024L)).coerceAtLeast(0L)
        }
        val cacheBytes = dirSizeBytes(context.cacheDir) +
            (context.externalCacheDir?.let(::dirSizeBytes) ?: 0L)
        return DeviceQuickStats(
            availRamMb = availRam,
            totalRamMb = totalRam,
            freeStorageMb = freeStorage,
            totalStorageMb = totalStorage,
            maestroCacheBytes = cacheBytes
        )
    }

    private fun dirSizeBytes(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        return runCatching {
            dir.walkTopDown().filter { it.isFile }.sumOf { it.length().coerceAtLeast(0L) }
        }.getOrDefault(0L)
    }

    fun clearMaestroCache(context: Context): Long {
        val before = dirSizeBytes(context.cacheDir) +
            (context.externalCacheDir?.let(::dirSizeBytes) ?: 0L)
        runCatching { context.cacheDir?.listFiles()?.forEach { it.deleteRecursively() } }
        runCatching { context.externalCacheDir?.listFiles()?.forEach { it.deleteRecursively() } }
        val after = dirSizeBytes(context.cacheDir) +
            (context.externalCacheDir?.let(::dirSizeBytes) ?: 0L)
        return (before - after).coerceAtLeast(0L)
    }

    suspend fun loadBackgroundAppSuggestions(
        context: Context,
        targetPkg: String?,
        existingApps: List<InstalledBoostApp>
    ): List<BackgroundAppInfo> = withContext(Dispatchers.IO) {
        val launcherPkg = getDefaultLauncherPackage(context)
        val usageMap: Map<String, Long> = if (hasUsageStatsPermission(context)) {
            runCatching {
                val usm = context.getSystemService(UsageStatsManager::class.java)
                val end = System.currentTimeMillis()
                val start = end - 60 * 60 * 1000L // past 1 hour
                usm?.queryUsageStats(UsageStatsManager.INTERVAL_BEST, start, end)
                    ?.associate { it.packageName to it.lastTimeUsed }
                    .orEmpty()
            }.getOrDefault(emptyMap())
        } else {
            emptyMap()
        }

        val candidates = existingApps.filter { app ->
            app.packageName != context.packageName &&
                app.packageName != targetPkg &&
                app.packageName != launcherPkg &&
                app.packageName != SHIZUKU_PACKAGE
        }
        candidates
            .map { app ->
                BackgroundAppInfo(
                    packageName = app.packageName,
                    appLabel = app.appLabel,
                    isGame = app.isGame,
                    lastUsedMs = usageMap[app.packageName] ?: 0L
                )
            }
            .sortedWith(
                compareByDescending<BackgroundAppInfo> { it.lastUsedMs }
                    .thenBy { it.isGame }
                    .thenBy { it.appLabel.lowercase() }
            )
            .take(8)
    }

    fun getDefaultLauncherPackage(context: Context): String? = runCatching {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val info = if (Build.VERSION.SDK_INT >= 33) {
            context.packageManager.resolveActivity(
                intent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        }
        info?.activityInfo?.packageName
    }.getOrNull()

    /**
     * Collects non-system user-installed apps safe to suspend via Shizuku.
     * STRICTLY excludes system apps, the launcher, Rooting Maestro itself, Shizuku, and the target game.
     */
    fun collectSuspendableUserApps(
        context: Context,
        targetPkg: String
    ): List<String> {
        val pm = context.packageManager
        val launcherPkg = getDefaultLauncherPackage(context)
        val installed = runCatching {
            if (Build.VERSION.SDK_INT >= 33) {
                pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledApplications(0)
            }
        }.getOrDefault(emptyList())

        val ownPkg = context.packageName
        return installed.mapNotNull { ai ->
            val pkg = ai.packageName ?: return@mapNotNull null
            if (!isPackageValid(pkg)) return@mapNotNull null
            val isSystem = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0 ||
                (ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
            if (isSystem) return@mapNotNull null
            if (pkg == ownPkg || pkg == targetPkg || pkg == launcherPkg || pkg == SHIZUKU_PACKAGE) {
                return@mapNotNull null
            }
            if (isAndroidGame(ai)) return@mapNotNull null
            pkg
        }.distinct().take(24)
    }

    /**
     * Checks whether [targetPkg] is currently the foreground app using public UsageStatsManager.
     * Returns null if Usage Access permission is not granted.
     */
    fun isForegroundPackageViaUsageStats(context: Context, targetPkg: String): Boolean? {
        if (!hasUsageStatsPermission(context)) return null
        return runCatching {
            val usm = context.getSystemService(UsageStatsManager::class.java) ?: return null
            val end = System.currentTimeMillis()
            val start = end - 120_000L
            val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, end)
            val top = stats?.maxByOrNull { it.lastTimeUsed } ?: return null
            if (top.lastTimeUsed <= 0L) null else top.packageName == targetPkg
        }.getOrNull()
    }

    val MAX_FPS_METHODS: Set<GameBoostMethod> = GameBoostMethod.entries.toSet()

    val BALANCED_METHODS: Set<GameBoostMethod> = setOf(
        GameBoostMethod.CPU_GOVERNOR,
        GameBoostMethod.CPU_MIN_FREQ,
        GameBoostMethod.GPU_MIN_FREQ,
        GameBoostMethod.RAM_KILL_BG,
        GameBoostMethod.RAM_DROP_CACHES,
        GameBoostMethod.THERMAL_GUARD,
        GameBoostMethod.NET_FLUSH_DNS,
        GameBoostMethod.SYS_DISABLE_DOZE,
        GameBoostMethod.SYS_AUTO_DND
    )

    val BATTERY_SAVER_METHODS: Set<GameBoostMethod> = setOf(
        GameBoostMethod.RAM_DROP_CACHES,
        GameBoostMethod.THERMAL_GUARD,
        GameBoostMethod.NET_PAUSE_SYNC,
        GameBoostMethod.SYS_DISABLE_DOZE,
        GameBoostMethod.SYS_AUTO_DND
    )

    fun methodsForProfile(
        profile: GameBoostProfile,
        customMethodIds: Set<String>
    ): Set<GameBoostMethod> = when (profile) {
        GameBoostProfile.MAX_FPS -> MAX_FPS_METHODS
        GameBoostProfile.BALANCED -> BALANCED_METHODS
        GameBoostProfile.BATTERY_SAVER -> BATTERY_SAVER_METHODS
        GameBoostProfile.CUSTOM -> GameBoostMethod.entries.filter { it.id in customMethodIds }.toSet()
    }

    /**
     * Filters requested methods based on verified runtime privilege.
     * In Shizuku (non-root) mode, CPU/GPU/Thermal/Network-DNS root tweaks are strictly excluded.
     */
    fun effectiveMethods(
        profile: GameBoostProfile,
        customMethodIds: Set<String>,
        isRooted: Boolean
    ): Set<GameBoostMethod> {
        val base = methodsForProfile(profile, customMethodIds)
        return if (isRooted) base else base.filter { !it.requiresRoot }.toSet()
    }

    /**
     * Maestro Thermal Guard hard safety cut-offs:
     * - > 48°C: disable boost + restore original values + warn
     * - > 45°C: reduce boost to Balanced
     * - <= 45°C: keep active profile
     */
    fun evaluateThermalGuard(tempC: Float?): ThermalGuardDecision {
        if (tempC == null) return ThermalGuardDecision.KEEP
        return when {
            tempC > THERMAL_CUTOFF_C -> ThermalGuardDecision.EMERGENCY_RESTORE
            tempC > THERMAL_THROTTLE_C -> ThermalGuardDecision.THROTTLE_TO_BALANCED
            else -> ThermalGuardDecision.KEEP
        }
    }

    /**
     * Calculates a safe slightly-raised CPU/GPU min frequency strictly bounded below stock max.
     * NEVER overclocks above stock max.
     */
    fun computeSafeBoostMinFreq(
        stockMinKhz: Long,
        stockMaxKhz: Long,
        profile: GameBoostProfile
    ): Long {
        if (stockMaxKhz <= 0L || stockMinKhz <= 0L || stockMinKhz >= stockMaxKhz) return stockMinKhz
        val ratio = when (profile) {
            GameBoostProfile.MAX_FPS -> 0.55
            GameBoostProfile.BALANCED -> 0.30
            GameBoostProfile.BATTERY_SAVER -> 0.0
            GameBoostProfile.CUSTOM -> 0.35
        }
        val candidate = stockMinKhz + ((stockMaxKhz - stockMinKhz) * ratio).toLong()
        val safeCeiling = (stockMaxKhz * 0.85).toLong().coerceAtLeast(stockMinKhz)
        return candidate.coerceIn(stockMinKhz, safeCeiling)
    }

    fun readCurrentTempC(context: Context): Float? {
        return runCatching {
            val report = BatteryDiagnosticsEngine.inspect(context)
            report.temperatureC
        }.getOrNull()
    }

    fun readMaxSupportedRefreshRate(context: Context): Float {
        return runCatching {
            val dm = context.getSystemService(DisplayManager::class.java)
            val display = dm?.getDisplay(Display.DEFAULT_DISPLAY)
            val modes = display?.supportedModes
            modes?.maxOfOrNull { it.refreshRate } ?: 60f
        }.getOrDefault(60f)
    }

    /**
     * Detects whether Android explicitly classifies [appInfo] as a game:
     * - API 26+: `appInfo.category == ApplicationInfo.CATEGORY_GAME`
     * - All APIs (legacy): `(appInfo.flags and ApplicationInfo.FLAG_IS_GAME) != 0`
     *
     * Never uses a hardcoded package/name list.
     */
    fun isAndroidGame(appInfo: ApplicationInfo, sdkInt: Int = Build.VERSION.SDK_INT): Boolean {
        val isCategoryGame = sdkInt >= Build.VERSION_CODES.O &&
            appInfo.category == ApplicationInfo.CATEGORY_GAME
        @Suppress("DEPRECATION")
        val hasLegacyGameFlag = (appInfo.flags and ApplicationInfo.FLAG_IS_GAME) != 0
        return isCategoryGame || hasLegacyGameFlag
    }

    /**
     * Returns true for user-installed apps (excludes preinstalled system apps like
     * Camera, Play Store, and OEM Phone Manager).
     */
    fun isUserInstalledApp(appInfo: ApplicationInfo): Boolean =
        (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) == 0

    suspend fun loadLaunchableApps(context: Context): List<InstalledBoostApp> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val installedApps = runCatching {
            if (Build.VERSION.SDK_INT >= 33) {
                pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledApplications(0)
            }
        }.getOrDefault(emptyList())

        val ownPkg = context.packageName
        installedApps.mapNotNull { ai ->
            val pkg = ai.packageName ?: return@mapNotNull null
            if (pkg == ownPkg) return@mapNotNull null
            val isGame = isAndroidGame(ai)
            val isUserApp = isUserInstalledApp(ai)
            // Exclude system apps (Camera, Play Store, Phone Manager, etc.) unless Android marks them as games.
            if (!isUserApp && !isGame) return@mapNotNull null
            // Only show launchable apps.
            if (pm.getLaunchIntentForPackage(pkg) == null) return@mapNotNull null
            val label = runCatching { pm.getApplicationLabel(ai).toString() }
                .getOrDefault(pkg)
                .ifBlank { pkg }
            InstalledBoostApp(
                packageName = pkg,
                appLabel = label,
                isGame = isGame
            )
        }
            .distinctBy { it.packageName }
            .sortedWith(compareByDescending<InstalledBoostApp> { it.isGame }.thenBy { it.appLabel.lowercase() })
    }

    fun isPackageValid(pkg: String): Boolean =
        Regex("^[A-Za-z0-9._]+$").matches(pkg) && !pkg.contains("..")

    internal suspend fun isGameProcessRunning(
        packageName: String,
        isRooted: Boolean,
        shizukuReady: Boolean,
        suPath: String?,
        execRoot: (String) -> ShellExecOut,
        execShizuku: (String) -> ShellExecOut
    ): Boolean = withContext(Dispatchers.IO) {
        if (!isPackageValid(packageName)) return@withContext false
        val cmd = "pidof ${shellSingleQuote(packageName)} 2>/dev/null"
        val res = when {
            isRooted -> execRoot(cmd)
            shizukuReady -> execShizuku(cmd)
            else -> return@withContext false
        }
        res.exitCode == 0 && res.stdout.trim().isNotEmpty()
    }

    /**
     * Applies PID-dependent tweaks (CPU affinity + OOM/LMK lock) once a launched game's process
     * actually exists on cold start. Returns an updated snapshot and new log entries.
     */
    internal suspend fun applyPostLaunchProcessTweaks(
        snapshot: BoostRestoreSnapshot,
        requestedMethods: Set<GameBoostMethod>,
        isRooted: Boolean,
        safeguardEnabled: Boolean = true,
        execRoot: (String) -> ShellExecOut
    ): Pair<BoostRestoreSnapshot, List<BoostLogEntry>> = withContext(Dispatchers.IO) {
        if (!isRooted || !isPackageValid(snapshot.packageName)) {
            return@withContext snapshot to emptyList()
        }
        val needAffinity = GameBoostMethod.CPU_AFFINITY in requestedMethods &&
            GameBoostMethod.CPU_AFFINITY.id !in snapshot.appliedMethods
        val needLmk = GameBoostMethod.RAM_LMK_LOCK in requestedMethods &&
            GameBoostMethod.RAM_LMK_LOCK.id !in snapshot.appliedMethods
        if (!needAffinity && !needLmk) {
            return@withContext snapshot to emptyList()
        }

        val pid = execRoot("pidof ${shellSingleQuote(snapshot.packageName)} 2>/dev/null")
            .stdout.trim().split(Regex("\\s+")).firstOrNull().orEmpty()
        val pidInt = pid.toIntOrNull()
        if (pid.isEmpty() || pidInt == null) {
            return@withContext snapshot to emptyList()
        }

        val cmdline = execRoot("cat /proc/$pid/cmdline 2>/dev/null").stdout
        val saved = snapshot.savedValues.toMutableMap()
        val applied = snapshot.appliedMethods.toMutableSet()
        val logs = mutableListOf<BoostLogEntry>()
        var seq = System.currentTimeMillis()

        if (needAffinity) {
            if (!GameBoosterSafeguard.isCriticalProcess(pidInt, cmdline, null)) {
                val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
                val bigMask = if (cores >= 8) "f0" else if (cores >= 4) "0c" else "0f"
                val cmd = "taskset -p $bigMask $pid 2>/dev/null || true"
                if (GameBoosterSafeguard.validatePrivilegedCommand(cmd).allowed) {
                    execRoot(cmd)
                    applied += GameBoostMethod.CPU_AFFINITY.id
                    logs += BoostLogEntry(
                        id = ++seq,
                        timestampMs = System.currentTimeMillis(),
                        packageName = snapshot.packageName,
                        category = "CPU",
                        target = "PID $pid affinity",
                        oldValue = "all cores",
                        newValue = "big mask 0x$bigMask",
                        action = "APPLIED (post-launch)",
                        backendLabel = snapshot.backendLabel
                    )
                }
            }
        }
        if (needLmk) {
            val oldAdjRaw = execRoot("cat /proc/$pid/oom_score_adj 2>/dev/null").stdout.trim()
            val oldAdjInt = oldAdjRaw.toIntOrNull()
            val desiredAdj = -800
            val oomCheck = GameBoosterSafeguard.validateOomScoreAdj(
                pid = pidInt,
                cmdline = cmdline,
                currentOomScoreAdj = oldAdjInt,
                desiredOomScoreAdj = desiredAdj,
                safeguardEnabled = safeguardEnabled
            )
            if (oldAdjRaw.isNotEmpty() && oomCheck.allowed) {
                saved["oom_pid_$pid"] = oldAdjRaw
                execRoot("echo ${oomCheck.value} > /proc/$pid/oom_score_adj 2>/dev/null || true")
                applied += GameBoostMethod.RAM_LMK_LOCK.id
                logs += BoostLogEntry(
                    id = ++seq,
                    timestampMs = System.currentTimeMillis(),
                    packageName = snapshot.packageName,
                    category = "RAM",
                    target = "oom_score_adj ($pid)",
                    oldValue = oldAdjRaw,
                    newValue = "${oomCheck.value} (LMK protected)",
                    action = "APPLIED (post-launch)",
                    backendLabel = snapshot.backendLabel
                )
            } else if (!oomCheck.allowed) {
                logs += BoostLogEntry(
                    id = ++seq,
                    timestampMs = System.currentTimeMillis(),
                    packageName = snapshot.packageName,
                    category = "Safeguard",
                    target = "oom_score_adj ($pid)",
                    oldValue = oldAdjRaw.ifBlank { "unknown" },
                    newValue = oomCheck.reason ?: "Blocked by Safeguard",
                    action = "BLOCKED",
                    backendLabel = snapshot.backendLabel
                )
            }
        }
        snapshot.copy(savedValues = saved, appliedMethods = applied) to logs
    }

    data class BoostApplyResult(
        val snapshot: BoostRestoreSnapshot,
        val logEntries: List<BoostLogEntry>,
        val summary: String
    )

    internal suspend fun applyBoost(
        context: Context,
        config: GameProfileConfig,
        isRooted: Boolean,
        shizukuReady: Boolean,
        backendLabel: String,
        settings: GameBoosterSettings = GameBoosterSettings(),
        safeguardEnabled: Boolean = true,
        suspendableApps: List<String>? = null,
        execRoot: (String) -> ShellExecOut,
        execShizuku: (String) -> ShellExecOut,
        adbReady: Boolean = false,
        execAdb: (String) -> ShellExecOut = execShizuku
    ): BoostApplyResult = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val tier = detectTier(isRooted, shizukuReady, adbReady)
        val saved = mutableMapOf<String, String>()
        val applied = mutableSetOf<String>()
        val logs = mutableListOf<BoostLogEntry>()
        var seq = now
        val methods = effectiveMethods(config.profile, config.customMethods, isRooted)
        val execShell: (String) -> ShellExecOut = if (tier == GameBoosterTier.ADB) execAdb else execShizuku
        val exec: (String) -> ShellExecOut = if (isRooted) execRoot else execShell
        val pkg = config.packageName

        fun logChange(cat: String, target: String, oldVal: String, newVal: String, action: String = "APPLIED") {
            logs += BoostLogEntry(
                id = ++seq,
                timestampMs = System.currentTimeMillis(),
                packageName = pkg,
                category = cat,
                target = target,
                oldValue = oldVal.ifBlank { "default" },
                newValue = newVal,
                action = action,
                backendLabel = backendLabel
            )
        }

        // --- Tier 1 (Public Android APIs) — runs cleanly in No-Root and complements ADB/Shizuku/Root ---
        if (settings.dndEnabled && !isRooted && !shizukuReady && !adbReady) {
            val nm = runCatching { context.getSystemService(NotificationManager::class.java) }.getOrNull()
            if (nm != null && nm.isNotificationPolicyAccessGranted) {
                runCatching {
                    val prevFilter = nm.currentInterruptionFilter
                    saved["nr_dnd_filter"] = prevFilter.toString()
                    nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
                    applied += "nr_dnd"
                    logChange("System", "Do Not Disturb (API)", "filter=$prevFilter", "PRIORITY")
                }
            } else {
                logChange("System", "Do Not Disturb (API)", "skipped", "Grant DND access in Settings", action = "SKIPPED")
            }
        }

        if (settings.displayLockEnabled) {
            val canWrite = runCatching { Settings.System.canWrite(context) }.getOrDefault(false)
            if (canWrite) {
                val cr = context.contentResolver
                runCatching {
                    val oldMode = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE)
                    saved["nr_brightness_mode"] = oldMode.toString()
                    Settings.System.putInt(
                        cr,
                        Settings.System.SCREEN_BRIGHTNESS_MODE,
                        Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                    )
                    applied += "nr_brightness_lock"
                    logChange("Display", "Auto-Brightness", "mode=$oldMode", "MANUAL (locked)")
                }
                runCatching {
                    val oldRot = Settings.System.getInt(cr, Settings.System.ACCELEROMETER_ROTATION)
                    saved["nr_auto_rotate"] = oldRot.toString()
                    Settings.System.putInt(cr, Settings.System.ACCELEROMETER_ROTATION, 0)
                    applied += "nr_rotate_lock"
                    logChange("Display", "Auto-Rotate", if (oldRot == 1) "ON" else "OFF", "OFF (locked)")
                }
                runCatching {
                    val oldTimeout = Settings.System.getInt(cr, Settings.System.SCREEN_OFF_TIMEOUT)
                    saved["nr_screen_timeout"] = oldTimeout.toString()
                    val targetTimeout = maxOf(oldTimeout, SESSION_TIMEOUT_MS)
                    if (targetTimeout != oldTimeout) {
                        Settings.System.putInt(cr, Settings.System.SCREEN_OFF_TIMEOUT, targetTimeout)
                        applied += "nr_screen_timeout"
                        logChange("Display", "Screen Timeout", "${oldTimeout / 1000}s", "${targetTimeout / 1000}s")
                    }
                }
            } else {
                logChange("Display", "Display Lock (Settings.System)", "skipped", "Grant Modify System Settings", action = "SKIPPED")
            }
        }

        if (tier == GameBoosterTier.NO_ROOT) {
            // Safe, modest media volume bump (capped at 85% max) & own-cache cleanup
            runCatching {
                val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                if (am != null) {
                    val curVol = am.getStreamVolume(AudioManager.STREAM_MUSIC)
                    val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                    val capVol = (maxVol * 0.85f).toInt().coerceAtLeast(curVol)
                    val nextVol = (curVol + 2).coerceAtMost(capVol)
                    if (nextVol > curVol) {
                        saved["nr_media_volume"] = curVol.toString()
                        am.setStreamVolume(AudioManager.STREAM_MUSIC, nextVol, 0)
                        applied += "nr_media_volume"
                        logChange("Audio", "Media Volume", "$curVol/$maxVol", "$nextVol/$maxVol")
                    }
                }
            }
            val cleared = clearMaestroCache(context)
            if (cleared > 0L) {
                applied += "nr_own_cache"
                logChange("Storage", "Maestro cache", "${cleared / 1024} KB", "cleared (own app only)")
            }
        }

        if (isRooted) {
            val liveTemp = readCurrentTempC(context)
            val thermalDecision = evaluateThermalGuard(liveTemp)

            fun safeExecRoot(cmd: String): ShellExecOut {
                val guard = GameBoosterSafeguard.validatePrivilegedCommand(cmd)
                if (!guard.allowed) {
                    logChange("Safeguard", "Thermal/Path Guard", "blocked", guard.reason ?: "Rejected", action = "BLOCKED")
                    return ShellExecOut(exitCode = 1, stdout = "", stderr = guard.reason.orEmpty())
                }
                return execRoot(cmd)
            }

            if (GameBoostMethod.CPU_GOVERNOR in methods) {
                val govDump = safeExecRoot(
                    "for d in /sys/devices/system/cpu/cpu[0-9]*; do " +
                        "c=\$(basename \"\$d\"); " +
                        "gf=\"\$d/cpufreq/scaling_governor\"; " +
                        "af=\"\$d/cpufreq/scaling_available_governors\"; " +
                        "if [ -r \"\$gf\" ]; then " +
                        "echo \"GOV|\$c|\$(cat \"\$gf\" 2>/dev/null | tr -d '\\r\\n')|\$(cat \"\$af\" 2>/dev/null | tr -d '\\r\\n')\"; " +
                        "fi; done"
                ).stdout
                var changedAny = false
                govDump.lineSequence().forEach { line ->
                    val parts = line.trim().split('|')
                    if (parts.size >= 4 && parts[0] == "GOV") {
                        val cpuName = parts[1].trim()
                        val curGov = parts[2].trim()
                        val avail = parts[3].trim().split(Regex("\\s+")).filter { it.isNotBlank() }
                        if (cpuName.matches(Regex("^cpu[0-9]+$")) && curGov.isNotEmpty()) {
                            val validation = GameBoosterSafeguard.validateGovernorSelection(
                                profile = config.profile,
                                currentGovernor = curGov,
                                availableGovernors = avail,
                                thermalDecision = thermalDecision,
                                safeguardEnabled = safeguardEnabled
                            )
                            if (validation.allowed && validation.value != null) {
                                val chosen = validation.value
                                saved["cpu_gov_$cpuName"] = curGov
                                safeExecRoot("[ -w /sys/devices/system/cpu/$cpuName/cpufreq/scaling_governor ] && echo ${shellSingleQuote(chosen)} > /sys/devices/system/cpu/$cpuName/cpufreq/scaling_governor")
                                if (!changedAny) {
                                    logChange("CPU", "$cpuName scaling_governor", curGov, chosen)
                                    changedAny = true
                                }
                            } else if (!changedAny && !validation.allowed) {
                                logChange("Safeguard", "$cpuName scaling_governor", curGov, validation.reason ?: "Blocked", action = "BLOCKED")
                            }
                        }
                    }
                }
                if (changedAny) {
                    applied += GameBoostMethod.CPU_GOVERNOR.id
                }
            }

            if (GameBoostMethod.CPU_MIN_FREQ in methods) {
                val freqDump = safeExecRoot(
                    "for d in /sys/devices/system/cpu/cpu[0-9]*; do " +
                        "c=\$(basename \"\$d\"); " +
                        "mnf=\"\$d/cpufreq/scaling_min_freq\"; " +
                        "mxf=\"\$d/cpufreq/scaling_max_freq\"; " +
                        "avf=\"\$d/cpufreq/scaling_available_frequencies\"; " +
                        "if [ -r \"\$mnf\" ] && [ -r \"\$mxf\" ]; then " +
                        "echo \"FRQ|\$c|\$(cat \"\$mnf\" 2>/dev/null | tr -d '\\r\\n')|\$(cat \"\$mxf\" 2>/dev/null | tr -d '\\r\\n')|\$(cat \"\$avf\" 2>/dev/null | tr -d '\\r\\n')\"; " +
                        "fi; done"
                ).stdout
                var raisedAnyCluster = false
                freqDump.lineSequence().forEach { line ->
                    val parts = line.trim().split('|')
                    if (parts.size >= 4 && parts[0] == "FRQ") {
                        val cpuName = parts[1].trim()
                        val minRaw = parts[2].trim().toLongOrNull()
                        val maxRaw = parts[3].trim().toLongOrNull()
                        val availFreqs = parts.getOrNull(4).orEmpty()
                            .trim().split(Regex("\\s+")).mapNotNull { it.toLongOrNull() }
                        if (cpuName.matches(Regex("^cpu[0-9]+$")) && minRaw != null && maxRaw != null && minRaw < maxRaw) {
                            val targetBoost = computeSafeBoostMinFreq(minRaw, maxRaw, config.profile)
                            val check = GameBoosterSafeguard.validateSafeMinFreq(
                                requestedMinKhz = targetBoost,
                                stockMinKhz = minRaw,
                                stockMaxKhz = maxRaw,
                                availableFreqs = availFreqs,
                                thermalDecision = thermalDecision,
                                safeguardEnabled = safeguardEnabled
                            )
                            if (check.allowed && check.value != null && check.value > minRaw) {
                                saved["cpu_min_freq_$cpuName"] = minRaw.toString()
                                safeExecRoot(
                                    "if [ -w /sys/devices/system/cpu/$cpuName/cpufreq/scaling_min_freq ]; then " +
                                        "echo ${check.value} > /sys/devices/system/cpu/$cpuName/cpufreq/scaling_min_freq; fi"
                                )
                                raisedAnyCluster = true
                                logChange(
                                    "CPU",
                                    "$cpuName scaling_min_freq",
                                    "${minRaw / 1000} MHz",
                                    "${check.value / 1000} MHz (<= stock max)"
                                )
                            } else if (!check.allowed && !raisedAnyCluster) {
                                logChange("Safeguard", "$cpuName min_freq", "${minRaw / 1000} MHz", check.reason ?: "Blocked", action = "BLOCKED")
                            }
                        }
                    }
                }
                if (raisedAnyCluster) {
                    applied += GameBoostMethod.CPU_MIN_FREQ.id
                }
            }

            if (GameBoostMethod.GPU_MIN_FREQ in methods) {
                val kgslMinPath = "/sys/class/kgsl/kgsl-3d0/devfreq/min_freq"
                val kgslMaxPath = "/sys/class/kgsl/kgsl-3d0/devfreq/max_freq"
                val kgslAvailPath = "/sys/class/kgsl/kgsl-3d0/devfreq/available_frequencies"
                val curGpuMin = safeExecRoot("cat $kgslMinPath 2>/dev/null").stdout.trim().toLongOrNull()
                val curGpuMax = safeExecRoot("cat $kgslMaxPath 2>/dev/null").stdout.trim().toLongOrNull()
                val gpuAvail = safeExecRoot("cat $kgslAvailPath 2>/dev/null").stdout
                    .trim().split(Regex("\\s+")).mapNotNull { it.toLongOrNull() }
                if (curGpuMin != null && curGpuMax != null && curGpuMin < curGpuMax) {
                    val requestedGpu = computeSafeBoostMinFreq(curGpuMin, curGpuMax, config.profile)
                    val check = GameBoosterSafeguard.validateSafeMinFreq(
                        requestedMinKhz = requestedGpu,
                        stockMinKhz = curGpuMin,
                        stockMaxKhz = curGpuMax,
                        availableFreqs = gpuAvail,
                        thermalDecision = thermalDecision,
                        safeguardEnabled = safeguardEnabled
                    )
                    if (check.allowed && check.value != null && check.value > curGpuMin) {
                        saved["gpu_min_freq"] = curGpuMin.toString()
                        safeExecRoot("[ -w $kgslMinPath ] && echo ${check.value} > $kgslMinPath")
                        applied += GameBoostMethod.GPU_MIN_FREQ.id
                        logChange("GPU", "kgsl min_freq", curGpuMin.toString(), "${check.value} (stock max unchanged)")
                    } else if (!check.allowed) {
                        logChange("Safeguard", "kgsl min_freq", curGpuMin.toString(), check.reason ?: "Blocked", action = "BLOCKED")
                    }
                }
            }

            if (GameBoostMethod.GPU_FORCE_RENDER in methods) {
                val oldProp = safeExecRoot("getprop debug.hwui.renderer 2>/dev/null").stdout.trim()
                saved["gpu_hwui_renderer"] = oldProp
                safeExecRoot("setprop debug.hwui.renderer skiagl 2>/dev/null || true")
                applied += GameBoostMethod.GPU_FORCE_RENDER.id
                logChange("GPU", "debug.hwui.renderer", oldProp.ifBlank { "default" }, "skiagl")
            }

            if (GameBoostMethod.CPU_AFFINITY in methods && isPackageValid(pkg)) {
                val pid = safeExecRoot("pidof ${shellSingleQuote(pkg)} 2>/dev/null").stdout.trim().split(" ").firstOrNull().orEmpty()
                val pidInt = pid.toIntOrNull()
                if (pid.isNotEmpty() && pidInt != null) {
                    val cmdline = safeExecRoot("cat /proc/$pid/cmdline 2>/dev/null").stdout
                    if (!GameBoosterSafeguard.isCriticalProcess(pidInt, cmdline, null)) {
                        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
                        val bigMask = if (cores >= 8) "f0" else if (cores >= 4) "0c" else "0f"
                        safeExecRoot("taskset -p $bigMask $pid 2>/dev/null || true")
                        applied += GameBoostMethod.CPU_AFFINITY.id
                        logChange("CPU", "PID $pid affinity", "all cores", "big mask 0x$bigMask")
                    }
                }
            }

            if (GameBoostMethod.RAM_LMK_LOCK in methods && isPackageValid(pkg)) {
                val pid = safeExecRoot("pidof ${shellSingleQuote(pkg)} 2>/dev/null").stdout.trim().split(" ").firstOrNull().orEmpty()
                val pidInt = pid.toIntOrNull()
                if (pid.isNotEmpty() && pidInt != null) {
                    val cmdline = safeExecRoot("cat /proc/$pid/cmdline 2>/dev/null").stdout
                    val oldAdjRaw = safeExecRoot("cat /proc/$pid/oom_score_adj 2>/dev/null").stdout.trim()
                    val oomCheck = GameBoosterSafeguard.validateOomScoreAdj(
                        pid = pidInt,
                        cmdline = cmdline,
                        currentOomScoreAdj = oldAdjRaw.toIntOrNull(),
                        desiredOomScoreAdj = -800,
                        safeguardEnabled = safeguardEnabled
                    )
                    if (oldAdjRaw.isNotEmpty() && oomCheck.allowed) {
                        saved["oom_pid_$pid"] = oldAdjRaw
                        safeExecRoot("echo ${oomCheck.value} > /proc/$pid/oom_score_adj 2>/dev/null || true")
                        applied += GameBoostMethod.RAM_LMK_LOCK.id
                        logChange("RAM", "oom_score_adj ($pid)", oldAdjRaw, "${oomCheck.value} (LMK protected)")
                    } else if (!oomCheck.allowed) {
                        logChange("Safeguard", "oom_score_adj ($pid)", oldAdjRaw, oomCheck.reason ?: "Blocked", action = "BLOCKED")
                    }
                }
            }

            if (GameBoostMethod.NET_FLUSH_DNS in methods) {
                safeExecRoot("ndc resolver clearnetdns 2>/dev/null || ndc resolver flushdefaultif 2>/dev/null || true")
                applied += GameBoostMethod.NET_FLUSH_DNS.id
                logChange("Network", "DNS resolver cache", "cached", "flushed")
            }

            if (GameBoostMethod.NET_LOW_LATENCY_DNS in methods) {
                val oldMode = safeExecRoot("settings get global private_dns_mode 2>/dev/null").stdout.trim()
                val oldSpec = safeExecRoot("settings get global private_dns_specifier 2>/dev/null").stdout.trim()
                saved["private_dns_mode"] = oldMode
                saved["private_dns_specifier"] = oldSpec
                safeExecRoot("settings put global private_dns_mode hostname && settings put global private_dns_specifier one.one.one.one")
                applied += GameBoostMethod.NET_LOW_LATENCY_DNS.id
                logChange("Network", "Private DNS", "$oldMode/$oldSpec", "hostname/one.one.one.one")
            }

            if (GameBoostMethod.NET_PAUSE_SYNC in methods) {
                val oldSync = safeExecRoot("settings get global auto_sync 2>/dev/null").stdout.trim()
                saved["auto_sync"] = oldSync
                safeExecRoot("settings put global auto_sync 0 2>/dev/null || true")
                applied += GameBoostMethod.NET_PAUSE_SYNC.id
                logChange("Network", "Background auto-sync", oldSync.ifBlank { "1" }, "0 (paused)")
            }

            if (GameBoostMethod.THERMAL_GUARD in methods) {
                applied += GameBoostMethod.THERMAL_GUARD.id
                logChange(
                    "Thermal",
                    "Maestro Thermal Guard",
                    liveTemp?.let { String.format("%.1f °C", it) } ?: "monitoring",
                    if (safeguardEnabled) "ACTIVE (Safeguard ON • Hardware thermal protected)"
                    else "ACTIVE (Hardware thermal STILL protected)"
                )
            }
        }

        // Methods supported on BOTH Root AND non-root Shizuku
        if (isRooted || shizukuReady) {
            if (GameBoostMethod.RAM_KILL_BG in methods) {
                val ownPkg = context.packageName
                val launcherPkg = getDefaultLauncherPackage(context)
                val protectedSet = (GameBoosterSafeguard.PROTECTED_SYSTEM_PACKAGES + setOfNotNull(ownPkg, pkg, launcherPkg))
                    .joinToString("|") { shellSingleQuote(it) }
                exec(
                    "for p in \$(pm list packages -3 2>/dev/null | cut -d: -f2); do " +
                        "case \"\$p\" in $protectedSet) ;; *) am kill \"\$p\" 2>/dev/null || true ;; esac; " +
                        "done"
                )
                applied += GameBoostMethod.RAM_KILL_BG.id
                logChange("RAM", "Background 3rd-party apps", "running", "am kill (protected system apps skipped)")
            }

            if (GameBoostMethod.RAM_DROP_CACHES in methods) {
                if (isRooted) {
                    execRoot("sync && echo 1 > /proc/sys/vm/drop_caches 2>/dev/null || true")
                    logChange("RAM", "drop_caches", "pagecache", "1 (safe drop)")
                } else {
                    execShizuku("pm trim-caches 512M 2>/dev/null || true")
                    logChange("RAM", "pm trim-caches", "app caches", "trimmed (Shizuku)")
                }
                applied += GameBoostMethod.RAM_DROP_CACHES.id
            }

            if (GameBoostMethod.SYS_DISABLE_DOZE in methods && isPackageValid(pkg)) {
                saved["doze_pkg"] = pkg
                exec("dumpsys deviceidle whitelist +${shellSingleQuote(pkg)} 2>/dev/null || true")
                applied += GameBoostMethod.SYS_DISABLE_DOZE.id
                logChange("System", "Doze whitelist", "optimized", "+$pkg")
            }

            if (GameBoostMethod.SYS_AUTO_DND in methods && settings.dndEnabled) {
                val oldZen = exec("settings get global zen_mode 2>/dev/null").stdout.trim()
                saved["zen_mode"] = oldZen
                exec("cmd notification set_dnd priority 2>/dev/null || settings put global zen_mode 1 2>/dev/null || true")
                applied += GameBoostMethod.SYS_AUTO_DND.id
                logChange("System", "Do Not Disturb", oldZen.ifBlank { "0" }, "priority")
            }

            if (GameBoostMethod.SYS_MAX_REFRESH_RATE in methods) {
                val oldPeak = exec("settings get system peak_refresh_rate 2>/dev/null").stdout.trim()
                val oldMin = exec("settings get system min_refresh_rate 2>/dev/null").stdout.trim()
                val maxHz = readMaxSupportedRefreshRate(context)
                saved["peak_refresh_rate"] = oldPeak
                saved["min_refresh_rate"] = oldMin
                exec("settings put system peak_refresh_rate $maxHz && settings put system min_refresh_rate $maxHz")
                applied += GameBoostMethod.SYS_MAX_REFRESH_RATE.id
                logChange("System", "Refresh Rate", oldPeak.ifBlank { "auto" }, "${maxHz.toInt()} Hz")
            }
        }

        // --- Tier 2 (Shizuku / Local ADB non-root shell optimizations, uid=2000) ---
        if (tier == GameBoosterTier.SHIZUKU || tier == GameBoosterTier.ADB) {
            if (isPackageValid(pkg)) {
                val gmRes = execShell("cmd game mode performance ${shellSingleQuote(pkg)} 2>/dev/null")
                if (gmRes.exitCode == 0) {
                    saved["sh_game_mode_pkg"] = pkg
                    applied += "sh_game_mode"
                    logChange("System", "Game Mode (API 31+)", "standard", "performance ($pkg)")
                }
            }

            val animKeys = listOf(
                "window_animation_scale",
                "transition_animation_scale",
                "animator_duration_scale"
            )
            val animChanged = mutableListOf<String>()
            animKeys.forEach { key ->
                val oldVal = execShell("settings get global $key 2>/dev/null").stdout.trim()
                saved["sh_anim_$key"] = oldVal
                val putRes = execShell("settings put global $key 0.5 2>/dev/null")
                if (putRes.exitCode == 0) {
                    animChanged += key
                }
            }
            if (animChanged.isNotEmpty()) {
                applied += "sh_anim_scale"
                logChange("Display", "Animation Scales (${animChanged.size})", "saved", "0.5x")
            }

            if (settings.freezeBackgroundApps) {
                val ownPkg = context.packageName
                val launcherPkg = getDefaultLauncherPackage(context)
                val toSuspend = (suspendableApps ?: collectSuspendableUserApps(context, pkg))
                    .filter { p ->
                        isPackageValid(p) &&
                            p != ownPkg &&
                            p != pkg &&
                            p != launcherPkg &&
                            p != SHIZUKU_PACKAGE
                    }
                    .distinct()
                val suspended = mutableListOf<String>()
                toSuspend.forEach { p ->
                    val res = execShell("pm suspend --user 0 ${shellSingleQuote(p)} 2>/dev/null")
                    if (res.exitCode == 0) suspended += p
                }
                if (suspended.isNotEmpty()) {
                    saved["sh_suspended_pkgs"] = suspended.joinToString(",")
                    applied += "sh_suspend_bg"
                    logChange("RAM", "Suspend 3rd-party apps", "active", "${suspended.size} app(s) suspended")
                } else {
                    logChange("RAM", "Suspend 3rd-party apps", "none", "0 suspended (safe fallback)", action = "SKIPPED")
                }
            }

            if (settings.aotCompileGame && isPackageValid(pkg)) {
                val compileRes = execShell("cmd package compile -m speed ${shellSingleQuote(pkg)} 2>/dev/null")
                if (compileRes.exitCode == 0) {
                    applied += "sh_aot_compile"
                    logChange("CPU", "AOT compile (-m speed)", "default", pkg)
                } else {
                    logChange("CPU", "AOT compile (-m speed)", "skipped", "unsupported/denied", action = "SKIPPED")
                }
            }

            val dnsHint = execShell("settings get global private_dns_mode 2>/dev/null").stdout.trim()
            if (dnsHint.isNotBlank()) {
                logChange("Network", "Private DNS (hint)", dnsHint, "Read-only (edit in System Settings)", action = "INFO")
            }
        }

        val snapshot = BoostRestoreSnapshot(
            packageName = pkg,
            appLabel = config.appLabel,
            profile = config.profile,
            backendLabel = backendLabel,
            appliedAtMs = now,
            savedValues = saved,
            appliedMethods = applied,
            tier = tier
        )
        val summary = when (tier) {
            GameBoosterTier.NO_ROOT ->
                "No-Root session active for ${config.appLabel}: ${applied.size} basic optimization(s) applied."
            GameBoosterTier.ADB ->
                "ADB boost active for ${config.appLabel}: ${applied.size} uid=2000 optimization(s) applied."
            GameBoosterTier.SHIZUKU ->
                "Shizuku boost active for ${config.appLabel}: ${applied.size} shell optimization(s) applied."
            GameBoosterTier.ROOT ->
                "Applied ${applied.size} boost method(s) for ${config.appLabel} (${config.profile.title}) via $backendLabel."
        }
        BoostApplyResult(snapshot = snapshot, logEntries = logs, summary = summary)
    }

    internal suspend fun restoreBoost(
        snapshot: BoostRestoreSnapshot,
        reason: String,
        isRooted: Boolean,
        shizukuReady: Boolean,
        execRoot: (String) -> ShellExecOut,
        execShizuku: (String) -> ShellExecOut,
        context: Context? = null,
        adbReady: Boolean = false,
        execAdb: (String) -> ShellExecOut = execShizuku
    ): List<BoostLogEntry> = withContext(Dispatchers.IO) {
        val exec: (String) -> ShellExecOut = when {
            isRooted -> execRoot
            shizukuReady -> execShizuku
            adbReady || snapshot.tier == GameBoosterTier.ADB -> execAdb
            else -> execShizuku
        }
        val logs = mutableListOf<BoostLogEntry>()
        var seq = System.currentTimeMillis()
        val s = snapshot.savedValues

        fun logRestore(cat: String, target: String, restoredVal: String) {
            logs += BoostLogEntry(
                id = ++seq,
                timestampMs = System.currentTimeMillis(),
                packageName = snapshot.packageName,
                category = cat,
                target = target,
                oldValue = "boosted",
                newValue = restoredVal.ifBlank { "default" },
                action = "RESTORED ($reason)",
                backendLabel = snapshot.backendLabel
            )
        }

        if (isRooted) {
            val perCpuGovKeys = s.keys.filter { it.matches(Regex("^cpu_gov_cpu[0-9]+$")) }
            if (perCpuGovKeys.isNotEmpty()) {
                perCpuGovKeys.sorted().forEach { key ->
                    val cpuName = key.removePrefix("cpu_gov_")
                    val gov = s[key].orEmpty()
                    if (gov.isNotBlank()) {
                        execRoot("[ -w /sys/devices/system/cpu/$cpuName/cpufreq/scaling_governor ] && echo ${shellSingleQuote(gov)} > /sys/devices/system/cpu/$cpuName/cpufreq/scaling_governor")
                    }
                }
                logRestore("CPU", "scaling_governor (${perCpuGovKeys.size} cores)", "per-cluster original")
            } else {
                s["cpu_governor"]?.let { gov ->
                    execRoot(
                        "for g in /sys/devices/system/cpu/cpu*/cpufreq/scaling_governor; do " +
                            "[ -w \"\$g\" ] && echo ${shellSingleQuote(gov)} > \"\$g\"; done"
                    )
                    logRestore("CPU", "scaling_governor", gov)
                }
            }
            val perCpuFreqKeys = s.keys.filter { it.matches(Regex("^cpu_min_freq_cpu[0-9]+$")) }
            if (perCpuFreqKeys.isNotEmpty()) {
                perCpuFreqKeys.sorted().forEach { key ->
                    val cpuName = key.removePrefix("cpu_min_freq_")
                    val minF = s[key].orEmpty()
                    if (minF.isNotBlank()) {
                        execRoot("[ -w /sys/devices/system/cpu/$cpuName/cpufreq/scaling_min_freq ] && echo ${shellSingleQuote(minF)} > /sys/devices/system/cpu/$cpuName/cpufreq/scaling_min_freq")
                    }
                }
                logRestore("CPU", "scaling_min_freq (${perCpuFreqKeys.size} cores)", "per-cluster original")
            }
            s["cpu_min_freq"]?.let { minF ->
                execRoot("[ -w /sys/devices/system/cpu/cpu0/cpufreq/scaling_min_freq ] && echo ${shellSingleQuote(minF)} > /sys/devices/system/cpu/cpu0/cpufreq/scaling_min_freq")
                logRestore("CPU", "cpu0 scaling_min_freq", "${minF.toLongOrNull()?.div(1000) ?: minF} MHz")
            }
            s["gpu_min_freq"]?.let { gpuMin ->
                execRoot("[ -w /sys/class/kgsl/kgsl-3d0/devfreq/min_freq ] && echo ${shellSingleQuote(gpuMin)} > /sys/class/kgsl/kgsl-3d0/devfreq/min_freq")
                logRestore("GPU", "kgsl min_freq", gpuMin)
            }
            if (s.containsKey("gpu_hwui_renderer")) {
                val orig = s["gpu_hwui_renderer"].orEmpty()
                if (orig.isBlank()) {
                    execRoot("if command -v resetprop >/dev/null 2>&1; then resetprop --delete debug.hwui.renderer 2>/dev/null || true; else setprop debug.hwui.renderer '' 2>/dev/null || true; fi")
                } else {
                    execRoot("setprop debug.hwui.renderer ${shellSingleQuote(orig)} 2>/dev/null || true")
                }
                logRestore("GPU", "debug.hwui.renderer", orig.ifBlank { "default" })
            }
            s.keys.filter { it.startsWith("oom_pid_") }.forEach { key ->
                val pid = key.removePrefix("oom_pid_")
                val orig = s[key].orEmpty()
                if (pid.all { it.isDigit() } && orig.isNotEmpty()) {
                    execRoot("[ -w /proc/$pid/oom_score_adj ] && echo ${shellSingleQuote(orig)} > /proc/$pid/oom_score_adj 2>/dev/null || true")
                    logRestore("RAM", "oom_score_adj ($pid)", orig)
                }
            }
            if (s.containsKey("private_dns_mode")) {
                val mode = s["private_dns_mode"].orEmpty()
                val spec = s["private_dns_specifier"].orEmpty()
                if (mode.isBlank() || mode == "null") {
                    execRoot("settings delete global private_dns_mode 2>/dev/null || true")
                } else {
                    execRoot("settings put global private_dns_mode ${shellSingleQuote(mode)}")
                }
                if (spec.isBlank() || spec == "null") {
                    execRoot("settings delete global private_dns_specifier 2>/dev/null || true")
                } else {
                    execRoot("settings put global private_dns_specifier ${shellSingleQuote(spec)}")
                }
                logRestore("Network", "Private DNS", "$mode/$spec")
            }
            s["auto_sync"]?.let { syncVal ->
                if (syncVal.isBlank() || syncVal == "null") {
                    execRoot("settings delete global auto_sync 2>/dev/null || true")
                } else {
                    execRoot("settings put global auto_sync ${shellSingleQuote(syncVal)}")
                }
                logRestore("Network", "Background auto-sync", syncVal)
            }
        }

        if (isRooted || shizukuReady) {
            s["doze_pkg"]?.let { pkg ->
                if (isPackageValid(pkg)) {
                    exec("dumpsys deviceidle whitelist -${shellSingleQuote(pkg)} 2>/dev/null || true")
                    logRestore("System", "Doze whitelist", "removed $pkg")
                }
            }
            s["zen_mode"]?.let { zen ->
                val cmd = if (zen == "0" || zen == "null" || zen.isBlank()) {
                    "cmd notification set_dnd off 2>/dev/null || settings put global zen_mode 0 2>/dev/null || true"
                } else {
                    "settings put global zen_mode ${shellSingleQuote(zen)} 2>/dev/null || true"
                }
                exec(cmd)
                logRestore("System", "Do Not Disturb", zen.ifBlank { "off" })
            }
            if (s.containsKey("peak_refresh_rate")) {
                val peak = s["peak_refresh_rate"].orEmpty()
                val min = s["min_refresh_rate"].orEmpty()
                if (peak.isBlank() || peak == "null") {
                    exec("settings delete system peak_refresh_rate 2>/dev/null || true")
                } else {
                    exec("settings put system peak_refresh_rate ${shellSingleQuote(peak)}")
                }
                if (min.isBlank() || min == "null") {
                    exec("settings delete system min_refresh_rate 2>/dev/null || true")
                } else {
                    exec("settings put system min_refresh_rate ${shellSingleQuote(min)}")
                }
                logRestore("System", "Refresh Rate", peak.ifBlank { "auto" })
            }
            s["sh_game_mode_pkg"]?.let { gmPkg ->
                if (isPackageValid(gmPkg)) {
                    execShizuku("cmd game mode standard ${shellSingleQuote(gmPkg)} 2>/dev/null || true")
                    logRestore("System", "Game Mode", "standard ($gmPkg)")
                }
            }
            s.keys.filter { it.startsWith("sh_anim_") }.forEach { key ->
                val settingKey = key.removePrefix("sh_anim_")
                val orig = s[key].orEmpty()
                if (orig.isBlank() || orig == "null") {
                    execShizuku("settings delete global $settingKey 2>/dev/null || true")
                } else {
                    execShizuku("settings put global $settingKey ${shellSingleQuote(orig)} 2>/dev/null || true")
                }
            }
            if (s.keys.any { it.startsWith("sh_anim_") }) {
                logRestore("Display", "Animation Scales", "original values")
            }
            s["sh_suspended_pkgs"]?.let { raw ->
                val pkgs = raw.split(',').map { it.trim() }.filter { isPackageValid(it) }
                pkgs.forEach { p ->
                    execShizuku("pm unsuspend --user 0 ${shellSingleQuote(p)} 2>/dev/null || true")
                }
                if (pkgs.isNotEmpty()) {
                    logRestore("RAM", "Unsuspend apps", "${pkgs.size} app(s) restored")
                }
            }
        }

        // --- Restore Tier 1 Public API settings (DND, Settings.System, Media Volume) ---
        if (context != null) {
            s["nr_dnd_filter"]?.toIntOrNull()?.let { prevFilter ->
                runCatching {
                    val nm = context.getSystemService(NotificationManager::class.java)
                    if (nm != null && nm.isNotificationPolicyAccessGranted) {
                        nm.setInterruptionFilter(prevFilter)
                        logRestore("System", "Do Not Disturb (API)", "filter=$prevFilter")
                    }
                }
            }
            val canWrite = runCatching { Settings.System.canWrite(context) }.getOrDefault(false)
            if (canWrite) {
                val cr = context.contentResolver
                s["nr_brightness_mode"]?.toIntOrNull()?.let { oldMode ->
                    runCatching {
                        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, oldMode)
                        logRestore("Display", "Auto-Brightness", "mode=$oldMode")
                    }
                }
                s["nr_auto_rotate"]?.toIntOrNull()?.let { oldRot ->
                    runCatching {
                        Settings.System.putInt(cr, Settings.System.ACCELEROMETER_ROTATION, oldRot)
                        logRestore("Display", "Auto-Rotate", if (oldRot == 1) "ON" else "OFF")
                    }
                }
                s["nr_screen_timeout"]?.toIntOrNull()?.let { oldTimeout ->
                    runCatching {
                        Settings.System.putInt(cr, Settings.System.SCREEN_OFF_TIMEOUT, oldTimeout)
                        logRestore("Display", "Screen Timeout", "${oldTimeout / 1000}s")
                    }
                }
            }
            s["nr_media_volume"]?.toIntOrNull()?.let { oldVol ->
                runCatching {
                    val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                    am?.setStreamVolume(AudioManager.STREAM_MUSIC, oldVol, 0)
                    logRestore("Audio", "Media Volume", "$oldVol")
                }
            }
        }

        logs
    }

    // --- Pure JSON persistence helpers (DataStore-backed, no passwords ever) ---

    fun encodeProfiles(profiles: Map<String, GameProfileConfig>): String {
        val arr = JSONArray()
        profiles.values.forEach { cfg ->
            val obj = JSONObject()
                .put("pkg", cfg.packageName)
                .put("label", cfg.appLabel)
                .put("profile", cfg.profile.id)
                .put("custom", JSONArray(cfg.customMethods.toList()))
            arr.put(obj)
        }
        return arr.toString()
    }

    fun decodeProfiles(json: String?): Map<String, GameProfileConfig> {
        if (json.isNullOrBlank()) return emptyMap()
        return runCatching {
            val arr = JSONArray(json)
            val map = linkedMapOf<String, GameProfileConfig>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val pkg = obj.optString("pkg").takeIf { it.isNotBlank() } ?: continue
                val label = obj.optString("label").ifBlank { pkg }
                val prof = GameBoostProfile.fromId(obj.optString("profile"))
                val customArr = obj.optJSONArray("custom") ?: JSONArray()
                val custom = buildSet {
                    for (j in 0 until customArr.length()) {
                        customArr.optString(j).takeIf { it.isNotBlank() }?.let(::add)
                    }
                }
                map[pkg] = GameProfileConfig(pkg, label, prof, custom)
            }
            map
        }.getOrDefault(emptyMap())
    }

    fun encodeSnapshot(snapshot: BoostRestoreSnapshot?): String {
        if (snapshot == null) return ""
        val savedObj = JSONObject()
        snapshot.savedValues.forEach { (k, v) -> savedObj.put(k, v) }
        return JSONObject()
            .put("pkg", snapshot.packageName)
            .put("label", snapshot.appLabel)
            .put("profile", snapshot.profile.id)
            .put("backend", snapshot.backendLabel)
            .put("at", snapshot.appliedAtMs)
            .put("saved", savedObj)
            .put("applied", JSONArray(snapshot.appliedMethods.toList()))
            .put("tier", snapshot.tier.id)
            .toString()
    }

    fun decodeSnapshot(json: String?): BoostRestoreSnapshot? {
        if (json.isNullOrBlank()) return null
        return runCatching {
            val obj = JSONObject(json)
            val pkg = obj.optString("pkg").takeIf { it.isNotBlank() } ?: return null
            val savedObj = obj.optJSONObject("saved") ?: JSONObject()
            val saved = buildMap {
                savedObj.keys().forEach { k -> put(k, savedObj.optString(k)) }
            }
            val appArr = obj.optJSONArray("applied") ?: JSONArray()
            val applied = buildSet {
                for (i in 0 until appArr.length()) {
                    appArr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                }
            }
            val backend = obj.optString("backend").ifBlank { "SH" }
            val inferredTier = GameBoosterTier.fromId(obj.optString("tier"))
                ?: when {
                    backend.equals("Shizuku", ignoreCase = true) -> GameBoosterTier.SHIZUKU
                    backend.equals("ADB", ignoreCase = true) -> GameBoosterTier.ADB
                    backend.equals("No-Root", ignoreCase = true) -> GameBoosterTier.NO_ROOT
                    else -> GameBoosterTier.ROOT
                }
            BoostRestoreSnapshot(
                packageName = pkg,
                appLabel = obj.optString("label").ifBlank { pkg },
                profile = GameBoostProfile.fromId(obj.optString("profile")),
                backendLabel = backend,
                appliedAtMs = obj.optLong("at", 0L),
                savedValues = saved,
                appliedMethods = applied,
                tier = inferredTier
            )
        }.getOrNull()
    }

    fun encodeLogs(logs: List<BoostLogEntry>): String {
        val arr = JSONArray()
        logs.take(MAX_LOG_ENTRIES).forEach { e ->
            arr.put(
                JSONObject()
                    .put("id", e.id)
                    .put("ts", e.timestampMs)
                    .put("pkg", e.packageName)
                    .put("cat", e.category)
                    .put("tgt", e.target)
                    .put("old", e.oldValue)
                    .put("new", e.newValue)
                    .put("act", e.action)
                    .put("bk", e.backendLabel)
            )
        }
        return arr.toString()
    }

    fun decodeLogs(json: String?): List<BoostLogEntry> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        BoostLogEntry(
                            id = o.optLong("id", i.toLong()),
                            timestampMs = o.optLong("ts", 0L),
                            packageName = o.optString("pkg"),
                            category = o.optString("cat"),
                            target = o.optString("tgt"),
                            oldValue = o.optString("old"),
                            newValue = o.optString("new"),
                            action = o.optString("act"),
                            backendLabel = o.optString("bk")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
