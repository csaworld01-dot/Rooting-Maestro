package com.example.data.repository

import com.example.data.model.CommandCategory
import com.example.data.model.CommandSnippet
import com.example.data.model.GuideCommand
import com.example.data.model.GuideStep
import com.example.data.model.PartitionInfo
import com.example.data.model.RiskLevel
import com.example.data.model.RootPhase
import com.example.data.model.SafetyNotice
import com.example.data.model.TroubleshootingItem

object GuideContentRepository {

    val guideSteps: List<GuideStep> = listOf(
        GuideStep(
            id = "step_backup",
            stepNumber = 1,
            biosMenuCode = "01. BACKUP",
            title = "Back Up Data & Install Platform Tools",
            shortTitle = "Backup & Tools",
            phase = RootPhase.PREP,
            risk = RiskLevel.LOW,
            estimatedMinutes = 15,
            summary = "Unlocking a bootloader performs a mandatory factory reset. Save all photos, chats, 2FA seeds, and install official Android SDK Platform Tools on your computer.",
            details = listOf(
                "Back up photos, contacts, SMS, authenticator apps (Authy/Aegis/Google Authenticator), and WhatsApp/Signal chats off-device.",
                "Charge your phone to at least 75% and use a reliable data-capable USB cable plugged directly into a rear motherboard port (avoid USB hubs).",
                "Download official Android SDK Platform Tools (adb and fastboot) directly from developer.android.com on Windows, macOS, or Linux.",
                "On Windows, install your OEM's official USB/Fastboot drivers so the device enumerates cleanly in bootloader mode."
            ),
            warning = "Skipping backups will cause permanent data loss when the bootloader unlocks.",
            tip = "Test your cable right now by verifying ADB lists your device serial number.",
            commands = listOf(
                GuideCommand("Check Platform Tools version", "fastboot --version", "Confirm version 34.0+ for modern dynamic partitions."),
                GuideCommand("Verify ADB connection", "adb devices", "Device should appear with status 'device', not 'unauthorized'.")
            )
        ),
        GuideStep(
            id = "step_oem_unlock",
            stepNumber = 2,
            biosMenuCode = "02. OEM_UNLK",
            title = "Enable Developer Options & OEM Unlocking",
            shortTitle = "OEM Unlocking",
            phase = RootPhase.PREP,
            risk = RiskLevel.LOW,
            estimatedMinutes = 3,
            summary = "Authorize USB debugging and permit bootloader unlocking inside Android's hidden Developer Options menu.",
            details = listOf(
                "Open Settings → About phone → tap 'Build number' 7 times until Developer Options unlocks.",
                "Go to Settings → System → Developer options and toggle on 'OEM unlocking' (requires active internet connection on most phones).",
                "Toggle on 'USB debugging' and accept the RSA key fingerprint dialog on the phone when connecting to your PC.",
                "Note: Carrier-locked devices (e.g., some US Verizon/AT&T models) permanently gray out OEM unlocking. Xiaomi requires Mi Unlock wait periods."
            ),
            warning = "If 'OEM unlocking' is grayed out or missing, stop — do not attempt to flash any images.",
            tip = "Remove your lock-screen PIN/Google account temporarily only if your specific OEM guide requests it to prevent FRP lockouts."
        ),
        GuideStep(
            id = "step_identify_partition",
            stepNumber = 3,
            biosMenuCode = "03. PART_ID",
            title = "Identify Target Partition (boot vs init_boot)",
            shortTitle = "Find Partition",
            phase = RootPhase.PREP,
            risk = RiskLevel.MODERATE,
            estimatedMinutes = 5,
            summary = "Modern Android 13+ devices moved the ramdisk out of boot.img into a dedicated init_boot.img partition. Patching the wrong partition causes bootloops or fails to root.",
            details = listOf(
                "Devices launched with Android 13 (API 33) or newer using GKI (Generic Kernel Image) almost always require patching init_boot.img for ramdisk-based systemless root.",
                "Devices launched with Android 12 or older typically keep the ramdisk inside boot.img.",
                "Some legacy devices without ramdisk in boot use recovery.img, while KernelSU / APatch workflows target the GKI kernel inside boot.img directly.",
                "Check the Device Inspector tab in Rooting Maestro to see the recommended target partition for your detected Android API level."
            ),
            tip = "Always verify your exact device codename on official documentation before extracting firmware images.",
            commands = listOf(
                GuideCommand("Check active A/B slot", "fastboot getvar current-slot", "Returns 'a' or 'b' on seamless-update devices."),
                GuideCommand("Check ramdisk / init_boot presence", "adb shell ls -l /dev/block/by-name/ | grep boot", "Lists exact boot, init_boot, and vendor_boot partitions.")
            )
        ),
        GuideStep(
            id = "step_extract_stock",
            stepNumber = 4,
            biosMenuCode = "04. IMG_EXTR",
            title = "Obtain Matching Stock Firmware & Extract Image",
            shortTitle = "Stock Firmware",
            phase = RootPhase.PREP,
            risk = RiskLevel.MODERATE,
            estimatedMinutes = 10,
            summary = "Download the exact factory firmware matching your device's currently installed build number and extract the untouched stock image.",
            details = listOf(
                "Verify your exact build number under Settings → About phone → Build number.",
                "Download the official factory image or full OTA ZIP from your manufacturer (Google Pixel Factory Images, Nothing/OnePlus OTA, Samsung Odin firmware, etc.).",
                "Extract init_boot.img (or boot.img) from the archive. If the OTA contains payload.bin, extract it using payload-dumper-go.",
                "Keep a second unmodified copy of the stock image on your computer! It is your instant rescue file if anything goes wrong."
            ),
            warning = "Never flash a boot image from a different build number, carrier variant, or older security patch — anti-rollback protection can brick devices.",
            commands = listOf(
                GuideCommand("Read current build fingerprint", "adb shell getprop ro.build.display.id", "Match this string verbatim when downloading firmware."),
                GuideCommand("Push stock image to phone", "adb push init_boot.img /sdcard/Download/", "Transfers the raw image so the root manager app can patch it.")
            )
        ),
        GuideStep(
            id = "step_unlock_bootloader",
            stepNumber = 5,
            biosMenuCode = "05. UNLK_BL",
            title = "Unlock the Bootloader via Fastboot",
            shortTitle = "Unlock BL",
            phase = RootPhase.UNLOCK,
            risk = RiskLevel.CRITICAL,
            estimatedMinutes = 5,
            summary = "Boot into bootloader mode and issue the unlock command. This clears user data and enables flashing custom-signed boot images.",
            details = listOf(
                "Reboot your device into bootloader/fastboot mode using ADB or the hardware button combo (often Power + Volume Down).",
                "Verify the computer detects the device with 'fastboot devices'.",
                "Run 'fastboot flashing unlock' (modern devices) or 'fastboot oem unlock' (older devices).",
                "Confirm the warning on your phone screen using the Volume and Power keys. The device will wipe userdata and reboot to initial setup.",
                "After rebooting, re-enable USB Debugging in Developer Options so you can copy the patched image back."
            ),
            warning = "THIS WIPES ALL USER DATA. Booting with an unlocked bootloader shows a brief verification warning screen on every startup — this is normal.",
            commands = listOf(
                GuideCommand("Reboot to Bootloader", "adb reboot bootloader", "Switches device from Android OS into fastboot mode."),
                GuideCommand("Verify Fastboot link", "fastboot devices", "Must print your serial number followed by 'fastboot'."),
                GuideCommand("Unlock Bootloader (modern)", "fastboot flashing unlock", "Triggers on-screen confirmation and wipes userdata.")
            )
        ),
        GuideStep(
            id = "step_patch_image",
            stepNumber = 6,
            biosMenuCode = "06. PATCH_IMG",
            title = "Patch Image with Systemless Manager",
            shortTitle = "Patch Image",
            phase = RootPhase.PATCH,
            risk = RiskLevel.MODERATE,
            estimatedMinutes = 4,
            summary = "Use an open-source systemless root manager (such as Magisk, KernelSU, or APatch) to inject the root daemon into the ramdisk without altering /system.",
            details = listOf(
                "Why Systemless? Classic rooting modified /system directly, breaking dm-verity and OTAs. Systemless root leaves /system, /vendor, and /product byte-for-byte untouched, mounting overlays from /data at boot.",
                "Install the official release APK of your chosen open-source manager (always download from official GitHub Releases — never third-party mirror sites).",
                "In Magisk: Tap Install → 'Select and Patch a File' → choose the stock init_boot.img (or boot.img) you pushed to Downloads.",
                "In KernelSU / APatch: Follow the matching KMI/GKI kernel patching workflow for your exact kernel version.",
                "Wait for 'All done!' and pull the newly generated patched image back to your PC platform-tools folder."
            ),
            tip = "Note the exact output filename (e.g., magisk_patched-xxxxx_abcde.img) inside /sdcard/Download/.",
            commands = listOf(
                GuideCommand("List patched images", "adb shell ls -lt /sdcard/Download/*.img", "Finds the newest patched output filename."),
                GuideCommand("Pull patched image to PC", "adb pull /sdcard/Download/magisk_patched.img .", "Replace filename with your exact generated image name.")
            )
        ),
        GuideStep(
            id = "step_flash_patched",
            stepNumber = 7,
            biosMenuCode = "07. FLASH_IMG",
            title = "Test-Boot or Flash the Patched Image",
            shortTitle = "Flash Image",
            phase = RootPhase.PATCH,
            risk = RiskLevel.HIGH,
            estimatedMinutes = 5,
            summary = "Flash the patched image to the matching partition via fastboot. On supported devices, always test with 'fastboot boot' first when possible.",
            details = listOf(
                "Reboot back to bootloader mode using 'adb reboot bootloader'.",
                "Optional safety step (if patching boot.img on supported hardware): Run 'fastboot boot patched_boot.img' to temporarily boot once without writing flash memory.",
                "Flash to the active slot's matching partition: 'fastboot flash init_boot patched.img' (Android 13+ GKI) OR 'fastboot flash boot patched.img' (legacy).",
                "Do NOT re-lock the bootloader while running a patched image — doing so will trigger Android Verified Boot failure and brick/soft-brick the device!",
                "Reboot the device with 'fastboot reboot' and wait patiently for the first boot."
            ),
            warning = "NEVER run 'fastboot flashing lock' with a custom/patched boot image installed.",
            commands = listOf(
                GuideCommand("Flash patched init_boot (Android 13+)", "fastboot flash init_boot magisk_patched.img", "Writes patched ramdisk to the active slot's init_boot."),
                GuideCommand("Flash patched boot (Android 12 & older)", "fastboot flash boot magisk_patched.img", "Use only if your device does not have init_boot."),
                GuideCommand("Reboot into Android", "fastboot reboot", "Exits fastboot mode and boots the systemless environment.")
            )
        ),
        GuideStep(
            id = "step_verify_post",
            stepNumber = 8,
            biosMenuCode = "08. VERIFY",
            title = "Verify Root, Configure Safety & OTA Plan",
            shortTitle = "Verify & Harden",
            phase = RootPhase.POST,
            risk = RiskLevel.LOW,
            estimatedMinutes = 5,
            summary = "Confirm systemless root is active, complete any additional manager setup prompt, and prepare safe rollback habits before installing modules.",
            details = listOf(
                "Launch your root manager app and confirm it reports an active installed version number.",
                "Approve any 'Requires Additional Setup' prompt once and let the device reboot cleanly.",
                "Test read-only verification in ADB shell ('id' after 'su') to confirm uid=0(root) only when explicitly granted.",
                "Only install well-reviewed, open-source modules. Remember: holding Volume Down during boot enters Safe Mode on many managers, disabling all modules automatically.",
                "Before taking future Android OTA updates: restore stock images inside the manager app FIRST, install the OTA, then patch the inactive slot before rebooting!"
            ),
            tip = "Never grant superuser permissions blindly to untrusted apps — treat every root prompt like a BIOS administrator password.",
            commands = listOf(
                GuideCommand("Verify root UID safely", "adb shell su -c id", "Outputs uid=0(root) after you approve the prompt on-screen."),
                GuideCommand("Reboot to Safe Mode if needed", "adb shell su -c \"magisk --remove-modules\"", "Emergency module cleanup when troubleshooting boot issues.")
            )
        )
    ) + fastbootGuideSteps(modelName = "your device", targetPartition = "init_boot.img")

