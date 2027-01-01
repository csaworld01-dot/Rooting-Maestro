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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.GameBoostProfile
import com.example.data.model.GameProfileConfig
import com.example.data.model.InstalledBoostApp
import com.example.data.model.RootStatusLevel
import com.example.data.model.ThermalGuardDecision
import com.example.data.repository.GameBoosterEngine
import com.example.ui.components.BiosDoubleDivider
import com.example.ui.components.BiosFrameBox
import com.example.ui.theme.AwardBiosColors
import com.example.ui.theme.BiosTextStyles
import com.example.ui.viewmodel.MaestroUiState
import java.util.Locale

@Composable
fun BiosGameBoosterScreen(
    state: MaestroUiState,
    onRefreshApps: () -> Unit,
    onRefreshTemp: () -> Unit,
    onSaveProfile: (GameProfileConfig) -> Unit,
    onBoostAndLaunch: (InstalledBoostApp) -> Unit,
    onUndoAllBoosts: () -> Unit,
    onClearLogs: () -> Unit,
    modifier: Modifier = Modifier
) {
    val gb = state.gameBooster
    val isRooted = state.rootAccess.status == RootStatusLevel.GRANTED
    val tier = GameBoosterEngine.detectTier(isRooted, state.shizukuState.isReady)
    var showLogs by rememberSaveable { mutableStateOf(false) }
    var gamesOnly by rememberSaveable { mutableStateOf(false) }
    val visibleApps = if (gamesOnly) gb.apps.filter { it.isGame } else gb.apps

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        BiosFrameBox(
            title = "BUILT-IN GAME BOOSTER [${tier.shortLabel.uppercase()}]",
            modifier = Modifier
                .fillMaxWidth()
                .testTag("bios_game_booster_screen")
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = when (tier) {
                        com.example.data.model.GameBoosterTier.ROOT ->
                            "ENGINE: ${state.rootAccess.providerName.ifBlank { "SU" }} (UID=0) • ALL METHODS"
                        com.example.data.model.GameBoosterTier.SHIZUKU ->
                            "ENGINE: SHIZUKU • GAME MODE / SUSPEND / SCALES"
                        com.example.data.model.GameBoosterTier.ADB ->
                            "ENGINE: LOCAL ADB (UID=2000) • GAME MODE / SUSPEND / SCALES"
                        com.example.data.model.GameBoosterTier.NO_ROOT ->
                            GameBoosterEngine.NO_ROOT_BADGE.uppercase()
                    },
                    style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                    color = when (tier) {
                        com.example.data.model.GameBoosterTier.ROOT -> AwardBiosColors.VgaGreen
                        com.example.data.model.GameBoosterTier.SHIZUKU,
                        com.example.data.model.GameBoosterTier.ADB -> AwardBiosColors.VgaCyan
                        com.example.data.model.GameBoosterTier.NO_ROOT -> AwardBiosColors.VgaYellow
                    }
                )
                if (tier == com.example.data.model.GameBoosterTier.ROOT) {
                    if (!gb.rootModeSafeguardEnabled) {
                        Text(
                            text = "WARNING: ROOT MODE SAFEGUARD DISABLED! Hardware thermal & critical system guards stay ON.",
                            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                            color = AwardBiosColors.VgaBrightRed,
                            modifier = Modifier.testTag("bios_gb_safeguard_warning")
                        )
                    } else {
                        Text(
                            text = "SAFEGUARD: ENABLED (Thermal, system & stock max caps active)",
                            style = BiosTextStyles.BodyCompact,
                            color = AwardBiosColors.VgaGreen,
                            modifier = Modifier.testTag("bios_gb_safeguard_on")
                        )
                    }
                }
                Text(
                    text = "THERMAL: ${gb.currentTempC?.let { String.format(Locale.US, "%.1f C", it) } ?: "N/A"}  " +
                        "[${when (gb.thermalDecision) {
                            ThermalGuardDecision.EMERGENCY_RESTORE -> "CUTOFF >48C!"
                            ThermalGuardDecision.THROTTLE_TO_BALANCED -> "THROTTLE >45C"
                            ThermalGuardDecision.KEEP -> "OK"
                        }}]",
                    style = BiosTextStyles.BodyCompact,
                    color = if (gb.thermalDecision == ThermalGuardDecision.KEEP) AwardBiosColors.VgaCyan else AwardBiosColors.VgaBrightRed
                )
                gb.activeSnapshot?.let { snap ->
                    Text(
                        text = "ACTIVE : ${snap.appLabel} [${snap.profile.title}]",
                        style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                        color = AwardBiosColors.VgaYellow
                    )
                }
                gb.statusBanner?.let { msg ->
                    Text(text = ">> $msg", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaWhite)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BiosActionBar(
                        label = if (showLogs) "[APPS]" else "[LOG:${gb.logs.size}]",
                        highlight = showLogs,
                        onClick = { showLogs = !showLogs },
                        modifier = Modifier.weight(1f)
                    )
                    BiosActionBar(
                        label = "[SCAN]",
                        highlight = false,
                        onClick = { onRefreshApps(); onRefreshTemp() },
                        modifier = Modifier.weight(1f)
                    )
                    BiosActionBar(
                        label = "[UNDO ALL]",
                        highlight = gb.activeSnapshot != null,
                        onClick = onUndoAllBoosts,
                        modifier = Modifier.weight(1f)
                    )
                }

                BiosDoubleDivider()

                if (!showLogs) {
                    BiosActionBar(
                        label = if (gamesOnly) "[FILTER: GAMES ONLY (${visibleApps.size})]" else "[FILTER: ALL APPS (${gb.apps.size})]",
                        highlight = gamesOnly,
                        onClick = { gamesOnly = !gamesOnly },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (visibleApps.isEmpty()) {
                        Text(
                            text = when {
                                gb.busy -> "SCANNING INSTALLED APPS..."
                                gamesOnly -> "NO ANDROID CATEGORY_GAME / FLAG_IS_GAME APPS FOUND"
                                else -> "TAP [SCAN] TO LOAD APPS/GAMES"
                            },
                            style = BiosTextStyles.BodyCompact,
                            color = AwardBiosColors.VgaLightGray
                        )
                    } else {
                        visibleApps.forEach { app ->
                            val cfg = gb.profiles[app.packageName]
                            val profile = cfg?.profile ?: GameBoostProfile.BALANCED
                            val nextProfile = GameBoostProfile.entries[(profile.ordinal + 1) % GameBoostProfile.entries.size]
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .border(1.dp, AwardBiosColors.VgaLightGray.copy(alpha = 0.4f))
                                    .background(AwardBiosColors.VgaDarkBlue)
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable {
                                            onSaveProfile(GameProfileConfig(app.packageName, app.appLabel, nextProfile, cfg?.customMethods ?: emptySet()))
                                        }
                                ) {
                                    Text(
                                        text = if (app.isGame) "[GAME] ${app.appLabel}" else app.appLabel,
                                        style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                                        color = if (app.isGame) AwardBiosColors.VgaGreen else AwardBiosColors.VgaWhite,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "[${profile.title.uppercase()}] TAP TO CYCLE",
                                        style = BiosTextStyles.BodyCompact,
                                        color = AwardBiosColors.VgaCyan
                                    )
                                }
                                Text(
                                    text = "[BOOST]",
                                    style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                                    color = AwardBiosColors.VgaYellow,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clickable { onBoostAndLaunch(app) }
                                        .padding(horizontal = 6.dp, vertical = 14.dp)
                                )
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("BOOST / RESTORE LOG", style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold), color = AwardBiosColors.VgaYellow)
                        Text(
                            text = "[CLEAR]",
                            style = BiosTextStyles.BodyCompact,
                            color = AwardBiosColors.VgaCyan,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clickable { onClearLogs() }
                                .padding(horizontal = 8.dp, vertical = 14.dp)
                        )
                    }
                    if (gb.logs.isEmpty()) {
                        Text("<NO ENTRIES>", style = BiosTextStyles.BodyCompact, color = AwardBiosColors.VgaLightGray)
                    } else {
                        gb.logs.take(50).forEach { e ->
                            Text(
                                text = "[${e.category}] ${e.target}: ${e.oldValue} -> ${e.newValue} (${e.action})",
                                style = BiosTextStyles.BodyCompact,
                                color = AwardBiosColors.VgaWhite
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}
