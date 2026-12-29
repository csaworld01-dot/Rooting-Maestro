package com.example.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket

data class NetworkInterfaceEntry(
    val name: String,
    val isUp: Boolean,
    val addresses: List<String>
)

data class ProbeResult(
    val label: String,
    val target: String,
    val reachable: Boolean,
    val latencyMs: Long?,
    val detail: String
)

data class NetworkDiagnosticReport(
    val sampledAtMs: Long,
    val connectionSummary: String,
    val localConnected: Boolean,
    val internetValidated: Boolean?,
    val transportLabels: List<String>,
    val wifiInfoSummary: String,
    val wifiRestrictionNote: String?,
    val dnsServers: List<String>,
    val dnsNote: String?,
    val interfaces: List<NetworkInterfaceEntry>,
    val connectivityProbes: List<ProbeResult>,
    val diagnosticConclusion: String
)

/**
 * Lightweight, privacy-safe Network Diagnostics.
 * Never accesses saved Wi-Fi passwords, respects location/nearby-device restrictions,
 * distinguishes local link status from internet reachability, and avoids overclaiming fault.
 */
object NetworkDiagnosticsEngine {

    @Suppress("DEPRECATION")
    suspend fun runDiagnostics(context: Context): NetworkDiagnosticReport = withContext(Dispatchers.IO) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val transports = mutableListOf<String>()
        var localConnected = false
        var internetValidated: Boolean? = null
        val dnsServers = mutableListOf<String>()
        var dnsNote: String? = null

