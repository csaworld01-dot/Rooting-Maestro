package com.example.ui.screens.bios

import androidx.activity.compose.BackHandler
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.components.BiosDoubleDivider
import com.example.ui.components.BiosFrameBox
import com.example.ui.theme.AwardBiosColors
import com.example.ui.theme.BiosTextStyles
import com.example.ui.viewmodel.MaestroUiState

private enum class BiosSafeguardPage(val breadcrumb: String) {
    SETTINGS("SETTINGS"),
    SAFEGUARD("SETTINGS > SAFEGUARD"),
    GAME_BOOSTER("SETTINGS > SAFEGUARD > GAME BOOSTER"),
    ROOT_MODE("SETTINGS > SAFEGUARD > GAME BOOSTER > ROOT MODE")
}

@Composable
fun BiosSafeguardSettingsScreen(
    state: MaestroUiState,
    onSetSafeguardEnabled: (Boolean) -> Unit,
    onSetMakeEasier: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val safeguardOn = state.gameBooster.rootModeSafeguardEnabled
    val shortcutOn = state.gameBooster.makeSafeguardEasier
    var page by rememberSaveable { mutableStateOf(BiosSafeguardPage.SETTINGS) }
    var confirmDisable by rememberSaveable { mutableStateOf(false) }

    val onToggleSafeguard: () -> Unit = {
        if (safeguardOn) {
            confirmDisable = true
        } else {
            onSetSafeguardEnabled(true)
        }
    }

    BackHandler(enabled = confirmDisable || page != BiosSafeguardPage.SETTINGS) {
        when {
            confirmDisable -> confirmDisable = false
            page == BiosSafeguardPage.ROOT_MODE -> page = BiosSafeguardPage.GAME_BOOSTER
            page == BiosSafeguardPage.GAME_BOOSTER -> page = BiosSafeguardPage.SAFEGUARD
            page == BiosSafeguardPage.SAFEGUARD -> page = BiosSafeguardPage.SETTINGS
            else -> Unit
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        BiosFrameBox(
            title = page.breadcrumb,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("bios_safeguard_screen")
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!safeguardOn) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, AwardBiosColors.VgaBrightRed)
                            .background(AwardBiosColors.VgaRedBar)
                            .padding(8.dp)
                            .testTag("bios_safeguard_warning")
                    ) {
                        Text(
                            text = "WARNING: ROOT MODE SAFEGUARD IS DISABLED!",
                            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                            color = AwardBiosColors.VgaYellow
                        )
                        Text(
                            text = "Extra CPU/GPU/LMK checks relaxed. Hardware thermal & critical system guards stay ACTIVE.",
                            style = BiosTextStyles.BodyCompact,
                            color = AwardBiosColors.VgaWhite
                        )
                    }
                }

                if (confirmDisable) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(2.dp, AwardBiosColors.VgaYellow)
                            .background(AwardBiosColors.VgaDarkBlue)
                            .padding(10.dp)
                            .testTag("bios_safeguard_confirm_dialog"),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "DISABLE ROOT MODE SAFEGUARD?",
                            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                            color = AwardBiosColors.VgaYellow
                        )
                        Text(
                            text = "Disabling relaxes extra CPU/GPU frequency margin, governor, and game oom_score_adj checks. Instability or higher heat may occur. Essential Android thermal & system_server guards stay active.",
                            style = BiosTextStyles.BodyCompact,
                            color = AwardBiosColors.VgaWhite
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BiosActionBar(
                                label = "[KEEP ON]",
                                highlight = true,
                                onClick = { confirmDisable = false },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("bios_safeguard_cancel_disable")
                            )
                            BiosActionBar(
                                label = "[DISABLE]",
                                highlight = false,
                                onClick = {
                                    confirmDisable = false
                                    onSetSafeguardEnabled(false)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("bios_safeguard_confirm_disable")
                            )
                        }
                    }
                }

                when (page) {
                    BiosSafeguardPage.SETTINGS -> {
                        BiosNavRow(
                            label = "Safeguard",
                            tag = "[ENTER]",
                            onClick = { page = BiosSafeguardPage.SAFEGUARD },
                            modifier = Modifier.testTag("bios_nav_safeguard")
                        )
                        if (shortcutOn) {
                            BiosDoubleDivider()
                            BiosNavRow(
                                label = "Root Mode Safeguard (Shortcut)",
                                tag = if (safeguardOn) "[ON]" else "[OFF!]",
                                onClick = onToggleSafeguard,
                                highlight = !safeguardOn,
                                modifier = Modifier.testTag("bios_shortcut_safeguard_toggle")
                            )
                        }
                    }
                    BiosSafeguardPage.SAFEGUARD -> {
                        BiosNavRow(
                            label = "Game Booster",
                            tag = "[ENTER]",
                            onClick = { page = BiosSafeguardPage.GAME_BOOSTER },
                            modifier = Modifier.testTag("bios_nav_safeguard_gb")
                        )
                        BiosNavRow(
                            label = "< Back to Settings",
                            tag = "[ESC]",
                            onClick = { page = BiosSafeguardPage.SETTINGS }
                        )
                    }
                    BiosSafeguardPage.GAME_BOOSTER -> {
                        BiosNavRow(
                            label = "Root Mode",
                            tag = if (safeguardOn) "[SAFE]" else "[WARN!]",
                            onClick = { page = BiosSafeguardPage.ROOT_MODE },
                            modifier = Modifier.testTag("bios_nav_safeguard_root")
                        )
                        BiosNavRow(
                            label = "< Back to Safeguard",
                            tag = "[ESC]",
                            onClick = { page = BiosSafeguardPage.SAFEGUARD }
                        )
                    }
                    BiosSafeguardPage.ROOT_MODE -> {
                        BiosNavRow(
                            label = "Safeguard",
                            tag = if (safeguardOn) "[ENABLED]" else "[DISABLED]",
                            onClick = onToggleSafeguard,
                            highlight = !safeguardOn,
                            modifier = Modifier.testTag("bios_root_safeguard_toggle")
                        )
                        Text(
                            text = "Protects critical processes, CPU/GPU stock max limits, thermal trip points, and game oom_score_adj while keeping supported optimizations strong.",
                            style = BiosTextStyles.BodyCompact,
                            color = AwardBiosColors.VgaLightGray
                        )
                        BiosDoubleDivider()
                        Text(
                            text = "TOTALLY UNRELATED",
                            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                            color = AwardBiosColors.VgaCyan
                        )
                        BiosNavRow(
                            label = "Make it easier",
                            tag = if (shortcutOn) "[ON]" else "[OFF]",
                            onClick = { onSetMakeEasier(!shortcutOn) },
                            modifier = Modifier.testTag("bios_make_easier_toggle")
                        )
                        Text(
                            text = "Exposes Root Mode Safeguard directly on main Settings screen.",
                            style = BiosTextStyles.BodyCompact,
                            color = AwardBiosColors.VgaLightGray
                        )
                        BiosNavRow(
                            label = "< Back to Game Booster",
                            tag = "[ESC]",
                            onClick = { page = BiosSafeguardPage.GAME_BOOSTER }
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun BiosNavRow(
    label: String,
    tag: String,
    onClick: () -> Unit,
    highlight: Boolean = false,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .border(1.dp, if (highlight) AwardBiosColors.VgaBrightRed else AwardBiosColors.VgaLightGray.copy(alpha = 0.5f))
            .background(if (highlight) AwardBiosColors.VgaRedBar else AwardBiosColors.VgaDarkBlue)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
            color = AwardBiosColors.VgaWhite,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = tag,
            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
            color = if (highlight) AwardBiosColors.VgaYellow else AwardBiosColors.VgaCyan
        )
    }
}
