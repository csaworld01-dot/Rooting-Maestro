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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.repository.AndroidApiCompatEngine
import com.example.data.repository.ApiFeatureState
import com.example.ui.components.BiosDoubleDivider
import com.example.ui.components.BiosFrameBox
import com.example.ui.theme.AwardBiosColors
import com.example.ui.theme.BiosTextStyles
import com.example.ui.viewmodel.MaestroUiState

@Composable
fun BiosApiCompatScreen(
    state: MaestroUiState,
    onSetApiCapOverride: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val profile = state.apiCompatProfile

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        BiosFrameBox(
            title = "ANDROID API COMPATIBILITY [MAX API ${profile.effectiveMaxApi}]",
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, if (profile.isManuallyCapped) AwardBiosColors.VgaYellow else AwardBiosColors.VgaGreen)
                        .background(AwardBiosColors.VgaDarkBlue)
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "OS      : Android ${profile.deviceRelease} (${profile.codename}) SDK ${profile.deviceSdk}",
                        style = BiosTextStyles.BodyCompact,
                        color = AwardBiosColors.VgaWhite
                    )
                    Text(
                        text = "ACTIVE  : ${profile.activeLabel}",
                        style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                        color = if (profile.isManuallyCapped) AwardBiosColors.VgaYellow else AwardBiosColors.VgaGreen
                    )
                }

                Text(
                    text = "SELECT MAX API CAP (CAPPED <= SDK ${profile.deviceSdk}):",
                    style = BiosTextStyles.BodyCompact,
                    color = AwardBiosColors.VgaCyan
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AndroidApiCompatEngine.SUPPORTED_CAP_OPTIONS.forEach { option ->
                        val supported = option == 0 || option <= profile.deviceSdk
                        val selected = if (option == 0) profile.capOverride == 0 else profile.capOverride == option
                        val borderClr = when {
                            selected -> AwardBiosColors.VgaYellow
                            supported -> AwardBiosColors.VgaCyan
                            else -> AwardBiosColors.VgaDarkGray
                        }
                        Row(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .border(1.dp, borderClr)
                                .background(if (selected) AwardBiosColors.VgaRedBar else AwardBiosColors.VgaDarkBlue)
                                .clickable(enabled = supported) { onSetApiCapOverride(option) }
                                .padding(horizontal = 10.dp)
                                .testTag("bios_api_cap_${option}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (option == 0) "AUTO(${profile.deviceSdk})" else "API $option",
                                style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                                color = when {
                                    selected -> AwardBiosColors.VgaYellow
                                    supported -> AwardBiosColors.VgaWhite
                                    else -> AwardBiosColors.VgaDarkGray
                                }
                            )
                        }
                    }
                }

                BiosDoubleDivider()
                profile.capabilities.forEach { cap ->
                    val clr = when (cap.state) {
                        ApiFeatureState.ENABLED -> AwardBiosColors.VgaGreen
                        ApiFeatureState.CAPPED -> AwardBiosColors.VgaYellow
                        ApiFeatureState.UNSUPPORTED -> AwardBiosColors.VgaLightGray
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
                            text = "[${cap.state.label}] ${cap.name} (API ${cap.minApi}+)",
                            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                            color = clr
                        )
                        Text(
                            text = "  -> ${cap.activeBehavior}",
                            style = BiosTextStyles.BodyCompact,
                            color = AwardBiosColors.VgaWhite
                        )
                    }
                }
            }
        }
    }
}
