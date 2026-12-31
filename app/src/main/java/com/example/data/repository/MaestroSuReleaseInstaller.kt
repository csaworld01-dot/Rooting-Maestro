package com.example.data.repository

import android.content.Context
import android.os.Build
import android.os.Process
import com.example.data.model.MaestroSuBundleInfo
import com.example.data.model.MaestroSuHealthReport
import com.example.data.model.MaestroSuInstallHealth
import com.example.data.model.RootAccessState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.ByteArrayInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipInputStream

data class MaestroReleaseAssetMatch(
    val releaseTag: String,
    val isPrerelease: Boolean,
    val assetName: String,
    val downloadUrl: String,
    val isZipArchive: Boolean,
    val matchedAbi: String,
    val sha256SumsUrl: String?
)

/**
 * Smart detector + real GitHub Releases/Pre-releases fetcher & root re-installer
 * for standalone `maestro-su` binaries (`maestro-su-standalone-binaries` /
 * `Maestro-standalone-binaries` or direct `maestro-su-<abi>` assets).
 */
object MaestroSuReleaseInstaller {

    private val REPO_SLUG_REGEX = Regex("^[A-Za-z0-9._-]+/[A-Za-z0-9._-]+$")
    private val SHA256_REGEX = Regex("^[0-9a-fA-F]{64}$")
    private const val MAX_DOWNLOAD_BYTES = 16 * 1024 * 1024 // 16 MB safety ceiling

    fun evaluateHealth(
        access: RootAccessState,
        bundle: MaestroSuBundleInfo?
    ): MaestroSuHealthReport {
        val binaryPresent = access.isStandaloneMaestroSu || (bundle?.binaryInstalledOnDevice == true)
        val daemonOnline = access.maestroDaemonOnline
        val sbinLinked = access.sbinSuIsMaestro
        val bootHook = access.bootTakeoverInstalled
        val homeExists = bundle?.environmentBootstrapped == true

        val missing = mutableListOf<String>()
        if (!binaryPresent) missing.add("maestro-su binary")
        if (!daemonOnline) missing.add("maestrod daemon")
        if (!sbinLinked) missing.add("/sbin/su symlink")
        if (!bootHook) missing.add("boot takeover hook")

        val presentCount = listOf(binaryPresent, daemonOnline, sbinLinked, bootHook).count { it }
        val health = when {
            presentCount == 4 -> MaestroSuInstallHealth.COMPLETE
            presentCount > 0 || homeExists -> MaestroSuInstallHealth.PARTIAL
            else -> MaestroSuInstallHealth.COMPLETELY_MISSING
        }
        return MaestroSuHealthReport(
            health = health,
            binaryPresent = binaryPresent,
            daemonOnline = daemonOnline,
            sbinSuIsMaestro = sbinLinked,
            bootHookInstalled = bootHook,
            missingComponents = missing
        )
    }

    fun normalizeRepoSlug(rawInput: String): String {
        val cleaned = rawInput.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .removePrefix("github.com/")
            .trim('/')
            .removeSuffix(".git")
        val parts = cleaned.split('/')
        return if (parts.size >= 2) "${parts[0]}/${parts[1]}" else cleaned
    }

    fun isValidRepoSlug(slug: String): Boolean = REPO_SLUG_REGEX.matches(slug)

