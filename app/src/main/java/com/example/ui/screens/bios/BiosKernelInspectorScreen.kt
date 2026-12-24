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
import com.example.data.repository.KernelSelinuxInspector
import com.example.data.repository.KernelSelinuxSnapshot
import com.example.data.repository.SelinuxMode
import com.example.ui.components.BiosDoubleDivider
import com.example.ui.components.BiosFrameBox
import com.example.ui.theme.AwardBiosColors
import com.example.ui.theme.BiosTextStyles
import com.example.ui.viewmodel.MaestroUiState
import kotlinx.coroutines.launch

@Composable
fun BiosKernelInspectorScreen(
    state: MaestroUiState,
    onCheckRoot: () -> Unit,
    onCopyText: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val isRooted = state.rootAccess.status == RootStatusLevel.GRANTED
    val suPath = if (isRooted) state.rootAccess.suPathFound else null
    val scope = rememberCoroutineScope()

    var snapshot by remember { mutableStateOf<KernelSelinuxSnapshot?>(null) }
    var busy by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun refresh() {
        scope.launch {
            busy = true
            errorMsg = null
            snapshot = KernelSelinuxInspector.inspect(suPath)
            busy = false
        }
    }

    LaunchedEffect(suPath) { refresh() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        BiosFrameBox(
            title = "PC HEALTH: KERNEL & SELINUX STATUS",
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val seMode = snapshot?.selinuxMode ?: SelinuxMode.UNKNOWN
                val seColor = when (seMode) {
                    SelinuxMode.ENFORCING -> AwardBiosColors.VgaGreen
                    SelinuxMode.PERMISSIVE -> AwardBiosColors.VgaYellow
                    SelinuxMode.DISABLED -> AwardBiosColors.VgaBrightRed
                    else -> AwardBiosColors.VgaLightGray
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, seColor)
                        .background(AwardBiosColors.VgaDarkBlue)
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = "SELINUX : ${seMode.label.uppercase()} (${snapshot?.selinuxRaw ?: "..."})",
                        style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                        color = seColor
                    )
                    Text(
                        text = "AVB LOCK: ${snapshot?.avbDeviceState ?: "..."} | BOOT: ${snapshot?.verifiedBootState ?: "..."}",
                        style = BiosTextStyles.BodyCompact,
                        color = AwardBiosColors.VgaCyan
                    )
                    Text(
                        text = "VERITY  : ${snapshot?.dmVerityMode ?: "..."}",
                        style = BiosTextStyles.BodyCompact,
                        color = AwardBiosColors.VgaLightGray
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    BiosActionBar(
                        label = if (busy) "[ WAIT... ]" else "[ REFRESH ]",
                        highlight = false,
                        onClick = { if (!busy) refresh() },
                        modifier = Modifier.weight(1f),
                        testTag = "bios_kernel_refresh"
                    )
                    if (isRooted) {
                        val toPermissive = seMode != SelinuxMode.PERMISSIVE
                        BiosActionBar(
                            label = if (toPermissive) "[ SET PERMISSIVE ]" else "[ SET ENFORCING ]",
                            highlight = true,
                            onClick = {
                                val activeSu = suPath ?: return@BiosActionBar
                                if (busy) return@BiosActionBar
                                scope.launch {
                                    busy = true
                                    statusMsg = null; errorMsg = null
                                    KernelSelinuxInspector.setSelinuxMode(activeSu, toPermissive).fold(
                                        onSuccess = {
                                            statusMsg = "SELinux -> ${it.label} (temp until reboot)"
                                            snapshot = KernelSelinuxInspector.inspect(activeSu)
                                        },
                                        onFailure = { errorMsg = it.message }
                                    )
                                    busy = false
                                }
                            },
                            modifier = Modifier.weight(1.4f),
                            testTag = "bios_selinux_toggle"
                        )
                    } else {
                        BiosActionBar(
                            label = "[ CHECK ROOT ]",
                            highlight = true,
                            onClick = onCheckRoot,
                            modifier = Modifier.weight(1.2f),
                            testTag = "bios_kernel_check_root"
                        )
                    }
                }

                statusMsg?.let { Text("OK: $it", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaGreen) }
                errorMsg?.let { Text("ERR: $it", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaYellow) }

                snapshot?.let { snap ->
                    BiosDoubleDivider()
                    Text("UNAME -A:", style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold), color = AwardBiosColors.VgaYellow)
                    Text(snap.kernelUname, style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaWhite)
                    BiosActionBar(
                        label = "[ COPY UNAME -A ]",
                        highlight = false,
                        onClick = { onCopyText(snap.kernelUname, "uname -a") },
                        testTag = "bios_kernel_copy_uname"
                    )

                    BiosDoubleDivider()
                    Text("RO.BUILD PROPERTIES:", style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold), color = AwardBiosColors.VgaYellow)
                    snap.buildProperties.forEach { (k, v) ->
                        Text(
                            text = "$k = $v",
                            style = BiosTextStyles.BodyCompact,
                            color = AwardBiosColors.VgaLightGray
                        )
                    }
                }
            }
        }
    }
}
