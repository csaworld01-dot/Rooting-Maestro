package com.example.data.repository

/**
 * Runtime CPU ABI selector for standalone `maestro-su` / `maestrod` binaries.
 *
 * Preserves Android's `Build.SUPPORTED_ABIS` priority order so Android-x86 / PrimeOS
 * hosts (which often advertise x86_64/x86 before ARM Houdini translation ABIs)
 * always pick native x86-compatible binaries first.
 */
object MaestroSuAbiSelector {

    val SUPPORTED_ABIS = listOf(
        "arm64-v8a",
        "armeabi-v7a",
        "x86_64",
        "x86"
    )

    private val SUPPORTED_SET = SUPPORTED_ABIS.toSet()

    fun isX86Abi(abi: String): Boolean {
        val norm = abi.trim().lowercase()
        return norm == "x86" || norm == "x86_64"
    }

    /**
     * Filters and deduplicates host ABIs while preserving `Build.SUPPORTED_ABIS` priority.
     * Falls back to [SUPPORTED_ABIS] only if the supplied list contains no known ABIs.
     */
    fun normalizePreferredAbis(rawAbis: List<String>): List<String> {
        val filtered = rawAbis
            .map { it.trim().lowercase() }
            .filter { it in SUPPORTED_SET }
            .distinct()
        return filtered.ifEmpty { SUPPORTED_ABIS }
    }

    /**
     * Picks the best matching `maestro-su-<abi>` (or `maestrod-<abi>`) filename from
     * [availableFileNames] using [preferredAbis] priority order.
     * Returns `(abi, fileName)` or `null` if no compatible binary exists.
     */
    fun selectBinaryForAbis(
        availableFileNames: Collection<String>,
        preferredAbis: List<String>
    ): Pair<String, String>? {
        if (availableFileNames.isEmpty()) return null
        val byLower = availableFileNames.associateBy { it.substringAfterLast('/').lowercase() }
        for (abi in normalizePreferredAbis(preferredAbis)) {
            val suName = "maestro-su-$abi"
            byLower[suName]?.let { return abi to it.substringAfterLast('/') }
            val daemonName = "maestrod-$abi"
            byLower[daemonName]?.let { return abi to it.substringAfterLast('/') }
        }
        return null
    }
}
