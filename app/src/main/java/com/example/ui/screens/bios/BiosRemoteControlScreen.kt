package com.example.ui.screens.bios

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.RemoteControlUiState
import com.example.data.model.RemoteDeviceSnapshot
import com.example.data.model.RemoteOperationScope
import com.example.ui.components.BiosDoubleDivider
import com.example.ui.components.BiosFrameBox
import com.example.ui.screens.material.RemoteControlCallbacks
import com.example.ui.theme.AwardBiosColors
import com.example.ui.theme.BiosTextStyles

@Composable
fun BiosRemoteControlScreen(
    remote: RemoteControlUiState,
    callbacks: RemoteControlCallbacks,
    modifier: Modifier = Modifier,
    onOpenAdbTerminal: (() -> Unit)? = null
) {
    var peerHost by remember { mutableStateOf("") }
    var peerPort by remember { mutableStateOf("47821") }
    var peerCode by remember { mutableStateOf("") }
    var adbHost by remember { mutableStateOf("") }
    var adbPort by remember { mutableStateOf("5555") }

    LaunchedEffect(Unit) { callbacks.onRefreshEnv() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag("bios_remote_control_screen"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        BiosFrameBox(title = "REMOTE CONTROL [ADB / AES-256-GCM]", modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("LOCAL FP: ${remote.localFingerprintShort} | NO UNRESTRICTED SHELL", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaYellow)
                Text("ADB BIN : ${if (remote.adbBinaryAvailable) "FOUND" else "MISSING"} | USB: ${remote.usbDevicesDetected.size}", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaCyan)
                remote.statusMessage?.let { Text(">> $it", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaGreen) }
                remote.errorMessage?.let { Text("ERR: $it", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaBrightRed) }

                BiosDoubleDivider()
                if (remote.secureListenerActive) {
                    Text("LISTENER ACTIVE PORT ${remote.secureListenerPort} | CODE: ${remote.pairingOffer?.code ?: "------"}", style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold), color = AwardBiosColors.VgaGreen)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        BiosRemoteBtn("NEW CODE", "bios_remote_regen", callbacks.onRegenerateCode, Modifier.weight(1f))
                        BiosRemoteBtn("STOP HOST", "bios_remote_stop", callbacks.onStopSecureHost, Modifier.weight(1f))
                    }
                } else {
                    BiosRemoteBtn("START SECURE HOST", "bios_remote_start", callbacks.onStartSecureHost)
                }

                BiosDoubleDivider()
                Text("PAIR SECURE PEER:", style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold), color = AwardBiosColors.VgaWhite)
                BiosInputRow("HOST", peerHost) { peerHost = it }
                BiosInputRow("PORT", peerPort) { peerPort = it }
                BiosInputRow("CODE", peerCode) { peerCode = it }
                BiosRemoteBtn(
                    label = "CONNECT SECURE PEER",
                    tag = "bios_remote_connect_peer",
                    onClick = {
                        callbacks.onConnectSecurePeer(peerHost, peerPort.toIntOrNull() ?: 47821, peerCode, null)
                    }
                )

                BiosDoubleDivider()
                Text("SECURE REMOTE HOST (OPT-IN):", style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold), color = AwardBiosColors.VgaYellow)
                Text("Encrypted peer-to-peer listener (separate from local ADB client).", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaLightGray)
                BiosDoubleDivider()
                Text("WIRELESS ADB (LOCAL CLIENT):", style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold), color = AwardBiosColors.VgaWhite)
                BiosInputRow("IP  ", adbHost) { adbHost = it }
                BiosInputRow("PORT", adbPort) { adbPort = it }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    BiosRemoteBtn("PROBE", "bios_remote_probe", callbacks.onRefreshEnv, Modifier.weight(1f))
                    BiosRemoteBtn("CONNECT ADB", "bios_remote_adb_conn", { callbacks.onConnectWirelessAdb(adbHost, adbPort.toIntOrNull() ?: 5555) }, Modifier.weight(1f))
                }
                if (onOpenAdbTerminal != null) {
                    BiosRemoteBtn("OPEN ADB TERMINAL [NO ROOT]", "bios_remote_open_adb_terminal", onOpenAdbTerminal)
                }
            }
        }

        BiosFrameBox(title = "PAIRED DEVICES [${remote.trustedDevices.size}]", modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (remote.trustedDevices.isEmpty()) {
                    Text("No devices paired.", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaLightGray)
                }
                remote.trustedDevices.forEach { dev ->
                    val snap = remote.snapshots[dev.deviceId] ?: RemoteDeviceSnapshot(dev.deviceId)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, AwardBiosColors.VgaCyan)
                            .background(AwardBiosColors.VgaDarkBlue)
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("${dev.model} [${snap.status.label}] (${dev.connectionType.label})", style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold), color = AwardBiosColors.VgaYellow)
                        Text("OS: ${dev.androidVersion} API ${dev.apiLevel} | BAT: ${snap.battery.levelPercent ?: "?"}% | FREE: ${snap.storage.freeGb ?: "?"}GB", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaCyan)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            BiosRemoteBtn("INFO", "bios_remote_info_${dev.deviceId}", { callbacks.onRunOperation(dev.deviceId, RemoteOperationScope.DEVICE_INFO, false, null) }, Modifier.weight(1f))
                            BiosRemoteBtn("DISC", "bios_remote_disc_${dev.deviceId}", { callbacks.onDisconnectDevice(dev.deviceId) }, Modifier.weight(1f))
                            BiosRemoteBtn("REVOKE", "bios_remote_rev_${dev.deviceId}", { callbacks.onRevokeDevice(dev.deviceId) }, Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        remote.pendingSensitiveOp?.let { pending ->
            BiosFrameBox(title = "CONFIRM SENSITIVE OP", borderColor = AwardBiosColors.VgaYellow, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(pending.summary, style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaYellow)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        BiosRemoteBtn("ALLOW ONCE", "bios_remote_allow_once", {
                            callbacks.onRunOperation(pending.deviceId, pending.scope, true, pending.filePathOrName)
                        }, Modifier.weight(1f))
                        BiosRemoteBtn("CANCEL", "bios_remote_cancel_op", callbacks.onDismissPendingOp, Modifier.weight(1f))
                    }
                }
            }
        }

        BiosFrameBox(title = "AUDIT LOG [${remote.operationLogs.size}]", modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                remote.operationLogs.take(8).forEach { log ->
                    Text("[${if (log.allowed) "OK" else "BLK"}] ${log.deviceLabel}: ${log.operation} - ${log.detail}", style = BiosTextStyles.BodyCompact, color = if (log.allowed) AwardBiosColors.VgaGreen else AwardBiosColors.VgaBrightRed)
                }
            }
        }
    }
}

@Composable
private fun BiosInputRow(label: String, value: String, onChange: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, AwardBiosColors.VgaCyan)
            .background(AwardBiosColors.VgaDarkBlue)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("$label: ", style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold), color = AwardBiosColors.VgaYellow)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = BiosTextStyles.BodyCompact.copy(color = AwardBiosColors.VgaWhite),
            cursorBrush = SolidColor(AwardBiosColors.VgaYellow),
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun BiosRemoteBtn(
    label: String,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .border(1.dp, AwardBiosColors.VgaYellow)
            .background(AwardBiosColors.VgaRedBar)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp)
            .testTag(tag),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("[ $label ]", style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold), color = AwardBiosColors.VgaYellow, maxLines = 1)
    }
}
