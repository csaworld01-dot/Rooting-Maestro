package com.example.data.repository

import android.os.Build
import com.example.data.model.DeviceReadinessReport
import com.example.data.model.ExactFlashMatch
import com.example.data.model.RootEngine
import java.util.Locale

enum class CompatibilityStatus(val label: String) {
    VERIFIED("VERIFIED"),
    PROBABLE("PROBABLE MATCH"),
    UNKNOWN("UNKNOWN"),
    INCOMPATIBLE("INCOMPATIBLE")
}

data class CompatibilityCheckItem(
    val id: String,
    val title: String,
    val category: String,
    val status: CompatibilityStatus,
    val reason: String,
    val warnings: List<String>,
    val missingRequirements: List<String>,
    val sourceUrl: String? = null
)

data class CompatibilityReport(
    val deviceSummary: String,
    val fingerprintSummary: String,
    val androidLabel: String,
    val kernelLabel: String,
    val abiLabel: String,
    val freeStorageGb: Double,
    val items: List<CompatibilityCheckItem>,
    val verifiedCount: Int,
    val probableCount: Int,
    val unknownCount: Int
)

/**
 * Integrates [ExactFileMatcher], [SuCompatibilityMatrix], and [DeviceReadinessReport]
 * to evaluate compatibility honestly. Model match alone NEVER marks an item VERIFIED.
 */
object CompatibilityCheckerEngine {

