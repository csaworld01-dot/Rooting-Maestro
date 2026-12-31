package com.example.data.repository

import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.StatFs
import com.example.data.model.PendingSensitiveOp
import com.example.data.model.RemoteConnectionStatus
import com.example.data.model.RemoteConnectionType
import com.example.data.model.RemoteControlUiState
import com.example.data.model.RemoteDeviceRecord
import com.example.data.model.RemoteDeviceSnapshot
import com.example.data.model.RemoteOperationLogEntry
import com.example.data.model.RemoteOperationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.util.concurrent.atomic.AtomicLong

/**
 * Facade coordinating ADB (USB + Wireless Debugging) and Secure Remote (AES-256-GCM) connections,
 * trusted device persistence, health snapshots, permission confirmation, and audit logging.
 */
class RemoteDeviceManager(
    private val context: Context,
    private val scope: CoroutineScope,
    internal val repository: RemoteDeviceRepository = RemoteDeviceRepository(context),
    internal val adbManager: AdbConnectionManager = AdbConnectionManager(),
    internal val secureManager: SecureRemoteConnectionManager = SecureRemoteConnectionManager(
        repository = repository,
        scope = scope,
        receiveBaseDir = File(context.filesDir, "remote_received"),
        localDeviceInfoProvider = { collectLocalDeviceInfo(context) }
    )
) {
    private val _state = MutableStateFlow(
        RemoteControlUiState(localFingerprintShort = secureManager.localFingerprintShort)
    )
    val state: StateFlow<RemoteControlUiState> = _state.asStateFlow()
    private val logSeq = AtomicLong(1L)

    init {
        scope.launch(Dispatchers.IO) {
            val saved = repository.loadAll()
            val snaps = saved.associate { rec ->
                rec.deviceId to RemoteDeviceSnapshot(
                    deviceId = rec.deviceId,
                    status = if (rec.revoked) RemoteConnectionStatus.REVOKED else RemoteConnectionStatus.DISCONNECTED,
                    manufacturer = rec.manufacturer,
                    model = rec.model,
                    androidVersion = rec.androidVersion,
                    apiLevel = rec.apiLevel,
                    connectionType = rec.connectionType
                )
            }
            _state.update {
                it.copy(
                    trustedDevices = saved,
                    snapshots = snaps,
                    selectedDeviceId = saved.firstOrNull()?.deviceId
                )
            }
        }
    }

    fun selectDevice(deviceId: String?) {
        _state.update { it.copy(selectedDeviceId = deviceId) }
    }

    fun refreshEnvironment() {
        _state.update { it.copy(busy = true, errorMessage = null) }
        scope.launch(Dispatchers.IO) {
            val probe = adbManager.probeEnvironment(context)
            val saved = repository.loadAll().toMutableList()
            for (serial in probe.connectedSerials) {
                val rec = adbManager.fetchDeviceRecord(
                    serial = serial,
                    type = if (serial.contains(":")) RemoteConnectionType.ADB_WIRELESS else RemoteConnectionType.ADB_USB
                )
                repository.upsert(rec)
            }
            val updated = repository.loadAll()
            _state.update { s ->
                val newSnaps = s.snapshots.toMutableMap()
                updated.forEach { r ->
                    if (r.deviceId !in newSnaps) {
                        newSnaps[r.deviceId] = RemoteDeviceSnapshot(
                            deviceId = r.deviceId,
                            status = if (r.revoked) RemoteConnectionStatus.REVOKED else RemoteConnectionStatus.DISCONNECTED,
                            manufacturer = r.manufacturer,
                            model = r.model,
                            androidVersion = r.androidVersion,
                            apiLevel = r.apiLevel,
                            connectionType = r.connectionType
                        )
                    }
                }
                s.copy(
                    busy = false,
                    adbBinaryAvailable = probe.adbAvailable,
                    adbDiagnosticMessage = probe.message,
                    usbDevicesDetected = probe.usbDevices,
                    trustedDevices = updated,
                    snapshots = newSnaps,
                    statusMessage = probe.message
                )
            }
        }
    }

    fun startSecureHost(port: Int = SecureRemoteConnectionManager.DEFAULT_PORT) {
        scope.launch(Dispatchers.IO) {
            val res = secureManager.startListener(port)
            res.onSuccess { boundPort ->
                val offer = secureManager.createPairingOffer(boundPort)
                _state.update {
                    it.copy(
                        secureListenerActive = true,
                        secureListenerPort = boundPort,
                        pairingOffer = offer,
                        statusMessage = "Secure listener active on port $boundPort. Pairing code expires in 5 min.",
                        errorMessage = null
                    )
                }
            }.onFailure { err ->
                _state.update {
                    it.copy(errorMessage = "Could not start listener: ${err.message ?: err.javaClass.simpleName}")
                }
            }
        }
    }

    fun regeneratePairingCode() {
        val port = _state.value.secureListenerPort
        val offer = secureManager.createPairingOffer(port)
        _state.update {
            it.copy(
                pairingOffer = offer,
                statusMessage = "Generated new 6-digit pairing code."
            )
        }
    }

    fun stopSecureHost() {
        secureManager.stopListener()
        _state.update {
            it.copy(
                secureListenerActive = false,
                pairingOffer = null,
                statusMessage = "Secure remote listener stopped."
            )
        }
    }

    fun pairAndConnectWirelessAdb(host: String, port: Int, pairingCode: String) {
        _state.update { it.copy(busy = true, errorMessage = null) }
        scope.launch(Dispatchers.IO) {
            val pairRes = adbManager.pairWireless(host, port, pairingCode)
            pairRes.onSuccess { msg ->
                _state.update { it.copy(busy = false, statusMessage = msg) }
                appendLog("adb_pair", host, "Wireless ADB Pair", true, msg)
            }.onFailure { err ->
                val msg = err.message ?: "Pairing failed."
                _state.update { it.copy(busy = false, errorMessage = msg) }
                appendLog("adb_pair", host, "Wireless ADB Pair", false, msg)
            }
        }
    }

    fun connectWirelessAdb(host: String, port: Int) {
        _state.update { it.copy(busy = true, errorMessage = null) }
        scope.launch(Dispatchers.IO) {
            val res = adbManager.connectWireless(host, port)
            res.onSuccess { rec ->
                repository.upsert(rec)
                val snap = adbManager.inspectTelemetry(rec)
                syncDevicesAndSnapshot(rec.deviceId, snap, "Connected to Wireless ADB ${rec.displayName}.")
                appendLog(rec.deviceId, rec.displayName, "ADB Connect", true, snap.diagnosticsSummary ?: "OK")
            }.onFailure { err ->
                val msg = err.message ?: "ADB connect failed."
                _state.update { it.copy(busy = false, errorMessage = msg) }
                appendLog("adb_connect", "$host:$port", "ADB Connect", false, msg)
            }
        }
    }

    fun connectSecureRemotePeer(host: String, port: Int, pairingCode: String, expectedFingerprint: String? = null) {
        _state.update { it.copy(busy = true, errorMessage = null) }
        scope.launch(Dispatchers.IO) {
            val res = secureManager.connectToPeer(host, port, pairingCode, expectedFingerprint)
            res.onSuccess { rec ->
                val snap = RemoteDeviceSnapshot(
                    deviceId = rec.deviceId,
                    status = RemoteConnectionStatus.CONNECTED,
                    manufacturer = rec.manufacturer,
                    model = rec.model,
                    androidVersion = rec.androidVersion,
                    apiLevel = rec.apiLevel,
                    connectionType = rec.connectionType,
                    lastHeartbeatMs = System.currentTimeMillis(),
                    diagnosticsSummary = "Authenticated AES-256-GCM session established."
                )
                syncDevicesAndSnapshot(rec.deviceId, snap, "Paired & connected securely to ${rec.displayName}.")
                appendLog(rec.deviceId, rec.displayName, "Secure Pair", true, "AES-256-GCM session verified.")
            }.onFailure { err ->
                val msg = err.message ?: "Secure connection failed."
                _state.update { it.copy(busy = false, errorMessage = msg) }
                appendLog("sec_pair", "$host:$port", "Secure Pair", false, msg)
            }
        }
    }

    fun runDeviceOperation(
        deviceId: String,
        op: RemoteOperationScope,
        confirmedByUser: Boolean = false,
        filePathOrName: String? = null
    ) {
        if (op.requiresConfirmation && !confirmedByUser) {
            val dev = _state.value.trustedDevices.firstOrNull { it.deviceId == deviceId }
            _state.update {
                it.copy(
                    pendingSensitiveOp = PendingSensitiveOp(
                        deviceId = deviceId,
                        scope = op,
                        summary = "${op.label} on ${dev?.displayName ?: deviceId} requires explicit confirmation.",
                        filePathOrName = filePathOrName
                    )
                )
            }
            return
        }
        _state.update { it.copy(busy = true, errorMessage = null, pendingSensitiveOp = null) }
        scope.launch(Dispatchers.IO) {
            val rec = repository.findById(deviceId)
            if (rec == null || rec.revoked) {
                _state.update { it.copy(busy = false, errorMessage = "Device not found or trust revoked.") }
                return@launch
            }
            if (rec.connectionType == RemoteConnectionType.SECURE_REMOTE) {
                val payload = JSONObject().apply {
                    if (!filePathOrName.isNullOrBlank()) put("fileName", filePathOrName)
                }
                val res = secureManager.sendAuthorizedOperation(deviceId, op, confirmedByUser, payload)
                res.onSuccess { resp ->
                    val ok = resp.optBoolean("ok", true)
                    val msg = if (ok) "${op.label} completed." else resp.optString("error", "Denied by remote peer.")
                    val snap = SecureRemoteConnectionManager.parseSnapshotFromResponse(rec, resp)
                        .copy(diagnosticsSummary = msg)
                    syncDevicesAndSnapshot(deviceId, snap, msg)
                    appendLog(deviceId, rec.displayName, op.label, ok, msg)
                }.onFailure { err ->
                    val msg = err.message ?: "Remote operation failed."
                    _state.update { it.copy(busy = false, errorMessage = msg) }
                    appendLog(deviceId, rec.displayName, op.label, false, msg)
                }
            } else {
                if (op == RemoteOperationScope.FILE_TRANSFER && !filePathOrName.isNullOrBlank()) {
                    val pull = adbManager.safePullFile(
                        serial = rec.deviceId.removePrefix("adb_"),
                        remotePath = filePathOrName,
                        allowedDestDir = File(context.filesDir, "remote_received")
                    )
                    pull.onSuccess { f ->
                        val msg = "Pulled ${f.name} (${f.length()} bytes) safely."
                        _state.update { it.copy(busy = false, statusMessage = msg) }
                        appendLog(deviceId, rec.displayName, "Safe File Pull", true, msg)
                    }.onFailure { err ->
                        val msg = err.message ?: "File pull failed."
                        _state.update { it.copy(busy = false, errorMessage = msg) }
                        appendLog(deviceId, rec.displayName, "Safe File Pull", false, msg)
                    }
                } else {
                    val snap = adbManager.inspectTelemetry(rec)
                    val msg = snap.diagnosticsSummary ?: snap.lastError ?: "Refreshed"
                    syncDevicesAndSnapshot(deviceId, snap, msg)
                    appendLog(deviceId, rec.displayName, op.label, snap.status == RemoteConnectionStatus.CONNECTED, msg)
                }
            }
        }
    }

    fun dismissPendingSensitiveOp() {
        _state.update { it.copy(pendingSensitiveOp = null) }
    }

    fun disconnectDevice(deviceId: String) {
        scope.launch(Dispatchers.IO) {
            val rec = repository.findById(deviceId)
            if (rec?.connectionType == RemoteConnectionType.SECURE_REMOTE) {
                secureManager.disconnectDevice(deviceId)
            } else if (rec != null) {
                adbManager.disconnect(rec.deviceId.removePrefix("adb_"))
            }
            _state.update { s ->
                val prev = s.snapshots[deviceId] ?: RemoteDeviceSnapshot(deviceId)
                s.copy(
                    snapshots = s.snapshots + (deviceId to prev.copy(status = RemoteConnectionStatus.DISCONNECTED)),
                    statusMessage = "Disconnected ${rec?.displayName ?: deviceId}."
                )
            }
            appendLog(deviceId, rec?.displayName ?: deviceId, "Disconnect", true, "Session closed.")
        }
    }

    fun revokeDevice(deviceId: String) {
        scope.launch(Dispatchers.IO) {
            val rec = repository.findById(deviceId)
            secureManager.revokeDevice(deviceId)
            if (rec != null && rec.connectionType != RemoteConnectionType.SECURE_REMOTE) {
                adbManager.disconnect(rec.deviceId.removePrefix("adb_"))
            }
            val updated = repository.loadAll()
            _state.update { s ->
                val prev = s.snapshots[deviceId] ?: RemoteDeviceSnapshot(deviceId)
                s.copy(
                    trustedDevices = updated,
                    snapshots = s.snapshots + (deviceId to prev.copy(status = RemoteConnectionStatus.REVOKED)),
                    statusMessage = "Revoked trust & disconnected ${rec?.displayName ?: deviceId}."
                )
            }
            appendLog(deviceId, rec?.displayName ?: deviceId, "Revoke Session", true, "Trust revoked; re-pairing required.")
        }
    }

    fun cancelAll() {
        secureManager.cancelAll()
    }

    private suspend fun syncDevicesAndSnapshot(deviceId: String, snap: RemoteDeviceSnapshot, statusMsg: String) {
        val updated = repository.loadAll()
        _state.update { s ->
            s.copy(
                busy = false,
                trustedDevices = updated,
                snapshots = s.snapshots + (deviceId to snap),
                selectedDeviceId = deviceId,
                statusMessage = statusMsg
            )
        }
    }

    private fun appendLog(deviceId: String, label: String, op: String, allowed: Boolean, detail: String) {
        val entry = RemoteOperationLogEntry(
            id = logSeq.getAndIncrement(),
            timestampMs = System.currentTimeMillis(),
            deviceId = deviceId,
            deviceLabel = label,
            operation = op,
            allowed = allowed,
            detail = detail
        )
        _state.update { s ->
            s.copy(operationLogs = (listOf(entry) + s.operationLogs).take(100))
        }
    }

    companion object {
        private fun collectLocalDeviceInfo(context: Context): JSONObject {
            val bat = runCatching { BatteryDiagnosticsEngine.inspect(context) }.getOrNull()
            val therm = runCatching { ThermalDiagnosticsEngine.inspect(context) }.getOrNull()
            val (totalGb, freeGb) = runCatching {
                val stat = StatFs(Environment.getDataDirectory().path)
                val t = stat.totalBytes / (1024.0 * 1024.0 * 1024.0)
                val f = stat.availableBytes / (1024.0 * 1024.0 * 1024.0)
                t to f
            }.getOrDefault(-1.0 to -1.0)
            return JSONObject().apply {
                put("manufacturer", Build.MANUFACTURER ?: "Android")
                put("model", Build.MODEL ?: "Device")
                put("androidVersion", Build.VERSION.RELEASE ?: "?")
                put("apiLevel", Build.VERSION.SDK_INT)
                put("batteryLevel", bat?.levelPercent ?: -1)
                put("batteryTempC", bat?.temperatureC?.toDouble() ?: Double.NaN)
                put("chargingState", bat?.chargingState ?: "Unavailable")
                put("thermalStatus", therm?.osThermalStatusLabel ?: "Unavailable")
                put("storageTotalGb", totalGb)
                put("storageFreeGb", freeGb)
            }
        }
    }
}