    fun fastbootGuideSteps(
        modelName: String,
        targetPartition: String,
        oemHint: String = "Power + Volume Down"
    ): List<GuideStep> {
        val partName = targetPartition.removeSuffix(".img").ifBlank { "boot" }
        val stockName = if (targetPartition.endsWith(".img")) targetPartition else "$targetPartition.img"
        return listOf(
            GuideStep(
                id = "step_fb_enter",
                stepNumber = 9,
                biosMenuCode = "09. FB_ENTER",
                title = "Enter FASTBOOT Mode Safely",
                shortTitle = "Enter Fastboot",
                phase = RootPhase.FASTBOOT,
                risk = RiskLevel.LOW,
                estimatedMinutes = 2,
                summary = "How to enter bootloader / FASTBOOT mode on $modelName from Android, ADB, or after a 12-bootloop Bootloop Stopper trigger.",
                details = listOf(
                    "Automatic trigger: If the Maestro Bootloop Stopper reaches Stage 3 (12 failed boots by default), $modelName automatically reboots into FASTBOOT mode.",
                    "Hardware button combo: Power off completely (hold Power ~10–15s), then hold $oemHint until the FASTBOOT / Bootloader logo appears.",
                    "Via ADB (when booted or in recovery sideload): Run 'adb reboot bootloader'.",
                    "Connect directly to a PC motherboard USB port using a data-capable cable — avoid USB hubs."
                ),
                tip = "Note: Samsung devices use Download Mode (Odin/Heimdall) instead of standard Android fastboot.",
                commands = listOf(
                    GuideCommand("Reboot into Fastboot (ADB)", "adb reboot bootloader", "Standard bootloader entry command."),
                    GuideCommand("Verify Fastboot link", "fastboot devices", "Must output your serial number followed by 'fastboot'.")
                )
            ),
            GuideStep(
                id = "step_fb_diagnose",
                stepNumber = 10,
                biosMenuCode = "10. FB_DIAG",
                title = "Read Live Fastboot Variables & Lock State",
                shortTitle = "Fastboot Diag",
                phase = RootPhase.FASTBOOT,
                risk = RiskLevel.LOW,
                estimatedMinutes = 2,
                summary = "Inspect bootloader lock status, active A/B slot, product codename, and fastbootd vs bootloader mode before flashing anything.",
                details = listOf(
                    "Check 'product' to confirm your downloaded firmware matches $modelName exactly.",
                    "Check 'current-slot' (a or b) on seamless-update devices so you recover the correct slot.",
                    "Check 'unlocked' — must be 'yes' before flashing custom or modified images.",
                    "Remember: standard bootloader flashes boot/init_boot/vbmeta; dynamic super partitions (system/vendor/product) require 'fastboot reboot fastboot' (fastbootd)."
                ),
                commands = listOf(
                    GuideCommand("Read active slot", "fastboot getvar current-slot", "Returns 'a' or 'b' on A/B devices."),
                    GuideCommand("Read product codename", "fastboot getvar product", "Must match your factory firmware archive."),
                    GuideCommand("Read bootloader & slot info", "fastboot getvar unlocked", "Confirm 'unlocked: yes' before flashing.")
                )
            ),
            GuideStep(
                id = "step_fb_recover",
                stepNumber = 11,
                biosMenuCode = "11. FB_RECOVER",
                title = "Unbrick & Restore Stock Image in Fastboot",
                shortTitle = "Fastboot Rescue",
                phase = RootPhase.FASTBOOT,
                risk = RiskLevel.HIGH,
                estimatedMinutes = 5,
                summary = "Recover from a Stage 3 Bootloop Stopper trip by flashing your clean, backed-up stock '$stockName' (from Partition Vault or factory firmware).",
                details = listOf(
                    "First, try booting clean stock temporarily if supported ('fastboot boot stock_$stockName') to confirm the OS starts without wiping userdata.",
                    "Flash the untouched matching stock partition image: 'fastboot flash $partName $stockName'.",
                    "Never flash a boot/init_boot image from a different build version or security patch level.",
                    "After restoring stock and rebooting cleanly, reset the Bootloop Stopper counter to 0 inside Rooting Maestro → Life Saver."
                ),
                warning = "NEVER run 'fastboot flashing lock' while custom/patched images or unsigned recoveries are installed — it can hard-brick the device.",
                commands = listOf(
                    GuideCommand("Temporary test-boot stock image", "fastboot boot $stockName", "Tests stock image in RAM without overwriting flash (if supported)."),
                    GuideCommand("Flash stock $partName partition", "fastboot flash $partName $stockName", "Restores untouched stock kernel/ramdisk."),
                    GuideCommand("Reboot back to Android", "fastboot reboot", "Exits fastboot mode after restoring stock.")
                )
            ),
            GuideStep(
                id = "step_fb_slots",
                stepNumber = 12,
                biosMenuCode = "12. FB_SLOTS",
                title = "Switch A/B Slots & Enter Fastbootd",
                shortTitle = "Slots & Fastbootd",
                phase = RootPhase.FASTBOOT,
                risk = RiskLevel.MODERATE,
                estimatedMinutes = 3,
                summary = "If one slot refuses to boot after an OTA or bad flash, switch to the inactive healthy slot — or jump into userspace fastbootd for dynamic partitions.",
                details = listOf(
                    "On A/B devices, the opposite slot often still holds your last working firmware after a failed update.",
                    "Use 'fastboot set_active a' or 'fastboot set_active b' to flip the active boot slot, then 'fastboot reboot'.",
                    "If you need to inspect or re-flash logical partitions inside super (system, product, vendor), switch to fastbootd with 'fastboot reboot fastboot'.",
                    "Once rescued, avoid leaving a bad module enabled — open Rooting Maestro → Root → Modules → Disable All."
                ),
                commands = listOf(
                    GuideCommand("Switch to slot A", "fastboot set_active a", "Boots slot A on next restart."),
                    GuideCommand("Switch to slot B", "fastboot set_active b", "Boots slot B on next restart."),
                    GuideCommand("Enter userspace fastbootd", "fastboot reboot fastboot", "Needed for logical dynamic partitions inside super."),
                    GuideCommand("Reboot to Recovery from Fastboot", "fastboot reboot recovery", "Jumps to stock or custom recovery for ADB sideload.")
                )
            )
        )
    }