    fun evaluate(
        report: DeviceReadinessReport?,
        exactMatch: ExactFlashMatch?,
        selectedEngine: RootEngine,
        customSpecQuery: String = "",
        buildFingerprint: String = Build.FINGERPRINT ?: "Unknown",
        productName: String = Build.PRODUCT ?: "Unknown"
    ): CompatibilityReport {
        val sdk = report?.sdkInt ?: Build.VERSION.SDK_INT
        val release = report?.androidVersion ?: Build.VERSION.RELEASE ?: "Unknown"
        val abi = report?.primaryAbi ?: Build.SUPPORTED_ABIS.firstOrNull().orEmpty().ifBlank { "unknown" }
        val kernel = report?.kernelVersion ?: System.getProperty("os.version") ?: "Unknown"
        val freeGb = report?.freeStorageGb ?: 0.0
        val suMatrix = SuCompatibilityMatrix.evaluate(
            sdkInt = sdk,
            androidRelease = release,
            primaryAbi = abi,
            kernelRelease = kernel,
            selinuxMode = "Read-only",
            isAbDevice = exactMatch?.isGkiLikely == true
        )

        val items = mutableListOf<CompatibilityCheckItem>()

        // 1. Root Engine evaluations reusing SuCompatibilityMatrix
        suMatrix.entries.forEach { entry ->
            val warnings = mutableListOf<String>()
            val missing = mutableListOf<String>()
            if (freeGb < 2.0) {
                warnings += "Low free storage (${String.format(Locale.US, "%.1f GB", freeGb)}); keep >= 2 GB free for images."
            }
            val status = when (entry.fit) {
                SuFitLevel.UNSUPPORTED -> {
                    missing += "Hardware/OS requirement not met ($abi, kernel $kernel, API $sdk)."
                    CompatibilityStatus.INCOMPATIBLE
                }
                SuFitLevel.PARTIAL -> {
                    warnings += "Requires manual verification of exact firmware & kernel build."
                    CompatibilityStatus.UNKNOWN
                }
                SuFitLevel.FIT -> {
                    if (entry.engineName.contains("KernelSU", ignoreCase = true) && suMatrix.isGkiKernel) {
                        // Still PROBABLE unless KMI + exact stock boot verified manually
                        warnings += "Verify exact KMI (${suMatrix.detectedKmi}) and unlocked bootloader before flashing."
                        CompatibilityStatus.PROBABLE
                    } else if (entry.engineName.contains("maestro-su", ignoreCase = true) && sdk >= 24) {
                        CompatibilityStatus.PROBABLE
                    } else {
                        warnings += "Bootloader unlock state & exact stock image match cannot be verified automatically without flashing checks."
                        CompatibilityStatus.PROBABLE
                    }
                }
            }
            items += CompatibilityCheckItem(
                id = "engine_${entry.engineName.lowercase(Locale.US).replace(" ", "_")}",
                title = "${entry.engineName} (${entry.targetImage})",
                category = "Root Engine",
                status = status,
                reason = entry.reason,
                warnings = warnings,
                missingRequirements = missing,
                sourceUrl = when {
                    entry.engineName.contains("Magisk", ignoreCase = true) -> RootEngine.MAGISK.repoUrl
                    entry.engineName.contains("KernelSU", ignoreCase = true) -> RootEngine.KERNELSU.repoUrl
                    entry.engineName.contains("APatch", ignoreCase = true) -> RootEngine.APATCH.repoUrl
                    else -> null
                }
            )
        }

        // 2. Guide / Target Partition Profile reusing ExactFileMatcher
        if (exactMatch != null) {
            val isGeneric = exactMatch.oemFamily.contains("Generic", ignoreCase = true) ||
                exactMatch.confidenceLabel.contains("EMULATOR", ignoreCase = true)
            val hasFullIdentity = report != null &&
                report.deviceCode.isNotBlank() &&
                report.model.isNotBlank() &&
                exactMatch.exactBuildId.isNotBlank() &&
                exactMatch.exactBuildId != "UNKNOWN"
            val partitionStatus = when {
                isGeneric -> CompatibilityStatus.UNKNOWN
                hasFullIdentity && exactMatch.detectedKmi != null -> CompatibilityStatus.PROBABLE
                hasFullIdentity -> CompatibilityStatus.PROBABLE
                else -> CompatibilityStatus.UNKNOWN
            }
            items += CompatibilityCheckItem(
                id = "guide_${selectedEngine.name.lowercase(Locale.US)}",
                title = "${exactMatch.oemFamily} Partition Guide (${exactMatch.exactTargetPartition})",
                category = "Guide & Firmware",
                status = partitionStatus,
                reason = exactMatch.matchReason,
                warnings = buildList {
                    add("Model/codename match alone does not verify an external file — always compare exact build ID (${exactMatch.exactBuildId}) and SHA-256.")
                    if (isGeneric) add("Generic/emulator profile detected; confirm /dev/block/by-name manually.")
                },
                missingRequirements = if (isGeneric) listOf("OEM-specific build fingerprint match") else emptyList(),
                sourceUrl = exactMatch.officialLinks.firstOrNull()?.url
            )
        }

        // 3. Recovery / Custom ROM note (never blindly verified from model alone)
        val codename = report?.deviceCode ?: "unknown"
        items += CompatibilityCheckItem(
            id = "recovery_twrp",
            title = "Custom Recovery (TWRP / LineageOS Recovery)",
            category = "Recovery",
            status = CompatibilityStatus.UNKNOWN,
            reason = "Codename '$codename' / product '$productName' identified locally, but official recovery builds require online codename + build verification.",
            warnings = listOf(
                "Model match alone is NOT sufficient to verify recovery compatibility.",
                "Always check the official TWRP/LineageOS device page and verify checksums."
            ),
            missingRequirements = listOf("Verified official device maintainer build matching exact codename '$codename'"),
            sourceUrl = "https://twrp.me/Devices/"
        )

        // 4. Optional custom resource/module text evaluation
        val trimmedQuery = customSpecQuery.trim()
        if (trimmedQuery.isNotEmpty()) {
            items += evaluateCustomResource(
                query = trimmedQuery,
                model = report?.model ?: "",
                codename = codename,
                product = productName,
                fingerprint = buildFingerprint,
                abi = abi,
                sdk = sdk,
                kmi = suMatrix.detectedKmi
            )
        }

        val verified = items.count { it.status == CompatibilityStatus.VERIFIED }
        val probable = items.count { it.status == CompatibilityStatus.PROBABLE }
        val unknown = items.count { it.status == CompatibilityStatus.UNKNOWN }

        return CompatibilityReport(
            deviceSummary = if (report != null) "${report.manufacturer} ${report.model} ($codename)" else "Android ($codename)",
            fingerprintSummary = buildFingerprint,
            androidLabel = "Android $release (API $sdk)",
            kernelLabel = kernel,
            abiLabel = abi,
            freeStorageGb = freeGb,
            items = items,
            verifiedCount = verified,
            probableCount = probable,
            unknownCount = unknown
        )
    }