        if (cm != null) {
            val activeNet = runCatching { cm.activeNetwork }.getOrNull()
            val caps = activeNet?.let { runCatching { cm.getNetworkCapabilities(it) }.getOrNull() }
            if (caps != null) {
                localConnected = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                internetValidated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) transports += "Wi-Fi"
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) transports += "Cellular"
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) transports += "Ethernet"
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) transports += "VPN"
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH)) transports += "Bluetooth"
            } else {
                val legacy = runCatching { cm.activeNetworkInfo }.getOrNull()
                localConnected = legacy?.isConnected == true
                if (localConnected) {
                    transports += (legacy?.typeName ?: "Connected")
                }
            }

            val lp = activeNet?.let { runCatching { cm.getLinkProperties(it) }.getOrNull() }
            if (lp != null) {
                lp.dnsServers.forEach { addr ->
                    addr.hostAddress?.takeIf { it.isNotBlank() }?.let { dnsServers += it }
                }
            }
            if (dnsServers.isEmpty()) {
                dnsNote = "No DNS servers exposed for the active network interface."
            }
        } else {
            dnsNote = "ConnectivityManager service unavailable."
        }

        val (wifiSummary, wifiNote) = readWifiInfoSafe(context, "Wi-Fi" in transports)
        val interfaces = enumerateInterfaces()

        val probes = mutableListOf<ProbeResult>()
        if (!localConnected) {
            probes += ProbeResult(
                label = "Active DNS (TCP 53)",
                target = dnsServers.firstOrNull() ?: "Unavailable",
                reachable = false,
                latencyMs = null,
                detail = "Skipped — no active local network transport detected."
            )
            probes += ProbeResult(
                label = "Internet HTTPS Probe (1.1.1.1:443)",
                target = "1.1.1.1:443",
                reachable = false,
                latencyMs = null,
                detail = "Skipped — device appears offline."
            )
            probes += ProbeResult(
                label = "DNS Lookup (example.com)",
                target = "example.com",
                reachable = false,
                latencyMs = null,
                detail = "Skipped — device appears offline."
            )
        } else {
            val dnsTarget = dnsServers.firstOrNull() ?: "1.1.1.1"
            probes += tcpProbe(
                label = if (dnsServers.isNotEmpty()) "Active DNS (TCP 53)" else "Public DNS Fallback (TCP 53)",
                host = dnsTarget,
                port = 53,
                timeoutMs = 1500
            )
            probes += tcpProbe(
                label = "Internet HTTPS Probe (1.1.1.1:443)",
                host = "1.1.1.1",
                port = 443,
                timeoutMs = 1800
            )
            probes += dnsLookupProbe("DNS Lookup (example.com)", "example.com")
        }

        val anyInternetProbeOk = probes.drop(1).any { it.reachable }
        val localLinkSummary = when {
            transports.isNotEmpty() -> transports.joinToString(" + ")
            localConnected -> "Connected"
            else -> "No active transport"
        }
        val conclusion = buildConclusion(
            localConnected = localConnected,
            internetValidated = internetValidated,
            anyInternetProbeOk = anyInternetProbeOk
        )

        NetworkDiagnosticReport(
            sampledAtMs = System.currentTimeMillis(),
            connectionSummary = localLinkSummary,
            localConnected = localConnected,
            internetValidated = internetValidated,
            transportLabels = transports,
            wifiInfoSummary = wifiSummary,
            wifiRestrictionNote = wifiNote,
            dnsServers = dnsServers.distinct(),
            dnsNote = dnsNote,
            interfaces = interfaces,
            connectivityProbes = probes,
            diagnosticConclusion = conclusion
        )
    }

    internal fun buildConclusion(
        localConnected: Boolean,
        internetValidated: Boolean?,
        anyInternetProbeOk: Boolean
    ): String = when {
        !localConnected ->
            "No active local network transport detected. Check Airplane Mode, Wi-Fi, or mobile data; this app cannot verify external network health while offline."
        anyInternetProbeOk && internetValidated == true ->
            "Local link active and lightweight internet probes succeeded."
        anyInternetProbeOk ->
            "Lightweight internet probe succeeded, though Android has not marked the link validated (captive portal or firewall policies may apply)."
        internetValidated == false ->
            "Local link is up, but internet reachability checks did not succeed. This does not prove the network itself is faulty — DNS filtering, captive portals, VPN rules, or blocked ports can cause failed probes."
        else ->
            "Local link appears connected, but remote probes timed out or were blocked. Verify manually in a browser before concluding a network fault."
    }

    @Suppress("DEPRECATION")
    private fun readWifiInfoSafe(context: Context, isWifiActive: Boolean): Pair<String, String?> {
        if (!isWifiActive) return "Not currently on Wi-Fi" to null
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            ?: return "Wi-Fi service unavailable" to null
        val info = runCatching { wm.connectionInfo }.getOrNull()
            ?: return "Wi-Fi details restricted or unavailable" to "Location/nearby-device permission may be required on Android 8.1+."

        val rawSsid = info.ssid?.trim('"').orEmpty()
        val ssidHidden = rawSsid.isBlank() || rawSsid.equals("<unknown ssid>", ignoreCase = true)
        val linkSpeed = info.linkSpeed.takeIf { it > 0 }?.let { "$it Mbps" } ?: "N/A"
        val rssi = info.rssi.takeIf { it in -127..0 }?.let { "$it dBm" } ?: "N/A"
        val freq = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            info.frequency.takeIf { it > 0 }?.let { "$it MHz" } ?: "N/A"
        } else "N/A"

        val summary = buildString {
            append(if (ssidHidden) "SSID hidden/restricted" else "SSID: $rawSsid")
            append(" • Link: $linkSpeed • Signal: $rssi • Freq: $freq")
        }
        val note = if (ssidHidden) {
            "SSID/BSSID are hidden unless location or nearby Wi-Fi permission is granted; Rooting Maestro does not request location permission by default and never reads saved Wi-Fi passwords."
        } else {
            "Saved Wi-Fi passwords are never read or exposed."
        }
        return summary to note
    }

    private fun enumerateInterfaces(): List<NetworkInterfaceEntry> = runCatching {
        val list = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
        list.filter { !it.isLoopback }.mapNotNull { ni ->
            val addrs = ni.inetAddresses.toList().mapNotNull { addr ->
                val host = addr.hostAddress?.substringBefore('%') ?: return@mapNotNull null
                if (addr is Inet4Address) host else "$host (IPv6)"
            }
            if (!ni.isUp && addrs.isEmpty()) null
            else NetworkInterfaceEntry(name = ni.name, isUp = ni.isUp, addresses = addrs.take(4))
        }.sortedWith(compareByDescending<NetworkInterfaceEntry> { it.isUp }.thenBy { it.name })
            .take(12)
    }.getOrDefault(emptyList())

    private fun tcpProbe(label: String, host: String, port: Int, timeoutMs: Int): ProbeResult {
        val start = System.nanoTime()
        return runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
            }
            val ms = ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)
            ProbeResult(
                label = label,
                target = "$host:$port",
                reachable = true,
                latencyMs = ms,
                detail = "TCP handshake completed in $ms ms."
            )
        }.getOrElse { err ->
            ProbeResult(
                label = label,
                target = "$host:$port",
                reachable = false,
                latencyMs = null,
                detail = "No TCP response (${err.javaClass.simpleName}). May be blocked by firewall/DNS filter."
            )
        }
    }

    private fun dnsLookupProbe(label: String, hostname: String): ProbeResult {
        val start = System.nanoTime()
        return runCatching {
            val resolved = InetAddress.getByName(hostname).hostAddress ?: "resolved"
            val ms = ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)
            ProbeResult(
                label = label,
                target = hostname,
                reachable = true,
                latencyMs = ms,
                detail = "Resolved to $resolved in $ms ms."
            )
        }.getOrElse { err ->
            ProbeResult(
                label = label,
                target = hostname,
                reachable = false,
                latencyMs = null,
                detail = "Lookup failed (${err.javaClass.simpleName}). Could be offline, captive portal, or DNS block."
            )
        }
    }
}
