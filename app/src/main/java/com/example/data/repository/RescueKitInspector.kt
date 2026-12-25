package com.example.data.repository

import com.example.data.model.DeviceReadinessReport
import com.example.data.model.OfficialSourceLink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URLEncoder
import java.util.Locale

data class BootRescueTelemetry(
    val activeSlot: String,
    val abUpdateSupported: String,
    val dynamicPartitions: String,
    val verifiedBootState: String,
    val vbmetaDeviceState: String,
    val flashLocked: String,
    val cryptoState: String,
    val trebleEnabled: String,
    val deviceCodename: String,
    val targetPartition: String,
    val isSamsung: Boolean,
    val oemModeSummary: String,
    val recommendedSlotForFallback: String
)

data class RescueCommandItem(
    val id: String,
    val title: String,
    val badge: String,
    val command: String,
    val note: String,
    val isWarning: Boolean = false
)

object RescueKitInspector {

    suspend fun probeBootTelemetry(report: DeviceReadinessReport?): BootRescueTelemetry =
        withContext(Dispatchers.IO) {
            val slotSuffix = readProp("ro.boot.slot_suffix")
            val abUpdate = readProp("ro.build.ab_update")
            val dynamicParts = readProp("ro.boot.dynamic_partitions")
            val verifiedBoot = readProp("ro.boot.verifiedbootstate")
            val vbmetaState = readProp("ro.boot.vbmeta.device_state")
            val flashLocked = readProp("ro.boot.flash.locked")
            val cryptoState = readProp("ro.crypto.state")
            val treble = readProp("ro.treble.enabled")
            val propDevice = readProp("ro.product.device")

            val manufacturer = (report?.manufacturer ?: "").lowercase(Locale.ROOT)
            val isSamsung = manufacturer.contains("samsung")
            val cleanSlot = slotSuffix.ifBlank { "not reported" }
            val fallbackSlot = when (slotSuffix.lowercase(Locale.ROOT)) {
                "_a" -> "b"
                "_b" -> "a"
                else -> "a"
            }

            val rawTarget = report?.likelyTargetPartition?.removeSuffix(".img")
                ?.takeIf { it.isNotBlank() } ?: "init_boot"
            val targetPartition = when {
                rawTarget.contains("init_boot", ignoreCase = true) -> "init_boot"
                rawTarget.contains("recovery", ignoreCase = true) -> "recovery"
                else -> "boot"
            }

            val oemModeSummary = when {
                isSamsung -> "Odin / Download Mode (Vol Up + Vol Down + USB)"
                manufacturer.contains("google") -> "Fastboot Mode (Power + Vol Down)"
                manufacturer.contains("xiaomi") || manufacturer.contains("redmi") || manufacturer.contains("poco") ->
                    "Fastboot Mode (Power + Vol Down) / MiFlash"
                manufacturer.contains("oneplus") || manufacturer.contains("oppo") || manufacturer.contains("realme") ->
                    "Fastboot Mode (Vol Up + Vol Down + Power)"
                manufacturer.contains("motorola") -> "Fastboot Mode (Power + Vol Down)"
                else -> "Standard Fastboot / Bootloader Mode"
            }

            BootRescueTelemetry(
                activeSlot = cleanSlot,
                abUpdateSupported = formatBoolProp(abUpdate),
                dynamicPartitions = formatBoolProp(dynamicParts),
                verifiedBootState = verifiedBoot.ifBlank { "unknown" },
                vbmetaDeviceState = vbmetaState.ifBlank { "unknown" },
                flashLocked = when (flashLocked) {
                    "1" -> "locked (1)"
                    "0" -> "unlocked (0)"
                    else -> "not reported"
                },
                cryptoState = cryptoState.ifBlank { "unknown" },
                trebleEnabled = formatBoolProp(treble),
                deviceCodename = propDevice.ifBlank { report?.deviceCode ?: "device" },
                targetPartition = targetPartition,
                isSamsung = isSamsung,
                oemModeSummary = oemModeSummary,
                recommendedSlotForFallback = fallbackSlot
            )
        }

