package com.example.data.repository

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import com.example.data.model.AppCompatEntry
import com.example.data.model.AppCompatFinding
import com.example.data.model.AppCompatMatrixReport
import com.example.data.model.AppCompatSeverity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipFile

/**
 * Secret Lab 2: App Compatibility Matrix.
 * Inspects installed applications and clearly separates confirmed incompatibilities
 * from version/ABI warnings. Read-only; never modifies installed apps.
 */
object AppCompatibilityMatrixEngine {

    suspend fun analyze(context: Context, includeSystem: Boolean = false): AppCompatMatrixReport =
        withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val deviceSdk = Build.VERSION.SDK_INT
            val deviceAbis = Build.SUPPORTED_ABIS?.toList().orEmpty()
            val apps = runCatching {
                if (Build.VERSION.SDK_INT >= 33) {
                    pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getInstalledApplications(0)
                }
            }.getOrDefault(emptyList())

            val entries = apps.mapNotNull { info ->
                val isSystem = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                if (isSystem && !includeSystem) return@mapNotNull null

                val pkgInfo = runCatching {
                    if (Build.VERSION.SDK_INT >= 33) {
                        pm.getPackageInfo(info.packageName, PackageManager.PackageInfoFlags.of(0))
                    } else {
                        @Suppress("DEPRECATION")
                        pm.getPackageInfo(info.packageName, 0)
                    }
                }.getOrNull()

                val label = runCatching { pm.getApplicationLabel(info).toString() }
                    .getOrDefault(info.packageName)
                val minSdk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) info.minSdkVersion else 1
                val targetSdk = info.targetSdkVersion
                val isDebuggable = (info.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
                val nativeAbis = detectNativeAbis(info)
                val findings = evaluateCompatibility(
                    minSdk = minSdk,
                    targetSdk = targetSdk,
                    deviceSdk = deviceSdk,
                    nativeAbis = nativeAbis,
                    deviceAbis = deviceAbis,
                    isDebuggable = isDebuggable
                )
                val severity = when {
                    findings.any { it.severity == AppCompatSeverity.INCOMPATIBLE } -> AppCompatSeverity.INCOMPATIBLE
                    findings.any { it.severity == AppCompatSeverity.WARNING } -> AppCompatSeverity.WARNING
                    else -> AppCompatSeverity.OK
                }
                AppCompatEntry(
                    packageName = info.packageName,
                    appLabel = label,
                    versionName = pkgInfo?.versionName ?: "?",
                    targetSdk = targetSdk,
                    minSdk = minSdk,
                    isSystemApp = isSystem,
                    isDebuggable = isDebuggable,
                    nativeAbis = nativeAbis,
                    severity = severity,
                    findings = findings
                )
            }.sortedWith(
                compareByDescending<AppCompatEntry> { it.severity.ordinal }
                    .thenBy { it.appLabel.lowercase() }
            )

            AppCompatMatrixReport(
                sampledAtMs = System.currentTimeMillis(),
                deviceSdk = deviceSdk,
                deviceAbis = deviceAbis,
                entries = entries,
                incompatibleCount = entries.count { it.severity == AppCompatSeverity.INCOMPATIBLE },
                warningCount = entries.count { it.severity == AppCompatSeverity.WARNING },
                okCount = entries.count { it.severity == AppCompatSeverity.OK }
            )
        }

    fun evaluateCompatibility(
        minSdk: Int,
        targetSdk: Int,
        deviceSdk: Int,
        nativeAbis: List<String>,
        deviceAbis: List<String>,
        isDebuggable: Boolean = false
    ): List<AppCompatFinding> {
        val findings = mutableListOf<AppCompatFinding>()

        if (minSdk > deviceSdk) {
            findings += AppCompatFinding(
                AppCompatSeverity.INCOMPATIBLE,
                "Requires API $minSdk+, device runs API $deviceSdk."
            )
        }

        if (nativeAbis.isNotEmpty() && deviceAbis.isNotEmpty()) {
            val matching = nativeAbis.intersect(deviceAbis.toSet())
            if (matching.isEmpty()) {
                findings += AppCompatFinding(
                    AppCompatSeverity.INCOMPATIBLE,
                    "Native ABI mismatch: app bundles [${nativeAbis.joinToString()}] vs device [${deviceAbis.joinToString()}]."
                )
            } else {
                val has64 = nativeAbis.any { it.contains("64") }
                val devicePrefers64 = deviceAbis.firstOrNull()?.contains("64") == true
                if (!has64 && devicePrefers64) {
                    findings += AppCompatFinding(
                        AppCompatSeverity.WARNING,
                        "32-bit native libraries only; may trigger warnings or stop working on 64-bit-only OS builds."
                    )
                }
            }
        }

        when {
            targetSdk in 1..22 -> findings += AppCompatFinding(
                AppCompatSeverity.INCOMPATIBLE,
                "Target SDK $targetSdk is below Android 14+ install policy (API 23 minimum)."
            )
            targetSdk in 23..28 -> findings += AppCompatFinding(
                AppCompatSeverity.WARNING,
                "Targets legacy API $targetSdk (pre-Scoped Storage / modern background limits)."
            )
            targetSdk in 29..32 -> findings += AppCompatFinding(
                AppCompatSeverity.WARNING,
                "Targets API $targetSdk; notification/media/foreground-service rules changed in API 33–35."
            )
            deviceSdk >= 35 && targetSdk in 33..34 -> findings += AppCompatFinding(
                AppCompatSeverity.WARNING,
                "Targets API $targetSdk on Android ${deviceSdk - 20}+; check edge-to-edge & 16 KB page-size alignment."
            )
        }

        if (isDebuggable) {
            findings += AppCompatFinding(
                AppCompatSeverity.WARNING,
                "Debuggable build flag is set (development APK or test signature)."
            )
        }

        if (findings.isEmpty()) {
            findings += AppCompatFinding(AppCompatSeverity.OK, "No compatibility issues detected.")
        }
        return findings
    }

    private fun detectNativeAbis(info: ApplicationInfo): List<String> = runCatching {
        val abis = linkedSetOf<String>()
        val source = info.sourceDir?.let(::File)
        if (source != null && source.exists() && source.canRead()) {
            ZipFile(source).use { zip ->
                val entries = zip.entries()
                var checked = 0
                while (entries.hasMoreElements() && checked < 600) {
                    val name = entries.nextElement().name
                    checked++
                    if (name.startsWith("lib/") && name.endsWith(".so")) {
                        val abi = name.removePrefix("lib/").substringBefore('/')
                        if (abi.isNotBlank()) abis += abi
                    }
                }
            }
        }
        if (abis.isEmpty() && !info.nativeLibraryDir.isNullOrBlank()) {
            val dirName = File(info.nativeLibraryDir).name
            when (dirName) {
                "arm64" -> abis += "arm64-v8a"
                "arm" -> abis += "armeabi-v7a"
                "x86_64" -> abis += "x86_64"
                "x86" -> abis += "x86"
            }
        }
        abis.toList()
    }.getOrDefault(emptyList())
}
