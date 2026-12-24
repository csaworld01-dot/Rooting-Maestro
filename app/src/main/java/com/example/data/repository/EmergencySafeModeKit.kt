package com.example.data.repository

import java.util.Locale

enum class RecoveryScenario(val label: String, val summary: String) {
    BAD_MODULE(
        label = "Bad Module Bootloop",
        summary = "Device loops after installing or updating a Magisk/KSU/Maestro module."
    ),
    STUCK_LOGO(
        label = "Stuck on Boot Logo",
        summary = "Phone freezes on OEM splash logo after flashing or tweaking system props."
    ),
    BROKEN_BOOT(
        label = "Bad boot / init_boot",
        summary = "Patched image doesn't match firmware/KMI and crashes immediately."
    ),
    OTA_LOST_ROOT(
        label = "Lost Root After OTA",
        summary = "System update overwrote the active slot's ramdisk; safe restore steps."
    )
}

data class HardwareKeyCombo(
    val oemName: String,
    val safeModeCombo: String,
    val recoveryCombo: String,
    val bootloaderCombo: String
)

data class EmergencyKitPlan(
    val scenario: RecoveryScenario,
    val hardwareKeys: HardwareKeyCombo,
    val steps: List<String>,
    val primaryCommand: String,
    val rescueShellScript: String
)

/**
 * Life Saver Feature 6: Magisk / KSU / Maestro Module Emergency Safe-Mode Kit Builder.
 * Pure local generator — produces tailored ADB/Fastboot recovery commands, shell scripts,
 * and OEM-matched hardware key combos without touching device partitions.
 */
object EmergencySafeModeKit {

    fun buildPlan(
        scenario: RecoveryScenario,
        manufacturer: String,
        targetPartition: String,
        activeSlotSuffix: String,
        moduleIdRaw: String = ""
    ): EmergencyKitPlan {
        val safeModuleId = moduleIdRaw.trim().replace(Regex("[^A-Za-z0-9._-]"), "")
        val slot = activeSlotSuffix.trim()
        val flashedPart = if (slot.isNotBlank()) "${targetPartition}${slot}" else targetPartition
        val otherSlot = when (slot) {
            "_a" -> "b"
            "_b" -> "a"
            else -> ""
        }
        val keys = hardwareCombosForOem(manufacturer)

        return when (scenario) {
            RecoveryScenario.BAD_MODULE -> {
                val targetDisable = if (safeModuleId.isNotEmpty()) {
                    "touch /data/adb/modules/$safeModuleId/disable && rm -rf /data/adb/modules/$safeModuleId/update"
                } else {
                    "magisk --remove-modules"
                }
                val primary = if (safeModuleId.isNotEmpty()) {
                    "adb wait-for-device shell \"touch /data/adb/modules/$safeModuleId/disable\""
                } else {
                    "adb wait-for-device shell magisk --remove-modules"
                }
                val script = buildString {
                    appendLine("#!/bin/sh")
                    appendLine("# Rooting Maestro v1.3.8c.1 — Module Emergency Disable Script")
                    appendLine("echo 'Waiting for ADB recovery/boot connection...'")
                    appendLine("adb wait-for-device")
                    if (safeModuleId.isNotEmpty()) {
                        appendLine("adb shell \"su -c 'touch /data/adb/modules/$safeModuleId/disable'\"")
                        appendLine("adb shell \"su -c 'touch /data/adb/maestro/modules/$safeModuleId/disable 2>/dev/null || true'\"")
                    } else {
                        appendLine("adb shell \"magisk --remove-modules\" || true")
                        appendLine("adb shell \"su -c 'for d in /data/adb/modules/*; do [ -d \\\"${'$'}d\\\" ] && touch \\\"${'$'}d/disable\\\"; done'\"")
                    }
                    appendLine("adb reboot")
                }
                EmergencyKitPlan(
                    scenario = scenario,
                    hardwareKeys = keys,
                    steps = listOf(
                        "Try booting Android Safe Mode first (${keys.safeModeCombo}) — Magisk & KSU auto-disable all modules in Safe Mode.",
                        "Or connect USB and run the ADB command below while the phone starts booting.",
                        "Targeted fallback: $targetDisable"
                    ),
                    primaryCommand = primary,
                    rescueShellScript = script.trimEnd()
                )
            }
            RecoveryScenario.STUCK_LOGO -> {
                val primary = if (otherSlot.isNotEmpty()) {
                    "fastboot set_active $otherSlot && fastboot reboot"
                } else {
                    "fastboot flash $flashedPart stock_${targetPartition}.img && fastboot reboot"
                }
                val script = buildString {
                    appendLine("#!/bin/sh")
                    appendLine("# Rooting Maestro v1.3.8c.1 — Stuck Logo Recovery Script")
                    if (otherSlot.isNotEmpty()) {
                        appendLine("fastboot getvar current-slot")
                        appendLine("fastboot set_active $otherSlot")
                    } else {
                        appendLine("fastboot flash $flashedPart stock_${targetPartition}.img")
                    }
                    appendLine("fastboot reboot")
                }
                EmergencyKitPlan(
                    scenario = scenario,
                    hardwareKeys = keys,
                    steps = listOf(
                        "Force reboot into Bootloader/Fastboot (${keys.bootloaderCombo}).",
                        if (otherSlot.isNotEmpty()) "Switch active slot back to '$otherSlot' to boot the previous intact OS slot."
                        else "Flash your unmodified stock_${targetPartition}.img (never wipe userdata unless instructed).",
                        "Once booted, disable the last installed module before switching slots back."
                    ),
                    primaryCommand = primary,
                    rescueShellScript = script.trimEnd()
                )
            }
            RecoveryScenario.BROKEN_BOOT -> {
                val primary = "fastboot flash $flashedPart stock_${targetPartition}.img && fastboot reboot"
                val script = buildString {
                    appendLine("#!/bin/sh")
                    appendLine("# Rooting Maestro v1.3.8c.1 — Stock $targetPartition Restore")
                    appendLine("fastboot devices")
                    appendLine("fastboot flash $flashedPart stock_${targetPartition}.img")
                    appendLine("# Uncomment ONLY if you previously flashed custom vbmeta:")
                    appendLine("# fastboot flash vbmeta stock_vbmeta.img")
                    appendLine("fastboot reboot")
                }
                EmergencyKitPlan(
                    scenario = scenario,
                    hardwareKeys = keys,
                    steps = listOf(
                        "Enter Bootloader/Fastboot (${keys.bootloaderCombo}).",
                        "Restore your exact unmodified stock_${targetPartition}.img backed up from Partition Vault or OEM firmware.",
                        "Double-check firmware build ID & KMI match before re-patching."
                    ),
                    primaryCommand = primary,
                    rescueShellScript = script.trimEnd()
                )
            }
            RecoveryScenario.OTA_LOST_ROOT -> {
                val primary = "adb reboot bootloader"
                val script = buildString {
                    appendLine("#!/bin/sh")
                    appendLine("# Rooting Maestro v1.3.8c.1 — Post-OTA Re-Root Checklist")
                    appendLine("adb shell getprop ro.build.display.id")
                    appendLine("adb shell getprop ro.boot.slot_suffix")
                    appendLine("adb shell uname -r")
                    appendLine("# 1) Extract new OTA stock_${targetPartition}.img")
                    appendLine("# 2) Patch it in Magisk/KSU/APatch")
                    appendLine("# 3) fastboot flash $flashedPart patched_${targetPartition}.img")
                    appendLine("# 4) fastboot reboot")
                }
                EmergencyKitPlan(
                    scenario = scenario,
                    hardwareKeys = keys,
                    steps = listOf(
                        "Never flash an old pre-OTA patched_${targetPartition}.img — it can break Wi-Fi, sensors, or boot.",
                        "Extract the NEW ${targetPartition}.img matching your updated build ID.",
                        "Back up stock first in Partition Vault, then patch and flash to $flashedPart."
                    ),
                    primaryCommand = primary,
                    rescueShellScript = script.trimEnd()
                )
            }
        }
    }

