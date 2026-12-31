package com.example.data.model

enum class RemoteConnectionType(val label: String, val shortTag: String) {
    ADB_USB("USB ADB", "USB"),
    ADB_WIRELESS("Wireless ADB", "W-ADB"),
    SECURE_REMOTE("Secure Remote (AES-GCM)", "TLS/GCM")
}

enum class RemoteConnectionStatus(val label: String) {
    DISCONNECTED("Disconnected"),
    PAIRING("Pairing"),
    AUTHENTICATING("Authenticating"),
    CONNECTED("Connected"),
    INTERRUPTED("Interrupted"),
    REVOKED("Revoked"),
    ERROR("Error")
}

/**
 * Strict allowlist of authorized remote operations.
 * Unrestricted network shell execution is intentionally NOT part of this protocol.
 */
enum class RemoteOperationScope(
    val wireName: String,
    val label: String,
    val requiresConfirmation: Boolean = false
) {
    DEVICE_INFO("DEVICE_INFO", "Device Info"),
    BATTERY_THERMAL("BATTERY_THERMAL", "Battery & Thermal"),
    STORAGE_INSPECT("STORAGE_INSPECT", "Storage Info"),
    APP_INFO("APP_INFO", "App List"),
    DIAGNOSTICS("DIAGNOSTICS", "Diagnostics Summary"),
    FILE_TRANSFER("FILE_TRANSFER", "File Transfer", requiresConfirmation = true),
    SCREEN_VIEW_REQUEST("SCREEN_VIEW_REQUEST", "Screen View (Authorized)", requiresConfirmation = true);

    companion object {
        fun fromWire(name: String): RemoteOperationScope? =
            entries.firstOrNull { it.wireName == name }

        val defaultSafeScopes: Set<RemoteOperationScope> = setOf(
            DEVICE_INFO, BATTERY_THERMAL, STORAGE_INSPECT, APP_INFO, DIAGNOSTICS
        )
    }
}

data class RemoteDeviceRecord(
    val deviceId: String,
    val displayName: String,
    val manufacturer: String = "Unknown",
    val model: String = "Unknown",
    val androidVersion: String = "Unknown",
    val apiLevel: Int = 0,
    val fingerprintSha256: String,
    val endpointHost: String = "",
    val endpointPort: Int = 0,
    val connectionType: RemoteConnectionType,
    val allowedScopes: Set<RemoteOperationScope> = RemoteOperationScope.defaultSafeScopes,
    val pairedAtMs: Long,
    val lastConnectedMs: Long = 0L,
    val revoked: Boolean = false
)

data class RemoteBatteryInfo(
    val levelPercent: Int? = null,
    val temperatureC: Float? = null,
    val chargingState: String = "Unavailable"
)

data class RemoteThermalInfo(
    val osStatusLabel: String = "Unavailable",
    val peakZoneC: Float? = null
)

data class RemoteStorageInfo(
    val totalGb: Float? = null,
    val freeGb: Float? = null
)

data class RemoteDeviceSnapshot(
    val deviceId: String,
    val status: RemoteConnectionStatus = RemoteConnectionStatus.DISCONNECTED,
    val manufacturer: String = "Unknown",
    val model: String = "Unknown",
    val androidVersion: String = "Unknown",
    val apiLevel: Int = 0,
    val connectionType: RemoteConnectionType = RemoteConnectionType.SECURE_REMOTE,
    val battery: RemoteBatteryInfo = RemoteBatteryInfo(),
    val thermal: RemoteThermalInfo = RemoteThermalInfo(),
    val storage: RemoteStorageInfo = RemoteStorageInfo(),
    val installedAppCount: Int? = null,
    val diagnosticsSummary: String? = null,
    val latencyMs: Long? = null,
    val lastHeartbeatMs: Long = 0L,
    val lastError: String? = null
)

data class RemotePairingOffer(
    val code: String,
    val port: Int,
    val fingerprintSha256: String,
    val expiresAtMs: Long,
    val failedAttempts: Int = 0,
    val maxAttempts: Int = 5
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean = nowMs > expiresAtMs
    fun isLockedOut(): Boolean = failedAttempts >= maxAttempts
}

data class RemoteOperationLogEntry(
    val id: Long,
    val timestampMs: Long,
    val deviceId: String,
    val deviceLabel: String,
    val operation: String,
    val allowed: Boolean,
    val detail: String
)

data class RemoteFileTransferValidation(
    val valid: Boolean,
    val sanitizedFileName: String? = null,
    val resolvedPath: String? = null,
    val error: String? = null
)

data class PendingSensitiveOp(
    val deviceId: String,
    val scope: RemoteOperationScope,
    val summary: String,
    val filePathOrName: String? = null
)

data class RemoteControlUiState(
    val localFingerprintShort: String = "",
    val adbBinaryAvailable: Boolean = false,
    val adbDiagnosticMessage: String = "Tap Refresh to check USB & Wireless ADB availability.",
    val usbDevicesDetected: List<String> = emptyList(),
    val secureListenerActive: Boolean = false,
    val secureListenerPort: Int = 47821,
    val pairingOffer: RemotePairingOffer? = null,
    val trustedDevices: List<RemoteDeviceRecord> = emptyList(),
    val snapshots: Map<String, RemoteDeviceSnapshot> = emptyMap(),
    val selectedDeviceId: String? = null,
    val pendingSensitiveOp: PendingSensitiveOp? = null,
    val operationLogs: List<RemoteOperationLogEntry> = emptyList(),
    val busy: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
) {
    val activeConnectedCount: Int
        get() = snapshots.values.count { it.status == RemoteConnectionStatus.CONNECTED }
}
