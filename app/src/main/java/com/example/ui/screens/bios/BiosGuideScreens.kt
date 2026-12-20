package com.example.ui.screens.bios

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.RiskLevel
import com.example.ui.components.BiosAsciiProgressBar
import com.example.ui.components.BiosCommandBlock
import com.example.ui.components.BiosDoubleDivider
import com.example.ui.components.BiosFrameBox
import com.example.ui.components.BiosMenuItemRow
import com.example.ui.theme.AwardBiosColors
import com.example.ui.theme.BiosTextStyles
import com.example.ui.viewmodel.MaestroUiState

@Composable
fun BiosGuideListScreen(
    state: MaestroUiState,
    onOpenStep: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        BiosFrameBox(
            title = "SYSTEMLESS ROOT SETUP (${state.completedCount}/${state.totalStepsCount})",
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "PROGRESS:",
                        style = BiosTextStyles.BodyCompact,
                        color = AwardBiosColors.VgaLightGray
                    )
                    BiosAsciiProgressBar(progressPercent = state.progressPercent, segments = 12)
                }
                BiosDoubleDivider(modifier = Modifier.padding(vertical = 4.dp))
                state.steps.forEach { step ->
                    val done = step.id in state.completedStepIds
                    BiosMenuItemRow(
                        label = "${step.biosMenuCode}  ${step.shortTitle}",
                        rightTag = if (done) "[DONE]" else "[TODO]",
                        selected = state.selectedBiosStepId == step.id,
                        onClick = { onOpenStep(step.id) },
                        labelColor = if (done) AwardBiosColors.VgaGreen else AwardBiosColors.VgaYellow,
                        modifier = Modifier.testTag("bios_step_row_${step.stepNumber}")
                    )
                }
                BiosDoubleDivider(modifier = Modifier.padding(vertical = 6.dp))
                Text(
                    text = "Select any procedure above to inspect detailed instructions, risk rating, and copyable commands.",
                    style = BiosTextStyles.BodyCompact,
                    color = AwardBiosColors.VgaCyan,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
fun BiosGuideDetailScreen(
    state: MaestroUiState,
    onToggleComplete: (String) -> Unit,
    onCopyCommand: (String, String) -> Unit,
    onNavigatePrevNext: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val step = state.selectedBiosStep
    val isDone = step.id in state.completedStepIds
    val currentIdx = state.steps.indexOfFirst { it.id == step.id }
    val prevStep = state.steps.getOrNull(currentIdx - 1)
    val nextStep = state.steps.getOrNull(currentIdx + 1)

    val riskColor = when (step.risk) {
        RiskLevel.LOW -> AwardBiosColors.VgaGreen
        RiskLevel.MODERATE -> AwardBiosColors.VgaCyan
        RiskLevel.HIGH -> AwardBiosColors.VgaYellow
        RiskLevel.CRITICAL -> AwardBiosColors.VgaBrightRed
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        BiosFrameBox(
            title = "STEP 0${step.stepNumber}: ${step.shortTitle.uppercase()}",
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = step.phase.biosCode,
                        style = BiosTextStyles.BodyCompact,
                        color = AwardBiosColors.VgaLightGray
                    )
                    Text(
                        text = "[${step.risk.label}]",
                        style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                        color = riskColor
                    )
                }

                Text(
                    text = step.title,
                    style = BiosTextStyles.Header,
                    color = AwardBiosColors.VgaYellow
                )

                Text(
                    text = step.summary,
                    style = BiosTextStyles.Body,
                    color = AwardBiosColors.VgaWhite
                )

                // Classic interactive BIOS toggle row for completion status
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .border(1.dp, if (isDone) AwardBiosColors.VgaGreen else AwardBiosColors.VgaYellow)
                        .background(if (isDone) AwardBiosColors.VgaDarkBlue else AwardBiosColors.VgaRedBar)
                        .clickable { onToggleComplete(step.id) }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .testTag("bios_toggle_step_done"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "STATUS:",
                        style = BiosTextStyles.MenuItem,
                        color = AwardBiosColors.VgaWhite
                    )
                    Text(
                        text = if (isDone) "[  COMPLETED  ]" else "[ MARK DONE! ]",
                        style = BiosTextStyles.Command.copy(fontWeight = FontWeight.Bold),
                        color = if (isDone) AwardBiosColors.VgaGreen else AwardBiosColors.VgaYellow
                    )
                }

                BiosDoubleDivider()

                Text(
                    text = "PROCEDURE:",
                    style = BiosTextStyles.SubHeader,
                    color = AwardBiosColors.VgaCyan
                )
                step.details.forEachIndexed { idx, detail ->
                    Text(
                        text = " ${idx + 1}. $detail",
                        style = BiosTextStyles.Body,
                        color = AwardBiosColors.VgaWhite
                    )
                }

                if (step.warning != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, AwardBiosColors.VgaBrightRed)
                            .background(AwardBiosColors.VgaRedBar.copy(alpha = 0.65f))
                            .padding(8.dp)
                    ) {
                        Text(
                            text = "!! WARNING !!",
                            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                            color = AwardBiosColors.VgaYellow
                        )
                        Text(
                            text = step.warning,
                            style = BiosTextStyles.BodyCompact,
                            color = AwardBiosColors.VgaWhite
                        )
                    }
                }

                if (step.tip != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, AwardBiosColors.VgaCyan)
                            .background(AwardBiosColors.VgaDarkBlue)
                            .padding(8.dp)
                    ) {
                        Text(
                            text = "BIOS NOTE:",
                            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                            color = AwardBiosColors.VgaCyan
                        )
                        Text(
                            text = step.tip,
                            style = BiosTextStyles.BodyCompact,
                            color = AwardBiosColors.VgaLightGray
                        )
                    }
                }

                if (step.commands.isNotEmpty()) {
                    BiosDoubleDivider()
                    Text(
                        text = "SHELL COMMANDS:",
                        style = BiosTextStyles.SubHeader,
                        color = AwardBiosColors.VgaYellow
                    )
                    step.commands.forEach { cmd ->
                        BiosCommandBlock(
                            command = cmd.command,
                            label = cmd.label,
                            onCopy = { onCopyCommand(cmd.command, cmd.label) }
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (prevStep != null) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .border(1.dp, AwardBiosColors.VgaLightGray)
                                .background(AwardBiosColors.VgaDarkBlue)
                                .clickable { onNavigatePrevNext(prevStep.id) }
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "< PREV (0${prevStep.stepNumber})",
                                style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                                color = AwardBiosColors.VgaYellow
                            )
                        }
                    }
                    if (nextStep != null) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .border(1.dp, AwardBiosColors.VgaYellow)
                                .background(AwardBiosColors.VgaRedBar)
                                .clickable { onNavigatePrevNext(nextStep.id) }
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "NEXT (0${nextStep.stepNumber}) >",
                                style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                                color = AwardBiosColors.VgaYellow
                            )
                        }
                    }
                }
            }
        }
    }
}
