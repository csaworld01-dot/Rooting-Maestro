package com.example.data.repository

import android.content.Context
import android.net.Uri
import com.example.data.model.BackupIntegrityReport
import com.example.data.model.BackupScope
import com.example.data.model.IntegrityVerdict
import com.example.data.model.ModulePackageInspectionReport
import com.example.data.model.ModuleStaticFinding
import com.example.data.model.StaticFindingSeverity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.ZipInputStream

/**
 * Secret Lab 9: Backup Integrity Verifier.
 * Pure read-only verification of `.maestro-backup.zip` archives.
 * Never overwrites, deletes, or modifies the original backup file.
 */
object BackupIntegrityVerifierEngine {

    private const val MAX_ARCHIVE_BYTES = 128L * 1024L * 1024L
    private const val MAX_ENTRIES = 512
    private const val MAX_JSON_BYTES = 4 * 1024 * 1024

    suspend fun verifyUri(context: Context, uri: Uri, fileName: String): BackupIntegrityReport =
        withContext(Dispatchers.IO) {
            val bytes = runCatching {
                context.contentResolver.openInputStream(uri)?.use { readBounded(it, MAX_ARCHIVE_BYTES) }
            }.getOrNull()
            if (bytes == null) {
                return@withContext BackupIntegrityReport(
                    fileName = fileName,
                    fileSizeBytes = 0L,
                    verdict = IntegrityVerdict.INVALID,
                    entryCount = 0,
                    scopeLabel = null,
                    appVersion = null,
                    createdAtMs = null,
                    sha256Hex = "",
                    verifiedEntries = emptyList(),
                    missingEntries = emptyList(),
                    malformedEntries = emptyList(),
                    warnings = emptyList(),
                    errorSummary = "Unable to open selected backup archive for reading."
                )
            }
            verifyBytes(bytes, fileName)
        }

