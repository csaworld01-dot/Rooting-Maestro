package com.example.data.repository

import android.content.Context
import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class FileAccessBackend(val label: String, val shortTag: String) {
    AUTO("Auto", "AUTO"),
    LOCAL("Local", "LOC"),
    SHIZUKU("Shizuku", "SHZ"),
    ROOT("Root", "ROOT")
}

data class FileEntry(
    val name: String,
    val fullPath: String,
    val isDirectory: Boolean,
    val isSymlink: Boolean = false,
    val symlinkTarget: String? = null,
    val sizeBytes: Long = 0L,
    val permissions: String = "",
    val owner: String = "",
    val group: String = "",
    val modifiedLabel: String = "",
    val isHidden: Boolean = name.startsWith(".")
)

data class FileBookmark(
    val label: String,
    val path: String,
    val requiresPrivilege: Boolean = false
)

data class FileListingResult(
    val path: String,
    val backendUsed: FileAccessBackend,
    val entries: List<FileEntry>,
    val error: String? = null
)

data class FileClipboard(
    val sourcePath: String,
    val name: String,
    val isDirectory: Boolean,
    val isMove: Boolean
)

/**
 * Built-in File Manager engine supporting Local storage, Shizuku (ADB uid=2000),
 * and Root (su uid=0) with POSIX ls parsing compatible across API 24–37.
 */
object FileManagerEngine {

    const val MAX_TEXT_PREVIEW_BYTES = 256 * 1024

    internal val CRITICAL_DELETE_DIRS = setOf(
        "/", "/system", "/vendor", "/product", "/data", "/data/adb",
        "/sbin", "/proc", "/sys", "/dev",
        "/storage", "/storage/emulated", "/storage/emulated/0"
    )

    internal fun buildWriteTextScript(path: String, content: String): String {
        val q = shellSingleQuote(normalizePath(path))
        if (content.isEmpty()) {
            return ": > $q"
        }
        var sentinel = "MAESTRO_FILE_EOF"
        while (content.contains(sentinel)) {
            sentinel += "_X"
        }
        return if (content.endsWith("\n")) {
            "cat <<'$sentinel' > $q\n${content}$sentinel\n"
        } else {
            val byteLen = content.toByteArray(Charsets.UTF_8).size
            "cat <<'$sentinel' | head -c $byteLen > $q\n$content\n$sentinel\n"
        }
    }

    internal fun lsTargetArg(rawPath: String): String {
        val norm = normalizePath(rawPath)
        return if (norm == "/") "/" else "$norm/"
    }

    private val TEXT_EXTENSIONS = setOf(
        "txt", "log", "prop", "sh", "conf", "cfg", "ini", "json", "xml",
        "md", "yaml", "yml", "rc", "csv", "toml", "kt", "java", "c", "h",
        "mk", "list", "info", "ver", "version", "id", "policy", "rules"
    )

    private val LS_LINE_REGEX = Regex(
        """^([bcdlps\-][rwxstST\-]{9}[+@.]?)\s+\d+\s+(\S+)\s+(\S+)\s+(\d+|(?:\d+,\s*\d+))\s+(.+?)\s+(.+)$"""
    )

    private val DATE_FORMAT_WITH_TIME = Regex("""^\d{4}-\d{2}-\d{2}\s+\d{2}:\d{2}(?::\d{2})?$""")
    private val DATE_FORMAT_MONTH = Regex("""^[A-Za-z]{3}\s+\d{1,2}\s+(?:\d{2}:\d{2}|\d{4})$""")

