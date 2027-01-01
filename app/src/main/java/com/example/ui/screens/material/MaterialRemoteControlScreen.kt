package com.example.ui.screens.material

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.RemoteConnectionStatus
import com.example.data.model.RemoteControlUiState
import com.example.data.model.RemoteDeviceRecord
import com.example.data.model.RemoteDeviceSnapshot
import com.example.data.model.RemoteOperationScope
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class RemoteControlCallbacks(
    val onRefreshEnv: () -> Unit,
    val onStartSecureHost: () -> Unit,
    val onStopSecureHost: () -> Unit,
    val onRegenerateCode: () -> Unit,
    val onPairWirelessAdb: (String, Int, String) -> Unit,
    val onConnectWirelessAdb: (String, Int) -> Unit,
    val onConnectSecurePeer: (String, Int, String, String?) -> Unit,
    val onRunOperation: (String, RemoteOperationScope, Boolean, String?) -> Unit,
    val onDismissPendingOp: () -> Unit,
    val onDisconnectDevice: (String) -> Unit,
    val onRevokeDevice: (String) -> Unit
)

@Composable
fun MaterialRemoteControlScreen(
    remote: RemoteControlUiState,
    callbacks: RemoteControlCallbacks,
    adbTerminalState: com.example.data.model.AdbTerminalUiState? = null,
    adbTerminalCallbacks: AdbTerminalCallbacks? = null,
    modifier: Modifier = Modifier
) {
    var section by remember { mutableIntStateOf(0) } // 0 = Connect & Devices, 1 = Audit Log
    var showInlineAdbTerminal by remember { mutableStateOf(false) }
    var adbHost by remember { mutableStateOf("") }
    var adbPairPort by remember { mutableStateOf("") }
    var adbCode by remember { mutableStateOf("") }
    var adbConnectPort by remember { mutableStateOf("5555") }

    var peerHost by remember { mutableStateOf("") }
    var peerPort by remember { mutableStateOf("47821") }
    var peerCode by remember { mutableStateOf("") }
    var peerFp by remember { mutableStateOf("") }

    var pullPath by remember { mutableStateOf("/sdcard/Download/") }

    LaunchedEffect(Unit) {
        callbacks.onRefreshEnv()
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .testTag("material_remote_control_screen"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Filled.Devices, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text("Remote Control", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                                    Text("Authorized ADB & AES-256-GCM peer sessions", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            if (remote.busy) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            }
                        }

                        Text(
                            text = "Local Fingerprint: ${remote.localFingerprintShort}  •  No unrestricted network shell",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.primary
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = section == 0,
                                onClick = { section = 0 },
                                label = { Text("Devices (${remote.trustedDevices.size})") },
                                leadingIcon = { Icon(Icons.Filled.Devices, null, Modifier.size(16.dp)) },
                                modifier = Modifier.testTag("remote_tab_devices")
                            )
                            FilterChip(
                                selected = section == 1,
                                onClick = { section = 1 },
                                label = { Text("Audit (${remote.operationLogs.size})") },
                                leadingIcon = { Icon(Icons.Filled.History, null, Modifier.size(16.dp)) },
                                modifier = Modifier.testTag("remote_tab_audit")
                            )
                        }

                        remote.statusMessage?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        remote.errorMessage?.let { err ->
                            Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.errorContainer) {
                                Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.padding(10.dp))
                            }
                        }
                    }
                }
            }

            if (section == 0) {
                // Option B: Secure Remote Host (opt-in encrypted listener)
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Lock, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Secure Remote Host (Opt-In)", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                            }
                            if (remote.secureListenerActive) {
                                val offer = remote.pairingOffer
                                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text("Listening on port ${remote.secureListenerPort}", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                                        Text("Pairing Code: ${offer?.code ?: "------"}  (5 min TTL)", style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold))
                                        Text("Fingerprint: ${remote.localFingerprintShort}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily))
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = callbacks.onRegenerateCode, modifier = Modifier.weight(1f).testTag("remote_regen_code")) {
                                        Text("New Code")
                                    }
                                    Button(
                                        onClick = callbacks.onStopSecureHost,
                                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                        modifier = Modifier.weight(1f).testTag("remote_stop_host")
                                    ) { Text("Stop Host") }
                                }
                            } else {
                                Text("Start an encrypted AES-256-GCM listener only while pairing. No hidden background connections.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Button(onClick = callbacks.onStartSecureHost, modifier = Modifier.fillMaxWidth().testTag("remote_start_host")) {
                                    Text("Start Secure Listener")
                                }
                            }
                        }
                    }
                }

                // Option B Client: Pair & Connect to Remote Peer
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Security, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Connect to Secure Remote Peer", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = peerHost, onValueChange = { peerHost = it }, label = { Text("Host / IP") }, singleLine = true, modifier = Modifier.weight(1.6f))
                                OutlinedTextField(value = peerPort, onValueChange = { peerPort = it }, label = { Text("Port") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(0.9f))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = peerCode, onValueChange = { peerCode = it }, label = { Text("6-Digit Code") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                                OutlinedTextField(value = peerFp, onValueChange = { peerFp = it }, label = { Text("Pin FP (optional)") }, singleLine = true, modifier = Modifier.weight(1.4f))
                            }
                            Button(
                                onClick = {
                                    callbacks.onConnectSecurePeer(peerHost, peerPort.toIntOrNull() ?: 47821, peerCode, peerFp.ifBlank { null })
                                },
                                enabled = !remote.busy,
                                modifier = Modifier.fillMaxWidth().testTag("remote_connect_secure")
                            ) {
                                Icon(Icons.Filled.Link, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Pair & Connect Securely")
                            }
                        }
                    }
                }

                // Option A: Local Standalone ADB Client & Dedicated ADB Terminal (127.0.0.1)
                if (adbTerminalState != null && adbTerminalCallbacks != null) {
                    item {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.6f))
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = "Local ADB Client & Terminal (libadb.so)",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                        )
                                        Text(
                                            text = "Separate from Secure Remote Host • ${adbTerminalState.statusBadgeText}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                            color = MaterialTheme.colorScheme.tertiary
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { showInlineAdbTerminal = !showInlineAdbTerminal },
                                        modifier = Modifier.testTag("remote_toggle_adb_terminal")
                                    ) {
                                        Text(if (showInlineAdbTerminal) "Hide" else "Open Terminal")
                                    }
                                }
                                if (showInlineAdbTerminal) {
                                    MaterialAdbTerminalCard(
                                        adbState = adbTerminalState,
                                        callbacks = adbTerminalCallbacks,
                                        outputHeight = 220.dp,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }

                // Option A: ADB (USB + Wireless Debugging)
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.Usb, null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("ADB (USB & Wireless)", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                                }
                                OutlinedButton(onClick = callbacks.onRefreshEnv, modifier = Modifier.testTag("remote_refresh_adb")) {
                                    Icon(Icons.Filled.Refresh, null, Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Probe")
                                }
                            }
                            Text(
                                text = "ADB binary: ${if (remote.adbBinaryAvailable) "Detected" else "Not found"}  •  USB devices: ${remote.usbDevicesDetected.size}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily)
                            )
                            Text(remote.adbDiagnosticMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = adbHost, onValueChange = { adbHost = it }, label = { Text("IP / Host") }, singleLine = true, modifier = Modifier.weight(1.4f))
                                OutlinedTextField(value = adbPairPort, onValueChange = { adbPairPort = it }, label = { Text("Pair Port") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                                OutlinedTextField(value = adbCode, onValueChange = { adbCode = it }, label = { Text("Code") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { callbacks.onPairWirelessAdb(adbHost, adbPairPort.toIntOrNull() ?: 0, adbCode) },
                                    enabled = !remote.busy,
                                    modifier = Modifier.weight(1f).testTag("remote_adb_pair")
                                ) { Text("Pair Wireless") }
                                OutlinedTextField(value = adbConnectPort, onValueChange = { adbConnectPort = it }, label = { Text("Conn Port") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.width(108.dp))
                                Button(
                                    onClick = { callbacks.onConnectWirelessAdb(adbHost, adbConnectPort.toIntOrNull() ?: 5555) },
                                    enabled = !remote.busy,
                                    modifier = Modifier.weight(1f).testTag("remote_adb_connect")
                                ) { Text("Connect") }
                            }
                        }
                    }
                }

                // Multi-Device Dashboard
                if (remote.trustedDevices.isEmpty()) {
                    item {
                        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                            Text("No paired or connected devices yet. Pair via Wireless ADB or Secure Remote above.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
                        }
                    }
                } else {
                    items(remote.trustedDevices, key = { it.deviceId }) { dev ->
                        val snap = remote.snapshots[dev.deviceId] ?: RemoteDeviceSnapshot(dev.deviceId)
                        RemoteDeviceDashboardCard(
                            record = dev,
                            snapshot = snap,
                            pullPath = pullPath,
                            onPullPathChange = { pullPath = it },
                            onRunOp = { op, path -> callbacks.onRunOperation(dev.deviceId, op, false, path) },
                            onDisconnect = { callbacks.onDisconnectDevice(dev.deviceId) },
                            onRevoke = { callbacks.onRevokeDevice(dev.deviceId) }
                        )
                    }
                }
            } else {
                // Audit Log Tab
                if (remote.operationLogs.isEmpty()) {
                    item {
                        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                            Text("No remote operations logged in this session yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
                        }
                    }
                } else {
                    items(remote.operationLogs, key = { it.id }) { entry ->
                        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainer, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${entry.deviceLabel} • ${entry.operation}", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    Text(if (entry.allowed) "OK" else "BLOCKED", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold), color = if (entry.allowed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                                }
                                Text(entry.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(formatRemoteTime(entry.timestampMs), style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(14.dp)) }
        }
    }

    // Explicit Confirmation Dialog for Sensitive Remote Operations
    val pending = remote.pendingSensitiveOp
    if (pending != null) {
        AlertDialog(
            onDismissRequest = callbacks.onDismissPendingOp,
            title = { Text("Confirm ${pending.scope.label}") },
            text = { Text("${pending.summary}\n\n${pending.filePathOrName?.let { "Target: $it\n\n" } ?: ""}Only proceed if you explicitly authorized this action on this session.") },
            confirmButton = {
                Button(
                    onClick = { callbacks.onRunOperation(pending.deviceId, pending.scope, true, pending.filePathOrName) },
                    modifier = Modifier.testTag("remote_confirm_sensitive_op")
                ) { Text("Allow Once") }
            },
            dismissButton = {
                TextButton(onClick = callbacks.onDismissPendingOp) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun RemoteDeviceDashboardCard(
    record: RemoteDeviceRecord,
    snapshot: RemoteDeviceSnapshot,
    pullPath: String,
    onPullPathChange: (String) -> Unit,
    onRunOp: (RemoteOperationScope, String?) -> Unit,
    onDisconnect: () -> Unit,
    onRevoke: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(
            1.2.dp,
            when (snapshot.status) {
                RemoteConnectionStatus.CONNECTED -> MaterialTheme.colorScheme.primary
                RemoteConnectionStatus.REVOKED -> MaterialTheme.colorScheme.error
                else -> MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${record.manufacturer} ${record.model}".trim(), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Android ${record.androidVersion} (API ${record.apiLevel}) • ${record.connectionType.label}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (snapshot.status == RemoteConnectionStatus.CONNECTED) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = snapshot.status.label,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
                        color = if (snapshot.status == RemoteConnectionStatus.REVOKED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Bat: ${snapshot.battery.levelPercent?.let { "$it%" } ?: "N/A"} (${snapshot.battery.temperatureC?.let { String.format(Locale.US, "%.1f°C", it) } ?: "N/A"})",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily)
                )
                Text(
                    text = "Free: ${snapshot.storage.freeGb?.let { String.format(Locale.US, "%.1f GB", it) } ?: "N/A"}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily)
                )
                snapshot.latencyMs?.let {
                    Text("${it}ms", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily))
                }
            }

            snapshot.diagnosticsSummary?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            snapshot.lastError?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }

            // Authorized allowlisted operations
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = { onRunOp(RemoteOperationScope.DEVICE_INFO, null) }, modifier = Modifier.weight(1f)) {
                    Text("Info", maxLines = 1)
                }
                OutlinedButton(onClick = { onRunOp(RemoteOperationScope.BATTERY_THERMAL, null) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.BatteryChargingFull, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(2.dp))
                    Text("Bat", maxLines = 1)
                }
                OutlinedButton(onClick = { onRunOp(RemoteOperationScope.STORAGE_INSPECT, null) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Storage, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(2.dp))
                    Text("Disk", maxLines = 1)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = pullPath,
                    onValueChange = onPullPathChange,
                    label = { Text("Safe file name / /sdcard/ path") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(onClick = { onRunOp(RemoteOperationScope.FILE_TRANSFER, pullPath) }) {
                    Text("Transfer")
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onRunOp(RemoteOperationScope.SCREEN_VIEW_REQUEST, null) }, modifier = Modifier.weight(1f)) {
                    Text("Screen Req")
                }
                OutlinedButton(onClick = onDisconnect, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.LinkOff, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Disconnect")
                }
                Button(
                    onClick = onRevoke,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Block, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Revoke")
                }
            }
        }
    }
}

private fun formatRemoteTime(ms: Long): String =
    SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(ms))
