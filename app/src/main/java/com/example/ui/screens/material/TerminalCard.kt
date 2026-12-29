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
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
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
import com.example.data.model.ShellExecutionBackend
import com.example.data.repository.TerminalLine
import com.example.data.repository.TerminalLineKind
import com.example.data.repository.TerminalSessionEngine
import com.example.data.repository.TerminalSessionState
import com.example.ui.theme.JetBrainsMonoFontFamily

private val TerminalScreenBg = Color(0xFF0A0F11)
private val TerminalHeaderBg = Color(0xFF10181B)
private val TerminalBorderColor = Color(0xFF1F332B)
private val TerminalGreen = Color(0xFF34D399)
private val TerminalCyan = Color(0xFF38BDF8)
private val TerminalAmber = Color(0xFFFBBF24)
private val TerminalRed = Color(0xFFF87171)
private val TerminalMuted = Color(0xFF94A3B8)
private val TerminalStdout = Color(0xFFE5EFEA)

@Composable
internal fun TerminalCard(
    terminalState: TerminalSessionState,
    isRooted: Boolean,
    shizukuReady: Boolean,
    shellBackend: ShellExecutionBackend,
    onSelectBackend: (ShellExecutionBackend) -> Unit,
    onRunCommand: (String) -> Unit,
    onStopCommand: () -> Unit,
    onClear: () -> Unit,
    onReset: () -> Unit,
    onCopyText: (String, String) -> Unit,
    modifier: Modifier = Modifier,
    outputHeight: Dp = 260.dp
) {
    var fullscreenOpen by rememberSaveable { mutableStateOf(false) }

    TerminalSurface(
        terminalState = terminalState,
        isRooted = isRooted,
        shizukuReady = shizukuReady,
        shellBackend = shellBackend,
        onSelectBackend = onSelectBackend,
        onRunCommand = onRunCommand,
        onStopCommand = onStopCommand,
        onClear = onClear,
        onReset = onReset,
        onCopyText = onCopyText,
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
                    .background(TerminalScreenBg)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .imePadding()
                    .padding(8.dp)
            ) {
                TerminalSurface(
                    terminalState = terminalState,
                    isRooted = isRooted,
                    shizukuReady = shizukuReady,
                    shellBackend = shellBackend,
                    onSelectBackend = onSelectBackend,
                    onRunCommand = onRunCommand,
                    onStopCommand = onStopCommand,
                    onClear = onClear,
                    onReset = onReset,
                    onCopyText = onCopyText,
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
private fun TerminalSurface(
    terminalState: TerminalSessionState,
    isRooted: Boolean,
    shizukuReady: Boolean,
    shellBackend: ShellExecutionBackend,
    onSelectBackend: (ShellExecutionBackend) -> Unit,
    onRunCommand: (String) -> Unit,
    onStopCommand: () -> Unit,
    onClear: () -> Unit,
    onReset: () -> Unit,
    onCopyText: (String, String) -> Unit,
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    outputHeight: Dp,
    modifier: Modifier = Modifier
) {
    var inputField by remember { mutableStateOf(TextFieldValue("")) }
    var historyCursor by remember { mutableIntStateOf(-1) }
    val listState = rememberLazyListState()

    val resolvedIsRoot = when (shellBackend) {
        ShellExecutionBackend.AUTO -> isRooted
        ShellExecutionBackend.ROOT -> isRooted
        ShellExecutionBackend.SHIZUKU -> terminalState.isRootBacked && shizukuReady
        ShellExecutionBackend.USER -> false
    }
    val resolvedIsShizuku = when (shellBackend) {
        ShellExecutionBackend.AUTO -> !isRooted && shizukuReady
        ShellExecutionBackend.SHIZUKU -> shizukuReady
        else -> false
    }
    val promptLabel = TerminalSessionEngine.formatPrompt(
        cwd = terminalState.cwd,
        isRoot = resolvedIsRoot,
        isShizuku = resolvedIsShizuku
    )
    val shortUser = when {
        resolvedIsRoot -> "root@maestro"
        resolvedIsShizuku -> "shell@maestro"
        else -> "user@maestro"
    }
    val statusDotColor = when {
        terminalState.running -> TerminalAmber
        terminalState.lastExitCode != null && terminalState.lastExitCode != 0 -> TerminalRed
        else -> TerminalGreen
    }

    LaunchedEffect(terminalState.lines.size, terminalState.running) {
        if (terminalState.lines.isNotEmpty()) {
            listState.animateScrollToItem(terminalState.lines.lastIndex)
        }
    }

    fun submitCurrent() {
        val cmd = inputField.text.trim()
        if (cmd.isEmpty() || terminalState.running) return
        onRunCommand(cmd)
        inputField = TextFieldValue("")
        historyCursor = -1
    }

    fun recallHistory(step: Int) {
        val hist = terminalState.commandHistory
        if (hist.isEmpty()) return
        val nextCursor = when {
            historyCursor == -1 && step < 0 -> hist.lastIndex
            historyCursor == -1 -> -1
            else -> (historyCursor + step).coerceIn(-1, hist.lastIndex)
        }
        historyCursor = nextCursor
        val nextText = if (nextCursor in hist.indices) hist[nextCursor] else ""
        inputField = TextFieldValue(text = nextText, selection = TextRange(nextText.length))
    }

    fun appendToken(token: String) {
        val current = inputField.text
        val cursor = inputField.selection.end.coerceIn(0, current.length)
        val updated = current.substring(0, cursor) + token + current.substring(cursor)
        inputField = TextFieldValue(updated, TextRange(cursor + token.length))
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = TerminalScreenBg),
        border = BorderStroke(1.dp, TerminalBorderColor),
        modifier = modifier.testTag(if (isFullscreen) "terminal_fullscreen_card" else "home_terminal_card")
    ) {
        Column(modifier = if (isFullscreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth()) {
            // Header chrome
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TerminalHeaderBg)
                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(statusDotColor)
                    )
                    Icon(
                        imageVector = Icons.Filled.Terminal,
                        contentDescription = null,
                        tint = TerminalGreen,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = shortUser,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = TerminalStdout,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${TerminalSessionEngine.shortDisplayPath(terminalState.cwd)} · ${terminalState.activeBackendLabel}" +
                                if (terminalState.running) " · running"
                                else terminalState.lastExitCode?.let { " · rc=$it" }.orEmpty(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily
                            ),
                            color = if (terminalState.lastExitCode != null && terminalState.lastExitCode != 0 && !terminalState.running) {
                                TerminalRed
                            } else {
                                TerminalMuted
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            val transcript = terminalState.lines.joinToString("\n") { it.text }
                            onCopyText(transcript, "Terminal output")
                        },
                        modifier = Modifier.testTag("terminal_copy_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = "Copy terminal output",
                            tint = TerminalMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onClear,
                        modifier = Modifier.testTag("terminal_clear_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteSweep,
                            contentDescription = "Clear terminal output",
                            tint = TerminalMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onReset,
                        modifier = Modifier.testTag("terminal_reset_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.RestartAlt,
                            contentDescription = "Reset terminal session",
                            tint = TerminalMuted,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(
                        onClick = onToggleFullscreen,
                        modifier = Modifier.testTag("terminal_fullscreen_toggle")
                    ) {
                        Icon(
                            imageVector = if (isFullscreen) Icons.Filled.CloseFullscreen else Icons.Filled.OpenInFull,
                            contentDescription = if (isFullscreen) "Exit fullscreen terminal" else "Expand terminal fullscreen",
                            tint = TerminalGreen,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Compact backend switcher
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TerminalHeaderBg.copy(alpha = 0.7f))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ShellExecutionBackend.entries.forEach { mode ->
                    val available = when (mode) {
                        ShellExecutionBackend.ROOT -> isRooted
                        ShellExecutionBackend.SHIZUKU -> shizukuReady
                        else -> true
                    }
                    FilterChip(
                        selected = shellBackend == mode,
                        onClick = { onSelectBackend(mode) },
                        label = {
                            Text(
                                text = if (!available) "${mode.label} (off)" else mode.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily
                                ),
                                color = if (shellBackend == mode) TerminalGreen else TerminalMuted
                            )
                        },
                        modifier = Modifier.testTag("terminal_backend_${mode.name.lowercase()}")
                    )
                }
            }

            // Scrollback buffer
            val outputModifier = if (isFullscreen) {
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(TerminalScreenBg)
            } else {
                Modifier
                    .fillMaxWidth()
                    .height(outputHeight)
                    .background(TerminalScreenBg)
            }
            SelectionContainer(modifier = outputModifier) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    items(items = terminalState.lines, key = { it.id }) { line ->
                        TerminalLineRow(line = line)
                    }
                    if (terminalState.running) {
                        item(key = "term_running_spinner") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(top = 4.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(13.dp),
                                    strokeWidth = 2.dp,
                                    color = TerminalAmber
                                )
                                Text(
                                    text = "Executing...",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 12.sp
                                    ),
                                    color = TerminalAmber
                                )
                            }
                        }
                    }
                }
            }

            // Divider
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(TerminalBorderColor)
            )

            // Interactive prompt input row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TerminalHeaderBg)
                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (resolvedIsRoot) "# " else "$ ",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    ),
                    color = if (resolvedIsRoot) TerminalAmber else TerminalGreen
                )
                Box(modifier = Modifier.weight(1f)) {
                    if (inputField.text.isEmpty()) {
                        Text(
                            text = promptLabel,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp
                            ),
                            color = TerminalMuted.copy(alpha = 0.65f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = inputField,
                        onValueChange = {
                            inputField = it
                            historyCursor = -1
                        },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 13.sp,
                            color = TerminalStdout
                        ),
                        cursorBrush = SolidColor(TerminalGreen),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Ascii,
                            imeAction = ImeAction.Send
                        ),
                        keyboardActions = KeyboardActions(onSend = { submitCurrent() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                            .testTag("terminal_input")
                    )
                }
                if (terminalState.running) {
                    IconButton(
                        onClick = onStopCommand,
                        modifier = Modifier.testTag("terminal_stop_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Stop,
                            contentDescription = "Stop running command",
                            tint = TerminalRed,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                } else {
                    IconButton(
                        onClick = { submitCurrent() },
                        enabled = inputField.text.isNotBlank(),
                        modifier = Modifier.testTag("terminal_send_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Run terminal command",
                            tint = if (inputField.text.isNotBlank()) TerminalGreen else TerminalMuted.copy(alpha = 0.45f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Quick-keys & one-tap utilities toolbar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TerminalScreenBg)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TerminalKeyChip(label = "↑", contentDescription = "Previous command", onClick = { recallHistory(-1) })
                TerminalKeyChip(label = "↓", contentDescription = "Next command", onClick = { recallHistory(+1) })
                TerminalKeyChip(label = "CTRL+C", contentDescription = "Interrupt or clear input", accent = TerminalRed) {
                    if (terminalState.running) onStopCommand() else inputField = TextFieldValue("")
                }
                TerminalKeyChip(label = "|", contentDescription = "Insert pipe") { appendToken(" | ") }
                TerminalKeyChip(label = "/", contentDescription = "Insert slash") { appendToken("/") }
                TerminalKeyChip(label = "-", contentDescription = "Insert dash") { appendToken("-") }
                TerminalKeyChip(label = "~", contentDescription = "Insert tilde") { appendToken("~") }
                TerminalKeyChip(label = "ls -la", contentDescription = "Run ls -la") { onRunCommand("ls -la") }
                TerminalKeyChip(label = "pwd", contentDescription = "Run pwd") { onRunCommand("pwd") }
                TerminalKeyChip(label = "id", contentDescription = "Run id") { onRunCommand("id") }
                TerminalKeyChip(label = "uname -a", contentDescription = "Run uname -a") { onRunCommand("uname -a") }
                TerminalKeyChip(label = "help", contentDescription = "Show terminal help") { onRunCommand("help") }
                TerminalKeyChip(label = "clear", contentDescription = "Clear terminal") { onClear() }
            }
        }
    }
}

@Composable
private fun TerminalLineRow(line: TerminalLine) {
    val defaultColor = when (line.kind) {
        TerminalLineKind.PROMPT -> TerminalGreen
        TerminalLineKind.STDOUT -> TerminalStdout
        TerminalLineKind.STDERR -> TerminalRed
        TerminalLineKind.SYSTEM -> TerminalCyan
        TerminalLineKind.EXIT_ERROR -> TerminalAmber
    }
    val annotated: AnnotatedString = remember(line.text, line.kind) {
        if (line.kind == TerminalLineKind.STDOUT && line.text.contains('\u001B')) {
            buildAnnotatedString {
                TerminalSessionEngine.parseAnsiSegments(line.text).forEach { seg ->
                    pushStyle(
                        SpanStyle(
                            color = seg.color ?: defaultColor,
                            fontWeight = if (seg.bold) FontWeight.Bold else FontWeight.Normal
                        )
                    )
                    append(seg.text)
                    pop()
                }
            }
        } else {
            AnnotatedString(line.text)
        }
    }
    Text(
        text = annotated,
        style = MaterialTheme.typography.bodySmall.copy(
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontWeight = if (line.kind == TerminalLineKind.PROMPT) FontWeight.SemiBold else FontWeight.Normal
        ),
        color = defaultColor
    )
}

@Composable
private fun TerminalKeyChip(
    label: String,
    contentDescription: String,
    accent: Color = TerminalStdout,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = TerminalHeaderBg,
        border = BorderStroke(1.dp, TerminalBorderColor),
        modifier = Modifier.minimumInteractiveComponentSize()
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Medium
                ),
                color = accent,
                maxLines = 1
            )
        }
    }
}
