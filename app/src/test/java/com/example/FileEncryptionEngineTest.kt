package com.example

import com.example.data.repository.EncryptionMethod
import com.example.data.repository.FileEncryptionEngine
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FileEncryptionEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun aes256Gcm_roundTrip_preservesContentAndHeaderMetadata() {
        val original = tempFolder.newFile("secret_notes.txt")
        val payload = "Rooting Maestro AES-256-GCM test payload 1234567890!".repeat(50).toByteArray(Charsets.UTF_8)
        original.writeBytes(payload)

        val outDir = tempFolder.newFolder("dec_gcm")
        val pw = "StrongPass!99".toCharArray()
        val encRes = FileEncryptionEngine.encryptLocalFile(
            sourceFile = original,
            password = pw,
            method = EncryptionMethod.AES_256_GCM
        )
        assertTrue("Encrypt should succeed: ${encRes.exceptionOrNull()}", encRes.isSuccess)
        val ok = encRes.getOrThrow()
        val encFile = File(ok.encryptedPath)
        assertTrue(encFile.exists())
        assertTrue(encFile.name.endsWith(FileEncryptionEngine.ENCRYPTED_EXTENSION))
        assertTrue(ok.headerVerified)
        // Original must NEVER be deleted automatically by engine
        assertTrue(original.exists())

        val header = FileEncryptionEngine.readHeader(encFile).getOrThrow()
        assertEquals(EncryptionMethod.AES_256_GCM, header.method)
        assertTrue(header.iterations >= FileEncryptionEngine.MIN_ITERATIONS)
        assertEquals("secret_notes.txt", header.originalFileName)
        assertEquals(payload.size.toLong(), header.originalSizeBytes)

        // Ensure password never appears in encrypted file bytes
        assertFalse(String(encFile.readBytes(), Charsets.ISO_8859_1).contains("StrongPass!99"))

        val decRes = FileEncryptionEngine.decryptLocalFile(
            encryptedFile = encFile,
            password = "StrongPass!99".toCharArray(),
            outputDir = outDir
        )
        assertTrue("Decrypt should succeed: ${decRes.exceptionOrNull()}", decRes.isSuccess)
        val restored = File(decRes.getOrThrow().restoredPath)
        assertEquals("secret_notes.txt", restored.name)
        assertArrayEquals(payload, restored.readBytes())
    }

    @Test
    fun chacha20Poly1305_roundTrip_succeeds() {
        val original = tempFolder.newFile("backup_config.json")
        val payload = """{"module":"maestro","secure":true,"data":"${"X".repeat(1200)}"}""".toByteArray(Charsets.UTF_8)
        original.writeBytes(payload)
        val outDir = tempFolder.newFolder("dec_chacha")

        val encRes = FileEncryptionEngine.encryptLocalFile(
            sourceFile = original,
            password = "ChaChaPassword#1".toCharArray(),
            method = EncryptionMethod.CHACHA20_POLY1305
        )
        assertTrue("ChaCha20 encrypt failed: ${encRes.exceptionOrNull()}", encRes.isSuccess)
        val encFile = File(encRes.getOrThrow().encryptedPath)
        assertTrue(encFile.exists())

        val decRes = FileEncryptionEngine.decryptLocalFile(
            encryptedFile = encFile,
            password = "ChaChaPassword#1".toCharArray(),
            outputDir = outDir
        )
        assertTrue("ChaCha20 decrypt failed: ${decRes.exceptionOrNull()}", decRes.isSuccess)
        val restored = File(decRes.getOrThrow().restoredPath)
        assertEquals("backup_config.json", restored.name)
        assertArrayEquals(payload, restored.readBytes())
    }

    @Test
    fun aes256CbcHmac_roundTrip_succeeds() {
        val original = tempFolder.newFile("keys.bin")
        val payload = ByteArray(4096) { (it * 31).toByte() }
        original.writeBytes(payload)
        val outDir = tempFolder.newFolder("dec_cbc")

        val encRes = FileEncryptionEngine.encryptLocalFile(
            sourceFile = original,
            password = "HmacPassword!2".toCharArray(),
            method = EncryptionMethod.AES_256_CBC_HMAC
        )
        assertTrue("CBC+HMAC encrypt failed: ${encRes.exceptionOrNull()}", encRes.isSuccess)
        val encFile = File(encRes.getOrThrow().encryptedPath)

        val decRes = FileEncryptionEngine.decryptLocalFile(
            encryptedFile = encFile,
            password = "HmacPassword!2".toCharArray(),
            outputDir = outDir
        )
        assertTrue("CBC+HMAC decrypt failed: ${decRes.exceptionOrNull()}", decRes.isSuccess)
        assertArrayEquals(payload, File(decRes.getOrThrow().restoredPath).readBytes())
    }

    @Test
    fun wrongPassword_failsSafely_withoutCorruptingEncryptedFile() {
        val original = tempFolder.newFile("diary.txt")
        original.writeText("Top secret entries")
        val outDir = tempFolder.newFolder("dec_wrong")

        val encFile = File(
            FileEncryptionEngine.encryptLocalFile(
                sourceFile = original,
                password = "CorrectPassword".toCharArray(),
                method = EncryptionMethod.AES_256_GCM
            ).getOrThrow().encryptedPath
        )
        val snapshotBefore = encFile.readBytes()

        val wrongDec = FileEncryptionEngine.decryptLocalFile(
            encryptedFile = encFile,
            password = "IncorrectPassword".toCharArray(),
            outputDir = outDir
        )
        assertTrue(wrongDec.isFailure)
        assertEquals("Wrong password", wrongDec.exceptionOrNull()?.message)
        assertArrayEquals(snapshotBefore, encFile.readBytes())
        assertTrue(outDir.listFiles().orEmpty().isEmpty())

        // Subsequent decrypt with correct password still succeeds
        val rightDec = FileEncryptionEngine.decryptLocalFile(
            encryptedFile = encFile,
            password = "CorrectPassword".toCharArray(),
            outputDir = outDir
        )
        assertTrue(rightDec.isSuccess)
        assertEquals("Top secret entries", File(rightDec.getOrThrow().restoredPath).readText())
    }

    @Test
    fun failedEncryption_leavesOriginalUntouched_andBlocksProtectedPaths() {
        val original = tempFolder.newFile("important.txt")
        original.writeText("Must not vanish on error")

        // Iteration count below mandatory 100,000 minimum must fail cleanly
        val failLowIter = FileEncryptionEngine.encryptLocalFile(
            sourceFile = original,
            password = "ValidPassword".toCharArray(),
            method = EncryptionMethod.AES_256_GCM,
            iterations = 5_000
        )
        assertTrue(failLowIter.isFailure)
        assertTrue(original.exists())
        assertEquals("Must not vanish on error", original.readText())

        // Protected system paths must always be blocked
        assertTrue(FileEncryptionEngine.isProtectedSystemPath("/"))
        assertTrue(FileEncryptionEngine.isProtectedSystemPath("/system/build.prop"))
        assertTrue(FileEncryptionEngine.isProtectedSystemPath("/vendor/etc/fstab"))
        assertTrue(FileEncryptionEngine.isProtectedSystemPath("/boot"))
        assertTrue(FileEncryptionEngine.isProtectedSystemPath("/data/adb/modules"))
        assertFalse(FileEncryptionEngine.isProtectedSystemPath("/storage/emulated/0/Download/test.txt"))
    }
}
