package com.example.data.repository

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.model.BootImageInspectionResult
import com.example.data.model.DeviceReadinessReport
import com.example.data.model.ReadinessStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.Locale

/**
 * Zero-permission binary Android Boot Image (v0–v4) & Vendor Boot header inspector.
 * Computes real SHA-256 checksums and flags OS/patch/partition mismatches before flashing!
 */
class BootImageAnalyzer(private val context: Context) {

    suspend fun inspect(
        uri: Uri,
        report: DeviceReadinessReport,
        expectedPartition: String
    ): Result<BootImageInspectionResult> = withContext(Dispatchers.IO) {
        runCatching {
            val fileName = queryFileName(uri) ?: uri.lastPathSegment ?: "selected_image.img"
            val headerBytes = ByteArray(4096)
            var headerRead = 0
            var totalBytes = 0L
            val digest = MessageDigest.getInstance("SHA-256")

            context.contentResolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    if (headerRead < headerBytes.size) {
                        val copyLen = minOf(read, headerBytes.size - headerRead)
                        System.arraycopy(buffer, 0, headerBytes, headerRead, copyLen)
                        headerRead += copyLen
                    }
                    digest.update(buffer, 0, read)
                    totalBytes += read
                }
            } ?: error("Could not open selected file.")

            val sha256Hex = digest.digest().joinToString("") { "%02x".format(it) }
            val magicAscii = if (headerRead >= 8) {
                String(headerBytes, 0, 8, Charsets.US_ASCII)
            } else {
                ""
            }

