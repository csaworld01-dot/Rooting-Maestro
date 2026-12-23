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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.repository.HealthCheckSeverity
import com.example.data.repository.PreFlashHealthAuditor
import com.example.data.repository.PreFlashHealthReport
import com.example.ui.components.BiosCommandBlock
import com.example.ui.components.BiosDoubleDivider
import com.example.ui.components.BiosFrameBox
import com.example.ui.theme.AwardBiosColors
import com.example.ui.theme.BiosTextStyles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun BiosPreFlashHealthScreen(
    onCopyCommand: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var report by remember { mutableStateOf<PreFlashHealthReport?>(null) }
    var running by remember { mutableStateOf(false) }

    fun runAudit() {
        if (running) return
        running = true
        scope.launch {
            report = withContext(Dispatchers.IO) { PreFlashHealthAuditor.auditLive(context) }
            running = false
        }
    }

    LaunchedEffect(Unit) {
        if (report == null) runAudit()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        BiosFrameBox(
            title = "PRE-FLASH HEALTH CHECK [F5 / RO]",
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val current = report
                if (current == null || running) {
                    Text(
                        text = "AUDITING SLOTS, AVB, BATTERY & STORAGE...",
                        style = BiosTextStyles.Command.copy(fontWeight = FontWeight.Bold),
                        color = AwardBiosColors.VgaYellow
                    )
                } else {
                    val vClr = when {
                        current.failCount > 0 -> AwardBiosColors.VgaBrightRed
                        current.warnCount > 0 -> AwardBiosColors.VgaYellow
                        else -> AwardBiosColors.VgaGreen
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, vClr)
                            .background(AwardBiosColors.VgaDarkBlue)
                            .padding(8.dp)
                    ) {
                        Text(
                            text = current.readinessLabel,
                            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                            color = vClr
                        )
                        Text(
                            text = "PASS=${current.passCount}  WARN=${current.warnCount}  RISK=${current.failCount}",
                            style = BiosTextStyles.BodyCompact,
                            color = AwardBiosColors.VgaWhite
                        )
                    }

                    current.checks.forEach { row ->
                        val clr = when (row.severity) {
                            HealthCheckSeverity.PASS -> AwardBiosColors.VgaGreen
                            HealthCheckSeverity.WARN -> AwardBiosColors.VgaYellow
                            HealthCheckSeverity.FAIL -> AwardBiosColors.VgaBrightRed
                            HealthCheckSeverity.INFO -> AwardBiosColors.VgaCyan
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, clr)
                                .background(AwardBiosColors.VgaDarkBlue)
                                .padding(6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "[${row.severity.label}] ${row.title}: ${row.value}",
                                style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                                color = clr
                            )
                            Text(
                                text = row.detail,
                                style = BiosTextStyles.BodyCompact,
                                color = AwardBiosColors.VgaLightGray
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .border(1.dp, AwardBiosColors.VgaYellow)
                                .background(AwardBiosColors.VgaRedBar)
                                .clickable { runAudit() }
                                .testTag("bios_health_rescan"),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("[ RE-AUDIT ]", style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold), color = AwardBiosColors.VgaYellow)
                        }
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .border(1.dp, AwardBiosColors.VgaCyan)
                                .background(AwardBiosColors.VgaDarkBlue)
                                .clickable { onCopyCommand(current.formatPlainReport(), "Pre-Flash Health Report") }
                                .testTag("bios_health_copy"),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("[ COPY REPORT ]", style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold), color = AwardBiosColors.VgaCyan)
                        }
                    }

                    BiosDoubleDivider()
                    current.suggestedCommands.forEach { (label, cmd) ->
                        BiosCommandBlock(
                            command = cmd,
                            label = label.uppercase(),
                            onCopy = { onCopyCommand(cmd, label) }
                        )
                    }
                }
            }
        }
    }
}
