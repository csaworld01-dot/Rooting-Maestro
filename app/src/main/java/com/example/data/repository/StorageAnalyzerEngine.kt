package com.example.data.repository

import android.content.Context
import android.os.Environment
import android.os.StatFs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

enum class FolderAccessStatus(val label: String) {
    ACCESSIBLE("Accessible"),
    EMPTY("Empty"),
    INACCESSIBLE("Restricted / Inaccessible")
}

enum class StorageCategory(val label: String) {
    MEDIA_VIDEO("Videos"),
    MEDIA_AUDIO("Audio"),
    IMAGES("Images"),
    DOCUMENTS("Documents"),
    ARCHIVES("Archives / APKs"),
    CACHE_TEMP("Cache / Temp"),
    OTHER("Other")
}

data class ScannedLargeFile(
    val path: String,
    val name: String,
    val sizeBytes: Long,
    val category: StorageCategory,
    val isCacheOrTemp: Boolean
)

data class ScannedFolderSummary(
    val label: String,
    val path: String,
    val accessStatus: FolderAccessStatus,
    val sizeBytes: Long,
    val fileCount: Int,
    val skippedEntries: Int,
    val note: String? = null
)

data class StorageCategorySlice(
    val category: StorageCategory,
    val bytes: Long,
    val fileCount: Int
)

data class StorageAnalysisReport(
    val sampledAtMs: Long,
    val totalBytes: Long,
    val availableBytes: Long,
    val scannedBytes: Long,
    val scannedFiles: Int,
    val truncatedByLimit: Boolean,
    val symlinksSkipped: Int,
    val folders: List<ScannedFolderSummary>,
    val largeFiles: List<ScannedLargeFile>,
    val cacheTempFiles: List<ScannedLargeFile>,
    val categories: List<StorageCategorySlice>
) {
    val usedBytes: Long get() = (totalBytes - availableBytes).coerceAtLeast(0L)
}

/**
 * Bounded, read-only, symlink-safe Storage Analyzer.
 * Strictly distinguishes inaccessible folders from empty folders and never deletes files.
 */
object StorageAnalyzerEngine {

    const val MAX_DEPTH = 5
    const val MAX_ENTRIES = 6_000
    const val LARGE_FILE_THRESHOLD_BYTES = 2L * 1024L * 1024L // 2 MB

    fun classifyFile(name: String, path: String): StorageCategory {
        val lowerName = name.lowercase(Locale.US)
        val lowerPath = path.lowercase(Locale.US)
        if (lowerPath.contains("/cache/") || lowerPath.contains("/tmp/") ||
            lowerName.endsWith(".tmp") || lowerName.endsWith(".cache") || lowerName.endsWith(".log")
        ) {
            return StorageCategory.CACHE_TEMP
        }
        val ext = lowerName.substringAfterLast('.', "")
        return when (ext) {
            "mp4", "mkv", "mov", "avi", "webm", "3gp" -> StorageCategory.MEDIA_VIDEO
            "mp3", "m4a", "flac", "ogg", "wav", "aac", "opus" -> StorageCategory.MEDIA_AUDIO
            "jpg", "jpeg", "png", "webp", "gif", "heic", "bmp" -> StorageCategory.IMAGES
            "pdf", "txt", "md", "doc", "docx", "csv", "json", "xml" -> StorageCategory.DOCUMENTS
            "zip", "tar", "gz", "7z", "apk", "img", "bin", "xz" -> StorageCategory.ARCHIVES
            else -> StorageCategory.OTHER
        }
    }

