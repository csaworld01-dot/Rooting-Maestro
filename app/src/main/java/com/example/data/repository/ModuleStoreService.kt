package com.example.data.repository

import com.example.data.model.ModuleStoreCategory
import com.example.data.model.StoreModuleItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Live Web Module Store backed directly by GitHub's public REST API.
 * Never fabricates download URLs, stars, or versions — every direct `.zip` link
 * comes verbatim from GitHub Releases (`browser_download_url`).
 */
object ModuleStoreService {

    private const val CONNECT_TIMEOUT_MS = 9000
    private const val READ_TIMEOUT_MS = 12000
    private const val USER_AGENT = "RootingMaestro-Android/1.0"

    // Real open-source GitHub repositories whose releases are queried live over HTTPS
    private val FEATURED_REPOS = listOf(
        "chiteroman/PlayIntegrityFix",
        "Dr-TSNG/ZygiskNext",
        "JingMatrix/LSPosed",
        "Zackptg5/MMT-Extended",
        "Adaway/AdAway",
        "HuskyDG/magisk-files"
    )

    private data class RepoReleaseInfo(
        val tag: String,
        val assetName: String?,
        val directUrl: String?,
        val sizeBytes: Long,
        val releasePageUrl: String,
        val updatedDate: String
    )

    private val releaseCache = ConcurrentHashMap<String, RepoReleaseInfo>()

    suspend fun fetchModules(
        category: ModuleStoreCategory,
        searchQuery: String,
        forceRefresh: Boolean = false
    ): Result<Pair<List<StoreModuleItem>, String>> = withContext(Dispatchers.IO) {
        if (forceRefresh) {
            releaseCache.clear()
        }
        val trimmedQuery = searchQuery.trim()

        runCatching {
            if (trimmedQuery.isEmpty() && category == ModuleStoreCategory.ALL) {
                fetchFeaturedPlusSearch()
            } else {
                val rawTerm = if (trimmedQuery.isNotEmpty()) {
                    "$trimmedQuery magisk module"
                } else {
                    category.queryTerm
                }
                fetchBySearch(rawTerm)
            }
        }
    }

    private suspend fun fetchFeaturedPlusSearch(): Pair<List<StoreModuleItem>, String> = coroutineScope {
        val curatedDeferred = FEATURED_REPOS.map { fullName ->
            async { fetchSingleRepoCard(fullName, isFeatured = true) }
        }
        val curated = curatedDeferred.awaitAll().filterNotNull()

        val searchItems = runCatching {
            fetchBySearch("magisk module", perPage = 10).first
        }.getOrDefault(emptyList())

        val seen = curated.map { it.repoFullName.lowercase() }.toMutableSet()
        val merged = curated.toMutableList()
        searchItems.forEach { item ->
            if (seen.add(item.repoFullName.lowercase())) {
                merged.add(item)
            }
        }

        val summary = if (curated.isNotEmpty()) {
            "Live from GitHub API · ${merged.size} repositories (${merged.count { it.directDownloadUrl != null }} direct .zip links)"
        } else {
            "GitHub API returned ${merged.size} repositories"
        }
        if (merged.isEmpty()) {
            error("Unable to load modules from GitHub API (offline or rate-limited).")
        }
        merged to summary
    }

    private suspend fun fetchBySearch(
        query: String,
        perPage: Int = 12
    ): Pair<List<StoreModuleItem>, String> = coroutineScope {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "https://api.github.com/search/repositories?q=$encoded&sort=stars&order=desc&per_page=$perPage"
        val (code, body) = httpGet(url)
        if (code !in 200..299) {
            error(
                if (code == 403) "GitHub API rate limit reached (HTTP 403). Try again shortly."
                else "GitHub Search API returned HTTP $code."
            )
        }
        val root = JSONObject(body)
        val itemsArr = root.optJSONArray("items") ?: JSONArray()
        val baseRepos = mutableListOf<JSONObject>()
        for (i in 0 until itemsArr.length()) {
            itemsArr.optJSONObject(i)?.let { baseRepos.add(it) }
        }

        // Resolve live /releases/latest for top 8 hits to attach direct .zip download URLs
        val enriched = baseRepos.mapIndexed { idx, obj ->
            async {
                val fullName = obj.optString("full_name")
                if (fullName.isBlank()) return@async null
                val owner = obj.optJSONObject("owner")?.optString("login") ?: fullName.substringBefore("/")
                val name = obj.optString("name").ifBlank { fullName.substringAfter("/") }
                val desc = obj.optString("description").takeIf { it.isNotBlank() && it != "null" }
                    ?: "Open-source Android / Magisk module repository on GitHub."
                val stars = obj.optInt("stargazers_count", 0)
                val repoUrl = obj.optString("html_url").ifBlank { "https://github.com/$fullName" }
                val pushed = obj.optString("pushed_at").take(10).ifBlank { "--" }

                val rel = if (idx < 8) {
                    releaseCache[fullName] ?: fetchLatestRelease(fullName).also { r ->
                        if (r != null) releaseCache[fullName] = r
                    }
                } else {
                    releaseCache[fullName]
                }

                StoreModuleItem(
                    repoFullName = fullName,
                    name = name,
                    author = owner,
                    description = desc,
                    stars = stars,
                    latestVersion = rel?.tag ?: "Release",
                    assetName = rel?.assetName,
                    directDownloadUrl = rel?.directUrl,
                    assetSizeBytes = rel?.sizeBytes ?: 0L,
                    releasePageUrl = rel?.releasePageUrl ?: "$repoUrl/releases/latest",
                    repoUrl = repoUrl,
                    updatedDate = rel?.updatedDate ?: pushed,
                    isFeatured = FEATURED_REPOS.any { it.equals(fullName, ignoreCase = true) }
                )
            }
        }.awaitAll().filterNotNull()

        enriched to "Live GitHub Search · ${enriched.size} result(s) for \"$query\""
    }

