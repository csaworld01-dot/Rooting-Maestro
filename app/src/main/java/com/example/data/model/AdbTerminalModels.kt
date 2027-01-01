package com.example.data.model

import com.example.data.repository.TerminalLine
import com.example.data.repository.TerminalLineKind

enum class AdbBinarySource(val label: String, val shortBadge: String) {
    BUNDLED_LIBADB("Bundled libadb.so", "libadb.so"),
    SYSTEM_ADB("System /system/bin/adb", "sys adb"),
    TERMUX_ADB("Termux adb", "termux"),
    PATH_ADB("PATH adb", "PATH"),
    MISSING("Not Bundled / Missing", "NO ADB")
}

enum class AdbConnectStrategy(val label: String, val shortLabel: String) {
    WIRELESS_PAIR_AND_CONNECT(
        label = "Wireless Debugging (API 30+ Pair + Connect)",
        shortLabel = "API 30+ PAIR"
    ),
    LEGACY_TCPIP_CONNECT(
        label = "Standard TCP/IP adb connect (API 25–29)",
        shortLabel = "TCP/IP"
    )
}

enum class AdbConnectionState(val label: String) {
    DISCONNECTED("DISCONNECTED"),
    PAIRING("PAIRING"),
    CONNECTING("CONNECTING"),
    CONNECTED("CONNECTED"),
    UNAUTHORIZED("UNAUTHORIZED"),
    ERROR("ERROR")
}

data class AdbBinaryInfo(
    val path: String?,
    val source: AdbBinarySource,
    val nativeLibraryDir: String = "",
    val abiLabel: String = ""
) {
    val isAvailable: Boolean get() = !path.isNullOrBlank() && source != AdbBinarySource.MISSING
}

data class AdbTerminalUiState(
    val binaryInfo: AdbBinaryInfo = AdbBinaryInfo(null, AdbBinarySource.MISSING),
    val adbHomeDir: String = "",
    val adbKeysReady: Boolean = false,
    val connectStrategy: AdbConnectStrategy = AdbConnectStrategy.WIRELESS_PAIR_AND_CONNECT,
    val connectionState: AdbConnectionState = AdbConnectionState.DISCONNECTED,
    val activeTarget: String = "",
    val activeUidLabel: String = "",
    val lines: List<TerminalLine> = initialBanner(),
    val commandHistory: List<String> = emptyList(),
    val running: Boolean = false,
    val lastExitCode: Int? = null,
    val pairHost: String = "127.0.0.1",
    val pairPort: String = "",
    val pairCode: String = "",
    val connectPort: String = "",
    val errorMessage: String? = null
) {
    val isConnected: Boolean
        get() = connectionState == AdbConnectionState.CONNECTED && activeTarget.isNotBlank()

    val statusBadgeText: String
        get() = when (connectionState) {
            AdbConnectionState.CONNECTED -> {
                val uidSuffix = activeUidLabel.ifBlank { "uid=2000" }
                "CONNECTED - $uidSuffix"
            }
            else -> connectionState.label
        }

    companion object {
        const val MAX_SCROLLBACK_LINES = 600
        const val MAX_COMMAND_HISTORY = 100

        fun initialBanner(): List<TerminalLine> = listOf(
            TerminalLine(
                id = 1L,
                text = "Rooting Maestro Standalone ADB Terminal v1.4b.1",
                kind = TerminalLineKind.SYSTEM
            ),
            TerminalLine(
                id = 2L,
                text = "ADB-ONLY scope (libadb.so • no maestro-su / no root). Type 'help' or use Pair & Connect above.",
                kind = TerminalLineKind.SYSTEM
            )
        )
    }
}