    suspend fun analyze(context: Context): StorageAnalysisReport = withContext(Dispatchers.IO) {
        val (total, avail) = runCatching {
            val stat = StatFs(Environment.getDataDirectory().path)
            stat.totalBytes to stat.availableBytes
        }.getOrDefault(0L to 0L)

        val targets = buildList {
            add("App Files" to context.filesDir)
            add("App Cache" to context.cacheDir)
            context.externalCacheDir?.let { add("App External Cache" to it) }
            add("Maestro Media" to File(MaestroStorage.BASE_DIR))
            val extRoot = Environment.getExternalStorageDirectory()
            add("Shared Storage (Top Scope)" to extRoot)
            add("Downloads" to File(extRoot, "Download"))
            add("Android/data (Scoped)" to File(extRoot, "Android/data"))
        }.distinctBy { it.second.absolutePath }

        val folders = mutableListOf<ScannedFolderSummary>()
        val largeFiles = mutableListOf<ScannedLargeFile>()
        val cacheFiles = mutableListOf<ScannedLargeFile>()
        val catBytes = mutableMapOf<StorageCategory, Long>()
        val catCounts = mutableMapOf<StorageCategory, Int>()
        var totalScannedEntries = 0
        var totalScannedBytes = 0L
        var totalScannedFiles = 0
        var truncated = false
        var symlinksSkipped = 0
        val visitedCanonical = mutableSetOf<String>()

        for ((label, rootDir) in targets) {
            if (!rootDir.exists()) {
                folders += ScannedFolderSummary(
                    label = label,
                    path = rootDir.absolutePath,
                    accessStatus = FolderAccessStatus.INACCESSIBLE,
                    sizeBytes = 0L,
                    fileCount = 0,
                    skippedEntries = 0,
                    note = "Folder does not exist or is hidden by Scoped Storage."
                )
                continue
            }
            val topList = runCatching { rootDir.listFiles() }.getOrNull()
            if (topList == null) {
                folders += ScannedFolderSummary(
                    label = label,
                    path = rootDir.absolutePath,
                    accessStatus = FolderAccessStatus.INACCESSIBLE,
                    sizeBytes = 0L,
                    fileCount = 0,
                    skippedEntries = 0,
                    note = "Permission denied / Scoped Storage restricted."
                )
                continue
            }
            if (topList.isEmpty()) {
                folders += ScannedFolderSummary(
                    label = label,
                    path = rootDir.absolutePath,
                    accessStatus = FolderAccessStatus.EMPTY,
                    sizeBytes = 0L,
                    fileCount = 0,
                    skippedEntries = 0,
                    note = "Readable and contains 0 visible items."
                )
                continue
            }

            val folderStats = scanDirectoryBounded(
                root = rootDir,
                maxDepth = MAX_DEPTH,
                remainingBudget = (MAX_ENTRIES - totalScannedEntries).coerceAtLeast(0),
                visitedCanonical = visitedCanonical,
                onFile = { f, size ->
                    val cat = classifyFile(f.name, f.absolutePath)
                    catBytes[cat] = (catBytes[cat] ?: 0L) + size
                    catCounts[cat] = (catCounts[cat] ?: 0) + 1
                    totalScannedBytes += size
                    totalScannedFiles++
                    val isCache = cat == StorageCategory.CACHE_TEMP
                    if (size >= LARGE_FILE_THRESHOLD_BYTES && largeFiles.size < 40) {
                        largeFiles += ScannedLargeFile(
                            path = f.absolutePath,
                            name = f.name,
                            sizeBytes = size,
                            category = cat,
                            isCacheOrTemp = isCache
                        )
                    }
                    if (isCache && cacheFiles.size < 40) {
                        cacheFiles += ScannedLargeFile(
                            path = f.absolutePath,
                            name = f.name,
                            sizeBytes = size,
                            category = cat,
                            isCacheOrTemp = true
                        )
                    }
                }
            )
            totalScannedEntries += folderStats.entriesVisited
            symlinksSkipped += folderStats.symlinksSkipped
            if (folderStats.hitBudget) truncated = true

            folders += ScannedFolderSummary(
                label = label,
                path = rootDir.absolutePath,
                accessStatus = if (folderStats.fileCount == 0 && folderStats.skippedEntries > 0) {
                    FolderAccessStatus.INACCESSIBLE
                } else if (folderStats.fileCount == 0 && folderStats.sizeBytes == 0L) {
                    FolderAccessStatus.EMPTY
                } else {
                    FolderAccessStatus.ACCESSIBLE
                },
                sizeBytes = folderStats.sizeBytes,
                fileCount = folderStats.fileCount,
                skippedEntries = folderStats.skippedEntries,
                note = when {
                    folderStats.hitBudget -> "Partial scan (entry safety limit reached)."
                    folderStats.skippedEntries > 0 -> "${folderStats.skippedEntries} subfolder(s)/link(s) skipped due to permissions or symlink guard."
                    else -> null
                }
            )
        }

        val slices = StorageCategory.entries.map { cat ->
            StorageCategorySlice(
                category = cat,
                bytes = catBytes[cat] ?: 0L,
                fileCount = catCounts[cat] ?: 0
            )
        }.filter { it.fileCount > 0 }.sortedByDescending { it.bytes }

        StorageAnalysisReport(
            sampledAtMs = System.currentTimeMillis(),
            totalBytes = total,
            availableBytes = avail,
            scannedBytes = totalScannedBytes,
            scannedFiles = totalScannedFiles,
            truncatedByLimit = truncated,
            symlinksSkipped = symlinksSkipped,
            folders = folders,
            largeFiles = largeFiles.sortedByDescending { it.sizeBytes }.take(25),
            cacheTempFiles = cacheFiles.sortedByDescending { it.sizeBytes }.take(25),
            categories = slices
        )
    }

