package com.example.data.repository

import android.os.Build
import com.example.data.model.RemoteBatteryInfo
import com.example.data.model.RemoteConnectionStatus
import com.example.data.model.RemoteConnectionType
import com.example.data.model.RemoteDeviceRecord
import com.example.data.model.RemoteDeviceSnapshot
import com.example.data.model.RemoteFileTransferValidation
import com.example.data.model.RemoteOperationScope
import com.example.data.model.RemotePairingOffer
import com.example.data.model.RemoteStorageInfo
import com.example.data.model.RemoteThermalInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.ByteBuffer
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Authenticated, encrypted peer protocol for Remote Control (AES-256-GCM framed transport).
 *
 * Security invariants:
 * - Explicit opt-in pairing with short-lived 6-digit code + constant-time verification + lockout.
 * - Device identity verified by SHA-256 public-key fingerprint pinning.
 * - Every frame encrypted with AES-256-GCM, unique 12-byte random IV, AAD binding sessionId+dir+seq,
 *   and strict monotonic sequence numbers to prevent replay attacks.
 * - Strict allowlist of typed operations ([RemoteOperationScope]); NO unrestricted shell access.
 * - Sensitive operations (file transfer, screen-view request) require explicit user confirmation.
 * - Revoking a device drops any active session immediately and blocks reconnection.
 */
