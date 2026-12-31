package com.example.ui.screens.aptio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.Vt323FontFamily
import kotlin.math.floor

internal enum class AptioArrowDirection { UP, DOWN, LEFT, RIGHT }

/**
 * Shared 16-bit VGA pixel-monospace style using VT323 at its native Normal weight
 * (no faux-bold smearing, no smooth serif/sans fallbacks, tight vertical bounds).
 */
internal fun aptioVgaStyle(
    size: TextUnit = 16.sp,
    lineHeight: TextUnit = size * 1.08f,
    color: Color = AptioColors.PureBlack,
    textAlign: TextAlign = TextAlign.Start
): TextStyle = TextStyle(
    fontFamily = Vt323FontFamily,
    fontWeight = FontWeight.Normal,
    fontSize = size,
    lineHeight = lineHeight,
    letterSpacing = 0.2.sp,
    fontFeatureSettings = "tnum",
    color = color,
    textAlign = textAlign,
    platformStyle = PlatformTextStyle(includeFontPadding = false),
    lineHeightStyle = LineHeightStyle(
        alignment = LineHeightStyle.Alignment.Center,
        trim = LineHeightStyle.Trim.Both
    )
)

@Composable
internal fun AptioText(
    text: String,
    modifier: Modifier = Modifier,
    size: TextUnit = 16.sp,
    lineHeight: TextUnit = size * 1.08f,
    color: Color = AptioColors.PureBlack,
    textAlign: TextAlign = TextAlign.Start,
    maxLines: Int = Int.MAX_VALUE
) {
    Text(
        text = text,
        style = aptioVgaStyle(
            size = size,
            lineHeight = lineHeight,
            color = color,
            textAlign = textAlign
        ),
        maxLines = maxLines,
        softWrap = maxLines > 1,
        modifier = modifier
    )
}

/**
 * Sharp, zero-curve pixel-grid arrow glyph (pure axis-aligned rectangles, no font fallback).
 */
@Composable
internal fun AptioPixelArrow(
    direction: AptioArrowDirection,
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(12.dp)) {
        val grid = 5
        val cellW = floor(size.width / grid).coerceAtLeast(1f)
        val cellH = floor(size.height / grid).coerceAtLeast(1f)
        val originX = floor((size.width - cellW * grid) / 2f)
        val originY = floor((size.height - cellH * grid) / 2f)

        fun px(gx: Int, gy: Int) {
            drawRect(
                color = color,
                topLeft = Offset(originX + gx * cellW, originY + gy * cellH),
                size = Size(cellW, cellH)
            )
        }

        when (direction) {
            AptioArrowDirection.UP -> {
                px(2, 0)
                px(1, 1); px(2, 1); px(3, 1)
                px(0, 2); px(1, 2); px(2, 2); px(3, 2); px(4, 2)
                px(2, 3); px(2, 4)
            }
            AptioArrowDirection.DOWN -> {
                px(2, 0); px(2, 1)
                px(0, 2); px(1, 2); px(2, 2); px(3, 2); px(4, 2)
                px(1, 3); px(2, 3); px(3, 3)
                px(2, 4)
            }
            AptioArrowDirection.LEFT -> {
                px(0, 2)
                px(1, 1); px(1, 2); px(1, 3)
                px(2, 0); px(2, 1); px(2, 2); px(2, 3); px(2, 4)
                px(3, 2); px(4, 2)
            }
            AptioArrowDirection.RIGHT -> {
                px(0, 2); px(1, 2)
                px(2, 0); px(2, 1); px(2, 2); px(2, 3); px(2, 4)
                px(3, 1); px(3, 2); px(3, 3)
                px(4, 2)
            }
        }
    }
}

