package com.example.data.repository

import android.content.Context
import android.hardware.usb.UsbManager
import com.example.data.model.RemoteBatteryInfo
import com.example.data.model.RemoteConnectionStatus
import com.example.data.model.RemoteConnectionType
import com.example.data.model.RemoteDeviceRecord
import com.example.data.model.RemoteDeviceSnapshot
import com.example.data.model.RemoteStorageInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

data class AdbCommandOutput(
    val exitCode: Int,
    val stdout: String,
    val stderr: String
) {
    val ok: Boolean get() = exitCode == 0
}

data class AdbProbeResult(
    val adbAvailable: Boolean,
    val adbBinaryPath: String?,
    val usbDevices: List<String>,
    val connectedSerials: List<String>,
    val message: String
)

/**
 * Safe authorized ADB Connection Manager (USB + Android Wireless Debugging pairing).
 * Uses strict argument lists via [ProcessBuilder] — never concatenates shell strings.
 * Validates host, port, pairing codes, serials, and file-transfer paths before execution.
 */
class AdbConnectionManager(
    private val adbPathOverride: String? = null,
    private val commandRunner: (List<String>, Long) -> AdbCommandOutput = ::defaultProcessRunner,
    private val standaloneEngine: StandaloneAdbClientEngine = StandaloneAdbClientEngine()
) {
    private val hostRegex = Regex("""^[A-Za-z0-9.\-:\[\]]{1,128}$""")
    private val serialRegex = Regex("""^[A-Za-z0-9._\-:\[\]]{1,128}$""")
    private val pairingCodeRegex = Regex("""^\d{6}$""")

    fun validateHost(host: String): String? {
        val h = host.trim()
        if (h.isEmpty() || h.contains("..") || h.startsWith("-")) return null
        return if (hostRegex.matches(h)) h else null
    }

    fun validatePort(port: Int): Int? = port.takeIf { it in 1..65535 }

    fun validatePairingCode(code: String): String? {
        val c = code.trim()
        return if (pairingCodeRegex.matches(c)) c else null
    }

    fun validateSerial(serial: String): String? {
        val s = serial.trim()
        if (s.isEmpty() || s.startsWith("-")) return null
        return if (serialRegex.matches(s)) s else null
    }

    fun findAdbBinary(context: Context? = null): String? {
        adbPathOverride?.let { return it.takeIf { p -> p.isNotBlank() } }
        val resolved = standaloneEngine.resolveBinary(context)
        if (resolved.isAvailable) return resolved.path
        val candidates = listOf(
            "/system/bin/adb",
            "/system/xbin/adb",
            "/data/data/com.termux/files/usr/bin/adb",
            "adb"
        )
        for (c in candidates) {
            if (c == "adb") {
                val test = runCatching { commandRunner(listOf("adb", "version"), 4L) }.getOrNull()
                if (test?.ok == true) return "adb"
            } else if (File(c).canExecute()) {
                return c
            }
        }
        return null
    }

    suspend fun probeEnvironment(context: Context): AdbProbeResult = withContext(Dispatchers.IO) {
        val usbNames = runCatching {
            val um = context.getSystemService(Context.USB_SERVICE) as? UsbManager
            um?.deviceList?.values.orEmpty().map { dev ->
                "${dev.manufacturerName ?: "USB"} ${dev.productName ?: dev.deviceName} (vid:${dev.vendorId}, pid:${dev.productId})"
            }
        }.getOrDefault(emptyList())

        val binInfo = standaloneEngine.resolveBinary(context)
        val adb = adbPathOverride?.takeIf { it.isNotBlank() } ?: binInfo.path
        if (adb == null) {
            val msg = if (usbNames.isNotEmpty()) {
                "Detected ${usbNames.size} USB device(s), but libadb.so / adb is missing. Bundle Android Bionic libadb.so in jniLibs or use Secure Remote (AES-GCM)."
            } else {
                "No bundled libadb.so or local adb found. Drop compiled libadb.so into jniLibs for standalone 127.0.0.1 pairing, or use Secure Remote (AES-GCM)."
            }
            return@withContext AdbProbeResult(
                adbAvailable = false,
                adbBinaryPath = null,
                usbDevices = usbNames,
                connectedSerials = emptyList(),
                message = msg
            )
        }

        val listOut = if (adbPathOverride == null) {
            standaloneEngine.runAdbBlocking(context, listOf("devices", "-l"), 8L)
        } else {
            commandRunner(listOf(adb, "devices", "-l"), 8L)
        }
        val serials = parseAdbDeviceSerials(listOut.stdout)
        AdbProbeResult(
            adbAvailable = true,
            adbBinaryPath = adb,
            usbDevices = usbNames,
            connectedSerials = serials,
            message = "ADB ready (${binInfo.source.shortBadge}: $adb). ${serials.size} authorized device(s), ${usbNames.size} USB device(s)."
        )
    }

    suspend fun pairWireless(host: String, port: Int, pairingCode: String): Result<String> =
        withContext(Dispatchers.IO) {
            val safeHost = validateHost(host) ?: return@withContext Result.failure(IllegalArgumentException("Invalid host address."))
            val safePort = validatePort(port) ?: return@withContext Result.failure(IllegalArgumentException("Port must be 1–65535."))
            val safeCode = validatePairingCode(pairingCode) ?: return@withContext Result.failure(IllegalArgumentException("Pairing code must be exactly 6 digits."))
            val adb = findAdbBinary() ?: return@withContext Result.failure(IllegalStateException("Local 'adb' binary not available on this device."))

            val out = commandRunner(listOf(adb, "pair", "$safeHost:$safePort", safeCode), 15L)
            if (out.ok) Result.success(out.stdout.ifBlank { "Paired with $safeHost:$safePort" })
            else Result.failure(IllegalStateException(out.stderr.ifBlank { out.stdout }.ifBlank { "Wireless ADB pairing failed." }))
        }

    suspend fun connectWireless(host: String, port: Int): Result<RemoteDeviceRecord> =
        withContext(Dispatchers.IO) {
            val safeHost = validateHost(host) ?: return@withContext Result.failure(IllegalArgumentException("Invalid host address."))
            val safePort = validatePort(port) ?: return@withContext Result.failure(IllegalArgumentException("Port must be 1–65535."))
            val adb = findAdbBinary() ?: return@withContext Result.failure(IllegalStateException("Local 'adb' binary not available on this device."))

            val endpoint = "$safeHost:$safePort"
            val out = commandRunner(listOf(adb, "connect", endpoint), 12L)
            if (!out.ok || out.stdout.contains("failed", ignoreCase = true) || out.stdout.contains("cannot", ignoreCase = true)) {
                return@withContext Result.failure(
                    IllegalStateException(out.stderr.ifBlank { out.stdout }.ifBlank { "Could not connect to $endpoint." })
                )
            }
            Result.success(fetchDeviceRecord(endpoint, RemoteConnectionType.ADB_WIRELESS, safeHost, safePort))
        }

    suspend fun disconnect(serial: String): Result<String> = withContext(Dispatchers.IO) {
        val safeSerial = validateSerial(serial) ?: return@withContext Result.failure(IllegalArgumentException("Invalid device serial."))
        val adb = findAdbBinary() ?: return@withContext Result.failure(IllegalStateException("Local 'adb' binary not available."))
        val out = commandRunner(listOf(adb, "disconnect", safeSerial), 8L)
        if (out.ok) Result.success(out.stdout.ifBlank { "Disconnected $safeSerial" })
        else Result.failure(IllegalStateException(out.stderr.ifBlank { "Disconnect failed." }))
    }

    suspend fun fetchDeviceRecord(
        serial: String,
        type: RemoteConnectionType,
        host: String = "",
        port: Int = 0
    ): RemoteDeviceRecord = withContext(Dispatchers.IO) {
        val safeSerial = validateSerial(serial) ?: serial
        val adb = findAdbBinary()
        fun prop(name: String): String {
            if (adb == null) return "Unknown"
            val out = commandRunner(listOf(adb, "-s", safeSerial, "shell", "getprop", name), 6L)
            return if (out.ok) out.stdout.trim().ifBlank { "Unknown" } else "Unknown"
        }
        val mfg = prop("ro.product.manufacturer")
        val model = prop("ro.product.model")
        val release = prop("ro.build.version.release")
        val sdk = prop("ro.build.version.sdk").toIntOrNull() ?: 0
        val fp = SecureRemoteConnectionManager.sha256Hex("adb:$safeSerial:$mfg:$model:$release".toByteArray(Charsets.UTF_8))
        RemoteDeviceRecord(
            deviceId = "adb_$safeSerial",
            displayName = if (model != "Unknown") "$mfg $model".trim() else safeSerial,
            manufacturer = mfg,
            model = model,
            androidVersion = release,
            apiLevel = sdk,
            fingerprintSha256 = fp,
            endpointHost = host,
            endpointPort = port,
            connectionType = type,
            pairedAtMs = System.currentTimeMillis(),
            lastConnectedMs = System.currentTimeMillis()
        )
    }

    suspend fun inspectTelemetry(record: RemoteDeviceRecord): RemoteDeviceSnapshot =
        withContext(Dispatchers.IO) {
            val serial = record.deviceId.removePrefix("adb_")
            val adb = findAdbBinary() ?: return@withContext RemoteDeviceSnapshot(
                deviceId = record.deviceId,
                status = RemoteConnectionStatus.ERROR,
                manufacturer = record.manufacturer,
                model = record.model,
                androidVersion = record.androidVersion,
                apiLevel = record.apiLevel,
                connectionType = record.connectionType,
                lastError = "Local 'adb' binary unavailable."
            )
            val safeSerial = validateSerial(serial) ?: return@withContext RemoteDeviceSnapshot(
                deviceId = record.deviceId,
                status = RemoteConnectionStatus.ERROR,
                lastError = "Invalid ADB serial."
            )

            val start = System.nanoTime()
            val batOut = commandRunner(listOf(adb, "-s", safeSerial, "shell", "dumpsys", "battery"), 8L)
            if (!batOut.ok) {
                return@withContext RemoteDeviceSnapshot(
                    deviceId = record.deviceId,
                    status = RemoteConnectionStatus.INTERRUPTED,
                    manufacturer = record.manufacturer,
                    model = record.model,
                    androidVersion = record.androidVersion,
                    apiLevel = record.apiLevel,
                    connectionType = record.connectionType,
                    lastError = batOut.stderr.ifBlank { "Device disconnected or unauthorized." }
                )
            }
            val dfOut = commandRunner(listOf(adb, "-s", safeSerial, "shell", "df", "-k", "/data"), 8L)
            val pkgOut = commandRunner(listOf(adb, "-s", safeSerial, "shell", "pm", "list", "packages", "-3"), 8L)
            val latencyMs = ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)

            val battery = parseDumpsysBattery(batOut.stdout)
            val storage = parseDfData(dfOut.stdout)
            val appCount = pkgOut.stdout.lineSequence().count { it.startsWith("package:") }.takeIf { pkgOut.ok }

            RemoteDeviceSnapshot(
                deviceId = record.deviceId,
                status = RemoteConnectionStatus.CONNECTED,
                manufacturer = record.manufacturer,
                model = record.model,
                androidVersion = record.androidVersion,
                apiLevel = record.apiLevel,
                connectionType = record.connectionType,
                battery = battery,
                storage = storage,
                installedAppCount = appCount,
                diagnosticsSummary = "Authorized ADB telemetry OK (${latencyMs}ms).",
                latencyMs = latencyMs,
                lastHeartbeatMs = System.currentTimeMillis()
            )
        }

    suspend fun safePullFile(
        serial: String,
        remotePath: String,
        allowedDestDir: File
    ): Result<File> = withContext(Dispatchers.IO) {
        val safeSerial = validateSerial(serial) ?: return@withContext Result.failure(IllegalArgumentException("Invalid serial."))
        val adb = findAdbBinary() ?: return@withContext Result.failure(IllegalStateException("ADB unavailable."))
        if (remotePath.isBlank() || remotePath.contains("..") || remotePath.contains('\u0000') || !remotePath.startsWith("/sdcard/")) {
            return@withContext Result.failure(IllegalArgumentException("Remote pull is restricted to safe paths under /sdcard/."))
        }
        val baseName = remotePath.substringAfterLast('/')
        val validation = SecureRemoteConnectionManager.validateFileTransfer(baseName, 1L, allowedDestDir)
        if (!validation.valid || validation.resolvedPath == null) {
            return@withContext Result.failure(IllegalArgumentException(validation.error ?: "Invalid file name."))
        }
        allowedDestDir.mkdirs()
        val destFile = File(validation.resolvedPath)
        val out = commandRunner(listOf(adb, "-s", safeSerial, "pull", remotePath, destFile.absolutePath), 30L)
        if (out.ok && destFile.exists()) Result.success(destFile)
        else Result.failure(IllegalStateException(out.stderr.ifBlank { "ADB file pull failed." }))
    }

    companion object {
        fun parseAdbDeviceSerials(output: String): List<String> =
            output.lineSequence()
                .drop(1)
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("*") }
                .mapNotNull { line ->
                    val parts = line.split(Regex("\\s+"))
                    if (parts.size >= 2 && parts[1] == "device") parts[0] else null
                }
                .toList()

        internal fun parseDumpsysBattery(raw: String): RemoteBatteryInfo {
            var level: Int? = null
            var temp: Float? = null
            var status = "Unavailable"
            raw.lineSequence().forEach { line ->
                val t = line.trim()
                when {
                    t.startsWith("level:") -> level = t.substringAfter(":").trim().toIntOrNull()
                    t.startsWith("temperature:") -> temp = t.substringAfter(":").trim().toIntOrNull()?.div(10f)
                    t.startsWith("status:") -> {
                        status = when (t.substringAfter(":").trim()) {
                            "2" -> "Charging"
                            "3" -> "Discharging"
                            "4" -> "Not Charging"
                            "5" -> "Full"
                            else -> "Unknown"
                        }
                    }
                }
            }
            return RemoteBatteryInfo(level, temp, status)
        }

        internal fun parseDfData(raw: String): RemoteStorageInfo {
            val line = raw.lineSequence().drop(1).firstOrNull { it.isNotBlank() } ?: return RemoteStorageInfo()
            val cols = line.trim().split(Regex("\\s+"))
            if (cols.size < 4) return RemoteStorageInfo()
            val totalKb = cols[1].toLongOrNull() ?: return RemoteStorageInfo()
            val availKb = cols[3].toLongOrNull() ?: return RemoteStorageInfo()
            return RemoteStorageInfo(
                totalGb = totalKb / (1024f * 1024f),
                freeGb = availKb / (1024f * 1024f)
            )
        }

        private fun defaultProcessRunner(args: List<String>, timeoutSec: Long): AdbCommandOutput = runCatching {
            val pb = ProcessBuilder(args)
            val proc = pb.start()
            val stdout = proc.inputStream.bufferedReader().use { it.readText() }
            val stderr = proc.errorStream.bufferedReader().use { it.readText() }
            val finished = proc.waitFor(timeoutSec, TimeUnit.SECONDS)
            if (!finished) {
                proc.destroyForcibly()
                AdbCommandOutput(-1, stdout, "Command timed out after ${timeoutSec}s")
            } else {
                AdbCommandOutput(proc.exitValue(), stdout, stderr)
            }
        }.getOrElse { err ->
            AdbCommandOutput(-1, "", err.message ?: err.javaClass.simpleName)
        }
    }
}
