package com.example.data.repository

import com.example.data.model.GameBoostProfile
import com.example.data.model.ThermalGuardDecision

/**
 * Intelligent Root Mode Safeguard validator for Game Booster.
 *
 * Design principles:
 * - Safeguard ON (default): keeps Root Mode fast and capable across all supported CPU/GPU
 *   governors, safe multi-cluster frequency scaling, LMK game protection, and safe
 *   background process management while blocking genuinely unsafe operations.
 * - Safeguard OFF (user-confirmed): relaxes extra frequency headroom and LMK clamping margins,
 *   but ALWAYS enforces essential Android safety invariants (hardware thermal protection,
 *   critical system processes, and hardware stock max frequency ceilings).
 */
object GameBoosterSafeguard {

    const val SAFE_MIN_FREQ_CEILING_RATIO = 0.85
    const val SAFEGUARDED_GAME_OOM_MIN = -800
    const val SAFEGUARDED_GAME_OOM_MAX = 0
    const val HARD_OOM_MIN = -900
    const val HARD_OOM_MAX = 1000
    const val SYSTEM_CRITICAL_OOM_THRESHOLD = -900
    const val MIN_NON_SYSTEM_PID = 101

    /** Critical Android packages that MUST NEVER be frozen, suspended, or killed. */
    val PROTECTED_SYSTEM_PACKAGES: Set<String> = setOf(
        "android",
        "com.android.systemui",
        "com.android.settings",
        "com.android.phone",
        "com.android.server.telecom",
        "com.android.providers.telephony",
        "com.android.providers.settings",
        "com.android.nfc",
        "com.android.bluetooth",
        "com.android.keychain",
        "com.android.networkstack",
        "com.android.permissioncontroller",
        "com.android.packageinstaller",
        "com.android.externalstorage",
        "com.android.shell",
        "com.android.inputmethod.latin",
        "com.google.android.gms",
        "com.google.android.gsf",
        "com.android.vending",
        "com.google.android.packageinstaller",
        "com.google.android.permissioncontroller",
        "com.google.android.inputmethod.latin",
        "moe.shizuku.privileged.api"
    )

    /** Critical native Android process names/prefixes whose oom_score_adj must NEVER be altered. */
    val PROTECTED_PROCESS_KEYWORDS: Set<String> = setOf(
        "init",
        "zygote",
        "zygote64",
        "system_server",
        "surfaceflinger",
        "servicemanager",
        "hwservicemanager",
        "vndservicemanager",
        "vold",
        "netd",
        "keystore",
        "keystore2",
        "lmkd",
        "installd",
        "ueventd",
        "logd",
        "healthd",
        "thermal",
        "thermald",
        "thermal-engine",
        "adbd",
        "com.android.systemui",
        "com.android.phone",
        "com.android.settings"
    )

    /** Governors approved as safe dynamic or performance choices when exposed by the kernel. */
    val ALLOWED_GOVERNORS: Set<String> = setOf(
        "performance",
        "schedutil",
        "interactive",
        "ondemand",
        "conservative",
        "walt",
        "sugov_ext",
        "blu_schedutil",
        "blu_active",
        "pixel_schedutil",
        "energy_step"
    )

    /** Explicitly disallowed governors that can lock CPUs dangerously or require userspace daemons. */
    private val BLOCKED_GOVERNORS: Set<String> = setOf(
        "userspace"
    )

    /** Path fragments belonging to hardware thermal protection controls. Always blocked. */
    private val PROTECTED_THERMAL_PATH_TOKENS: List<String> = listOf(
        "/sys/class/thermal",
        "/sys/devices/virtual/thermal",
        "thermal_zone",
        "trip_point",
        "msm_thermal",
        "thermal-engine",
        "core_ctl"
    )

    data class ValidationResult<T>(
        val allowed: Boolean,
        val value: T? = null,
        val reason: String? = null
    )

    fun isProtectedThermalPath(pathOrCmd: String): Boolean {
        val lower = pathOrCmd.lowercase()
        return PROTECTED_THERMAL_PATH_TOKENS.any { token -> lower.contains(token) }
    }