    fun hardwareCombosForOem(manufacturer: String): HardwareKeyCombo {
        val m = manufacturer.lowercase(Locale.US)
        return when {
            m.contains("samsung") -> HardwareKeyCombo(
                oemName = "Samsung Galaxy",
                safeModeCombo = "Hold Vol Down once the Samsung logo appears until lockscreen",
                recoveryCombo = "Connect USB to PC, hold Vol Up + Power until Recovery",
                bootloaderCombo = "Power off, hold Vol Up + Vol Down & plug USB into PC (Download Mode)"
            )
            m.contains("google") || m.contains("pixel") -> HardwareKeyCombo(
                oemName = "Google Pixel",
                safeModeCombo = "Hold Vol Down after Google logo animates",
                recoveryCombo = "Fastboot Mode → Vol keys to Recovery Mode → Power",
                bootloaderCombo = "Power off, hold Vol Down + Power"
            )
            m.contains("oneplus") || m.contains("oppo") || m.contains("realme") -> HardwareKeyCombo(
                oemName = "OnePlus / OPPO / realme",
                safeModeCombo = "Hold Vol Down during boot animation",
                recoveryCombo = "Power off, hold Vol Down + Power",
                bootloaderCombo = "Power off, hold Vol Up + Vol Down + Power (or adb reboot bootloader)"
            )
            m.contains("xiaomi") || m.contains("redmi") || m.contains("poco") -> HardwareKeyCombo(
                oemName = "Xiaomi / Redmi / POCO",
                safeModeCombo = "Hold Vol Down on MIUI/HyperOS logo",
                recoveryCombo = "Power off, hold Vol Up + Power",
                bootloaderCombo = "Power off, hold Vol Down + Power (Fastboot)"
            )
            m.contains("motorola") -> HardwareKeyCombo(
                oemName = "Motorola",
                safeModeCombo = "Hold Vol Down during boot animation",
                recoveryCombo = "Bootloader → Vol to Recovery Mode → Power",
                bootloaderCombo = "Power off, hold Vol Down + Power"
            )
            m.contains("nothing") -> HardwareKeyCombo(
                oemName = "Nothing Phone",
                safeModeCombo = "Hold Vol Down on Nothing logo",
                recoveryCombo = "Fastboot → Vol to Recovery Mode → Power",
                bootloaderCombo = "Power off, hold Vol Down + Power"
            )
            else -> HardwareKeyCombo(
                oemName = manufacturer.ifBlank { "Android Device" },
                safeModeCombo = "Hold Vol Down during boot animation after splash logo",
                recoveryCombo = "Power off, hold Vol Up + Power (varies by OEM)",
                bootloaderCombo = "Power off, hold Vol Down + Power (or adb reboot bootloader)"
            )
        }
    }
}
