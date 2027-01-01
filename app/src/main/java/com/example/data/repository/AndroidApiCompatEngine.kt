package com.example.data.repository

import android.os.Build

enum class ApiFeatureState(val label: String) {
    ENABLED("ENABLED"),
    CAPPED("CAPPED"),
    UNSUPPORTED("N/A ON OS")
}

data class ApiCapabilityRow(
    val id: String,
    val name: String,
    val minApi: Int,
    val activeBehavior: String,
    val fallbackBehavior: String,
    val state: ApiFeatureState
)

data class ApiCompatProfile(
    val deviceRelease: String,
    val deviceSdk: Int,
    val codename: String,
    val capOverride: Int,
    val effectiveMaxApi: Int,
    val isManuallyCapped: Boolean,
    val capabilities: List<ApiCapabilityRow>
) {
    val activeLabel: String
        get() = if (isManuallyCapped) "MAX API $effectiveMaxApi (CAPPED)" else "MAX API $effectiveMaxApi (AUTO)"
}

/**
 * Runtime Android API Compatibility Engine.
 *
 * Inspects the device's real Android version & SDK level and computes the
 * maximum API level Rooting Maestro is permitted to call (for example, on
 * Android 7.1.2 / SDK 25 it automatically caps runtime behaviors to API 25
 * and routes notifications, shell timeouts, storage, dynamic color, and
 * PackageManager queries through safe legacy code paths).
 *
 * Users may also test lower API caps via [capOverride] (`0` = Auto).
 * The effective cap never exceeds the device's actual SDK level.
 */
object AndroidApiCompatEngine {

    val SUPPORTED_CAP_OPTIONS = listOf(0, 24, 25, 26, 28, 29, 30, 31, 33, 34, 35)

    @Volatile
    private var runtimeCapOverride: Int = 0

    fun setRuntimeCapOverride(capOverride: Int) {
        runtimeCapOverride = capOverride.coerceAtLeast(0)
    }

    fun getRuntimeCapOverride(): Int = runtimeCapOverride

    fun currentDeviceSdk(): Int = Build.VERSION.SDK_INT

    fun currentEffectiveApi(): Int = effectiveApi(Build.VERSION.SDK_INT, runtimeCapOverride)

    fun effectiveApi(deviceSdk: Int, capOverride: Int): Int {
        val safeDevice = deviceSdk.coerceAtLeast(24)
        return if (capOverride > 0) {
            minOf(safeDevice, capOverride.coerceAtLeast(24))
        } else {
            safeDevice
        }
    }

    fun androidCodename(sdk: Int): String = when {
        sdk >= 36 -> "Android 16"
        sdk == 35 -> "Android 15"
        sdk == 34 -> "Android 14"
        sdk == 33 -> "Android 13"
        sdk == 32 -> "Android 12L"
        sdk == 31 -> "Android 12"
        sdk == 30 -> "Android 11"
        sdk == 29 -> "Android 10"
        sdk == 28 -> "Android 9 Pie"
        sdk == 27 -> "Android 8.1 Oreo"
        sdk == 26 -> "Android 8.0 Oreo"
        sdk == 25 -> "Android 7.1.2 Nougat"
        sdk == 24 -> "Android 7.0 Nougat"
        else -> "API $sdk"
    }

    fun useNotificationChannels(effectiveApi: Int = currentEffectiveApi()): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && effectiveApi >= Build.VERSION_CODES.O

    fun useNotificationTimeout(effectiveApi: Int = currentEffectiveApi()): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && effectiveApi >= Build.VERSION_CODES.O

    fun useProcessWaitForTimeout(effectiveApi: Int = currentEffectiveApi()): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && effectiveApi >= Build.VERSION_CODES.O

    fun useProcessDestroyForcibly(effectiveApi: Int = currentEffectiveApi()): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && effectiveApi >= Build.VERSION_CODES.O

    fun useImmutablePendingIntent(effectiveApi: Int = currentEffectiveApi()): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && effectiveApi >= Build.VERSION_CODES.M

    fun usePostNotificationsRuntime(effectiveApi: Int = currentEffectiveApi()): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && effectiveApi >= Build.VERSION_CODES.TIRAMISU

    fun usePackageInfoFlagsApi33(effectiveApi: Int = currentEffectiveApi()): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && effectiveApi >= Build.VERSION_CODES.TIRAMISU

    fun useDynamicColorApi31(effectiveApi: Int = currentEffectiveApi()): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && effectiveApi >= Build.VERSION_CODES.S

