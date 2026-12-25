package com.example.ui.screens.bios

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.SuPolicyDecision
import com.example.data.repository.AppAuditFilter
import com.example.data.repository.AuditedAppEntry
import com.example.data.repository.RootAppAuditor
import com.example.ui.components.BiosDoubleDivider
import com.example.ui.components.BiosFrameBox
import com.example.ui.theme.AwardBiosColors
import com.example.ui.theme.BiosTextStyles
import com.example.ui.viewmodel.MaestroUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun BiosAppAuditorScreen(
    state: MaestroUiState,
    onCopyText: (String, String) -> Unit,
    onRevokeSu: (Int, SuPolicyDecision, Boolean, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(AppAuditFilter.ALL) }
    var apps by remember { mutableStateOf<List<AuditedAppEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }

    fun scan() {
        loading = true
        scope.launch {
            apps = withContext(Dispatchers.IO) {
                RootAppAuditor.scanInstalledUserApps(context, state.superuserPolicies)
            }
            loading = false
        }
    }

    LaunchedEffect(state.superuserPolicies, state.apiCapOverride) { scan() }
    val visible = remember(apps, query, filter) { RootAppAuditor.filterApps(apps, query, filter) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        BiosFrameBox(
            title = "ROOT APP & PERMISSION AUDITOR [API ${state.apiCompatProfile.effectiveMaxApi}]",
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = BiosTextStyles.BodyCompact.copy(color = AwardBiosColors.VgaYellow),
                        cursorBrush = SolidColor(AwardBiosColors.VgaYellow),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .border(1.dp, AwardBiosColors.VgaCyan)
                            .background(AwardBiosColors.VgaDarkBlue)
                            .padding(horizontal = 8.dp, vertical = 12.dp)
                            .testTag("bios_app_auditor_search")
                    )
                    Row(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .border(1.dp, AwardBiosColors.VgaGreen)
                            .background(AwardBiosColors.VgaDarkBlue)
                            .clickable(enabled = !loading) { scan() }
                            .padding(horizontal = 10.dp)
                            .testTag("bios_app_auditor_rescan"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (loading) "[ ... ]" else "[ RESCAN ]",
                            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                            color = AwardBiosColors.VgaGreen
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AppAuditFilter.entries.forEach { f ->
                        val selected = filter == f
                        Row(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .border(1.dp, if (selected) AwardBiosColors.VgaYellow else AwardBiosColors.VgaCyan)
                                .background(if (selected) AwardBiosColors.VgaRedBar else AwardBiosColors.VgaDarkBlue)
                                .clickable { filter = f }
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(f.label.uppercase(), style = BiosTextStyles.BodyCompact, color = if (selected) AwardBiosColors.VgaYellow else AwardBiosColors.VgaWhite)
                        }
                    }
                }

                BiosDoubleDivider()
                if (loading) {
                    Text("SCANNING PACKAGES...", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaCyan)
                } else if (visible.isEmpty()) {
                    Text("NO APPS MATCH FILTER.", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaLightGray)
                } else {
                    visible.take(60).forEach { app ->
                        val clr = when {
                            app.riskScore >= 5 || app.superuserDecision == SuPolicyDecision.ALLOW -> AwardBiosColors.VgaBrightRed
                            app.riskScore >= 3 -> AwardBiosColors.VgaYellow
                            else -> AwardBiosColors.VgaGreen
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
                                text = "[RISK ${app.riskScore}] ${app.appName} (UID ${app.uid})",
                                style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                                color = clr,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(app.packageName, style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaLightGray, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (app.riskFlags.isNotEmpty()) {
                                Text(app.riskFlags.joinToString(" | "), style = BiosTextStyles.BodyCompact, color = clr)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .border(1.dp, AwardBiosColors.VgaCyan)
                                        .clickable { onCopyText(app.packageName, "Package name") },
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("[ COPY PKG ]", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaCyan)
                                }
                                if (app.superuserDecision == SuPolicyDecision.ALLOW) {
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .border(1.dp, AwardBiosColors.VgaBrightRed)
                                            .clickable { onRevokeSu(app.uid, SuPolicyDecision.DENY, true, app.appName) },
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("[ DENY SU ]", style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold), color = AwardBiosColors.VgaBrightRed)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
