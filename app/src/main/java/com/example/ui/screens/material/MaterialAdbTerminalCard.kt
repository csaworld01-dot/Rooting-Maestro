package com.example.ui.screens.material

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.AdbConnectStrategy
import com.example.data.model.AdbConnectionState
import com.example.data.model.AdbTerminalUiState
import com.example.data.repository.TerminalLine
import com.example.data.repository.TerminalLineKind
import com.example.data.repository.TerminalSessionEngine
import com.example.ui.theme.JetBrainsMonoFontFamily

// Distinct cyan/slate palette so users never confuse ADB-only Terminal with the green Root Terminal
private val AdbScreenBg = Color(0xFF071018)
private val AdbHeaderBg = Color(0xFF0C1A26)
private val AdbBorder = Color(0xFF1E3A52)
private val AdbAccentCyan = Color(0xFF38BDF8)
private val AdbGreen = Color(0xFF34D399)
private val AdbAmber = Color(0xFFFBBF24)
private val AdbRed = Color(0xFFF87171)
private val AdbMuted = Color(0xFF94A3B8)
private val AdbStdout = Color(0xFFE2EFF8)

data class AdbTerminalCallbacks(
    val onRefreshEnv: () -> Unit,
    val onUpdateHost: (String) -> Unit,
    val onUpdatePairPort: (String) -> Unit,
    val onUpdatePairCode: (String) -> Unit,
    val onUpdateConnectPort: (String) -> Unit,
    val onPairAndConnect: () -> Unit,
    val onRunCommand: (String) -> Unit,
    val onStopCommand: () -> Unit,
    val onDisconnect: () -> Unit,
    val onKillServer: () -> Unit,
    val onClear: () -> Unit,
    val onReset: () -> Unit,
    val onCopyText: (String, String) -> Unit
)