    fun isProtectedSystemPackage(
        pkg: String,
        ownPkg: String? = null,
        targetGamePkg: String? = null,
        launcherPkg: String? = null
    ): Boolean {
        val p = pkg.trim()
        if (p.isEmpty()) return true
        if (p in PROTECTED_SYSTEM_PACKAGES) return true
        if (ownPkg != null && p == ownPkg) return true
        if (targetGamePkg != null && p == targetGamePkg) return true
        if (launcherPkg != null && p == launcherPkg) return true
        if (p.startsWith("com.android.providers.")) return true
        return false
    }

    fun isCriticalProcess(
        pid: Int?,
        cmdline: String?,
        currentOomScoreAdj: Int?
    ): Boolean {
        if (pid == null || pid < MIN_NON_SYSTEM_PID) return true
        if (currentOomScoreAdj != null && currentOomScoreAdj <= SYSTEM_CRITICAL_OOM_THRESHOLD) return true
        val cleaned = cmdline.orEmpty().replace('\u0000', ' ').trim().lowercase()
        if (cleaned.isNotEmpty()) {
            val baseToken = cleaned.substringBefore(' ').substringAfterLast('/')
            if (baseToken in PROTECTED_PROCESS_KEYWORDS) return true
            if (PROTECTED_PROCESS_KEYWORDS.any { kw -> kw.length >= 6 && cleaned.contains(kw) }) {
                return true
            }
        }
        return false
    }

    /**
     * Picks the best practical CPU governor supported by the kernel while respecting thermal state
     * and Safeguard policy. Never forces an unsupported or dangerous governor.
     */
    fun validateGovernorSelection(
        profile: GameBoostProfile,
        currentGovernor: String,
        availableGovernors: List<String>,
        thermalDecision: ThermalGuardDecision,
        safeguardEnabled: Boolean
    ): ValidationResult<String> {
        val cleanCur = currentGovernor.trim()
        val cleanAvail = availableGovernors
            .map { it.trim() }
            .filter { it.matches(Regex("^[A-Za-z0-9_.-]+$")) }

        if (thermalDecision == ThermalGuardDecision.EMERGENCY_RESTORE) {
            return ValidationResult(
                allowed = false,
                reason = "Thermal emergency (>48°C): governor changes blocked to protect hardware."
            )
        }

        val preferPerformance = profile == GameBoostProfile.MAX_FPS &&
            thermalDecision != ThermalGuardDecision.THROTTLE_TO_BALANCED

        val preferredOrder = when {
            preferPerformance -> listOf("performance", "schedutil", "walt", "sugov_ext", "interactive", "ondemand")
            profile == GameBoostProfile.BATTERY_SAVER -> listOf("schedutil", "conservative", "interactive", "ondemand")
            else -> listOf("schedutil", "walt", "sugov_ext", "interactive", "ondemand", "conservative")
        }

        if (cleanAvail.isEmpty()) {
            val candidate = preferredOrder.firstOrNull { it !in BLOCKED_GOVERNORS }
                ?: return ValidationResult(false, reason = "No supported governor available.")
            if (safeguardEnabled && candidate !in ALLOWED_GOVERNORS) {
                return ValidationResult(false, reason = "Governor '$candidate' blocked by Safeguard.")
            }
            return ValidationResult(true, value = candidate)
        }

        val chosen = preferredOrder.firstOrNull { cand ->
            cand in cleanAvail &&
                cand !in BLOCKED_GOVERNORS &&
                (!safeguardEnabled || cand in ALLOWED_GOVERNORS)
        } ?: cleanCur.takeIf {
            it in cleanAvail && it !in BLOCKED_GOVERNORS
        } ?: return ValidationResult(
            allowed = false,
            reason = "Kernel exposes no safe supported governor (${cleanAvail.joinToString(",")})."
        )

        return ValidationResult(true, value = chosen)
    }

