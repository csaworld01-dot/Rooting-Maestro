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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.MaestroSuInstallHealth
import com.example.data.model.RootStatusLevel
import com.example.data.model.SuPolicyDecision
import com.example.data.repository.MaestroSuReleaseInstaller
import com.example.ui.components.BiosDoubleDivider
import com.example.ui.components.BiosFrameBox
import com.example.ui.screens.material.formatSuTimestamp
import com.example.ui.theme.AwardBiosColors
import com.example.ui.theme.BiosTextStyles
import com.example.ui.viewmodel.MaestroUiState

@Composable
fun BiosSuperuserScreen(
    state: MaestroUiState,
    onRefresh: () -> Unit,
    onTakeOverSu: () -> Unit,
    onRestoreMagiskSu: () -> Unit,
    onUpdatePolicy: (Int, SuPolicyDecision, Boolean, String) -> Unit,
    onClearLogs: () -> Unit,
    onReinstallFromGitHub: (String) -> Unit = {},
    onSaveGithubRepo: (String) -> Unit = {},
    onCheckRoot: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val access = state.rootAccess
    val isRooted = access.status == RootStatusLevel.GRANTED
    val statusClr = when {
        access.takeoverActive -> AwardBiosColors.VgaGreen
        access.magiskStillHandlingPrompts -> AwardBiosColors.VgaYellow
        else -> AwardBiosColors.VgaCyan
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        BiosFrameBox(
            title = "SUPERUSER [ALLOW / DENY / LOG]",
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, statusClr)
                        .background(AwardBiosColors.VgaDarkBlue)
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = when {
                            access.takeoverActive -> "Running Maestro-su"
                            access.magiskStillHandlingPrompts -> "WARNING: Still on Magisk's Superuser"
                            else -> "STATUS: ${access.providerName}"
                        },
                        style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                        color = statusClr
                    )
                    Text(
                        text = "maestrod: ${if (access.maestroDaemonOnline) "ONLINE" else "OFFLINE"} | /sbin/su: ${if (access.sbinSuIsMaestro) "maestro-su" else "external"}",
                        style = BiosTextStyles.BodyCompact,
                        color = AwardBiosColors.VgaWhite
                    )
                    Text(
                        text = "BOOT HOOK: ${if (access.bootTakeoverInstalled) "INSTALLED" else "MISSING"}",
                        style = BiosTextStyles.BodyCompact,
                        color = AwardBiosColors.VgaCyan
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    if (isRooted && !access.takeoverActive) {
                        BiosSuBtn(
                            label = if (state.maestroBootstrapRunning) "[ TAKING OVER... ]" else "[ TAKE OVER SU ]",
                            highlight = true,
                            onClick = onTakeOverSu,
                            modifier = Modifier.weight(1f),
                            testTag = "bios_su_takeover_btn"
                        )
                    } else if (access.takeoverActive) {
                        BiosSuBtn(
                            label = "[ RESTORE MAGISK ]",
                            highlight = false,
                            onClick = onRestoreMagiskSu,
                            modifier = Modifier.weight(1f),
                            testTag = "bios_su_restore_btn"
                        )
                    }
                    BiosSuBtn(
                        label = "[ REFRESH ]",
                        highlight = false,
                        onClick = onRefresh,
                        modifier = Modifier.weight(0.7f),
                        testTag = "bios_su_refresh_btn"
                    )
                }

                BiosMaestroReinstallSection(
                    state = state,
                    onReinstallFromGitHub = onReinstallFromGitHub,
                    onSaveGithubRepo = onSaveGithubRepo,
                    onInstallBundled = onTakeOverSu,
                    onCheckRoot = onCheckRoot
                )

                BiosDoubleDivider()
                Text(
                    text = "APPS (${state.superuserPolicies.size}):",
                    style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                    color = AwardBiosColors.VgaYellow
                )
                if (state.superuserPolicies.isEmpty()) {
                    Text(
                        text = "No apps logged yet. Open Root Checker after Take Over SU.",
                        style = BiosTextStyles.BodyCompact,
                        color = AwardBiosColors.VgaLightGray
                    )
                } else {
                    state.superuserPolicies.forEach { policy ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, AwardBiosColors.VgaCyan)
                                .background(AwardBiosColors.VgaDarkBlue)
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "${policy.appName} (UID ${policy.uid})",
                                style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                                color = AwardBiosColors.VgaWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                                listOf(SuPolicyDecision.ALLOW, SuPolicyDecision.DENY, SuPolicyDecision.ASK).forEach { opt ->
                                    val selected = policy.decision == opt
                                    BiosSuBtn(
                                        label = if (opt == SuPolicyDecision.ASK) "ASK" else opt.label.uppercase(),
                                        highlight = selected,
                                        onClick = {
                                            val rem = if (opt == SuPolicyDecision.ASK) false else policy.rememberForever
                                            onUpdatePolicy(policy.uid, opt, rem, policy.appName)
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            BiosSuBtn(
                                label = if (policy.rememberForever && policy.decision != SuPolicyDecision.ASK) {
                                    "[ REMEMBER FOREVER : ON  ]"
                                } else {
                                    "[ REMEMBER FOREVER : OFF ]"
                                },
                                highlight = false,
                                onClick = {
                                    val nextRem = !(policy.rememberForever && policy.decision != SuPolicyDecision.ASK)
                                    val nextDec = if (!nextRem) SuPolicyDecision.ASK
                                    else if (policy.decision == SuPolicyDecision.ASK) SuPolicyDecision.ALLOW
                                    else policy.decision
                                    onUpdatePolicy(policy.uid, nextDec, nextRem, policy.appName)
                                }
                            )
                        }
                    }
                }

                BiosDoubleDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "REQUEST LOG (${state.superuserLogs.size})",
                        style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                        color = AwardBiosColors.VgaYellow
                    )
                    if (state.superuserLogs.isNotEmpty()) {
                        Text(
                            text = "[CLEAR]",
                            style = BiosTextStyles.BodyCompact,
                            color = AwardBiosColors.VgaCyan,
                            modifier = Modifier
                                .clickable(onClick = onClearLogs)
                                .padding(horizontal = 6.dp, vertical = 14.dp)
                        )
                    }
                }
                if (state.superuserLogs.isEmpty()) {
                    Text(
                        text = "No Granted / Denied entries yet.",
                        style = BiosTextStyles.BodyCompact,
                        color = AwardBiosColors.VgaLightGray
                    )
                } else {
                    state.superuserLogs.take(40).forEach { entry ->
                        val clr = if (entry.granted) AwardBiosColors.VgaGreen else AwardBiosColors.VgaBrightRed
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, clr)
                                .background(AwardBiosColors.VgaDarkBlue)
                                .padding(6.dp)
                        ) {
                            Text(
                                text = "${entry.appName} -> ${if (entry.granted) "GRANTED" else "DENIED"}",
                                style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                                color = clr
                            )
                            Text(
                                text = "${formatSuTimestamp(entry.timestampMs)} | ${entry.commandPreview.take(48)}",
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

@Composable
private fun BiosSuBtn(
    label: String,
    highlight: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String? = null
) {
    val base = modifier
        .heightIn(min = 48.dp)
        .border(1.dp, if (highlight) AwardBiosColors.VgaYellow else AwardBiosColors.VgaCyan)
        .background(if (highlight) AwardBiosColors.VgaRedBar else AwardBiosColors.VgaDarkBlue)
        .clickable(onClick = onClick)
        .padding(horizontal = 6.dp)
    Row(
        modifier = if (testTag != null) base.testTag(testTag) else base,
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
            color = if (highlight) AwardBiosColors.VgaYellow else AwardBiosColors.VgaWhite,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun BiosMaestroReinstallSection(
    state: MaestroUiState,
    onReinstallFromGitHub: (String) -> Unit,
    onSaveGithubRepo: (String) -> Unit,
    onInstallBundled: () -> Unit,
    onCheckRoot: () -> Unit,
    modifier: Modifier = Modifier
) {
    val status = state.rootAccess.status
    val report = state.maestroSuHealth
    if (status == RootStatusLevel.UNKNOWN || status == RootStatusLevel.CHECKING) return
    if (report.health == MaestroSuInstallHealth.COMPLETE) return

    val isPartial = report.health == MaestroSuInstallHealth.PARTIAL
    val accent = if (isPartial) AwardBiosColors.VgaYellow else AwardBiosColors.VgaBrightRed
    val isRooted = status == RootStatusLevel.GRANTED
    val bundleBundled = state.maestroBundleInfo?.binaryBundled == true

    var panelOpen by rememberSaveable { mutableStateOf(false) }
    var repoInput by rememberSaveable { mutableStateOf(state.maestroGithubRepo) }
    LaunchedEffect(state.maestroGithubRepo) {
        if (repoInput.isBlank() && state.maestroGithubRepo.isNotBlank()) {
            repoInput = state.maestroGithubRepo
        }
    }
    val normalizedSlug = MaestroSuReleaseInstaller.normalizeRepoSlug(repoInput)
    val slugValid = MaestroSuReleaseInstaller.isValidRepoSlug(normalizedSlug)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .border(2.dp, accent)
                .background(AwardBiosColors.VgaDarkBlue)
                .clickable(enabled = !state.maestroReinstallRunning) { panelOpen = !panelOpen }
                .padding(horizontal = 8.dp)
                .testTag("bios_reinstall_maestro_button"),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = when {
                    state.maestroReinstallRunning -> "[ RE-INSTALLING MAESTRO-SU... ]"
                    isPartial -> "[ RE-INSTALL MAESTRO-SU (PARTIAL) ]"
                    else -> "[ RE-INSTALL MAESTRO-SU (MISSING) ]"
                },
                style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (isPartial) {
            Text(
                text = "MISSING: ${report.missingComponents.joinToString(", ").uppercase()}",
                style = BiosTextStyles.BodyCompact,
                color = AwardBiosColors.VgaYellow
            )
        }

        if (panelOpen) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, accent)
                    .background(AwardBiosColors.VgaBlack)
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "GITHUB RELEASES / PRE-RELEASES RE-INSTALL",
                    style = BiosTextStyles.BodyCompact.copy(fontWeight = FontWeight.Bold),
                    color = accent
                )
                Text(
                    text = "BIN:${if (report.binaryPresent) "OK" else "MISS"} | DAEMON:${if (report.daemonOnline) "OK" else "MISS"} | /sbin/su:${if (report.sbinSuIsMaestro) "OK" else "MISS"} | HOOK:${if (report.bootHookInstalled) "OK" else "MISS"}",
                    style = BiosTextStyles.BodyCompact,
                    color = AwardBiosColors.VgaWhite
                )
                Text(
                    text = "REPO (owner/repo or github URL):",
                    style = BiosTextStyles.BodyCompact,
                    color = AwardBiosColors.VgaCyan
                )
                BasicTextField(
                    value = repoInput,
                    onValueChange = { repoInput = it },
                    enabled = !state.maestroReinstallRunning,
                    singleLine = true,
                    textStyle = BiosTextStyles.BodyCompact.copy(color = AwardBiosColors.VgaYellow),
                    cursorBrush = SolidColor(AwardBiosColors.VgaYellow),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .border(1.dp, if (repoInput.isBlank() || slugValid) AwardBiosColors.VgaCyan else AwardBiosColors.VgaBrightRed)
                        .background(AwardBiosColors.VgaDarkBlue)
                        .padding(horizontal = 8.dp, vertical = 12.dp)
                        .testTag("bios_reinstall_repo_input")
                )

                state.maestroReinstallProgress?.let { prog ->
                    Text(
                        text = "> $prog",
                        style = BiosTextStyles.BodyCompact,
                        color = AwardBiosColors.VgaCyan
                    )
                }
                state.maestroReinstallError?.let { err ->
                    Text(
                        text = "ERR: $err",
                        style = BiosTextStyles.BodyCompact,
                        color = AwardBiosColors.VgaBrightRed
                    )
                }
                state.maestroReinstallLog?.let { log ->
                    Text(
                        text = log.take(300),
                        style = BiosTextStyles.BodyCompact,
                        color = AwardBiosColors.VgaGreen
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    BiosSuBtn(
                        label = if (state.maestroReinstallRunning) "[ WORKING... ]" else "[ FETCH & INSTALL ]",
                        highlight = isRooted && slugValid && !state.maestroReinstallRunning,
                        onClick = {
                            if (isRooted && slugValid && !state.maestroReinstallRunning) {
                                onSaveGithubRepo(repoInput)
                                onReinstallFromGitHub(repoInput)
                            }
                        },
                        modifier = Modifier.weight(1f),
                        testTag = "bios_reinstall_fetch_btn"
                    )
                    BiosSuBtn(
                        label = "[ CLOSE ]",
                        highlight = false,
                        onClick = {
                            if (!state.maestroReinstallRunning) panelOpen = false
                        },
                        modifier = Modifier.weight(0.55f),
                        testTag = "bios_reinstall_close_btn"
                    )
                }

                if (bundleBundled && isRooted) {
                    BiosSuBtn(
                        label = "[ USE BUNDLED APK BINARY ]",
                        highlight = false,
                        onClick = onInstallBundled,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "bios_reinstall_bundled_btn"
                    )
                }
                if (!isRooted) {
                    BiosSuBtn(
                        label = "[ CHECK ROOT ACCESS FIRST ]",
                        highlight = false,
                        onClick = onCheckRoot,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "bios_reinstall_check_root_btn"
                    )
                }
            }
        }
    }
}

