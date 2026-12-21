package com.example.data.repository

import android.os.Build
import com.example.data.model.DeviceReadinessReport
import com.example.data.model.LineageBuildInfo
import com.example.data.model.LineageWebLookupResult
import com.example.data.model.OfficialSourceLink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Queries the real official LineageOS Downloads API v2 for the device's exact codename
 * and recommends the most suitable official (or unofficial Web/XDA) LineageOS release,
 * including exact sideload/recovery image filenames and SHA-256 verification hashes.
 */
object LineageLookupService {

    private const val CONNECT_TIMEOUT_MS = 8000
    private const val READ_TIMEOUT_MS = 10000
    private const val USER_AGENT = "RootingMaestro-Android/1.0"

    suspend fun searchLineageOnWeb(
        report: DeviceReadinessReport
    ): LineageWebLookupResult = withContext(Dispatchers.IO) {
        val rawCode = report.deviceCode.trim().lowercase(Locale.US)
        val cleanCode = rawCode.replace(Regex("[^a-z0-9_-]"), "")
        val apiUrl = "https://download.lineageos.org/api/v2/devices/$cleanCode/builds"
        val downloadPageUrl = "https://download.lineageos.org/devices/$cleanCode"
        val wikiPageUrl = "https://wiki.lineageos.org/devices/$cleanCode/"

        val parsedBuilds = mutableListOf<LineageBuildInfo>()
        var officialFound = false
        var statusNote: String? = null

        if (cleanCode.isNotBlank() && cleanCode != "unknown") {
            runCatching {
                val (code, body) = httpGet(apiUrl, accept = "application/json")
                when {
                    code in 200..299 && body.trim().startsWith("[") -> {
                        val arr = JSONArray(body)
                        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                        for (i in 0 until arr.length()) {
                            val obj = arr.optJSONObject(i) ?: continue
                            val version = obj.optString("version").ifBlank { "?" }
                            val type = obj.optString("type").ifBlank { "nightly" }
                            val datetimeSec = obj.optLong("datetime", 0L)
                            val dateStr = if (datetimeSec > 0L) fmt.format(Date(datetimeSec * 1000L)) else "Unknown"

                            val filesArr = obj.optJSONArray("files")
                            var romFile = "lineage-$version-$cleanCode.zip"
                            var romUrl = downloadPageUrl
                            var romSize = 0L
                            var sha256: String? = null
                            var bootImgName: String? = null
                            var bootImgUrl: String? = null

                            if (filesArr != null) {
                                for (j in 0 until filesArr.length()) {
                                    val f = filesArr.optJSONObject(j) ?: continue
                                    val fName = f.optString("filename")
                                    val fUrl = f.optString("url").takeIf { it.isNotBlank() } ?: downloadPageUrl
                                    if (fName.endsWith(".zip", ignoreCase = true) && romSize == 0L) {
                                        romFile = fName
                                        romUrl = fUrl
                                        romSize = f.optLong("size", 0L)
                                        sha256 = f.optString("sha256").takeIf { it.isNotBlank() }
                                    } else if (fName.equals("init_boot.img", ignoreCase = true) ||
                                        fName.equals("boot.img", ignoreCase = true) ||
                                        fName.equals("recovery.img", ignoreCase = true)
                                    ) {
                                        if (bootImgName == null || fName.startsWith("init_boot")) {
                                            bootImgName = fName
                                            bootImgUrl = fUrl
                                        }
                                    }
                                }
                            }

                            parsedBuilds.add(
                                LineageBuildInfo(
                                    version = version,
                                    buildType = type,
                                    date = dateStr,
                                    fileName = romFile,
                                    downloadUrl = romUrl,
                                    sizeBytes = romSize,
                                    sha256 = sha256,
                                    recoveryFileName = bootImgName,
                                    recoveryUrl = bootImgUrl
                                )
                            )
                        }
                        officialFound = parsedBuilds.isNotEmpty()
                        if (!officialFound) {
                            statusNote = "Official LineageOS API returned no active builds for '$cleanCode'."
                        }
                    }
                    code == 404 -> {
                        statusNote = "No official LineageOS builds found for codename '$cleanCode'."
                    }
                    else -> {
                        statusNote = "LineageOS API returned HTTP $code."
                    }
                }
            }.onFailure { err ->
                statusNote = "Could not reach download.lineageos.org (${err.message ?: "offline"})."
            }
        } else {
            statusNote = "Device codename unavailable."
        }

        // Recommend the highest version / newest build automatically
        val bestBuild = parsedBuilds.firstOrNull()
        val recommendedBranch = bestBuild?.version ?: suggestLineageBranchForSdk(report.sdkInt)
        val recommendedAndroid = mapLineageToAndroid(recommendedBranch)
        val recommendedImageName = bestBuild?.recoveryFileName
            ?: if (report.sdkInt >= Build.VERSION_CODES.TIRAMISU) "init_boot.img" else "boot.img"
        val recommendedRomName = bestBuild?.fileName
            ?: "lineage-$recommendedBranch-UNOFFICIAL-$cleanCode.zip"

        val flashTarget = when {
            report.manufacturer.lowercase(Locale.US).contains("samsung") -> "Odin3 / Heimdall"
            recommendedImageName.startsWith("init_boot") -> "init_boot"
            recommendedImageName.startsWith("recovery") -> "recovery"
            else -> "boot"
        }

        val recoveryCmd = if (report.manufacturer.lowercase(Locale.US).contains("samsung")) {
            "Use LineageOS Wiki Heimdall/Odin instructions for ${report.model}"
        } else {
            "fastboot flash $flashTarget $recommendedImageName"
        }
        val sideloadCmd = "adb sideload $recommendedRomName"

        val tips = buildList {
            if (officialFound && bestBuild != null) {
                add("LineageOS ${bestBuild.version} (Android $recommendedAndroid) is officially built for '$cleanCode'.")
            } else {
                add("Suggested branch for API ${report.sdkInt}: LineageOS $recommendedBranch (Android $recommendedAndroid).")
            }
            add("Always follow the exact firmware prerequisite version listed on the LineageOS Wiki before sideloading.")
            add("Back up data first — switching from Stock OS to LineageOS requires a factory format inside Lineage Recovery.")
            if (bestBuild?.sha256 != null) {
                add("Compare the downloaded ZIP SHA-256 hash against the API checksum shown above before flashing!")
            }
        }

        val qLineageExact = encodeQuery(
            "\"LineageOS\" $recommendedBranch \"${report.model}\" OR \"$cleanCode\" ROM download"
        )
        val qXdaLineage = encodeQuery(
            "site:xdaforums.com ${report.manufacturer} ${report.model} $cleanCode LineageOS"
        )
        val qLineageWiki = encodeQuery(
            "site:wiki.lineageos.org $cleanCode OR \"${report.model}\""
        )

        val links = buildList {
            if (officialFound) {
                add(
                    OfficialSourceLink(
                        title = "Official LineageOS Downloads ($cleanCode)",
                        subtitle = "${parsedBuilds.size} build(s) available",
                        url = downloadPageUrl
                    )
                )
                add(
                    OfficialSourceLink(
                        title = "Official LineageOS Install Wiki",
                        subtitle = "Exact step-by-step instructions for $cleanCode",
                        url = wikiPageUrl
                    )
                )
            } else {
                add(
                    OfficialSourceLink(
                        title = "Browse Official LineageOS Devices",
                        subtitle = "Check full supported device matrix",
                        url = "https://wiki.lineageos.org/devices/"
                    )
                )
                add(
                    OfficialSourceLink(
                        title = "Search LineageOS Wiki ($cleanCode)",
                        subtitle = "Look up codename & legacy builds",
                        url = "https://www.google.com/search?q=$qLineageWiki"
                    )
                )
            }
            add(
                OfficialSourceLink(
                    title = "Web Search: LineageOS $recommendedBranch for ${report.model}",
                    subtitle = "Matches codename $cleanCode",
                    url = "https://www.google.com/search?q=$qLineageExact"
                )
            )
            add(
                OfficialSourceLink(
                    title = "Search XDA Unofficial LineageOS",
                    subtitle = "Community-maintained ports for $cleanCode",
                    url = "https://www.google.com/search?q=$qXdaLineage"
                )
            )
        }

        val summary = if (officialFound && bestBuild != null) {
            "Official LineageOS ${bestBuild.version} (${bestBuild.buildType}) found for '$cleanCode'! Built ${bestBuild.date}."
        } else {
            "${statusNote ?: "No official build detected."} Best target branch: LineageOS $recommendedBranch (Android $recommendedAndroid)."
        }

        LineageWebLookupResult(
            checkedAtMs = System.currentTimeMillis(),
            codename = cleanCode,
            deviceSummary = "${report.manufacturer} ${report.model}",
            androidVersion = report.androidVersion,
            officialFound = officialFound,
            recommendedVersion = recommendedBranch,
            recommendedAndroidVersion = recommendedAndroid,
            recommendedFileName = recommendedRomName,
            recommendedRecoveryImage = recommendedImageName,
            downloadPageUrl = downloadPageUrl,
            wikiPageUrl = wikiPageUrl,
            builds = parsedBuilds.take(6),
            recoveryFlashCommand = recoveryCmd,
            sideloadCommand = sideloadCmd,
            statusSummary = summary,
            notes = tips,
            searchLinks = links
        )
    }

    private fun suggestLineageBranchForSdk(sdk: Int): String = when {
        sdk >= 36 -> "23.0"
        sdk == 35 -> "22.2"
        sdk == 34 -> "21.0"
        sdk == 33 -> "20.0"
        sdk in 31..32 -> "19.1"
        sdk == 30 -> "18.1"
        else -> "17.1"
    }

    private fun mapLineageToAndroid(branch: String): String = when {
        branch.startsWith("23") -> "16"
        branch.startsWith("22") -> "15"
        branch.startsWith("21") -> "14"
        branch.startsWith("20") -> "13"
        branch.startsWith("19") -> "12/12L"
        branch.startsWith("18") -> "11"
        else -> "10"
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
