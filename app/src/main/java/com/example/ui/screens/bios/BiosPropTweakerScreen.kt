package com.example.ui.screens.bios

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.RootStatusLevel
import com.example.data.repository.SystemPropEntry
import com.example.data.repository.SystemPropTweaker
import com.example.ui.components.BiosDoubleDivider
import com.example.ui.components.BiosFrameBox
import com.example.ui.theme.AwardBiosColors
import com.example.ui.theme.BiosTextStyles
import com.example.ui.viewmodel.MaestroUiState
import kotlinx.coroutines.launch

@Composable
fun BiosPropTweakerScreen(
    state: MaestroUiState,
    onCheckRoot: () -> Unit,
    onCopyText: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val isRooted = state.rootAccess.status == RootStatusLevel.GRANTED
    val suPath = if (isRooted) state.rootAccess.suPathFound else null
    val scope = rememberCoroutineScope()

    var props by remember { mutableStateOf<List<SystemPropEntry>>(emptyList()) }
    var backups by remember { mutableStateOf<List<String>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    var editKey by remember { mutableStateOf("") }
    var editVal by remember { mutableStateOf("") }
    var persist by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun reload() {
        scope.launch {
            busy = true; errorMsg = null
            SystemPropTweaker.loadProps(suPath).fold(
                onSuccess = { props = it },
                onFailure = { errorMsg = it.message }
            )
            if (!suPath.isNullOrBlank()) backups = SystemPropTweaker.listBackups(suPath)
            busy = false
        }
    }

    LaunchedEffect(suPath) { reload() }

    val filtered = remember(props, query) {
        val q = query.trim().lowercase()
        if (q.isBlank()) props.take(50)
        else props.filter { it.key.lowercase().contains(q) || it.value.lowercase().contains(q) }.take(70)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        BiosFrameBox(
            title = "PROP & BUILD.PROP TWEAKER [AUTO-BAK]",
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "BACKUP DIR: ${SystemPropTweaker.BACKUP_DIR}/ (${backups.size} saved)",
                    style = BiosTextStyles.BodyCompact,
                    color = AwardBiosColors.VgaCyan
                )

                if (!isRooted) {
                    BiosActionBar(
                        label = "[ GRANT ROOT TO APPLY OVERRIDES ]",
                        highlight = true,
                        onClick = onCheckRoot,
                        testTag = "bios_props_check_root"
                    )
                } else {
                    BiosInputField("KEY", editKey, { editKey = it }, "bios_props_key")
                    BiosInputField("VAL", editVal, { editVal = it }, "bios_props_val")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        BiosActionBar(
                            label = if (persist) "[ PERSIST: ON ]" else "[ PERSIST: OFF ]",
                            highlight = false,
                            onClick = { persist = !persist },
                            modifier = Modifier.weight(1f),
                            testTag = "bios_props_persist"
                        )
                        BiosActionBar(
                            label = if (busy) "[ SAVING ]" else "[ BAK & APPLY ]",
                            highlight = true,
                            onClick = {
                                val activeSu = suPath ?: return@BiosActionBar
                                if (busy || editKey.isBlank()) return@BiosActionBar
                                scope.launch {
                                    busy = true; statusMsg = null; errorMsg = null
                                    SystemPropTweaker.applyPropWithBackup(activeSu, editKey, editVal, persist).fold(
                                        onSuccess = { statusMsg = it.message; reload() },
                                        onFailure = { errorMsg = it.message }
                                    )
                                    busy = false
                                }
                            },
                            modifier = Modifier.weight(1.2f),
                            testTag = "bios_props_apply"
                        )
                    }
                    BiosActionBar(
                        label = "[ CLEAR PERSISTENT PROP HOOKS ]",
                        highlight = false,
                        onClick = {
                            val activeSu = suPath ?: return@BiosActionBar
                            scope.launch {
                                busy = true; statusMsg = null; errorMsg = null
                                SystemPropTweaker.clearCustomProps(activeSu).fold(
                                    onSuccess = { statusMsg = it },
                                    onFailure = { errorMsg = it.message }
                                )
                                busy = false
                            }
                        },
                        testTag = "bios_props_clear"
                    )
                }

                statusMsg?.let { Text("OK: $it", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaGreen) }
                errorMsg?.let { Text("ERR: $it", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaYellow) }

                BiosDoubleDivider()
                BiosInputField("FIND", query, { query = it }, "bios_props_search")

                filtered.forEach { prop ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, AwardBiosColors.VgaCyan)
                            .background(AwardBiosColors.VgaDarkBlue)
                            .clickable {
                                editKey = prop.key
                                editVal = prop.value
                                onCopyText("${prop.key}=${prop.value}", "Prop copied")
                            }
                            .padding(6.dp)
                    ) {
                        Text(
                            text = prop.key,
                            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                            color = AwardBiosColors.VgaYellow,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = prop.value.ifBlank { "(empty)" },
                            style = BiosTextStyles.BodyCompact,
                            color = AwardBiosColors.VgaWhite,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BiosInputField(
    prefix: String,
    value: String,
    onValueChange: (String) -> Unit,
    testTag: String
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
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
                Text("$prefix: ", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaCyan)
                inner()
            }
        },
        modifier = Modifier.testTag(testTag)
    )
}
