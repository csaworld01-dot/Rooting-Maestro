package com.example.data.repository

import android.content.Context
import android.net.Uri
import android.util.DisplayMetrics
import com.example.data.model.DisplayCapabilityReport
import com.example.data.model.NetworkLabReport
import com.example.data.model.SecretLabState
import com.example.data.model.SecretLabToolId
import com.example.data.model.StorageLabReport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.NetworkInterface
import kotlin.math.sqrt

/**
 * Coordinates the 10 v1.4a Secret Lab diagnostic engines, keeping monitoring jobs cancellable,
 * memory bounded, and all I/O strictly off the main thread.
 */
class SecretLabManager(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val _state = MutableStateFlow(SecretLabState())
    val state: StateFlow<SecretLabState> = _state.asStateFlow()

    private var batteryJob: Job? = null
    private var thermalJob: Job? = null

    fun selectTool(tool: SecretLabToolId) {
        _state.update { it.copy(selectedTool = tool, lastError = null) }
    }

    fun runStorageAnalyzer() {
        launchTool(SecretLabToolId.STORAGE_ANALYZER) {
            val base = StorageAnalyzerEngine.analyze(context)
            val totalScanned = base.scannedBytes.coerceAtLeast(1L).toFloat()
            val pcts = base.categories.associate { it.category.label to (it.bytes * 100f / totalScanned) }
            val dirs = base.folders
                .filter { it.sizeBytes > 0L }
                .sortedByDescending { it.sizeBytes }
                .map { it.label to it.sizeBytes }
            val report = StorageLabReport(base = base, categoryPercentages = pcts, largeDirectoryHints = dirs)
            _state.update { it.copy(storageReport = report) }
        }
    }

    fun runAppCompatibilityMatrix(includeSystem: Boolean = false) {
        launchTool(SecretLabToolId.APP_COMPAT_MATRIX) {
            val report = AppCompatibilityMatrixEngine.analyze(context, includeSystem)
            _state.update { it.copy(appCompatReport = report) }
        }
    }

    fun captureBatterySampleOnce() {
        launchTool(SecretLabToolId.BATTERY_HISTORY) {
            val sample = BatteryHistoryEngine.captureSample(context)
            _state.update { s ->
                val updated = BatteryHistoryEngine.appendAndSummarize(
                    existing = s.batteryHistory.samples,
                    newSample = sample,
                    recording = batteryJob?.isActive == true
                )
                s.copy(batteryHistory = updated)
            }
        }
    }

    fun toggleBatteryRecording() {
        if (batteryJob?.isActive == true) {
            stopBatteryRecording()
            return
        }
        batteryJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                val sample = runCatching { BatteryHistoryEngine.captureSample(context) }.getOrNull()
                if (sample != null) {
                    _state.update { s ->
                        s.copy(
                            batteryHistory = BatteryHistoryEngine.appendAndSummarize(
                                existing = s.batteryHistory.samples,
                                newSample = sample,
                                recording = true
                            )
                        )
                    }
                }
                delay(2_500L)
            }
        }
        _state.update { it.copy(batteryHistory = it.batteryHistory.copy(recording = true)) }
    }

    fun stopBatteryRecording() {
        batteryJob?.cancel()
        batteryJob = null
        _state.update { it.copy(batteryHistory = it.batteryHistory.copy(recording = false)) }
    }

    fun captureThermalSampleOnce() {
        launchTool(SecretLabToolId.THERMAL_HISTORY) {
            val (sample, note) = ThermalHistoryRecorderEngine.captureSample(context)
            _state.update { s ->
                s.copy(
                    thermalHistory = ThermalHistoryRecorderEngine.appendAndDetectThrottling(
                        existingSamples = s.thermalHistory.samples,
                        existingEvents = s.thermalHistory.throttleEvents,
                        newSample = sample,
                        recording = thermalJob?.isActive == true,
                        note = note
                    )
                )
            }
        }
    }

    fun toggleThermalRecording() {
        if (thermalJob?.isActive == true) {
            stopThermalRecording()
            return
        }
        thermalJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                val pair = runCatching { ThermalHistoryRecorderEngine.captureSample(context) }.getOrNull()
                if (pair != null) {
                    _state.update { s ->
                        s.copy(
                            thermalHistory = ThermalHistoryRecorderEngine.appendAndDetectThrottling(
                                existingSamples = s.thermalHistory.samples,
                                existingEvents = s.thermalHistory.throttleEvents,
                                newSample = pair.first,
                                recording = true,
                                note = pair.second
                            )
                        )
                    }
                }
                delay(2_500L)
            }
        }
        _state.update { it.copy(thermalHistory = it.thermalHistory.copy(recording = true)) }
    }

    fun stopThermalRecording() {
        thermalJob?.cancel()
        thermalJob = null
        _state.update { it.copy(thermalHistory = it.thermalHistory.copy(recording = false)) }
    }

    fun recapturePermissionBaseline() {
        launchTool(SecretLabToolId.PERMISSION_MONITOR) {
            val snap = PermissionChangeMonitorEngine.captureCurrentSnapshot(context)
            PermissionChangeMonitorEngine.saveBaseline(context, snap)
            _state.update {
                it.copy(
                    permissionReport = com.example.data.model.PermissionMonitorReport(
                        baselineCapturedAtMs = snap.capturedAtMs,
                        lastCheckedAtMs = snap.capturedAtMs,
                        trackedAppCount = snap.apps.size,
                        changes = emptyList(),
                        note = "Saved fresh baseline for ${snap.apps.size} user app(s)."
                    )
                )
            }
        }
    }

    fun checkPermissionChanges() {
        launchTool(SecretLabToolId.PERMISSION_MONITOR) {
            val report = PermissionChangeMonitorEngine.checkChanges(context, saveIfMissing = true)
            _state.update { it.copy(permissionReport = report) }
        }
    }

    fun runProcessObserver() {
        launchTool(SecretLabToolId.PROCESS_OBSERVER) {
            val report = ProcessObserverEngine.observe(context)
            _state.update { it.copy(processReport = report) }
        }
    }

    fun runNetworkLab(includeExternalProbes: Boolean = false) {
        launchTool(SecretLabToolId.NETWORK_LAB) {
            val base = if (includeExternalProbes) {
                NetworkDiagnosticsEngine.runDiagnostics(context)
            } else {
                inspectNetworkLocalOnly(context)
            }
            var v4 = 0
            var v6 = 0
            base.interfaces.forEach { iface ->
                iface.addresses.forEach { addr -> if (addr.contains("(IPv6)")) v6++ else v4++ }
            }
            _state.update {
                it.copy(
                    networkReport = NetworkLabReport(
                        base = base,
                        localOnlyMode = !includeExternalProbes,
                        ipv4Count = v4,
                        ipv6Count = v6,
                        upInterfaceCount = base.interfaces.count { i -> i.isUp }
                    )
                )
            }
        }
    }

    fun runDisplayInspector() {
        launchTool(SecretLabToolId.DISPLAY_INSPECTOR) {
            val base = DisplayDiagnosticsEngine.inspect(context)
            val hzList = base.supportedModesSummary.mapNotNull { line ->
                line.substringAfter("@ ").substringBefore(" Hz").toFloatOrNull()
            }
            val uniqueRes = base.supportedModesSummary.map { it.substringBefore(" @") }.distinct()
            val diag = if (base.xdpi > 10f && base.ydpi > 10f) {
                val wIn = base.widthPx / base.xdpi
                val hIn = base.heightPx / base.ydpi
                sqrt(wIn * wIn + hIn * hIn)
            } else null
            val bucket = when {
                base.densityDpi <= DisplayMetrics.DENSITY_LOW -> "ldpi"
                base.densityDpi <= DisplayMetrics.DENSITY_MEDIUM -> "mdpi"
                base.densityDpi <= DisplayMetrics.DENSITY_HIGH -> "hdpi"
                base.densityDpi <= DisplayMetrics.DENSITY_XHIGH -> "xhdpi"
                base.densityDpi <= DisplayMetrics.DENSITY_XXHIGH -> "xxhdpi"
                else -> "xxxhdpi"
            }
            _state.update {
                it.copy(
                    displayReport = DisplayCapabilityReport(
                        base = base,
                        maxRefreshRateHz = hzList.maxOrNull() ?: base.refreshRateHz,
                        minRefreshRateHz = hzList.minOrNull() ?: base.refreshRateHz,
                        uniqueResolutions = uniqueRes,
                        physicalDiagonalInches = diag,
                        densityBucket = bucket
                    )
                )
            }
        }
    }

    fun verifyBackupArchive(uri: Uri, fileName: String) {
        launchTool(SecretLabToolId.BACKUP_VERIFIER) {
            val report = BackupIntegrityVerifierEngine.verifyUri(context, uri, fileName)
            _state.update { it.copy(backupVerifyReport = report, selectedTool = SecretLabToolId.BACKUP_VERIFIER) }
        }
    }

    fun inspectModulePackage(uri: Uri, fileName: String) {
        launchTool(SecretLabToolId.MODULE_INSPECTOR) {
            val report = ModulePackageInspectorEngine.inspectUri(context, uri, fileName)
            _state.update { it.copy(moduleInspectReport = report, selectedTool = SecretLabToolId.MODULE_INSPECTOR) }
        }
    }

    fun cancelAll() {
        stopBatteryRecording()
        stopThermalRecording()
    }

    private fun launchTool(tool: SecretLabToolId, block: suspend () -> Unit) {
        _state.update { it.copy(busyTool = tool, lastError = null) }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { block() }
            }.onFailure { err ->
                _state.update {
                    it.copy(lastError = "${tool.title}: ${err.message ?: err.javaClass.simpleName}")
                }
            }
            _state.update { it.copy(busyTool = null) }
        }
    }

    private fun inspectNetworkLocalOnly(ctx: Context): NetworkDiagnosticReport {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
        val transports = mutableListOf<String>()
        var localConnected = false
        var internetValidated: Boolean? = null
        val dnsServers = mutableListOf<String>()

        if (cm != null) {
            val active = runCatching { cm.activeNetwork }.getOrNull()
            val caps = active?.let { runCatching { cm.getNetworkCapabilities(it) }.getOrNull() }
            if (caps != null) {
                localConnected = caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) ||
                    caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) ||
                    caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) ||
                    caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET) ||
                    caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN)
                internetValidated = caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                if (caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)) transports += "Wi-Fi"
                if (caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR)) transports += "Cellular"
                if (caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET)) transports += "Ethernet"
                if (caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN)) transports += "VPN"
            }
            val lp = active?.let { runCatching { cm.getLinkProperties(it) }.getOrNull() }
            lp?.dnsServers?.forEach { addr ->
                addr.hostAddress?.takeIf { it.isNotBlank() }?.let { dnsServers += it }
            }
        }

        val interfaces = runCatching {
            NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                .filter { !it.isLoopback }
                .mapNotNull { ni ->
                    val addrs = ni.inetAddresses.toList().mapNotNull { addr ->
                        val h = addr.hostAddress?.substringBefore('%') ?: return@mapNotNull null
                        if (addr is Inet4Address) h else "$h (IPv6)"
                    }
                    if (!ni.isUp && addrs.isEmpty()) null
                    else NetworkInterfaceEntry(ni.name, ni.isUp, addrs.take(6))
                }
                .sortedWith(compareByDescending<NetworkInterfaceEntry> { it.isUp }.thenBy { it.name })
                .take(16)
        }.getOrDefault(emptyList())

        return NetworkDiagnosticReport(
            sampledAtMs = System.currentTimeMillis(),
            connectionSummary = if (transports.isNotEmpty()) transports.joinToString(" + ") else if (localConnected) "Connected" else "Offline",
            localConnected = localConnected,
            internetValidated = internetValidated,
            transportLabels = transports,
            wifiInfoSummary = "Local-only inspection (no external requests made).",
            wifiRestrictionNote = "No location permission requested; saved Wi-Fi credentials are never accessed.",
            dnsServers = dnsServers.distinct(),
            dnsNote = if (dnsServers.isEmpty()) "No DNS servers exposed for active link." else null,
            interfaces = interfaces,
            connectivityProbes = emptyList(),
            diagnosticConclusion = "Local interface inspection complete. Tap 'Run Safe Probes' only if you want external reachability tests."
        )
    }
}
