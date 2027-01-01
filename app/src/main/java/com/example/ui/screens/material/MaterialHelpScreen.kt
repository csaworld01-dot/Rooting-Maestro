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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.BackupScope
import com.example.data.model.MaterialDarkPref
import com.example.data.model.UiDesignMode
import com.example.data.model.UserRole
import com.example.ui.components.DesignModeSelectorRow
import com.example.ui.components.RiskBadge
import com.example.ui.viewmodel.MaestroUiState

@Composable
fun MaterialHelpScreen(
    state: MaestroUiState,
    onSelectDesignMode: (UiDesignMode) -> Unit,
    onSelectDarkPref: (MaterialDarkPref) -> Unit,
    onSelectUserRole: (UserRole) -> Unit = {},
    onToggleBiosScanlines: () -> Unit,
    onToggleLegacySu: () -> Unit,
    onResetProgress: () -> Unit,
    onExportBackup: (BackupScope) -> Unit = {},
    onImportBackup: () -> Unit = {},
    onViewLastRestoreReport: () -> Unit = {},
    onDismissRestoreReport: () -> Unit = {},
    onSetRootSafeguardEnabled: (Boolean) -> Unit = {},
    onSetMakeSafeguardEasier: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var navStep by rememberSaveable { mutableStateOf(SafeguardNavStep.ROOT) }
    var showDisableConfirm by rememberSaveable { mutableStateOf(false) }
    val safeguardEnabled = state.gameBooster.rootModeSafeguardEnabled
    val makeItEasier = state.gameBooster.makeSafeguardEasier

    val handleSafeguardToggleRequest: (Boolean) -> Unit = { desired ->
        if (desired) {
            onSetRootSafeguardEnabled(true)
        } else {
            showDisableConfirm = true
        }
    }

    if (showDisableConfirm) {
        DisableSafeguardConfirmDialog(
            onKeepEnabled = { showDisableConfirm = false },
            onConfirmDisable = {
                showDisableConfirm = false
                onSetRootSafeguardEnabled(false)
            }
        )
    }

    if (navStep != SafeguardNavStep.ROOT) {
        MaterialSafeguardNestedView(
            step = navStep,
            safeguardEnabled = safeguardEnabled,
            makeItEasier = makeItEasier,
            onBack = {
                navStep = when (navStep) {
                    SafeguardNavStep.ROOT_MODE -> SafeguardNavStep.GAME_BOOSTER
                    SafeguardNavStep.GAME_BOOSTER -> SafeguardNavStep.SAFEGUARD
                    SafeguardNavStep.SAFEGUARD, SafeguardNavStep.ROOT -> SafeguardNavStep.ROOT
                }
            },
            onNavigate = { navStep = it },
            onRequestToggleSafeguard = handleSafeguardToggleRequest,
            onToggleMakeEasier = onSetMakeSafeguardEasier,
            modifier = modifier
        )
        return
    }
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
            // Appearance & Interface Switcher
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Palette,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Appearance & UI Design",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        DesignModeSelectorRow(
                            currentMode = state.designMode,
                            onSelectMode = onSelectDesignMode
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = "Material 3 Theme Polarity",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MaterialDarkPref.entries.forEach { pref ->
                                FilterChip(
                                    selected = state.darkPref == pref,
                                    onClick = { onSelectDarkPref(pref) },
                                    label = { Text(pref.label) }
                                )
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = "Who Are You? (Home Layout)",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            UserRole.entries.forEach { role ->
                                FilterChip(
                                    selected = state.userRole == role,
                                    onClick = { onSelectUserRole(role) },
                                    label = { Text(role.title, maxLines = 1) },
                                    modifier = Modifier.testTag("settings_role_${role.id}")
                                )
                            }
                        }
                        Text(
                            text = state.userRole.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Award BIOS CRT Scanlines",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Subtle horizontal phosphor line overlay in BIOS mode",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = state.biosScanlinesEnabled,
                                onCheckedChange = { onToggleBiosScanlines() },
                                modifier = Modifier.testTag("toggle_bios_scanlines")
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
                                    text = "Legacy SU",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "enable this option and the old superuser by Clockworkmod will be compatible with Rooting Maestro",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = state.legacySuEnabled,
                                onCheckedChange = { onToggleLegacySu() },
                                modifier = Modifier.testTag("toggle_legacy_su")
                            )
                        }
                        OutlinedButton(
                            onClick = onResetProgress,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_reset_progress_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Reset Checklist Progress (${state.completedCount}/${state.totalStepsCount})")
                        }
                    }
                }
            }

            // Safeguard Settings Entry (and optional synchronized shortcut when Make it easier is ON)
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(
                        1.dp,
                        if (safeguardEnabled) MaterialTheme.colorScheme.outlineVariant
                        else MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier.testTag("settings_safeguard_card")
                ) {
                    Column {
                        SafeguardNavRow(
                            icon = Icons.Filled.Shield,
                            title = "Safeguard",
                            subtitle = if (safeguardEnabled) "Game Booster Root Mode protections active" else "Warning: Root Mode Safeguard is disabled",
                            badge = if (safeguardEnabled) "ON" else "OFF",
                            isWarning = !safeguardEnabled,
                            onClick = { navStep = SafeguardNavStep.SAFEGUARD },
                            modifier = Modifier.testTag("settings_open_safeguard")
                        )
                        if (makeItEasier) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                                    .testTag("settings_shortcut_safeguard_row"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 12.dp)
                                ) {
                                    Text(
                                        text = "Root Mode Safeguard",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Shortcut synced with Safeguard → Game Booster → Root Mode",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (safeguardEnabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
                                    )
                                }
                                Switch(
                                    checked = safeguardEnabled,
                                    onCheckedChange = handleSafeguardToggleRequest,
                                    modifier = Modifier.testTag("settings_shortcut_safeguard_switch")
                                )
                            }
                        }
                    }
                }
            }

            if (!safeguardEnabled) {
                item {
                    SafeguardDisabledWarningBanner(compact = true)
                }
            }

            // Survive-Uninstall Backup System
            item {
                BackupSettingsCard(
                    backupState = state.backupState,
                    onExportBackup = onExportBackup,
                    onImportBackup = onImportBackup,
                    onViewLastRestoreReport = onViewLastRestoreReport
                )
            }

            // About & Changelog
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_about_changelog_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "About & Changelog",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Rooting Maestro v1.4b.1 (Build ${com.example.BuildConfig.VERSION_CODE})",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = "v1.4b.1 — Live Power, Voltage & Multi-Sensor Thermals",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "• Added shared Power & Thermal Telemetry helper (BatteryManager charging/plug/voltage/current/wattage with OEM µA/mA normalization + CPU/GPU thermal_zone scanning across Root, Shizuku, ADB, and HardwarePropertiesManager fallback).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "• Upgraded Benchmarks across Material 3, Award BIOS, and AMI Aptio with Live Power & Thermals plus min voltage (Vdroop) and peak CPU/GPU/Battery thermal delta tracking.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "• Upgraded the floating Game Booster HUD overlay with charging bolt indicator, compact CPU/GPU/Battery temperatures (hiding unavailable sensors), configurable top margin offset, and persisted drag position.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "v1.4b — Standalone ADB Client & ADB Terminal",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "• Added standalone libadb.so client engine (jniLibs packaging for arm64-v8a, armeabi-v7a, x86, x86_64) with private HOME, TMPDIR, and ADB_VENDOR_KEYS isolation and API 25–29 TCP/IP vs API 30+ Wireless Debugging routing.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "• Added dedicated ADB-only Terminal (3rd execution surface alongside Root Terminal & Shell card) with split-screen Pair & Connect bar, streaming stdout/stderr, and command normalization.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "• Added Game Booster ADB Mode (uid=2000) and clear UI separation between local ADB client and opt-in Secure Remote Host across Material 3, Award BIOS, and AMI Aptio.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "v1.4a — 2027 Development Update (Pre-release)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "• Added 10 read-only Secret Lab diagnostic tools: Storage Analyzer, App Compatibility Matrix, Battery & Thermal History recorders, Permission Change Monitor, Process Observer, Network Diagnostics Lab, Display Capability Inspector, Backup Integrity Verifier, and static Module Package Inspector.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "• Added built-in Remote Control supporting authorized USB/Wireless ADB and AES-256-GCM encrypted peer sessions with pairing code, fingerprint pinning, strict operation allowlist, explicit sensitive-op confirmation, disconnect/revoke, and audit log.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "• Available consistently across Material 3, Award BIOS, and AMI Aptio Setup Utility.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "v1.3.9.3",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "• Added Root Mode Game Booster Safeguard at Settings → Safeguard → Game Booster → Root Mode → Safeguard (enabled by default).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "• Enforced multi-cluster CPU/GPU safe frequency caps, thermal trip-point protection, critical system process guards, oom_score_adj validation, and app-switch auto-restore.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "• Added Totally Unrelated → Make it easier shortcut toggle synced to the same Safeguard preference.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "v1.3.9.2",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "• Game Booster now works without Root - No-Root Mode + Shizuku Mode + Root Mode",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "• Added read-only Live HUD overlay, auto-restoring DND/display locks, cache cleanup, and honest background apps helper.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "v1.3.9.1",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "• Full app audit fixes, Android CATEGORY_GAME detection, and Portrait + Landscape AMI Aptio BIOS layout.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Safety Notices Header
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Shield,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Safety & Risk Warnings",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            items(state.safetyNotices, key = { it.id }) { notice ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = notice.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            RiskBadge(risk = notice.severity)
                        }
                        Text(
                            text = notice.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Troubleshooting Header
            item {
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Build,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Troubleshooting & Recovery",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            items(state.troubleshootingItems, key = { it.id }) { item ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = item.symptom,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            RiskBadge(risk = item.severity)
                        }
                        Text(
                            text = "Likely cause: ${item.cause}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        item.fixSteps.forEachIndexed { idx, fix ->
                            Text(
                                text = "${idx + 1}. $fix",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(14.dp)) }
        }
    }
}
