package com.example.ui.screens.material

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.RootStatusLevel
import com.example.data.model.SuPolicyDecision
import com.example.data.model.SuperuserAppPolicy
import com.example.data.model.SuperuserRequestLog
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.MaestroUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MaterialSuperuserScreen(
    state: MaestroUiState,
    onRefresh: () -> Unit,
    onTakeOverSu: () -> Unit,
    onRestoreMagiskSu: () -> Unit,
    onCheckRoot: () -> Unit,
    onUpdatePolicy: (Int, SuPolicyDecision, Boolean, String) -> Unit,
    onClearLogs: () -> Unit,
    onOpenReinstallMaestro: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val access = state.rootAccess
    val isRooted = access.status == RootStatusLevel.GRANTED

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Honest Takeover Banner
            item {
                val bannerColor = when {
                    access.takeoverActive -> Color(0xFF10B981)
                    access.magiskStillHandlingPrompts -> Color(0xFFF59E0B)
                    else -> MaterialTheme.colorScheme.secondary
                }
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.5.dp, bannerColor.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("su_takeover_status_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = when {
                                    access.takeoverActive -> Icons.Filled.CheckCircle
                                    access.magiskStillHandlingPrompts -> Icons.Filled.Warning
                                    else -> Icons.Filled.Security
                                },
                                contentDescription = null,
                                tint = bannerColor,
                                modifier = Modifier.size(26.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = when {
                                        access.takeoverActive -> "Running Maestro-su"
                                        access.magiskStillHandlingPrompts -> "WARNING: Still on Magisk's Superuser"
                                        isRooted -> "External SU Active (${access.providerName})"
                                        else -> "Superuser Not Active"
                                    },
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = bannerColor
                                )
                                Text(
                                    text = when {
                                        access.takeoverActive -> "Maestro handles every root prompt first. /sbin/su routes to maestro-su."
                                        access.magiskStillHandlingPrompts -> "Magisk is still answering root prompts. Tap Take Over SU below to put Maestro in charge."
                                        isRooted -> "Tap Take Over SU so Rooting Maestro handles Allow / Deny prompts."
                                        else -> "Check root access first to probe maestro-su and Magisk."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "maestrod : ${if (access.maestroDaemonOnline) "ONLINE" else "OFFLINE"}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = if (access.maestroDaemonOnline) Color(0xFF10B981) else MaterialTheme.colorScheme.error
                                )
                                Text(
                                    text = "/sbin/su : ${if (access.sbinSuIsMaestro) "maestro-su" else access.defaultSuVersion.ifBlank { access.sbinSuTarget.ifBlank { "not maestro-su" } }}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = if (access.sbinSuIsMaestro) Color(0xFF10B981) else Color(0xFFF59E0B)
                                )
                                Text(
                                    text = "Boot Hook: ${if (access.bootTakeoverInstalled) "INSTALLED (00-maestro-takeover.sh)" else "MISSING"}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = if (access.bootTakeoverInstalled) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (isRooted && !access.takeoverActive) {
                                Button(
                                    onClick = onTakeOverSu,
                                    enabled = !state.maestroBootstrapRunning,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("su_takeover_button")
                                ) {
                                    if (state.maestroBootstrapRunning) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text("Taking Over…")
                                    } else {
                                        Text("Take Over SU Now", maxLines = 1)
                                    }
                                }
                            } else if (!isRooted) {
                                Button(
                                    onClick = onCheckRoot,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("su_check_root_button")
                                ) {
                                    Text("Check Root Access", maxLines = 1)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = onRestoreMagiskSu,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("su_restore_magisk_button")
                                ) {
                                    Text("Restore Magisk SU", maxLines = 1)
                                }
                            }
                            OutlinedButton(
                                onClick = onRefresh,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("su_refresh_button")
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = "Refresh Superuser data", modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Refresh")
                            }
                        }

                        MaestroSuSmartReinstallButton(
                            state = state,
                            onClick = onOpenReinstallMaestro
                        )
                    }
                }
            }

            // Apps Policy Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.AdminPanelSettings,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Apps (${state.superuserPolicies.size})",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (state.superuserLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    }
                }
            }

            if (state.superuserPolicies.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "No apps have requested root via Maestro yet",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Once Take Over SU is active, open an app like Root Checker Basic and request root. Rooting Maestro's prompt will appear first and list the app here.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(state.superuserPolicies, key = { it.uid }) { policy ->
                    SuperuserAppPolicyCard(
                        policy = policy,
                        onUpdate = { decision, rememberForever ->
                            onUpdatePolicy(policy.uid, decision, rememberForever, policy.appName)
                        }
                    )
                }
            }

            // Log Header
            item {
                Spacer(Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Request Log (${state.superuserLogs.size})",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (state.superuserLogs.isNotEmpty()) {
                        IconButton(
                            onClick = onClearLogs,
                            modifier = Modifier.testTag("su_clear_logs_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteSweep,
                                contentDescription = "Clear Superuser request log",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (state.superuserLogs.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No Granted / Denied entries recorded in /data/adb/maestro/requests.log yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            } else {
                items(state.superuserLogs, key = { it.id }) { entry ->
                    SuperuserLogRowCard(entry = entry)
                }
            }

            item { Spacer(Modifier.height(14.dp)) }
        }
    }
}

@Composable
private fun SuperuserAppPolicyCard(
    policy: SuperuserAppPolicy,
    onUpdate: (SuPolicyDecision, Boolean) -> Unit
) {
    val decisions = listOf(SuPolicyDecision.ALLOW, SuPolicyDecision.DENY, SuPolicyDecision.ASK)
    val accent = when {
        !policy.rememberForever || policy.decision == SuPolicyDecision.ASK -> Color(0xFFF59E0B)
        policy.decision == SuPolicyDecision.ALLOW -> Color(0xFF10B981)
        else -> MaterialTheme.colorScheme.error
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("su_policy_card_${policy.uid}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = policy.appName,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${policy.packageName}  •  UID ${policy.uid}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = accent.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = when {
                            policy.decision == SuPolicyDecision.ASK || !policy.rememberForever -> "ASK"
                            policy.decision == SuPolicyDecision.ALLOW -> "ALLOWED"
                            else -> "DENIED"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = accent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                decisions.forEachIndexed { idx, opt ->
                    val selected = policy.decision == opt
                    SegmentedButton(
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = decisions.size),
                        selected = selected,
                        onClick = {
                            val rem = if (opt == SuPolicyDecision.ASK) false else policy.rememberForever
                            onUpdate(opt, rem)
                        },
                        modifier = Modifier.testTag("su_policy_${policy.uid}_${opt.id}")
                    ) {
                        Text(
                            text = if (opt == SuPolicyDecision.ASK) "Ask" else opt.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = "Remember Forever",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (policy.rememberForever) "Saved permanently until changed" else "Prompts every time this app calls su",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = policy.rememberForever && policy.decision != SuPolicyDecision.ASK,
                    onCheckedChange = { checked ->
                        val nextDecision = if (!checked) SuPolicyDecision.ASK
                        else if (policy.decision == SuPolicyDecision.ASK) SuPolicyDecision.ALLOW
                        else policy.decision
                        onUpdate(nextDecision, checked)
                    },
                    modifier = Modifier.testTag("su_remember_${policy.uid}")
                )
            }
        }
    }
}

@Composable
private fun SuperuserLogRowCard(entry: SuperuserRequestLog) {
    val badgeColor = if (entry.granted) Color(0xFF10B981) else MaterialTheme.colorScheme.error
    val timeText = formatSuTimestamp(entry.timestampMs)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("su_log_row_${entry.uid}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = entry.appName,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = badgeColor.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = if (entry.granted) "Granted" else "Denied",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
            Text(
                text = "$timeText  •  ${entry.packageName} (UID ${entry.uid})",
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "$ ${entry.commandPreview}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = MaterialTheme.colorScheme.primary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

internal fun formatSuTimestamp(epochMs: Long): String {
    if (epochMs <= 0L) return "Unknown time"
    return runCatching {
        SimpleDateFormat("HH:mm:ss • MMM d", Locale.US).format(Date(epochMs))
    }.getOrDefault("Unknown time")
}
