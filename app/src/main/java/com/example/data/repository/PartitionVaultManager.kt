package com.example.data.repository

import com.example.data.model.PartitionBackupEntry
import com.example.data.model.PartitionBlockEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class PartitionVaultScanResult(
    val activeSlot: String,
    val byNameDir: String,
    val partitions: List<PartitionBlockEntry>,
    val backups: List<PartitionBackupEntry>
)

data class PartitionDumpResult(
    val entry: PartitionBlockEntry,
    val backupPath: String,
    val fileName: String,
    val sizeBytes: Long,
    val sourceSha256: String,
    val backupSha256: String,
    val verified: Boolean,
    val sizeVerified: Boolean = true
)

/**
 * Real root-backed Stock Partition Dumper & Vault.
 * Reads active boot/init_boot, vbmeta, dtbo, vendor_boot, and recovery partitions from
 * /dev/block/by-name/ (with Android 7.x bootdevice/platform fallbacks), dumps raw .img files
 * into /sdcard/RootingMaestro/backups/ (also scanning legacy /sdcard/MaestroBackups/),
 * and verifies integrity via exact byte-size match plus live block SHA-256 comparison.
 * Never fakes partitions or hashes.
 */
object PartitionVaultManager {

    const val BACKUP_DIR = MaestroStorage.BACKUPS_DIR
    const val LEGACY_BACKUP_DIR = "/sdcard/MaestroBackups"
    const val LEGACY_ROOTING_MAESTRO_BACKUP_DIR = "${MaestroStorage.LEGACY_ROOT_DIR}/backups"

    private val SAFE_NAME_REGEX = Regex("^[A-Za-z0-9_-]+$")
    private val SAFE_FILE_REGEX = Regex("^[A-Za-z0-9._-]+\\.img$")
    private val SHA256_REGEX = Regex("\\b([0-9a-fA-F]{64})\\b")

    private val TARGET_BASE_NAMES = listOf(
        "init_boot",
        "boot",
        "vendor_boot",
        "vbmeta",
        "vbmeta_system",
        "vbmeta_vendor",
        "dtbo",
        "recovery"
    )

    internal fun isSizeVerified(expectedBlockSize: Long, dumpedSize: Long): Boolean {
        if (dumpedSize <= 0L) return false
        return expectedBlockSize <= 0L || dumpedSize == expectedBlockSize
    }

    internal fun resolveSafeBackupPath(backup: PartitionBackupEntry): String? {
        if (!SAFE_FILE_REGEX.matches(backup.fileName)) return null
        val allowedPrefixes = (listOf("$BACKUP_DIR/") + MaestroStorage.LEGACY_BACKUP_DIRS.map { "$it/" }).distinct()
        if (allowedPrefixes.any { backup.filePath == "$it${backup.fileName}" }) {
            return backup.filePath
        }
        return "$BACKUP_DIR/${backup.fileName}"
    }

    suspend fun scanVault(suPath: String): Result<PartitionVaultScanResult> = withContext(Dispatchers.IO) {
        val script = """
            SLOT="${'$'}(getprop ro.boot.slot_suffix 2>/dev/null | tr -d '\r\n')"
            echo "SLOT=${'$'}SLOT"
            BYNAME=""
            for D in /dev/block/by-name /dev/block/bootdevice/by-name /dev/block/platform/*/by-name /dev/block/platform/*/*/by-name; do
              if [ -d "${'$'}D" ]; then
                BYNAME="${'$'}D"
                break
              fi
            done
            echo "BYNAME=${'$'}BYNAME"
            if [ -n "${'$'}BYNAME" ]; then
              for P in ${TARGET_BASE_NAMES.joinToString(" ") { "$it ${it}_a ${it}_b" }}; do
                NODE="${'$'}BYNAME/${'$'}P"
                if [ -e "${'$'}NODE" ]; then
                  REAL="${'$'}(readlink -f "${'$'}NODE" 2>/dev/null || echo "${'$'}NODE")"
                  SZ="${'$'}(blockdev --getsize64 "${'$'}REAL" 2>/dev/null || echo 0)"
                  echo "PART|${'$'}P|${'$'}REAL|${'$'}SZ"
                fi
              done
            fi
            mkdir -p "$BACKUP_DIR" 2>/dev/null || true
            for BDIR in "$BACKUP_DIR" "$LEGACY_ROOTING_MAESTRO_BACKUP_DIR" "$LEGACY_BACKUP_DIR"; do
              [ -d "${'$'}BDIR" ] || continue
              for F in "${'$'}BDIR"/*.img; do
                [ -f "${'$'}F" ] || continue
                BASE="${'$'}(basename "${'$'}F")"
                SZ="${'$'}(wc -c < "${'$'}F" 2>/dev/null | tr -d ' ' || echo 0)"
                MT="${'$'}(stat -c %Y "${'$'}F" 2>/dev/null || echo 0)"
                HASH=""
                if [ -f "${'$'}F.sha256" ]; then
                  HASH="${'$'}(head -n 1 "${'$'}F.sha256" 2>/dev/null | cut -d' ' -f1 | tr -cd '0-9a-fA-F')"
                fi
                echo "BAK|${'$'}BASE|${'$'}F|${'$'}SZ|${'$'}HASH|${'$'}MT"
              done
            done
        """.trimIndent()

        val res = runSu(suPath, script, timeoutSec = 20L)
        if (res.exitCode != 0 && res.stdout.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException(res.stderr.ifBlank { "Unable to scan partitions (exit ${res.exitCode})" })
            )
        }

