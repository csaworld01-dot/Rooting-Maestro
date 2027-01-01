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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.AdbConnectStrategy
import com.example.data.model.AdbConnectionState
import com.example.data.model.AdbTerminalUiState
import com.example.data.repository.TerminalLineKind
import com.example.ui.components.BiosDoubleDivider
import com.example.ui.components.BiosFrameBox
import com.example.ui.screens.material.AdbTerminalCallbacks
import com.example.ui.theme.AwardBiosColors
import com.example.ui.theme.BiosTextStyles

@Composable
fun BiosAdbTerminalScreen(
    adbState: AdbTerminalUiState,
    callbacks: AdbTerminalCallbacks,
    modifier: Modifier = Modifier
) {
    var cmdInput by rememberSaveable { mutableStateOf("") }
    val scrollState = rememberScrollState()

    LaunchedEffect(Unit) {
        callbacks.onRefreshEnv()
    }

    val statusColor = when (adbState.connectionState) {
        AdbConnectionState.CONNECTED -> AwardBiosColors.VgaGreen
        AdbConnectionState.PAIRING, AdbConnectionState.CONNECTING -> AwardBiosColors.VgaYellow
        AdbConnectionState.UNAUTHORIZED, AdbConnectionState.ERROR -> AwardBiosColors.VgaBrightRed
        AdbConnectionState.DISCONNECTED -> AwardBiosColors.VgaLightGray
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag("bios_adb_terminal_screen"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        BiosFrameBox(
            title = "STANDALONE ADB TERMINAL [ADB-ONLY / NO ROOT]",
            borderColor = AwardBiosColors.VgaCyan,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    text = "STATUS : ${adbState.statusBadgeText}",
                    style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                    color = statusColor
                )
                Text(
                    text = "TARGET : ${adbState.activeTarget.ifBlank { "NONE" }} | BIN: ${adbState.binaryInfo.source.shortBadge}",
                    style = BiosTextStyles.BodyCompact,
                    color = AwardBiosColors.VgaCyan
                )
                Text(
                    text = "MODE   : ${adbState.connectStrategy.shortLabel} | KEYS: ${if (adbState.adbKeysReady) "READY" else "AUTO"}",
                    style = BiosTextStyles.BodyCompact,
                    color = AwardBiosColors.VgaLightGray
                )
                BiosDoubleDivider()

                val isPairMode = adbState.connectStrategy == AdbConnectStrategy.WIRELESS_PAIR_AND_CONNECT
                if (isPairMode) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        BiosAdbInput("PAIR", adbState.pairPort, callbacks.onUpdatePairPort, true, Modifier.weight(1f))
                        BiosAdbInput("CODE", adbState.pairCode, callbacks.onUpdatePairCode, true, Modifier.weight(1f))
                    }
                } else {
                    BiosAdbInput("HOST", adbState.pairHost, callbacks.onUpdateHost, false, Modifier.fillMaxWidth())
                }
                BiosAdbInput("CONN PORT (127.0.0.1)", adbState.connectPort, callbacks.onUpdateConnectPort, true, Modifier.fillMaxWidth())

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    BiosAdbBtn(
                        label = if (isPairMode) "PAIR+CONNECT" else "CONNECT",
                        tag = "bios_adb_pair_connect",
                        onClick = callbacks.onPairAndConnect,
                        modifier = Modifier.weight(1.4f)
                    )
                    BiosAdbBtn("PROBE", "bios_adb_probe", callbacks.onRefreshEnv, Modifier.weight(0.8f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    BiosAdbBtn("DISC", "bios_adb_disconnect", callbacks.onDisconnect, Modifier.weight(1f))
                    BiosAdbBtn("KILL SRV", "bios_adb_kill", callbacks.onKillServer, Modifier.weight(1f))
                    BiosAdbBtn("CLEAR", "bios_adb_clear", callbacks.onClear, Modifier.weight(1f))
                }
            }
        }

        BiosFrameBox(
            title = "ADB CONSOLE OUTPUT [${adbState.lines.size}]",
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AwardBiosColors.VgaBlack)
                    .border(1.dp, AwardBiosColors.VgaCyan)
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                adbState.lines.takeLast(60).forEach { line ->
                    val col = when (line.kind) {
                        TerminalLineKind.PROMPT -> AwardBiosColors.VgaCyan
                        TerminalLineKind.STDOUT -> AwardBiosColors.VgaWhite
                        TerminalLineKind.STDERR -> AwardBiosColors.VgaYellow
                        TerminalLineKind.SYSTEM -> AwardBiosColors.VgaGreen
                        TerminalLineKind.EXIT_ERROR -> AwardBiosColors.VgaBrightRed
                    }
                    Text(line.text, style = BiosTextStyles.BodyCompact, color = col)
                }
            }
        }

        BiosFrameBox(title = "EXECUTE ADB COMMAND", modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, AwardBiosColors.VgaYellow)
                        .background(AwardBiosColors.VgaDarkBlue)
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("adb> ", style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold), color = AwardBiosColors.VgaYellow)
                    BasicTextField(
                        value = cmdInput,
                        onValueChange = { cmdInput = it },
                        singleLine = true,
                        textStyle = BiosTextStyles.BodyCompact.copy(color = AwardBiosColors.VgaWhite),
                        cursorBrush = SolidColor(AwardBiosColors.VgaYellow),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = {
                            if (cmdInput.isNotBlank() && !adbState.running) {
                                callbacks.onRunCommand(cmdInput)
                                cmdInput = ""
                            }
                        }),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("bios_adb_cmd_input")
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    if (adbState.running) {
                        BiosAdbBtn("STOP", "bios_adb_stop", callbacks.onStopCommand, Modifier.weight(1f))
                    } else {
                        BiosAdbBtn(
                            label = "RUN CMD",
                            tag = "bios_adb_run",
                            onClick = {
                                if (cmdInput.isNotBlank()) {
                                    callbacks.onRunCommand(cmdInput)
                                    cmdInput = ""
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    BiosAdbBtn("DEVICES", "bios_adb_quick_dev", { callbacks.onRunCommand("devices") }, Modifier.weight(1f))
                    BiosAdbBtn("ID", "bios_adb_quick_id", { callbacks.onRunCommand("shell id") }, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun BiosAdbInput(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    numeric: Boolean,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .border(1.dp, AwardBiosColors.VgaCyan)
            .background(AwardBiosColors.VgaDarkBlue)
            .padding(horizontal = 6.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("$label: ", style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold), color = AwardBiosColors.VgaYellow)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = BiosTextStyles.BodyCompact.copy(color = AwardBiosColors.VgaWhite),
            cursorBrush = SolidColor(AwardBiosColors.VgaYellow),
            keyboardOptions = KeyboardOptions(
                keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text
            ),
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun BiosAdbBtn(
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
