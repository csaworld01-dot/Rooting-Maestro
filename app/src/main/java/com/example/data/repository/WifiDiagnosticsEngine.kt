package com.example.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.os.Build
import com.example.data.model.DiagnosticCheckStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.Inet4Address

data class WifiDiagnosticReport(
    val sampledAtMs: Long,
    val accessMethod: String,
    val overallStatus: DiagnosticCheckStatus,
    val statusExplanation: String,
    val wifiEnabled: Boolean?,
    val wifiConnected: Boolean,
    val ssidDisplay: String,
    val privacyNote: String,
    val rssiDbm: Int?,
    val signalQualityLabel: String,
    val linkSpeedMbps: Int?,
    val txLinkSpeedMbps: Int?,
    val rxLinkSpeedMbps: Int?,
    val frequencyMhz: Int?,
    val bandAndChannel: String,
    val wifiStandardLabel: String,
    val ipAddress: String?,
    val dnsServers: List<String>,
    val supports5Ghz: Boolean?,
    val supports6Ghz: Boolean?,
    val supportsP2p: Boolean?,
    val supportsTdls: Boolean?,
    val notes: List<String>
)

/**
 * Dedicated read-only Wi-Fi Diagnostics building on [ConnectivityManager] and [WifiManager].
 * Never requests location permission and never reads or exposes saved Wi-Fi passwords.
 */
object WifiDiagnosticsEngine {

    @Suppress("DEPRECATION")
    suspend fun inspect(context: Context): WifiDiagnosticReport = withContext(Dispatchers.IO) {
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

        val wifiEnabled = runCatching { wm?.isWifiEnabled }.getOrNull()
        val activeNet = runCatching { cm?.activeNetwork }.getOrNull()
        val caps = activeNet?.let { runCatching { cm?.getNetworkCapabilities(it) }.getOrNull() }
        val wifiConnected = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val lp = activeNet?.let { runCatching { cm?.getLinkProperties(it) }.getOrNull() }

        val ipv4 = if (wifiConnected) {
            lp?.linkAddresses?.firstOrNull { it.address is Inet4Address }?.address?.hostAddress
        } else null
        val dns = if (wifiConnected) {
            lp?.dnsServers?.mapNotNull { it.hostAddress }.orEmpty()
        } else emptyList()

        val info = if (wifiConnected) runCatching { wm?.connectionInfo }.getOrNull() else null
        val rawSsid = info?.ssid?.trim('"').orEmpty()
        val ssidHidden = rawSsid.isBlank() || rawSsid.equals("<unknown ssid>", ignoreCase = true)
        val ssidDisplay = when {
            !wifiConnected -> "Not connected to Wi-Fi"
            ssidHidden -> "Hidden / Restricted (location permission not requested)"
            else -> rawSsid
        }

        val rssi = info?.rssi?.takeIf { it in -127..-1 }
        val linkSpeed = info?.linkSpeed?.takeIf { it > 0 }
        val txSpeed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            info?.txLinkSpeedMbps?.takeIf { it > 0 }
        } else null
        val rxSpeed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            info?.rxLinkSpeedMbps?.takeIf { it > 0 }
        } else null
        val freq = info?.frequency?.takeIf { it > 0 }
        val stdLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && info != null) {
            formatWifiStandard(info.wifiStandard)
        } else "Unavailable (API 30+)"

        val sup5 = runCatching { wm?.is5GHzBandSupported }.getOrNull()
        val sup6 = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { wm?.is6GHzBandSupported }.getOrNull()
        } else null
        val supP2p = runCatching { wm?.isP2pSupported }.getOrNull()
        val supTdls = runCatching { wm?.isTdlsSupported }.getOrNull()

        val notes = mutableListOf<String>()
        if (wifiConnected && ssidHidden) {
            notes += "Android 8.1+ hides SSID/BSSID unless location/nearby-device permission is granted. Rooting Maestro keeps Wi-Fi diagnostics permission-light."
        }
        if (sup6 == null) {
            notes += "6 GHz band capability check requires Android 11+ (API 30)."
        }

        val (status, explanation) = when {
            wifiEnabled == false ->
                DiagnosticCheckStatus.INFO to "Wi-Fi radio is currently turned off (not a hardware fault)."
            !wifiConnected ->
                DiagnosticCheckStatus.INFO to "Wi-Fi is enabled but not currently the active transport."
            rssi != null && rssi < -82 ->
                DiagnosticCheckStatus.WARN to "Connected Wi-Fi signal is weak ($rssi dBm); distance or obstacles may reduce throughput."
            else ->
                DiagnosticCheckStatus.PASS to "Wi-Fi link information retrieved successfully."
        }

        WifiDiagnosticReport(
            sampledAtMs = System.currentTimeMillis(),
            accessMethod = "Standard WifiManager + ConnectivityManager API (Read-only; no root/location required)",
            overallStatus = status,
            statusExplanation = explanation,
            wifiEnabled = wifiEnabled,
            wifiConnected = wifiConnected,
            ssidDisplay = ssidDisplay,
            privacyNote = "Saved Wi-Fi passwords are never accessed or displayed.",
            rssiDbm = rssi,
            signalQualityLabel = formatSignalQuality(rssi),
            linkSpeedMbps = linkSpeed,
            txLinkSpeedMbps = txSpeed,
            rxLinkSpeedMbps = rxSpeed,
            frequencyMhz = freq,
            bandAndChannel = formatBandAndChannel(freq),
            wifiStandardLabel = stdLabel,
            ipAddress = ipv4,
            dnsServers = dns,
            supports5Ghz = sup5,
            supports6Ghz = sup6,
            supportsP2p = supP2p,
            supportsTdls = supTdls,
            notes = notes
        )
    }

    internal fun formatSignalQuality(rssiDbm: Int?): String = when {
        rssiDbm == null -> "Unavailable"
        rssiDbm >= -55 -> "Excellent"
        rssiDbm >= -67 -> "Good"
        rssiDbm >= -78 -> "Fair"
        else -> "Weak"
    }

    internal fun formatBandAndChannel(freqMhz: Int?): String {
        if (freqMhz == null || freqMhz <= 0) return "Unavailable"
        return when (freqMhz) {
            in 2412..2472 -> "2.4 GHz (Ch ${(freqMhz - 2407) / 5})"
            2484 -> "2.4 GHz (Ch 14)"
            in 5160..5885 -> "5 GHz (Ch ${(freqMhz - 5000) / 5})"
            in 5955..7115 -> "6 GHz (Ch ${(freqMhz - 5950) / 5})"
            else -> "$freqMhz MHz"
        }
    }

    internal fun formatWifiStandard(standard: Int): String = when (standard) {
        ScanResult.WIFI_STANDARD_LEGACY -> "Legacy (802.11a/b/g)"
        ScanResult.WIFI_STANDARD_11N -> "Wi-Fi 4 (802.11n)"
        ScanResult.WIFI_STANDARD_11AC -> "Wi-Fi 5 (802.11ac)"
        ScanResult.WIFI_STANDARD_11AX -> "Wi-Fi 6/6E (802.11ax)"
        ScanResult.WIFI_STANDARD_11BE -> "Wi-Fi 7 (802.11be)"
        else -> "Unknown"
    }
}