        var slot = ""
        var byName = ""
        val partitions = mutableListOf<PartitionBlockEntry>()
        val backups = mutableListOf<PartitionBackupEntry>()

        res.stdout.lineSequence().forEach { raw ->
            val line = raw.trim()
            when {
                line.startsWith("SLOT=") -> slot = line.removePrefix("SLOT=").trim()
                line.startsWith("BYNAME=") -> byName = line.removePrefix("BYNAME=").trim()
                line.startsWith("PART|") -> {
                    val cols = line.split('|')
                    if (cols.size >= 4) {
                        val name = cols[1].trim()
                        val path = cols[2].trim()
                        val size = cols[3].trim().toLongOrNull() ?: 0L
                        val isActive = slot.isNotBlank() && name.endsWith(slot)
                        val isSlotless = !name.endsWith("_a") && !name.endsWith("_b")
                        val baseName = name.removeSuffix("_a").removeSuffix("_b")
                        val isCoreTarget = baseName in setOf("boot", "init_boot", "recovery", "dtbo", "vbmeta")
                        val isRecommended = isCoreTarget && (isActive || (slot.isBlank() && isSlotless))
                        partitions.add(
                            PartitionBlockEntry(
                                name = name,
                                blockPath = path,
                                sizeBytes = size,
                                isActiveSlot = isActive,
                                isRecommended = isRecommended
                            )
                        )
                    }
                }
                line.startsWith("BAK|") -> {
                    val cols = line.split('|')
                    if (cols.size >= 6) {
                        val fileName = cols[1].trim()
                        val filePath = cols[2].trim()
                        if (!SAFE_FILE_REGEX.matches(fileName) || filePath.isBlank()) return@forEach
                        if (backups.any { it.filePath == filePath }) return@forEach
                        val size = cols[3].trim().toLongOrNull() ?: 0L
                        val hash = cols[4].trim()
                        val mtime = cols[5].trim().toLongOrNull() ?: 0L
                        val partName = fileName.substringBefore("_stock_").substringBefore(".img")
                        backups.add(
                            PartitionBackupEntry(
                                fileName = fileName,
                                filePath = filePath,
                                partitionName = partName,
                                sizeBytes = size,
                                sha256 = hash,
                                modifiedEpochSec = mtime
                            )
                        )
                    }
                }
            }
        }

        val sortedPartitions = partitions.sortedWith(
            compareByDescending<PartitionBlockEntry> { it.isRecommended }
                .thenByDescending { it.isActiveSlot }
                .thenBy { it.name }
        )
        val sortedBackups = backups
            .distinctBy { "${it.fileName}|${it.sizeBytes}" }
            .sortedByDescending { it.modifiedEpochSec }