    fun defaultBookmarks(context: Context): List<FileBookmark> {
        val extRoot = runCatching { Environment.getExternalStorageDirectory().absolutePath }
            .getOrDefault("/storage/emulated/0")
        val appFiles = runCatching { context.filesDir.absolutePath }.getOrDefault("/data/data")
        val maestroHome = MaestroStorage.defaultHomePath(context)
        return listOf(
            FileBookmark("Maestro", maestroHome),
            FileBookmark("Backups", MaestroStorage.BACKUPS_DIR),
            FileBookmark("Exports", MaestroStorage.EXPORTS_DIR),
            FileBookmark("Logs", MaestroStorage.LOGS_DIR),
            FileBookmark("Snapshots", MaestroStorage.SNAPSHOTS_DIR),
            FileBookmark("Storage", extRoot),
            FileBookmark("Downloads", "$extRoot/Download"),
            FileBookmark("App Files", appFiles),
            FileBookmark("Root /", "/", requiresPrivilege = true),
            FileBookmark("/system", "/system", requiresPrivilege = true),
            FileBookmark("/data/adb", "/data/adb", requiresPrivilege = true),
            FileBookmark("maestro", "/data/adb/maestro", requiresPrivilege = true)
        )
    }

    fun resolveBackend(
        preferred: FileAccessBackend,
        rootGranted: Boolean,
        shizukuReady: Boolean
    ): FileAccessBackend = when (preferred) {
        FileAccessBackend.AUTO -> when {
            rootGranted -> FileAccessBackend.ROOT
            shizukuReady -> FileAccessBackend.SHIZUKU
            else -> FileAccessBackend.LOCAL
        }
        FileAccessBackend.ROOT -> if (rootGranted) FileAccessBackend.ROOT else FileAccessBackend.LOCAL
        FileAccessBackend.SHIZUKU -> if (shizukuReady) FileAccessBackend.SHIZUKU else FileAccessBackend.LOCAL
        FileAccessBackend.LOCAL -> FileAccessBackend.LOCAL
    }

    fun normalizePath(rawPath: String): String {
        val trimmed = rawPath.trim()
        if (trimmed.isEmpty()) return "/"
        val isAbsolute = trimmed.startsWith("/")
        val parts = ArrayDeque<String>()
        for (segment in trimmed.split('/')) {
            when (segment) {
                "", "." -> Unit
                ".." -> if (parts.isNotEmpty()) parts.removeLast()
                else -> parts.addLast(segment)
            }
        }
        val joined = parts.joinToString("/")
        return if (isAbsolute || joined.isEmpty()) "/$joined" else joined
    }

    fun parentPath(rawPath: String): String {
        val norm = normalizePath(rawPath)
        if (norm == "/") return "/"
        val idx = norm.lastIndexOf('/')
        return if (idx <= 0) "/" else norm.substring(0, idx)
    }

    fun joinPath(parent: String, name: String): String {
        val cleanParent = normalizePath(parent)
        val cleanName = name.trim().trim('/')
        if (cleanName.isEmpty()) return cleanParent
        return normalizePath(if (cleanParent == "/") "/$cleanName" else "$cleanParent/$cleanName")
    }

