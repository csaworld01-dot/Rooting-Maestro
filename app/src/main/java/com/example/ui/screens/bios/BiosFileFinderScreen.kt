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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ImageAnalysisState
import com.example.data.model.ReadinessStatus
import com.example.data.model.RootEngine
import com.example.data.model.WebLookupState
import com.example.ui.components.BiosCommandBlock
import com.example.ui.components.BiosDoubleDivider
import com.example.ui.components.BiosFrameBox
import com.example.ui.theme.AwardBiosColors
import com.example.ui.theme.BiosTextStyles
import com.example.ui.viewmodel.MaestroUiState
import java.util.Locale

@Composable
fun BiosFileFinderScreen(
    state: MaestroUiState,
    onSelectEngine: (RootEngine) -> Unit,
    onSearchRootWeb: () -> Unit,
    onPickImageFile: () -> Unit,
    onCopyCommand: (String, String) -> Unit,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val match = state.exactMatch

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        BiosFrameBox(
            title = "ROOT FILE FINDER [WEB]",
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "SELECT ROOT ENGINE:",
                    style = BiosTextStyles.BodyCompact,
                    color = AwardBiosColors.VgaLightGray
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    RootEngine.entries.forEach { engine ->
                        val selected = state.selectedEngine == engine
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .border(1.dp, if (selected) AwardBiosColors.VgaYellow else AwardBiosColors.VgaLightGray)
                                .background(if (selected) AwardBiosColors.VgaRedBar else AwardBiosColors.VgaDarkBlue)
                                .clickable { onSelectEngine(engine) }
                                .padding(horizontal = 4.dp)
                                .testTag("bios_engine_${engine.id}"),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = engine.shortName.uppercase(),
                                style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                                color = if (selected) AwardBiosColors.VgaYellow else AwardBiosColors.VgaWhite,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Live Web Lookup Trigger & Status
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .border(1.dp, AwardBiosColors.VgaCyan)
                        .background(AwardBiosColors.VgaDarkBlue)
                        .clickable(onClick = onSearchRootWeb)
                        .padding(horizontal = 8.dp)
                        .testTag("bios_root_web_search"),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "[ LIVE WEB SEARCH FOR EXACT FILE ]",
                        style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                        color = AwardBiosColors.VgaCyan
                    )
                }

                when (val web = state.rootWebLookup) {
                    is WebLookupState.Idle -> Unit
                    is WebLookupState.Loading -> {
                        Text(
                            text = "QUERYING GITHUB & FIRMWARE WEB...",
                            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                            color = AwardBiosColors.VgaYellow
                        )
                    }
                    is WebLookupState.Ready -> {
                        val d = web.data
                        val clr = if (d.isOfflineFallback) AwardBiosColors.VgaYellow else AwardBiosColors.VgaGreen
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, clr)
                                .background(AwardBiosColors.VgaDarkBlue)
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            if (d.latestEngineVersion != null) {
                                Text(
                                    text = "LIVE ${d.engine.displayName.uppercase()} RELEASE: ${d.latestEngineVersion}",
                                    style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                                    color = clr
                                )
                            }
                            Text(
                                text = d.statusSummary,
                                style = BiosTextStyles.BodyCompact,
                                color = AwardBiosColors.VgaWhite
                            )
                        }
                        d.webSearchLinks.forEach { link ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .border(1.dp, AwardBiosColors.VgaCyan)
                                    .background(AwardBiosColors.VgaDarkBlue)
                                    .clickable { onOpenUrl(link.url) }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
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
                                    text = "[WEB]",
                                    style = BiosTextStyles.BodyCompact,
                                    color = AwardBiosColors.VgaCyan
                                )
                            }
                        }
                    }
                }

                if (match != null) {
                    BiosDoubleDivider()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, AwardBiosColors.VgaGreen)
                            .background(AwardBiosColors.VgaDarkBlue)
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "EXACT FILE NEEDED [${match.confidenceLabel}]",
                            style = BiosTextStyles.BodyCompact,
                            color = AwardBiosColors.VgaLightGray
                        )
                        Text(
                            text = match.exactStockFileName,
                            style = BiosTextStyles.Header,
                            color = AwardBiosColors.VgaGreen
                        )
                        Text(
                            text = "PART: /${match.exactTargetPartition}  |  KMI: ${match.detectedKmi ?: "CHECK"}",
                            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                            color = AwardBiosColors.VgaCyan
                        )
                        Text(
                            text = "OEM : ${match.oemFamily} (${match.codename})",
                            style = BiosTextStyles.BodyCompact,
                            color = AwardBiosColors.VgaWhite
                        )
                        Text(
                            text = "BLD : ${match.exactBuildId}",
                            style = BiosTextStyles.BodyCompact,
                            color = AwardBiosColors.VgaWhite
                        )
                        Text(
                            text = "PKG : ${match.exactFirmwarePattern}",
                            style = BiosTextStyles.BodyCompact,
                            color = AwardBiosColors.VgaYellow
                        )
                    }

                    BiosCommandBlock(
                        command = match.flashCommand,
                        label = "EXACT FLASH COMMAND",
                        onCopy = { onCopyCommand(match.flashCommand, "Flash command") }
                    )
                    BiosCommandBlock(
                        command = match.rescueCommand,
                        label = "RESCUE / UNBRICK RESTORE",
                        onCopy = { onCopyCommand(match.rescueCommand, "Rescue command") }
                    )

                    BiosDoubleDivider()
                    Text(
                        text = "BRICK-GUARD .IMG VERIFIER:",
                        style = BiosTextStyles.BodyCompact,
                        color = AwardBiosColors.VgaYellow
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .border(1.dp, AwardBiosColors.VgaYellow)
                            .background(AwardBiosColors.VgaRedBar)
                            .clickable(onClick = onPickImageFile)
                            .padding(horizontal = 8.dp)
                            .testTag("bios_pick_image_button"),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "[ PICK & VERIFY ${match.exactTargetPartition.uppercase()}.IMG ]",
                            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                            color = AwardBiosColors.VgaYellow,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    when (val analysis = state.imageAnalysisState) {
                        is ImageAnalysisState.Idle -> {
                            Text(
                                text = "Checks ANDROID! header v0-v4, OS/patch match, and SHA-256 locally.",
                                style = BiosTextStyles.BodyCompact,
                                color = AwardBiosColors.VgaCyan
                            )
                        }
                        is ImageAnalysisState.Analyzing -> {
                            Text(
                                text = "SCANNING HEADER & SHA-256...",
                                style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                                color = AwardBiosColors.VgaYellow
                            )
                        }
                        is ImageAnalysisState.Error -> {
                            Text(
                                text = "ERROR: ${analysis.message}",
                                style = BiosTextStyles.BodyCompact,
                                color = AwardBiosColors.VgaBrightRed
                            )
                        }
                        is ImageAnalysisState.Success -> {
                            val r = analysis.result
                            val vColor = when (r.verdictLevel) {
                                ReadinessStatus.OK -> AwardBiosColors.VgaGreen
                                ReadinessStatus.INFO -> AwardBiosColors.VgaCyan
                                ReadinessStatus.WARN -> AwardBiosColors.VgaYellow
                                ReadinessStatus.DETECTED -> AwardBiosColors.VgaBrightRed
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, vColor)
                                    .background(AwardBiosColors.VgaDarkBlue)
                                    .padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = "VERDICT: ${r.verdictTitle}",
                                    style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                                    color = vColor
                                )
                                Text(
                                    text = "${r.detectedType} (${String.format(Locale.US, "%.2f MB", r.fileSizeBytes / (1024.0 * 1024.0))})",
                                    style = BiosTextStyles.BodyCompact,
                                    color = AwardBiosColors.VgaWhite
                                )
                                Text(
                                    text = r.verdictDetail,
                                    style = BiosTextStyles.BodyCompact,
                                    color = AwardBiosColors.VgaLightGray
                                )
                                Text(
                                    text = "SHA256: ${r.sha256Hex.take(16)}..${r.sha256Hex.takeLast(8)} [TAP]",
                                    style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                                    color = AwardBiosColors.VgaCyan,
                                    modifier = Modifier.clickable { onCopyCommand(r.sha256Hex, "SHA-256") }
                                )
                            }
                        }
                    }

                    BiosDoubleDivider()
                    Text(
                        text = "OFFICIAL FIRMWARE SOURCES:",
                        style = BiosTextStyles.BodyCompact,
                        color = AwardBiosColors.VgaLightGray
                    )
                    match.officialLinks.forEach { link ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .border(1.dp, AwardBiosColors.VgaCyan)
                                .background(AwardBiosColors.VgaDarkBlue)
                                .clickable { onOpenUrl(link.url) }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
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
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}
