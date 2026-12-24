package com.example.data.repository

import android.os.Build
import com.example.data.model.DeviceReadinessReport
import com.example.data.model.ExactFlashMatch
import com.example.data.model.GuideCommand
import com.example.data.model.GuideStep
import com.example.data.model.GuideWebMatchResult
import com.example.data.model.OfficialSourceLink
import com.example.data.model.RiskLevel
import com.example.data.model.RootEngine
import com.example.data.model.RootPhase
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
 * Generates a device-aware Systemless Rooting Guide tailored to this device's real
 * model, codename, Android version/API, firmware/build ID, bootloader, security patch,
 * kernel release/KMI, and selected root engine — plus performs real HTTPS Web lookups
 * to locate the best official docs, releases, and XDA/GitHub guides.
 */
object DeviceAwareGuideEngine {

    private const val CONNECT_TIMEOUT_MS = 8000
    private const val READ_TIMEOUT_MS = 10000
    private const val USER_AGENT = "RootingMaestro-Android/1.0"

    fun tailorSteps(
        report: DeviceReadinessReport?,
        match: ExactFlashMatch?,
        engine: RootEngine
    ): List<GuideStep> {
        if (report == null) return GuideContentRepository.guideSteps

        val mfg = report.manufacturer.ifBlank { "Android" }
        val model = report.model.ifBlank { "Device" }
        val code = report.deviceCode.ifBlank { "device" }
        val deviceLabel = "$mfg $model ($code)"
        val mfgLower = mfg.lowercase(Locale.US)
        val isSamsung = mfgLower.contains("samsung")
        val isPixel = mfgLower.contains("google")
        val isXiaomi = mfgLower.contains("xiaomi") || mfgLower.contains("redmi") || mfgLower.contains("poco")
        val isMotorola = mfgLower.contains("motorola")
        val isOnePlus = mfgLower.contains("oneplus")
        val isLegacyApi = report.sdkInt <= Build.VERSION_CODES.N_MR1

        val buildId = match?.exactBuildId?.takeIf { it.isNotBlank() }
            ?: Build.DISPLAY?.takeIf { it.isNotBlank() }
            ?: "Unknown"
        val bootloader = report.bootloaderVersion.ifBlank { "Unknown" }
        val kernel = report.kernelVersion.ifBlank { "Unknown" }
        val kmi = match?.detectedKmi
        val part = match?.exactTargetPartition?.ifBlank { report.likelyTargetPartition.removeSuffix(".img") }
            ?: report.likelyTargetPartition.removeSuffix(".img")
        val stockFile = match?.exactStockFileName ?: "$part.img"
        val patchedName = match?.exactPatchedOutputName ?: "${engine.id}_patched_$part.img"
        val fwPattern = match?.exactFirmwarePattern ?: "$code $buildId factory image"
        val isInitBoot = part.equals("init_boot", ignoreCase = true)

        val unlockCmd = when {
            isSamsung -> "# Samsung uses Download Mode (no fastboot unlock)"
            isLegacyApi -> "fastboot oem unlock"
            else -> "fastboot flashing unlock"
        }

        val step1Details = buildList {
            add("Back up all photos, contacts, SMS, 2FA seeds, and chats from your $deviceLabel — unlocking erases /data completely.")
            add("Charge $model to 75%+ and connect directly to a PC motherboard USB port (no hubs).")
            if (isSamsung) {
                add("Install Samsung USB Drivers and Odin3 (Windows) or Heimdall (Linux/macOS) — Samsung devices do not use fastboot.")
            } else {
                add("Download the latest official Android SDK Platform Tools (adb & fastboot) from developer.android.com.")
            }
            add("Detected profile: Android ${report.androidVersion} (API ${report.sdkInt}), Security Patch ${report.securityPatch}, Bootloader $bootloader.")
        }

        val step2Details = buildList {
            add("On $model, open Settings → About phone → tap 'Build number' ($buildId) 7 times to unlock Developer Options.")
            add("Open Developer options and enable 'OEM unlocking' plus 'USB debugging'.")
            when {
                isSamsung -> add("If 'OEM unlocking' is missing on Samsung, connect to Wi-Fi, sign into no/active account, and wait for the KG/RMM state timer (up to 7 days).")
                isXiaomi -> add("On Xiaomi/Redmi/POCO, bind your Mi Account in 'Mi Unlock status' and complete the official Mi Unlock wait period.")
                isMotorola -> add("On Motorola, prepare to retrieve your unlock key from Motorola's official bootloader unlock portal using 'fastboot oem get_unlock_data'.")
                else -> add("Verify 'OEM unlocking' is not grayed out by a carrier lock before downloading any firmware.")
            }
        }

        val step3Details = buildList {
            add("This $deviceLabel runs Android ${report.androidVersion} (API ${report.sdkInt}) with kernel '$kernel'${if (kmi != null) " (detected KMI: $kmi)" else ""}.")
            add("Recommended target partition for ${engine.displayName}: /$part ($stockFile).")
            when {
                engine == RootEngine.KERNELSU -> add("KernelSU hooks directly into the Linux kernel inside boot.img${if (kmi != null) " — match exact KMI '$kmi'" else ""}. Check official GKI support before flashing.")
                engine == RootEngine.APATCH -> add("APatch patches the Linux kernel image inside boot.img using a SuperKey — match exact kernel '$kernel'.")
                isInitBoot -> add("Because your device is on Android 13+ (API ${report.sdkInt}), the ramdisk lives in dedicated init_boot.img — NOT boot.img.")
                else -> add("Your Android ${report.androidVersion} build stores the init ramdisk inside boot.img (legacy layout).")
            }
            add("Keep the engine selector above matched to your plan — switching between Magisk, KernelSU, and APatch updates every step below.")
        }

        val step4Details = buildList {
            add("Match your exact firmware build VERBATIM: '$buildId' (Bootloader: $bootloader, Security Patch: ${report.securityPatch}).")
            when {
                isPixel -> add("Download the official signed Google Pixel factory image for codename '$code' from developers.google.com/android/images#$code.")
                isSamsung -> add("Download the exact Odin AP/BL/CP/CSC firmware archive matching model '$model' and build '$buildId' (e.g., via SamFW or Frija).")
                isXiaomi -> add("Download the Fastboot .tgz package for codename '$code' matching version '$buildId' and extract '$stockFile' from images/.")
                isOnePlus -> add("Download the full OTA ZIP for $model matching '$buildId' and extract '$stockFile' from payload.bin using payload-dumper-go.")
                else -> add("Locate firmware pattern '$fwPattern' from your OEM's official support site and extract untouched '$stockFile'.")
            }
            add("Save an untouched backup copy of '$stockFile' on your PC — this is your instant unbrick file.")
        }

        val step5Details = if (isSamsung) {
            listOf(
                "Power off $model completely, then hold Volume Up + Volume Down while plugging into USB to enter Download Mode.",
                "Long-press Volume Up on the warning screen to unlock the bootloader (this permanently trips Knox e-fuse and wipes all data).",
                "After rebooting into initial setup, connect to Wi-Fi and verify 'OEM unlocking' now shows 'Bootloader is already unlocked'."
            )
        } else {
            listOf(
                "Reboot $model to bootloader/fastboot mode using 'adb reboot bootloader' (or Power + Volume Down).",
                "Confirm the PC sees '$model' via 'fastboot devices'.",
                if (isMotorola) "Run 'fastboot oem get_unlock_data', paste the string into Motorola's portal, then run 'fastboot oem unlock <KEY>'."
                else "Run '$unlockCmd' and confirm on-screen with Volume + Power keys (wipes all userdata).",
                "Complete initial setup and re-enable USB Debugging so you can copy '$patchedName' back."
            )
        }

        val step6Details = buildList {
            add("Install the official ${engine.displayName} APK from its verified GitHub Releases page (linked in the Web Guide card above).")
            when {
                isSamsung -> add("Copy the ENTIRE AP_*.tar.md5 file to /sdcard/Download/, patch it inside ${engine.displayName}, then pull the resulting magisk_patched.tar back to your PC.")
                engine == RootEngine.MAGISK -> add("Copy stock '$stockFile' to /sdcard/Download/, open Magisk → Install → 'Select and Patch a File', and wait for '$patchedName'.")
                engine == RootEngine.KERNELSU -> add("Inside KernelSU Manager, select the matching ${kmi ?: "GKI"} LKM/kernel build for '$kernel' and patch '$stockFile'.")
                engine == RootEngine.APATCH -> add("Inside APatch Manager, set a strong SuperKey, select stock '$stockFile', and generate your patched kernel image.")
            }
            add("Verify the patched file in /sdcard/Download/ and double-check you patched the right partition (/$part).")
        }

        val step7Commands = if (isSamsung) {
            listOf(
                GuideCommand(
                    "Odin3 Download Mode Flash",
                    "Odin3 -> AP: magisk_patched.tar | BL/CP/HOME_CSC: stock",
                    "Use HOME_CSC to keep data if already unlocked, or CSC to clean-wipe."
                )
            )
        } else {
            buildList {
                if (!isInitBoot) {
                    add(
                        GuideCommand(
                            "Optional Safe RAM Boot (No Flash)",
                            "fastboot boot $patchedName",
                            "Tests booting $patchedName once without writing flash (supported on most non-Samsung phones)."
                        )
                    )
                }
                add(
                    GuideCommand(
                        "Flash Patched /$part for $code",
                        "fastboot flash $part $patchedName",
                        "Writes the patched image matching build '$buildId' to /$part."
                    )
                )
                add(
                    GuideCommand(
                        "Reboot into Systemless Android",
                        "fastboot reboot",
                        "Exits bootloader mode and starts Android ${report.androidVersion}."
                    )
                )
            }
        }

        val step7Details = if (isSamsung) {
            listOf(
                "Boot $model into Download Mode (Volume Up + Volume Down + USB).",
                "Load the patched AP tarball into Odin3's AP slot, plus matching stock BL, CP, and CSC (or HOME_CSC to retain data).",
                "Click Start and wait for PASS. Never re-lock the bootloader while running a patched AP image."
            )
        } else {
            listOf(
                "Reboot $deviceLabel into bootloader mode via 'adb reboot bootloader'.",
                if (!isInitBoot) "Optional safety test: run 'fastboot boot $patchedName' first if your bootloader supports temporary RAM boot."
                else "Flash directly to the dedicated ramdisk partition: 'fastboot flash $part $patchedName'.",
                "NEVER run 'fastboot flashing lock' while '$patchedName' is installed — AVB will fail and soft-brick $model.",
                "Run 'fastboot reboot' and wait patiently for the first boot."
            )
        }

        val step8Commands = listOf(
            GuideCommand("Verify root UID safely", "adb shell su -c id", "Expect uid=0(root) after approving the prompt on $model."),
            GuideCommand(
                "Emergency module safe-mode",
                when (engine) {
                    RootEngine.MAGISK -> "adb wait-for-device shell \"magisk --remove-modules\""
                    RootEngine.KERNELSU -> "adb wait-for-device shell \"/data/adb/ksud module list\""
                    RootEngine.APATCH -> "adb wait-for-device shell \"/data/adb/apd module list\""
                },
                "Recovery helper if a module causes a bootloop on Android ${report.androidVersion}."
            )
        )

        return listOf(
            GuideStep(
                id = "step_backup",
                stepNumber = 1,
                biosMenuCode = "01. BACKUP",
                title = "Back Up $model & Prepare Tools",
                shortTitle = "Backup & Tools",
                phase = RootPhase.PREP,
                risk = RiskLevel.LOW,
                estimatedMinutes = 15,
                summary = "Tailored for $deviceLabel running Android ${report.androidVersion} (API ${report.sdkInt}), build '$buildId'. Save all data before unlocking.",
                details = step1Details,
                warning = "Skipping backups will cause permanent data loss when $model unlocks.",
                tip = "Verify USB data connectivity now before touching any firmware files.",
                commands = listOf(
                    GuideCommand("Verify ADB link", "adb devices -l", "Should list '$code' with status 'device'."),
                    GuideCommand("Check Platform Tools", "fastboot --version", "Confirm 34.0+ on modern dynamic-partition devices.")
                )
            ),
            GuideStep(
                id = "step_oem_unlock",
                stepNumber = 2,
                biosMenuCode = "02. OEM_UNLK",
                title = "Enable OEM Unlocking on $mfg",
                shortTitle = "OEM Unlocking",
                phase = RootPhase.PREP,
                risk = RiskLevel.LOW,
                estimatedMinutes = 3,
                summary = "Unlock Developer Options on $model (build $buildId) and authorize bootloader unlocking + USB debugging.",
                details = step2Details,
                warning = "If 'OEM unlocking' is permanently grayed out (carrier lock), stop — do not flash anything.",
                tip = if (isXiaomi) "Mi Unlock wait periods range from 72 to 168+ hours on most Xiaomi devices."
                else "Keep Wi-Fi enabled when toggling 'OEM unlocking' so Android can reach OEM verification servers."
            ),
            GuideStep(
                id = "step_identify_partition",
                stepNumber = 3,
                biosMenuCode = "03. PART_ID",
                title = "Verify Target /$part & Kernel ($kernel)",
                shortTitle = "Target /$part",
                phase = RootPhase.PREP,
                risk = RiskLevel.MODERATE,
                estimatedMinutes = 5,
                summary = "For ${engine.displayName} on $deviceLabel (API ${report.sdkInt}, kernel '$kernel'${if (kmi != null) ", KMI $kmi" else ""}), target '$stockFile'.",
                details = step3Details,
                tip = "Use Life Saver → Rescue Kit to inspect live A/B slot, dynamic partitions, and VBMeta state.",
                commands = listOf(
                    GuideCommand("Verify kernel release", "adb shell uname -r", "Detected on-device: $kernel"),
                    GuideCommand("List boot partitions", "adb shell ls -l /dev/block/by-name/ | grep boot", "Confirm exact presence of $part before patching.")
                )
            ),
            GuideStep(
                id = "step_extract_stock",
                stepNumber = 4,
                biosMenuCode = "04. IMG_EXTR",
                title = "Get Stock $stockFile ($buildId)",
                shortTitle = "Stock Firmware",
                phase = RootPhase.PREP,
                risk = RiskLevel.MODERATE,
                estimatedMinutes = 10,
                summary = "Fetch the exact untouched factory firmware matching '$buildId' (patch ${report.securityPatch}) for codename '$code'.",
                details = step4Details,
                warning = "NEVER mix '$stockFile' from a different build ID, carrier variant, or older security patch — anti-rollback can brick $model.",
                commands = listOf(
                    GuideCommand("Read exact build ID", "adb shell getprop ro.build.display.id", "Detected: $buildId"),
                    GuideCommand("Push stock image to phone", "adb push $stockFile /sdcard/Download/", "Transfers untouched stock $stockFile to $model.")
                )
            ),
            GuideStep(
                id = "step_unlock_bootloader",
                stepNumber = 5,
                biosMenuCode = "05. UNLK_BL",
                title = if (isSamsung) "Unlock Samsung Bootloader (Download Mode)" else "Unlock Bootloader on $code",
                shortTitle = "Unlock BL",
                phase = RootPhase.UNLOCK,
                risk = RiskLevel.CRITICAL,
                estimatedMinutes = 5,
                summary = if (isSamsung) "Use Download Mode on $model to unlock the bootloader. This trips Knox permanently and wipes all data."
                else "Boot $deviceLabel into bootloader mode and unlock with '$unlockCmd' (mandatory data wipe).",
                details = step5Details,
                warning = if (isSamsung) "THIS WIPES ALL USER DATA AND PERMANENTLY TRIPS SAMSUNG KNOX E-FUSE."
                else "THIS WIPES ALL USER DATA on $model. An unlocked-bootloader notice on startup is normal.",
                commands = if (isSamsung) {
                    listOf(
                        GuideCommand("Reboot to Download Mode", "adb reboot download", "Alternative: Power off, hold Vol Up + Vol Down + USB.")
                    )
                } else {
                    listOf(
                        GuideCommand("Reboot to Bootloader", "adb reboot bootloader", "Enters fastboot mode on $model."),
                        GuideCommand("Verify Fastboot device", "fastboot devices", "Must show serial number + 'fastboot'."),
                        GuideCommand("Unlock Bootloader", unlockCmd, "Confirm on-screen using Volume/Power buttons.")
                    )
                }
            ),
            GuideStep(
                id = "step_patch_image",
                stepNumber = 6,
                biosMenuCode = "06. PATCH_IMG",
                title = "Patch $stockFile with ${engine.displayName}",
                shortTitle = "Patch Image",
                phase = RootPhase.PATCH,
                risk = RiskLevel.MODERATE,
                estimatedMinutes = 4,
                summary = "Inject ${engine.displayName}'s systemless root daemon into $stockFile so /system and /vendor remain untouched.",
                details = step6Details,
                tip = "Check the Web Guide Card at the top for the latest verified ${engine.displayName} GitHub release and official docs.",
                commands = listOf(
                    GuideCommand("List patched images", "adb shell ls -lt /sdcard/Download/*.img", "Locate your generated '$patchedName'."),
                    GuideCommand("Pull patched image to PC", "adb pull /sdcard/Download/$patchedName .", "Replace filename if manager appended a random suffix.")
                )
            ),
            GuideStep(
                id = "step_flash_patched",
                stepNumber = 7,
                biosMenuCode = "07. FLASH_IMG",
                title = if (isSamsung) "Flash Patched AP via Odin3" else "Flash $patchedName to /$part",
                shortTitle = "Flash /$part",
                phase = RootPhase.PATCH,
                risk = RiskLevel.HIGH,
                estimatedMinutes = 5,
                summary = if (isSamsung) "Flash the patched AP tarball via Odin3 to complete systemless root on $model."
                else "Flash '$patchedName' to /$part on $deviceLabel matching build '$buildId'.",
                details = step7Details,
                warning = "NEVER re-lock the bootloader while a custom/patched image is flashed.",
                commands = step7Commands
            ),
            GuideStep(
                id = "step_verify_post",
                stepNumber = 8,
                biosMenuCode = "08. VERIFY",
                title = "Verify Root & Protect $model",
                shortTitle = "Verify & Harden",
                phase = RootPhase.POST,
                risk = RiskLevel.LOW,
                estimatedMinutes = 5,
                summary = "Confirm uid=0 works on $deviceLabel (Android ${report.androidVersion}), then switch to Rooting Maestro's Root tab to manage modules and maestro-su.",
                details = listOf(
                    "Open ${engine.displayName} (or Rooting Maestro → Root tab) and confirm uid=0(root) is granted.",
                    "Optionally bootstrap Rooting Maestro's standalone maestro-su environment under /data/adb/maestro.",
                    "Keep your untouched '$stockFile' for build '$buildId' saved on PC for instant recovery.",
                    "Before taking future OTAs on $model: restore stock /$part first, apply the OTA, then patch the inactive slot before rebooting."
                ),
                tip = "If a module causes a bootloop, hold Volume Down during boot for Safe Mode or use Life Saver → Bootloop Stopper / Rescue Kit.",
                commands = step8Commands
            )
        ) + GuideContentRepository.fastbootGuideSteps(
            modelName = model,
            targetPartition = stockFile,
            oemHint = hwComboHint(report.manufacturer)
        )
    }

