package com.example.data.repository

enum class FlashPartitionTarget(val id: String, val defaultFile: String) {
    INIT_BOOT("init_boot", "patched_init_boot.img"),
    BOOT("boot", "patched_boot.img"),
    VBMETA("vbmeta", "vbmeta.img"),
    DTBO("dtbo", "dtbo.img"),
    RECOVERY("recovery", "recovery.img")
}

enum class FlashSlotOption(val label: String, val suffix: String) {
    ACTIVE("Active", ""),
    SLOT_A("_a", "_a"),
    SLOT_B("_b", "_b"),
    ALL("All", "--slot=all")
}

data class ComposedFlashCommand(
    val command: String,
    val riskTag: String,
    val cautionNote: String
)

/**
 * Pure, safe Fastboot command composer (never executes commands — generates copyable text only).
 */
object FlashCommandComposer {

    fun compose(
        partition: FlashPartitionTarget,
        slot: FlashSlotOption,
        imageNameRaw: String,
        disableVerity: Boolean,
        disableVerification: Boolean,
        autoReboot: Boolean
    ): ComposedFlashCommand {
        val cleanFile = sanitizeFilename(imageNameRaw).ifBlank { partition.defaultFile }
        val flags = mutableListOf<String>()
        if (partition == FlashPartitionTarget.VBMETA) {
            if (disableVerity) flags += "--disable-verity"
            if (disableVerification) flags += "--disable-verification"
        }
        if (slot == FlashSlotOption.ALL) {
            flags += "--slot=all"
        }
        val partArg = when (slot) {
            FlashSlotOption.SLOT_A, FlashSlotOption.SLOT_B -> "${partition.id}${slot.suffix}"
            else -> partition.id
        }
        val baseCmd = buildList {
            add("fastboot")
            addAll(flags)
            add("flash")
            add(partArg)
            add(cleanFile)
        }.joinToString(" ")

        val fullCmd = if (autoReboot) "$baseCmd && fastboot reboot" else baseCmd

        val (risk, note) = when {
            partition == FlashPartitionTarget.VBMETA && (disableVerity || disableVerification) ->
                "HIGH RISK" to "Disabling verity/verification on vbmeta may require a data wipe on Pixels/Samsung/OnePlus."
            slot == FlashSlotOption.ALL ->
                "HIGH RISK" to "Flashing --slot=all removes your A/B rollback slot. Keep stock backup ready."
            partition == FlashPartitionTarget.RECOVERY ->
                "MODERATE" to "Confirm the recovery .img matches your exact device codename and Android version."
            else ->
                "STANDARD" to "Always match ${partition.id}.img to your exact build ID / KMI and keep a stock copy."
        }

        return ComposedFlashCommand(
            command = fullCmd,
            riskTag = risk,
            cautionNote = note
        )
    }

    internal fun sanitizeFilename(raw: String): String =
        raw.trim().replace(Regex("[^A-Za-z0-9._/-]"), "")
}
