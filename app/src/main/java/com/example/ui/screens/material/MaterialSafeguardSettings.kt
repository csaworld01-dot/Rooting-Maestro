package com.example.ui.screens.material

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

enum class SafeguardNavStep(val title: String, val breadcrumb: String) {
    ROOT("Settings", "Settings"),
    SAFEGUARD("Safeguard", "Settings → Safeguard"),
    GAME_BOOSTER("Game Booster", "Settings → Safeguard → Game Booster"),
    ROOT_MODE("Root Mode", "Settings → Safeguard → Game Booster → Root Mode")
}

@Composable
fun SafeguardDisabledWarningBanner(
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
        modifier = modifier
            .fillMaxWidth()
            .testTag("safeguard_disabled_warning_banner")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = if (compact) 8.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = "Warning",
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(if (compact) 18.dp else 22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Root Mode Safeguard is Disabled",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
                Text(
                    text = if (compact) {
                        "Extra CPU/GPU/LMK guardrails are off. Hardware thermal & critical system protections remain active."
                    } else {
                        "Extra frequency margin, governor, and oom_score_adj checks are relaxed. Device instability or higher heat may occur. Android hardware thermal protections and critical system_server guards always stay active."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
    }
}

@Composable
fun DisableSafeguardConfirmDialog(
    onKeepEnabled: () -> Unit,
    onConfirmDisable: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onKeepEnabled,
        modifier = Modifier.testTag("disable_safeguard_confirm_dialog"),
        icon = {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
        },
        title = {
            Text(
                text = "Disable Root Mode Safeguard?",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Turning off Root Mode Safeguard relaxes extra guardrails around CPU/GPU frequency scaling margins, governor switching, and game oom_score_adj adjustments.",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "Risks: higher thermals, battery drain, jitter, or app instability during gaming sessions.",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.error
                )
                Text(
                    text = "Hardware thermal protections, stock max frequency caps, and critical Android system processes (system_server, zygote, SurfaceFlinger, lmkd) always remain protected.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onKeepEnabled,
                modifier = Modifier.testTag("safeguard_dialog_keep_enabled")
            ) {
                Text("Keep Enabled")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onConfirmDisable,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.testTag("safeguard_dialog_confirm_disable")
            ) {
                Text("Disable Safeguard")
            }
        }
    )
}

@Composable
fun MaterialSafeguardNestedView(
    step: SafeguardNavStep,
    safeguardEnabled: Boolean,
    makeItEasier: Boolean,
    onBack: () -> Unit,
    onNavigate: (SafeguardNavStep) -> Unit,
    onRequestToggleSafeguard: (Boolean) -> Unit,
    onToggleMakeEasier: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("safeguard_nested_view"),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header with back arrow and breadcrumb
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("safeguard_nav_back")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back"
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = step.title,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = step.breadcrumb,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (!safeguardEnabled) {
                item {
                    SafeguardDisabledWarningBanner()
                }
            }

            when (step) {
                SafeguardNavStep.SAFEGUARD -> {
                    item {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            SafeguardNavRow(
                                icon = Icons.Filled.SportsEsports,
                                title = "Game Booster",
                                subtitle = if (safeguardEnabled) "Root Mode Safeguard active" else "Warning: Root Mode Safeguard disabled",
                                badge = if (safeguardEnabled) "ON" else "OFF",
                                isWarning = !safeguardEnabled,
                                onClick = { onNavigate(SafeguardNavStep.GAME_BOOSTER) },
                                modifier = Modifier.testTag("safeguard_row_game_booster")
                            )
                        }
                    }
                }

                SafeguardNavStep.GAME_BOOSTER -> {
                    item {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            SafeguardNavRow(
                                icon = Icons.Filled.Security,
                                title = "Root Mode",
                                subtitle = if (safeguardEnabled) "CPU, GPU, thermal & LMK safeguards enabled" else "Extra guardrails disabled — review settings",
                                badge = if (safeguardEnabled) "SAFE" else "WARN",
                                isWarning = !safeguardEnabled,
                                onClick = { onNavigate(SafeguardNavStep.ROOT_MODE) },
                                modifier = Modifier.testTag("safeguard_row_root_mode")
                            )
                        }
                    }
                }

                SafeguardNavStep.ROOT_MODE -> {
                    // Primary Safeguard Toggle Card
                    item {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            border = BorderStroke(
                                1.dp,
                                if (safeguardEnabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                else MaterialTheme.colorScheme.error
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 12.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Shield,
                                                contentDescription = null,
                                                tint = if (safeguardEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Text(
                                                text = "Safeguard",
                                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        Text(
                                            text = if (safeguardEnabled) {
                                                "Enabled by default. Keeps Root Mode strong across all CPU clusters, GPU, and LMK while enforcing safety boundaries."
                                            } else {
                                                "Disabled. Extra safety boundaries are relaxed. Critical system & hardware thermal protections remain active."
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = safeguardEnabled,
                                        onCheckedChange = onRequestToggleSafeguard,
                                        modifier = Modifier.testTag("nested_root_safeguard_switch")
                                    )
                                }

                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                                Text(
                                    text = "Protected Boundaries",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                SafeguardBullet("Essential Android processes (system_server, SurfaceFlinger, zygote, lmkd, thermal daemons) are never frozen or killed.")
                                SafeguardBullet("CPU & GPU scaling respects stock maximum frequencies (capped at 85% floor margin with Safeguard ON; auto-throttled above 45°C).")
                                SafeguardBullet("Hardware thermal zones and trip-point paths are always read-only and blocked from modification.")
                                SafeguardBullet("oom_score_adj changes are validated to protect critical system services while prioritizing the launched game (-800).")
                                SafeguardBullet("All temporary tweaks automatically restore on game exit, app switch, or unexpected stop.")
                            }
                        }
                    }

                    // Totally Unrelated Section -> Make it easier
                    item {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.testTag("totally_unrelated_section")
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Tune,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = "Totally Unrelated",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 12.dp)
                                    ) {
                                        Text(
                                            text = "Make it easier",
                                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Show the Root Mode Safeguard toggle directly on the main Settings screen. Controls the exact same setting.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = makeItEasier,
                                        onCheckedChange = onToggleMakeEasier,
                                        modifier = Modifier.testTag("toggle_make_it_easier")
                                    )
                                }
                            }
                        }
                    }
                }

                SafeguardNavStep.ROOT -> Unit
            }
        }
    }
}

@Composable
internal fun SafeguardNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badge: String? = null,
    isWarning: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (isWarning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = if (isWarning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (badge != null) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (isWarning) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer
            ) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (isWarning) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
        Spacer(Modifier.width(2.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = "Open $title",
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SafeguardBullet(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = "•",
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
    }
}