    fun isTextPreviewable(name: String, sizeBytes: Long): Boolean {
        if (sizeBytes > MAX_TEXT_PREVIEW_BYTES) return false
        val lower = name.lowercase(Locale.ROOT)
        if (lower in setOf("module.prop", "build.prop", "default.prop", "hosts", "makefile", "policies.conf")) {
            return true
        }
        val ext = lower.substringAfterLast('.', missingDelimiterValue = "")
        return ext in TEXT_EXTENSIONS
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 0) return "0 B"
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            bytes < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
            else -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
        }
    }

    /**
     * Parses Toybox/BusyBox `ls -la` output cleanly while preserving filenames containing spaces
     * and symlink targets (`name -> target`).
     */
    fun parseLsOutput(rawOutput: String, parentDir: String): List<FileEntry> {
        val normParent = normalizePath(parentDir)
        val items = mutableListOf<FileEntry>()
        for (rawLine in rawOutput.lineSequence()) {
            val line = rawLine.trimEnd('\r')
            if (line.isBlank() || line.startsWith("total ")) continue
            val m = LS_LINE_REGEX.matchEntire(line) ?: continue
            val perms = m.groupValues[1]
            val owner = m.groupValues[2]
            val group = m.groupValues[3]
            val sizeToken = m.groupValues[4]
            val rest = "${m.groupValues[5]} ${m.groupValues[6]}"

            val (modified, namePart) = splitDateAndName(rest)
            if (namePart.isBlank()) continue

            val isSymlink = perms.startsWith('l')
            val (displayName, linkTarget) = if (isSymlink && namePart.contains(" -> ")) {
                val idx = namePart.indexOf(" -> ")
                namePart.substring(0, idx) to namePart.substring(idx + 4)
            } else {
                namePart to null
            }

            if (displayName == "." || displayName == "..") continue

            val isDir = perms.startsWith('d')
            val size = sizeToken.toLongOrNull() ?: 0L
            items.add(
                FileEntry(
                    name = displayName,
                    fullPath = joinPath(normParent, displayName),
                    isDirectory = isDir,
                    isSymlink = isSymlink,
                    symlinkTarget = linkTarget,
                    sizeBytes = size,
                    permissions = perms,
                    owner = owner,
                    group = group,
                    modifiedLabel = modified,
                    isHidden = displayName.startsWith(".")
                )
            )
        }
        return sortEntries(items)
    }

    private fun splitDateAndName(rest: String): Pair<String, String> {
        // Match ISO date/time emitted by toybox: "2026-12-28 14:32 filename"
        val isoTokens = Regex("""^(\d{4}-\d{2}-\d{2}\s+\d{2}:\d{2}(?::\d{2})?)\s+(.+)$""").matchEntire(rest)
        if (isoTokens != null && DATE_FORMAT_WITH_TIME.matches(isoTokens.groupValues[1])) {
            return isoTokens.groupValues[1] to isoTokens.groupValues[2]
        }
        // Match classic BSD/BusyBox date: "Dec 28 14:32 filename" or "Dec 28  2025 filename"
        val monthTokens = Regex("""^([A-Za-z]{3}\s+\d{1,2}\s+(?:\d{2}:\d{2}|\d{4}))\s+(.+)$""").matchEntire(rest)
        if (monthTokens != null && DATE_FORMAT_MONTH.matches(monthTokens.groupValues[1])) {
            return monthTokens.groupValues[1] to monthTokens.groupValues[2]
        }
        // Fallback: split after first whitespace token
        val spaceIdx = rest.indexOf(' ')
        return if (spaceIdx > 0) rest.substring(0, spaceIdx) to rest.substring(spaceIdx + 1).trimStart()
        else "" to rest
    }

    private fun sortEntries(entries: List<FileEntry>): List<FileEntry> =
        entries.sortedWith(
            compareByDescending<FileEntry> { it.isDirectory }
                .thenBy { it.name.lowercase(Locale.ROOT) }
        )

    private fun runPrivileged(
        backend: FileAccessBackend,
        suPath: String?,
        script: String,
        timeoutSec: Long = 15L
    ): ShellExecOut = when (backend) {
        FileAccessBackend.ROOT -> runSuScriptCompat(suPath ?: "su", script, timeoutSec)
        FileAccessBackend.SHIZUKU -> ShizukuShellManager.runShizukuCommandSync(script, timeoutSec)
        else -> runShScriptCompat(script, timeoutSec)
    }

    suspend fun listDirectory(
        path: String,
        backend: FileAccessBackend,
        suPath: String?
    ): FileListingResult = withContext(Dispatchers.IO) {
        val normPath = normalizePath(path)
        if (backend == FileAccessBackend.LOCAL) {
            val dir = File(normPath)
            if (!dir.exists()) {
                return@withContext FileListingResult(normPath, backend, emptyList(), "Directory does not exist: $normPath")
            }
            if (!dir.isDirectory) {
                return@withContext FileListingResult(normPath, backend, emptyList(), "Not a directory: $normPath")
            }
            val listed = dir.listFiles()
                ?: return@withContext FileListingResult(
                    normPath,
                    backend,
                    emptyList(),
                    "Access denied on $normPath. Enable Shizuku or Root to browse protected paths."
                )
            val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
            val entries = listed.map { f ->
                val perms = buildString {
                    append(if (f.isDirectory) 'd' else '-')
                    append(if (f.canRead()) 'r' else '-')
                    append(if (f.canWrite()) 'w' else '-')
                    append(if (f.canExecute()) 'x' else '-')
                    append("------")
                }
                FileEntry(
                    name = f.name,
                    fullPath = f.absolutePath,
                    isDirectory = f.isDirectory,
                    sizeBytes = if (f.isFile) f.length() else 0L,
                    permissions = perms,
                    modifiedLabel = runCatching { sdf.format(Date(f.lastModified())) }.getOrDefault(""),
                    isHidden = f.name.startsWith(".")
                )
            }
            return@withContext FileListingResult(normPath, backend, sortEntries(entries))
        }

        val q = shellSingleQuote(lsTargetArg(normPath))
        val out = runPrivileged(backend, suPath, "ls -la $q 2>&1", timeoutSec = 15L)
        if (out.exitCode != 0 && out.stdout.lines().none { LS_LINE_REGEX.matches(it.trimEnd('\r')) }) {
            val msg = (out.stdout + "\n" + out.stderr).trim().ifBlank { "Unable to list $normPath (exit ${out.exitCode})" }
            return@withContext FileListingResult(normPath, backend, emptyList(), msg)
        }
        val parsed = parseLsOutput(out.stdout, normPath)
        FileListingResult(normPath, backend, parsed)
    }

    suspend fun isDirectoryPath(
        path: String,
        backend: FileAccessBackend,
        suPath: String?
    ): Boolean = withContext(Dispatchers.IO) {
        val norm = normalizePath(path)
        if (backend == FileAccessBackend.LOCAL) {
            return@withContext runCatching { File(norm).isDirectory }.getOrDefault(false)
        }
        val out = runPrivileged(backend, suPath, "[ -d ${shellSingleQuote(norm)} ]", timeoutSec = 8L)
        out.exitCode == 0
    }

    suspend fun readTextFile(
        path: String,
        backend: FileAccessBackend,
        suPath: String?
    ): Result<String> = withContext(Dispatchers.IO) {
        val normPath = normalizePath(path)
        if (backend == FileAccessBackend.LOCAL) {
            return@withContext runCatching {
                val f = File(normPath)
                if (f.length() > MAX_TEXT_PREVIEW_BYTES) {
                    error("File is too large for preview (> 256 KB).")
                }
                f.readText(Charsets.UTF_8)
            }
        }
        val q = shellSingleQuote(normPath)
        val out = runPrivileged(
            backend,
            suPath,
            "head -c $MAX_TEXT_PREVIEW_BYTES $q",
            timeoutSec = 15L
        )
        if (out.exitCode == 0) {
            Result.success(out.stdout)
        } else {
            Result.failure(IllegalStateException(out.stderr.ifBlank { out.stdout.ifBlank { "Read failed (exit ${out.exitCode})" } }))
        }
    }

    suspend fun writeTextFile(
        path: String,
        content: String,
        backend: FileAccessBackend,
        suPath: String?
    ): Result<String> = withContext(Dispatchers.IO) {
        val normPath = normalizePath(path)
        if (backend == FileAccessBackend.LOCAL) {
            return@withContext runCatching {
                File(normPath).writeText(content, Charsets.UTF_8)
                "Saved $normPath"
            }
        }
        val script = buildWriteTextScript(normPath, content)
        val out = runPrivileged(backend, suPath, script, timeoutSec = 20L)
        if (out.exitCode == 0) {
            Result.success("Saved $normPath")
        } else {
            Result.failure(IllegalStateException(out.stderr.ifBlank { "Write failed (exit ${out.exitCode})" }))
        }
    }

    suspend fun createFolder(
        parentDir: String,
        name: String,
        backend: FileAccessBackend,
        suPath: String?
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanName = name.trim()
        if (cleanName.isEmpty() || cleanName.contains('/') || cleanName == "." || cleanName == "..") {
            return@withContext Result.failure(IllegalArgumentException("Enter a valid folder name."))
        }
        val target = joinPath(parentDir, cleanName)
        if (backend == FileAccessBackend.LOCAL) {
            return@withContext runCatching {
                val ok = File(target).mkdirs()
                if (!ok && !File(target).exists()) error("Could not create folder (permission denied).")
                "Created folder $cleanName"
            }
        }
        val out = runPrivileged(backend, suPath, "mkdir -p ${shellSingleQuote(target)}")
        if (out.exitCode == 0) Result.success("Created folder $cleanName")
        else Result.failure(IllegalStateException(out.stderr.ifBlank { "mkdir failed (exit ${out.exitCode})" }))
    }

    suspend fun createFile(
        parentDir: String,
        name: String,
        backend: FileAccessBackend,
        suPath: String?
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanName = name.trim()
        if (cleanName.isEmpty() || cleanName.contains('/') || cleanName == "." || cleanName == "..") {
            return@withContext Result.failure(IllegalArgumentException("Enter a valid file name."))
        }
        val target = joinPath(parentDir, cleanName)
        if (backend == FileAccessBackend.LOCAL) {
            return@withContext runCatching {
                val f = File(target)
                if (!f.exists() && !f.createNewFile()) error("Could not create file.")
                "Created file $cleanName"
            }
        }
        val out = runPrivileged(backend, suPath, "touch ${shellSingleQuote(target)}")
        if (out.exitCode == 0) Result.success("Created file $cleanName")
        else Result.failure(IllegalStateException(out.stderr.ifBlank { "touch failed (exit ${out.exitCode})" }))
    }

    suspend fun renameItem(
        sourcePath: String,
        newName: String,
        backend: FileAccessBackend,
        suPath: String?
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanName = newName.trim()
        if (cleanName.isEmpty() || cleanName.contains('/') || cleanName == "." || cleanName == "..") {
            return@withContext Result.failure(IllegalArgumentException("Enter a valid name."))
        }
        val normSrc = normalizePath(sourcePath)
        val dest = joinPath(parentPath(normSrc), cleanName)
        if (backend == FileAccessBackend.LOCAL) {
            return@withContext runCatching {
                if (!File(normSrc).renameTo(File(dest))) error("Rename failed.")
                "Renamed to $cleanName"
            }
        }
        val out = runPrivileged(backend, suPath, "mv ${shellSingleQuote(normSrc)} ${shellSingleQuote(dest)}")
        if (out.exitCode == 0) Result.success("Renamed to $cleanName")
        else Result.failure(IllegalStateException(out.stderr.ifBlank { "mv failed (exit ${out.exitCode})" }))
    }

    suspend fun deleteItem(
        targetPath: String,
        isDirectory: Boolean,
        backend: FileAccessBackend,
        suPath: String?
    ): Result<String> = withContext(Dispatchers.IO) {
        val norm = normalizePath(targetPath)
        if (norm in CRITICAL_DELETE_DIRS) {
            return@withContext Result.failure(IllegalArgumentException("Refusing to delete critical root directory: $norm"))
        }
        if (backend == FileAccessBackend.LOCAL) {
            return@withContext runCatching {
                val f = File(norm)
                val ok = if (isDirectory) f.deleteRecursively() else f.delete()
                if (!ok) error("Delete failed (permission denied or non-empty).")
                "Deleted ${f.name}"
            }
        }
        val flags = if (isDirectory) "-rf" else "-f"
        val out = runPrivileged(backend, suPath, "rm $flags ${shellSingleQuote(norm)}")
        if (out.exitCode == 0) Result.success("Deleted ${norm.substringAfterLast('/')}")
        else Result.failure(IllegalStateException(out.stderr.ifBlank { "rm failed (exit ${out.exitCode})" }))
    }

    suspend fun pasteItem(
        clipboard: FileClipboard,
        destDir: String,
        backend: FileAccessBackend,
        suPath: String?
    ): Result<String> = withContext(Dispatchers.IO) {
        val src = normalizePath(clipboard.sourcePath)
        val dest = joinPath(destDir, clipboard.name)
        if (src == dest) {
            return@withContext Result.failure(IllegalArgumentException("Source and destination are identical."))
        }
        if (clipboard.isDirectory && dest.startsWith("$src/")) {
            return@withContext Result.failure(IllegalArgumentException("Cannot copy or move a folder into itself."))
        }
        if (backend == FileAccessBackend.LOCAL) {
            return@withContext runCatching {
                val srcFile = File(src)
                val dstFile = File(dest)
                if (clipboard.isMove) {
                    if (!srcFile.renameTo(dstFile)) {
                        if (clipboard.isDirectory) srcFile.copyRecursively(dstFile, overwrite = true)
                        else srcFile.copyTo(dstFile, overwrite = true)
                        if (clipboard.isDirectory) srcFile.deleteRecursively() else srcFile.delete()
                    }
                    "Moved ${clipboard.name}"
                } else {
                    if (clipboard.isDirectory) srcFile.copyRecursively(dstFile, overwrite = true)
                    else srcFile.copyTo(dstFile, overwrite = true)
                    "Copied ${clipboard.name}"
                }
            }
        }
        val cmd = if (clipboard.isMove) {
            "mv ${shellSingleQuote(src)} ${shellSingleQuote(dest)}"
        } else {
            val flag = if (clipboard.isDirectory) "-r " else ""
            "cp $flag${shellSingleQuote(src)} ${shellSingleQuote(dest)}"
        }
        val out = runPrivileged(backend, suPath, cmd, timeoutSec = 30L)
        if (out.exitCode == 0) {
            Result.success(if (clipboard.isMove) "Moved ${clipboard.name}" else "Copied ${clipboard.name}")
        } else {
            Result.failure(IllegalStateException(out.stderr.ifBlank { "Operation failed (exit ${out.exitCode})" }))
        }
    }

    suspend fun chmodItem(
        targetPath: String,
        octalMode: String,
        backend: FileAccessBackend,
        suPath: String?
    ): Result<String> = withContext(Dispatchers.IO) {
        val clean = octalMode.trim()
        if (!Regex("^[0-7]{3,4}$").matches(clean)) {
            return@withContext Result.failure(IllegalArgumentException("Enter a valid octal mode like 0644 or 0755."))
        }
        if (backend == FileAccessBackend.LOCAL) {
            return@withContext Result.failure(IllegalStateException("chmod requires Shizuku or Root access."))
        }
        val out = runPrivileged(backend, suPath, "chmod $clean ${shellSingleQuote(normalizePath(targetPath))}")
        if (out.exitCode == 0) Result.success("Set permissions to $clean")
        else Result.failure(IllegalStateException(out.stderr.ifBlank { "chmod failed (exit ${out.exitCode})" }))
    }

    suspend fun computeSha256(
        targetPath: String,
        backend: FileAccessBackend,
        suPath: String?
    ): Result<String> = withContext(Dispatchers.IO) {
        val norm = normalizePath(targetPath)
        if (backend == FileAccessBackend.LOCAL) {
            return@withContext runCatching {
                val md = MessageDigest.getInstance("SHA-256")
                File(norm).inputStream().use { input ->
                    val buf = ByteArray(8192)
                    while (true) {
                        val r = input.read(buf)
                        if (r <= 0) break
                        md.update(buf, 0, r)
                    }
                }
                md.digest().joinToString("") { "%02x".format(it) }
            }
        }
        val out = runPrivileged(backend, suPath, "sha256sum ${shellSingleQuote(norm)}", timeoutSec = 30L)
        if (out.exitCode == 0) {
            val hash = out.stdout.trim().split(Regex("\\s+")).firstOrNull().orEmpty()
            if (hash.length == 64) Result.success(hash)
            else Result.failure(IllegalStateException("Unexpected sha256sum output: ${out.stdout.take(120)}"))
        } else {
            Result.failure(IllegalStateException(out.stderr.ifBlank { "sha256sum failed (exit ${out.exitCode})" }))
        }
    }
}