    val commandSnippets: List<CommandSnippet> = listOf(
        CommandSnippet(
            id = "cmd_adb_devices",
            title = "List Connected ADB Devices",
            command = "adb devices -l",
            category = CommandCategory.ADB,
            description = "Displays serial number, USB transport, product code, and authorization state."
        ),
        CommandSnippet(
            id = "cmd_adb_bootloader",
            title = "Reboot to Bootloader (Fastboot)",
            command = "adb reboot bootloader",
            category = CommandCategory.ADB,
            description = "Reboots directly from Android OS into the hardware bootloader interface."
        ),
        CommandSnippet(
            id = "cmd_adb_recovery",
            title = "Reboot to Recovery Mode",
            command = "adb reboot recovery",
            category = CommandCategory.ADB,
            description = "Enters stock or custom recovery for sideloading OTAs or clearing cache."
        ),
        CommandSnippet(
            id = "cmd_adb_build",
            title = "Inspect Exact Build Display ID",
            command = "adb shell getprop ro.build.display.id",
            category = CommandCategory.ADB,
            description = "Shows the exact firmware version required when fetching stock boot images."
        ),
        CommandSnippet(
            id = "cmd_adb_slot",
            title = "Check Active A/B Slot",
            command = "adb shell getprop ro.boot.slot_suffix",
            category = CommandCategory.ADB,
            description = "Returns _a or _b on seamless update devices so you know which slot is running."
        ),
        CommandSnippet(
            id = "cmd_adb_push",
            title = "Push Stock Image to Phone",
            command = "adb push init_boot.img /sdcard/Download/",
            category = CommandCategory.ADB,
            description = "Copies your unmodified stock partition image into the Downloads folder."
        ),
        CommandSnippet(
            id = "cmd_adb_pull",
            title = "Pull Patched Image to PC",
            command = "adb pull /sdcard/Download/magisk_patched.img .",
            category = CommandCategory.ADB,
            description = "Retrieves the patched image from the phone into your current working folder."
        ),
        CommandSnippet(
            id = "cmd_fb_devices",
            title = "List Fastboot Devices",
            command = "fastboot devices",
            category = CommandCategory.FASTBOOT,
            description = "Confirms USB Fastboot drivers are working before issuing any flash command."
        ),
        CommandSnippet(
            id = "cmd_fb_vars",
            title = "Dump Bootloader Variables",
            command = "fastboot getvar all",
            category = CommandCategory.FASTBOOT,
            description = "Prints slot info, unlock status, partition sizes, and anti-rollback index."
        ),
        CommandSnippet(
            id = "cmd_fb_unlock",
            title = "Unlock Bootloader (Modern)",
            command = "fastboot flashing unlock",
            category = CommandCategory.FASTBOOT,
            description = "Starts OEM bootloader unlock confirmation on Android 8+ devices.",
            caution = "Triggers irreversible factory data wipe."
        ),
        CommandSnippet(
            id = "cmd_fb_unlock_old",
            title = "Unlock Bootloader (Legacy)",
            command = "fastboot oem unlock",
            category = CommandCategory.FASTBOOT,
            description = "Legacy unlock command used by older Qualcomm/OEM bootloaders.",
            caution = "Triggers irreversible factory data wipe."
        ),
        CommandSnippet(
            id = "cmd_fb_flash_init",
            title = "Flash Patched init_boot",
            command = "fastboot flash init_boot magisk_patched.img",
            category = CommandCategory.FASTBOOT,
            description = "Standard flash command for Android 13+ GKI devices with dedicated init_boot."
        ),
        CommandSnippet(
            id = "cmd_fb_flash_boot",
            title = "Flash Patched boot",
            command = "fastboot flash boot magisk_patched.img",
            category = CommandCategory.FASTBOOT,
            description = "Standard flash command for Android 12 and earlier (or kernel-patch tools)."
        ),
        CommandSnippet(
            id = "cmd_fb_temp_boot",
            title = "Temporary Boot (Non-Persistent)",
            command = "fastboot boot magisk_patched.img",
            category = CommandCategory.FASTBOOT,
            description = "Boots a patched boot.img into RAM once without overwriting flash storage."
        ),
        CommandSnippet(
            id = "cmd_fb_reboot",
            title = "Reboot Device",
            command = "fastboot reboot",
            category = CommandCategory.FASTBOOT,
            description = "Leaves bootloader mode and starts Android normally."
        ),
        CommandSnippet(
            id = "cmd_verify_id",
            title = "Check Root UID",
            command = "adb shell su -c id",
            category = CommandCategory.VERIFY,
            description = "Prompts root manager and prints uid=0(root) if systemless root succeeds."
        ),
        CommandSnippet(
            id = "cmd_verify_vbmeta",
            title = "Check Verified Boot State",
            command = "adb shell getprop ro.boot.verifiedbootstate",
            category = CommandCategory.VERIFY,
            description = "Shows 'green' (locked stock), 'yellow' (custom key), or 'orange' (unlocked)."
        ),
        CommandSnippet(
            id = "cmd_verify_kernel",
            title = "Inspect Kernel Release",
            command = "adb shell uname -r",
            category = CommandCategory.VERIFY,
            description = "Checks exact GKI kernel version (e.g., 5.15.x / 6.1.x) for KernelSU/APatch."
        ),
        CommandSnippet(
            id = "cmd_rec_restore_init",
            title = "Restore Stock init_boot",
            command = "fastboot flash init_boot stock_init_boot.img",
            category = CommandCategory.RECOVERY,
            description = "Instant bootloop recovery: restores the unmodified stock init_boot image.",
            caution = "Must match your exact installed OS build."
        ),
        CommandSnippet(
            id = "cmd_rec_restore_boot",
            title = "Restore Stock boot",
            command = "fastboot flash boot stock_boot.img",
            category = CommandCategory.RECOVERY,
            description = "Instant bootloop recovery: restores the unmodified stock boot image.",
            caution = "Must match your exact installed OS build."
        ),
        CommandSnippet(
            id = "cmd_rec_wait",
            title = "Wait & Remove Faulty Modules",
            command = "adb wait-for-device shell magisk --remove-modules",
            category = CommandCategory.RECOVERY,
            description = "Disables all installed modules as soon as adbd responds during early boot."
        ),
        CommandSnippet(
            id = "cmd_rec_switch_slot",
            title = "Switch Active A/B Slot",
            command = "fastboot --set-active=other",
            category = CommandCategory.RECOVERY,
            description = "Switches boot slot back to the untouched backup slot after a failed OTA.",
            caution = "Only use on A/B devices with a known-good secondary slot."
        )
    )