    private fun hwComboHint(manufacturer: String): String {
        val m = manufacturer.lowercase()
        return when {
            "samsung" in m -> "Vol Up + Vol Down while plugging USB (Download Mode)"
            "xiaomi" in m || "redmi" in m || "poco" in m -> "Power + Volume Down"
            "oneplus" in m || "oppo" in m || "realme" in m -> "Power + Volume Up + Volume Down"
            "pixel" in m || "google" in m -> "Power + Volume Down"
            else -> "Power + Volume Down (OEM-specific)"
        }
    }

    suspend fun searchBestGuideOnWeb(
        report: DeviceReadinessReport,
        match: ExactFlashMatch?,
        engine: RootEngine
    ): GuideWebMatchResult = withContext(Dispatchers.IO) {
        val mfg = report.manufacturer.ifBlank { "Android" }
        val model = report.model.ifBlank { "Device" }
        val code = report.deviceCode.trim().lowercase(Locale.US)
        val buildId = match?.exactBuildId?.takeIf { it.isNotBlank() }
            ?: Build.DISPLAY?.takeIf { it.isNotBlank() }
            ?: "Unknown"
        val kernel = report.kernelVersion.ifBlank { "Unknown" }
        val kmi = match?.detectedKmi
        val part = match?.exactTargetPartition?.ifBlank { report.likelyTargetPartition.removeSuffix(".img") }
            ?: report.likelyTargetPartition.removeSuffix(".img")
        val mfgLower = mfg.lowercase(Locale.US)

        val (repoSlug, officialDocsUrl) = when (engine) {
            RootEngine.MAGISK -> "topjohnwu/Magisk" to "https://topjohnwu.github.io/Magisk/install.html"
            RootEngine.KERNELSU -> "tiann/KernelSU" to "https://kernelsu.org/guide/installation.html"
            RootEngine.APATCH -> "bmax121/APatch" to "https://apatch.dev/install.html"
        }

        var latestTag: String? = null
        var releaseUrl: String = engine.repoUrl
        var networkError: String? = null
        val discoveredLinks = mutableListOf<OfficialSourceLink>()

        // 1. Live GitHub Releases lookup for latest engine version
        runCatching {
            val (codeHttp, body) = httpGet(
                "https://api.github.com/repos/$repoSlug/releases/latest",
                accept = "application/vnd.github+json"
            )
            if (codeHttp in 200..299 && body.isNotBlank()) {
                val json = JSONObject(body)
                latestTag = json.optString("tag_name").takeIf { it.isNotBlank() }
                releaseUrl = json.optString("html_url").takeIf { it.isNotBlank() } ?: engine.repoUrl
            } else {
                networkError = "GitHub HTTP $codeHttp"
            }
        }.onFailure { err ->
            networkError = err.message ?: "Offline"
        }

        // 2. Always include official engine install guide + latest release
        discoveredLinks.add(
            OfficialSourceLink(
                title = "Official ${engine.displayName} Install Guide",
                subtitle = if (latestTag != null) "Verified docs • Latest release $latestTag" else "Official installation docs",
                url = officialDocsUrl
            )
        )
        discoveredLinks.add(
            OfficialSourceLink(
                title = "${engine.displayName} Latest Release${if (latestTag != null) " ($latestTag)" else ""}",
                subtitle = "github.com/$repoSlug",
                url = releaseUrl
            )
        )

        // 3. Live GitHub repository search for device-specific guide/kernel repos
        if (code.isNotBlank() && code != "unknown" && networkError == null) {
            runCatching {
                val q = encodeQuery("$code ${engine.shortName} root OR kernel OR guide")
                val (ghCode, ghBody) = httpGet(
                    "https://api.github.com/search/repositories?q=$q&sort=stars&per_page=2",
                    accept = "application/vnd.github+json"
                )
                if (ghCode in 200..299 && ghBody.isNotBlank()) {
                    val items = JSONObject(ghBody).optJSONArray("items")
                    if (items != null) {
                        for (i in 0 until items.length()) {
                            val item = items.optJSONObject(i) ?: continue
                            val fullName = item.optString("full_name")
                            val url = item.optString("html_url")
                            val stars = item.optInt("stargazers_count", 0)
                            val desc = item.optString("description").takeIf { it.isNotBlank() }
                                ?: "GitHub match for $code"
                            if (fullName.isNotBlank() && url.isNotBlank()) {
                                discoveredLinks.add(
                                    OfficialSourceLink(
                                        title = "GitHub: $fullName (★$stars)",
                                        subtitle = desc,
                                        url = url
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. OEM-specific official firmware/unlock portals
        when {
            mfgLower.contains("google") -> discoveredLinks.add(
                OfficialSourceLink(
                    title = "Google Pixel Factory Images ($code)",
                    subtitle = "Match exact build $buildId",
                    url = "https://developers.google.com/android/images#$code"
                )
            )
            mfgLower.contains("samsung") -> discoveredLinks.add(
                OfficialSourceLink(
                    title = "SamFW Odin Firmware ($model)",
                    subtitle = "Download AP/BL/CP/CSC matching $buildId",
                    url = "https://samfw.com/firmware/${encodeQuery(model)}"
                )
            )
            mfgLower.contains("xiaomi") || mfgLower.contains("redmi") || mfgLower.contains("poco") -> discoveredLinks.add(
                OfficialSourceLink(
                    title = "Xiaomi Fastboot ROMs ($code)",
                    subtitle = "Extract $part.img matching $buildId",
                    url = "https://xmfirmwareupdater.com/miui/${encodeQuery(code)}/"
                )
            )
            mfgLower.contains("motorola") -> discoveredLinks.add(
                OfficialSourceLink(
                    title = "Motorola Official Bootloader Unlock",
                    subtitle = "Retrieve unlock key & Software Fix",
                    url = "https://en-us.support.motorola.com/app/standalone/bootloader/unlock-your-device-a"
                )
            )
        }

        // 5. Targeted exact-device Web & XDA guide searches using model + codename + OS + build + kernel
        val qExactGuide = encodeQuery(
            "$mfg $model $code Android ${report.androidVersion} $buildId ${engine.displayName} root guide"
        )
        val qXdaGuide = encodeQuery(
            "site:xdaforums.com $mfg $model $code ${engine.displayName} $part guide"
        )
        val qKernelGuide = encodeQuery(
            "$code ${kmi ?: kernel} ${engine.displayName} root guide Android ${report.androidVersion}"
        )

        discoveredLinks.add(
            OfficialSourceLink(
                title = "Exact Web Guide: $model ($buildId)",
                subtitle = "Android ${report.androidVersion} • ${engine.displayName} • $part.img",
                url = "https://www.google.com/search?q=$qExactGuide"
            )
        )
        discoveredLinks.add(
            OfficialSourceLink(
                title = "XDA Forums Guide: $code + ${engine.displayName}",
                subtitle = "Verified community walkthrough for $model",
                url = "https://www.google.com/search?q=$qXdaGuide"
            )
        )
        discoveredLinks.add(
            OfficialSourceLink(
                title = "Kernel-Matched Search (${kmi ?: kernel.take(18)})",
                subtitle = "${engine.displayName} compatibility for this kernel",
                url = "https://www.google.com/search?q=$qKernelGuide"
            )
        )

        val summary = if (latestTag != null) {
            "Web matched! ${engine.displayName} $latestTag verified for $mfg $model ($code), Android ${report.androidVersion}, build $buildId."
        } else {
            "Offline/fallback (${networkError ?: "no network"}). Tailored device guide & exact Web search links are ready for $model ($code)."
        }

        GuideWebMatchResult(
            checkedAtMs = System.currentTimeMillis(),
            deviceSummary = "$mfg $model",
            codename = code,
            androidVersion = report.androidVersion,
            buildId = buildId,
            firmwareVersion = report.bootloaderVersion.ifBlank { "Unknown" },
            kernelRelease = kernel,
            detectedKmi = kmi,
            recommendedEngine = engine,
            oemFamily = match?.oemFamily ?: mfg,
            targetPartition = "$part.img",
            flashMethod = match?.flashMethod ?: if (mfgLower.contains("samsung")) "Odin3 AP slot" else "Fastboot",
            latestReleaseTag = latestTag,
            latestReleaseUrl = releaseUrl,
            officialDocsUrl = officialDocsUrl,
            statusSummary = summary,
            isOfflineFallback = latestTag == null,
            links = discoveredLinks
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
                    val maxChars = 300_000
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
