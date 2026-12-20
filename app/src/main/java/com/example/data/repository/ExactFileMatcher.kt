package com.example.data.repository

import android.os.Build
import com.example.data.model.DeviceReadinessReport
import com.example.data.model.ExactFlashMatch
import com.example.data.model.OfficialSourceLink
import com.example.data.model.RootEngine
import java.util.Locale

/**
 * Deterministic on-device firmware, partition, and KMI/GKI matcher.
 * Translates real hardware/software Build properties + Linux kernel string
 * into the exact stock image filename, flash command, rescue command, and official portal links.
 */
object ExactFileMatcher {

    private val kmiRegex = Regex("""(\d+\.\d+)(?:\.\d+)?-(android\d+)-(\d+)""", RegexOption.IGNORE_CASE)
    private val altKmiRegex = Regex("""(android\d+)-(\d+\.\d+)""", RegexOption.IGNORE_CASE)
    private val kernelMajorMinorRegex = Regex("""^(\d+\.\d+)""")

    fun match(report: DeviceReadinessReport, engine: RootEngine): ExactFlashMatch {
        val mfr = report.manufacturer.lowercase(Locale.US)
        val model = report.model
        val code = report.deviceCode
        val displayId = Build.DISPLAY.takeIf { !it.isNullOrBlank() } ?: Build.ID ?: "UNKNOWN"
        val buildId = Build.ID.takeIf { !it.isNullOrBlank() } ?: displayId
        val patch = report.securityPatch
        val kernel = report.kernelVersion
        val sdk = report.sdkInt
        val isAndroid13Plus = sdk >= Build.VERSION_CODES.TIRAMISU

        val detectedKmi = parseKmiString(kernel)
        val isGkiLikely = isAndroid13Plus || detectedKmi != null

        val oemProfile = detectOemProfile(
            mfr = mfr,
            model = model,
            code = code,
            buildId = buildId,
            displayId = displayId,
            isAndroid13Plus = isAndroid13Plus,
            engine = engine,
            kmi = detectedKmi,
            kernel = kernel
        )

        val targetPartition = oemProfile.targetPartition
        val stockFile = oemProfile.stockFileName
        val patchedName = when (engine) {
            RootEngine.MAGISK -> "magisk_patched_${code}.img"
            RootEngine.KERNELSU -> "kernelsu_patched_${detectedKmi ?: code}.img"
            RootEngine.APATCH -> "apatch_patched_${code}.img"
        }

        val flashCmd = if (oemProfile.usesOdin) {
            "Odin3 → AP slot: ${oemProfile.odinPatchedName}"
        } else {
            "fastboot flash $targetPartition $patchedName"
        }

        val rescueCmd = if (oemProfile.usesOdin) {
            "Odin3 → AP slot: original $stockFile (HOME_CSC keeps data)"
        } else {
            "fastboot flash $targetPartition $stockFile"
        }

        val verifyCmd = if (detectedKmi != null) {
            "adb shell uname -r  # Expect KMI matching $detectedKmi"
        } else {
            "adb shell ls -l /dev/block/by-name/ | grep -E 'boot|init_boot'"
        }

        val links = buildList {
            addAll(oemProfile.links)
            add(
                OfficialSourceLink(
                    title = "${engine.displayName} Official Releases",
                    subtitle = engine.approach,
                    url = engine.repoUrl
                )
            )
        }

        val confidence = when {
            code.equals("generic", ignoreCase = true) || code.contains("emu", ignoreCase = true) -> "EMULATOR PROFILE"
            detectedKmi != null && (oemProfile.isMajorOem) -> "HIGH PRECISION"
            oemProfile.isMajorOem -> "HIGH MATCH"
            else -> "VERIFIED RULE"
        }

        val matchReason = buildString {
            append("${oemProfile.oemFamily} '$code' running Android ${report.androidVersion} (API $sdk)")
            if (detectedKmi != null) {
                append(" with GKI KMI $detectedKmi")
            } else {
                append(" with kernel $kernel")
            }
            append(". ")
            append(oemProfile.reasonSuffix)
        }

        return ExactFlashMatch(
            engine = engine,
            oemFamily = oemProfile.oemFamily,
            deviceSummary = "${report.manufacturer} $model",
            codename = code,
            exactBuildId = displayId,
            securityPatch = patch,
            kernelRelease = kernel,
            detectedKmi = detectedKmi,
            isGkiLikely = isGkiLikely,
            exactTargetPartition = targetPartition,
            exactStockFileName = stockFile,
            exactFirmwarePattern = oemProfile.firmwarePattern,
            exactPatchedOutputName = patchedName,
            flashMethod = oemProfile.flashMethod,
            confidenceLabel = confidence,
            matchReason = matchReason,
            lifeSaverTips = oemProfile.tips,
            flashCommand = flashCmd,
            rescueCommand = rescueCmd,
            verifyCommand = verifyCmd,
            officialLinks = links
        )
    }