    val partitions: List<PartitionInfo> = listOf(
        PartitionInfo(
            name = "init_boot",
            modifiedBySystemless = true,
            era = "Android 13+ (GKI 2.0)",
            role = "Stores generic init ramdisk separately from the Linux kernel. Primary target for modern Magisk systemless root.",
            biosTag = "PATCH TARGET"
        ),
        PartitionInfo(
            name = "boot",
            modifiedBySystemless = true,
            era = "Android 12 & older / KernelSU",
            role = "Holds kernel + ramdisk on legacy phones, or GKI kernel image alone on Android 13+. Target for KernelSU/APatch or legacy Magisk.",
            biosTag = "PATCH / KRNL"
        ),
        PartitionInfo(
            name = "system",
            modifiedBySystemless = false,
            era = "All Android Versions",
            role = "Read-only core Android OS framework & system apps. Systemless root NEVER modifies /system, keeping dm-verity intact.",
            biosTag = "UNTOUCHED"
        ),
        PartitionInfo(
            name = "vendor",
            modifiedBySystemless = false,
            era = "Project Treble+",
            role = "SoC hardware drivers, HALs, and blobs. Mounted read-only; modules overlay changes via bind mounts in memory.",
            biosTag = "UNTOUCHED"
        ),
        PartitionInfo(
            name = "vbmeta",
            modifiedBySystemless = false,
            era = "Android 8+ (AVB 2.0)",
            role = "Cryptographic verification metadata. Usually untouched with standard unlocked-bootloader Magisk; only adjusted on specific OEMs.",
            biosTag = "PROTECTED"
        ),
        PartitionInfo(
            name = "userdata (/data)",
            modifiedBySystemless = true,
            era = "All Android Versions",
            role = "Encrypted user storage hosting root manager configs, module overlays, and logs (/data/adb). Wiped on bootloader unlock.",
            biosTag = "OVERLAY STORE"
        )
    )

