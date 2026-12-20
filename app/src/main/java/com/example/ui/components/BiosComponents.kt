package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AwardBiosColors
import com.example.ui.theme.BiosTextStyles

/**
 * Draws an authentic Award Modular BIOS double-line VGA border frame.
 */
@Composable
fun BiosFrameBox(
    modifier: Modifier = Modifier,
    borderColor: Color = AwardBiosColors.VgaLightGray,
    backgroundColor: Color = AwardBiosColors.VgaBlue,
    title: String? = null,
    titleColor: Color = AwardBiosColors.VgaYellow,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .background(backgroundColor)
            .drawBehind {
                val outerPad = 3.dp.toPx()
                val gap = 3.dp.toPx()
                val strokeWidth = 1.5.dp.toPx()

                // Outer frame
                drawRect(
                    color = borderColor,
                    topLeft = Offset(outerPad, outerPad),
                    size = Size(size.width - outerPad * 2, size.height - outerPad * 2),
                    style = Stroke(width = strokeWidth)
                )
                // Inner frame
                val inner = outerPad + gap
                drawRect(
                    color = borderColor,
                    topLeft = Offset(inner, inner),
                    size = Size(size.width - inner * 2, size.height - inner * 2),
                    style = Stroke(width = strokeWidth)
                )
            }
            .padding(horizontal = 12.dp, vertical = 12.dp)
    ) {
        if (title != null) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(AwardBiosColors.VgaTealBar)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = title,
                        style = BiosTextStyles.SubHeader,
                        color = AwardBiosColors.VgaBlack,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                Spacer(Modifier.height(6.dp))
                Box(modifier = Modifier.fillMaxWidth(), content = content)
            }
        } else {
            content()
        }
    }
}

@Composable
fun BiosDoubleDivider(
    color: Color = AwardBiosColors.VgaLightGray,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(6.dp)
    ) {
        val stroke = 1.4.dp.toPx()
        drawLine(color = color, start = Offset(0f, 1.dp.toPx()), end = Offset(size.width, 1.dp.toPx()), strokeWidth = stroke)
        drawLine(color = color, start = Offset(0f, 4.dp.toPx()), end = Offset(size.width, 4.dp.toPx()), strokeWidth = stroke)
    }
}

@Composable
fun BiosMenuItemRow(
    label: String,
    rightTag: String? = null,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    labelColor: Color = AwardBiosColors.VgaYellow
) {
    val bgColor = if (selected) AwardBiosColors.VgaRedBar else Color.Transparent
    val fgColor = when {
        !enabled -> AwardBiosColors.VgaLightGray
        selected -> AwardBiosColors.VgaYellow
        else -> labelColor
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .background(bgColor)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = if (selected) "► " else "  ",
                style = BiosTextStyles.MenuItem,
                color = if (selected) AwardBiosColors.VgaWhite else AwardBiosColors.VgaCyan
            )
            Text(
                text = label,
                style = BiosTextStyles.MenuItem,
                color = fgColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (rightTag != null) {
            Spacer(Modifier.width(6.dp))
            Text(
                text = rightTag,
                style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                color = if (selected) AwardBiosColors.VgaWhite else AwardBiosColors.VgaCyan,
                maxLines = 1
            )
        }
    }
}

@Composable
fun BiosAsciiProgressBar(
    progressPercent: Int,
    modifier: Modifier = Modifier,
    segments: Int = 14
) {
    val filled = ((progressPercent.coerceIn(0, 100) / 100f) * segments).toInt()
    val bar = buildString {
        append('[')
        repeat(segments) { idx ->
            append(if (idx < filled) '█' else '░')
        }
        append("] ")
        append(progressPercent.toString().padStart(3, ' '))
        append('%')
    }
    Text(
        text = bar,
        style = BiosTextStyles.Command,
        color = if (progressPercent == 100) AwardBiosColors.VgaGreen else AwardBiosColors.VgaYellow,
        modifier = modifier
    )
}

@Composable
fun BiosCommandBlock(
    command: String,
    label: String? = null,
    onCopy: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, AwardBiosColors.VgaCyan)
            .background(AwardBiosColors.VgaDarkBlue)
            .clickable(onClick = onCopy)
            .padding(horizontal = 10.dp, vertical = 10.dp)
            .testTag("bios_copy_cmd")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label?.uppercase() ?: "COMMAND",
                style = BiosTextStyles.BodyCompact,
                color = AwardBiosColors.VgaLightGray,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "[ COPY ]",
                style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                color = AwardBiosColors.VgaYellow
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = "C:\\> $command",
            style = BiosTextStyles.Command,
            color = AwardBiosColors.VgaCyan
        )
    }
}

@Composable
fun BiosFunctionKeyBar(
    canGoBack: Boolean,
    onBack: () -> Unit,
    onHelp: () -> Unit,
    onSwitchToMaterial: () -> Unit,
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(AwardBiosColors.VgaBlue)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        BiosDoubleDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BiosKeyButton(
                keyCap = "ESC",
                label = if (canGoBack) "Back" else "Menu",
                onClick = onBack,
                enabled = canGoBack,
                modifier = Modifier
                    .weight(1f)
                    .testTag("bios_key_esc")
            )
            if (onMoveUp != null && onMoveDown != null) {
                BiosKeyButton(
                    keyCap = "▲▼",
                    label = "Move",
                    onClick = onMoveDown,
                    modifier = Modifier
                        .weight(0.9f)
                        .testTag("bios_key_move")
                )
            }
            BiosKeyButton(
                keyCap = "F1",
                label = "Help",
                onClick = onHelp,
                modifier = Modifier
                    .weight(0.9f)
                    .testTag("bios_key_f1")
            )
            BiosKeyButton(
                keyCap = "F10",
                label = "M3 UI",
                highlight = true,
                onClick = onSwitchToMaterial,
                modifier = Modifier
                    .weight(1.1f)
                    .testTag("bios_key_f10_switch_m3")
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(AwardBiosColors.VgaTealBar)
                .padding(vertical = 3.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Tap any item to execute  •  F10: Material 3",
                style = BiosTextStyles.BodyCompact.copy(fontSize = 10.sp),
                color = AwardBiosColors.VgaBlack,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun BiosKeyButton(
    keyCap: String,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    highlight: Boolean = false
) {
    val bg = when {
        highlight -> AwardBiosColors.VgaRedBar
        enabled -> AwardBiosColors.VgaDarkBlue
        else -> AwardBiosColors.VgaBlue
    }
    val borderColor = when {
        highlight -> AwardBiosColors.VgaYellow
        enabled -> AwardBiosColors.VgaLightGray
        else -> AwardBiosColors.VgaDarkGray
    }
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .border(1.dp, borderColor)
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = keyCap,
                style = BiosTextStyles.LegendKey,
                color = if (enabled) AwardBiosColors.VgaYellow else AwardBiosColors.VgaDarkGray,
                maxLines = 1
            )
            Text(
                text = label,
                style = BiosTextStyles.BodyCompact.copy(fontSize = 10.sp),
                color = if (enabled) AwardBiosColors.VgaWhite else AwardBiosColors.VgaDarkGray,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Subtle CRT horizontal scanline overlay for authentic retro VGA feel without hurting readability.
 */
@Composable
fun BiosCrtOverlay(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val step = 4.dp.toPx()
        var y = 0f
        while (y < size.height) {
            drawLine(
                color = Color.Black.copy(alpha = 0.085f),
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1.dp.toPx()
            )
            y += step
        }
    }
}
