package com.example.data.repository

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.data.model.BackupBundle
import com.example.data.model.BackupChecklistPayload
import com.example.data.model.BackupExportResult
import com.example.data.model.BackupFileManagerPayload
import com.example.data.model.BackupManifest
import com.example.data.model.BackupModuleEntry
import com.example.data.model.BackupRestoreResult
import com.example.data.model.BackupScope
import com.example.data.model.BackupSecretLabPayload
import com.example.data.model.BackupSettingsPayload
import com.example.data.model.BackupSuPolicyEntry
import com.example.data.model.RestoreCheckItem
import com.example.data.model.RestoreItemStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Pure + Android-compatible "Survive Uninstall" Backup Engine.
 *
 * Writes single `.maestro-backup.zip` archives to `Downloads/MaestroBackup` using
 * MediaStore on Android 10+ (zero broad storage permissions required) and direct
 * public Downloads on API 24–28, with safe fallback to app storage if unavailable.
 *
 * Validates archive structure, Zip-Slip safety, entry size limits, JSON integrity,
 * and SHA-256 checksums for every payload BEFORE modifying any existing user data.
 */
object SurviveUninstallBackupEngine {

    const val BACKUP_FORMAT_VERSION = 1
    const val BACKUP_EXTENSION = ".maestro-backup.zip"
    const val DOWNLOADS_SUBFOLDER = "MaestroBackup"
    const val AUTO_BACKUP_PREFIX = "maestro-auto-backup-"
    const val MAX_AUTO_BACKUPS = 3
    const val SEVEN_DAYS_MS = 7L * 24L * 60L * 60L * 1000L

    internal const val ENTRY_MANIFEST = "manifest.json"
    internal const val ENTRY_SETTINGS = "settings.json"
    internal const val ENTRY_CHECKLIST = "checklist.json"
    internal const val ENTRY_SU_POLICIES = "su_policies.json"
    internal const val ENTRY_GAME_BOOSTER = "game_booster.json"
    internal const val ENTRY_FILE_MANAGER = "file_manager_prefs.json"
    internal const val ENTRY_SECRET_LAB = "secret_lab.json"
    internal const val ENTRY_MODULES_INDEX = "modules/index.json"
    internal const val ENTRY_MODULES_ZIP_DIR = "modules/zips/"

    private const val MAX_JSON_ENTRY_BYTES = 8L * 1024L * 1024L
    private const val MAX_MODULE_ZIP_BYTES = 96L * 1024L * 1024L
    private const val MAX_TOTAL_ARCHIVE_BYTES = 256L * 1024L * 1024L
    private const val MAX_ENTRY_COUNT = 512

    fun moduleArchiveDir(context: Context): File =
        File(context.filesDir, "maestro_module_archives").apply { mkdirs() }

    fun autoBackupDir(context: Context): File =
        File(context.filesDir, "maestro_auto_backups").apply { mkdirs() }

    /**
     * Archives an installed module ZIP inside app-private storage so full/module backups
     * always include real installable module zips even without root shell access.
     */
    fun archiveInstalledModuleZip(
        context: Context,
        moduleId: String,
        sourceUri: Uri,
        displayName: String = moduleId,
        version: String = "?"
    ): Boolean = runCatching {
        val safeId = sanitizeId(moduleId)
        val dir = moduleArchiveDir(context)
        val dest = File(dir, "$safeId.zip")
        context.contentResolver.openInputStream(sourceUri)?.use { input ->
            dest.outputStream().use { output -> input.copyTo(output) }
        } ?: return@runCatching false
        if (!dest.exists() || dest.length() == 0L) {
            dest.delete()
            return@runCatching false
        }
        val meta = JSONObject().apply {
            put("moduleId", safeId)
            put("displayName", displayName)
            put("version", version)
            put("archivedAtMs", System.currentTimeMillis())
        }
        File(dir, "$safeId.meta.json").writeText(meta.toString(), Charsets.UTF_8)
        true
    }.getOrDefault(false)

    fun loadArchivedModules(context: Context): Pair<List<BackupModuleEntry>, Map<String, ByteArray>> {
        val dir = moduleArchiveDir(context)
        return loadArchivedModulesFromDir(dir)
    }

    /**
     * Streams module metadata & SHA-256 digests from disk without loading all module ZIP bytes
     * into memory at once. Returns metadata entries paired with their local ZIP file paths.
     */
    fun loadArchivedModuleFiles(context: Context): Pair<List<BackupModuleEntry>, Map<String, File>> {
        val dir = moduleArchiveDir(context)
        if (!dir.exists() || !dir.isDirectory) return emptyList<BackupModuleEntry>() to emptyMap()
        val entries = mutableListOf<BackupModuleEntry>()
        val fileMap = linkedMapOf<String, File>()
        dir.listFiles { f -> f.isFile && f.name.endsWith(".zip") }
            .orEmpty()
            .sortedBy { it.name.lowercase() }
            .forEach { zipFile ->
                if (zipFile.length() <= 0L) return@forEach
                val rawId = zipFile.name.removeSuffix(".zip")
                val safeId = sanitizeId(rawId)
                val hash = runCatching { sha256HexOfFile(zipFile) }.getOrNull() ?: return@forEach
                val metaFile = File(dir, "$rawId.meta.json")
                val meta = runCatching {
                    if (metaFile.exists()) JSONObject(metaFile.readText(Charsets.UTF_8)) else null
                }.getOrNull()
                val zipPath = "$ENTRY_MODULES_ZIP_DIR$safeId.zip"
                entries.add(
                    BackupModuleEntry(
                        moduleId = safeId,
                        displayName = meta?.optString("displayName")?.takeIf { it.isNotBlank() } ?: safeId,
                        version = meta?.optString("version")?.takeIf { it.isNotBlank() } ?: "?",
                        zipEntryPath = zipPath,
                        sha256Hex = hash,
                        sizeBytes = zipFile.length(),
                        isDisabled = meta?.optBoolean("isDisabled", false) ?: false
                    )
                )
                fileMap[zipPath] = zipFile
            }
        return entries to fileMap
    }

