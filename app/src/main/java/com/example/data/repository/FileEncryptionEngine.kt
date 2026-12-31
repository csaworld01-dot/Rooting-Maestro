package com.example.data.repository

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

enum class EncryptionMethod(
    val id: Byte,
    val title: String,
    val subtitle: String,
    val ivLength: Int,
    val recommended: Boolean = false
) {
    AES_256_GCM(
        id = 1,
        title = "AES-256-GCM",
        subtitle = "Recommended • Hardware-accelerated authenticated encryption",
        ivLength = 12,
        recommended = true
    ),
    CHACHA20_POLY1305(
        id = 2,
        title = "ChaCha20-Poly1305",
        subtitle = "Fast modern AEAD • Great on devices without AES-NI",
        ivLength = 12
    ),
    AES_256_CBC_HMAC(
        id = 3,
        title = "AES-256-CBC + HMAC",
        subtitle = "Classic Encrypt-then-MAC (AES-256 + HMAC-SHA256)",
        ivLength = 16
    );

    companion object {
        fun fromId(id: Byte): EncryptionMethod? = entries.firstOrNull { it.id == id }
    }
}

data class EncryptedFileHeader(
    val version: Byte,
    val method: EncryptionMethod,
    val iterations: Int,
    val salt: ByteArray,
    val iv: ByteArray,
    val originalFileName: String,
    val originalSha256: ByteArray,
    val originalSizeBytes: Long
)

