package com.example.data.repository

import android.os.Build
import com.example.data.model.DeviceReadinessReport
import com.example.data.model.ExactFlashMatch
import com.example.data.model.OfficialSourceLink
import com.example.data.model.RootEngine
import com.example.data.model.RootWebLookupResult
import com.example.data.model.TwrpBuildInfo
import com.example.data.model.TwrpWebLookupResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/**
 * Performs real, read-only HTTPS Web lookups using standard Android/JDK HttpURLConnection:
 * 1. Root File Web Lookup: Queries official GitHub Releases API for Magisk/KernelSU/APatch
 *    latest versions, checks Google Pixel factory image listings when applicable, and builds
 *    targeted Web search URLs using exact model, codename, build ID, OS, and kernel KMI.
 * 2. TWRP Web Lookup: Queries official https://dl.twrp.me/<codename>/ directly to detect
 *    published TWRP .img / .zip builds and falls back cleanly to targeted Web search URLs.
 */
object WebLookupService {

    private const val CONNECT_TIMEOUT_MS = 8000
    private const val READ_TIMEOUT_MS = 10000
    private const val USER_AGENT = "RootingMaestro-Android/1.0"

    private val twrpFileRegex = Regex(
        """href="(/([^"/]+)/([^"]+\.(?:img|zip|tar))\.html)"""",
        RegexOption.IGNORE_CASE
    )
    private val twrpAltRegex = Regex(
        """(twrp-[0-9A-Za-z._-]+\.(?:img|zip|tar))""",
        RegexOption.IGNORE_CASE
    )

