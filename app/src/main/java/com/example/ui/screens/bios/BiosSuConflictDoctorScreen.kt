package com.example.ui.screens.bios

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.RootStatusLevel
import com.example.data.repository.SuConflictDoctor
import com.example.data.repository.SuConflictReport
import com.example.ui.components.BiosDoubleDivider
import com.example.ui.components.BiosFrameBox
import com.example.ui.theme.AwardBiosColors
import com.example.ui.theme.BiosTextStyles
import com.example.ui.viewmodel.MaestroUiState
import kotlinx.coroutines.launch

@Composable
fun BiosSuConflictDoctorScreen(
    state: MaestroUiState,
    onCopyText: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val isRooted = state.rootAccess.status == RootStatusLevel.GRANTED
    val suPath = if (isRooted) state.rootAccess.suPathFound else null
    val scope = rememberCoroutineScope()

    var report by remember { mutableStateOf<SuConflictReport?>(null) }
    var scanning by remember { mutableStateOf(false) }

    fun scan() {
        scope.launch {
            scanning = true
            report = SuConflictDoctor.scan(suPath)
            scanning = false
        }
    }

    LaunchedEffect(suPath) { scan() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        BiosFrameBox(
            title = "ROOT & SU BINARY CONFLICT DOCTOR",
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    BiosActionBar(
                        label = if (scanning) "[ SCANNING... ]" else "[ RESCAN PATHS ]",
                        highlight = true,
                        onClick = { if (!scanning) scan() },
                        modifier = Modifier.weight(1f),
                        testTag = "bios_su_doctor_scan"
                    )
                    report?.let { r ->
                        BiosActionBar(
                            label = "[ COPY PATH ]",
                            highlight = false,
                            onClick = { onCopyText(r.pathEnv, "\$PATH") },
                            modifier = Modifier.weight(0.9f),
                            testTag = "bios_su_doctor_copy_path"
                        )
                    }
                }

                report?.let { r ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, if (r.warnings.isEmpty()) AwardBiosColors.VgaGreen else AwardBiosColors.VgaYellow)
                            .background(AwardBiosColors.VgaDarkBlue)
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "PATH #1 : ${r.activePathWinner}",
                            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                            color = AwardBiosColors.VgaGreen
                        )
                        val dmLine = r.daemonStates.entries.joinToString(" | ") { (k, v) -> "$k=${if (v) "ON" else "OFF"}" }
                        Text(
                            text = "DAEMONS : $dmLine",
                            style = BiosTextStyles.BodyCompact,
                            color = AwardBiosColors.VgaCyan
                        )
                    }

                    if (r.warnings.isEmpty()) {
                        Text("OK: NO SU CONFLICTS DETECTED.", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaGreen)
                    } else {
                        r.warnings.forEach { warn ->
                            Text("WARN: $warn", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaYellow)
                        }
                    }

                    BiosDoubleDivider()
                    Text(
                        text = "BINARIES (${r.binaries.size}):",
                        style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                        color = AwardBiosColors.VgaYellow
                    )
                    r.binaries.forEach { bin ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, if (bin.isActivePathWinner) AwardBiosColors.VgaGreen else AwardBiosColors.VgaCyan)
                                .background(AwardBiosColors.VgaDarkBlue)
                                .padding(6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "${bin.path}${if (bin.isActivePathWinner) " [\$PATH #1]" else ""}",
                                style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                                color = if (bin.isActivePathWinner) AwardBiosColors.VgaGreen else AwardBiosColors.VgaWhite
                            )
                            Text(
                                text = "TYPE: ${bin.type.label} | PERM: ${bin.permissions}${bin.symlinkTarget?.let { " -> $it" } ?: ""}",
                                style = BiosTextStyles.BodyCompact,
                                color = AwardBiosColors.VgaCyan
                            )
                            Text(
                                text = "VER : ${bin.versionText}${bin.daemonStatus?.let { " | $it" } ?: ""}",
                                style = BiosTextStyles.BodyCompact,
                                color = AwardBiosColors.VgaLightGray
                            )
                        }
                    }
                }
            }
        }
    }
}