    fun useScopedStorageApi29(effectiveApi: Int = currentEffectiveApi()): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && effectiveApi >= Build.VERSION_CODES.Q

    fun useWirelessDebuggingPairApi30(effectiveApi: Int = currentEffectiveApi()): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && effectiveApi >= Build.VERSION_CODES.R

    fun inspectProfile(
        deviceSdk: Int = Build.VERSION.SDK_INT,
        deviceRelease: String = Build.VERSION.RELEASE ?: "unknown",
        capOverride: Int = runtimeCapOverride
    ): ApiCompatProfile {
        val eff = effectiveApi(deviceSdk, capOverride)
        val isCapped = capOverride > 0 && eff < deviceSdk

        fun row(
            id: String,
            name: String,
            minApi: Int,
            activeBehavior: String,
            fallbackBehavior: String
        ): ApiCapabilityRow {
            val state = when {
                deviceSdk < minApi -> ApiFeatureState.UNSUPPORTED
                eff < minApi -> ApiFeatureState.CAPPED
                else -> ApiFeatureState.ENABLED
            }
            return ApiCapabilityRow(
                id = id,
                name = name,
                minApi = minApi,
                activeBehavior = if (state == ApiFeatureState.ENABLED) activeBehavior else fallbackBehavior,
                fallbackBehavior = fallbackBehavior,
                state = state
            )
        }

        val rows = listOf(
            row(
                id = "notif_channel",
                name = "Notification Channels",
                minApi = 26,
                activeBehavior = "IMPORTANCE_HIGH channel (maestro_superuser_prompts)",
                fallbackBehavior = "Legacy PRIORITY_MAX heads-up + vibration (API 24-25)"
            ),
            row(
                id = "notif_timeout",
                name = "Notification Auto-Timeout",
                minApi = 26,
                activeBehavior = "setTimeoutAfter(60s) native expiry",
                fallbackBehavior = "Manual cancel via receiver/dismiss intent"
            ),
            row(
                id = "proc_wait",
                name = "Process.waitFor(timeout)",
                minApi = 26,
                activeBehavior = "Native timed waitFor() & destroyForcibly()",
                fallbackBehavior = "25ms exitValue() polling loop & destroy()"
            ),
            row(
                id = "biometric",
                name = "Biometric / Credential Gate",
                minApi = 28,
                activeBehavior = "Android 9+ BiometricPrompt compatible",
                fallbackBehavior = "Keyguard / direct prompt policy mode"
            ),
            row(
                id = "scoped_storage",
                name = "Scoped Storage Awareness",
                minApi = 29,
                activeBehavior = "Android/media/com.aistudio.rootingmaestro.xkmvqp & SAF picker",
                fallbackBehavior = "Legacy direct filesystem backup paths"
            ),
            row(
                id = "manage_storage",
                name = "Android 11 Storage Rules",
                minApi = 30,
                activeBehavior = "All-files / SAF / root dd vault fallback",
                fallbackBehavior = "Direct /sdcard backup access"
            ),
            row(
                id = "wireless_adb_pair",
                name = "Wireless ADB Pairing (adb pair)",
                minApi = 30,
                activeBehavior = "API 30+ 6-digit pairing + connect via libadb.so",
                fallbackBehavior = "API 25-29 standard TCP/IP adb connect"
            ),
            row(
                id = "dynamic_color",
                name = "Material You Dynamic Color",
                minApi = 31,
                activeBehavior = "OS supported (using curated Maestro green palette)",
                fallbackBehavior = "Curated Maestro static M3 palette"
            ),
            row(
                id = "post_notif",
                name = "POST_NOTIFICATIONS Runtime",
                minApi = 33,
                activeBehavior = "Runtime permission gate before notify()",
                fallbackBehavior = "Install-time notification delivery (no prompt)"
            ),
            row(
                id = "pkg_flags",
                name = "PackageInfoFlags (64-bit)",
                minApi = 33,
                activeBehavior = "PackageManager.PackageInfoFlags.of(...)",
                fallbackBehavior = "Legacy Int bitmask getInstalledPackages(flags)"
            ),
            row(
                id = "pred_back",
                name = "Predictive Back Ready",
                minApi = 34,
                activeBehavior = "Android 14+ back gesture transition ready",
                fallbackBehavior = "Standard Compose BackHandler navigation"
            )
        )

        return ApiCompatProfile(
            deviceRelease = deviceRelease,
            deviceSdk = deviceSdk,
            codename = androidCodename(deviceSdk),
            capOverride = capOverride,
            effectiveMaxApi = eff,
            isManuallyCapped = isCapped,
            capabilities = rows
        )
    }
}
