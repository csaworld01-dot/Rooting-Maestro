package com.example.ui.screens.bios

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.RiskLevel
import com.example.data.model.RootEngine
import com.example.data.model.WebLookupState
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
    onSelectEngine: (RootEngine) -> Unit,
    onSearchGuideWeb: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onOpenStep: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val report = state.deviceReport
    val match = state.exactMatch
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        BiosFrameBox(
            title = "DEVICE-AWARE GUIDE [WEB]",
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "MODEL  : ${report?.manufacturer ?: "Android"} ${report?.model ?: "Device"} (${report?.deviceCode ?: "device"})\n" +
                        "OS/API : Android ${report?.androidVersion ?: "?"} (API ${report?.sdkInt ?: "?"})\n" +
                        "BUILD  : ${match?.exactBuildId ?: report?.buildTags ?: "Unknown"}\n" +
                        "BL/SEC : ${report?.bootloaderVersion?.ifBlank { "Unknown" } ?: "Unknown"} | ${report?.securityPatch ?: "?"}\n" +
                        "KERNEL : ${report?.kernelVersion ?: "Unknown"}${match?.detectedKmi?.let { " ($it)" } ?: ""}\n" +
                        "TARGET : ${match?.exactStockFileName ?: report?.likelyTargetPartition ?: "boot.img"}",
                    style = BiosTextStyles.BodyCompact,
                    color = AwardBiosColors.VgaCyan
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RootEngine.entries.forEach { engine ->
                        val active = state.selectedEngine == engine
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .border(1.dp, if (active) AwardBiosColors.VgaYellow else AwardBiosColors.VgaCyan)
                                .background(if (active) AwardBiosColors.VgaRedBar else AwardBiosColors.VgaDarkBlue)
                                .clickable { onSelectEngine(engine) }
                                .testTag("bios_guide_engine_${engine.id}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = engine.shortName.uppercase(),
                                style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                                color = if (active) AwardBiosColors.VgaYellow else AwardBiosColors.VgaWhite
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .border(1.dp, AwardBiosColors.VgaYellow)
                        .background(AwardBiosColors.VgaRedBar)
                        .clickable(enabled = state.guideWebLookup !is WebLookupState.Loading, onClick = onSearchGuideWeb)
                        .padding(horizontal = 8.dp)
                        .testTag("bios_guide_web_button"),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (state.guideWebLookup is WebLookupState.Loading) {
                            "[ SEARCHING WEB... ]"
                        } else {
                            "[ FIND BEST ${state.selectedEngine.shortName.uppercase()} GUIDE ON WEB ]"
                        },
                        style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                        color = AwardBiosColors.VgaYellow
                    )
                }
                when (val lookup = state.guideWebLookup) {
                    is WebLookupState.Ready -> {
                        Text(
                            text = lookup.data.statusSummary,
                            style = BiosTextStyles.BodyCompact,
                            color = if (!lookup.data.isOfflineFallback) AwardBiosColors.VgaGreen else AwardBiosColors.VgaLightGray
                        )
                        lookup.data.links.take(5).forEach { link ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .border(1.dp, AwardBiosColors.VgaCyan)
                                    .background(AwardBiosColors.VgaDarkBlue)
                                    .clickable { onOpenUrl(link.url) }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "► ${link.title}",
                                    style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                                    color = AwardBiosColors.VgaYellow,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "[OPEN]",
                                    style = BiosTextStyles.BodyCompact,
                                    color = AwardBiosColors.VgaCyan
                                )
                            }
                        }
                    }
                    else -> Unit
                }
            }
        }

        BiosFrameBox(
            title = "${state.selectedEngine.shortName.uppercase()} SETUP (${state.completedCount}/${state.totalStepsCount})",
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
                    text = "All 8 steps above are dynamically tailored to your detected device specs & selected engine.",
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