    fun buildRescueCommands(
        telemetry: BootRescueTelemetry,
        selectedSlot: String
    ): List<RescueCommandItem> {
        val slotSuffix = when (selectedSlot) {
            "_a" -> "_a"
            "_b" -> "_b"
            else -> ""
        }
        val targetWithSlot = "${telemetry.targetPartition}$slotSuffix"
        val vbmetaWithSlot = "vbmeta$slotSuffix"
        val flipSlot = when (selectedSlot) {
            "_a" -> "b"
            "_b" -> "a"
            else -> telemetry.recommendedSlotForFallback
        }

        val items = mutableListOf(
            RescueCommandItem(
                id = "restore_stock",
                title = "Restore Stock ${telemetry.targetPartition}.img",
                badge = "UNBRICK",
                command = "fastboot flash $targetWithSlot stock_${telemetry.targetPartition}.img",
                note = "Flashes the unmodified stock image from your exact build back to $targetWithSlot to escape bootloops."
            ),
            RescueCommandItem(
                id = "temp_boot",
                title = "Safe Test Boot (No Flash)",
                badge = "SAFE TEST",
                command = "fastboot boot stock_boot.img",
                note = "Boots a stock kernel image into RAM once without modifying partitions (supported on most non-Samsung devices)."
            ),
            RescueCommandItem(
                id = "switch_slot",
                title = "Switch Active A/B Slot",
                badge = "A/B SLOT",
                command = "fastboot set_active $flipSlot",
                note = "Switches the device to slot _$flipSlot — useful if a bad flash or OTA only affected the current slot."
            ),
            RescueCommandItem(
                id = "disable_modules_adb",
                title = "Disable Bootloop Modules via ADB",
                badge = "MODULE FIX",
                command = "adb wait-for-device shell \"su -c 'touch /data/adb/maestro/modules/disable; magisk --remove-modules'\"",
                note = "Disables maestro-su modules or removes Magisk modules as soon as early ADB comes up during boot."
            ),
            RescueCommandItem(
                id = "disable_vbmeta",
                title = "Disable AVB / Verified Boot",
                badge = "ADVANCED",
                command = "fastboot flash $vbmetaWithSlot --disable-verity --disable-verification vbmeta.img",
                note = "Only use when a custom recovery/ROM explicitly requires AVB disabled. Keep a copy of stock vbmeta.img.",
                isWarning = true
            ),
            RescueCommandItem(
                id = "fastboot_diag",
                title = "Fastboot State Diagnostics",
                badge = "READ-ONLY",
                command = "fastboot getvar current-slot && fastboot getvar unlocked && fastboot getvar is-userspace",
                note = "Verifies active slot, bootloader unlock state, and whether you are in fastbootd or bootloader fastboot."
            )
        )

        if (telemetry.isSamsung) {
            items.add(
                0,
                RescueCommandItem(
                    id = "samsung_odin",
                    title = "Samsung Download Mode Check (Heimdall)",
                    badge = "SAMSUNG",
                    command = "heimdall detect && heimdall print-pit --no-reboot",
                    note = "Samsung devices do not support fastboot flash. Use Odin (Windows) or Heimdall (Linux/macOS) with official AP/BL/CP/CSC tarballs.",
                    isWarning = true
                )
            )
        }

        return items
    }

    fun buildOemRescueLinks(report: DeviceReadinessReport?): List<OfficialSourceLink> {
        val mfg = (report?.manufacturer ?: "").lowercase(Locale.ROOT)
        val model = report?.model ?: "Android"
        val code = report?.deviceCode ?: "device"
        val query = URLEncoder.encode("$model $code stock firmware unbrick", "UTF-8")

        val links = mutableListOf<OfficialSourceLink>()

        when {
            mfg.contains("google") -> {
                links.add(
                    OfficialSourceLink(
                        title = "Google Pixel Factory Images",
                        subtitle = "Official signed stock images for $code",
                        url = "https://developers.google.com/android/images#$code"
                    )
                )
                links.add(
                    OfficialSourceLink(
                        title = "Android Flash Tool (Official)",
                        subtitle = "Browser-based stock recovery flasher",
                        url = "https://flash.android.com/welcome"
                    )
                )
            }
            mfg.contains("samsung") -> {
                links.add(
                    OfficialSourceLink(
                        title = "SamFW Stock Firmware Search",
                        subtitle = "Official Odin tar.md5 lookup for $model",
                        url = "https://samfw.com/firmware/${URLEncoder.encode(model, "UTF-8")}"
                    )
                )
            }
            mfg.contains("xiaomi") || mfg.contains("redmi") || mfg.contains("poco") -> {
                links.add(
                    OfficialSourceLink(
                        title = "Xiaomi ROM Archive (XM Firmware)",
                        subtitle = "Fastboot .tgz packages for $code",
                        url = "https://xmfirmwareupdater.com/miui/${URLEncoder.encode(code.lowercase(Locale.ROOT), "UTF-8")}/"
                    )
                )
            }
            mfg.contains("oneplus") -> {
                links.add(
                    OfficialSourceLink(
                        title = "OnePlus Official Support",
                        subtitle = "Official software & recovery portal",
                        url = "https://service.oneplus.com/"
                    )
                )
            }
            mfg.contains("motorola") -> {
                links.add(
                    OfficialSourceLink(
                        title = "Motorola Software Fix (RSA)",
                        subtitle = "Official rescue & stock firmware tool",
                        url = "https://en-us.support.motorola.com/app/softwarefix"
                    )
                )
            }
        }

        links.add(
            OfficialSourceLink(
                title = "Google Platform-Tools (Official)",
                subtitle = "Latest ADB & Fastboot binaries",
                url = "https://developer.android.com/tools/releases/platform-tools"
            )
        )
        links.add(
            OfficialSourceLink(
                title = "XDA Unbrick & Stock Search",
                subtitle = "Community rescue guides for $model ($code)",
                url = "https://xdaforums.com/search/1/?q=$query"
            )
        )
        return links
    }

    private fun readProp(name: String): String {
        return try {
            val proc = ProcessBuilder("getprop", name)
                .redirectErrorStream(true)
                .start()
            try {
                val out = proc.inputStream.bufferedReader().use { it.readText().trim() }
                if (!proc.waitForCompat(4L)) {
                    proc.destroyCompat()
                    return ""
                }
                out
            } finally {
                proc.destroyCompat()
            }
        } catch (_: Exception) {
            ""
        }
    }

    private fun formatBoolProp(value: String): String = when (value.lowercase(Locale.ROOT)) {
        "true", "1" -> "enabled"
        "false", "0" -> "disabled"
        else -> "not reported"
    }
}
