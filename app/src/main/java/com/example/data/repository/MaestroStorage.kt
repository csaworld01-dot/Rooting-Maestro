package com.example.data.repository

import android.content.Context
import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class ResolvedStorageDir(
    val dir: File,
    val usedFallback: Boolean,
    val warning: String? = null
)

data class StorageMigrationResult(
    val movedCount: Int = 0,
    val failedCount: Int = 0,
    val targetRoot: String = MaestroStorage.BASE_DIR,
    val usedFallback: Boolean = false,
    val warning: String? = null,
    val shouldMarkComplete: Boolean = true
) {
    val toastMessage: String?
        get() = if (movedCount > 0 && !usedFallback) {
            "Migrated Maestro files to Android/media"
        } else {
            null
        }
}

/**
 * Centralized external storage manager for Rooting Maestro v1.3.9.3.
 *
 * All external output goes to:
 * `/storage/emulated/0/Android/media/com.aistudio.rootingmaestro.xkmvqp/`
 *   ├── backups/
 *   ├── exports/
 *   ├── logs/
 *   ├── snapshots/
 *   ├── maestro-su/
 *   └── downloads/
 *
 * Avoids `/Android/data/` (blocked by Scoped Storage on Android 11+) while staying visible
 * in system file managers (e.g. Realme My Files) and Local mode without Shizuku.
 */
object MaestroStorage {

    const val BASE_DIR = "/storage/emulated/0/Android/media/com.aistudio.rootingmaestro.xkmvqp"
    const val LEGACY_ROOT_DIR = "/storage/emulated/0/RootingMaestro"
    const val LEGACY_SDCARD_ROOT_DIR = "/sdcard/RootingMaestro"
    const val LEGACY_BACKUPS_DIR = "/storage/emulated/0/MaestroBackups"
    const val LEGACY_SDCARD_BACKUPS_DIR = "/sdcard/MaestroBackups"

    const val SUB_BACKUPS = "backups"
    const val SUB_EXPORTS = "exports"
    const val SUB_LOGS = "logs"
    const val SUB_SNAPSHOTS = "snapshots"
    const val SUB_MAESTRO_SU = "maestro-su"
    const val SUB_DOWNLOADS = "downloads"

    const val BACKUPS_DIR = "$BASE_DIR/$SUB_BACKUPS"
    const val EXPORTS_DIR = "$BASE_DIR/$SUB_EXPORTS"
    const val LOGS_DIR = "$BASE_DIR/$SUB_LOGS"
    const val SNAPSHOTS_DIR = "$BASE_DIR/$SUB_SNAPSHOTS"
    const val MAESTRO_SU_DIR = "$BASE_DIR/$SUB_MAESTRO_SU"
    const val DOWNLOADS_DIR = "$BASE_DIR/$SUB_DOWNLOADS"

    val ALL_SUBDIRS = listOf(
        SUB_BACKUPS,
        SUB_EXPORTS,
        SUB_LOGS,
        SUB_SNAPSHOTS,
        SUB_MAESTRO_SU,
        SUB_DOWNLOADS
    )

    internal val LEGACY_BACKUP_DIRS = listOf(
        "$LEGACY_ROOT_DIR/$SUB_BACKUPS",
        "$LEGACY_SDCARD_ROOT_DIR/$SUB_BACKUPS",
        LEGACY_BACKUPS_DIR,
        LEGACY_SDCARD_BACKUPS_DIR
    )

    /**
     * Maps a legacy relative path (inside `RootingMaestro/` or `Android/data/.../files/`)
     * into the corresponding subfolder under `Android/media/com.aistudio.rootingmaestro.xkmvqp/`.
     */
    internal fun resolveTargetSubdirForLegacyPath(
        relativePath: String,
        defaultSubdir: String = SUB_EXPORTS
    ): String {
        val clean = relativePath.trim().trimStart('/').replace('\\', '/')
        val firstSeg = clean.substringBefore('/').lowercase()
        return when (firstSeg) {
            SUB_BACKUPS, "backup" -> SUB_BACKUPS
            SUB_EXPORTS, "export" -> SUB_EXPORTS
            SUB_LOGS, "log" -> SUB_LOGS
            SUB_SNAPSHOTS, "snapshot" -> SUB_SNAPSHOTS
            SUB_MAESTRO_SU, "maestro_su" -> SUB_MAESTRO_SU
            SUB_DOWNLOADS, "download" -> SUB_DOWNLOADS
            else -> defaultSubdir
        }
    }