@Composable
internal fun AptioHeaderBar(
    isLandscape: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(AptioColors.RoyalBlue)
            .padding(
                horizontal = 8.dp,
                vertical = if (isLandscape) 2.dp else 4.dp
            )
            .testTag("aptio_header_bar"),
        contentAlignment = Alignment.Center
    ) {
        AptioText(
            text = "Aptio Setup Utility - Copyright (C) 2012 American Megatrends, Inc.",
            size = if (isLandscape) 16.sp else 15.sp,
            lineHeight = if (isLandscape) 17.sp else 16.sp,
            color = AptioColors.PureWhite,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
internal fun AptioTabStrip(
    activeTab: AptioTab,
    isLandscape: Boolean,
    onSelectTab: (AptioTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(AptioColors.RoyalBlue)
            .then(
                if (isLandscape) Modifier else Modifier.horizontalScroll(rememberScrollState())
            )
            .padding(horizontal = if (isLandscape) 6.dp else 4.dp),
        horizontalArrangement = Arrangement.spacedBy(if (isLandscape) 4.dp else 2.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        AptioTab.entries.forEach { tab ->
            val isSelected = activeTab == tab
            Box(
                modifier = Modifier
                    .then(if (isLandscape) Modifier.weight(1f) else Modifier)
                    .minimumInteractiveComponentSize()
                    .heightIn(min = 48.dp)
                    .background(if (isSelected) AptioColors.CanvasGrey else AptioColors.RoyalBlue)
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                        role = Role.Tab
                    ) { onSelectTab(tab) }
                    .padding(horizontal = if (isLandscape) 10.dp else 9.dp, vertical = 6.dp)
                    .testTag("aptio_tab_${tab.name.lowercase()}"),
                contentAlignment = Alignment.Center
            ) {
                AptioText(
                    text = tab.label,
                    size = if (isLandscape) 18.sp else 16.sp,
                    lineHeight = if (isLandscape) 18.sp else 16.sp,
                    color = if (isSelected) AptioColors.RoyalBlue else AptioColors.InactiveTabText,
                    textAlign = TextAlign.Center,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
internal fun AptioFooterBar(
    isLandscape: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(AptioColors.RoyalBlue)
            .padding(
                horizontal = 8.dp,
                vertical = if (isLandscape) 2.dp else 4.dp
            )
            .testTag("aptio_footer_bar"),
        contentAlignment = Alignment.Center
    ) {
        AptioText(
            text = "Version 1.3.9.2 - Rooting Maestro BIOS Mode",
            size = if (isLandscape) 15.sp else 14.sp,
            lineHeight = if (isLandscape) 16.sp else 15.sp,
            color = AptioColors.PureWhite,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
internal fun AptioHeaderInfoBlock(
    headerPairs: List<AptioHeaderPair>,
    isLandscape: Boolean
) {
    val labelWeight = if (isLandscape) 0.34f else 0.44f
    val valueWeight = 1f - labelWeight
    val fontSize = if (isLandscape) 16.sp else 15.sp
    Column(verticalArrangement = Arrangement.spacedBy(if (isLandscape) 1.dp else 2.dp)) {
        headerPairs.forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                AptioText(
                    text = pair.label,
                    size = fontSize,
                    lineHeight = fontSize * 1.06f,
                    color = AptioColors.DarkGrey,
                    modifier = Modifier
                        .weight(labelWeight)
                        .padding(end = 6.dp)
                )
                AptioText(
                    text = pair.value,
                    size = fontSize,
                    lineHeight = fontSize * 1.06f,
                    color = AptioColors.PureBlack,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(valueWeight)
                )
            }
        }
    }
}

@Composable
internal fun AptioMenuRowsBlock(
    menuItems: List<AptioMenuItem>,
    selectedIndex: Int,
    isLandscape: Boolean,
    onSelectOrExecute: (Int, AptioMenuItem) -> Unit
) {
    val fontSize = if (isLandscape) 17.sp else 16.sp
    menuItems.forEachIndexed { idx, item ->
        val selected = idx == selectedIndex
        val fg = if (selected) AptioColors.PureWhite else AptioColors.RoyalBlue
        val bg = if (selected) AptioColors.RoyalBlue else AptioColors.CanvasGrey
        val prefix = if (item.isSubmenu) "> " else "  "

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .background(bg)
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() }
                ) { onSelectOrExecute(idx, item) }
                .padding(horizontal = 6.dp, vertical = 6.dp)
                .testTag("aptio_row_${item.id}"),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AptioText(
                text = "$prefix${item.label}",
                size = fontSize,
                lineHeight = fontSize * 1.08f,
                color = fg,
                modifier = Modifier.weight(1f)
            )
            if (item.valueText != null) {
                Spacer(Modifier.width(8.dp))
                AptioText(
                    text = item.valueText,
                    size = if (isLandscape) 16.sp else 15.sp,
                    lineHeight = fontSize * 1.05f,
                    color = fg,
                    textAlign = TextAlign.End
                )
            }
        }
    }
}

@Composable
internal fun AptioHelpPane(
    helpText: String,
    isLandscape: Boolean,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxHeight()) {
        // Upper context help area — full wrapping, scrollable if long, zero ellipsis
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = if (isLandscape) 5.dp else 6.dp)
                .testTag("aptio_help_text_pane")
        ) {
            AptioText(
                text = helpText,
                size = if (isLandscape) 15.sp else 14.sp,
                lineHeight = if (isLandscape) 16.sp else 15.sp,
                color = AptioColors.PureBlack
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(AptioColors.PureBlack)
        )

        // Lower static key legend — full names, zero truncation
        if (isLandscape) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .testTag("aptio_help_legend"),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                AptioLegendTwoColumnRow("<->:", "Select Screen", "F1:", "General Help")
                AptioLegendTwoColumnRow("^/v:", "Select Item", "F9:", "Optimized Defaults")
                AptioLegendTwoColumnRow("Enter:", "Select", "F10:", "Save & Exit")
                AptioLegendTwoColumnRow("+/-:", "Change Option", "ESC:", "Exit")
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 5.dp)
                    .testTag("aptio_help_legend"),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                AptioLegendPair("<->:", "Select Screen")
                AptioLegendPair("^/v:", "Select Item")
                AptioLegendPair("Enter:", "Select")
                AptioLegendPair("+/-:", "Change Option")
                AptioLegendPair("F1:", "General Help")
                AptioLegendPair("F9:", "Optimized Defaults")
                AptioLegendPair("F10:", "Save & Exit")
                AptioLegendPair("ESC:", "Exit")
            }
        }
    }
}