    fun verifyBytes(bytes: ByteArray, fileName: String): BackupIntegrityReport {
        val sha256 = sha256Hex(bytes)
        if (bytes.isEmpty()) {
            return BackupIntegrityReport(
                fileName, 0L, IntegrityVerdict.INVALID, 0, null, null, null, sha256,
                emptyList(), listOf(SurviveUninstallBackupEngine.ENTRY_MANIFEST), emptyList(), emptyList(),
                "Archive file is empty (0 bytes)."
            )
        }

        val entryNames = mutableSetOf<String>()
        val jsonContents = mutableMapOf<String, String>()
        val malformed = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        var entryCount = 0
        var zipError: String? = null

        runCatching {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    entryCount++
                    if (entryCount > MAX_ENTRIES) {
                        zipError = "Archive exceeds safe entry limit ($MAX_ENTRIES entries)."
                        break
                    }
                    val name = entry.name
                    if (name.contains("..") || name.startsWith("/") || name.contains("\\") || name.contains('\u0000')) {
                        malformed += "$name (unsafe path / Zip-Slip pattern)"
                        zis.closeEntry()
                        continue
                    }
                    entryNames += name
                    if (!entry.isDirectory && name.endsWith(".json")) {
                        val contentBytes = readBoundedOrNull(zis, MAX_JSON_BYTES.toLong())
                        if (contentBytes == null) {
                            malformed += "$name (JSON entry exceeds 4 MB limit)"
                        } else {
                            jsonContents[name] = contentBytes.toString(Charsets.UTF_8)
                        }
                    }
                    zis.closeEntry()
                }
            }
        }.onFailure { err ->
            zipError = "Corrupt or unreadable ZIP stream: ${err.message ?: err.javaClass.simpleName}"
        }

        if (entryCount == 0 && zipError == null) {
            zipError = "File is not a valid ZIP archive or contains 0 entries."
        }

        val manifestJson = jsonContents[SurviveUninstallBackupEngine.ENTRY_MANIFEST]
        var scopeLabel: String? = null
        var appVersion: String? = null
        var createdAtMs: Long? = null
        var parsedScope: BackupScope? = null
        val missing = mutableListOf<String>()
        val verified = mutableListOf<String>()

        if (manifestJson == null) {
            missing += SurviveUninstallBackupEngine.ENTRY_MANIFEST
        } else {
            runCatching {
                val obj = JSONObject(manifestJson)
                if (!obj.has("formatVersion")) {
                    malformed += "manifest.json (missing formatVersion)"
                }
                val rawScope = obj.optString("scope", "")
                parsedScope = BackupScope.fromId(rawScope)
                scopeLabel = parsedScope?.label
                appVersion = obj.optString("appVersion").takeIf { it.isNotBlank() }
                createdAtMs = obj.optLong("createdAtMs", 0L).takeIf { it > 0L }
                verified += SurviveUninstallBackupEngine.ENTRY_MANIFEST
            }.onFailure {
                malformed += "manifest.json (invalid JSON)"
            }
        }

        val expectedEntries = when (parsedScope) {
            BackupScope.ALL -> listOf(
                SurviveUninstallBackupEngine.ENTRY_SETTINGS,
                SurviveUninstallBackupEngine.ENTRY_CHECKLIST,
                SurviveUninstallBackupEngine.ENTRY_SU_POLICIES,
                SurviveUninstallBackupEngine.ENTRY_GAME_BOOSTER,
                SurviveUninstallBackupEngine.ENTRY_FILE_MANAGER,
                SurviveUninstallBackupEngine.ENTRY_SECRET_LAB
            )
            BackupScope.SETTINGS -> listOf(SurviveUninstallBackupEngine.ENTRY_SETTINGS)
            BackupScope.GAME_BOOSTER -> listOf(SurviveUninstallBackupEngine.ENTRY_GAME_BOOSTER)
            BackupScope.MODULES -> listOf(SurviveUninstallBackupEngine.ENTRY_MODULES_INDEX)
            null -> emptyList()
        }

        for (req in expectedEntries) {
            if (req !in entryNames) {
                missing += req
            }
        }

        // Validate every JSON payload present
        jsonContents.forEach { (name, raw) ->
            if (name == SurviveUninstallBackupEngine.ENTRY_MANIFEST) return@forEach
            val ok = runCatching {
                val trimmed = raw.trim()
                if (trimmed.startsWith("[")) org.json.JSONArray(trimmed) else JSONObject(trimmed)
            }.isSuccess
            if (ok) verified += name else malformed += "$name (malformed JSON)"
        }

        if (parsedScope == BackupScope.ALL && SurviveUninstallBackupEngine.ENTRY_MODULES_INDEX !in entryNames) {
            warnings += "No modules/index.json present (may indicate 0 archived modules)."
        }

        val verdict = when {
            zipError != null || malformed.isNotEmpty() || SurviveUninstallBackupEngine.ENTRY_MANIFEST in missing ->
                IntegrityVerdict.INVALID
            missing.isNotEmpty() || warnings.isNotEmpty() ->
                IntegrityVerdict.VALID_WITH_WARNINGS
            else ->
                IntegrityVerdict.VALID
        }

        return BackupIntegrityReport(
            fileName = fileName,
            fileSizeBytes = bytes.size.toLong(),
            verdict = verdict,
            entryCount = entryCount,
            scopeLabel = scopeLabel,
            appVersion = appVersion,
            createdAtMs = createdAtMs,
            sha256Hex = sha256,
            verifiedEntries = verified.sorted(),
            missingEntries = missing,
            malformedEntries = malformed,
            warnings = warnings,
            errorSummary = zipError
        )
    }

    private fun readBounded(stream: InputStream, maxBytes: Long): ByteArray? =
        readBoundedOrNull(stream, maxBytes)

    internal fun readBoundedOrNull(stream: InputStream, maxBytes: Long): ByteArray? {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0L
        while (true) {
            val n = stream.read(buf)
            if (n <= 0) break
            total += n
            if (total > maxBytes) return null
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    internal fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }
}

/**
 * Secret Lab 10: Module Package Inspector.
 * Static read-only analyzer for Magisk / KernelSU / APatch module ZIP archives.
 * NEVER executes scripts and NEVER installs inspected modules.
 */
object ModulePackageInspectorEngine {

    private const val MAX_MODULE_BYTES = 128L * 1024L * 1024L
    private const val MAX_SCRIPT_BYTES = 512 * 1024
    private const val MAX_ENTRIES = 1024

    private data class RiskRule(
        val regex: Regex,
        val severity: StaticFindingSeverity,
        val message: String
    )

