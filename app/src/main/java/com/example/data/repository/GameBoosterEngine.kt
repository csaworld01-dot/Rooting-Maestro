package com.example.data.repository

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.view.Display
import android.hardware.display.DisplayManager
import com.example.data.model.BoostLogEntry
import com.example.data.model.BoostRestoreSnapshot
import com.example.data.model.GameBoostMethod
import com.example.data.model.GameBoostProfile
import com.example.data.model.GameProfileConfig
import com.example.data.model.InstalledBoostApp
import com.example.data.model.ThermalGuardDecision
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Built-in real Game Booster engine (NOT a Magisk/KernelSU/APatch module).
 * Supports Maestro-SU, Magisk SU, KernelSU SU, APatch SU, ClockworkMod SU,
 * and limited non-root Shizuku fallback. Never overclocks above stock max.
 */
object GameBoosterEngine {

    const val THERMAL_THROTTLE_C = 45.0f
    const val THERMAL_CUTOFF_C = 48.0f
    const val MAX_LOG_ENTRIES = 150
    const val SHIZUKU_ROOT_BANNER = "Root for FULL Booster - CPU/GPU/Thermal require Root"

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
        if (pid.isEmpty() || !pid.all { it.isDigit() }) {
            return@withContext snapshot to emptyList()
        }

        val saved = snapshot.savedValues.toMutableMap()
        val applied = snapshot.appliedMethods.toMutableSet()
        val logs = mutableListOf<BoostLogEntry>()
        var seq = System.currentTimeMillis()