@Composable
private fun AptioLegendTwoColumnRow(
    leftKey: String,
    leftLabel: String,
    rightKey: String,
    rightLabel: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        AptioLegendPair(key = leftKey, label = leftLabel, modifier = Modifier.weight(1f), keyWidth = 40.dp)
        AptioLegendPair(key = rightKey, label = rightLabel, modifier = Modifier.weight(1f), keyWidth = 30.dp)
    }
}

@Composable
internal fun AptioLegendPair(
    key: String,
    label: String,
    modifier: Modifier = Modifier,
    keyWidth: androidx.compose.ui.unit.Dp = 40.dp
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.Top
    ) {
        AptioText(
            text = key,
            size = 13.sp,
            lineHeight = 14.sp,
            color = AptioColors.RoyalBlue,
            modifier = Modifier.width(keyWidth)
        )
        AptioText(
            text = label,
            size = 13.sp,
            lineHeight = 14.sp,
            color = AptioColors.PureBlack,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
internal fun AptioFrameKey(
    label: String,
    contentDescription: String,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 48.dp)
            .widthIn(min = 48.dp)
            .background(AptioColors.RoyalBlueSemi)
            .border(1.dp, AptioColors.PureWhite, RectangleShape)
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClickLabel = contentDescription,
                role = Role.Button,
                onClick = onClick
            )
            .semantics { this.contentDescription = contentDescription }
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        AptioText(
            text = label,
            size = 16.sp,
            lineHeight = 16.sp,
            color = AptioColors.PureWhite,
            maxLines = 1
        )
    }
}

@Composable
internal fun AptioArrowKey(
    direction: AptioArrowDirection,
    contentDescription: String,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 48.dp)
            .widthIn(min = 48.dp)
            .background(AptioColors.RoyalBlueSemi)
            .border(1.dp, AptioColors.PureWhite, RectangleShape)
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClickLabel = contentDescription,
                role = Role.Button,
                onClick = onClick
            )
            .semantics { this.contentDescription = contentDescription }
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        AptioPixelArrow(direction = direction, color = AptioColors.PureWhite)
    }
}

@Composable
internal fun AptioDialogButton(
    text: String,
    focused: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 48.dp)
            .background(if (focused) AptioColors.RoyalBlue else AptioColors.CanvasGrey)
            .border(
                width = 1.dp,
                color = if (focused) AptioColors.PureWhite else AptioColors.PureBlack,
                shape = RectangleShape
            )
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        AptioText(
            text = text,
            size = 16.sp,
            lineHeight = 17.sp,
            color = if (focused) AptioColors.PureWhite else AptioColors.RoyalBlue,
            maxLines = 1
        )
    }
}

@Composable
internal fun AptioConfirmDialog(
    dialog: AptioDialogType,
    focusYes: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ) { /* absorb outside taps */ },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(IntrinsicSize.Max)
                .widthIn(min = 260.dp, max = 380.dp)
                .padding(16.dp)
        ) {
            // Hard unblurred black offset shadow
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .offset(x = 6.dp, y = 6.dp)
                    .background(AptioColors.PureBlack)
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AptioColors.CanvasGrey)
                    .border(1.dp, AptioColors.PureBlack, RectangleShape)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp)
                    .testTag("aptio_confirm_dialog"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                AptioText(
                    text = dialog.prompt,
                    size = 18.sp,
                    lineHeight = 20.sp,
                    color = AptioColors.PureBlack,
                    textAlign = TextAlign.Center
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AptioDialogButton(
                        text = "[ ${dialog.confirmLabel} ]",
                        focused = focusYes,
                        tag = "aptio_dialog_yes",
                        onClick = onConfirm
                    )
                    AptioDialogButton(
                        text = "[ ${dialog.cancelLabel} ]",
                        focused = !focusYes,
                        tag = "aptio_dialog_no",
                        onClick = onDismiss
                    )
                }
            }
        }
    }
}