    internal fun loadArchivedModulesFromDir(dir: File): Pair<List<BackupModuleEntry>, Map<String, ByteArray>> {
        if (!dir.exists() || !dir.isDirectory) return emptyList<BackupModuleEntry>() to emptyMap()
        val entries = mutableListOf<BackupModuleEntry>()
        val zipMap = linkedMapOf<String, ByteArray>()
        dir.listFiles { f -> f.isFile && f.name.endsWith(".zip") }
            .orEmpty()
            .sortedBy { it.name.lowercase() }
            .forEach { zipFile ->
                val rawId = zipFile.name.removeSuffix(".zip")
                val safeId = sanitizeId(rawId)
                val bytes = runCatching { zipFile.readBytes() }.getOrNull() ?: return@forEach
                if (bytes.isEmpty()) return@forEach
                val metaFile = File(dir, "$rawId.meta.json")
                val meta = runCatching {
                    if (metaFile.exists()) JSONObject(metaFile.readText(Charsets.UTF_8)) else null
                }.getOrNull()
                val zipPath = "$ENTRY_MODULES_ZIP_DIR$safeId.zip"
                val hash = sha256Hex(bytes)
                entries.add(
                    BackupModuleEntry(
                        moduleId = safeId,
                        displayName = meta?.optString("displayName")?.takeIf { it.isNotBlank() } ?: safeId,
                        version = meta?.optString("version")?.takeIf { it.isNotBlank() } ?: "?",
                        zipEntryPath = zipPath,
                        sha256Hex = hash,
                        sizeBytes = bytes.size.toLong(),
                        isDisabled = meta?.optBoolean("isDisabled", false) ?: false
                    )
                )
                zipMap[zipPath] = bytes
            }
        return entries to zipMap
    }

    /**
     * Writes restored module ZIPs into `targetDir` and verifies SHA-256 on disk.
     */
    fun restoreModulesToDir(
        targetDir: File,
        modules: List<BackupModuleEntry>,
        moduleZipBytes: Map<String, ByteArray>
    ): List<RestoreCheckItem> {
        targetDir.mkdirs()
        return modules.map { mod ->
            val safeId = sanitizeId(mod.moduleId)
            val bytes = moduleZipBytes[mod.zipEntryPath]
            if (bytes == null || bytes.isEmpty()) {
                return@map RestoreCheckItem(
                    category = "Modules",
                    name = mod.displayName,
                    expected = "zip (${mod.sizeBytes} B)",
                    actual = "missing",
                    status = RestoreItemStatus.FAILED,
                    reason = "Module ZIP payload missing from backup archive"
                )
            }
            val actualHash = sha256Hex(bytes)
            if (mod.sha256Hex.isNotBlank() && !actualHash.equals(mod.sha256Hex, ignoreCase = true)) {
                return@map RestoreCheckItem(
                    category = "Modules",
                    name = mod.displayName,
                    expected = "sha256:${mod.sha256Hex.take(10)}",
                    actual = "sha256:${actualHash.take(10)}",
                    status = RestoreItemStatus.FAILED,
                    reason = "Checksum mismatch for module ZIP"
                )
            }
            val written = runCatching {
                val outZip = File(targetDir, "$safeId.zip")
                val tmp = File(targetDir, "$safeId.zip.tmp")
                tmp.writeBytes(bytes)
                if (!tmp.renameTo(outZip)) {
                    outZip.writeBytes(bytes)
                    tmp.delete()
                }
                val meta = JSONObject().apply {
                    put("moduleId", safeId)
                    put("displayName", mod.displayName)
                    put("version", mod.version)
                    put("isDisabled", mod.isDisabled)
                    put("restoredAtMs", System.currentTimeMillis())
                }
                File(targetDir, "$safeId.meta.json").writeText(meta.toString(), Charsets.UTF_8)
                val rereadHash = sha256Hex(outZip.readBytes())
                rereadHash.equals(actualHash, ignoreCase = true)
            }.getOrDefault(false)
            if (written) {
                RestoreCheckItem(
                    category = "Modules",
                    name = "${mod.displayName} (${mod.version})",
                    expected = "sha256:${actualHash.take(10)}",
                    actual = "archived in app (ready to flash)",
                    status = RestoreItemStatus.VERIFIED
                )
            } else {
                RestoreCheckItem(
                    category = "Modules",
                    name = mod.displayName,
                    expected = "saved zip",
                    actual = "write error",
                    status = RestoreItemStatus.FAILED,
                    reason = "Could not write module ZIP to archive storage"
                )
            }
        }
    }

    /**
     * Pure JVM zip builder for any BackupScope. Computes SHA-256 checksums for every payload
     * entry and embeds them in `manifest.json`.
     */
    fun createBackupZipBytes(
        bundle: BackupBundle,
        nowMs: Long = System.currentTimeMillis()
    ): ByteArray {
        val scope = bundle.manifest.scope
        val includeSettings = scope == BackupScope.ALL || scope == BackupScope.SETTINGS
        val includeModules = scope == BackupScope.ALL || scope == BackupScope.MODULES
        val includeGameBooster = scope == BackupScope.ALL || scope == BackupScope.GAME_BOOSTER

        val entries = linkedMapOf<String, ByteArray>()
        var settingCount = 0
        var profileCount = 0
        var moduleCount = 0

        if (includeSettings) {
            bundle.settings?.let {
                entries[ENTRY_SETTINGS] = encodeSettings(it).toByteArray(Charsets.UTF_8)
                settingCount += 10
            }
            bundle.checklist?.let {
                entries[ENTRY_CHECKLIST] = encodeChecklist(it).toByteArray(Charsets.UTF_8)
                settingCount += 2
            }
            bundle.suPolicies?.let {
                entries[ENTRY_SU_POLICIES] = encodeSuPolicies(it).toByteArray(Charsets.UTF_8)
                settingCount += 1
            }
            bundle.fileManagerPrefs?.let {
                entries[ENTRY_FILE_MANAGER] = encodeFileManagerPrefs(it).toByteArray(Charsets.UTF_8)
                settingCount += 1
            }
            bundle.secretLab?.let {
                entries[ENTRY_SECRET_LAB] = encodeSecretLab(it).toByteArray(Charsets.UTF_8)
                settingCount += 1
            }
        }

        if (includeGameBooster && bundle.gameBoosterProfilesJson != null) {
            val gbObj = JSONObject().apply {
                put("profilesJson", bundle.gameBoosterProfilesJson)
                put("logsJson", bundle.gameBoosterLogsJson.orEmpty())
            }
            entries[ENTRY_GAME_BOOSTER] = gbObj.toString().toByteArray(Charsets.UTF_8)
            profileCount = countGameBoosterProfiles(bundle.gameBoosterProfilesJson)
        }

        if (includeModules) {
            val arr = JSONArray()
            bundle.modules.forEach { mod ->
                val safePath = normalizeEntryPath(mod.zipEntryPath) ?: return@forEach
                val zipData = bundle.moduleZipBytes[mod.zipEntryPath] ?: return@forEach
                val hash = sha256Hex(zipData)
                entries[safePath] = zipData
                arr.put(
                    JSONObject().apply {
                        put("moduleId", sanitizeId(mod.moduleId))
                        put("displayName", mod.displayName)
                        put("version", mod.version)
                        put("zipEntryPath", safePath)
                        put("sha256Hex", hash)
                        put("sizeBytes", zipData.size.toLong())
                        put("isDisabled", mod.isDisabled)
                    }
                )
                moduleCount++
            }
            entries[ENTRY_MODULES_INDEX] = arr.toString().toByteArray(Charsets.UTF_8)
        }

        val checksums = linkedMapOf<String, String>()
        entries.forEach { (name, bytes) -> checksums[name] = sha256Hex(bytes) }

        val manifest = bundle.manifest.copy(
            formatVersion = BACKUP_FORMAT_VERSION,
            createdAtMs = nowMs,
            entryChecksums = checksums,
            moduleCount = moduleCount,
            settingCount = settingCount,
            profileCount = profileCount
        )
        val manifestBytes = encodeManifest(manifest).toByteArray(Charsets.UTF_8)

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry(ENTRY_MANIFEST))
            zos.write(manifestBytes)
            zos.closeEntry()