    private val scriptRules = listOf(
        RiskRule(Regex("""\brm\s+-[rRfF]*[rR][rRfF]*\s+/(?:\s|$|\*|system|data|vendor|boot|userdata)"""), StaticFindingSeverity.CRITICAL, "Recursive deletion targeting critical root partition"),
        RiskRule(Regex("""\bdd\b.*of=/dev/block/"""), StaticFindingSeverity.CRITICAL, "Raw block-device write via dd (brick risk)"),
        RiskRule(Regex("""\b(mkfs|mke2fs|format|wipefs)\b"""), StaticFindingSeverity.CRITICAL, "Filesystem format/wipe command detected"),
        RiskRule(Regex("""(curl|wget)\b.*\|\s*(sh|bash|su)\b"""), StaticFindingSeverity.CRITICAL, "Downloads and pipes remote script straight into shell"),
        RiskRule(Regex("""base64\s+-d.*\|\s*(sh|bash)\b"""), StaticFindingSeverity.HIGH, "Obfuscated base64-decoded payload piped to shell"),
        RiskRule(Regex("""\bsetenforce\s+0\b"""), StaticFindingSeverity.HIGH, "Attempts to disable SELinux enforcement"),
        RiskRule(Regex("""/sys/(class|devices/virtual)/thermal|trip_point|thermal-engine"""), StaticFindingSeverity.HIGH, "Touches hardware thermal protection paths"),
        RiskRule(Regex("""\bchmod\s+777\b"""), StaticFindingSeverity.WARN, "Overly permissive chmod 777 detected"),
        RiskRule(Regex("""\b(resetprop|setprop)\b.*(ro\.debuggable|ro\.secure|verifiedbootstate)"""), StaticFindingSeverity.WARN, "Modifies security/verified-boot system property"),
        RiskRule(Regex("""\bpm\s+(disable|uninstall)\b"""), StaticFindingSeverity.WARN, "Disables or uninstalls installed Android packages"),
        RiskRule(Regex("""\bsu\s+-c\b"""), StaticFindingSeverity.INFO, "Invokes nested su command inside module script")
    )

    suspend fun inspectUri(context: Context, uri: Uri, fileName: String): ModulePackageInspectionReport =
        withContext(Dispatchers.IO) {
            val bytes = runCatching {
                context.contentResolver.openInputStream(uri)?.use {
                    BackupIntegrityVerifierEngine.readBoundedOrNull(it, MAX_MODULE_BYTES)
                }
            }.getOrNull() ?: return@withContext emptyErrorReport(fileName, "Unable to read selected module ZIP.")
            inspectBytes(bytes, fileName)
        }

    fun inspectBytes(bytes: ByteArray, fileName: String): ModulePackageInspectionReport {
        val sha = BackupIntegrityVerifierEngine.sha256Hex(bytes)
        if (bytes.isEmpty()) return emptyErrorReport(fileName, "Module archive is empty (0 bytes).")

        val entries = mutableListOf<String>()
        val zipWarnings = mutableListOf<String>()
        val scriptFindings = mutableListOf<ModuleStaticFinding>()
        var modulePropText: String? = null
        var hasCustomize = false
        var hasPostFsData = false
        var hasService = false
        var hasUninstall = false
        var hasZygisk = false
        var hasSystem = false
        var entryCount = 0

        runCatching {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                while (true) {
                    val e = zis.nextEntry ?: break
                    entryCount++
                    if (entryCount > MAX_ENTRIES) {
                        zipWarnings += "Archive exceeded $MAX_ENTRIES entries; inspection truncated."
                        break
                    }
                    val name = e.name
                    if (name.contains("..") || name.startsWith("/") || name.contains("\\") || name.contains('\u0000')) {
                        zipWarnings += "Unsafe ZIP entry path blocked: $name"
                        zis.closeEntry()
                        continue
                    }
                    entries += name
                    val lower = name.lowercase(Locale.US)
                    if (!e.isDirectory) {
                        when {
                            lower == "module.prop" -> {
                                modulePropText = BackupIntegrityVerifierEngine
                                    .readBoundedOrNull(zis, 64 * 1024)?.toString(Charsets.UTF_8)
                            }
                            lower == "customize.sh" -> hasCustomize = true
                            lower == "post-fs-data.sh" -> hasPostFsData = true
                            lower == "service.sh" -> hasService = true
                            lower == "uninstall.sh" -> hasUninstall = true
                            lower.startsWith("zygisk/") -> hasZygisk = true
                            lower.startsWith("system/") -> hasSystem = true
                        }
                        if (lower.endsWith(".sh") || lower.endsWith("update-binary")) {
                            val script = BackupIntegrityVerifierEngine
                                .readBoundedOrNull(zis, MAX_SCRIPT_BYTES.toLong())
                                ?.toString(Charsets.UTF_8)
                            if (script != null) {
                                scriptFindings += analyzeScriptStatic(name, script)
                            }
                        }
                    }
                    zis.closeEntry()
                }
            }
        }.onFailure { err ->
            zipWarnings += "ZIP read error: ${err.message ?: err.javaClass.simpleName}"
        }

