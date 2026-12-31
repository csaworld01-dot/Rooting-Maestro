package com.example

import com.example.data.model.RemoteConnectionType
import com.example.data.model.RemoteDeviceRecord
import com.example.data.model.RemoteOperationScope
import com.example.data.model.RemotePairingOffer
import com.example.data.repository.AdbConnectionManager
import com.example.data.repository.RemoteDeviceRepository
import com.example.data.repository.SecureRemoteConnectionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RemoteControlSystemTest {

    @get:Rule
    val tempDir = TemporaryFolder()

    @Test
    fun pairingOffer_expiryAndLockoutEnforced() {
        val now = 1_000_000L
        val offer = RemotePairingOffer(
            code = "123456",
            port = 47821,
            fingerprintSha256 = "abc",
            expiresAtMs = now + 10_000L,
            failedAttempts = 0,
            maxAttempts = 5
        )
        assertFalse(offer.isExpired(now + 5_000L))
        assertTrue(offer.isExpired(now + 10_001L))
        assertFalse(offer.copy(failedAttempts = 4).isLockedOut())
        assertTrue(offer.copy(failedAttempts = 5).isLockedOut())
    }

    @Test
    fun frameCipher_encryptDecryptAndRejectsReplay() {
        val key = SecureRemoteConnectionManager.deriveSessionKey(
            pairingCode = "654321",
            sessionId = "sess-1",
            clientNonce = ByteArray(16) { 1 },
            serverNonce = ByteArray(16) { 2 }
        )
        val sender = SecureRemoteConnectionManager.FrameCipher("sess-1", key, "C2S", "S2C")
        val receiver = SecureRemoteConnectionManager.FrameCipher("sess-1", key, "S2C", "C2S")

        val (seq1, frame1) = sender.encryptFrame("hello-secret".toByteArray(Charsets.UTF_8))
        val plain = receiver.decryptFrame(seq1, frame1).toString(Charsets.UTF_8)
        assertEquals("hello-secret", plain)

        // Replay of seq1 must throw SecurityException
        var replayBlocked = false
        try {
            receiver.decryptFrame(seq1, frame1)
        } catch (_: SecurityException) {
            replayBlocked = true
        }
        assertTrue("Replayed frame sequence must be rejected", replayBlocked)
    }

    @Test
    fun allowlist_excludesUnrestrictedShell() {
        val shellAttempt = RemoteOperationScope.fromWire("SHELL_EXEC")
        assertEquals(null, shellAttempt)
        assertTrue(RemoteOperationScope.FILE_TRANSFER.requiresConfirmation)
        assertTrue(RemoteOperationScope.SCREEN_VIEW_REQUEST.requiresConfirmation)
        assertFalse(RemoteOperationScope.DEVICE_INFO.requiresConfirmation)
    }

    @Test
    fun loopbackHandshake_encryptsOpsEnforcesAuthConfirmAndRevocation() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val serverRepo = RemoteDeviceRepository(storageFile = File(tempDir.root, "server_devices.json"))
        val clientRepo = RemoteDeviceRepository(storageFile = File(tempDir.root, "client_devices.json"))
        val recvDir = File(tempDir.root, "received").apply { mkdirs() }

        val serverInfo = {
            JSONObject()
                .put("manufacturer", "TestOEM")
                .put("model", "ServerPhone")
                .put("androidVersion", "15")
                .put("apiLevel", 35)
                .put("batteryLevel", 82)
                .put("batteryTempC", 31.5)
                .put("storageTotalGb", 128.0)
                .put("storageFreeGb", 64.0)
        }
        val clientInfo = {
            JSONObject()
                .put("manufacturer", "TestOEM")
                .put("model", "ClientPhone")
                .put("androidVersion", "14")
                .put("apiLevel", 34)
        }

        val server = SecureRemoteConnectionManager(serverRepo, scope, recvDir, serverInfo)
        val client = SecureRemoteConnectionManager(clientRepo, scope, recvDir, clientInfo)

        try {
            val port = server.startListener(0).getOrThrow()
            val offer = server.createPairingOffer(port)

            // 1. Wrong pairing code fails
            val badCode = if (offer.code == "000000") "999999" else "000000"
            assertTrue(client.connectToPeer("127.0.0.1", port, badCode).isFailure)

            // 2. Wrong expected fingerprint fails (pinning check)
            assertTrue(client.connectToPeer("127.0.0.1", port, offer.code, "deadbeef".repeat(8)).isFailure)

            // 3. Valid pairing code + pinned fingerprint succeeds
            val record = client.connectToPeer("127.0.0.1", port, offer.code, server.localFingerprintSha256).getOrThrow()
            assertEquals("ServerPhone", record.model)
            assertTrue(client.isDeviceConnected(record.deviceId))

            // 4. Safe allowlisted operation succeeds
            val infoResp = client.sendAuthorizedOperation(record.deviceId, RemoteOperationScope.DEVICE_INFO).getOrThrow()
            assertTrue(infoResp.getBoolean("ok"))
            assertEquals("ServerPhone", infoResp.getJSONObject("data").getString("model"))

            // 5. Sensitive op rejected without explicit confirmation
            val deniedFile = client.sendAuthorizedOperation(
                record.deviceId,
                RemoteOperationScope.FILE_TRANSFER,
                confirmedByUser = false,
                payload = JSONObject().put("fileName", "report.txt").put("sizeBytes", 10L)
            )
            assertTrue(deniedFile.isFailure)

            // 6. Sensitive op succeeds once explicitly confirmed (valid filename & size)
            val okFile = client.sendAuthorizedOperation(
                record.deviceId,
                RemoteOperationScope.FILE_TRANSFER,
                confirmedByUser = true,
                payload = JSONObject().put("fileName", "report.txt").put("sizeBytes", 10L)
            ).getOrThrow()
            assertTrue(okFile.getBoolean("ok"))

            // 7. Revoke immediately disconnects & blocks reconnection
            assertTrue(client.revokeDevice(record.deviceId))
            assertFalse(client.isDeviceConnected(record.deviceId))
            assertTrue(client.connectToPeer("127.0.0.1", port, offer.code).isFailure)
        } finally {
            client.cancelAll()
            server.cancelAll()
            scope.cancel()
        }
    }

    @Test
    fun repository_preventsDuplicateDevicesByFingerprintOrEndpoint() = runBlocking {
        val repo = RemoteDeviceRepository(storageFile = File(tempDir.root, "dup_devices.json"))
        val first = RemoteDeviceRecord(
            deviceId = "sec_1",
            displayName = "Phone A",
            fingerprintSha256 = "fp123456",
            endpointHost = "192.168.1.5",
            endpointPort = 47821,
            connectionType = RemoteConnectionType.SECURE_REMOTE,
            pairedAtMs = 100L
        )
        val duplicate = first.copy(deviceId = "sec_2", displayName = "Phone A Updated")
        repo.upsert(first)
        repo.upsert(duplicate)
        val all = repo.loadAll()
        assertEquals(1, all.size)
        assertEquals("Phone A Updated", all.first().displayName)
    }

    @Test
    fun adbValidation_rejectsInjectionAndRestrictsPullPaths() {
        val adb = AdbConnectionManager()
        assertNotNull(adb.validateHost("192.168.1.10"))
        assertNotNull(adb.validateHost("my-phone.local"))
        assertNull(adb.validateHost("192.168.1.1; rm -rf /"))
        assertNull(adb.validateHost("127.0.0.1 && id"))
        assertNotNull(adb.validatePort(5555))
        assertNull(adb.validatePort(0))
        assertNull(adb.validatePort(70000))
        assertNotNull(adb.validatePairingCode("482910"))
        assertNull(adb.validatePairingCode("12ab56"))
        assertNotNull(adb.validateSerial("emulator-5554"))
        assertNotNull(adb.validateSerial("192.168.1.10:5555"))
        assertNull(adb.validateSerial("abc;id"))
    }

    @Test
    fun fileTransferValidation_blocksTraversalOversizeAndHashMismatch() {
        val base = File(tempDir.root, "xfer").apply { mkdirs() }
        assertFalse(SecureRemoteConnectionManager.validateFileTransfer("../secret.txt", 10L, base).valid)
        assertFalse(SecureRemoteConnectionManager.validateFileTransfer("sub/file.txt", 10L, base).valid)
        assertFalse(SecureRemoteConnectionManager.validateFileTransfer("huge.bin", 40L * 1024L * 1024L, base).valid)

        val content = "maestro-safe-data".toByteArray(Charsets.UTF_8)
        val goodHash = SecureRemoteConnectionManager.sha256Hex(content)
        val badHashCheck = SecureRemoteConnectionManager.validateFileTransfer("note.txt", content.size.toLong(), base, "00".repeat(32), content)
        assertFalse(badHashCheck.valid)

        val goodCheck = SecureRemoteConnectionManager.validateFileTransfer("note.txt", content.size.toLong(), base, goodHash, content)
        assertTrue(goodCheck.valid)
        assertNotNull(goodCheck.sanitizedFileName)
    }
}
