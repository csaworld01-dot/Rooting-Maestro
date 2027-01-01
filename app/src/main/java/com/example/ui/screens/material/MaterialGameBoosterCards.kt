package com.example.ui.screens.material

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BackgroundAppInfo
import com.example.data.model.DeviceQuickStats
import com.example.data.model.GameBoosterPermissionStatus
import com.example.data.model.GameBoosterSettings
import com.example.data.model.GameBoosterTier
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.util.Locale

@Composable
internal fun GameBoosterTierAndCapabilitiesCard(
    tier: GameBoosterTier,
    shizukuInstalled: Boolean,
    hudActive: Boolean,
    onInstallShizuku: () -> Unit,
    onStopHud: () -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var showShizukuGuide by rememberSaveable { mutableStateOf(false) }

    val badgeColor = when (tier) {
        GameBoosterTier.ROOT -> Color(0xFF10B981)
        GameBoosterTier.SHIZUKU -> Color(0xFF3B82F6)
        GameBoosterTier.ADB -> Color(0xFF06B6D4)
        GameBoosterTier.NO_ROOT -> Color(0xFFF59E0B)
    }

    if (showShizukuGuide) {
        AlertDialog(
            onDismissRequest = { showShizukuGuide = false },
            title = { Text("Shizuku Setup Guide (No Root)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("1. Install Shizuku from Google Play.", style = MaterialTheme.typography.bodySmall)
                    Text("2. Enable Developer Options → Wireless Debugging on Android 11+ (or connect via ADB on older versions).", style = MaterialTheme.typography.bodySmall)
                    Text("3. Pair & start Shizuku, then grant Rooting Maestro permission when prompted.", style = MaterialTheme.typography.bodySmall)
                    Text("4. Re-open Game Booster to unlock Shizuku Mode (Game Mode performance, app suspend, animation scales, optional AOT compile).", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                Button(onClick = {
                    showShizukuGuide = false
                    onInstallShizuku()
                }) {
                    Text(if (shizukuInstalled) "Open Play Store" else "Install Shizuku")
                }
            },
            dismissButton = {
                TextButton(onClick = { showShizukuGuide = false }) { Text("Close") }
            }
        )
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = badgeColor.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("gb_tier_badge")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Shield,
                        contentDescription = null,
                        tint = badgeColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text(
                            text = tier.badgeLabel,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Tap to view what this mode can / can't do",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Collapse capabilities" else "Expand capabilities",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (hudActive) {
                OutlinedButton(
                    onClick = onStopHud,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gb_stop_hud_button"),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text("Hide Live HUD Overlay", maxLines = 1)
                }
            }

            if (expanded) {
                HorizontalDivider(color = badgeColor.copy(alpha = 0.35f))
                val (canList, cantList) = when (tier) {
                    GameBoosterTier.NO_ROOT -> listOf(
                        "1-tap game launch & Android game detection",
                        "Read-only Live HUD (FPS estimate, CPU*, RAM, temp, battery)",
                        "Auto Do Not Disturb & brightness/rotate/timeout lock (restored on exit)",
                        "Modest media volume bump & Maestro cache cleanup",
                        "Honest background apps helper with 1-tap App Info"
                    ) to listOf(
                        "Cannot change CPU/GPU clocks or claim fake FPS increases",
                        "Cannot force-kill or freeze other apps (Android restarts them)",
                        "Cannot modify kernel/LMK/thermal settings"
                    )
                    GameBoosterTier.SHIZUKU -> listOf(
                        "All No-Root features + read-only Live HUD",
                        "Game Mode performance (API 31+, restores standard on exit)",
                        "Optional freeze/suspend non-system background apps (unsuspends on exit)",
                        "0.5x animation scales, max refresh rate pin & low-latency Wi-Fi lock",
                        "Optional AOT compile (-m speed) for selected game"
                    ) to listOf(
                        "Cannot change CPU/GPU kernel governors or min frequencies",
                        "Cannot alter oom_score_adj (LMK lock) or thermal trip points",
                        "Does not bypass hardware thermal limits"
                    )
                    GameBoosterTier.ADB -> listOf(
                        "All No-Root features + read-only Live HUD",
                        "Local Wireless Debugging ADB shell (uid=2000) without root",
                        "Game Mode performance (API 31+, restores standard on exit)",
                        "Optional freeze/suspend non-system background apps (unsuspends on exit)",
                        "0.5x animation scales, max refresh rate pin & optional AOT compile (-m speed)"
                    ) to listOf(
                        "Cannot change CPU/GPU kernel governors or min frequencies",
                        "Cannot alter oom_score_adj (LMK lock) or thermal trip points",
                        "Requires active ADB Terminal connection (127.0.0.1)"
                    )
                    GameBoosterTier.ROOT -> listOf(
                        "Per-cluster CPU governor & safe min freq (<= stock max)",
                        "GPU min freq, big-core PID affinity & LMK protection",
                        "Thermal Guard (>45°C Balanced, >48°C auto-restore)",
                        "DNS flush, Private DNS, sync pause & full auto-restore on exit",
                        "All Shizuku & No-Root features"
                    ) to listOf(
                        "Never overclocks above stock max frequencies",
                        "Never disables hardware thermal safety limits"
                    )
                }
                Text(
                    text = "CAN DO",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontFamily = JetBrainsMonoFontFamily),
                    color = Color(0xFF10B981)
                )
                canList.forEach { line ->
                    Text("• $line", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                }
                Text(
                    text = "CAN'T DO / WON'T FAKE",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                cantList.forEach { line ->
                    Text("• $line", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            if (tier == GameBoosterTier.NO_ROOT) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onInstallShizuku,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("gb_install_shizuku_button"),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (shizukuInstalled) "Shizuku Installed" else "Install Shizuku", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = { showShizukuGuide = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("gb_shizuku_guide_button"),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Filled.Info, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Setup Guide", maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
internal fun GameBoosterSettingsCard(
    tier: GameBoosterTier,
    settings: GameBoosterSettings,
    permissions: GameBoosterPermissionStatus,
    onUpdateSettings: (GameBoosterSettings) -> Unit,
    onRequestPermission: (String) -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("gb_settings_card")
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Text("Session Optimizations & Toggles", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Collapse toggles" else "Expand toggles"
                )
            }

            if (expanded) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                ToggleWithPermissionRow(
                    title = "Live HUD Overlay (read-only)",
                    subtitle = "FPS*, RAM, CPU/GPU/BAT temps & ⚡charging (drag to move)",
                    checked = settings.hudEnabled,
                    enabled = true,
                    needsPermission = !permissions.canDrawOverlays,
                    permissionButtonLabel = "Grant Overlay",
                    onToggle = { onUpdateSettings(settings.copy(hudEnabled = it)) },
                    onGrant = { onRequestPermission("overlay") },
                    testTag = "gb_toggle_hud"
                )
                if (settings.hudEnabled) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "HUD top offset:",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        listOf(24, 56, 84, 112).forEach { dp ->
                            val selected = settings.hudTopOffsetDp == dp
                            Surface(
                                onClick = { onUpdateSettings(settings.copy(hudTopOffsetDp = dp)) },
                                shape = RoundedCornerShape(8.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("gb_hud_offset_$dp")
                            ) {
                                Text(
                                    text = "${dp}dp",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
                ToggleWithPermissionRow(
                    title = "Do Not Disturb during session",
                    subtitle = "Silences distracting alerts, auto-restores on exit",
                    checked = settings.dndEnabled,
                    enabled = true,
                    needsPermission = tier == GameBoosterTier.NO_ROOT && !permissions.dndAccessGranted,
                    permissionButtonLabel = "Grant DND",
                    onToggle = { onUpdateSettings(settings.copy(dndEnabled = it)) },
                    onGrant = { onRequestPermission("dnd") },
                    testTag = "gb_toggle_dnd"
                )
                ToggleWithPermissionRow(
                    title = "Display & brightness lock",
                    subtitle = "Auto-brightness off, auto-rotate off, 10-min timeout",
                    checked = settings.displayLockEnabled,
                    enabled = true,
                    needsPermission = !permissions.canWriteSettings,
                    permissionButtonLabel = "Grant Modify Settings",
                    onToggle = { onUpdateSettings(settings.copy(displayLockEnabled = it)) },
                    onGrant = { onRequestPermission("write_settings") },
                    testTag = "gb_toggle_display_lock"
                )
                val shellTierActive = tier == GameBoosterTier.SHIZUKU || tier == GameBoosterTier.ADB
                ToggleWithPermissionRow(
                    title = "Freeze background apps (Shizuku / ADB)",
                    subtitle = "Suspends non-system 3rd-party apps; unsuspends on exit",
                    checked = settings.freezeBackgroundApps && shellTierActive,
                    enabled = shellTierActive,
                    needsPermission = false,
                    permissionButtonLabel = "",
                    onToggle = { onUpdateSettings(settings.copy(freezeBackgroundApps = it)) },
                    onGrant = {},
                    testTag = "gb_toggle_freeze_bg"
                )
                ToggleWithPermissionRow(
                    title = "AOT compile game (Shizuku / ADB)",
                    subtitle = "Runs cmd package compile -m speed before launch",
                    checked = settings.aotCompileGame && shellTierActive,
                    enabled = shellTierActive,
                    needsPermission = false,
                    permissionButtonLabel = "",
                    onToggle = { onUpdateSettings(settings.copy(aotCompileGame = it)) },
                    onGrant = {},
                    testTag = "gb_toggle_aot"
                )
                if (tier == GameBoosterTier.NO_ROOT && !permissions.usageAccessGranted) {
                    Spacer(Modifier.width(4.dp))
                    OutlinedButton(
                        onClick = { onRequestPermission("usage_stats") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Optional: Grant Usage Access for Auto-Exit Restore", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun ToggleWithPermissionRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    needsPermission: Boolean,
    permissionButtonLabel: String,
    onToggle: (Boolean) -> Unit,
    onGrant: () -> Unit,
    testTag: String
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = checked,
                enabled = enabled,
                onCheckedChange = onToggle,
                modifier = Modifier.testTag(testTag)
            )
        }
        if (needsPermission && enabled) {
            TextButton(
                onClick = onGrant,
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(permissionButtonLabel, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
            }
        }
    }
}

@Composable
internal fun GameBoosterStorageAndBgCard(
    quickStats: DeviceQuickStats,
    backgroundApps: List<BackgroundAppInfo>,
    usageAccessGranted: Boolean,
    onClearCache: () -> Unit,
    onOpenAppInfo: (String) -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(false) }

    val ramText = if (quickStats.totalRamMb > 0) {
        String.format(Locale.US, "%.1f / %.1f GB free", quickStats.availRamMb / 1024.0, quickStats.totalRamMb / 1024.0)
    } else "N/A"
    val storageText = if (quickStats.totalStorageMb > 0) {
        String.format(Locale.US, "%.1f / %.1f GB free", quickStats.freeStorageMb / 1024.0, quickStats.totalStorageMb / 1024.0)
    } else "N/A"
    val cacheText = when {
        quickStats.maestroCacheBytes >= 1024L * 1024L ->
            String.format(Locale.US, "%.1f MB", quickStats.maestroCacheBytes / (1024.0 * 1024.0))
        quickStats.maestroCacheBytes >= 1024L -> "${quickStats.maestroCacheBytes / 1024L} KB"
        else -> "${quickStats.maestroCacheBytes} B"
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("gb_stats_bg_card")
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Memory, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Text("RAM, Storage & Background Helper", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Collapse helper" else "Expand helper"
                )
            }

            if (expanded) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "RAM: $ramText",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily)
                    )
                    Text(
                        text = "Storage: $storageText",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily)
                    )
                    Text(
                        text = "Maestro own cache: $cacheText",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = onClearCache,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                            .testTag("gb_clear_cache_button"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Filled.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Clear Maestro Cache ($cacheText)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                Text(
                    text = if (usageAccessGranted) {
                        "Recently active user apps (tap App Info to close manually — Android blocks force-killing other apps without Root/Shizuku):"
                    } else {
                        "User apps helper (Android restricts reading other apps' RAM without Usage Access, Shizuku, or Root — tap App Info to close manually):"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (backgroundApps.isEmpty()) {
                    Text(
                        text = "No extra background user apps found.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                } else {
                    backgroundApps.forEach { bg ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = bg.appLabel,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = bg.packageName,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TextButton(
                                onClick = { onOpenAppInfo(bg.packageName) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("App Info", maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}