    /**
     * Validates and optionally snaps CPU/GPU minimum frequency within safe hardware bounds.
     * - NEVER exceeds hardware stockMax (even if Safeguard is disabled).
     * - With Safeguard ON: caps min freq raise at 85% of stockMax for strong performance with thermal margin.
     * - With thermal >45°C: throttles target down to Balanced ratio.
     * - With thermal >48°C: blocks frequency raises completely.
     */
    fun validateSafeMinFreq(
        requestedMinKhz: Long,
        stockMinKhz: Long,
        stockMaxKhz: Long,
        availableFreqs: List<Long> = emptyList(),
        thermalDecision: ThermalGuardDecision = ThermalGuardDecision.KEEP,
        safeguardEnabled: Boolean = true
    ): ValidationResult<Long> {
        if (stockMinKhz <= 0L || stockMaxKhz <= 0L || stockMinKhz >= stockMaxKhz) {
            return ValidationResult(false, reason = "Hardware frequency bounds unavailable.")
        }
        if (thermalDecision == ThermalGuardDecision.EMERGENCY_RESTORE) {
            return ValidationResult(false, reason = "Thermal emergency (>48°C): frequency lift blocked.")
        }
        if (requestedMinKhz < stockMinKhz) {
            return ValidationResult(false, reason = "Requested freq $requestedMinKhz below stock min $stockMinKhz.")
        }
        if (requestedMinKhz > stockMaxKhz) {
            return ValidationResult(false, reason = "Overclock rejected: $requestedMinKhz exceeds stock max $stockMaxKhz.")
        }

        val ceiling = if (safeguardEnabled) {
            val ratio = if (thermalDecision == ThermalGuardDecision.THROTTLE_TO_BALANCED) 0.65 else SAFE_MIN_FREQ_CEILING_RATIO
            (stockMaxKhz * ratio).toLong().coerceAtLeast(stockMinKhz).coerceAtMost(stockMaxKhz)
        } else {
            stockMaxKhz
        }

        if (safeguardEnabled && requestedMinKhz > ceiling) {
            val snapped = snapToAvailableStep(ceiling, stockMinKhz, ceiling, availableFreqs)
            return ValidationResult(
                allowed = true,
                value = snapped,
                reason = "Clamped to safe ceiling $snapped (<= ${(SAFE_MIN_FREQ_CEILING_RATIO * 100).toInt()}% of stock max)."
            )
        }

        val snapped = snapToAvailableStep(requestedMinKhz, stockMinKhz, ceiling, availableFreqs)
        return ValidationResult(allowed = true, value = snapped)
    }

    private fun snapToAvailableStep(
        target: Long,
        minBound: Long,
        maxBound: Long,
        availableFreqs: List<Long>
    ): Long {
        val clamped = target.coerceIn(minBound, maxBound)
        val validSteps = availableFreqs.filter { it in minBound..maxBound }.sorted()
        if (validSteps.isEmpty()) return clamped
        return validSteps.lastOrNull { it <= clamped } ?: validSteps.first()
    }

    /**
     * Validates an `oom_score_adj` modification so essential processes are never destabilized.
     */
    fun validateOomScoreAdj(
        pid: Int?,
        cmdline: String?,
        currentOomScoreAdj: Int?,
        desiredOomScoreAdj: Int,
        safeguardEnabled: Boolean
    ): ValidationResult<Int> {
        if (isCriticalProcess(pid, cmdline, currentOomScoreAdj)) {
            return ValidationResult(
                allowed = false,
                reason = "Protected essential Android process (pid=$pid); oom_score_adj unchanged."
            )
        }
        val minAllowed = if (safeguardEnabled) SAFEGUARDED_GAME_OOM_MIN else HARD_OOM_MIN
        val maxAllowed = if (safeguardEnabled) SAFEGUARDED_GAME_OOM_MAX else HARD_OOM_MAX
        if (desiredOomScoreAdj < minAllowed || desiredOomScoreAdj > maxAllowed) {
            return ValidationResult(
                allowed = false,
                reason = "oom_score_adj $desiredOomScoreAdj outside safe range [$minAllowed..$maxAllowed]."
            )
        }
        return ValidationResult(true, value = desiredOomScoreAdj)
    }

    /**
     * Validates a raw privileged shell command against ALWAYS-protected thermal control paths.
     */
    fun validatePrivilegedCommand(command: String): ValidationResult<String> {
        if (isProtectedThermalPath(command)) {
            return ValidationResult(
                allowed = false,
                reason = "Blocked modification to hardware thermal protection path."
            )
        }
        return ValidationResult(true, value = command)
    }
}