@Composable
internal fun MaterialAdbTerminalCard(
    adbState: AdbTerminalUiState,
    callbacks: AdbTerminalCallbacks,
    modifier: Modifier = Modifier,
    outputHeight: Dp = 250.dp
) {
    var fullscreenOpen by rememberSaveable { mutableStateOf(false) }

    AdbTerminalSurface(
        adbState = adbState,
        callbacks = callbacks,
        isFullscreen = false,
        onToggleFullscreen = { fullscreenOpen = true },
        outputHeight = outputHeight,
        modifier = modifier
    )

    if (fullscreenOpen) {
        Dialog(
            onDismissRequest = { fullscreenOpen = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(AdbScreenBg)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .imePadding()
                    .padding(8.dp)
            ) {
                AdbTerminalSurface(
                    adbState = adbState,
                    callbacks = callbacks,
                    isFullscreen = true,
                    onToggleFullscreen = { fullscreenOpen = false },
                    outputHeight = 0.dp,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
private fun AdbTerminalSurface(
    adbState: AdbTerminalUiState,
    callbacks: AdbTerminalCallbacks,
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    outputHeight: Dp,
    modifier: Modifier = Modifier
) {
    var inputValue by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(""))
    }
    var historyCursor by rememberSaveable { mutableIntStateOf(-1) }
    val listState = rememberLazyListState()

    LaunchedEffect(adbState.lines.size) {
        if (adbState.lines.isNotEmpty()) {
            listState.scrollToItem(adbState.lines.lastIndex)
        }
    }

    val statusColor = when (adbState.connectionState) {
        AdbConnectionState.CONNECTED -> AdbGreen
        AdbConnectionState.PAIRING, AdbConnectionState.CONNECTING -> AdbAmber
        AdbConnectionState.UNAUTHORIZED, AdbConnectionState.ERROR -> AdbRed
        AdbConnectionState.DISCONNECTED -> AdbMuted
    }

    val submitCurrent: () -> Unit = {
        val cmd = inputValue.text.trim()
        if (cmd.isNotEmpty() && !adbState.running) {
            callbacks.onRunCommand(cmd)
            inputValue = TextFieldValue("")
            historyCursor = -1
        }
    }

    Card(
        modifier = modifier.testTag(if (isFullscreen) "adb_terminal_fullscreen" else "adb_terminal_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = AdbScreenBg),
        border = BorderStroke(1.2.dp, if (adbState.isConnected) AdbAccentCyan.copy(alpha = 0.7f) else AdbBorder)
    ) {
        Column(modifier = if (isFullscreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth()) {
            // Header bar clearly labeling ADB-only privilege scope & active target
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AdbHeaderBg)
                    .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Usb, contentDescription = null, tint = AdbAccentCyan, modifier = Modifier.size(18.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "ADB Terminal",
                                color = AdbStdout,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = AdbAccentCyan.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, AdbAccentCyan.copy(alpha = 0.45f))
                            ) {
                                Text(
                                    text = "ADB ONLY • NO ROOT",
                                    color = AdbAccentCyan,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                    maxLines = 1
                                )
                            }
                        }
                        Text(
                            text = "${adbState.statusBadgeText}  •  ${adbState.activeTarget.ifBlank { "No target" }}",
                            color = statusColor,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("adb_terminal_status_line")
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = callbacks.onRefreshEnv,
                        modifier = Modifier.testTag("adb_terminal_probe_btn")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Probe ADB binary", tint = AdbAccentCyan, modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = {
                            val dump = adbState.lines.joinToString("\n") { it.text }
                            callbacks.onCopyText(dump, "ADB terminal output")
                        },
                        modifier = Modifier.testTag("adb_terminal_copy_btn")
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = "Copy ADB output", tint = AdbMuted, modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = callbacks.onClear,
                        modifier = Modifier.testTag("adb_terminal_clear_btn")
                    ) {
                        Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear ADB terminal", tint = AdbMuted, modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = callbacks.onReset,
                        modifier = Modifier.testTag("adb_terminal_reset_btn")
                    ) {
                        Icon(Icons.Filled.RestartAlt, contentDescription = "Reset ADB terminal", tint = AdbMuted, modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = onToggleFullscreen,
                        modifier = Modifier.testTag("adb_terminal_fullscreen_btn")
                    ) {
                        Icon(
                            if (isFullscreen) Icons.Filled.CloseFullscreen else Icons.Filled.OpenInFull,
                            contentDescription = if (isFullscreen) "Exit fullscreen" else "Open fullscreen",
                            tint = AdbAccentCyan,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Binary & API Strategy strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AdbHeaderBg.copy(alpha = 0.65f))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (adbState.binaryInfo.isAvailable) AdbGreen else AdbRed)
                )
                Text(
                    text = "${adbState.binaryInfo.source.shortBadge}  •  ${adbState.connectStrategy.shortLabel}  •  Keys: ${if (adbState.adbKeysReady) "OK" else "Auto"}",
                    color = AdbMuted,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    maxLines = 1
                )
            }

            // Compact split-screen-friendly Pair & Connect bar (127.0.0.1 loopback)
            val isPairMode = adbState.connectStrategy == AdbConnectStrategy.WIRELESS_PAIR_AND_CONNECT
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0A1620))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val fieldColors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AdbAccentCyan,
                    unfocusedBorderColor = AdbBorder,
                    focusedTextColor = AdbStdout,
                    unfocusedTextColor = AdbStdout,
                    focusedLabelColor = AdbAccentCyan,
                    unfocusedLabelColor = AdbMuted,
                    cursorColor = AdbAccentCyan
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isPairMode) {
                        OutlinedTextField(
                            value = adbState.pairPort,
                            onValueChange = callbacks.onUpdatePairPort,
                            label = { Text("Pair Port", fontSize = 10.sp, maxLines = 1) },
                            singleLine = true,
                            colors = fieldColors,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            textStyle = androidx.compose.ui.text.TextStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                color = AdbStdout
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("adb_pair_port_input")
                        )
                        OutlinedTextField(
                            value = adbState.pairCode,
                            onValueChange = callbacks.onUpdatePairCode,
                            label = { Text("6-Digit Code", fontSize = 10.sp, maxLines = 1) },
                            singleLine = true,
                            colors = fieldColors,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            textStyle = androidx.compose.ui.text.TextStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                color = AdbStdout
                            ),
                            modifier = Modifier
                                .weight(1.05f)
                                .testTag("adb_pair_code_input")
                        )
                    } else {
                        OutlinedTextField(
                            value = adbState.pairHost,
                            onValueChange = callbacks.onUpdateHost,
                            label = { Text("Host", fontSize = 10.sp, maxLines = 1) },
                            singleLine = true,
                            colors = fieldColors,
                            textStyle = androidx.compose.ui.text.TextStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                color = AdbStdout
                            ),
                            modifier = Modifier
                                .weight(1.3f)
                                .testTag("adb_host_input")
                        )
                    }
                    OutlinedTextField(
                        value = adbState.connectPort,
                        onValueChange = callbacks.onUpdateConnectPort,
                        label = { Text("Conn Port", fontSize = 10.sp, maxLines = 1) },
                        singleLine = true,
                        colors = fieldColors,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = androidx.compose.ui.text.TextStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = AdbStdout
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("adb_connect_port_input")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = callbacks.onPairAndConnect,
                        enabled = !adbState.running,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AdbAccentCyan,
                            contentColor = Color(0xFF04131E)
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("adb_pair_connect_btn")
                    ) {
                        Icon(Icons.Filled.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (isPairMode) "Pair & Connect (127.0.0.1)" else "Connect TCP/IP",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = callbacks.onDisconnect,
                        enabled = !adbState.running && adbState.activeTarget.isNotBlank(),
                        modifier = Modifier.testTag("adb_disconnect_btn")
                    ) {
                        Icon(
                            Icons.Filled.LinkOff,
                            contentDescription = "Disconnect ADB target",
                            tint = if (adbState.activeTarget.isNotBlank()) AdbAmber else AdbMuted.copy(alpha = 0.4f),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(
                        onClick = callbacks.onKillServer,
                        enabled = !adbState.running,
                        modifier = Modifier.testTag("adb_kill_server_btn")
                    ) {
                        Icon(
                            Icons.Filled.PowerSettingsNew,
                            contentDescription = "Kill ADB server",
                            tint = AdbRed,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            // Streaming scrollback output area
            val outputModifier = if (isFullscreen) {
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
            } else {
                Modifier
                    .fillMaxWidth()
                    .height(outputHeight)
            }

            SelectionContainer {
                LazyColumn(
                    state = listState,
                    modifier = outputModifier
                        .background(AdbScreenBg)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(adbState.lines, key = { it.id }) { line ->
                        AdbTerminalLineRow(line)
                    }
                }
            }

            // Quick ADB chips strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AdbHeaderBg)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(
                    "devices" to "devices",
                    "id" to "shell id",
                    "pkgs" to "shell pm list packages -3",
                    "ver" to "version",
                    "help" to "help"
                ).forEach { (label, cmd) ->
                    FilterChip(
                        selected = false,
                        onClick = { if (!adbState.running) callbacks.onRunCommand(cmd) },
                        label = { Text(label, fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp) },
                        modifier = Modifier.testTag("adb_chip_$label")
                    )
                }
                if (adbState.commandHistory.isNotEmpty()) {
                    FilterChip(
                        selected = false,
                        onClick = {
                            val nextIdx = (historyCursor + 1).coerceAtMost(adbState.commandHistory.lastIndex)
                            historyCursor = nextIdx
                            val recalled = adbState.commandHistory[adbState.commandHistory.lastIndex - nextIdx]
                            inputValue = TextFieldValue(recalled, TextRange(recalled.length))
                        },
                        label = { Text("↑ prev", fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp) },
                        modifier = Modifier.testTag("adb_chip_prev")
                    )
                }
            }

            // Prompt input row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0A141E))
                    .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "adb> ",
                    color = AdbAccentCyan,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Box(modifier = Modifier.weight(1f)) {
                    if (inputValue.text.isEmpty()) {
                        Text(
                            text = "devices  or  shell id  or  pm list packages",
                            color = AdbMuted.copy(alpha = 0.6f),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = inputValue,
                        onValueChange = { inputValue = it },
                        singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(
                            color = AdbStdout,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp
                        ),
                        cursorBrush = SolidColor(AdbAccentCyan),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            imeAction = ImeAction.Send
                        ),
                        keyboardActions = KeyboardActions(onSend = { submitCurrent() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("adb_terminal_input")
                    )
                }
                if (adbState.running) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = AdbAccentCyan
                        )
                        IconButton(
                            onClick = callbacks.onStopCommand,
                            modifier = Modifier.testTag("adb_terminal_stop_btn")
                        ) {
                            Icon(Icons.Filled.Stop, contentDescription = "Stop ADB command", tint = AdbRed, modifier = Modifier.size(18.dp))
                        }
                    }
                } else {
                    IconButton(
                        onClick = submitCurrent,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("adb_terminal_send_btn")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Run ADB command",
                            tint = AdbAccentCyan,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AdbTerminalLineRow(line: TerminalLine) {
    val baseColor = when (line.kind) {
        TerminalLineKind.PROMPT -> AdbAccentCyan
        TerminalLineKind.STDOUT -> AdbStdout
        TerminalLineKind.STDERR -> AdbAmber
        TerminalLineKind.SYSTEM -> AdbGreen
        TerminalLineKind.EXIT_ERROR -> AdbRed
    }
    val segments = remember(line.text) { TerminalSessionEngine.parseAnsiSegments(line.text) }
    val annotated = remember(segments, baseColor) {
        buildAnnotatedString {
            segments.forEach { seg ->
                pushStyle(
                    SpanStyle(
                        color = seg.color ?: baseColor,
                        fontWeight = if (seg.bold || line.kind == TerminalLineKind.PROMPT) FontWeight.Bold else FontWeight.Normal
                    )
                )
                append(seg.text)
                pop()
            }
        }
    }
    Text(
        text = annotated,
        fontFamily = JetBrainsMonoFontFamily,
        fontSize = 11.5.sp,
        lineHeight = 15.sp,
        color = baseColor
    )
}
