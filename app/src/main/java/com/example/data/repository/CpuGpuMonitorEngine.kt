package com.example.data.repository

import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.os.Build
import com.example.data.model.DiagnosticCheckStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class GpuInfoSnapshot(
    val renderer: String?,
    val vendor: String?,
    val glVersion: String?,
    val extensionCount: Int?,
    val sysfsClockMhz: Int?,
    val sysfsGovernor: String?,
    val accessNote: String
)

data class CpuGpuDiagnosticReport(
    val sampledAtMs: Long,
    val accessMethod: String,
    val overallStatus: DiagnosticCheckStatus,
    val statusExplanation: String,
    val socLabel: String,
    val hardware: String,
    val supportedAbis: String,
    val cpuUtilizationPercent: Float?,
    val cpuUtilizationNote: String?,
    val cpuSnapshot: CpuThermalSnapshot,
    val gpu: GpuInfoSnapshot
)

/**
 * Read-only CPU & GPU Monitor reusing [CpuThermalTelemetry] and [DeviceHealthEngine.parseCpuStatLine].
 * Probes real OpenGL ES renderer details via a tiny offscreen EGL14 pbuffer context with safe cleanup,
 * plus optional read-only sysfs GPU nodes (Adreno kgsl / Mali) where permitted.
 */
object CpuGpuMonitorEngine {

    suspend fun sample(): CpuGpuDiagnosticReport = withContext(Dispatchers.IO) {
        val cpuSnap = CpuThermalTelemetry.sampleLive()
        val (utilPct, utilNote) = sampleCpuUtilization()
        val gpu = probeGpuSafe()
        val soc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            listOfNotNull(
                Build.SOC_MANUFACTURER.takeIf { it.isNotBlank() && !it.equals("unknown", true) },
                Build.SOC_MODEL.takeIf { it.isNotBlank() && !it.equals("unknown", true) }
            ).joinToString(" ").ifBlank { Build.HARDWARE ?: "Unknown" }
        } else {
            Build.HARDWARE ?: "Unknown"
        }

        val status = when {
            cpuSnap.avgMhz != null || gpu.renderer != null -> DiagnosticCheckStatus.PASS
            cpuSnap.onlineCores > 0 -> DiagnosticCheckStatus.INFO
            else -> DiagnosticCheckStatus.UNAVAILABLE
        }
        val explanation = when {
            cpuSnap.avgMhz == null && utilPct == null ->
                "Core topology is visible, but Linux CPU frequency and /proc/stat nodes are SELinux-restricted on this build (normal on Android 8+ non-root)."
            gpu.renderer == null ->
                "CPU metrics collected. Offscreen GPU EGL query was unavailable on this runtime."
            else ->
                "Live CPU and OpenGL ES GPU details retrieved successfully."
        }