data class EncryptionProgress(
    val fileName: String,
    val bytesProcessed: Long,
    val totalBytes: Long,
    val etaSeconds: Long?
) {
    val fraction: Float
        get() = if (totalBytes <= 0L) 1f else (bytesProcessed.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
}

data class EncryptionSuccess(
    val sourcePath: String,
    val encryptedPath: String,
    val originalFileName: String,
    val originalSizeBytes: Long,
    val method: EncryptionMethod,
    val verifiedSha256Hex: String,
    val headerVerified: Boolean
)

data class DecryptionSuccess(
    val encryptedPath: String,
    val restoredPath: String,
    val originalFileName: String,
    val restoredSizeBytes: Long,
    val checksumMatched: Boolean
)

/**
 * File encryption engine for Rooting Maestro's existing File Manager.
 * Produces `.maestro-enc` files with an authenticated header containing ONLY metadata
 * (magic, version, method, PBKDF2 iterations >= 100,000, random salt, random IV,
 * original filename, plaintext size, and SHA-256 checksum). NO password is ever stored or logged.
 */
object FileEncryptionEngine {

    const val ENCRYPTED_EXTENSION = ".maestro-enc"
    const val HEADER_MAGIC = "MENC"
    const val FORMAT_VERSION: Byte = 1
    const val MIN_ITERATIONS = 100_000
    const val DEFAULT_ITERATIONS = 120_000
    const val SALT_LENGTH = 32
    const val SHA256_LENGTH = 32
    const val GCM_TAG_BITS = 128
    const val HMAC_LENGTH = 32
    private const val CHUNK_SIZE = 32 * 1024

    val PROTECTED_PATH_PREFIXES = listOf(
        "/system",
        "/vendor",
        "/boot",
        "/init_boot",
        "/product",
        "/system_ext",
        "/odm",
        "/proc",
        "/sys",
        "/dev",
        "/sbin",
        "/data/adb"
    )

    fun isEncryptedFile(nameOrPath: String): Boolean =
        nameOrPath.lowercase().endsWith(ENCRYPTED_EXTENSION)

    /**
     * Blocks encrypting/decrypting inside critical Android OS / root directories.
     */
    fun isProtectedSystemPath(rawPath: String): Boolean {
        val norm = FileManagerEngine.normalizePath(rawPath)
        if (norm == "/") return true
        return PROTECTED_PATH_PREFIXES.any { prefix ->
            norm == prefix || norm.startsWith("$prefix/")
        }
    }

    fun encryptedOutputPath(sourcePath: String): String {
        val norm = FileManagerEngine.normalizePath(sourcePath)
        return if (isEncryptedFile(norm)) norm else "$norm$ENCRYPTED_EXTENSION"
    }

    fun validatePassword(password: CharArray, confirm: CharArray? = null): String? {
        if (password.isEmpty()) return "Enter a password."
        if (password.size < 4) return "Password must be at least 4 characters."
        if (confirm != null && !password.contentEquals(confirm)) return "Passwords do not match."
        return null
    }

    private fun deriveKeyMaterial(
        password: CharArray,
        salt: ByteArray,
        iterations: Int,
        keyLengthBits: Int = 256
    ): ByteArray {
        val safeIterations = iterations.coerceAtLeast(MIN_ITERATIONS)
        val spec = PBEKeySpec(password, salt, safeIterations, keyLengthBits)
        return try {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun sha256OfFile(file: File): ByteArray {
        val md = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buf = ByteArray(CHUNK_SIZE)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                md.update(buf, 0, read)
            }
        }
        return md.digest()
    }

    private fun bytesToHex(bytes: ByteArray): String =
        bytes.joinToString("") { "%02x".format(it) }

    private fun sanitizeFileName(name: String): String {
        val base = name.substringAfterLast('/').substringAfterLast('\\').trim()
        return base.replace(Regex("[\\u0000-\\u001F]"), "").ifBlank { "decrypted_file" }
    }

    private fun serializeHeader(header: EncryptedFileHeader): ByteArray {
        val nameBytes = sanitizeFileName(header.originalFileName).toByteArray(Charsets.UTF_8)
        val cap = 4 + 1 + 1 + 4 + 1 + header.salt.size + 1 + header.iv.size + 2 + nameBytes.size + 8 + 1 + header.originalSha256.size
        val buf = ByteBuffer.allocate(cap).order(ByteOrder.BIG_ENDIAN)
        buf.put(HEADER_MAGIC.toByteArray(Charsets.US_ASCII))
        buf.put(header.version)
        buf.put(header.method.id)
        buf.putInt(header.iterations)
        buf.put(header.salt.size.toByte())
        buf.put(header.salt)
        buf.put(header.iv.size.toByte())
        buf.put(header.iv)
        buf.putShort(nameBytes.size.toShort())
        buf.put(nameBytes)
        buf.putLong(header.originalSizeBytes)
        buf.put(header.originalSha256.size.toByte())
        buf.put(header.originalSha256)
        return buf.array()
    }

    fun readHeader(file: File): Result<EncryptedFileHeader> = runCatching {
        DataInputStream(BufferedInputStream(FileInputStream(file))).use { input ->
            readHeaderFromStream(input)
        }
    }

    private data class RawHeaderRead(
        val header: EncryptedFileHeader,
        val rawBytes: ByteArray
    )

    private fun readHeaderFromStream(input: DataInputStream): EncryptedFileHeader =
        readHeaderWithRawBytes(input).header

    private fun readHeaderWithRawBytes(input: java.io.InputStream): RawHeaderRead {
        val raw = java.io.ByteArrayOutputStream()
        val tee = object : java.io.InputStream() {
            override fun read(): Int {
                val b = input.read()
                if (b >= 0) raw.write(b)
                return b
            }

            override fun read(b: ByteArray, off: Int, len: Int): Int {
                val n = input.read(b, off, len)
                if (n > 0) raw.write(b, off, n)
                return n
            }
        }
        val dis = DataInputStream(tee)
        val magic = ByteArray(4)
        dis.readFully(magic)
        if (String(magic, Charsets.US_ASCII) != HEADER_MAGIC) {
            error("Not a valid Maestro encrypted file.")
        }
        val version = dis.readByte()
        if (version != FORMAT_VERSION) {
            error("Unsupported encryption format version: $version")
        }
        val methodId = dis.readByte()
        val method = EncryptionMethod.fromId(methodId)
            ?: error("Unknown encryption method ID: $methodId")
        val iterations = dis.readInt()
        if (iterations < MIN_ITERATIONS) {
            error("Insecure iteration count in file header ($iterations < $MIN_ITERATIONS).")
        }
        val saltLen = dis.readUnsignedByte()
        if (saltLen < 16 || saltLen > 64) error("Invalid salt length: $saltLen")
        val salt = ByteArray(saltLen)
        dis.readFully(salt)

        val ivLen = dis.readUnsignedByte()
        if (ivLen != method.ivLength) error("Invalid IV length for ${method.title}: $ivLen")
        val iv = ByteArray(ivLen)
        dis.readFully(iv)

        val nameLen = dis.readUnsignedShort()
        if (nameLen <= 0 || nameLen > 4096) error("Invalid original filename length.")
        val nameBytes = ByteArray(nameLen)
        dis.readFully(nameBytes)
        val originalName = sanitizeFileName(String(nameBytes, Charsets.UTF_8))

        val originalSize = dis.readLong()
        if (originalSize < 0L) error("Invalid original file size.")

        val shaLen = dis.readUnsignedByte()
        if (shaLen != SHA256_LENGTH) error("Invalid checksum length: $shaLen")
        val sha = ByteArray(shaLen)
        dis.readFully(sha)

        return RawHeaderRead(
            header = EncryptedFileHeader(
                version = version,
                method = method,
                iterations = iterations,
                salt = salt,
                iv = iv,
                originalFileName = originalName,
                originalSha256 = sha,
                originalSizeBytes = originalSize
            ),
            rawBytes = raw.toByteArray()
        )
    }

    /**
     * Encrypts a local file to `.maestro-enc`. Does NOT delete the original file.
     * Verifies header and encrypted file integrity before returning success.
     */
    fun encryptLocalFile(
        sourceFile: File,
        password: CharArray,
        method: EncryptionMethod = EncryptionMethod.AES_256_GCM,
        iterations: Int = DEFAULT_ITERATIONS,
        outputFile: File = File(encryptedOutputPath(sourceFile.absolutePath)),
        onProgress: (EncryptionProgress) -> Unit = {}
    ): Result<EncryptionSuccess> {
        if (isProtectedSystemPath(sourceFile.absolutePath) || isProtectedSystemPath(outputFile.absolutePath)) {
            return Result.failure(SecurityException("Refusing to encrypt protected system path."))
        }
        if (!sourceFile.exists() || !sourceFile.isFile) {
            return Result.failure(IllegalArgumentException("Source file does not exist."))
        }
        if (iterations < MIN_ITERATIONS) {
            return Result.failure(IllegalArgumentException("PBKDF2 iterations must be at least $MIN_ITERATIONS."))
        }
        validatePassword(password)?.let {
            return Result.failure(IllegalArgumentException(it))
        }

        val tempOut = File(outputFile.parentFile ?: sourceFile.parentFile, ".${outputFile.name}.${System.nanoTime()}.tmp")
        var keyMaterial: ByteArray? = null
        var encKey: ByteArray? = null
        var macKey: ByteArray? = null

        return try {
            val totalSize = sourceFile.length()
            val startNs = System.nanoTime()
            val originalSha = sha256OfFile(sourceFile)
            val random = SecureRandom()
            val salt = ByteArray(SALT_LENGTH).also { random.nextBytes(it) }
            val iv = ByteArray(method.ivLength).also { random.nextBytes(it) }

            val header = EncryptedFileHeader(
                version = FORMAT_VERSION,
                method = method,
                iterations = iterations,
                salt = salt,
                iv = iv,
                originalFileName = sanitizeFileName(sourceFile.name),
                originalSha256 = originalSha,
                originalSizeBytes = totalSize
            )
            val headerBytes = serializeHeader(header)

            when (method) {
                EncryptionMethod.AES_256_GCM -> {
                    keyMaterial = deriveKeyMaterial(password, salt, iterations, 256)
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(
                        Cipher.ENCRYPT_MODE,
                        SecretKeySpec(keyMaterial, "AES"),
                        GCMParameterSpec(GCM_TAG_BITS, iv)
                    )
                    cipher.updateAAD(headerBytes)
                    BufferedOutputStream(FileOutputStream(tempOut)).use { out ->
                        out.write(headerBytes)
                        streamCipher(sourceFile, out, cipher, sourceFile.name, totalSize, startNs, onProgress)
                    }
                }

                EncryptionMethod.CHACHA20_POLY1305 -> {
                    keyMaterial = deriveKeyMaterial(password, salt, iterations, 256)
                    val jcaCipher = tryInitJcaChaCha(Cipher.ENCRYPT_MODE, keyMaterial, iv)
                    if (jcaCipher != null) {
                        jcaCipher.updateAAD(headerBytes)
                        BufferedOutputStream(FileOutputStream(tempOut)).use { out ->
                            out.write(headerBytes)
                            streamCipher(sourceFile, out, jcaCipher, sourceFile.name, totalSize, startNs, onProgress)
                        }
                    } else {
                        BufferedOutputStream(FileOutputStream(tempOut)).use { out ->
                            out.write(headerBytes)
                            ChaCha20Poly1305Compat.encryptStreaming(
                                key = keyMaterial,
                                nonce = iv,
                                aad = headerBytes,
                                sourceFile = sourceFile,
                                out = out,
                                chunkSize = CHUNK_SIZE
                            ) { processed ->
                                onProgress(
                                    EncryptionProgress(
                                        sourceFile.name,
                                        processed,
                                        totalSize,
                                        estimateEta(processed, totalSize, startNs)
                                    )
                                )
                            }
                        }
                        onProgress(EncryptionProgress(sourceFile.name, totalSize, totalSize, 0L))
                    }
                }

                EncryptionMethod.AES_256_CBC_HMAC -> {
                    keyMaterial = deriveKeyMaterial(password, salt, iterations, 512)
                    encKey = keyMaterial.copyOfRange(0, 32)
                    macKey = keyMaterial.copyOfRange(32, 64)
                    val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
                    cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(encKey, "AES"), IvParameterSpec(iv))
                    val hmac = Mac.getInstance("HmacSHA256")
                    hmac.init(SecretKeySpec(macKey, "HmacSHA256"))
                    hmac.update(headerBytes)

                    BufferedOutputStream(FileOutputStream(tempOut)).use { out ->
                        out.write(headerBytes)
                        var processed = 0L
                        FileInputStream(sourceFile).use { input ->
                            val buf = ByteArray(CHUNK_SIZE)
                            while (true) {
                                val read = input.read(buf)
                                if (read <= 0) break
                                val enc = cipher.update(buf, 0, read)
                                if (enc != null && enc.isNotEmpty()) {
                                    hmac.update(enc)
                                    out.write(enc)
                                }
                                processed += read
                                onProgress(EncryptionProgress(sourceFile.name, processed, totalSize, estimateEta(processed, totalSize, startNs)))
                            }
                        }
                        val tail = cipher.doFinal()
                        if (tail.isNotEmpty()) {
                            hmac.update(tail)
                            out.write(tail)
                        }
                        val tag = hmac.doFinal()
                        out.write(tag)
                    }
                }
            }

            // Verify written header and structure before committing output file
            val verifiedHeader = readHeader(tempOut).getOrElse {
                error("Header verification failed after encryption.")
            }
            val headerOk = verifiedHeader.method == method &&
                verifiedHeader.iterations == iterations &&
                verifiedHeader.originalSizeBytes == totalSize &&
                MessageDigest.isEqual(verifiedHeader.originalSha256, originalSha)
            if (!headerOk) error("Encrypted header verification mismatch.")

            if (outputFile.exists() && !outputFile.delete()) {
                error("Could not replace existing encrypted file.")
            }
            if (!tempOut.renameTo(outputFile)) {
                tempOut.copyTo(outputFile, overwrite = true)
                tempOut.delete()
            }

            onProgress(EncryptionProgress(sourceFile.name, totalSize, totalSize, 0L))
            Result.success(
                EncryptionSuccess(
                    sourcePath = sourceFile.absolutePath,
                    encryptedPath = outputFile.absolutePath,
                    originalFileName = header.originalFileName,
                    originalSizeBytes = totalSize,
                    method = method,
                    verifiedSha256Hex = bytesToHex(originalSha),
                    headerVerified = true
                )
            )
        } catch (t: Throwable) {
            tempOut.delete()
            Result.failure(t)
        } finally {
            keyMaterial?.fill(0)
            encKey?.fill(0)
            macKey?.fill(0)
        }
    }

    /**
     * Decrypts a local `.maestro-enc` file back to its original filename in its folder.
     * Wrong password returns failure with exact message `"Wrong password"` and never corrupts the input.
     */
    fun decryptLocalFile(
        encryptedFile: File,
        password: CharArray,
        outputDir: File = encryptedFile.parentFile ?: File("."),
        onProgress: (EncryptionProgress) -> Unit = {}
    ): Result<DecryptionSuccess> {
        if (isProtectedSystemPath(encryptedFile.absolutePath) || isProtectedSystemPath(outputDir.absolutePath)) {
            return Result.failure(SecurityException("Refusing to decrypt protected system path."))
        }
        if (!encryptedFile.exists() || !encryptedFile.isFile) {
            return Result.failure(IllegalArgumentException("Encrypted file does not exist."))
        }
        if (password.isEmpty()) {
            return Result.failure(IllegalArgumentException("Wrong password"))
        }

        val tempOut = File(outputDir, ".dec.${System.nanoTime()}.tmp")
        var keyMaterial: ByteArray? = null
        var encKey: ByteArray? = null
        var macKey: ByteArray? = null

        return try {
            val totalEncSize = encryptedFile.length()
            val startNs = System.nanoTime()
            val header: EncryptedFileHeader
            val headerBytes: ByteArray
            val dataOffset: Long

            FileInputStream(encryptedFile).use { rawIn ->
                val parsed = readHeaderWithRawBytes(BufferedInputStream(rawIn))
                header = parsed.header
                headerBytes = parsed.rawBytes
                dataOffset = headerBytes.size.toLong()
            }

            if (totalEncSize <= dataOffset) {
                return Result.failure(IllegalArgumentException("Encrypted file is truncated or corrupted."))
            }
            val payloadSize = totalEncSize - dataOffset

            when (header.method) {
                EncryptionMethod.AES_256_GCM -> {
                    keyMaterial = deriveKeyMaterial(password, header.salt, header.iterations, 256)
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(
                        Cipher.DECRYPT_MODE,
                        SecretKeySpec(keyMaterial, "AES"),
                        GCMParameterSpec(GCM_TAG_BITS, header.iv)
                    )
                    cipher.updateAAD(headerBytes)
                    FileInputStream(encryptedFile).use { fis ->
                        skipFully(fis, dataOffset)
                        BufferedOutputStream(FileOutputStream(tempOut)).use { out ->
                            streamCipherFromStream(fis, out, cipher, encryptedFile.name, payloadSize, startNs, onProgress)
                        }
                    }
                }

                EncryptionMethod.CHACHA20_POLY1305 -> {
                    keyMaterial = deriveKeyMaterial(password, header.salt, header.iterations, 256)
                    val jcaCipher = tryInitJcaChaCha(Cipher.DECRYPT_MODE, keyMaterial, header.iv)
                    if (jcaCipher != null) {
                        jcaCipher.updateAAD(headerBytes)
                        FileInputStream(encryptedFile).use { fis ->
                            skipFully(fis, dataOffset)
                            BufferedOutputStream(FileOutputStream(tempOut)).use { out ->
                                streamCipherFromStream(fis, out, jcaCipher, encryptedFile.name, payloadSize, startNs, onProgress)
                            }
                        }
                    } else {
                        val ok = ChaCha20Poly1305Compat.decryptStreaming(
                            key = keyMaterial,
                            nonce = header.iv,
                            aad = headerBytes,
                            encryptedFile = encryptedFile,
                            dataOffset = dataOffset,
                            payloadSize = payloadSize,
                            tempOut = tempOut,
                            chunkSize = CHUNK_SIZE
                        ) { processed ->
                            onProgress(
                                EncryptionProgress(
                                    encryptedFile.name,
                                    processed,
                                    (payloadSize - 16L).coerceAtLeast(1L),
                                    estimateEta(processed, (payloadSize - 16L).coerceAtLeast(1L), startNs)
                                )
                            )
                        }
                        if (!ok) {
                            tempOut.delete()
                            return Result.failure(IllegalArgumentException("Wrong password"))
                        }
                        onProgress(EncryptionProgress(encryptedFile.name, payloadSize, payloadSize, 0L))
                    }
                }

                EncryptionMethod.AES_256_CBC_HMAC -> {
                    if (payloadSize < HMAC_LENGTH + 16) {
                        return Result.failure(IllegalArgumentException("Encrypted file is corrupted."))
                    }
                    val cipherLen = payloadSize - HMAC_LENGTH
                    keyMaterial = deriveKeyMaterial(password, header.salt, header.iterations, 512)
                    encKey = keyMaterial.copyOfRange(0, 32)
                    macKey = keyMaterial.copyOfRange(32, 64)

                    // First pass: verify HMAC-SHA256 in constant time BEFORE decrypting any bytes
                    val hmac = Mac.getInstance("HmacSHA256")
                    hmac.init(SecretKeySpec(macKey, "HmacSHA256"))
                    hmac.update(headerBytes)
                    val storedTag = ByteArray(HMAC_LENGTH)
                    FileInputStream(encryptedFile).use { fis ->
                        skipFully(fis, dataOffset)
                        var remaining = cipherLen
                        val buf = ByteArray(CHUNK_SIZE)
                        while (remaining > 0L) {
                            val toRead = minOf(buf.size.toLong(), remaining).toInt()
                            val read = fis.read(buf, 0, toRead)
                            if (read <= 0) error("Unexpected EOF while verifying HMAC.")
                            hmac.update(buf, 0, read)
                            remaining -= read
                        }
                        var tagRead = 0
                        while (tagRead < HMAC_LENGTH) {
                            val r = fis.read(storedTag, tagRead, HMAC_LENGTH - tagRead)
                            if (r <= 0) error("Unexpected EOF while reading HMAC tag.")
                            tagRead += r
                        }
                    }
                    val computedTag = hmac.doFinal()
                    if (!MessageDigest.isEqual(computedTag, storedTag)) {
                        tempOut.delete()
                        return Result.failure(IllegalArgumentException("Wrong password"))
                    }

                    // Second pass: HMAC verified, now decrypt
                    val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
                    cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(encKey, "AES"), IvParameterSpec(header.iv))
                    FileInputStream(encryptedFile).use { fis ->
                        skipFully(fis, dataOffset)
                        BufferedOutputStream(FileOutputStream(tempOut)).use { out ->
                            var remaining = cipherLen
                            var processed = 0L
                            val buf = ByteArray(CHUNK_SIZE)
                            while (remaining > 0L) {
                                val toRead = minOf(buf.size.toLong(), remaining).toInt()
                                val read = fis.read(buf, 0, toRead)
                                if (read <= 0) break
                                val dec = cipher.update(buf, 0, read)
                                if (dec != null && dec.isNotEmpty()) out.write(dec)
                                remaining -= read
                                processed += read
                                onProgress(EncryptionProgress(encryptedFile.name, processed, cipherLen, estimateEta(processed, cipherLen, startNs)))
                            }
                            val tail = cipher.doFinal()
                            if (tail.isNotEmpty()) out.write(tail)
                        }
                    }
                }
            }

            // Verify SHA-256 checksum of restored plaintext
            val actualSha = sha256OfFile(tempOut)
            val checksumOk = MessageDigest.isEqual(actualSha, header.originalSha256)
            if (!checksumOk) {
                tempOut.delete()
                return Result.failure(IllegalArgumentException("Wrong password"))
            }

            if (!outputDir.exists()) outputDir.mkdirs()
            val targetFile = File(outputDir, sanitizeFileName(header.originalFileName))
            if (targetFile.exists() && !targetFile.delete()) {
                error("Could not overwrite existing destination file ${targetFile.name}.")
            }
            if (!tempOut.renameTo(targetFile)) {
                tempOut.copyTo(targetFile, overwrite = true)
                tempOut.delete()
            }

            onProgress(EncryptionProgress(targetFile.name, header.originalSizeBytes, header.originalSizeBytes, 0L))
            Result.success(
                DecryptionSuccess(
                    encryptedPath = encryptedFile.absolutePath,
                    restoredPath = targetFile.absolutePath,
                    originalFileName = targetFile.name,
                    restoredSizeBytes = targetFile.length(),
                    checksumMatched = true
                )
            )
        } catch (badTag: AEADBadTagException) {
            tempOut.delete()
            Result.failure(IllegalArgumentException("Wrong password"))
        } catch (t: Throwable) {
            tempOut.delete()
            val msg = t.message.orEmpty()
            if (msg.contains("Tag mismatch", ignoreCase = true) ||
                msg.contains("BadPadding", ignoreCase = true) ||
                msg.contains("Wrong password", ignoreCase = true) ||
                msg.contains("AEAD", ignoreCase = true)
            ) {
                Result.failure(IllegalArgumentException("Wrong password"))
            } else {
                Result.failure(t)
            }
        } finally {
            keyMaterial?.fill(0)
            encKey?.fill(0)
            macKey?.fill(0)
        }
    }

    /**
     * Backend-aware encrypt supporting Local, Shizuku, and Root modes via private staging.
     * NEVER deletes the original file automatically.
     */
    suspend fun encryptWithBackend(
        context: Context,
        sourcePath: String,
        password: CharArray,
        method: EncryptionMethod,
        backend: FileAccessBackend,
        suPath: String?,
        onProgress: (EncryptionProgress) -> Unit = {}
    ): Result<EncryptionSuccess> = withContext(Dispatchers.IO) {
        val normSrc = FileManagerEngine.normalizePath(sourcePath)
        if (isProtectedSystemPath(normSrc)) {
            return@withContext Result.failure(SecurityException("Refusing to encrypt protected system path: $normSrc"))
        }
        if (backend == FileAccessBackend.LOCAL) {
            return@withContext encryptLocalFile(
                sourceFile = File(normSrc),
                password = password,
                method = method,
                onProgress = onProgress
            )
        }
        val stageDir = File(context.cacheDir, "enc_stage_${System.nanoTime()}").apply { mkdirs() }
        val fileName = normSrc.substringAfterLast('/')
        val stagedIn = File(stageDir, fileName)
        val stagedOut = File(stageDir, "$fileName$ENCRYPTED_EXTENSION")
        val destPath = encryptedOutputPath(normSrc)
        try {
            val copyIn = runBackendCmd(backend, suPath, "cp ${shellSingleQuote(normSrc)} ${shellSingleQuote(stagedIn.absolutePath)} && chmod 600 ${shellSingleQuote(stagedIn.absolutePath)}")
            if (copyIn.exitCode != 0 || !stagedIn.exists()) {
                return@withContext Result.failure(IllegalStateException(copyIn.stderr.ifBlank { "Unable to stage file via ${backend.label}." }))
            }
            val encRes = encryptLocalFile(stagedIn, password, method, DEFAULT_ITERATIONS, stagedOut, onProgress)
                .getOrElse { return@withContext Result.failure(it) }
            val copyOut = runBackendCmd(backend, suPath, "cp ${shellSingleQuote(stagedOut.absolutePath)} ${shellSingleQuote(destPath)}")
            if (copyOut.exitCode != 0) {
                return@withContext Result.failure(IllegalStateException(copyOut.stderr.ifBlank { "Unable to write encrypted file via ${backend.label}." }))
            }
            Result.success(encRes.copy(sourcePath = normSrc, encryptedPath = destPath))
        } finally {
            stageDir.deleteRecursively()
        }
    }

    /**
     * Backend-aware decrypt supporting Local, Shizuku, and Root modes via private staging.
     */
    suspend fun decryptWithBackend(
        context: Context,
        encryptedPath: String,
        password: CharArray,
        backend: FileAccessBackend,
        suPath: String?,
        onProgress: (EncryptionProgress) -> Unit = {}
    ): Result<DecryptionSuccess> = withContext(Dispatchers.IO) {
        val normEnc = FileManagerEngine.normalizePath(encryptedPath)
        if (isProtectedSystemPath(normEnc)) {
            return@withContext Result.failure(SecurityException("Refusing to decrypt protected system path: $normEnc"))
        }
        if (backend == FileAccessBackend.LOCAL) {
            return@withContext decryptLocalFile(
                encryptedFile = File(normEnc),
                password = password,
                onProgress = onProgress
            )
        }
        val stageDir = File(context.cacheDir, "dec_stage_${System.nanoTime()}").apply { mkdirs() }
        val fileName = normEnc.substringAfterLast('/')
        val stagedEnc = File(stageDir, fileName)
        val outDir = File(stageDir, "out").apply { mkdirs() }
        val parentDir = FileManagerEngine.parentPath(normEnc)
        try {
            val copyIn = runBackendCmd(backend, suPath, "cp ${shellSingleQuote(normEnc)} ${shellSingleQuote(stagedEnc.absolutePath)} && chmod 600 ${shellSingleQuote(stagedEnc.absolutePath)}")
            if (copyIn.exitCode != 0 || !stagedEnc.exists()) {
                return@withContext Result.failure(IllegalStateException(copyIn.stderr.ifBlank { "Unable to read encrypted file via ${backend.label}." }))
            }
            val decRes = decryptLocalFile(stagedEnc, password, outDir, onProgress)
                .getOrElse { return@withContext Result.failure(it) }
            val destPath = FileManagerEngine.joinPath(parentDir, decRes.originalFileName)
            val copyOut = runBackendCmd(backend, suPath, "cp ${shellSingleQuote(decRes.restoredPath)} ${shellSingleQuote(destPath)}")
            if (copyOut.exitCode != 0) {
                return@withContext Result.failure(IllegalStateException(copyOut.stderr.ifBlank { "Unable to write decrypted file via ${backend.label}." }))
            }
            Result.success(decRes.copy(encryptedPath = normEnc, restoredPath = destPath))
        } finally {
            stageDir.deleteRecursively()
        }
    }

    suspend fun readHeaderWithBackend(
        context: Context,
        encryptedPath: String,
        backend: FileAccessBackend,
        suPath: String?
    ): Result<EncryptedFileHeader> = withContext(Dispatchers.IO) {
        val norm = FileManagerEngine.normalizePath(encryptedPath)
        if (backend == FileAccessBackend.LOCAL) {
            return@withContext readHeader(File(norm))
        }
        val stage = File(context.cacheDir, "hdr_${System.nanoTime()}.menc")
        try {
            val res = runBackendCmd(backend, suPath, "head -c 8192 ${shellSingleQuote(norm)} > ${shellSingleQuote(stage.absolutePath)}")
            if (res.exitCode != 0 || !stage.exists()) {
                return@withContext Result.failure(IllegalStateException("Unable to inspect file header."))
            }
            readHeader(stage)
        } finally {
            stage.delete()
        }
    }

    private fun runBackendCmd(backend: FileAccessBackend, suPath: String?, script: String): ShellExecOut =
        when (backend) {
            FileAccessBackend.ROOT -> runSuScriptCompat(suPath ?: "su", script, 60L)
            FileAccessBackend.SHIZUKU -> ShizukuShellManager.runShizukuCommandSync(script, 60L)
            else -> runShScriptCompat(script, 60L)
        }

    private fun tryInitJcaChaCha(mode: Int, key: ByteArray, iv: ByteArray): Cipher? = runCatching {
        val c = Cipher.getInstance("ChaCha20-Poly1305")
        c.init(mode, SecretKeySpec(key, "ChaCha20"), IvParameterSpec(iv))
        c
    }.getOrNull()

    private fun streamCipher(
        sourceFile: File,
        out: BufferedOutputStream,
        cipher: Cipher,
        label: String,
        totalBytes: Long,
        startNs: Long,
        onProgress: (EncryptionProgress) -> Unit
    ) {
        FileInputStream(sourceFile).use { input ->
            streamCipherFromStream(input, out, cipher, label, totalBytes, startNs, onProgress)
        }
    }

    private fun streamCipherFromStream(
        input: java.io.InputStream,
        out: BufferedOutputStream,
        cipher: Cipher,
        label: String,
        totalBytes: Long,
        startNs: Long,
        onProgress: (EncryptionProgress) -> Unit
    ) {
        val buf = ByteArray(CHUNK_SIZE)
        var processed = 0L
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            val chunk = cipher.update(buf, 0, read)
            if (chunk != null && chunk.isNotEmpty()) out.write(chunk)
            processed += read
            onProgress(EncryptionProgress(label, processed, totalBytes, estimateEta(processed, totalBytes, startNs)))
        }
        val finalBlock = cipher.doFinal()
        if (finalBlock.isNotEmpty()) out.write(finalBlock)
    }

    private fun skipFully(input: FileInputStream, count: Long) {
        var remaining = count
        val scratch = ByteArray(minOf(4096L, remaining).toInt().coerceAtLeast(1))
        while (remaining > 0L) {
            val skipped = input.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else {
                val r = input.read(scratch, 0, minOf(scratch.size.toLong(), remaining).toInt())
                if (r <= 0) error("Unexpected EOF while skipping header.")
                remaining -= r
            }
        }
    }

    private fun estimateEta(processed: Long, total: Long, startNs: Long): Long? {
        if (processed <= 0L || total <= processed) return 0L
        val elapsedSec = (System.nanoTime() - startNs) / 1_000_000_000.0
        if (elapsedSec < 0.1) return null
        val rate = processed / elapsedSec
        return if (rate > 1.0) ((total - processed) / rate).toLong().coerceAtLeast(0L) else null
    }
}