    internal fun defaultHomePath(context: Context): String {
        val newBase = File(BASE_DIR)
        if (newBase.exists() && newBase.canRead()) {
            return BASE_DIR
        }
        if (ensureSubdirs(newBase)) {
            return BASE_DIR
        }
        val legacyBase = File(LEGACY_ROOT_DIR)
        if (legacyBase.exists() && legacyBase.canRead()) {
            return LEGACY_ROOT_DIR
        }
        return runCatching { Environment.getExternalStorageDirectory().absolutePath }
            .getOrDefault("/storage/emulated/0")
    }

    fun probeWritable(dir: File): Boolean = runCatching {
        if (!dir.exists() && !dir.mkdirs()) return@runCatching false
        if (!dir.isDirectory) return@runCatching false
        val probe = File(dir, ".maestro_write_probe_${System.nanoTime()}")
        probe.writeText("ok", Charsets.UTF_8)
        val ok = probe.exists()
        probe.delete()
        ok
    }.getOrDefault(false)

    private fun ensureSubdirs(base: File): Boolean = runCatching {
        if (!base.exists() && !base.mkdirs()) return@runCatching false
        if (!probeWritable(base)) return@runCatching false
        ALL_SUBDIRS.forEach { sub ->
            File(base, sub).mkdirs()
        }
        true
    }.getOrDefault(false)

    /**
     * Resolves a writable output folder under `Android/media/com.aistudio.rootingmaestro.xkmvqp/<subDir>`,
     * falling back gracefully to legacy `/storage/emulated/0/RootingMaestro/<subDir>` and then
     * app storage with a user-visible warning if Android/media is not writable.
     */
    fun resolveWritableDir(context: Context, subDir: String): ResolvedStorageDir {
        val primaryBase = File(BASE_DIR)
        ensureSubdirs(primaryBase)
        val primaryDir = File(primaryBase, subDir)
        if (probeWritable(primaryDir)) {
            return ResolvedStorageDir(dir = primaryDir, usedFallback = false, warning = null)
        }

        val legacyDir = File(LEGACY_ROOT_DIR, subDir)
        if (probeWritable(legacyDir)) {
            return ResolvedStorageDir(
                dir = legacyDir,
                usedFallback = true,
                warning = "Android/media/com.aistudio.rootingmaestro.xkmvqp is not writable; fell back to ${legacyDir.absolutePath}."
            )
        }

        val extFallbackBase = context.getExternalFilesDir(null)
        if (extFallbackBase != null) {
            val extFallbackDir = File(extFallbackBase, subDir)
            if (probeWritable(extFallbackDir)) {
                return ResolvedStorageDir(
                    dir = extFallbackDir,
                    usedFallback = true,
                    warning = "Android/media/com.aistudio.rootingmaestro.xkmvqp is not writable; fell back to ${extFallbackDir.absolutePath}."
                )
            }
        }

        val internalDir = File(context.filesDir, subDir).apply { mkdirs() }
        return ResolvedStorageDir(
            dir = internalDir,
            usedFallback = true,
            warning = "External storage is not writable; fell back to app storage (${internalDir.absolutePath})."
        )
    }

    /**
     * Ensures `/storage/emulated/0/Android/media/com.aistudio.rootingmaestro.xkmvqp/<subDir>` exists via
     * Root or Shizuku shell when Local writes are blocked by Scoped Storage.
     */
    fun writeTextWithPrivilegedFallback(
        context: Context,
        subDir: String,
        fileName: String,
        content: String,
        suPath: String?,
        shizukuReady: Boolean = false
    ): Result<Pair<String, String?>> {
        val safeName = fileName.replace(Regex("[/\\\\]"), "_").ifBlank { "export.txt" }
        val primaryBase = File(BASE_DIR)
        ensureSubdirs(primaryBase)
        val primaryDir = File(primaryBase, subDir)
        if (probeWritable(primaryDir)) {
            val dst = File(primaryDir, safeName)
            return runCatching {
                dst.writeText(content, Charsets.UTF_8)
                dst.absolutePath to null
            }
        }

        val targetPath = "$BASE_DIR/$subDir/$safeName"
        val script = buildString {
            appendLine("mkdir -p ${shellSingleQuote("$BASE_DIR/$subDir")} && {")
            appendLine(FileManagerEngine.buildWriteTextScript(targetPath, content))
            appendLine("} && chmod 644 ${shellSingleQuote(targetPath)}")
        }
        if (!suPath.isNullOrBlank()) {
            val out = runSuScriptCompat(suPath, script, timeoutSec = 15L)
            if (out.exitCode == 0) {
                return Result.success(targetPath to null)
            }
        }
        if (shizukuReady) {
            val out = ShizukuShellManager.runShizukuCommandSync(script, timeoutSec = 15L)
            if (out.exitCode == 0) {
                return Result.success(targetPath to null)
            }
        }

        // Fall back to legacy RootingMaestro / app storage and report warning.
        val resolved = resolveWritableDir(context, subDir)
        return runCatching {
            val fallbackFile = File(resolved.dir, safeName)
            fallbackFile.writeText(content, Charsets.UTF_8)
            fallbackFile.absolutePath to resolved.warning
        }
    }