    val safetyNotices: List<SafetyNotice> = listOf(
        SafetyNotice(
            id = "safe_wipe",
            title = "Mandatory Data Wipe on Unlock",
            description = "Unlocking an Android bootloader always erases all user data for hardware-backed security. Back up everything before starting.",
            severity = RiskLevel.CRITICAL
        ),
        SafetyNotice(
            id = "safe_integrity",
            title = "Play Integrity & Banking Apps",
            description = "Unlocked bootloaders fail STRONG integrity checks by default. Banking, contactless payment (Wallet), and DRM apps may restrict access.",
            severity = RiskLevel.HIGH
        ),
        SafetyNotice(
            id = "safe_relock",
            title = "Never Relock on Custom Images",
            description = "Running 'fastboot flashing lock' while a patched boot/init_boot image is flashed will prevent booting until restored to 100% stock.",
            severity = RiskLevel.CRITICAL
        ),
        SafetyNotice(
            id = "safe_warranty",
            title = "Warranty & Knox Fuse",
            description = "Some OEMs (notably Samsung Knox e-fuse) permanently trip a hardware flag when unlocking, disabling certain vendor apps forever.",
            severity = RiskLevel.HIGH
        )
    )

    val troubleshootingItems: List<TroubleshootingItem> = listOf(
        TroubleshootingItem(
            id = "ts_bootloop_module",
            symptom = "Bootloop after installing a root module",
            cause = "An incompatible or outdated module crashes system_server or Zygisk during startup.",
            fixSteps = listOf(
                "Force reboot and press/hold Volume Down as soon as the boot animation starts to trigger Safe Mode.",
                "Safe Mode automatically disables all modules on most managers — once booted, open the manager and delete the offending module.",
                "Alternatively, run: adb wait-for-device shell magisk --remove-modules"
            ),
            severity = RiskLevel.HIGH
        ),
        TroubleshootingItem(
            id = "ts_bootloop_img",
            symptom = "Stuck on splash logo right after flashing",
            cause = "Flashed wrong partition (boot vs init_boot), mismatched build number, or corrupted download.",
            fixSteps = listOf(
                "Hold Power + Volume Down (varies by OEM) for 10–15 seconds to force fastboot/bootloader mode.",
                "Re-flash your saved unmodified stock image: fastboot flash init_boot stock_init_boot.img (or boot).",
                "Double-check your exact build number and re-extract the stock image before retrying."
            ),
            severity = RiskLevel.CRITICAL
        ),
        TroubleshootingItem(
            id = "ts_fastboot_missing",
            symptom = "'fastboot devices' prints nothing",
            cause = "Missing Windows bootloader USB driver, charge-only cable, or unstable USB 3 hub.",
            fixSteps = listOf(
                "Swap to a known data-sync USB cable plugged directly into the PC's motherboard port.",
                "On Windows, open Device Manager and install the 'Android Bootloader Interface' driver for the unknown Android device.",
                "Update Platform Tools to the latest official release."
            ),
            severity = RiskLevel.LOW
        ),
        TroubleshootingItem(
            id = "ts_ota_update",
            symptom = "System OTA update fails or loses root",
            cause = "OTA verification detects a modified boot/init_boot hash, or updates the inactive A/B slot.",
            fixSteps = listOf(
                "In your root manager, choose Uninstall → 'Restore Images' (do NOT reboot yet).",
                "Download and install the system OTA update in Android Settings (still do NOT reboot yet).",
                "Return to the manager → Install → 'Install to Inactive Slot (After OTA)', then reboot!"
            ),
            severity = RiskLevel.MODERATE
        ),
        TroubleshootingItem(
            id = "ts_oem_gray",
            symptom = "'OEM unlocking' toggle is grayed out",
            cause = "Carrier-locked bootloader, pending Knox/FRP timer, or device not yet connected to the internet.",
            fixSteps = listOf(
                "Connect to Wi-Fi and wait up to 7 days on newly activated Samsung devices.",
                "Confirm the device is not financed or carrier-locked (e.g., some North American carrier models permanently disable unlocking).",
                "For Xiaomi/Motorola/Nothing, follow the vendor's official unlock authorization portal."
            ),
            severity = RiskLevel.MODERATE
        )
    )
}