    fun verifyElfMagic(bytes: ByteArray): Boolean =
        bytes.size >= 4 &&
            bytes[0] == 0x7F.toByte() &&
            bytes[1] == 'E'.code.toByte() &&
            bytes[2] == 'L'.code.toByte() &&
            bytes[3] == 'F'.code.toByte()

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it) }

    fun parseExpectedSha256(sumsText: String, targetFileName: String): String? {
        sumsText.lineSequence().forEach { raw ->
            val line = raw.trim()
            if (line.isBlank()) return@forEach
            val parts = line.split(Regex("\\s+"), limit = 2)
            if (parts.size == 2) {
                val hash = parts[0].trim().lowercase()
                val file = parts[1].trim().removePrefix("*").substringAfterLast('/')
                if (file.equals(targetFileName, ignoreCase = true) && SHA256_REGEX.matches(hash)) {
                    return hash
                }
            }
        }
        return null
    }

    /**
     * Parses `/repos/{owner}/{repo}/releases?per_page=15` JSON (includes BOTH Releases & Pre-releases)
     * and returns the best ABI-matched `maestro-su` binary or standalone binaries zip asset.
     */
    fun findMatchingReleaseAsset(
        releasesJson: String,
        preferredAbis: List<String>
    ): MaestroReleaseAssetMatch? {
        val arr = runCatching { JSONArray(releasesJson) }.getOrNull() ?: return null
        val supportedAbis = MaestroSuAbiSelector.normalizePreferredAbis(preferredAbis)

        for (i in 0 until arr.length()) {
            val rel = arr.optJSONObject(i) ?: continue
            if (rel.optBoolean("draft", false)) continue
            val tag = rel.optString("tag_name").ifBlank { rel.optString("name").ifBlank { "latest" } }
            val isPre = rel.optBoolean("prerelease", false)
            val assets = rel.optJSONArray("assets") ?: continue

            var sumsUrl: String? = null
            var zipName: String? = null
            var zipUrl: String? = null
            val directByName = linkedMapOf<String, String>()

            for (j in 0 until assets.length()) {
                val asset = assets.optJSONObject(j) ?: continue
                val name = asset.optString("name").trim()
                val url = asset.optString("browser_download_url").trim()
                if (name.isBlank() || !url.startsWith("https://")) continue
                val lower = name.lowercase()

                when {
                    lower.contains("sha256") && lower.endsWith(".txt") -> sumsUrl = url
                    lower.endsWith(".zip") &&
                        (lower.contains("maestro-standalone-binaries") ||
                            lower.contains("maestro-su-standalone-binaries") ||
                            lower.contains("maestro-su") && lower.contains("bin")) -> {
                        if (zipUrl == null) {
                            zipName = name
                            zipUrl = url
                        }
                    }
                    (lower.startsWith("maestro-su-") || lower.startsWith("maestrod-")) && !lower.endsWith(".zip") -> {
                        directByName[name] = url
                    }
                }
            }

            // 1. Prefer direct ABI-matched binary asset in Build.SUPPORTED_ABIS priority order.
            MaestroSuAbiSelector.selectBinaryForAbis(directByName.keys, supportedAbis)?.let { (abi, assetName) ->
                val url = directByName[assetName]
                if (url != null) {
                    return MaestroReleaseAssetMatch(
                        releaseTag = tag,
                        isPrerelease = isPre,
                        assetName = assetName,
                        downloadUrl = url,
                        isZipArchive = false,
                        matchedAbi = abi,
                        sha256SumsUrl = sumsUrl
                    )
                }
            }

            // 2. Fallback to standalone binaries zip archive.
            if (zipName != null && zipUrl != null) {
                return MaestroReleaseAssetMatch(
                    releaseTag = tag,
                    isPrerelease = isPre,
                    assetName = zipName,
                    downloadUrl = zipUrl,
                    isZipArchive = true,
                    matchedAbi = supportedAbis.first(),
                    sha256SumsUrl = sumsUrl
                )
            }
        }
        return null
    }

    data class ReleaseSearchResult(
        val match: MaestroReleaseAssetMatch?,
        val releasesChecked: Int,
        val pagesChecked: Int
    )

    /**
     * Walks backward through paginated GitHub Releases & Pre-releases (newest -> oldest)
     * until a release/pre-release containing a matching `maestro-su` binary or standalone
     * binaries zip is found, or until all pages are exhausted.
     */
    fun findMatchingReleaseAcrossPages(
        preferredAbis: List<String>,
        pageSize: Int = 30,
        maxPages: Int = 20,
        onProgress: (String) -> Unit = {},
        fetchPage: (page: Int) -> Result<String>
    ): Result<ReleaseSearchResult> {
        var totalChecked = 0
        for (page in 1..maxPages) {
            if (page == 1) {
                onProgress("Checking latest GitHub Releases & pre-releases…")
            } else {
                onProgress("Not found in latest $totalChecked release(s) — checking older releases (page $page)…")
            }

            val pageJson = fetchPage(page).getOrElse { err ->
                return Result.failure(
                    IllegalStateException(
                        if (totalChecked > 0) {
                            "Failed loading page $page after checking $totalChecked release(s): ${err.message}"
                        } else {
                            err.message ?: "GitHub API request failed"
                        }
                    )
                )
            }

            val arr = runCatching { JSONArray(pageJson) }.getOrNull()
                ?: return Result.failure(IllegalStateException("Invalid JSON returned by GitHub Releases API (page $page)."))

            if (arr.length() == 0) {
                return Result.success(ReleaseSearchResult(null, totalChecked, page - 1))
            }

            for (i in 0 until arr.length()) {
                val relObj = arr.optJSONObject(i) ?: continue
                totalChecked++
                if (relObj.optBoolean("draft", false)) continue
                val singleArr = JSONArray().put(relObj).toString()
                val match = findMatchingReleaseAsset(singleArr, preferredAbis)
                if (match != null) {
                    return Result.success(ReleaseSearchResult(match, totalChecked, page))
                }
            }

            if (arr.length() < pageSize) {
                return Result.success(ReleaseSearchResult(null, totalChecked, page))
            }
        }
        return Result.success(ReleaseSearchResult(null, totalChecked, maxPages))
    }

    suspend fun fetchAndReinstallFromGitHub(
        context: Context,
        suPath: String,
        rawRepoInput: String,
        onProgress: (String) -> Unit = {}
    ): Result<String> = withContext(Dispatchers.IO) {
        val repoSlug = normalizeRepoSlug(rawRepoInput)
        if (!isValidRepoSlug(repoSlug)) {
            return@withContext Result.failure(
                IllegalArgumentException("Enter a valid GitHub repository like owner/Rooting-Maestro.")
            )
        }

        val pageSize = 30
        val searchResult = findMatchingReleaseAcrossPages(
            preferredAbis = Build.SUPPORTED_ABIS.toList(),
            pageSize = pageSize,
            maxPages = 20,
            onProgress = onProgress,
            fetchPage = { page ->
                val apiUrl = "https://api.github.com/repos/$repoSlug/releases?per_page=$pageSize&page=$page"
                httpGetBytes(apiUrl, accept = "application/vnd.github+json")
                    .map { it.toString(Charsets.UTF_8) }
            }
        ).getOrElse { err ->
            return@withContext Result.failure(
                IllegalStateException("Could not reach GitHub API for $repoSlug: ${err.message}")
            )
        }

        val match = searchResult.match ?: return@withContext Result.failure(
            IllegalStateException(
                "Searched ${searchResult.releasesChecked} release(s)/pre-release(s) in github.com/$repoSlug " +
                    "and found no maestro-su-standalone-binaries asset. Upload the CI artifact zip " +
                    "(or maestro-su-<abi> binary) to a GitHub Release or Pre-release and try again."
            )
        )

        val relKind = if (match.isPrerelease) "pre-release" else "release"
        val fallbackNote = if (searchResult.releasesChecked > 1) {
            " (found at #${searchResult.releasesChecked} checked)"
        } else {
            ""
        }
        onProgress("Downloading ${match.assetName} from ${match.releaseTag} ($relKind)$fallbackNote…")
        val downloaded = httpGetBytes(match.downloadUrl, accept = "application/octet-stream").getOrElse { err ->
            return@withContext Result.failure(
                IllegalStateException("Failed downloading ${match.assetName}: ${err.message}")
            )
        }

        val (binaryFileName, binaryBytes) = if (match.isZipArchive) {
            onProgress("Extracting maestro-su for ${match.matchedAbi} from ${match.assetName}…")
            extractAbiBinaryFromZip(downloaded, Build.SUPPORTED_ABIS.toList())
                ?: return@withContext Result.failure(
                    IllegalStateException("Archive ${match.assetName} did not contain a matching maestro-su binary for ${Build.SUPPORTED_ABIS.joinToString()}.")
                )
        } else {
            match.assetName to downloaded
        }

        if (!verifyElfMagic(binaryBytes)) {
            return@withContext Result.failure(
                IllegalStateException("Downloaded $binaryFileName is not a valid Android ELF binary.")
            )
        }

        val actualHash = sha256Hex(binaryBytes)
        match.sha256SumsUrl?.let { sumsUrl ->
            onProgress("Verifying SHA-256 checksum…")
            val sumsText = httpGetBytes(sumsUrl, accept = "text/plain")
                .getOrNull()
                ?.toString(Charsets.UTF_8)
                .orEmpty()
            val expected = parseExpectedSha256(sumsText, binaryFileName)
            if (expected != null && !expected.equals(actualHash, ignoreCase = true)) {
                return@withContext Result.failure(
                    IllegalStateException("SHA-256 mismatch for $binaryFileName! Aborting install for safety.")
                )
            }
        }

        val scriptText = runCatching {
            context.assets.open("maestro_su/install_maestro_su.sh").bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrDefault("")
        if (scriptText.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Bundled install_maestro_su.sh asset is missing."))
        }

        val archivedPath = MaestroStorage.archiveMaestroSuBinary(
            context = context,
            fileName = binaryFileName,
            bytes = binaryBytes,
            suPath = suPath
        )

        val tmpBin = File(context.cacheDir, "maestro-su-reinstall")
        val tmpScript = File(context.cacheDir, "install_maestro_su_reinstall.sh")
        return@withContext try {
            onProgress("Installing $binaryFileName into /data/adb/maestro/bin/maestro-su via root…")
            tmpBin.writeBytes(binaryBytes)
            tmpBin.setReadable(true, false)
            tmpScript.writeText(scriptText, Charsets.UTF_8)
            tmpScript.setReadable(true, false)

            val appUid = Process.myUid()
            val token = UUID.randomUUID().toString().replace("-", "")
            val cmd = "sh ${shellSingleQuote(tmpScript.absolutePath)} ${shellSingleQuote(tmpBin.absolutePath)} '$appUid' '$token'"
            val out = runSuScriptCompat(suPath, cmd, timeoutSec = 40L)
            val summary = buildString {
                appendLine("Source: $repoSlug @ ${match.releaseTag} ($relKind)")
                appendLine("Binary: $binaryFileName (${binaryBytes.size} bytes, sha256=${actualHash.take(16)}…)")
                if (archivedPath != null) appendLine("Saved copy: $archivedPath")
                if (out.stdout.isNotBlank()) appendLine(out.stdout.trim())
                if (out.stderr.isNotBlank()) appendLine(out.stderr.trim())
            }.trim()

            if (out.exitCode == 0) {
                Result.success(summary)
            } else {
                Result.failure(IllegalStateException("Install script exited ${out.exitCode}:\n$summary"))
            }
        } finally {
            runCatching { tmpBin.delete() }
            runCatching { tmpScript.delete() }
        }
    }

    private fun readBoundedBytes(input: java.io.InputStream, maxBytes: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            total += read
            if (total > maxBytes) error("File exceeds 16 MB limit")
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    internal fun extractAbiBinaryFromZip(zipBytes: ByteArray, preferredAbis: List<String>): Pair<String, ByteArray>? {
        val entries = linkedMapOf<String, ByteArray>()
        runCatching {
            ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    val baseName = entry.name.substringAfterLast('/')
                    val lower = baseName.lowercase()
                    if (!entry.isDirectory && (lower.startsWith("maestro-su-") || lower.startsWith("maestrod-"))) {
                        val bytes = runCatching { readBoundedBytes(zis, MAX_DOWNLOAD_BYTES) }.getOrNull()
                        if (bytes != null) {
                            entries[baseName] = bytes
                        }
                    }
                    zis.closeEntry()
                }
            }
        }
        val selected = MaestroSuAbiSelector.selectBinaryForAbis(entries.keys, preferredAbis) ?: return null
        val bytes = entries[selected.second] ?: return null
        return selected.second to bytes
    }

    private fun httpGetBytes(urlStr: String, accept: String): Result<ByteArray> = runCatching {
        var currentUrl = urlStr
        var redirects = 0
        while (redirects < 5) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12_000
                readTimeout = 25_000
                instanceFollowRedirects = false
                setRequestProperty("Accept", accept)
                setRequestProperty("User-Agent", "RootingMaestro/1.3.9.3")
            }
            try {
                val code = conn.responseCode
                if (code in 301..308) {
                    val loc = conn.getHeaderField("Location") ?: error("Redirect without Location")
                    if (!loc.startsWith("https://")) error("Refusing non-HTTPS redirect")
                    currentUrl = loc
                    redirects++
                    continue
                }
                if (code !in 200..299) {
                    val errText = runCatching { conn.errorStream?.bufferedReader()?.readText() }.getOrNull().orEmpty()
                    error("HTTP $code ${errText.take(120)}")
                }
                return@runCatching conn.inputStream.use { readBoundedBytes(it, MAX_DOWNLOAD_BYTES) }
            } finally {
                conn.disconnect()
            }
        }
        error("Too many HTTP redirects")
    }
}