    internal data class WalkStats(
        val sizeBytes: Long,
        val fileCount: Int,
        val entriesVisited: Int,
        val skippedEntries: Int,
        val symlinksSkipped: Int,
        val hitBudget: Boolean
    )

    internal fun isLikelySymlink(file: File): Boolean = runCatching {
        val canonicalParent = file.parentFile?.canonicalFile ?: return@runCatching false
        val canonicalSelf = File(canonicalParent, file.name).canonicalPath
        val absoluteNorm = File(canonicalParent, file.name).absolutePath
        canonicalSelf != absoluteNorm
    }.getOrDefault(false)

    internal fun scanDirectoryBounded(
        root: File,
        maxDepth: Int,
        remainingBudget: Int,
        visitedCanonical: MutableSet<String> = mutableSetOf(),
        onFile: (File, Long) -> Unit = { _, _ -> }
    ): WalkStats {
        var sizeBytes = 0L
        var fileCount = 0
        var entriesVisited = 0
        var skipped = 0
        var symlinks = 0
        var hitBudget = false

        val stack = ArrayDeque<Pair<File, Int>>()
        val rootCanon = runCatching { root.canonicalPath }.getOrDefault(root.absolutePath)
        visitedCanonical.add(rootCanon)
        stack.add(root to 0)

        while (stack.isNotEmpty()) {
            if (entriesVisited >= remainingBudget) {
                hitBudget = true
                break
            }
            val (dir, depth) = stack.removeLast()
            val children = runCatching { dir.listFiles() }.getOrNull()
            if (children == null) {
                skipped++
                continue
            }
            for (child in children) {
                if (entriesVisited >= remainingBudget) {
                    hitBudget = true
                    break
                }
                entriesVisited++
                if (isLikelySymlink(child)) {
                    symlinks++
                    skipped++
                    continue
                }
                if (child.isDirectory) {
                    if (depth < maxDepth) {
                        val canon = runCatching { child.canonicalPath }.getOrDefault(child.absolutePath)
                        if (visitedCanonical.add(canon)) {
                            stack.add(child to (depth + 1))
                        } else {
                            symlinks++
                            skipped++
                        }
                    } else {
                        skipped++
                    }
                } else if (child.isFile) {
                    val len = runCatching { child.length() }.getOrDefault(0L).coerceAtLeast(0L)
                    sizeBytes += len
                    fileCount++
                    onFile(child, len)
                }
            }
        }
        return WalkStats(sizeBytes, fileCount, entriesVisited, skipped, symlinks, hitBudget)
    }
}