        val lintResult = modulePropText?.let { ModulePropLinter.lint(it) }
        val props = lintResult?.parsedMap.orEmpty()
        val compatWarnings = mutableListOf<String>()
        if (modulePropText == null) {
            compatWarnings += "Missing module.prop — not recognized by Magisk / KernelSU / APatch."
        }
        if (hasZygisk) {
            compatWarnings += "Uses Zygisk native libraries — requires Zygisk/ZygiskNext enabled on target device."
        }
        if (hasSystem && !hasCustomize) {
            compatWarnings += "Contains /system overlay without customize.sh — verify partition mount compatibility."
        }
        val minMagisk = props["minMagisk"]
        if (!minMagisk.isNullOrBlank()) {
            compatWarnings += "Declares minMagisk=$minMagisk — verify installed root manager version."
        }

        val highest = when {
            zipWarnings.any { it.contains("Unsafe ZIP") } -> StaticFindingSeverity.CRITICAL
            scriptFindings.any { it.severity == StaticFindingSeverity.CRITICAL } -> StaticFindingSeverity.CRITICAL
            scriptFindings.any { it.severity == StaticFindingSeverity.HIGH } -> StaticFindingSeverity.HIGH
            scriptFindings.any { it.severity == StaticFindingSeverity.WARN } ||
                (lintResult?.errorCount ?: 0) > 0 || compatWarnings.isNotEmpty() -> StaticFindingSeverity.WARN
            else -> StaticFindingSeverity.INFO
        }

        return ModulePackageInspectionReport(
            fileName = fileName,
            fileSizeBytes = bytes.size.toLong(),
            sha256Hex = sha,
            entryCount = entryCount,
            moduleId = props["id"],
            moduleName = props["name"],
            moduleVersion = props["version"],
            moduleVersionCode = props["versionCode"],
            moduleAuthor = props["author"],
            moduleDescription = props["description"],
            minMagisk = minMagisk,
            hasModuleProp = modulePropText != null,
            hasCustomizeScript = hasCustomize,
            hasPostFsData = hasPostFsData,
            hasServiceScript = hasService,
            hasUninstallScript = hasUninstall,
            hasZygisk = hasZygisk,
            hasSystemOverlay = hasSystem,
            propErrors = lintResult?.errorCount ?: if (modulePropText == null) 1 else 0,
            propWarnings = lintResult?.warnCount ?: 0,
            zipSafetyWarnings = zipWarnings,
            compatibilityWarnings = compatWarnings,
            scriptFindings = scriptFindings.take(60),
            entriesPreview = entries.take(30),
            overallRisk = highest
        )
    }

    fun analyzeScriptStatic(entryName: String, scriptText: String): List<ModuleStaticFinding> {
        val out = mutableListOf<ModuleStaticFinding>()
        scriptText.lineSequence().forEachIndexed { idx, line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) return@forEachIndexed
            for (rule in scriptRules) {
                if (rule.regex.containsMatchIn(trimmed)) {
                    out += ModuleStaticFinding(
                        entryName = entryName,
                        lineNumber = idx + 1,
                        severity = rule.severity,
                        rule = rule.message,
                        snippet = trimmed.take(120)
                    )
                }
            }
        }
        return out
    }

    private fun emptyErrorReport(fileName: String, err: String) = ModulePackageInspectionReport(
        fileName = fileName,
        fileSizeBytes = 0L,
        sha256Hex = "",
        entryCount = 0,
        moduleId = null,
        moduleName = null,
        moduleVersion = null,
        moduleVersionCode = null,
        moduleAuthor = null,
        moduleDescription = null,
        minMagisk = null,
        hasModuleProp = false,
        hasCustomizeScript = false,
        hasPostFsData = false,
        hasServiceScript = false,
        hasUninstallScript = false,
        hasZygisk = false,
        hasSystemOverlay = false,
        propErrors = 1,
        propWarnings = 0,
        zipSafetyWarnings = listOf(err),
        compatibilityWarnings = emptyList(),
        scriptFindings = emptyList(),
        entriesPreview = emptyList(),
        overallRisk = StaticFindingSeverity.CRITICAL
    )
}