    /**
     * Stages a downloaded `maestro-su` binary copy into `Android/media/com.aistudio.rootingmaestro.xkmvqp/maestro-su/`
     * so users can inspect or reuse it outside app cache. Never executes directly from shared storage
     * (shared storage is mounted `noexec`).
     */
    fun archiveMaestroSuBinary(
        context: Context,
        fileName: String,
        bytes: ByteArray,
        suPath: String? = null,
        shizukuReady: Boolean = false
    ): String? {
        val safeName = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val primaryDir = File(MAESTRO_SU_DIR)
        if (probeWritable(primaryDir)) {
            return runCatching {
                val out = File(primaryDir, safeName)
                out.writeBytes(bytes)
                out.absolutePath
            }.getOrNull()
        }
        if (!suPath.isNullOrBlank() || shizukuReady) {
            val tmp = File(context.cacheDir, "stage_$safeName")
            return runCatching {
                tmp.writeBytes(bytes)
                val dest = "$MAESTRO_SU_DIR/$safeName"
                val cmd = "mkdir -p ${shellSingleQuote(MAESTRO_SU_DIR)} && cp ${shellSingleQuote(tmp.absolutePath)} ${shellSingleQuote(dest)} && chmod 644 ${shellSingleQuote(dest)}"
                val out = if (!suPath.isNullOrBlank()) {
                    runSuScriptCompat(suPath, cmd, timeoutSec = 15L)
                } else {
                    ShizukuShellManager.runShizukuCommandSync(cmd, timeoutSec = 15L)
                }
                if (out.exitCode == 0) dest else null
            }.getOrNull().also {
                runCatching { tmp.delete() }
            }
        }
        val fallback = resolveWritableDir(context, SUB_MAESTRO_SU)
        return runCatching {
            val out = File(fallback.dir, safeName)
            out.writeBytes(bytes)
            out.absolutePath
        }.getOrNull()
    }

    internal fun uniqueDestination(destDir: File, fileName: String): File {
        val candidate = File(destDir, fileName)
        if (!candidate.exists()) return candidate
        val dot = fileName.lastIndexOf('.')
        val stem = if (dot > 0) fileName.substring(0, dot) else fileName
        val ext = if (dot > 0) fileName.substring(dot) else ""
        var index = 1
        while (index < 10_000) {
            val next = File(destDir, "${stem}_$index$ext")
            if (!next.exists()) return next
            index++
        }
        return File(destDir, "${stem}_${System.currentTimeMillis()}$ext")
    }

