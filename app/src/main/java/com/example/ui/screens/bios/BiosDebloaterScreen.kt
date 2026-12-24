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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.RootStatusLevel
import com.example.data.repository.DebloatAppEntry
import com.example.data.repository.DebloatState
import com.example.data.repository.RootDebloaterManager
import com.example.ui.components.BiosDoubleDivider
import com.example.ui.components.BiosFrameBox
import com.example.ui.theme.AwardBiosColors
import com.example.ui.theme.BiosTextStyles
import com.example.ui.viewmodel.MaestroUiState
import kotlinx.coroutines.launch

@Composable
fun BiosDebloaterScreen(
    state: MaestroUiState,
    onCheckRoot: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isRooted = state.rootAccess.status == RootStatusLevel.GRANTED
    val suPath = if (isRooted) state.rootAccess.suPathFound else null
    val scope = rememberCoroutineScope()

    var apps by remember { mutableStateOf<List<DebloatAppEntry>>(emptyList()) }
    var tab by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var confirmUninstall by remember { mutableStateOf<DebloatAppEntry?>(null) }

    fun reload() {
        scope.launch {
            busy = true
            errorMsg = null
            RootDebloaterManager.loadSystemApps(context, suPath).fold(
                onSuccess = { apps = it },
                onFailure = { errorMsg = it.message }
            )
            busy = false
        }
    }

    LaunchedEffect(suPath) { reload() }

    val filtered = remember(apps, tab, query) {
        val q = query.trim().lowercase()
        apps.filter { entry ->
            val tabOk = if (tab == 0) entry.state == DebloatState.ACTIVE_SYSTEM
            else entry.state != DebloatState.ACTIVE_SYSTEM
            tabOk && (q.isBlank() || entry.packageName.lowercase().contains(q) || entry.appLabel.lowercase().contains(q))
        }.take(60)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        BiosFrameBox(
            title = "SYSTEM DEBLOATER & FREEZE MGR",
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    BiosActionBar(
                        label = "[ SYSTEM ]",
                        highlight = tab == 0,
                        onClick = { tab = 0 },
                        modifier = Modifier.weight(1f),
                        testTag = "bios_debloat_tab_sys"
                    )
                    BiosActionBar(
                        label = "[ FROZEN/DEL ]",
                        highlight = tab == 1,
                        onClick = { tab = 1 },
                        modifier = Modifier.weight(1.2f),
                        testTag = "bios_debloat_tab_frozen"
                    )
                    BiosActionBar(
                        label = if (busy) "[...]" else "[ R ]",
                        highlight = false,
                        onClick = { if (!busy) reload() },
                        modifier = Modifier.weight(0.5f),
                        testTag = "bios_debloat_refresh"
                    )
                }

                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = BiosTextStyles.BodyCompact.copy(color = AwardBiosColors.VgaYellow),
                    cursorBrush = SolidColor(AwardBiosColors.VgaYellow),
                    decorationBox = { inner ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, AwardBiosColors.VgaCyan)
                                .background(AwardBiosColors.VgaDarkBlue)
                                .padding(horizontal = 8.dp, vertical = 10.dp)
                        ) {
                            Text("SEARCH: ", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaCyan)
                            inner()
                        }
                    },
                    modifier = Modifier.testTag("bios_debloat_search")
                )

                if (!isRooted) {
                    BiosActionBar(
                        label = "[ GRANT ROOT FOR FREEZE/UNINSTALL ]",
                        highlight = true,
                        onClick = onCheckRoot,
                        testTag = "bios_debloat_check_root"
                    )
                }

                statusMsg?.let { Text("OK: $it", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaGreen) }
                errorMsg?.let { Text("ERR: $it", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaYellow) }

                BiosDoubleDivider()

                if (filtered.isEmpty()) {
                    Text(
                        text = if (busy) "SCANNING PACKAGES..." else "NO MATCHING PACKAGES.",
                        style = BiosTextStyles.BodyCompact,
                        color = AwardBiosColors.VgaLightGray
                    )
                } else {
                    filtered.forEach { entry ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, if (entry.isOemOrBloatCandidate) AwardBiosColors.VgaYellow else AwardBiosColors.VgaCyan)
                                .background(AwardBiosColors.VgaDarkBlue)
                                .padding(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "${entry.appLabel}${if (entry.isOemOrBloatCandidate) " [BLOAT?]" else ""}",
                                style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                                color = AwardBiosColors.VgaWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = entry.packageName,
                                style = BiosTextStyles.BodyCompact,
                                color = AwardBiosColors.VgaCyan,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (isRooted) {
                                val activeSu = suPath ?: ""
                                if (entry.state == DebloatState.ACTIVE_SYSTEM) {
                                    if (confirmUninstall?.packageName == entry.packageName) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                            BiosActionBar(
                                                label = "[ CONFIRM UNINST ]",
                                                highlight = true,
                                                onClick = {
                                                    confirmUninstall = null
                                                    scope.launch {
                                                        busy = true; statusMsg = null; errorMsg = null
                                                        RootDebloaterManager.uninstallAppForUser(activeSu, entry.packageName).fold(
                                                            onSuccess = { statusMsg = it; reload() },
                                                            onFailure = { errorMsg = it.message }
                                                        )
                                                        busy = false
                                                    }
                                                },
                                                modifier = Modifier.weight(1.2f)
                                            )
                                            BiosActionBar(
                                                label = "[ CANCEL ]",
                                                highlight = false,
                                                onClick = { confirmUninstall = null },
                                                modifier = Modifier.weight(0.8f)
                                            )
                                        }
                                    } else {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                            BiosActionBar(
                                                label = "[ FREEZE ]",
                                                highlight = false,
                                                onClick = {
                                                    scope.launch {
                                                        busy = true; statusMsg = null; errorMsg = null
                                                        RootDebloaterManager.freezeApp(activeSu, entry.packageName).fold(
                                                            onSuccess = { statusMsg = it; reload() },
                                                            onFailure = { errorMsg = it.message }
                                                        )
                                                        busy = false
                                                    }
                                                },
                                                modifier = Modifier.weight(1f)
                                            )
                                            BiosActionBar(
                                                label = "[ UNINSTALL ]",
                                                highlight = true,
                                                onClick = { confirmUninstall = entry },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                } else {
                                    BiosActionBar(
                                        label = if (entry.state == DebloatState.FROZEN) "[ RESTORE: ENABLE ]" else "[ RESTORE: INSTALL-EXISTING ]",
                                        highlight = true,
                                        onClick = {
                                            scope.launch {
                                                busy = true; statusMsg = null; errorMsg = null
                                                RootDebloaterManager.restoreApp(activeSu, entry).fold(
                                                    onSuccess = { statusMsg = it; reload() },
                                                    onFailure = { errorMsg = it.message }
                                                )
                                                busy = false
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