            entries.forEach { (name, bytes) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(bytes)
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }

    /**
     * Strictly validates & parses a backup archive BEFORE any app state is modified.
     * Rejects Zip-Slip paths, missing/invalid manifest, unsupported versions,
     * corrupt JSON payloads, or SHA-256 checksum mismatches.
     */
    fun parseAndValidateBackupZip(inputStream: InputStream): Result<BackupBundle> = runCatching {
        val rawEntries = linkedMapOf<String, ByteArray>()
        var totalBytes = 0L
        var entryCount = 0

        ZipInputStream(inputStream).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                entryCount++
                if (entryCount > MAX_ENTRY_COUNT) {
                    error("Backup contains too many entries (max $MAX_ENTRY_COUNT).")
                }
                val safeName = normalizeEntryPath(entry.name)
                    ?: error("Unsafe path detected in backup archive: ${entry.name}")
                if (entry.isDirectory) {
                    zis.closeEntry()
                    continue
                }
                val limit = if (safeName.startsWith(ENTRY_MODULES_ZIP_DIR)) MAX_MODULE_ZIP_BYTES else MAX_JSON_ENTRY_BYTES
                val bytes = readBounded(zis, limit, safeName)
                totalBytes += bytes.size
                if (totalBytes > MAX_TOTAL_ARCHIVE_BYTES) {
                    error("Backup archive exceeds maximum supported size.")
                }
                rawEntries[safeName] = bytes
                zis.closeEntry()
            }
        }

        if (rawEntries.isEmpty()) {
            error("Selected file is not a valid ZIP archive or is empty.")
        }
        val manifestBytes = rawEntries[ENTRY_MANIFEST]
            ?: error("Missing manifest.json — not a Rooting Maestro backup archive.")
        val manifest = decodeManifest(String(manifestBytes, Charsets.UTF_8))
        if (manifest.formatVersion != BACKUP_FORMAT_VERSION) {
            error("Unsupported backup format version: ${manifest.formatVersion}")
        }

        // Verify SHA-256 checksum of every entry declared in manifest BEFORE returning.
        if (manifest.entryChecksums.isEmpty()) {
            error("Backup manifest is missing checksum table.")
        }
        manifest.entryChecksums.forEach { (path, expectedHash) ->
            val safePath = normalizeEntryPath(path) ?: error("Invalid manifest path: $path")
            val payload = rawEntries[safePath] ?: error("Missing payload entry: $safePath")
            val actualHash = sha256Hex(payload)
            if (!actualHash.equals(expectedHash, ignoreCase = true)) {
                error("Checksum verification failed for $safePath (archive may be corrupted or modified).")
            }
        }

        val settings = rawEntries[ENTRY_SETTINGS]?.let { decodeSettings(String(it, Charsets.UTF_8)) }
        val checklist = rawEntries[ENTRY_CHECKLIST]?.let { decodeChecklist(String(it, Charsets.UTF_8)) }
        val suPolicies = rawEntries[ENTRY_SU_POLICIES]?.let { decodeSuPolicies(String(it, Charsets.UTF_8)) }
        val fileManager = rawEntries[ENTRY_FILE_MANAGER]?.let { decodeFileManagerPrefs(String(it, Charsets.UTF_8)) }
        val secretLab = rawEntries[ENTRY_SECRET_LAB]?.let { decodeSecretLab(String(it, Charsets.UTF_8)) }

        var gbProfilesJson: String? = null
        var gbLogsJson: String? = null
        rawEntries[ENTRY_GAME_BOOSTER]?.let { bytes ->
            val obj = JSONObject(String(bytes, Charsets.UTF_8))
            gbProfilesJson = obj.optString("profilesJson", "")
            gbLogsJson = obj.optString("logsJson", "")
        }

        val modules = mutableListOf<BackupModuleEntry>()
        val moduleZips = linkedMapOf<String, ByteArray>()
        rawEntries[ENTRY_MODULES_INDEX]?.let { bytes ->
            val arr = JSONArray(String(bytes, Charsets.UTF_8))
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val zipPath = normalizeEntryPath(obj.getString("zipEntryPath"))
                    ?: error("Unsafe module path in index.json")
                val zipPayload = rawEntries[zipPath]
                    ?: error("Module ZIP missing from archive: $zipPath")
                val expectedModHash = obj.optString("sha256Hex", "")
                val actualModHash = sha256Hex(zipPayload)
                if (expectedModHash.isNotBlank() && !actualModHash.equals(expectedModHash, ignoreCase = true)) {
                    error("Module ZIP checksum failed for ${obj.optString("displayName", zipPath)}")
                }
                modules.add(
                    BackupModuleEntry(
                        moduleId = sanitizeId(obj.getString("moduleId")),
                        displayName = obj.optString("displayName", obj.getString("moduleId")),
                        version = obj.optString("version", "?"),
                        zipEntryPath = zipPath,
                        sha256Hex = actualModHash,
                        sizeBytes = zipPayload.size.toLong(),
                        isDisabled = obj.optBoolean("isDisabled", false)
                    )
                )
                moduleZips[zipPath] = zipPayload
            }
        }

        if (settings == null && checklist == null && suPolicies == null &&
            fileManager == null && secretLab == null && gbProfilesJson == null &&
            rawEntries[ENTRY_MODULES_INDEX] == null
        ) {
            error("Backup archive contains no restorable sections.")
        }

        BackupBundle(
            manifest = manifest,
            settings = settings,
            checklist = checklist,
            suPolicies = suPolicies,
            gameBoosterProfilesJson = gbProfilesJson,
            gameBoosterLogsJson = gbLogsJson,
            fileManagerPrefs = fileManager,
            secretLab = secretLab,
            modules = modules,
            moduleZipBytes = moduleZips
        )
    }

    /**
     * Writes an auto-backup ZIP to `targetDir`, keeps strictly the newest [maxKeep] files,
     * and deletes older auto-backup archives. Returns the created file and remaining count.
     */
    fun writeAutoBackupAndPrune(
        targetDir: File,
        zipBytes: ByteArray,
        nowMs: Long = System.currentTimeMillis(),
        maxKeep: Int = MAX_AUTO_BACKUPS
    ): Pair<File, Int> {
        targetDir.mkdirs()
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.US).format(Date(nowMs))
        val fileName = "$AUTO_BACKUP_PREFIX$stamp$BACKUP_EXTENSION"
        val outFile = File(targetDir, fileName)
        val tmp = File(targetDir, "$fileName.tmp")
        tmp.writeBytes(zipBytes)
        if (!tmp.renameTo(outFile)) {
            outFile.writeBytes(zipBytes)
            tmp.delete()
        }
        val remaining = pruneOldAutoBackups(targetDir, maxKeep)
        return outFile to remaining
    }

    fun pruneOldAutoBackups(targetDir: File, maxKeep: Int = MAX_AUTO_BACKUPS): Int {
        if (!targetDir.exists() || !targetDir.isDirectory) return 0
        val autoFiles = targetDir.listFiles { f ->
            f.isFile && f.name.startsWith(AUTO_BACKUP_PREFIX) && f.name.endsWith(BACKUP_EXTENSION)
        }.orEmpty().sortedWith(compareByDescending<File> { it.name }.thenByDescending { it.lastModified() })
        if (autoFiles.size > maxKeep) {
            autoFiles.drop(maxKeep).forEach { runCatching { it.delete() } }
        }
        return autoFiles.size.coerceAtMost(maxKeep)
    }

    fun listAutoBackups(context: Context): List<File> {
        val dir = autoBackupDir(context)
        if (!dir.exists()) return emptyList()
        return dir.listFiles { f ->
            f.isFile && f.name.startsWith(AUTO_BACKUP_PREFIX) && f.name.endsWith(BACKUP_EXTENSION)
        }.orEmpty().sortedWith(compareByDescending<File> { it.name }.thenByDescending { it.lastModified() })
    }

    /**
     * Streaming backup writer that avoids holding large module ZIPs or the finished archive
     * in memory. Uses disk-backed [moduleFiles] when provided, falling back to [bundle.moduleZipBytes].
     */
    fun writeBackupZipToFile(
        bundle: BackupBundle,
        outFile: File,
        moduleFiles: Map<String, File> = emptyMap(),
        nowMs: Long = System.currentTimeMillis()
    ) {
        val scope = bundle.manifest.scope
        val includeSettings = scope == BackupScope.ALL || scope == BackupScope.SETTINGS
        val includeModules = scope == BackupScope.ALL || scope == BackupScope.MODULES
        val includeGameBooster = scope == BackupScope.ALL || scope == BackupScope.GAME_BOOSTER

        val jsonEntries = linkedMapOf<String, ByteArray>()
        var settingCount = 0
        var profileCount = 0
        var moduleCount = 0

        if (includeSettings) {
            bundle.settings?.let {
                jsonEntries[ENTRY_SETTINGS] = encodeSettings(it).toByteArray(Charsets.UTF_8)
                settingCount += 10
            }
            bundle.checklist?.let {
                jsonEntries[ENTRY_CHECKLIST] = encodeChecklist(it).toByteArray(Charsets.UTF_8)
                settingCount += 2
            }
            bundle.suPolicies?.let {
                jsonEntries[ENTRY_SU_POLICIES] = encodeSuPolicies(it).toByteArray(Charsets.UTF_8)
                settingCount += 1
            }
            bundle.fileManagerPrefs?.let {
                jsonEntries[ENTRY_FILE_MANAGER] = encodeFileManagerPrefs(it).toByteArray(Charsets.UTF_8)
                settingCount += 1
            }
            bundle.secretLab?.let {
                jsonEntries[ENTRY_SECRET_LAB] = encodeSecretLab(it).toByteArray(Charsets.UTF_8)
                settingCount += 1
            }
        }

        if (includeGameBooster && bundle.gameBoosterProfilesJson != null) {
            val gbObj = JSONObject().apply {
                put("profilesJson", bundle.gameBoosterProfilesJson)
                put("logsJson", bundle.gameBoosterLogsJson.orEmpty())
            }
            jsonEntries[ENTRY_GAME_BOOSTER] = gbObj.toString().toByteArray(Charsets.UTF_8)
            profileCount = countGameBoosterProfiles(bundle.gameBoosterProfilesJson)
        }

        val checksums = linkedMapOf<String, String>()
        val moduleSources = linkedMapOf<String, Any>() // File or ByteArray
        if (includeModules) {
            val arr = JSONArray()
            bundle.modules.forEach { mod ->
                val safePath = normalizeEntryPath(mod.zipEntryPath) ?: return@forEach
                val fileSrc = moduleFiles[mod.zipEntryPath]
                val byteSrc = bundle.moduleZipBytes[mod.zipEntryPath]
                val hash: String
                val size: Long
                when {
                    fileSrc != null && fileSrc.exists() && fileSrc.isFile -> {
                        hash = sha256HexOfFile(fileSrc)
                        size = fileSrc.length()
                        moduleSources[safePath] = fileSrc
                    }
                    byteSrc != null -> {
                        hash = sha256Hex(byteSrc)
                        size = byteSrc.size.toLong()
                        moduleSources[safePath] = byteSrc
                    }
                    else -> return@forEach
                }
                checksums[safePath] = hash
                arr.put(
                    JSONObject().apply {
                        put("moduleId", sanitizeId(mod.moduleId))
                        put("displayName", mod.displayName)
                        put("version", mod.version)
                        put("zipEntryPath", safePath)
                        put("sha256Hex", hash)
                        put("sizeBytes", size)
                        put("isDisabled", mod.isDisabled)
                    }
                )
                moduleCount++
            }
            jsonEntries[ENTRY_MODULES_INDEX] = arr.toString().toByteArray(Charsets.UTF_8)
        }

        jsonEntries.forEach { (name, bytes) -> checksums[name] = sha256Hex(bytes) }

        val manifest = bundle.manifest.copy(
            formatVersion = BACKUP_FORMAT_VERSION,
            createdAtMs = nowMs,
            entryChecksums = checksums,
            moduleCount = moduleCount,
            settingCount = settingCount,
            profileCount = profileCount
        )
        val manifestBytes = encodeManifest(manifest).toByteArray(Charsets.UTF_8)

        outFile.parentFile?.mkdirs()
        ZipOutputStream(outFile.outputStream().buffered()).use { zos ->
            zos.putNextEntry(ZipEntry(ENTRY_MANIFEST))
            zos.write(manifestBytes)
            zos.closeEntry()

            jsonEntries.forEach { (name, bytes) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(bytes)
                zos.closeEntry()
            }

            moduleSources.forEach { (name, src) ->
                zos.putNextEntry(ZipEntry(name))
                when (src) {
                    is File -> src.inputStream().buffered().use { it.copyTo(zos) }
                    is ByteArray -> zos.write(src)
                }
                zos.closeEntry()
            }
        }
    }

    /**
     * Exports a backup archive to `Downloads/MaestroBackup/<fileName>` with MediaStore on API 29+
     * (no storage permissions needed) or direct Downloads folder on API 24–28.
     * Streams directly via a temp file to avoid OOM on large module archives.
     */
    suspend fun exportToDownloads(
        context: Context,
        bundle: BackupBundle,
        isAutoBackup: Boolean = false,
        moduleFiles: Map<String, File> = emptyMap(),
        nowMs: Long = System.currentTimeMillis()
    ): Result<BackupExportResult> = withContext(Dispatchers.IO) {
        val tempZip = File(context.cacheDir, "maestro_export_${nowMs}_${System.nanoTime()}.tmp")
        try {
            runCatching {
                writeBackupZipToFile(
                    bundle = bundle.copy(manifest = bundle.manifest.copy(isAutoBackup = isAutoBackup)),
                    outFile = tempZip,
                    moduleFiles = moduleFiles,
                    nowMs = nowMs
                )
                val stamp = SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.US).format(Date(nowMs))
                val fileName = if (isAutoBackup) {
                    "$AUTO_BACKUP_PREFIX$stamp$BACKUP_EXTENSION"
                } else {
                    "${bundle.manifest.scope.filePrefix}-$stamp$BACKUP_EXTENSION"
                }
                val zipSize = tempZip.length()

                if (isAutoBackup) {
                    val (localAuto, _) = writeAutoBackupFileAndPrune(autoBackupDir(context), tempZip, fileName, MAX_AUTO_BACKUPS)
                    // Best-effort mirror to Downloads/MaestroBackup and prune old public auto-backups
                    val mirrorLocation = writeFileToPublicDownloads(context, fileName, tempZip).getOrNull()
                    if (mirrorLocation != null) {
                        prunePublicDownloadsAutoBackups(context, MAX_AUTO_BACKUPS)
                    }
                    return@runCatching BackupExportResult(
                        scope = bundle.manifest.scope,
                        fileName = localAuto.name,
                        locationDisplay = mirrorLocation ?: "Downloads/$DOWNLOADS_SUBFOLDER/${localAuto.name}",
                        sizeBytes = zipSize,
                        moduleCount = bundle.modules.size,
                        settingCount = countSettingsInBundle(bundle),
                        profileCount = countGameBoosterProfiles(bundle.gameBoosterProfilesJson),
                        createdAtMs = nowMs,
                        isAutoBackup = true,
                        warning = if (mirrorLocation == null) "Saved auto-backup in app storage (Downloads mirror unavailable)." else null
                    )
                }

                val saved = writeFileToPublicDownloads(context, fileName, tempZip)
                val (location, warning) = saved.fold(
                    onSuccess = { it to null },
                    onFailure = {
                        val fallbackDir = MaestroStorage.resolveWritableDir(context, MaestroStorage.SUB_BACKUPS)
                        val dst = File(fallbackDir.dir, fileName)
                        tempZip.copyTo(dst, overwrite = true)
                        dst.absolutePath to "Downloads/$DOWNLOADS_SUBFOLDER unavailable; saved to ${dst.absolutePath}."
                    }
                )
                BackupExportResult(
                    scope = bundle.manifest.scope,
                    fileName = fileName,
                    locationDisplay = location,
                    sizeBytes = zipSize,
                    moduleCount = bundle.modules.size,
                    settingCount = countSettingsInBundle(bundle),
                    profileCount = countGameBoosterProfiles(bundle.gameBoosterProfilesJson),
                    createdAtMs = nowMs,
                    isAutoBackup = false,
                    warning = warning
                )
            }
        } finally {
            runCatching { tempZip.delete() }
        }
    }

    private fun writeAutoBackupFileAndPrune(
        targetDir: File,
        sourceZip: File,
        fileName: String,
        maxKeep: Int = MAX_AUTO_BACKUPS
    ): Pair<File, Int> {
        targetDir.mkdirs()
        val outFile = File(targetDir, fileName)
        val tmp = File(targetDir, "$fileName.tmp")
        sourceZip.copyTo(tmp, overwrite = true)
        if (!tmp.renameTo(outFile)) {
            sourceZip.copyTo(outFile, overwrite = true)
            tmp.delete()
        }
        val remaining = pruneOldAutoBackups(targetDir, maxKeep)
        return outFile to remaining
    }

    private fun writeFileToPublicDownloads(context: Context, fileName: String, sourceFile: File): Result<String> = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val relPath = "${Environment.DIRECTORY_DOWNLOADS}/$DOWNLOADS_SUBFOLDER"
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "application/zip")
                put(MediaStore.Downloads.RELATIVE_PATH, relPath)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("MediaStore could not create file in Downloads/$DOWNLOADS_SUBFOLDER")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    sourceFile.inputStream().buffered().use { it.copyTo(out) }
                } ?: error("Could not open output stream for $uri")
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } catch (e: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw e
            }
            "Downloads/$DOWNLOADS_SUBFOLDER/$fileName"
        } else {
            @Suppress("DEPRECATION")
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), DOWNLOADS_SUBFOLDER)
            if (!dir.exists() && !dir.mkdirs()) {
                error("Could not create Downloads/$DOWNLOADS_SUBFOLDER")
            }
            val outFile = File(dir, fileName)
            sourceFile.copyTo(outFile, overwrite = true)
            "Downloads/$DOWNLOADS_SUBFOLDER/$fileName"
        }
    }

    private fun prunePublicDownloadsAutoBackups(context: Context, maxKeep: Int = MAX_AUTO_BACKUPS) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val projection = arrayOf(
                    MediaStore.Downloads._ID,
                    MediaStore.Downloads.DISPLAY_NAME,
                    MediaStore.Downloads.RELATIVE_PATH
                )
                val selection = "${MediaStore.Downloads.DISPLAY_NAME} LIKE ? AND ${MediaStore.Downloads.RELATIVE_PATH} LIKE ?"
                val args = arrayOf("$AUTO_BACKUP_PREFIX%$BACKUP_EXTENSION", "%${Environment.DIRECTORY_DOWNLOADS}/$DOWNLOADS_SUBFOLDER%")
                val items = mutableListOf<Pair<Long, String>>()
                resolver.query(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    projection,
                    selection,
                    args,
                    "${MediaStore.Downloads.DISPLAY_NAME} DESC"
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndexOrThrow(MediaStore.Downloads._ID)
                    val nameIdx = cursor.getColumnIndexOrThrow(MediaStore.Downloads.DISPLAY_NAME)
                    while (cursor.moveToNext()) {
                        items.add(cursor.getLong(idIdx) to cursor.getString(nameIdx).orEmpty())
                    }
                }
                items.sortedByDescending { it.second }.drop(maxKeep).forEach { (id, _) ->
                    val uri = Uri.withAppendedPath(MediaStore.Downloads.EXTERNAL_CONTENT_URI, id.toString())
                    runCatching { resolver.delete(uri, null, null) }
                }
            } else {
                @Suppress("DEPRECATION")
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), DOWNLOADS_SUBFOLDER)
                pruneOldAutoBackups(dir, maxKeep)
            }
        }
    }

    fun formatTimestamp(ms: Long): String {
        if (ms <= 0L) return "Never"
        return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(ms))
    }

    fun formatSize(bytes: Long): String = when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
    }

    fun countGameBoosterProfiles(profilesJson: String?): Int {
        if (profilesJson.isNullOrBlank()) return 0
        return runCatching {
            val trimmed = profilesJson.trim()
            if (trimmed.startsWith("[")) JSONArray(trimmed).length()
            else if (trimmed.startsWith("{")) JSONObject(trimmed).length()
            else 0
        }.getOrDefault(0)
    }

    fun countSettingsInBundle(bundle: BackupBundle): Int {
        var n = 0
        if (bundle.settings != null) n += 10
        if (bundle.checklist != null) n += 2
        if (bundle.suPolicies != null) n += 1
        if (bundle.fileManagerPrefs != null) n += 1
        if (bundle.secretLab != null) n += 1
        return n
    }

    fun isSevenDayReminderDue(lastManualExportMs: Long, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (lastManualExportMs <= 0L) return true
        return (nowMs - lastManualExportMs) >= SEVEN_DAYS_MS
    }

    fun buildRestoreVerificationReport(
        sourceName: String,
        expected: BackupBundle,
        actualSettings: BackupSettingsPayload?,
        actualChecklist: BackupChecklistPayload?,
        actualSuPoliciesCount: Int?,
        actualFileManager: BackupFileManagerPayload?,
        actualSecretLab: BackupSecretLabPayload?,
        actualGbProfilesJson: String?,
        moduleItems: List<RestoreCheckItem>
    ): BackupRestoreResult {
        val items = mutableListOf<RestoreCheckItem>()
        var restoredSettings = 0
        var restoredProfiles = 0
        var restoredModules = 0

        expected.settings?.let { exp ->
            val act = actualSettings
            fun check(name: String, e: String, a: String?) {
                val ok = a == e
                if (ok) restoredSettings++
                items.add(
                    RestoreCheckItem(
                        category = "Settings",
                        name = name,
                        expected = e,
                        actual = a ?: "missing",
                        status = if (ok) RestoreItemStatus.VERIFIED else RestoreItemStatus.FAILED,
                        reason = if (ok) null else "Restored value did not match backup"
                    )
                )
            }
            check("Design Mode", exp.designModeId, act?.designModeId)
            check("Theme Polarity", exp.darkPrefId, act?.darkPrefId)
            check("Root Engine", exp.selectedEngineId, act?.selectedEngineId)
            check("BIOS Palette", exp.biosPaletteModeId, act?.biosPaletteModeId)
            check("BIOS Scanlines", exp.biosScanlinesEnabled.toString(), act?.biosScanlinesEnabled?.toString())
            check("Setup Completed", exp.setupDone.toString(), act?.setupDone?.toString())
            check("User Persona", exp.userRoleId, act?.userRoleId)
            check("Legacy SU", exp.legacySuEnabled.toString(), act?.legacySuEnabled?.toString())
            check("API Cap Override", exp.apiCapOverride.toString(), act?.apiCapOverride?.toString())
            check("GitHub Repo", exp.maestroGithubRepo, act?.maestroGithubRepo)
        }

        expected.checklist?.let { exp ->
            val act = actualChecklist
            val stepsOk = act?.completedStepIds == exp.completedStepIds
            val cmdsOk = act?.bookmarkedCommandIds == exp.bookmarkedCommandIds
            if (stepsOk) restoredSettings++
            if (cmdsOk) restoredSettings++
            items.add(
                RestoreCheckItem(
                    category = "Checklist",
                    name = "Completed Guide Steps",
                    expected = "${exp.completedStepIds.size} steps",
                    actual = "${act?.completedStepIds?.size ?: 0} steps",
                    status = if (stepsOk) RestoreItemStatus.VERIFIED else RestoreItemStatus.FAILED,
                    reason = if (stepsOk) null else "Checklist step set mismatch"
                )
            )
            items.add(
                RestoreCheckItem(
                    category = "Checklist",
                    name = "Bookmarked Commands",
                    expected = "${exp.bookmarkedCommandIds.size} bookmarks",
                    actual = "${act?.bookmarkedCommandIds?.size ?: 0} bookmarks",
                    status = if (cmdsOk) RestoreItemStatus.VERIFIED else RestoreItemStatus.FAILED,
                    reason = if (cmdsOk) null else "Bookmarked command set mismatch"
                )
            )
        }

        expected.suPolicies?.let { exp ->
            val ok = actualSuPoliciesCount != null && actualSuPoliciesCount == exp.size
            if (ok) restoredSettings++
            items.add(
                RestoreCheckItem(
                    category = "SU Policy",
                    name = "Allow/Deny Rules",
                    expected = "${exp.size} rules",
                    actual = "${actualSuPoliciesCount ?: 0} rules",
                    status = if (ok) RestoreItemStatus.VERIFIED else RestoreItemStatus.FAILED,
                    reason = if (ok) null else "Policy count mismatch"
                )
            )
        }

        expected.fileManagerPrefs?.let { exp ->
            val act = actualFileManager
            val ok = act != null &&
                act.showHidden == exp.showHidden &&
                act.sortMode == exp.sortMode &&
                act.encryptionWarningSeen == exp.encryptionWarningSeen
            if (ok) restoredSettings++
            items.add(
                RestoreCheckItem(
                    category = "File Manager",
                    name = "Tabs & Preferences",
                    expected = "hidden=${exp.showHidden}, sort=${exp.sortMode}",
                    actual = if (act != null) "hidden=${act.showHidden}, sort=${act.sortMode}" else "missing",
                    status = if (ok) RestoreItemStatus.VERIFIED else RestoreItemStatus.FAILED,
                    reason = if (ok) null else "File Manager preferences did not match"
                )
            )
        }

        expected.secretLab?.let { exp ->
            val act = actualSecretLab
            val ok = act != null && act.devFlagUnlocked == exp.devFlagUnlocked
            if (ok) restoredSettings++
            items.add(
                RestoreCheckItem(
                    category = "Secret Lab",
                    name = "Lab Flags",
                    expected = "dev=${exp.devFlagUnlocked}",
                    actual = if (act != null) "dev=${act.devFlagUnlocked}" else "missing",
                    status = if (ok) RestoreItemStatus.VERIFIED else RestoreItemStatus.FAILED,
                    reason = if (ok) null else "Secret Lab state mismatch"
                )
            )
        }

        if (expected.gameBoosterProfilesJson != null) {
            val expectedCount = countGameBoosterProfiles(expected.gameBoosterProfilesJson)
            val actualCount = countGameBoosterProfiles(actualGbProfilesJson)
            val ok = actualGbProfilesJson == expected.gameBoosterProfilesJson ||
                (expectedCount == 0 && actualGbProfilesJson.isNullOrBlank())
            if (ok) restoredProfiles = expectedCount
            items.add(
                RestoreCheckItem(
                    category = "Game Booster",
                    name = "Saved Game Profiles",
                    expected = "$expectedCount profiles",
                    actual = "$actualCount profiles",
                    status = if (ok) RestoreItemStatus.VERIFIED else RestoreItemStatus.FAILED,
                    reason = if (ok) null else "Game Booster profiles mismatch"
                )
            )
        }

        moduleItems.forEach { mi ->
            if (mi.status == RestoreItemStatus.VERIFIED) restoredModules++
            items.add(mi)
        }

        val failedCount = items.count { it.status == RestoreItemStatus.FAILED }
        return BackupRestoreResult(
            success = failedCount == 0,
            sourceName = sourceName,
            scope = expected.manifest.scope,
            restoredModules = restoredModules,
            restoredSettings = restoredSettings,
            restoredProfiles = restoredProfiles,
            failedCount = failedCount,
            items = items
        )
    }

    // --- JSON helpers ---

    internal fun encodeManifest(m: BackupManifest): String = JSONObject().apply {
        put("formatVersion", m.formatVersion)
        put("appVersion", m.appVersion)
        put("scope", m.scope.id)
        put("createdAtMs", m.createdAtMs)
        put("isAutoBackup", m.isAutoBackup)
        put("moduleCount", m.moduleCount)
        put("settingCount", m.settingCount)
        put("profileCount", m.profileCount)
        put("entryChecksums", JSONObject().apply {
            m.entryChecksums.forEach { (k, v) -> put(k, v) }
        })
    }.toString()

    internal fun decodeManifest(raw: String): BackupManifest {
        val o = JSONObject(raw)
        val checksObj = o.optJSONObject("entryChecksums") ?: JSONObject()
        val checks = linkedMapOf<String, String>()
        val keys = checksObj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            checks[k] = checksObj.getString(k)
        }
        return BackupManifest(
            formatVersion = o.getInt("formatVersion"),
            appVersion = o.optString("appVersion", "1.3.9.2"),
            scope = BackupScope.fromId(o.optString("scope")),
            createdAtMs = o.optLong("createdAtMs", 0L),
            isAutoBackup = o.optBoolean("isAutoBackup", false),
            entryChecksums = checks,
            moduleCount = o.optInt("moduleCount", 0),
            settingCount = o.optInt("settingCount", 0),
            profileCount = o.optInt("profileCount", 0)
        )
    }

    private fun encodeSettings(s: BackupSettingsPayload): String = JSONObject().apply {
        put("designModeId", s.designModeId)
        put("darkPrefId", s.darkPrefId)
        put("selectedEngineId", s.selectedEngineId)
        put("biosPaletteModeId", s.biosPaletteModeId)
        put("biosScanlinesEnabled", s.biosScanlinesEnabled)
        put("setupDone", s.setupDone)
        put("userRoleId", s.userRoleId)
        put("legacySuEnabled", s.legacySuEnabled)
        put("apiCapOverride", s.apiCapOverride)
        put("maestroGithubRepo", s.maestroGithubRepo)
    }.toString()

    private fun decodeSettings(raw: String): BackupSettingsPayload {
        val o = JSONObject(raw)
        return BackupSettingsPayload(
            designModeId = o.optString("designModeId", "material3"),
            darkPrefId = o.optString("darkPrefId", "dark"),
            selectedEngineId = o.optString("selectedEngineId", "magisk"),
            biosPaletteModeId = o.optString("biosPaletteModeId", "classic_blue"),
            biosScanlinesEnabled = o.optBoolean("biosScanlinesEnabled", true),
            setupDone = o.optBoolean("setupDone", true),
            userRoleId = o.optString("userRoleId", "experienced"),
            legacySuEnabled = o.optBoolean("legacySuEnabled", false),
            apiCapOverride = o.optInt("apiCapOverride", 0),
            maestroGithubRepo = o.optString("maestroGithubRepo", "")
        )
    }

    private fun encodeChecklist(c: BackupChecklistPayload): String = JSONObject().apply {
        put("completedStepIds", JSONArray(c.completedStepIds.sorted()))
        put("bookmarkedCommandIds", JSONArray(c.bookmarkedCommandIds.sorted()))
    }.toString()

    private fun decodeChecklist(raw: String): BackupChecklistPayload {
        val o = JSONObject(raw)
        fun readSet(key: String): Set<String> {
            val arr = o.optJSONArray(key) ?: return emptySet()
            val out = linkedSetOf<String>()
            for (i in 0 until arr.length()) out.add(arr.getString(i))
            return out
        }
        return BackupChecklistPayload(
            completedStepIds = readSet("completedStepIds"),
            bookmarkedCommandIds = readSet("bookmarkedCommandIds")
        )
    }

    fun encodeSuPolicies(list: List<BackupSuPolicyEntry>): String {
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(JSONObject().apply {
                put("uid", p.uid)
                put("packageName", p.packageName)
                put("appName", p.appName)
                put("decisionId", p.decisionId)
                put("rememberForever", p.rememberForever)
                put("lastUpdatedMs", p.lastUpdatedMs)
            })
        }
        return arr.toString()
    }

    fun decodeSuPolicies(raw: String): List<BackupSuPolicyEntry> {
        if (raw.isBlank()) return emptyList()
        val arr = JSONArray(raw)
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            BackupSuPolicyEntry(
                uid = o.getInt("uid"),
                packageName = o.optString("packageName", ""),
                appName = o.optString("appName", ""),
                decisionId = o.optString("decisionId", "ask"),
                rememberForever = o.optBoolean("rememberForever", false),
                lastUpdatedMs = o.optLong("lastUpdatedMs", 0L)
            )
        }
    }

    fun encodeFileManagerPrefs(p: BackupFileManagerPayload): String = JSONObject().apply {
        put("homePath", p.homePath)
        put("tabPaths", JSONArray(p.tabPaths))
        put("activeTabIndex", p.activeTabIndex)
        put("showHidden", p.showHidden)
        put("sortMode", p.sortMode)
        put("preferredBackend", p.preferredBackend)
        put("encryptionWarningSeen", p.encryptionWarningSeen)
    }.toString()

    fun decodeFileManagerPrefs(raw: String): BackupFileManagerPayload {
        if (raw.isBlank()) return BackupFileManagerPayload()
        val o = JSONObject(raw)
        val tabs = mutableListOf<String>()
        val arr = o.optJSONArray("tabPaths")
        if (arr != null) {
            for (i in 0 until arr.length()) tabs.add(arr.getString(i))
        }
        return BackupFileManagerPayload(
            homePath = o.optString("homePath", ""),
            tabPaths = tabs,
            activeTabIndex = o.optInt("activeTabIndex", 0),
            showHidden = o.optBoolean("showHidden", false),
            sortMode = o.optString("sortMode", "NAME"),
            preferredBackend = o.optString("preferredBackend", "AUTO"),
            encryptionWarningSeen = o.optBoolean("encryptionWarningSeen", false)
        )
    }

    private fun encodeSecretLab(s: BackupSecretLabPayload): String = JSONObject().apply {
        put("devFlagUnlocked", s.devFlagUnlocked)
        put("biosPaletteModeId", s.biosPaletteModeId)
        put("biosScanlinesEnabled", s.biosScanlinesEnabled)
    }.toString()

    private fun decodeSecretLab(raw: String): BackupSecretLabPayload {
        val o = JSONObject(raw)
        return BackupSecretLabPayload(
            devFlagUnlocked = o.optBoolean("devFlagUnlocked", false),
            biosPaletteModeId = o.optString("biosPaletteModeId", "classic_blue"),
            biosScanlinesEnabled = o.optBoolean("biosScanlinesEnabled", true)
        )
    }

    // --- Security & IO helpers ---

    internal fun normalizeEntryPath(raw: String): String? {
        val norm = raw.replace('\\', '/').trim()
        if (norm.isEmpty() || norm.startsWith("/") || norm.contains('\u0000')) return null
        val parts = norm.split('/')
        if (parts.any { it == ".." || it == "." || it.isEmpty() }) return null
        return parts.joinToString("/")
    }

    private fun sanitizeId(raw: String): String =
        raw.replace(Regex("[^A-Za-z0-9._-]"), "_").trim('_').ifBlank { "module" }

    private fun readBounded(input: InputStream, maxBytes: Long, entryName: String): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            total += n
            if (total > maxBytes) {
                error("Backup entry '$entryName' exceeds allowed size limit.")
            }
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it) }

    fun sha256HexOfFile(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}