            when {
                magicAscii == "ANDROID!" && headerRead >= 48 -> {
                    val bb = ByteBuffer.wrap(headerBytes).order(ByteOrder.LITTLE_ENDIAN)
                    val kernelSize = bb.getInt(8).toUInt().toLong()
                    val ramdiskSize = bb.getInt(12).toUInt().toLong()
                    val rawOsVersion = bb.getInt(16)
                    val headerVersion = bb.getInt(40)

                    // AOSP packed boot header: bits [31:11] = A.B.C (7 bits each), bits [10:0] = (Y-2000)*12 + M
                    val (osVerStr, patchStr) = decodeOsVersionAndPatch(rawOsVersion)

                    // Determine partition signature strictly from v3/v4 header geometry
                    val detectedType = when {
                        headerVersion == 4 && kernelSize == 0L && ramdiskSize > 0L -> "init_boot.img (v4 ramdisk)"
                        headerVersion == 4 && kernelSize > 0L && ramdiskSize == 0L -> "boot.img (v4 GKI kernel)"
                        headerVersion == 4 && kernelSize > 0L && ramdiskSize > 0L -> "boot.img (v4 kernel + ramdisk)"
                        headerVersion == 3 -> "boot.img (v3 GKI)"
                        headerVersion in 0..2 -> "boot.img (v$headerVersion legacy)"
                        else -> "boot/init_boot (header v$headerVersion)"
                    }

                    val expectedInitBoot = expectedPartition.startsWith("init_boot")
                    val looksLikeInitBoot = headerVersion == 4 && kernelSize == 0L && ramdiskSize > 0L
                    val matchesTarget = when {
                        headerVersion == 4 && expectedInitBoot -> looksLikeInitBoot
                        headerVersion == 4 && !expectedInitBoot -> kernelSize > 0L
                        else -> !expectedInitBoot
                    }

                    val osMatch = osVerStr?.let { embedded ->
                        val devMajor = report.androidVersion.substringBefore('.')
                        val embMajor = embedded.substringBefore('.')
                        devMajor == embMajor
                    }

                    val patchMatch = patchStr?.let { embedded ->
                        report.securityPatch.startsWith(embedded)
                    }

                    val (verdictTitle, verdictDetail, verdictLevel) = when {
                        !matchesTarget -> Triple(
                            "WRONG PARTITION TYPE!",
                            "Target requires $expectedPartition, but this file is $detectedType. Flashing this could cause a bootloop.",
                            ReadinessStatus.DETECTED
                        )
                        osMatch == false -> Triple(
                            "ANDROID VERSION MISMATCH!",
                            "File header reports Android $osVerStr, while this device runs Android ${report.androidVersion}. Download the matching build!",
                            ReadinessStatus.DETECTED
                        )
                        patchMatch == false -> Triple(
                            "SECURITY PATCH DIFFERS",
                            "File header is $patchStr vs device ${report.securityPatch}. Anti-rollback or boot failure is possible.",
                            ReadinessStatus.WARN
                        )
                        else -> Triple(
                            "SAFE HEADER MATCH",
                            "Valid $detectedType header matching your target partition ($expectedPartition). Double-check exact build ID before flashing.",
                            ReadinessStatus.OK
                        )
                    }

                    BootImageInspectionResult(
                        fileName = fileName,
                        fileSizeBytes = totalBytes,
                        sha256Hex = sha256Hex,
                        magic = magicAscii,
                        headerVersion = headerVersion,
                        detectedType = detectedType,
                        kernelSizeBytes = kernelSize,
                        ramdiskSizeBytes = ramdiskSize,
                        embeddedOsVersion = osVerStr,
                        embeddedPatchLevel = patchStr,
                        matchesDeviceOs = osMatch,
                        matchesDevicePatch = patchMatch,
                        matchesExpectedTarget = matchesTarget,
                        verdictTitle = verdictTitle,
                        verdictDetail = verdictDetail,
                        verdictLevel = verdictLevel
                    )
                }

                magicAscii == "VNDRBOOT" -> {
                    BootImageInspectionResult(
                        fileName = fileName,
                        fileSizeBytes = totalBytes,
                        sha256Hex = sha256Hex,
                        magic = magicAscii,
                        headerVersion = null,
                        detectedType = "vendor_boot.img",
                        kernelSizeBytes = 0L,
                        ramdiskSizeBytes = 0L,
                        embeddedOsVersion = null,
                        embeddedPatchLevel = null,
                        matchesDeviceOs = null,
                        matchesDevicePatch = null,
                        matchesExpectedTarget = expectedPartition.startsWith("vendor_boot"),
                        verdictTitle = "VENDOR_BOOT DETECTED",
                        verdictDetail = "This is a vendor_boot partition image, not $expectedPartition. Verify whether your device specifically requires patching vendor_boot.",
                        verdictLevel = ReadinessStatus.WARN
                    )
                }

                else -> {
                    val isArchive = fileName.endsWith(".zip", ignoreCase = true) ||
                        fileName.endsWith(".tar", ignoreCase = true) ||
                        fileName.endsWith(".md5", ignoreCase = true) ||
                        fileName.endsWith(".tgz", ignoreCase = true)
                    BootImageInspectionResult(
                        fileName = fileName,
                        fileSizeBytes = totalBytes,
                        sha256Hex = sha256Hex,
                        magic = if (isArchive) "ARCHIVE" else "UNKNOWN",
                        headerVersion = null,
                        detectedType = if (isArchive) "Firmware Archive" else "Non-boot binary",
                        kernelSizeBytes = 0L,
                        ramdiskSizeBytes = 0L,
                        embeddedOsVersion = null,
                        embeddedPatchLevel = null,
                        matchesDeviceOs = null,
                        matchesDevicePatch = null,
                        matchesExpectedTarget = false,
                        verdictTitle = if (isArchive) "EXTRACT FIRST" else "INVALID BOOT IMAGE",
                        verdictDetail = if (isArchive) {
                            "SHA-256 computed! Extract $expectedPartition.img from this archive before verifying its ANDROID! boot header."
                        } else {
                            "File does not begin with an ANDROID! boot image magic header. Do NOT flash this file!"
                        },
                        verdictLevel = if (isArchive) ReadinessStatus.INFO else ReadinessStatus.DETECTED
                    )
                }
            }
        }
    }

    private fun decodeOsVersionAndPatch(rawOsVersion: Int): Pair<String?, String?> {
        if (rawOsVersion == 0) return null to null
        val versionBits = rawOsVersion ushr 11
        val patchBits = rawOsVersion and 0x7FF
        val a = (versionBits ushr 14) and 0x7F
        val b = (versionBits ushr 7) and 0x7F
        val c = versionBits and 0x7F
        val osStr = if (a in 5..30) {
            if (b == 0 && c == 0) "$a" else "$a.$b.$c"
        } else null

        val yearOffset = patchBits ushr 4
        val month = patchBits and 0x0F
        val patchStr = if (month in 1..12 && yearOffset in 15..50) {
            String.format(Locale.US, "%04d-%02d", 2000 + yearOffset, month)
        } else null

        return osStr to patchStr
    }

    private fun queryFileName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
    }
}