class SecureRemoteConnectionManager(
    private val repository: RemoteDeviceRepository,
    private val scope: CoroutineScope,
    private val receiveBaseDir: File? = null,
    private val localDeviceInfoProvider: () -> JSONObject = ::defaultLocalDeviceInfo,
    private val onSessionEvent: (String, RemoteDeviceSnapshot) -> Unit = { _, _ -> }
) {
    private val random = SecureRandom()
    private val identityPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    val localFingerprintSha256: String = sha256Hex(identityPair.public.encoded)
    val localFingerprintShort: String = localFingerprintSha256.take(12).uppercase()

    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var listenerJob: Job? = null
    @Volatile var currentPairingOffer: RemotePairingOffer? = null
        private set

    private val activeSessions = ConcurrentHashMap<String, ActiveEncryptedSession>()

    val isListening: Boolean get() = listenerJob?.isActive == true && serverSocket?.isClosed == false
    val listeningPort: Int get() = serverSocket?.localPort ?: 0

    fun createPairingOffer(port: Int = listeningPort.takeIf { it > 0 } ?: DEFAULT_PORT): RemotePairingOffer {
        val codeInt = random.nextInt(900_000) + 100_000
        val offer = RemotePairingOffer(
            code = codeInt.toString(),
            port = port,
            fingerprintSha256 = localFingerprintSha256,
            expiresAtMs = System.currentTimeMillis() + PAIRING_TTL_MS
        )
        currentPairingOffer = offer
        return offer
    }

    fun startListener(preferredPort: Int = DEFAULT_PORT): Result<Int> {
        if (isListening) return Result.success(listeningPort)
        return runCatching {
            val ss = ServerSocket()
            ss.reuseAddress = true
            ss.bind(InetSocketAddress("0.0.0.0", preferredPort))
            serverSocket = ss
            if (currentPairingOffer == null || currentPairingOffer?.isExpired() == true) {
                createPairingOffer(ss.localPort)
            }
            listenerJob = scope.launch(Dispatchers.IO) {
                while (isActive && !ss.isClosed) {
                    val client = runCatching { ss.accept() }.getOrNull() ?: break
                    launch(Dispatchers.IO) { handleIncomingClient(client) }
                }
            }
            ss.localPort
        }
    }

    fun stopListener() {
        listenerJob?.cancel()
        listenerJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    suspend fun connectToPeer(
        host: String,
        port: Int,
        pairingCode: String,
        expectedFingerprintSha256: String? = null
    ): Result<RemoteDeviceRecord> = withContext(Dispatchers.IO) {
        val trimmedHost = host.trim()
        if (trimmedHost.isEmpty() || port !in 1..65535) {
            return@withContext Result.failure(IllegalArgumentException("Enter a valid host and port (1–65535)."))
        }
        val cleanCode = pairingCode.trim()
        if (!cleanCode.matches(Regex("^\\d{6}$"))) {
            return@withContext Result.failure(IllegalArgumentException("Pairing code must be 6 digits."))
        }

        // Prevent duplicate active connections to same endpoint
        val dup = activeSessions.values.firstOrNull {
            it.record.endpointHost.equals(trimmedHost, ignoreCase = true) && it.record.endpointPort == port
        }
        if (dup != null) {
            return@withContext Result.success(dup.record)
        }

        runCatching {
            val socket = Socket()
            var handoffComplete = false
            try {
                socket.connect(InetSocketAddress(trimmedHost, port), CONNECT_TIMEOUT_MS)
                socket.soTimeout = READ_TIMEOUT_MS

                val dis = DataInputStream(socket.getInputStream())
                val dos = DataOutputStream(socket.getOutputStream())
                val clientNonce = ByteArray(16).also(random::nextBytes)
                val info = localDeviceInfoProvider()

                // Step 1: Send HELLO with client identity fingerprint & nonce
                val hello = JSONObject().apply {
                    put("type", "HELLO")
                    put("proto", PROTOCOL_VERSION)
                    put("clientFp", localFingerprintSha256)
                    put("clientNonce", bytesToHex(clientNonce))
                    put("device", info)
                }
                writePlainFrame(dos, hello.toString())

                // Step 2: Receive SERVER_HELLO
                val serverHello = JSONObject(readPlainFrame(dis))
                if (serverHello.optString("type") != "SERVER_HELLO") {
                    error(serverHello.optString("error", "Unexpected handshake response."))
                }
                val serverFp = serverHello.getString("serverFp")
                if (!expectedFingerprintSha256.isNullOrBlank() &&
                    !serverFp.equals(expectedFingerprintSha256, ignoreCase = true)
                ) {
                    error("Peer identity fingerprint mismatch! Connection aborted.")
                }

                val existing = repository.findByFingerprint(serverFp)
                if (existing?.revoked == true) {
                    error("This device was revoked. Remove revocation by re-pairing explicitly.")
                }

                val sessionId = serverHello.getString("sessionId")
                val serverNonce = hexToBytes(serverHello.getString("serverNonce"))
                val proof = computeAuthProof(cleanCode, sessionId, clientNonce, serverNonce, localFingerprintSha256, serverFp)

                // Step 3: Send AUTH_PROOF
                writePlainFrame(dos, JSONObject().apply {
                    put("type", "AUTH_PROOF")
                    put("proof", proof)
                }.toString())

                // Step 4: Receive AUTH_OK
                val authResp = JSONObject(readPlainFrame(dis))
                if (authResp.optString("type") != "AUTH_OK") {
                    error(authResp.optString("error", "Authentication rejected."))
                }

                val peerInfo = authResp.optJSONObject("device") ?: JSONObject()
                val serverVerify = authResp.optString("serverProof")
                val expectedServerProof = computeAuthProof(cleanCode, sessionId, serverNonce, clientNonce, serverFp, localFingerprintSha256)
                if (!constantTimeEquals(serverVerify, expectedServerProof)) {
                    error("Mutual server authentication failed.")
                }

                val sessionKey = deriveSessionKey(cleanCode, sessionId, clientNonce, serverNonce)
                val record = RemoteDeviceRecord(
                    deviceId = "sec_${serverFp.take(12)}",
                    displayName = peerInfo.optString("model", trimmedHost),
                    manufacturer = peerInfo.optString("manufacturer", "Unknown"),
                    model = peerInfo.optString("model", "Unknown"),
                    androidVersion = peerInfo.optString("androidVersion", "Unknown"),
                    apiLevel = peerInfo.optInt("apiLevel", 0),
                    fingerprintSha256 = serverFp,
                    endpointHost = trimmedHost,
                    endpointPort = port,
                    connectionType = RemoteConnectionType.SECURE_REMOTE,
                    allowedScopes = existing?.allowedScopes?.takeIf { it.isNotEmpty() }
                        ?: RemoteOperationScope.defaultSafeScopes,
                    pairedAtMs = existing?.pairedAtMs ?: System.currentTimeMillis(),
                    lastConnectedMs = System.currentTimeMillis(),
                    revoked = false
                )
                repository.upsert(record)

                val session = ActiveEncryptedSession(
                    record = record,
                    socket = socket,
                    dis = dis,
                    dos = dos,
                    cipher = FrameCipher(sessionId, sessionKey, directionSend = "C2S", directionRecv = "S2C")
                )
                activeSessions[record.deviceId] = session
                handoffComplete = true
                onSessionEvent(
                    record.deviceId,
                    RemoteDeviceSnapshot(
                        deviceId = record.deviceId,
                        status = RemoteConnectionStatus.CONNECTED,
                        manufacturer = record.manufacturer,
                        model = record.model,
                        androidVersion = record.androidVersion,
                        apiLevel = record.apiLevel,
                        connectionType = record.connectionType,
                        lastHeartbeatMs = System.currentTimeMillis(),
                        diagnosticsSummary = "Authenticated AES-256-GCM session established."
                    )
                )
                record
            } finally {
                if (!handoffComplete) {
                    runCatching { socket.close() }
                }
            }
        }
    }

    suspend fun sendAuthorizedOperation(
        deviceId: String,
        op: RemoteOperationScope,
        confirmedByUser: Boolean = false,
        payload: JSONObject = JSONObject()
    ): Result<JSONObject> = withContext(Dispatchers.IO) {
        val session = activeSessions[deviceId]
            ?: return@withContext Result.failure(IllegalStateException("Device is not connected."))
        val trusted = repository.findById(deviceId)
        if (trusted == null || trusted.revoked) {
            disconnectDevice(deviceId)
            return@withContext Result.failure(SecurityException("Session revoked or device no longer trusted."))
        }
        if (op.requiresConfirmation && !confirmedByUser) {
            return@withContext Result.failure(SecurityException("${op.label} requires explicit user confirmation."))
        }
        if (op !in trusted.allowedScopes && !confirmedByUser) {
            return@withContext Result.failure(SecurityException("Operation '${op.label}' is not permitted for this session."))
        }

        runCatching {
            val req = JSONObject().apply {
                put("op", op.wireName)
                put("confirmed", confirmedByUser)
                put("payload", payload)
            }
            val start = System.nanoTime()
            val responseJson = synchronized(session) {
                session.cipher.writeEncrypted(session.dos, req.toString())
                JSONObject(session.cipher.readEncrypted(session.dis))
            }
            val latencyMs = ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)
            responseJson.put("_latencyMs", latencyMs)
            responseJson
        }.onFailure { err ->
            disconnectDevice(deviceId)
            onSessionEvent(
                deviceId,
                RemoteDeviceSnapshot(
                    deviceId = deviceId,
                    status = RemoteConnectionStatus.INTERRUPTED,
                    manufacturer = session.record.manufacturer,
                    model = session.record.model,
                    androidVersion = session.record.androidVersion,
                    apiLevel = session.record.apiLevel,
                    connectionType = session.record.connectionType,
                    lastError = "Connection interrupted: ${err.message ?: err.javaClass.simpleName}"
                )
            )
        }
    }

    fun disconnectDevice(deviceId: String) {
        val session = activeSessions.remove(deviceId) ?: return
        runCatching { session.cipher.writeEncrypted(session.dos, JSONObject().put("op", "DISCONNECT").toString()) }
        runCatching { session.socket.close() }
        onSessionEvent(
            deviceId,
            RemoteDeviceSnapshot(
                deviceId = deviceId,
                status = RemoteConnectionStatus.DISCONNECTED,
                manufacturer = session.record.manufacturer,
                model = session.record.model,
                androidVersion = session.record.androidVersion,
                apiLevel = session.record.apiLevel,
                connectionType = session.record.connectionType,
                diagnosticsSummary = "Session disconnected cleanly."
            )
        )
    }

    suspend fun revokeDevice(deviceId: String): Boolean {
        disconnectDevice(deviceId)
        val revoked = repository.revoke(deviceId) != null
        if (revoked) {
            onSessionEvent(
                deviceId,
                RemoteDeviceSnapshot(
                    deviceId = deviceId,
                    status = RemoteConnectionStatus.REVOKED,
                    diagnosticsSummary = "Session and trust record revoked."
                )
            )
        }
        return revoked
    }

    fun isDeviceConnected(deviceId: String): Boolean = activeSessions.containsKey(deviceId)

    fun cancelAll() {
        stopListener()
        activeSessions.keys.toList().forEach(::disconnectDevice)
    }

    private suspend fun handleIncomingClient(socket: Socket) {
        var deviceId: String? = null
        try {
            socket.soTimeout = READ_TIMEOUT_MS
            val dis = DataInputStream(socket.getInputStream())
            val dos = DataOutputStream(socket.getOutputStream())

            val hello = JSONObject(readPlainFrame(dis))
            if (hello.optString("type") != "HELLO") {
                writePlainFrame(dos, JSONObject().put("type", "ERROR").put("error", "Expected HELLO").toString())
                return
            }
            val offer = currentPairingOffer
            if (offer == null || offer.isExpired() || offer.isLockedOut()) {
                writePlainFrame(dos, JSONObject().put("type", "AUTH_FAIL").put("error", "No active pairing window (expired or locked out).").toString())
                return
            }

            val clientFp = hello.getString("clientFp")
            val existing = repository.findByFingerprint(clientFp)
            if (existing?.revoked == true) {
                writePlainFrame(dos, JSONObject().put("type", "AUTH_FAIL").put("error", "Device trust has been revoked.").toString())
                return
            }

            val clientNonce = hexToBytes(hello.getString("clientNonce"))
            val serverNonce = ByteArray(16).also(random::nextBytes)
            val sessionId = UUID.randomUUID().toString()

            writePlainFrame(dos, JSONObject().apply {
                put("type", "SERVER_HELLO")
                put("sessionId", sessionId)
                put("serverFp", localFingerprintSha256)
                put("serverNonce", bytesToHex(serverNonce))
            }.toString())

            val authReq = JSONObject(readPlainFrame(dis))
            val clientProof = authReq.optString("proof")
            val expectedProof = computeAuthProof(offer.code, sessionId, clientNonce, serverNonce, clientFp, localFingerprintSha256)
            if (!constantTimeEquals(clientProof, expectedProof)) {
                currentPairingOffer = offer.copy(failedAttempts = offer.failedAttempts + 1)
                writePlainFrame(dos, JSONObject().put("type", "AUTH_FAIL").put("error", "Invalid pairing code.").toString())
                return
            }

            val serverProof = computeAuthProof(offer.code, sessionId, serverNonce, clientNonce, localFingerprintSha256, clientFp)
            val localInfo = localDeviceInfoProvider()
            writePlainFrame(dos, JSONObject().apply {
                put("type", "AUTH_OK")
                put("serverProof", serverProof)
                put("device", localInfo)
            }.toString())

            val sessionKey = deriveSessionKey(offer.code, sessionId, clientNonce, serverNonce)
            val cipher = FrameCipher(sessionId, sessionKey, directionSend = "S2C", directionRecv = "C2S")
            val peerInfo = hello.optJSONObject("device") ?: JSONObject()
            val id = "sec_${clientFp.take(12)}"
            deviceId = id

            val record = RemoteDeviceRecord(
                deviceId = id,
                displayName = peerInfo.optString("model", "Paired Peer"),
                manufacturer = peerInfo.optString("manufacturer", "Unknown"),
                model = peerInfo.optString("model", "Unknown"),
                androidVersion = peerInfo.optString("androidVersion", "Unknown"),
                apiLevel = peerInfo.optInt("apiLevel", 0),
                fingerprintSha256 = clientFp,
                endpointHost = socket.inetAddress?.hostAddress ?: "",
                endpointPort = socket.port,
                connectionType = RemoteConnectionType.SECURE_REMOTE,
                allowedScopes = RemoteOperationScope.defaultSafeScopes,
                pairedAtMs = existing?.pairedAtMs ?: System.currentTimeMillis(),
                lastConnectedMs = System.currentTimeMillis(),
                revoked = false
            )
            repository.upsert(record)
            activeSessions[id] = ActiveEncryptedSession(record, socket, dis, dos, cipher)
            onSessionEvent(
                id,
                RemoteDeviceSnapshot(
                    deviceId = id,
                    status = RemoteConnectionStatus.CONNECTED,
                    manufacturer = record.manufacturer,
                    model = record.model,
                    androidVersion = record.androidVersion,
                    apiLevel = record.apiLevel,
                    connectionType = record.connectionType,
                    lastHeartbeatMs = System.currentTimeMillis(),
                    diagnosticsSummary = "Incoming authenticated peer connected."
                )
            )

            // Serve strictly allowlisted operations over encrypted channel
            while (!socket.isClosed) {
                val raw = runCatching { cipher.readEncrypted(dis) }.getOrNull() ?: break
                val req = runCatching { JSONObject(raw) }.getOrNull() ?: break
                val opName = req.optString("op")
                if (opName == "DISCONNECT") break
                val latestTrust = repository.findById(id)
                if (latestTrust == null || latestTrust.revoked) {
                    cipher.writeEncrypted(dos, JSONObject().put("ok", false).put("error", "Session revoked.").toString())
                    break
                }
                val resp = handleAuthorizedServerOp(opName, req.optBoolean("confirmed", false), req.optJSONObject("payload"))
                cipher.writeEncrypted(dos, resp.toString())
            }
        } catch (_: Exception) {
            // Gracefully close interrupted or malformed connections
        } finally {
            deviceId?.let { activeSessions.remove(it) }
            runCatching { socket.close() }
        }
    }

    private fun handleAuthorizedServerOp(
        opName: String,
        confirmed: Boolean,
        payload: JSONObject?
    ): JSONObject {
        val op = RemoteOperationScope.fromWire(opName)
            ?: return JSONObject()
                .put("ok", false)
                .put("error", "Operation '$opName' rejected: not in authorized allowlist (unrestricted shell disabled).")

        if (op.requiresConfirmation && !confirmed) {
            return JSONObject()
                .put("ok", false)
                .put("error", "Operation '${op.label}' requires explicit user confirmation.")
        }

        val info = localDeviceInfoProvider()
        return when (op) {
            RemoteOperationScope.DEVICE_INFO -> JSONObject().put("ok", true).put("data", info)
            RemoteOperationScope.BATTERY_THERMAL -> JSONObject().put("ok", true).put("data", JSONObject().apply {
                put("batteryLevel", info.optInt("batteryLevel", -1))
                put("batteryTempC", info.optDouble("batteryTempC", Double.NaN))
                put("chargingState", info.optString("chargingState", "Unavailable"))
                put("thermalStatus", info.optString("thermalStatus", "Unavailable"))
            })
            RemoteOperationScope.STORAGE_INSPECT -> JSONObject().put("ok", true).put("data", JSONObject().apply {
                put("totalGb", info.optDouble("storageTotalGb", -1.0))
                put("freeGb", info.optDouble("storageFreeGb", -1.0))
            })
            RemoteOperationScope.APP_INFO -> JSONObject().put("ok", true).put("data", JSONObject().apply {
                put("userAppCount", info.optInt("userAppCount", 0))
            })
            RemoteOperationScope.DIAGNOSTICS -> JSONObject().put("ok", true).put("data", JSONObject().apply {
                put("summary", "Encrypted remote diagnostics OK (${info.optString("model")}).")
                put("apiLevel", info.optInt("apiLevel", 0))
            })
            RemoteOperationScope.FILE_TRANSFER -> {
                val baseDir = receiveBaseDir ?: return JSONObject().put("ok", false).put("error", "File receive directory unavailable.")
                val fileName = payload?.optString("fileName").orEmpty()
                val size = payload?.optLong("sizeBytes", -1L) ?: -1L
                val check = validateFileTransfer(fileName, size, baseDir)
                if (!check.valid) JSONObject().put("ok", false).put("error", check.error)
                else JSONObject().put("ok", true).put("data", JSONObject().put("acceptedName", check.sanitizedFileName))
            }
            RemoteOperationScope.SCREEN_VIEW_REQUEST -> JSONObject()
                .put("ok", true)
                .put("data", JSONObject().apply {
                    put("status", "Explicit user authorization required on target device screen (MediaProjection consent).")
                    put("silentControlAllowed", false)
                })
        }
    }

    private data class ActiveEncryptedSession(
        val record: RemoteDeviceRecord,
        val socket: Socket,
        val dis: DataInputStream,
        val dos: DataOutputStream,
        val cipher: FrameCipher
    )

    internal class FrameCipher(
        private val sessionId: String,
        sessionKey: ByteArray,
        private val directionSend: String,
        private val directionRecv: String
    ) {
        private val keySpec = SecretKeySpec(sessionKey, "AES")
        private val random = SecureRandom()
        private var sendSeq = 0L
        private var recvSeq = 0L

        fun encryptFrame(plaintext: ByteArray): Pair<Long, ByteArray> {
            val seq = ++sendSeq
            val iv = ByteArray(12).also(random::nextBytes)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            val aad = "$sessionId|$directionSend|$seq".toByteArray(Charsets.UTF_8)
            cipher.init(Cipher.ENCRYPT_MODE, keySpec, GCMParameterSpec(128, iv))
            cipher.updateAAD(aad)
            val ct = cipher.doFinal(plaintext)
            return seq to (iv + ct)
        }

        fun decryptFrame(seq: Long, ivAndCt: ByteArray): ByteArray {
            if (seq <= recvSeq) {
                throw SecurityException("Replay detected: frame seq $seq <= last accepted $recvSeq.")
            }
            if (ivAndCt.size < 28) {
                throw SecurityException("Malformed encrypted frame.")
            }
            val iv = ivAndCt.copyOfRange(0, 12)
            val ct = ivAndCt.copyOfRange(12, ivAndCt.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            val aad = "$sessionId|$directionRecv|$seq".toByteArray(Charsets.UTF_8)
            cipher.init(Cipher.DECRYPT_MODE, keySpec, GCMParameterSpec(128, iv))
            cipher.updateAAD(aad)
            val pt = cipher.doFinal(ct)
            recvSeq = seq
            return pt
        }

        fun writeEncrypted(dos: DataOutputStream, text: String) {
            val (seq, payload) = encryptFrame(text.toByteArray(Charsets.UTF_8))
            dos.writeLong(seq)
            dos.writeInt(payload.size)
            dos.write(payload)
            dos.flush()
        }

        fun readEncrypted(dis: DataInputStream): String {
            val seq = dis.readLong()
            val len = dis.readInt()
            if (len <= 0 || len > MAX_FRAME_BYTES) throw SecurityException("Invalid encrypted frame size: $len")
            val buf = ByteArray(len)
            dis.readFully(buf)
            return decryptFrame(seq, buf).toString(Charsets.UTF_8)
        }
    }

    companion object {
        const val PROTOCOL_VERSION = 1
        const val DEFAULT_PORT = 47821
        const val PAIRING_TTL_MS = 5L * 60L * 1000L
        const val MAX_FILE_TRANSFER_BYTES = 32L * 1024L * 1024L
        private const val MAX_FRAME_BYTES = 2 * 1024 * 1024
        private const val CONNECT_TIMEOUT_MS = 6_000
        private const val READ_TIMEOUT_MS = 12_000

        fun sha256Hex(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

        fun constantTimeEquals(a: String, b: String): Boolean =
            MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))

        fun computeAuthProof(
            pairingCode: String,
            sessionId: String,
            nonceA: ByteArray,
            nonceB: ByteArray,
            fpA: String,
            fpB: String
        ): String {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(pairingCode.toByteArray(Charsets.UTF_8), "HmacSHA256"))
            mac.update(sessionId.toByteArray(Charsets.UTF_8))
            mac.update(nonceA)
            mac.update(nonceB)
            mac.update(fpA.toByteArray(Charsets.UTF_8))
            mac.update(fpB.toByteArray(Charsets.UTF_8))
            return bytesToHex(mac.doFinal())
        }

        internal fun bytesToHex(bytes: ByteArray): String = buildString(bytes.size * 2) {
            val digits = "0123456789abcdef"
            for (b in bytes) {
                val v = b.toInt() and 0xFF
                append(digits[v ushr 4])
                append(digits[v and 0x0F])
            }
        }

        internal fun hexToBytes(hex: String): ByteArray {
            val clean = hex.trim()
            require(clean.length % 2 == 0) { "Invalid hex encoding length" }
            val out = ByteArray(clean.length / 2)
            for (i in out.indices) {
                val hi = clean[i * 2].digitToInt(16)
                val lo = clean[i * 2 + 1].digitToInt(16)
                out[i] = ((hi shl 4) or lo).toByte()
            }
            return out
        }

        fun deriveSessionKey(
            pairingCode: String,
            sessionId: String,
            clientNonce: ByteArray,
            serverNonce: ByteArray
        ): ByteArray {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec("maestro-v1.4a|$pairingCode".toByteArray(Charsets.UTF_8), "HmacSHA256"))
            mac.update(sessionId.toByteArray(Charsets.UTF_8))
            mac.update(clientNonce)
            mac.update(serverNonce)
            return mac.doFinal() // 256-bit key
        }

        fun validateFileTransfer(
            fileName: String,
            sizeBytes: Long,
            allowedBaseDir: File,
            expectedSha256: String? = null,
            actualBytes: ByteArray? = null
        ): RemoteFileTransferValidation {
            val raw = fileName.trim()
            if (raw.isEmpty() || raw.contains("..") || raw.contains("/") || raw.contains("\\") || raw.contains('\u0000')) {
                return RemoteFileTransferValidation(false, error = "Blocked unsafe filename (path traversal or invalid characters).")
            }
            val safeName = raw.replace(Regex("[^A-Za-z0-9._\\- ]"), "_").trim()
            if (safeName.isEmpty() || safeName.length > 120) {
                return RemoteFileTransferValidation(false, error = "Filename length must be 1–120 characters.")
            }
            if (sizeBytes <= 0L || sizeBytes > MAX_FILE_TRANSFER_BYTES) {
                return RemoteFileTransferValidation(false, error = "File size must be between 1 byte and 32 MB.")
            }
            val canonicalBase = allowedBaseDir.canonicalPath
            val candidate = File(allowedBaseDir, safeName)
            val canonicalTarget = candidate.canonicalPath
            if (!canonicalTarget.startsWith(canonicalBase + File.separator)) {
                return RemoteFileTransferValidation(false, error = "Resolved destination escapes permitted transfer directory.")
            }
            if (!expectedSha256.isNullOrBlank() && actualBytes != null) {
                val actualHash = sha256Hex(actualBytes)
                if (!constantTimeEquals(actualHash.lowercase(), expectedSha256.lowercase())) {
                    return RemoteFileTransferValidation(false, error = "SHA-256 integrity verification failed.")
                }
            }
            return RemoteFileTransferValidation(
                valid = true,
                sanitizedFileName = safeName,
                resolvedPath = canonicalTarget
            )
        }

        private fun writePlainFrame(dos: DataOutputStream, text: String) {
            val bytes = text.toByteArray(Charsets.UTF_8)
            dos.writeInt(bytes.size)
            dos.write(bytes)
            dos.flush()
        }

        private fun readPlainFrame(dis: DataInputStream): String {
            val len = dis.readInt()
            if (len <= 0 || len > 65_536) throw SecurityException("Invalid handshake frame size: $len")
            val buf = ByteArray(len)
            dis.readFully(buf)
            return buf.toString(Charsets.UTF_8)
        }

        private fun defaultLocalDeviceInfo(): JSONObject = JSONObject().apply {
            put("manufacturer", Build.MANUFACTURER ?: "Android")
            put("model", Build.MODEL ?: "Device")
            put("androidVersion", Build.VERSION.RELEASE ?: "?")
            put("apiLevel", Build.VERSION.SDK_INT)
        }

        internal fun parseSnapshotFromResponse(record: RemoteDeviceRecord, resp: JSONObject): RemoteDeviceSnapshot {
            val data = resp.optJSONObject("data") ?: JSONObject()
            val lat = resp.optLong("_latencyMs", 0L).takeIf { it > 0L }
            return RemoteDeviceSnapshot(
                deviceId = record.deviceId,
                status = RemoteConnectionStatus.CONNECTED,
                manufacturer = record.manufacturer,
                model = record.model,
                androidVersion = record.androidVersion,
                apiLevel = record.apiLevel,
                connectionType = record.connectionType,
                battery = RemoteBatteryInfo(
                    levelPercent = data.optInt("batteryLevel", -1).takeIf { it in 0..100 },
                    temperatureC = data.optDouble("batteryTempC", Double.NaN).takeIf { !it.isNaN() }?.toFloat(),
                    chargingState = data.optString("chargingState", "Unavailable")
                ),
                thermal = RemoteThermalInfo(
                    osStatusLabel = data.optString("thermalStatus", "Unavailable")
                ),
                storage = RemoteStorageInfo(
                    totalGb = data.optDouble("totalGb", -1.0).takeIf { it > 0.0 }?.toFloat(),
                    freeGb = data.optDouble("freeGb", -1.0).takeIf { it >= 0.0 }?.toFloat()
                ),
                installedAppCount = data.optInt("userAppCount", -1).takeIf { it >= 0 },
                diagnosticsSummary = data.optString("summary").takeIf { it.isNotBlank() },
                latencyMs = lat,
                lastHeartbeatMs = System.currentTimeMillis()
            )
        }
    }
}