/**
 * Minimal pure-Kotlin RFC 8439 ChaCha20-Poly1305 AEAD fallback used only when the device's
 * JCA provider does not expose `ChaCha20-Poly1305` (e.g., Android API 24–27 or older JVMs).
 */
internal object ChaCha20Poly1305Compat {

    private const val TAG_LEN = 16

    fun encrypt(key: ByteArray, nonce: ByteArray, aad: ByteArray, plaintext: ByteArray): ByteArray {
        val polyKey = chacha20Block(key, 0, nonce).copyOfRange(0, 32)
        val ciphertext = chacha20Xor(key, 1, nonce, plaintext)
        val macData = buildPolyInput(aad, ciphertext)
        val tag = poly1305Mac(polyKey, macData)
        polyKey.fill(0)
        return ciphertext + tag
    }

    fun decrypt(key: ByteArray, nonce: ByteArray, aad: ByteArray, ciphertextAndTag: ByteArray): ByteArray? {
        if (ciphertextAndTag.size < TAG_LEN) return null
        val ctLen = ciphertextAndTag.size - TAG_LEN
        val ciphertext = ciphertextAndTag.copyOfRange(0, ctLen)
        val providedTag = ciphertextAndTag.copyOfRange(ctLen, ciphertextAndTag.size)
        val polyKey = chacha20Block(key, 0, nonce).copyOfRange(0, 32)
        val expectedTag = poly1305Mac(polyKey, buildPolyInput(aad, ciphertext))
        polyKey.fill(0)
        if (!MessageDigest.isEqual(expectedTag, providedTag)) return null
        return chacha20Xor(key, 1, nonce, ciphertext)
    }