    /**
     * Evaluates a user-pasted filename/module/recovery string against real device identity.
     * Deliberately requires fingerprint/KMI + ABI/codename evidence before marking VERIFIED;
     * matching model name alone yields PROBABLE or UNKNOWN, never VERIFIED.
     */
    internal fun evaluateCustomResource(
        query: String,
        model: String,
        codename: String,
        product: String,
        fingerprint: String,
        abi: String,
        sdk: Int,
        kmi: String?
    ): CompatibilityCheckItem {
        val q = query.lowercase(Locale.US)
        val matchesCodename = codename.length >= 3 && q.contains(codename.lowercase(Locale.US))
        val matchesModel = model.length >= 3 && q.contains(model.lowercase(Locale.US))
        val matchesProduct = product.length >= 3 && q.contains(product.lowercase(Locale.US))
        val matchesAbi = abi.length >= 3 && q.contains(abi.lowercase(Locale.US))
        val matchesKmi = !kmi.isNullOrBlank() && q.contains(kmi.lowercase(Locale.US))
        val hasWrongArch = listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
            .firstOrNull { arch -> q.contains(arch) && !arch.equals(abi, ignoreCase = true) }

        val minApiHint = Regex("""api[-_ ]?(\d{2})""").find(q)?.groupValues?.get(1)?.toIntOrNull()
        val apiTooOld = minApiHint != null && sdk < minApiHint

        val warnings = mutableListOf<String>()
        val missing = mutableListOf<String>()

        val status = when {
            hasWrongArch != null -> {
                missing += "Resource specifies $hasWrongArch, device primary ABI is $abi."
                CompatibilityStatus.INCOMPATIBLE
            }
            apiTooOld -> {
                missing += "Resource mentions API $minApiHint+, device runs API $sdk."
                CompatibilityStatus.INCOMPATIBLE
            }
            matchesCodename && matchesKmi -> {
                warnings += "Verify SHA-256 checksum & exact firmware patch level before flashing."
                CompatibilityStatus.VERIFIED
            }
            matchesCodename || matchesProduct -> {
                warnings += "Codename/product matched, but KMI/fingerprint & checksum are not verified."
                missing += "Exact build fingerprint / SHA-256 verification"
                CompatibilityStatus.PROBABLE
            }
            matchesModel -> {
                warnings += "Model string matched ONLY — model match alone is NOT verified (regional variants differ)."
                missing += "Codename ('$codename'), ABI/KMI, and build fingerprint verification"
                CompatibilityStatus.UNKNOWN
            }
            matchesAbi || matchesKmi -> {
                warnings += "Architecture/KMI matched, but device codename '$codename' was not found in the query."
                missing += "Device-specific codename & firmware match"
                CompatibilityStatus.UNKNOWN
            }
            else -> {
                missing += "No matching codename, ABI, KMI, or fingerprint found in '$query'."
                CompatibilityStatus.UNKNOWN
            }
        }

        return CompatibilityCheckItem(
            id = "custom_query",
            title = "Custom Spec Check: $query",
            category = "Custom Check",
            status = status,
            reason = "Compared against codename='$codename', model='$model', ABI='$abi', KMI='${kmi ?: "none"}', API $sdk, fingerprint='${fingerprint.take(36)}'.",
            warnings = warnings,
            missingRequirements = missing
        )
    }
}