    internal fun moveFileSafely(src: File, dst: File): Boolean {
        if (!src.exists() || !src.isFile) return false
        dst.parentFile?.mkdirs()
        if (src.canonicalPathOrSelf() == dst.canonicalPathOrSelf()) return true
        val finalDst = if (dst.exists()) {
            if (dst.length() == src.length()) {
                return src.delete()
            }
            uniqueDestination(dst.parentFile ?: return false, dst.name)
        } else {
            dst
        }
        if (src.renameTo(finalDst)) {
            return true
        }
        return runCatching {
            src.inputStream().use { input ->
                finalDst.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            if (finalDst.exists() && finalDst.length() == src.length()) {
                src.delete()
            } else {
                finalDst.delete()
                false
            }
        }.getOrDefault(false)
    }

    private fun File.canonicalPathOrSelf(): String =
        runCatching { canonicalPath }.getOrDefault(absolutePath)

    private fun pruneEmptyDirs(root: File) {
        if (!root.exists() || !root.isDirectory) return
        root.listFiles().orEmpty().forEach { child ->
            if (child.isDirectory) pruneEmptyDirs(child)
        }
        if (root.listFiles().isNullOrEmpty()) {
            runCatching { root.delete() }
        }
    }

    /**
     * Auto-migrates existing Maestro files from:
     * 1. `/storage/emulated/0/RootingMaestro/`
     * 2. `/storage/emulated/0/MaestroBackups/` (into `backups/`)
     * 3. `/storage/emulated/0/Android/data/<package>/files/`
     * by MOVING (not copying) them into `/storage/emulated/0/Android/media/com.aistudio.rootingmaestro.xkmvqp/`.
     */
    suspend fun migrateLegacyFilesIfNeeded(
        context: Context,
        suPath: String? = null,
        shizukuReady: Boolean = false
    ): StorageMigrationResult = withContext(Dispatchers.IO) {
        val targetRoot = File(BASE_DIR)
        val seenCanonicalSources = mutableSetOf<String>()

        data class LegacySource(val dir: File, val defaultSubdir: String, val keepDirIfEmpty: Boolean = false)

        val candidates = buildList {
            add(LegacySource(File(LEGACY_ROOT_DIR), SUB_EXPORTS))
            add(LegacySource(File(LEGACY_BACKUPS_DIR), SUB_BACKUPS))
            context.getExternalFilesDir(null)?.let { extFiles ->
                add(LegacySource(extFiles, SUB_EXPORTS, keepDirIfEmpty = true))
            }
        }.filter { src ->
            val canon = src.dir.canonicalPathOrSelf()
            src.dir.exists() && src.dir.isDirectory && seenCanonicalSources.add(canon) &&
                canon != targetRoot.canonicalPathOrSelf()
        }

        // Gather existing legacy files
        val filesToMove = mutableListOf<Triple<File, File, String>>() // (srcRoot, srcFile, targetSubdir)
        candidates.forEach { src ->
            runCatching {
                src.dir.walkTopDown()
                    .filter { it.isFile && !it.name.startsWith(".maestro_write_probe") }
                    .forEach { file ->
                        val rel = file.relativeTo(src.dir).path.replace('\\', '/')
                        val sub = if (src.defaultSubdir == SUB_BACKUPS && !rel.contains('/')) {
                            SUB_BACKUPS
                        } else {
                            resolveTargetSubdirForLegacyPath(rel, src.defaultSubdir)
                        }
                        filesToMove.add(Triple(src.dir, file, sub))
                    }
            }
        }

        val writableLocally = ensureSubdirs(targetRoot)
        if (filesToMove.isEmpty()) {
            // Check if legacy dirs exist with root-only visibility
            val privilegedHasLegacy = (!suPath.isNullOrBlank() || shizukuReady) &&
                hasLegacyFilesViaShell(suPath, shizukuReady)
            if (privilegedHasLegacy) {
                val movedPriv = migrateViaPrivilegedShell(suPath, shizukuReady)
                if (movedPriv >= 0) {
                    return@withContext StorageMigrationResult(
                        movedCount = movedPriv,
                        targetRoot = BASE_DIR,
                        usedFallback = false,
                        shouldMarkComplete = true
                    )
                }
            }
            return@withContext StorageMigrationResult(
                movedCount = 0,
                targetRoot = if (writableLocally) BASE_DIR else LEGACY_ROOT_DIR,
                usedFallback = !writableLocally,
                warning = if (!writableLocally) {
                    "Android/media/com.aistudio.rootingmaestro.xkmvqp is not writable locally; using fallback storage."
                } else null,
                shouldMarkComplete = writableLocally
            )
        }

        var movedCount = 0
        var failedCount = 0

        if (writableLocally) {
            filesToMove.forEach { (srcRoot, srcFile, sub) ->
                val rel = srcFile.relativeTo(srcRoot).path.replace('\\', '/')
                val strippedRel = if (rel.substringBefore('/').equals(sub, ignoreCase = true)) {
                    rel.substringAfter('/', missingDelimiterValue = srcFile.name)
                } else {
                    rel
                }
                val dst = File(File(targetRoot, sub), strippedRel)
                if (moveFileSafely(srcFile, dst)) movedCount++ else failedCount++
            }
            candidates.forEach { src ->
                if (!src.keepDirIfEmpty) pruneEmptyDirs(src.dir)
            }
            return@withContext StorageMigrationResult(
                movedCount = movedCount,
                failedCount = failedCount,
                targetRoot = BASE_DIR,
                usedFallback = false,
                warning = if (failedCount > 0) "$failedCount file(s) could not be moved and remain in their old folder." else null,
                shouldMarkComplete = failedCount == 0
            )
        }

        // Local write blocked (e.g. Android 11+ Scoped Storage on non-matching package name):
        // attempt privileged move via Root or Shizuku if available.
        if (!suPath.isNullOrBlank() || shizukuReady) {
            val movedPriv = migrateViaPrivilegedShell(suPath, shizukuReady)
            if (movedPriv >= 0) {
                return@withContext StorageMigrationResult(
                    movedCount = movedPriv,
                    targetRoot = BASE_DIR,
                    usedFallback = false,
                    shouldMarkComplete = true
                )
            }
        }

        StorageMigrationResult(
            movedCount = 0,
            failedCount = filesToMove.size,
            targetRoot = LEGACY_ROOT_DIR,
            usedFallback = true,
            warning = "Android/media/com.aistudio.rootingmaestro.xkmvqp is not writable yet; existing Maestro files were kept at the old location.",
            shouldMarkComplete = false
        )
    }

    private fun runShell(suPath: String?, shizukuReady: Boolean, script: String, timeoutSec: Long = 20L): ShellExecOut =
        when {
            !suPath.isNullOrBlank() -> runSuScriptCompat(suPath, script, timeoutSec)
            shizukuReady -> ShizukuShellManager.runShizukuCommandSync(script, timeoutSec)
            else -> ShellExecOut(-1, "", "No privileged backend")
        }

    private fun hasLegacyFilesViaShell(suPath: String?, shizukuReady: Boolean): Boolean {
        val script = """
            if [ -d ${shellSingleQuote(LEGACY_ROOT_DIR)} ] && [ -n "${'$'}(find ${shellSingleQuote(LEGACY_ROOT_DIR)} -type f 2>/dev/null | head -n 1)" ]; then
              echo YES
            elif [ -d ${shellSingleQuote(LEGACY_BACKUPS_DIR)} ] && [ -n "${'$'}(find ${shellSingleQuote(LEGACY_BACKUPS_DIR)} -type f 2>/dev/null | head -n 1)" ]; then
              echo YES
            else
              echo NO
            fi
        """.trimIndent()
        return runShell(suPath, shizukuReady, script, 10L).stdout.trim() == "YES"
    }

    private fun migrateViaPrivilegedShell(suPath: String?, shizukuReady: Boolean): Int {
        val mkdirs = ALL_SUBDIRS.joinToString(" ") { shellSingleQuote("$BASE_DIR/$it") }
        val script = """
            set -e
            mkdir -p $mkdirs
            MOVED=0
            move_tree() {
              SRC="${'$'}1"
              DEF="${'$'}2"
              [ -d "${'$'}SRC" ] || return 0
              find "${'$'}SRC" -type f 2>/dev/null | while IFS= read -r F; do
                REL="${'$'}{F#${'$'}SRC/}"
                FIRST="${'$'}(echo "${'$'}REL" | cut -d/ -f1 | tr 'A-Z' 'a-z')"
                case "${'$'}FIRST" in
                  backups|exports|logs|snapshots|maestro-su|downloads)
                    DEST="$BASE_DIR/${'$'}REL"
                    ;;
                  *)
                    DEST="$BASE_DIR/${'$'}DEF/${'$'}REL"
                    ;;
                esac
                mkdir -p "${'$'}(dirname "${'$'}DEST")"
                FINAL_DEST="${'$'}DEST"
                if [ -e "${'$'}FINAL_DEST" ]; then
                  DIR_PART="${'$'}(dirname "${'$'}DEST")"
                  BASE_PART="${'$'}(basename "${'$'}DEST")"
                  case "${'$'}BASE_PART" in
                    *.*)
                      STEM="${'$'}{BASE_PART%.*}"
                      EXT=".${'$'}{BASE_PART##*.}"
                      ;;
                    *)
                      STEM="${'$'}BASE_PART"
                      EXT=""
                      ;;
                  esac
                  IDX=1
                  while [ -e "${'$'}DIR_PART/${'$'}STEM_${'$'}IDX${'$'}EXT" ] && [ "${'$'}IDX" -lt 10000 ]; do
                    IDX=$((IDX + 1))
                  done
                  FINAL_DEST="${'$'}DIR_PART/${'$'}STEM_${'$'}IDX${'$'}EXT"
                fi
                if mv -n "${'$'}F" "${'$'}FINAL_DEST" 2>/dev/null; then
                  echo "MOVED_ONE"
                fi
              done
              find "${'$'}SRC" -depth -type d -empty -delete 2>/dev/null || true
            }
            move_tree ${shellSingleQuote(LEGACY_ROOT_DIR)} ${shellSingleQuote(SUB_EXPORTS)}
            move_tree ${shellSingleQuote(LEGACY_BACKUPS_DIR)} ${shellSingleQuote(SUB_BACKUPS)}
        """.trimIndent()
        val out = runShell(suPath, shizukuReady, script, 45L)
        if (out.exitCode != 0) return -1
        return out.stdout.lineSequence().count { it.trim() == "MOVED_ONE" }
    }
}