        if (needAffinity) {
            val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
            val bigMask = if (cores >= 8) "f0" else if (cores >= 4) "0c" else "0f"
            execRoot("taskset -p $bigMask $pid 2>/dev/null || true")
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
        if (needLmk) {
            val oldAdj = execRoot("cat /proc/$pid/oom_score_adj 2>/dev/null").stdout.trim()
            if (oldAdj.isNotEmpty()) {
                saved["oom_pid_$pid"] = oldAdj
                execRoot("echo -800 > /proc/$pid/oom_score_adj 2>/dev/null || true")
                applied += GameBoostMethod.RAM_LMK_LOCK.id
                logs += BoostLogEntry(
                    id = ++seq,
                    timestampMs = System.currentTimeMillis(),
                    packageName = snapshot.packageName,
                    category = "RAM",
                    target = "oom_score_adj ($pid)",
                    oldValue = oldAdj,
                    newValue = "-800 (LMK protected)",
                    action = "APPLIED (post-launch)",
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
        execRoot: (String) -> ShellExecOut,
        execShizuku: (String) -> ShellExecOut
    ): BoostApplyResult = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val saved = mutableMapOf<String, String>()
        val applied = mutableSetOf<String>()
        val logs = mutableListOf<BoostLogEntry>()
        var seq = now
        val methods = effectiveMethods(config.profile, config.customMethods, isRooted)
        val exec: (String) -> ShellExecOut = if (isRooted) execRoot else execShizuku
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

        if (isRooted) {
            if (GameBoostMethod.CPU_GOVERNOR in methods) {
                val targetGov = if (config.profile == GameBoostProfile.MAX_FPS) "performance" else "schedutil"
                val govDump = execRoot(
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
                            val chosen = when {
                                avail.isEmpty() || targetGov in avail -> targetGov
                                config.profile != GameBoostProfile.MAX_FPS ->
                                    listOf("schedutil", "interactive", "ondemand", "conservative").firstOrNull { it in avail } ?: curGov
                                else -> curGov
                            }
                            saved["cpu_gov_$cpuName"] = curGov
                            execRoot("[ -w /sys/devices/system/cpu/$cpuName/cpufreq/scaling_governor ] && echo ${shellSingleQuote(chosen)} > /sys/devices/system/cpu/$cpuName/cpufreq/scaling_governor")
                            if (!changedAny) {
                                logChange("CPU", "$cpuName scaling_governor", curGov, chosen)
                                changedAny = true
                            }
                        }
                    }
                }
                if (changedAny) {
                    applied += GameBoostMethod.CPU_GOVERNOR.id
                }
            }

            if (GameBoostMethod.CPU_MIN_FREQ in methods) {
                val minRaw = execRoot("cat /sys/devices/system/cpu/cpu0/cpufreq/scaling_min_freq 2>/dev/null").stdout.trim().toLongOrNull()
                val maxRaw = execRoot("cat /sys/devices/system/cpu/cpu0/cpufreq/scaling_max_freq 2>/dev/null").stdout.trim().toLongOrNull()
                if (minRaw != null && maxRaw != null && minRaw < maxRaw) {
                    val safeBoost = computeSafeBoostMinFreq(minRaw, maxRaw, config.profile)
                    if (safeBoost > minRaw) {
                        saved["cpu_min_freq"] = minRaw.toString()
                        execRoot(
                            "if [ -w /sys/devices/system/cpu/cpu0/cpufreq/scaling_min_freq ]; then " +
                                "echo $safeBoost > /sys/devices/system/cpu/cpu0/cpufreq/scaling_min_freq; fi"
                        )
                        applied += GameBoostMethod.CPU_MIN_FREQ.id
                        logChange("CPU", "cpu0 scaling_min_freq", "${minRaw / 1000} MHz", "${safeBoost / 1000} MHz (<= stock max)")
                    }
                }
            }

            if (GameBoostMethod.GPU_MIN_FREQ in methods) {
                val kgslMinPath = "/sys/class/kgsl/kgsl-3d0/devfreq/min_freq"
                val kgslMaxPath = "/sys/class/kgsl/kgsl-3d0/devfreq/max_freq"
                val curGpuMin = execRoot("cat $kgslMinPath 2>/dev/null").stdout.trim().toLongOrNull()
                val curGpuMax = execRoot("cat $kgslMaxPath 2>/dev/null").stdout.trim().toLongOrNull()
                if (curGpuMin != null && curGpuMax != null && curGpuMin < curGpuMax) {
                    val nextGpuMin = computeSafeBoostMinFreq(curGpuMin, curGpuMax, config.profile)
                    if (nextGpuMin > curGpuMin) {
                        saved["gpu_min_freq"] = curGpuMin.toString()
                        execRoot("[ -w $kgslMinPath ] && echo $nextGpuMin > $kgslMinPath")
                        applied += GameBoostMethod.GPU_MIN_FREQ.id
                        logChange("GPU", "kgsl min_freq", curGpuMin.toString(), "$nextGpuMin (stock max unchanged)")
                    }
                }
            }

            if (GameBoostMethod.GPU_FORCE_RENDER in methods) {
                val oldProp = execRoot("getprop debug.hwui.renderer 2>/dev/null").stdout.trim()
                saved["gpu_hwui_renderer"] = oldProp
                execRoot("setprop debug.hwui.renderer skiagl 2>/dev/null || true")
                applied += GameBoostMethod.GPU_FORCE_RENDER.id
                logChange("GPU", "debug.hwui.renderer", oldProp.ifBlank { "default" }, "skiagl")
            }

            if (GameBoostMethod.CPU_AFFINITY in methods && isPackageValid(pkg)) {
                val pid = execRoot("pidof ${shellSingleQuote(pkg)} 2>/dev/null").stdout.trim().split(" ").firstOrNull().orEmpty()
                if (pid.isNotEmpty() && pid.all { it.isDigit() }) {
                    val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
                    val bigMask = if (cores >= 8) "f0" else if (cores >= 4) "0c" else "0f"
                    execRoot("taskset -p $bigMask $pid 2>/dev/null || true")
                    applied += GameBoostMethod.CPU_AFFINITY.id
                    logChange("CPU", "PID $pid affinity", "all cores", "big mask 0x$bigMask")
                }
            }

            if (GameBoostMethod.RAM_LMK_LOCK in methods && isPackageValid(pkg)) {
                val pid = execRoot("pidof ${shellSingleQuote(pkg)} 2>/dev/null").stdout.trim().split(" ").firstOrNull().orEmpty()
                if (pid.isNotEmpty() && pid.all { it.isDigit() }) {
                    val oldAdj = execRoot("cat /proc/$pid/oom_score_adj 2>/dev/null").stdout.trim()
                    if (oldAdj.isNotEmpty()) {
                        saved["oom_pid_$pid"] = oldAdj
                        execRoot("echo -800 > /proc/$pid/oom_score_adj 2>/dev/null || true")
                        applied += GameBoostMethod.RAM_LMK_LOCK.id
                        logChange("RAM", "oom_score_adj ($pid)", oldAdj, "-800 (LMK protected)")
                    }
                }
            }

            if (GameBoostMethod.NET_FLUSH_DNS in methods) {
                execRoot("ndc resolver clearnetdns 2>/dev/null || ndc resolver flushdefaultif 2>/dev/null || true")
                applied += GameBoostMethod.NET_FLUSH_DNS.id
                logChange("Network", "DNS resolver cache", "cached", "flushed")
            }

            if (GameBoostMethod.NET_LOW_LATENCY_DNS in methods) {
                val oldMode = execRoot("settings get global private_dns_mode 2>/dev/null").stdout.trim()
                val oldSpec = execRoot("settings get global private_dns_specifier 2>/dev/null").stdout.trim()
                saved["private_dns_mode"] = oldMode
                saved["private_dns_specifier"] = oldSpec
                execRoot("settings put global private_dns_mode hostname && settings put global private_dns_specifier one.one.one.one")
                applied += GameBoostMethod.NET_LOW_LATENCY_DNS.id
                logChange("Network", "Private DNS", "$oldMode/$oldSpec", "hostname/one.one.one.one")
            }

            if (GameBoostMethod.NET_PAUSE_SYNC in methods) {
                val oldSync = execRoot("settings get global auto_sync 2>/dev/null").stdout.trim()
                saved["auto_sync"] = oldSync
                execRoot("settings put global auto_sync 0 2>/dev/null || true")
                applied += GameBoostMethod.NET_PAUSE_SYNC.id
                logChange("Network", "Background auto-sync", oldSync.ifBlank { "1" }, "0 (paused)")
            }

            if (GameBoostMethod.THERMAL_GUARD in methods) {
                val temp = readCurrentTempC(context)
                applied += GameBoostMethod.THERMAL_GUARD.id
                logChange(
                    "Thermal",
                    "Maestro Thermal Guard",
                    temp?.let { String.format("%.1f °C", it) } ?: "monitoring",
                    "ACTIVE (>45°C Balanced, >48°C Restore)"
                )
            }
        }

        // Methods supported on BOTH Root AND non-root Shizuku
        if (isRooted || shizukuReady) {
            if (GameBoostMethod.RAM_KILL_BG in methods) {
                val safeOwn = shellSingleQuote(context.packageName)
                val safeTarget = shellSingleQuote(pkg)
                exec(
                    "for p in \$(pm list packages -3 2>/dev/null | cut -d: -f2); do " +
                        "if [ \"\$p\" != $safeOwn ] && [ \"\$p\" != $safeTarget ]; then " +
                        "am kill \"\$p\" 2>/dev/null || true; " +
                        "fi; done"
                )
                applied += GameBoostMethod.RAM_KILL_BG.id
                logChange("RAM", "Background 3rd-party apps", "running", "am kill (safe)")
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

            if (GameBoostMethod.SYS_AUTO_DND in methods) {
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

        val snapshot = BoostRestoreSnapshot(
            packageName = pkg,
            appLabel = config.appLabel,
            profile = config.profile,
            backendLabel = backendLabel,
            appliedAtMs = now,
            savedValues = saved,
            appliedMethods = applied
        )
        val summary = "Applied ${applied.size} boost method(s) for ${config.appLabel} (${config.profile.title}) via $backendLabel."
        BoostApplyResult(snapshot = snapshot, logEntries = logs, summary = summary)
    }

    internal suspend fun restoreBoost(
        snapshot: BoostRestoreSnapshot,
        reason: String,
        isRooted: Boolean,
        shizukuReady: Boolean,
        execRoot: (String) -> ShellExecOut,
        execShizuku: (String) -> ShellExecOut
    ): List<BoostLogEntry> = withContext(Dispatchers.IO) {
        val exec: (String) -> ShellExecOut = if (isRooted) execRoot else execShizuku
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
            BoostRestoreSnapshot(
                packageName = pkg,
                appLabel = obj.optString("label").ifBlank { pkg },
                profile = GameBoostProfile.fromId(obj.optString("profile")),
                backendLabel = obj.optString("backend").ifBlank { "SH" },
                appliedAtMs = obj.optLong("at", 0L),
                savedValues = saved,
                appliedMethods = applied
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