    fun encryptStreaming(
        key: ByteArray,
        nonce: ByteArray,
        aad: ByteArray,
        sourceFile: File,
        out: java.io.OutputStream,
        chunkSize: Int,
        onProgress: (Long) -> Unit
    ) {
        val polyKey = chacha20Block(key, 0, nonce).copyOfRange(0, 32)
        val poly = StreamingPoly1305(polyKey)
        poly.update(aad, 0, aad.size)
        poly.padTo16()
        val cipherStream = StreamingChaCha20(key, 1, nonce)
        var totalCipher = 0L
        try {
            FileInputStream(sourceFile).use { input ->
                val inBuf = ByteArray(chunkSize)
                val outBuf = ByteArray(chunkSize)
                while (true) {
                    val read = input.read(inBuf)
                    if (read <= 0) break
                    cipherStream.process(inBuf, read, outBuf)
                    poly.update(outBuf, 0, read)
                    out.write(outBuf, 0, read)
                    totalCipher += read
                    onProgress(totalCipher)
                }
            }
            poly.padTo16()
            val lengths = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN)
                .putLong(aad.size.toLong())
                .putLong(totalCipher)
                .array()
            poly.update(lengths, 0, lengths.size)
            out.write(poly.doFinal())
        } finally {
            polyKey.fill(0)
        }
    }

    fun decryptStreaming(
        key: ByteArray,
        nonce: ByteArray,
        aad: ByteArray,
        encryptedFile: File,
        dataOffset: Long,
        payloadSize: Long,
        tempOut: File,
        chunkSize: Int,
        onProgress: (Long) -> Unit
    ): Boolean {
        if (payloadSize < TAG_LEN) return false
        val cipherLen = payloadSize - TAG_LEN
        val polyKey = chacha20Block(key, 0, nonce).copyOfRange(0, 32)
        try {
            // Pass 1: Verify Poly1305 tag in streaming constant-memory mode before writing plaintext
            val poly = StreamingPoly1305(polyKey)
            poly.update(aad, 0, aad.size)
            poly.padTo16()
            val storedTag = ByteArray(TAG_LEN)
            FileInputStream(encryptedFile).use { fis ->
                skipStreamFully(fis, dataOffset)
                var remaining = cipherLen
                val buf = ByteArray(chunkSize)
                while (remaining > 0L) {
                    val toRead = minOf(buf.size.toLong(), remaining).toInt()
                    val read = fis.read(buf, 0, toRead)
                    if (read <= 0) return false
                    poly.update(buf, 0, read)
                    remaining -= read
                }
                var tagRead = 0
                while (tagRead < TAG_LEN) {
                    val r = fis.read(storedTag, tagRead, TAG_LEN - tagRead)
                    if (r <= 0) return false
                    tagRead += r
                }
            }
            poly.padTo16()
            val lengths = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN)
                .putLong(aad.size.toLong())
                .putLong(cipherLen)
                .array()
            poly.update(lengths, 0, lengths.size)
            val expectedTag = poly.doFinal()
            if (!MessageDigest.isEqual(expectedTag, storedTag)) return false

            // Pass 2: Authenticated — stream decrypted plaintext out
            val cipherStream = StreamingChaCha20(key, 1, nonce)
            var processed = 0L
            FileInputStream(encryptedFile).use { fis ->
                skipStreamFully(fis, dataOffset)
                BufferedOutputStream(FileOutputStream(tempOut)).use { out ->
                    var remaining = cipherLen
                    val inBuf = ByteArray(chunkSize)
                    val outBuf = ByteArray(chunkSize)
                    while (remaining > 0L) {
                        val toRead = minOf(inBuf.size.toLong(), remaining).toInt()
                        val read = fis.read(inBuf, 0, toRead)
                        if (read <= 0) break
                        cipherStream.process(inBuf, read, outBuf)
                        out.write(outBuf, 0, read)
                        remaining -= read
                        processed += read
                        onProgress(processed)
                    }
                }
            }
            return true
        } finally {
            polyKey.fill(0)
        }
    }

    private fun skipStreamFully(input: FileInputStream, count: Long) {
        var remaining = count
        val scratch = ByteArray(minOf(4096L, remaining).toInt().coerceAtLeast(1))
        while (remaining > 0L) {
            val skipped = input.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else {
                val r = input.read(scratch, 0, minOf(scratch.size.toLong(), remaining).toInt())
                if (r <= 0) error("Unexpected EOF while skipping header.")
                remaining -= r
            }
        }
    }

    private class StreamingChaCha20(
        private val key: ByteArray,
        initialCounter: Int,
        private val nonce: ByteArray
    ) {
        private var counter = initialCounter
        private var block = ByteArray(64)
        private var blockPos = 64

        fun process(input: ByteArray, length: Int, output: ByteArray) {
            for (i in 0 until length) {
                if (blockPos >= 64) {
                    block = chacha20Block(key, counter++, nonce)
                    blockPos = 0
                }
                output[i] = (input[i].toInt() xor block[blockPos++].toInt()).toByte()
            }
        }
    }

    private class StreamingPoly1305(key: ByteArray) {
        private val r: java.math.BigInteger
        private val s: java.math.BigInteger
        private val p = java.math.BigInteger.ONE.shiftLeft(130).subtract(java.math.BigInteger.valueOf(5))
        private var acc = java.math.BigInteger.ZERO
        private val pending = ByteArray(16)
        private var pendingLen = 0

        init {
            val rBytes = key.copyOfRange(0, 16)
            rBytes[3] = (rBytes[3].toInt() and 15).toByte()
            rBytes[7] = (rBytes[7].toInt() and 15).toByte()
            rBytes[11] = (rBytes[11].toInt() and 15).toByte()
            rBytes[15] = (rBytes[15].toInt() and 15).toByte()
            rBytes[4] = (rBytes[4].toInt() and 252).toByte()
            rBytes[8] = (rBytes[8].toInt() and 252).toByte()
            rBytes[12] = (rBytes[12].toInt() and 252).toByte()
            r = fromLeBytes(rBytes)
            s = fromLeBytes(key.copyOfRange(16, 32))
        }

        fun update(data: ByteArray, offset: Int, length: Int) {
            var pos = offset
            val end = offset + length
            while (pos < end) {
                val copyLen = minOf(16 - pendingLen, end - pos)
                System.arraycopy(data, pos, pending, pendingLen, copyLen)
                pendingLen += copyLen
                pos += copyLen
                if (pendingLen == 16) {
                    processBlock(pending, 16)
                    pendingLen = 0
                }
            }
        }

        fun padTo16() {
            if (pendingLen > 0) {
                val padCount = 16 - pendingLen
                for (i in 0 until padCount) pending[pendingLen + i] = 0
                processBlock(pending, 16)
                pendingLen = 0
            }
        }

        fun doFinal(): ByteArray {
            if (pendingLen > 0) {
                processBlock(pending, pendingLen)
                pendingLen = 0
            }
            val tagInt = acc.add(s)
            val out = ByteArray(16)
            val raw = tagInt.toByteArray()
            for (i in 0 until 16) {
                val srcIdx = raw.size - 1 - i
                out[i] = if (srcIdx >= 0) raw[srcIdx] else 0
            }
            return out
        }

        private fun processBlock(src: ByteArray, len: Int) {
            val block = ByteArray(len + 1)
            System.arraycopy(src, 0, block, 0, len)
            block[len] = 1
            val n = fromLeBytes(block)
            acc = acc.add(n).multiply(r).mod(p)
        }
    }

    private fun buildPolyInput(aad: ByteArray, ciphertext: ByteArray): ByteArray {
        val aadPad = (16 - (aad.size % 16)) % 16
        val ctPad = (16 - (ciphertext.size % 16)) % 16
        val total = aad.size + aadPad + ciphertext.size + ctPad + 16
        val buf = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN)
        buf.put(aad)
        repeat(aadPad) { buf.put(0) }
        buf.put(ciphertext)
        repeat(ctPad) { buf.put(0) }
        buf.putLong(aad.size.toLong())
        buf.putLong(ciphertext.size.toLong())
        return buf.array()
    }

    private fun chacha20Xor(key: ByteArray, initialCounter: Int, nonce: ByteArray, input: ByteArray): ByteArray {
        val out = ByteArray(input.size)
        var counter = initialCounter
        var offset = 0
        while (offset < input.size) {
            val block = chacha20Block(key, counter++, nonce)
            val len = minOf(64, input.size - offset)
            for (i in 0 until len) {
                out[offset + i] = (input[offset + i].toInt() xor block[i].toInt()).toByte()
            }
            offset += len
        }
        return out
    }

    private fun chacha20Block(key: ByteArray, counter: Int, nonce: ByteArray): ByteArray {
        val state = IntArray(16)
        state[0] = 0x61707865
        state[1] = 0x3320646e
        state[2] = 0x79622d32
        state[3] = 0x6b206574
        val kb = ByteBuffer.wrap(key).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until 8) state[4 + i] = kb.int
        state[12] = counter
        val nb = ByteBuffer.wrap(nonce).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until 3) state[13 + i] = nb.int

        val w = state.copyOf()
        repeat(10) {
            quarterRound(w, 0, 4, 8, 12)
            quarterRound(w, 1, 5, 9, 13)
            quarterRound(w, 2, 6, 10, 14)
            quarterRound(w, 3, 7, 11, 15)
            quarterRound(w, 0, 5, 10, 15)
            quarterRound(w, 1, 6, 11, 12)
            quarterRound(w, 2, 7, 8, 13)
            quarterRound(w, 3, 4, 9, 14)
        }
        val out = ByteBuffer.allocate(64).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until 16) out.putInt(w[i] + state[i])
        return out.array()
    }

    private fun quarterRound(w: IntArray, a: Int, b: Int, c: Int, d: Int) {
        w[a] += w[b]; w[d] = (w[d] xor w[a]).rotateLeft(16)
        w[c] += w[d]; w[b] = (w[b] xor w[c]).rotateLeft(12)
        w[a] += w[b]; w[d] = (w[d] xor w[a]).rotateLeft(8)
        w[c] += w[d]; w[b] = (w[b] xor w[c]).rotateLeft(7)
    }

    private fun poly1305Mac(key: ByteArray, message: ByteArray): ByteArray {
        val rBytes = key.copyOfRange(0, 16)
        rBytes[3] = (rBytes[3].toInt() and 15).toByte()
        rBytes[7] = (rBytes[7].toInt() and 15).toByte()
        rBytes[11] = (rBytes[11].toInt() and 15).toByte()
        rBytes[15] = (rBytes[15].toInt() and 15).toByte()
        rBytes[4] = (rBytes[4].toInt() and 252).toByte()
        rBytes[8] = (rBytes[8].toInt() and 252).toByte()
        rBytes[12] = (rBytes[12].toInt() and 252).toByte()

        val r = fromLeBytes(rBytes)
        val s = fromLeBytes(key.copyOfRange(16, 32))
        val p = java.math.BigInteger.ONE.shiftLeft(130).subtract(java.math.BigInteger.valueOf(5))
        var acc = java.math.BigInteger.ZERO

        var off = 0
        while (off < message.size) {
            val len = minOf(16, message.size - off)
            val block = ByteArray(len + 1)
            System.arraycopy(message, off, block, 0, len)
            block[len] = 1
            val n = fromLeBytes(block)
            acc = acc.add(n).multiply(r).mod(p)
            off += len
        }
        val tagInt = acc.add(s)
        val out = ByteArray(16)
        val raw = tagInt.toByteArray()
        for (i in 0 until 16) {
            val srcIdx = raw.size - 1 - i
            out[i] = if (srcIdx >= 0) raw[srcIdx] else 0
        }
        return out
    }

    private fun fromLeBytes(bytes: ByteArray): java.math.BigInteger {
        val rev = ByteArray(bytes.size + 1)
        for (i in bytes.indices) {
            rev[bytes.size - i] = bytes[i]
        }
        return java.math.BigInteger(rev)
    }
}