        CpuGpuDiagnosticReport(
            sampledAtMs = System.currentTimeMillis(),
            accessMethod = "Standard Android API + EGL14/GLES20 offscreen probe + read-only sysfs (No root required)",
            overallStatus = status,
            statusExplanation = explanation,
            socLabel = soc,
            hardware = Build.HARDWARE ?: "Unknown",
            supportedAbis = Build.SUPPORTED_ABIS.joinToString(", ").ifBlank { "Unknown" },
            cpuUtilizationPercent = utilPct,
            cpuUtilizationNote = utilNote,
            cpuSnapshot = cpuSnap,
            gpu = gpu
        )
    }

    private fun sampleCpuUtilization(): Pair<Float?, String?> {
        val statFile = File("/proc/stat")
        if (!statFile.canRead()) {
            return null to "Restricted by Android SELinux policy (/proc/stat unreadable without root/ADB on Android 8+)."
        }
        return runCatching {
            val s1 = DeviceHealthEngine.parseCpuStatLine(statFile.bufferedReader().use { it.readLine() })
                ?: return@runCatching null to "Unexpected /proc/stat format."
            Thread.sleep(100L)
            val s2 = DeviceHealthEngine.parseCpuStatLine(statFile.bufferedReader().use { it.readLine() })
                ?: return@runCatching null to "Unable to complete delta sample."
            val dTotal = (s2.first - s1.first).coerceAtLeast(1L)
            val dIdle = (s2.second - s1.second).coerceAtLeast(0L)
            (((dTotal - dIdle).toFloat() / dTotal.toFloat()) * 100f).coerceIn(0f, 100f) to
                "Measured via /proc/stat 100 ms delta."
        }.getOrElse {
            null to "Restricted or unavailable on this Android build."
        }
    }

    internal fun probeGpuSafe(): GpuInfoSnapshot {
        val (sysClock, sysGov) = readGpuSysfs()
        var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
        var context: EGLContext = EGL14.EGL_NO_CONTEXT
        var surface: EGLSurface = EGL14.EGL_NO_SURFACE
        return try {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (display == EGL14.EGL_NO_DISPLAY) {
                return GpuInfoSnapshot(null, null, null, null, sysClock, sysGov, "EGL default display unavailable.")
            }
            val version = IntArray(2)
            if (!EGL14.eglInitialize(display, version, 0, version, 1)) {
                return GpuInfoSnapshot(null, null, null, null, sysClock, sysGov, "EGL initialize failed on this runtime.")
            }
            val configAttribs = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfig = IntArray(1)
            if (!EGL14.eglChooseConfig(display, configAttribs, 0, configs, 0, 1, numConfig, 0) || numConfig[0] == 0) {
                return GpuInfoSnapshot(null, null, null, null, sysClock, sysGov, "No compatible EGL ES2 config found.")
            }
            val config = configs[0]
            val pbufferAttribs = intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE)
            surface = EGL14.eglCreatePbufferSurface(display, config, pbufferAttribs, 0)
            val ctxAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
            context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
            if (surface == EGL14.EGL_NO_SURFACE || context == EGL14.EGL_NO_CONTEXT) {
                return GpuInfoSnapshot(null, null, null, null, sysClock, sysGov, "Could not create offscreen GL context.")
            }
            if (!EGL14.eglMakeCurrent(display, surface, surface, context)) {
                return GpuInfoSnapshot(null, null, null, null, sysClock, sysGov, "eglMakeCurrent failed.")
            }
            val renderer = GLES20.glGetString(GLES20.GL_RENDERER)?.takeIf { it.isNotBlank() }
            val vendor = GLES20.glGetString(GLES20.GL_VENDOR)?.takeIf { it.isNotBlank() }
            val glVer = GLES20.glGetString(GLES20.GL_VERSION)?.takeIf { it.isNotBlank() }
            val extCount = GLES20.glGetString(GLES20.GL_EXTENSIONS)
                ?.trim()?.split(Regex("\\s+"))?.count { it.isNotBlank() }
            GpuInfoSnapshot(
                renderer = renderer,
                vendor = vendor,
                glVersion = glVer,
                extensionCount = extCount,
                sysfsClockMhz = sysClock,
                sysfsGovernor = sysGov,
                accessNote = if (sysClock == null) {
                    "GPU renderer read via EGL14/GLES20; GPU clock sysfs nodes are restricted or unsupported."
                } else {
                    "GPU renderer read via EGL14/GLES20 and clock via read-only sysfs."
                }
            )
        } catch (t: Throwable) {
            GpuInfoSnapshot(
                renderer = null,
                vendor = null,
                glVersion = null,
                extensionCount = null,
                sysfsClockMhz = sysClock,
                sysfsGovernor = sysGov,
                accessNote = "EGL probe unavailable in this environment (${t.javaClass.simpleName})."
            )
        } finally {
            if (display != EGL14.EGL_NO_DISPLAY) {
                runCatching { EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT) }
                if (surface != EGL14.EGL_NO_SURFACE) runCatching { EGL14.eglDestroySurface(display, surface) }
                if (context != EGL14.EGL_NO_CONTEXT) runCatching { EGL14.eglDestroyContext(display, context) }
                runCatching { EGL14.eglTerminate(display) }
            }
        }
    }

    private fun readGpuSysfs(): Pair<Int?, String?> {
        val clockCandidates = listOf(
            "/sys/class/kgsl/kgsl-3d0/gpuclk",
            "/sys/class/kgsl/kgsl-3d0/devfreq/cur_freq",
            "/sys/class/devfreq/gpufreq/cur_freq"
        )
        val govCandidates = listOf(
            "/sys/class/kgsl/kgsl-3d0/devfreq/governor",
            "/sys/class/devfreq/gpufreq/governor"
        )
        val rawHz = clockCandidates.firstNotNullOfOrNull { path ->
            runCatching { File(path).takeIf { it.canRead() }?.readText()?.trim()?.toLongOrNull() }.getOrNull()
        }
        val mhz = when {
            rawHz == null -> null
            rawHz > 10_000_000L -> (rawHz / 1_000_000L).toInt()
            rawHz > 10_000L -> (rawHz / 1_000L).toInt()
            else -> rawHz.toInt()
        }
        val gov = govCandidates.firstNotNullOfOrNull { path ->
            runCatching { File(path).takeIf { it.canRead() }?.readText()?.trim()?.takeIf { it.isNotBlank() } }.getOrNull()
        }
        return mhz to gov
    }
}