    private fun parseKmiString(kernel: String): String? {
        kmiRegex.find(kernel)?.let { m ->
            val majorMinor = m.groupValues[1]
            val androidGen = m.groupValues[2].lowercase(Locale.US)
            return "$androidGen-$majorMinor"
        }
        altKmiRegex.find(kernel)?.let { m ->
            return "${m.groupValues[1].lowercase(Locale.US)}-${m.groupValues[2]}"
        }
        return null
    }

    private data class OemProfile(
        val oemFamily: String,
        val isMajorOem: Boolean,
        val usesOdin: Boolean,
        val targetPartition: String,
        val stockFileName: String,
        val odinPatchedName: String,
        val firmwarePattern: String,
        val flashMethod: String,
        val reasonSuffix: String,
        val tips: List<String>,
        val links: List<OfficialSourceLink>
    )

    private fun detectOemProfile(
        mfr: String,
        model: String,
        code: String,
        buildId: String,
        displayId: String,
        isAndroid13Plus: Boolean,
        engine: RootEngine,
        kmi: String?,
        kernel: String
    ): OemProfile {
        val majorMinor = kernelMajorMinorRegex.find(kernel)?.groupValues?.get(1) ?: "unknown"
        val preferInitBoot = engine == RootEngine.MAGISK && isAndroid13Plus

        return when {
            mfr.contains("google") -> {
                val target = if (preferInitBoot) "init_boot" else "boot"
                val stock = if (preferInitBoot) "init_boot.img" else "boot.img"
                val slug = "${code.lowercase(Locale.US)}-${buildId.lowercase(Locale.US)}"
                val ksuNote = if (engine == RootEngine.KERNELSU && kmi != null) {
                    "For KernelSU on Pixel, download the GKI boot image matching '$kmi' or patch stock boot.img directly."
                } else {
                    "Pixel Factory Images bundle $stock inside image-$slug.zip."
                }
                OemProfile(
                    oemFamily = "Google Pixel",
                    isMajorOem = true,
                    usesOdin = false,
                    targetPartition = target,
                    stockFileName = stock,
                    odinPatchedName = "",
                    firmwarePattern = "$slug-factory-*.zip → image-$slug.zip → $stock",
                    flashMethod = "Fastboot (Google USB Driver)",
                    reasonSuffix = ksuNote,
                    tips = listOf(
                        "Match build '$buildId' verbatim on Google's official Factory Images page.",
                        "Unzip the factory archive, then open the inner image-*.zip to extract $stock.",
                        "Use the Image Verifier below to check header version & SHA-256 before flashing!"
                    ),
                    links = listOf(
                        OfficialSourceLink(
                            title = "Google Pixel Factory Images",
                            subtitle = "Find build $slug",
                            url = "https://developers.google.com/android/images#$code"
                        ),
                        OfficialSourceLink(
                            title = "Pixel Full OTA Images",
                            subtitle = "Alternative non-wipe recovery source",
                            url = "https://developers.google.com/android/ota#$code"
                        )
                    )
                )
            }

            mfr.contains("samsung") -> {
                val stock = if (preferInitBoot) "init_boot.img.lz4 (inside AP_*.tar.md5)" else "boot.img.lz4 (inside AP_*.tar.md5)"
                OemProfile(
                    oemFamily = "Samsung Galaxy",
                    isMajorOem = true,
                    usesOdin = true,
                    targetPartition = if (preferInitBoot) "init_boot" else "boot",
                    stockFileName = "AP_${model}_${buildId}_*.tar.md5",
                    odinPatchedName = "magisk_patched_*.tar",
                    firmwarePattern = "SamFw / Frija firmware for $model → AP_*.tar.md5 ($stock)",
                    flashMethod = "Odin3 Download Mode (NOT Fastboot)",
                    reasonSuffix = "Samsung uses Download Mode / Odin3 instead of Fastboot. Patch the full AP_*.tar.md5 archive in Magisk!",
                    tips = listOf(
                        "Never attempt 'fastboot flash' on Samsung — Samsung devices use Odin3 Download Mode.",
                        "Always match BOTH model ($model) AND CSC region code (check Software Info → Service provider software version).",
                        "Use CSC_*.tar.md5 only when first unlocking (wipes data); use HOME_CSC for upgrades to keep data.",
                        "Unlocking bootloader permanently trips the hardware Knox e-fuse."
                    ),
                    links = listOf(
                        OfficialSourceLink(
                            title = "Search Samsung Firmware ($model)",
                            subtitle = "Check exact CSC + build $displayId",
                            url = "https://samfw.com/firmware/$model"
                        )
                    )
                )
            }

            mfr.contains("oneplus") -> {
                val target = if (preferInitBoot) "init_boot" else "boot"
                val stock = "$target.img"
                OemProfile(
                    oemFamily = "OnePlus",
                    isMajorOem = true,
                    usesOdin = false,
                    targetPartition = target,
                    stockFileName = stock,
                    odinPatchedName = "",
                    firmwarePattern = "Full OxygenOS OTA ZIP ($displayId) → payload.bin → $stock",
                    flashMethod = "Fastboot + payload-dumper-go",
                    reasonSuffix = "OnePlus packs $stock inside payload.bin within the full OxygenOS OTA archive.",
                    tips = listOf(
                        "Download the FULL OTA ZIP (usually 4–6 GB), never an incremental delta patch.",
                        "Extract $stock using 'payload-dumper-go -p $target payload.bin'.",
                        "Match regional variant (NA / EU / IN / GLO) strictly to prevent modem/brick issues."
                    ),
                    links = listOf(
                        OfficialSourceLink(
                            title = "OnePlus Support Software",
                            subtitle = "Check official region firmware",
                            url = "https://www.oneplus.com/support/softwareupgrade"
                        )
                    )
                )
            }

            mfr.contains("nothing") -> {
                val target = if (preferInitBoot) "init_boot" else "boot"
                val stock = "$target.img"
                OemProfile(
                    oemFamily = "Nothing",
                    isMajorOem = true,
                    usesOdin = false,
                    targetPartition = target,
                    stockFileName = stock,
                    odinPatchedName = "",
                    firmwarePattern = "NothingOS OTA ($displayId) → payload.bin → $stock",
                    flashMethod = "Fastboot + payload-dumper-go",
                    reasonSuffix = "Nothing devices use clean A/B GKI partitions and unpack $stock from payload.bin.",
                    tips = listOf(
                        "Verify exact build '$displayId' before extracting $stock from payload.bin.",
                        "Keep the unmodified $stock saved separately for instant fastboot bootloop recovery."
                    ),
                    links = listOf(
                        OfficialSourceLink(
                            title = "Nothing Official Support",
                            subtitle = "Software update & device info",
                            url = "https://nothing.tech/pages/support-product-help"
                        )
                    )
                )
            }

            mfr.contains("xiaomi") || mfr.contains("redmi") || mfr.contains("poco") -> {
                val target = if (preferInitBoot) "init_boot" else "boot"
                val stock = "$target.img"
                OemProfile(
                    oemFamily = "Xiaomi / HyperOS / MIUI",
                    isMajorOem = true,
                    usesOdin = false,
                    targetPartition = target,
                    stockFileName = stock,
                    odinPatchedName = "",
                    firmwarePattern = "${code}_global_images_$displayId.tgz → images/$stock",
                    flashMethod = "Fastboot (Mi Unlock required)",
                    reasonSuffix = "Official Fastboot ROM (.tgz) archives contain the exact raw $stock inside /images/.",
                    tips = listOf(
                        "Prefer the Fastboot ROM (.tgz) over Recovery (.zip) — it already contains raw $stock with no payload dumper needed.",
                        "Match exact region letters inside '$displayId' (MI=Global, EU=EEA, IN=India, CN=China).",
                        "Never select 'clean all and lock' in Mi Flash when rooted."
                    ),
                    links = listOf(
                        OfficialSourceLink(
                            title = "Xiaomi Community Portal",
                            subtitle = "Bootloader unlock & HyperOS info",
                            url = "https://c.mi.com/"
                        )
                    )
                )
            }

            mfr.contains("motorola") || mfr.contains("moto") -> {
                val target = if (preferInitBoot) "init_boot" else "boot"
                val stock = "$target.img"
                OemProfile(
                    oemFamily = "Motorola",
                    isMajorOem = true,
                    usesOdin = false,
                    targetPartition = target,
                    stockFileName = stock,
                    odinPatchedName = "",
                    firmwarePattern = "Motorola Rescue Firmware ($displayId) → $stock",
                    flashMethod = "Fastboot (OEM Unlock Key required)",
                    reasonSuffix = "Motorola requires requesting a unique unlock key from their official portal before fastboot flashing.",
                    tips = listOf(
                        "Use Motorola's official Software Fix (RSA) desktop tool to download the exact matching stock firmware locally.",
                        "Back up $stock before flashing so you can restore anytime."
                    ),
                    links = listOf(
                        OfficialSourceLink(
                            title = "Motorola Bootloader Unlock Portal",
                            subtitle = "Official unlock key request",
                            url = "https://en-us.support.motorola.com/app/standalone/bootloader/unlock-your-device-a"
                        )
                    )
                )
            }

            else -> {
                val target = if (preferInitBoot) "init_boot" else "boot"
                val stock = "$target.img"
                val ksuHint = if (kmi != null) {
                    "Detected KMI '$kmi' — compatible with GKI $kmi boot images for ${engine.displayName}."
                } else {
                    "Verify /dev/block/by-name/ via ADB to confirm whether your device uses init_boot or boot ($majorMinor kernel)."
                }
                OemProfile(
                    oemFamily = "Android Generic / OEM",
                    isMajorOem = false,
                    usesOdin = false,
                    targetPartition = target,
                    stockFileName = stock,
                    odinPatchedName = "",
                    firmwarePattern = "Stock Firmware for '$code' ($displayId) → $stock",
                    flashMethod = "Fastboot (Standard A/B)",
                    reasonSuffix = ksuHint,
                    tips = listOf(
                        "Search your exact codename '$code' plus build '$displayId' on your OEM's official firmware portal.",
                        "If your OTA zip contains payload.bin, extract $stock with payload-dumper-go.",
                        "Drop the extracted .img into the Image Header Verifier below to confirm OS version & SHA-256 before flashing!"
                    ),
                    links = listOf(
                        OfficialSourceLink(
                            title = "Android GKI Release Builds",
                            subtitle = "Reference KMI ${kmi ?: majorMinor} kernels",
                            url = "https://source.android.com/docs/core/architecture/kernel/gki-android14-6_1-release-builds"
                        )
                    )
                )
            }
        }
    }
}