        Result.success(
            PartitionVaultScanResult(
                activeSlot = slot,
                byNameDir = byName,
                partitions = sortedPartitions,
                backups = sortedBackups
            )
        )
    }

    suspend fun dumpPartition(
        suPath: String,
        entry: PartitionBlockEntry,
        deviceCode: String
    ): Result<PartitionDumpResult> = withContext(Dispatchers.IO) {
        if (!SAFE_NAME_REGEX.matches(entry.name)) {
            return@withContext Result.failure(IllegalArgumentException("Invalid partition name: ${entry.name}"))
        }
        if (!entry.blockPath.startsWith("/dev/block/")) {
            return@withContext Result.failure(IllegalArgumentException("Unsafe block path: ${entry.blockPath}"))
        }
        val safeDevice = deviceCode.replace(Regex("[^A-Za-z0-9_-]"), "").lowercase().ifBlank { "device" }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "${entry.name}_stock_${safeDevice}_$stamp.img"
        val outPathPrimary = "$BACKUP_DIR/$fileName"
        val fallbackOutPath = "$LEGACY_ROOTING_MAESTRO_BACKUP_DIR/$fileName"
        val escapedBlock = entry.blockPath.replace("'", "'\\''")

        val script = """
            set -e
            TARGET_DIR="$BACKUP_DIR"
            USED_FALLBACK=0
            if ! mkdir -p "${'$'}TARGET_DIR" 2>/dev/null || ! (touch "${'$'}TARGET_DIR/.rm_probe" 2>/dev/null && rm -f "${'$'}TARGET_DIR/.rm_probe"); then
              TARGET_DIR="$LEGACY_ROOTING_MAESTRO_BACKUP_DIR"
              mkdir -p "${'$'}TARGET_DIR"
              USED_FALLBACK=1
            fi
            OUT_PATH="${'$'}TARGET_DIR/$fileName"
            TMP_PATH="${'$'}OUT_PATH.part"
            rm -f "${'$'}TMP_PATH"
            if ! dd if='$escapedBlock' of="${'$'}TMP_PATH" bs=4194304 2>/dev/null; then
              dd if='$escapedBlock' of="${'$'}TMP_PATH" bs=1048576
            fi
            sync
            mv -f "${'$'}TMP_PATH" "${'$'}OUT_PATH"
            SZ="${'$'}(wc -c < "${'$'}OUT_PATH" | tr -d ' ')"
            if command -v sha256sum >/dev/null 2>&1; then
              SRC_HASH="${'$'}(sha256sum '$escapedBlock' | cut -d' ' -f1)"
              BAK_HASH="${'$'}(sha256sum "${'$'}OUT_PATH" | cut -d' ' -f1)"
            elif command -v toybox >/dev/null 2>&1; then
              SRC_HASH="${'$'}(toybox sha256sum '$escapedBlock' | cut -d' ' -f1)"
              BAK_HASH="${'$'}(toybox sha256sum "${'$'}OUT_PATH" | cut -d' ' -f1)"
            else
              SRC_HASH=""
              BAK_HASH=""
            fi
            if [ -n "${'$'}BAK_HASH" ]; then
              echo "${'$'}BAK_HASH  $fileName" > "${'$'}OUT_PATH.sha256"
            fi
            echo "OUT_PATH=${'$'}OUT_PATH"
            echo "USED_FALLBACK=${'$'}USED_FALLBACK"
            echo "OUT_SIZE=${'$'}SZ"
            echo "SRC_SHA=${'$'}SRC_HASH"
            echo "BAK_SHA=${'$'}BAK_HASH"
        """.trimIndent()

        val res = runSu(suPath, script, timeoutSec = 120L)
        if (res.exitCode != 0) {
            return@withContext Result.failure(
                IllegalStateException(res.stderr.ifBlank { res.stdout.ifBlank { "Dump failed (exit ${res.exitCode})" } })
            )
        }

        var outPath = outPathPrimary
        var outSize = 0L
        var srcSha = ""
        var bakSha = ""
        res.stdout.lineSequence().forEach { raw ->
            val line = raw.trim()
            when {
                line.startsWith("OUT_PATH=") -> outPath = line.removePrefix("OUT_PATH=").trim().ifBlank { fallbackOutPath }
                line.startsWith("OUT_SIZE=") -> outSize = line.removePrefix("OUT_SIZE=").trim().toLongOrNull() ?: 0L
                line.startsWith("SRC_SHA=") -> srcSha = SHA256_REGEX.find(line)?.groupValues?.get(1).orEmpty().lowercase()
                line.startsWith("BAK_SHA=") -> bakSha = SHA256_REGEX.find(line)?.groupValues?.get(1).orEmpty().lowercase()
            }
        }
        val verified = srcSha.length == 64 && srcSha == bakSha
        val sizeVerified = isSizeVerified(entry.sizeBytes, outSize)
        Result.success(
            PartitionDumpResult(
                entry = entry,
                backupPath = outPath,
                fileName = fileName,
                sizeBytes = outSize,
                sourceSha256 = srcSha,
                backupSha256 = bakSha,
                verified = verified,
                sizeVerified = sizeVerified
            )
        )
    }

    suspend fun verifyBackup(
        suPath: String,
        backup: PartitionBackupEntry
    ): Result<Pair<Boolean, String>> = withContext(Dispatchers.IO) {
        val target = resolveSafeBackupPath(backup)
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid backup filename"))
        val script = """
            if [ ! -f "$target" ]; then
              echo "MISSING"
              exit 2
            fi
            if command -v sha256sum >/dev/null 2>&1; then
              ACTUAL="${'$'}(sha256sum "$target" | cut -d' ' -f1)"
            elif command -v toybox >/dev/null 2>&1; then
              ACTUAL="${'$'}(toybox sha256sum "$target" | cut -d' ' -f1)"
            else
              echo "NO_SHA256SUM"
              exit 3
            fi
            EXPECTED=""
            if [ -f "$target.sha256" ]; then
              EXPECTED="${'$'}(head -n 1 "$target.sha256" | cut -d' ' -f1 | tr -cd '0-9a-fA-F')"
            fi
            echo "ACTUAL=${'$'}ACTUAL"
            echo "EXPECTED=${'$'}EXPECTED"
        """.trimIndent()

        val res = runSu(suPath, script, timeoutSec = 60L)
        if (res.exitCode != 0) {
            return@withContext Result.failure(
                IllegalStateException(res.stderr.ifBlank { res.stdout.ifBlank { "Verify failed (exit ${res.exitCode})" } })
            )
        }
        var actual = ""
        var expected = ""
        res.stdout.lineSequence().forEach { raw ->
            val line = raw.trim()
            if (line.startsWith("ACTUAL=")) actual = line.removePrefix("ACTUAL=").trim().lowercase()
            if (line.startsWith("EXPECTED=")) expected = line.removePrefix("EXPECTED=").trim().lowercase()
        }
        if (actual.length != 64) {
            return@withContext Result.failure(IllegalStateException("Could not compute SHA-256 on device."))
        }
        if (expected.length != 64) {
            // Save sidecar if missing
            runSu(suPath, "echo '$actual  ${backup.fileName}' > '$target.sha256'", 10L)
            return@withContext Result.success(true to "No sidecar existed; generated baseline SHA-256 (${actual.take(16)}…).")
        }
        val match = actual == expected
        val msg = if (match) {
            "VERIFIED: SHA-256 matches (${actual.take(16)}…)."
        } else {
            "MISMATCH! Expected ${expected.take(12)}…, got ${actual.take(12)}…."
        }
        Result.success(match to msg)
    }

    suspend fun deleteBackup(
        suPath: String,
        backup: PartitionBackupEntry
    ): Result<String> = withContext(Dispatchers.IO) {
        val target = resolveSafeBackupPath(backup)
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid backup filename"))
        val res = runSu(suPath, "rm -f '$target' '$target.sha256'", timeoutSec = 10L)
        if (res.exitCode == 0) {
            Result.success("Deleted ${backup.fileName}")
        } else {
            Result.failure(IllegalStateException(res.stderr.ifBlank { "Delete failed (exit ${res.exitCode})" }))
        }
    }

    fun buildFastbootRestoreCommand(backup: PartitionBackupEntry): String =
        "fastboot flash ${backup.partitionName} ${backup.fileName}"

    private data class ExecOut(val exitCode: Int, val stdout: String, val stderr: String)

    private fun runSu(suPath: String, script: String, timeoutSec: Long): ExecOut {
        return runCatching {
            val proc = ProcessBuilder(listOf(suPath, "-c", script)).start()
            val outBuf = StringBuilder()
            val errBuf = StringBuilder()
            val tOut = Thread {
                runCatching { outBuf.append(proc.inputStream.bufferedReader().use { it.readText() }) }
            }.apply { start() }
            val tErr = Thread {
                runCatching { errBuf.append(proc.errorStream.bufferedReader().use { it.readText() }) }
            }.apply { start() }
            val ok = proc.waitForCompat(timeoutSec)
            if (!ok) {
                proc.destroyCompat()
                tOut.join(300)
                tErr.join(300)
                return ExecOut(124, outBuf.toString(), errBuf.toString().ifBlank { "Timed out after ${timeoutSec}s" })
            }
            tOut.join(500)
            tErr.join(500)
            ExecOut(proc.exitValue(), outBuf.toString(), errBuf.toString())
        }.getOrElse { err ->
            ExecOut(-1, "", err.message ?: "Failed launching $suPath")
        }
    }
}