    private fun fetchSingleRepoCard(fullName: String, isFeatured: Boolean): StoreModuleItem? {
        return runCatching {
            val (code, body) = httpGet("https://api.github.com/repos/$fullName")
            if (code !in 200..299) return@runCatching null
            val obj = JSONObject(body)
            val owner = obj.optJSONObject("owner")?.optString("login") ?: fullName.substringBefore("/")
            val name = obj.optString("name").ifBlank { fullName.substringAfter("/") }
            val desc = obj.optString("description").takeIf { it.isNotBlank() && it != "null" }
                ?: "Open-source root module hosted on GitHub."
            val stars = obj.optInt("stargazers_count", 0)
            val repoUrl = obj.optString("html_url").ifBlank { "https://github.com/$fullName" }
            val pushed = obj.optString("pushed_at").take(10).ifBlank { "--" }

            val rel = releaseCache[fullName] ?: fetchLatestRelease(fullName)?.also {
                releaseCache[fullName] = it
            }

            StoreModuleItem(
                repoFullName = fullName,
                name = name,
                author = owner,
                description = desc,
                stars = stars,
                latestVersion = rel?.tag ?: "Latest",
                assetName = rel?.assetName,
                directDownloadUrl = rel?.directUrl,
                assetSizeBytes = rel?.sizeBytes ?: 0L,
                releasePageUrl = rel?.releasePageUrl ?: "$repoUrl/releases/latest",
                repoUrl = repoUrl,
                updatedDate = rel?.updatedDate ?: pushed,
                isFeatured = isFeatured
            )
        }.getOrNull()
    }

    private fun fetchLatestRelease(fullName: String): RepoReleaseInfo? {
        return runCatching {
            val (code, body) = httpGet("https://api.github.com/repos/$fullName/releases/latest")
            if (code !in 200..299) return@runCatching null
            val obj = JSONObject(body)
            val tag = obj.optString("tag_name").ifBlank { "Latest" }
            val htmlUrl = obj.optString("html_url").ifBlank { "https://github.com/$fullName/releases/latest" }
            val published = obj.optString("published_at").take(10).ifBlank { "--" }
            val assets = obj.optJSONArray("assets") ?: JSONArray()

            var bestName: String? = null
            var bestUrl: String? = null
            var bestSize = 0L

            for (i in 0 until assets.length()) {
                val a = assets.optJSONObject(i) ?: continue
                val n = a.optString("name")
                val u = a.optString("browser_download_url")
                if (n.endsWith(".zip", ignoreCase = true) && u.startsWith("https://")) {
                    // Prefer release zips over debug zips if multiple exist
                    val isBetter = bestUrl == null ||
                        (bestName?.contains("debug", ignoreCase = true) == true &&
                            !n.contains("debug", ignoreCase = true))
                    if (isBetter) {
                        bestName = n
                        bestUrl = u
                        bestSize = a.optLong("size", 0L)
                    }
                }
            }

            RepoReleaseInfo(
                tag = tag,
                assetName = bestName,
                directUrl = bestUrl,
                sizeBytes = bestSize,
                releasePageUrl = htmlUrl,
                updatedDate = published
            )
        }.getOrNull()
    }

    private fun httpGet(urlString: String): Pair<Int, String> {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "application/vnd.github+json")
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.use { s ->
                BufferedReader(InputStreamReader(s, Charsets.UTF_8)).use { reader ->
                    val sb = StringBuilder()
                    val buf = CharArray(4096)
                    var total = 0
                    val maxChars = 400_000
                    while (total < maxChars) {
                        val n = reader.read(buf)
                        if (n <= 0) break
                        sb.append(buf, 0, n)
                        total += n
                    }
                    sb.toString()
                }
            } ?: ""
            code to body
        } finally {
            conn.disconnect()
        }
    }
}