    suspend fun searchRootFileOnWeb(
        report: DeviceReadinessReport,
        match: ExactFlashMatch,
        engine: RootEngine
    ): RootWebLookupResult = withContext(Dispatchers.IO) {
        val repoSlug = when (engine) {
            RootEngine.MAGISK -> "topjohnwu/Magisk"
            RootEngine.KERNELSU -> "tiann/KernelSU"
            RootEngine.APATCH -> "bmax121/APatch"
        }

        var latestTag: String? = null
        var releaseUrl: String = engine.repoUrl
        var releaseAssetName: String? = null
        var releaseAssetUrl: String? = null
        var pixelBuildFoundOnWeb: Boolean? = null
        var networkError: String? = null

        // 1. Live GitHub Releases API lookup for the selected root manager
        runCatching {
            val apiUrl = "https://api.github.com/repos/$repoSlug/releases/latest"
            val (code, body) = httpGet(apiUrl, accept = "application/vnd.github+json")
            if (code in 200..299 && body.isNotBlank()) {
                val json = JSONObject(body)
                latestTag = json.optString("tag_name").takeIf { it.isNotBlank() }
                releaseUrl = json.optString("html_url").takeIf { it.isNotBlank() } ?: engine.repoUrl
                val assets = json.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val name = asset.optString("name")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            releaseAssetName = name
                            releaseAssetUrl = asset.optString("browser_download_url").takeIf { it.isNotBlank() }
                            break
                        }
                    }
                }
            } else {
                networkError = "GitHub returned HTTP $code"
            }
        }.onFailure { err ->
            networkError = err.message ?: "Offline or unreachable"
        }

        // 2. For Google Pixel devices, check if exact codename + build ID appears on official images page
        val isPixel = report.manufacturer.lowercase(Locale.US).contains("google")
        if (isPixel && networkError == null) {
            runCatching {
                val (code, html) = httpGet("https://developers.google.com/android/images")
                if (code in 200..299 && html.isNotBlank()) {
                    val needle = "${report.deviceCode.lowercase(Locale.US)}-${(Build.ID ?: "").lowercase(Locale.US)}"
                    pixelBuildFoundOnWeb = html.lowercase(Locale.US).contains(needle) ||
                        html.lowercase(Locale.US).contains(match.exactBuildId.lowercase(Locale.US))
                }
            }
        }

        val qExact = encodeQuery(
            "${report.manufacturer} ${report.model} ${report.deviceCode} ${match.exactBuildId} ${match.exactStockFileName}"
        )
        val qKernel = encodeQuery(
            "${match.detectedKmi ?: report.kernelVersion} ${engine.displayName} ${match.exactTargetPartition} ${report.deviceCode}"
        )
        val qXda = encodeQuery(
            "site:xdaforums.com ${report.manufacturer} ${report.model} ${report.deviceCode} ${engine.displayName} root"
        )

        val searchLinks = buildList {
            add(
                OfficialSourceLink(
                    title = "Web Search: Exact ${match.exactStockFileName}",
                    subtitle = "${report.model} • ${match.exactBuildId}",
                    url = "https://www.google.com/search?q=$qExact"
                )
            )
            add(
                OfficialSourceLink(
                    title = "Web Search: Kernel / ${engine.displayName} Match",
                    subtitle = "KMI ${match.detectedKmi ?: report.kernelVersion}",
                    url = "https://www.google.com/search?q=$qKernel"
                )
            )
            add(
                OfficialSourceLink(
                    title = "Search XDA Forums (${report.deviceCode})",
                    subtitle = "Community firmware & patching threads",
                    url = "https://www.google.com/search?q=$qXda"
                )
            )
            if (releaseAssetUrl != null) {
                add(
                    OfficialSourceLink(
                        title = "Download ${releaseAssetName ?: engine.displayName}",
                        subtitle = "Official ${engine.displayName} ${latestTag ?: "latest"} release",
                        url = releaseAssetUrl!!
                    )
                )
            }
        }

        val summaryStatus = when {
            latestTag != null && pixelBuildFoundOnWeb == true ->
                "Web verified! Exact Pixel build found & ${engine.displayName} $latestTag is live."
            latestTag != null ->
                "Connected to Web! Latest ${engine.displayName} release is $latestTag. Use exact search links below for ${match.exactStockFileName}."
            else ->
                "Live check unavailable (${networkError ?: "no network"}). Targeted Web search links are ready below."
        }

        RootWebLookupResult(
            checkedAtMs = System.currentTimeMillis(),
            engine = engine,
            latestEngineVersion = latestTag,
            latestEngineAssetName = releaseAssetName,
            latestEngineReleaseUrl = releaseUrl,
            latestEngineDownloadUrl = releaseAssetUrl,
            exactPixelBuildFound = pixelBuildFoundOnWeb,
            statusSummary = summaryStatus,
            isOfflineFallback = latestTag == null,
            webSearchLinks = searchLinks
        )
    }

    suspend fun searchTwrpOnWeb(
        report: DeviceReadinessReport
    ): TwrpWebLookupResult = withContext(Dispatchers.IO) {
        val rawCode = report.deviceCode.trim().lowercase(Locale.US)
        val cleanCode = rawCode.replace(Regex("[^a-z0-9_-]"), "")
        val devicePageUrl = "https://dl.twrp.me/$cleanCode/"
        val mfr = report.manufacturer.lowercase(Locale.US)
        val isSamsung = mfr.contains("samsung")
        val isAndroid11Plus = report.sdkInt >= Build.VERSION_CODES.R

        val discoveredBuilds = mutableListOf<TwrpBuildInfo>()
        var officialFound = false
        var httpStatusNote: String? = null

        // 1. Real live HTTP check against official TWRP download index for this exact codename
        if (cleanCode.isNotBlank() && cleanCode != "unknown") {
            runCatching {
                val (code, html) = httpGet(devicePageUrl)
                when {
                    code in 200..299 && html.isNotBlank() -> {
                        val seen = mutableSetOf<String>()
                        twrpFileRegex.findAll(html).forEach { m ->
                            val path = m.groupValues[1]
                            val fileName = m.groupValues[3]
                            if (seen.add(fileName)) {
                                discoveredBuilds.add(
                                    TwrpBuildInfo(
                                        fileName = fileName,
                                        pageUrl = "https://dl.twrp.me$path",
                                        directHint = "Official dl.twrp.me build"
                                    )
                                )
                            }
                        }
                        if (discoveredBuilds.isEmpty()) {
                            twrpAltRegex.findAll(html).forEach { m ->
                                val fileName = m.groupValues[1]
                                if (seen.add(fileName)) {
                                    discoveredBuilds.add(
                                        TwrpBuildInfo(
                                            fileName = fileName,
                                            pageUrl = devicePageUrl,
                                            directHint = "Official TWRP index match"
                                        )
                                    )
                                }
                            }
                        }
                        officialFound = discoveredBuilds.isNotEmpty()
                        if (!officialFound) {
                            httpStatusNote = "Index reachable, no .img/.zip links parsed for '$cleanCode'."
                        }
                    }
                    code == 404 -> {
                        httpStatusNote = "No official TWRP page on dl.twrp.me for codename '$cleanCode'."
                    }
                    else -> {
                        httpStatusNote = "dl.twrp.me returned HTTP $code."
                    }
                }
            }.onFailure { err ->
                httpStatusNote = "Could not reach dl.twrp.me (${err.message ?: "offline"})."
            }
        } else {
            httpStatusNote = "Device codename unavailable."
        }

        val targetFileName = discoveredBuilds.firstOrNull()?.fileName
            ?: if (isSamsung) "twrp-$cleanCode.img.tar" else "twrp-$cleanCode.img"

        val flashMethod = when {
            isSamsung -> "Odin3 Download Mode (AP slot)"
            isAndroid11Plus -> "Fastboot RAM Boot (fastboot boot) / Recovery"
            else -> "Fastboot Flash Recovery"
        }

        val installCommand = when {
            isSamsung -> "Odin3 → AP slot: $targetFileName (disable Auto-Reboot)"
            isAndroid11Plus -> "fastboot boot $targetFileName"
            else -> "fastboot flash recovery $targetFileName"
        }

        val altFlashCommand = when {
            isSamsung -> "Hold Vol Up + Power right after Odin PASS to enter TWRP"
            isAndroid11Plus -> "fastboot flash recovery $targetFileName  # Only if device has dedicated recovery partition"
            else -> "fastboot reboot recovery"
        }

        val tips = buildList {
            if (isAndroid11Plus && !isSamsung) {
                add("On Android 11+ A/B devices without a dedicated recovery partition, use 'fastboot boot' first, then flash the TWRP installer inside TWRP → Advanced → Flash Current TWRP.")
            }
            if (isSamsung) {
                add("Samsung uses .img.tar archives via Odin3 AP slot — never run 'fastboot flash recovery'.")
            }
            add("Android 12–16 userdata encryption (FBE v2): verify whether your TWRP build supports decrypting your exact OS version before wiping.")
            add("Always keep your stock boot/init_boot/recovery image handy to return safely to stock.")
        }

        val qTwrpExact = encodeQuery(
            "\"$cleanCode\" OR \"${report.model}\" TWRP recovery Android ${report.androidVersion}"
        )
        val qXdaTwrp = encodeQuery(
            "site:xdaforums.com ${report.manufacturer} ${report.model} $cleanCode TWRP unofficial recovery"
        )
        val qOrangeFox = encodeQuery(
            "\"OrangeFox\" $cleanCode ${report.model} recovery"
        )

        val links = buildList {
            if (officialFound) {
                add(
                    OfficialSourceLink(
                        title = "Official TWRP Index ($cleanCode)",
                        subtitle = "${discoveredBuilds.size} file(s) found on dl.twrp.me",
                        url = devicePageUrl
                    )
                )
            } else {
                add(
                    OfficialSourceLink(
                        title = "Browse Official TWRP Devices",
                        subtitle = "Search by manufacturer & model",
                        url = "https://twrp.me/Devices/"
                    )
                )
            }
            add(
                OfficialSourceLink(
                    title = "Web Search: TWRP for ${report.model}",
                    subtitle = "Matches codename $cleanCode & Android ${report.androidVersion}",
                    url = "https://www.google.com/search?q=$qTwrpExact"
                )
            )
            add(
                OfficialSourceLink(
                    title = "Search XDA Unofficial TWRP",
                    subtitle = "Community builds for newer devices",
                    url = "https://www.google.com/search?q=$qXdaTwrp"
                )
            )
            add(
                OfficialSourceLink(
                    title = "Search OrangeFox Recovery",
                    subtitle = "Popular modern TWRP fork for $cleanCode",
                    url = "https://www.google.com/search?q=$qOrangeFox"
                )
            )
        }

        val summary = if (officialFound) {
            "Found ${discoveredBuilds.size} official TWRP build(s) on dl.twrp.me for '$cleanCode'!"
        } else {
            "${httpStatusNote ?: "No official build detected."} Use the targeted Web & XDA search links below."
        }

        TwrpWebLookupResult(
            checkedAtMs = System.currentTimeMillis(),
            codename = cleanCode,
            deviceSummary = "${report.manufacturer} ${report.model}",
            androidVersion = report.androidVersion,
            officialFound = officialFound,
            deviceIndexUrl = devicePageUrl,
            builds = discoveredBuilds.take(8),
            recommendedFileName = targetFileName,
            flashMethod = flashMethod,
            installCommand = installCommand,
            altCommand = altFlashCommand,
            statusSummary = summary,
            notes = tips,
            searchLinks = links
        )
    }

    private fun httpGet(urlString: String, accept: String = "*/*"): Pair<Int, String> {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", accept)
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

    private fun encodeQuery(raw: String): String =
        URLEncoder.encode(raw.trim(), "UTF-8")
}
