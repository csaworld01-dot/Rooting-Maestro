package com.example.ui.screens.material

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.BuildCircle
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BootImageInspectionResult
import com.example.data.model.ExactFlashMatch
import com.example.data.model.ImageAnalysisState
import com.example.data.model.LifeSaverSection
import com.example.data.model.PartitionBackupEntry
import com.example.data.model.PartitionBlockEntry
import com.example.data.model.ReadinessStatus
import com.example.data.model.RootEngine
import com.example.data.model.SuPolicyDecision
import com.example.ui.components.StatusChip
import com.example.ui.components.TerminalCommandBox
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RiskCriticalColor
import com.example.ui.theme.RiskHighColor
import com.example.ui.theme.RiskLowColor
import com.example.ui.theme.RiskModerateColor
import com.example.ui.viewmodel.MaestroUiState
import java.util.Locale

@Composable
fun MaterialFinderScreen(
    state: MaestroUiState,
    onSelectSection: (LifeSaverSection) -> Unit,
    onSelectEngine: (RootEngine) -> Unit,
    onSearchLineageWeb: () -> Unit,
    onSearchTwrpWeb: () -> Unit,
    onPickImageFile: () -> Unit,
    onClearInspection: () -> Unit,
    onRefreshDevice: () -> Unit,
    onCopyCommand: (String, String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onCheckRoot: () -> Unit,
    onScanVault: () -> Unit,
    onDumpPartition: (PartitionBlockEntry) -> Unit,
    onDumpRecommended: () -> Unit,
    onVerifyBackup: (PartitionBackupEntry) -> Unit,
    onDeleteBackup: (PartitionBackupEntry) -> Unit,
    onInstallBootloopStopper: (com.example.data.repository.BootloopStopperConfig) -> Unit = {},
    onInspectBootloopStopper: () -> Unit = {},
    onResetBootloopStopper: () -> Unit = {},
    onUninstallBootloopStopper: () -> Unit = {},
    onOpenFastbootGuide: () -> Unit = {},
    onSetApiCapOverride: (Int) -> Unit = {},
    onRevokeSuPolicy: (Int, SuPolicyDecision, Boolean, String) -> Unit = { _, _, _, _ -> },
    onRefreshShizuku: () -> Unit = {},
    onRequestShizuku: () -> Unit = {},
    onUpdateFileManagerTabs: ((com.example.data.repository.FileManagerTabsState) -> com.example.data.repository.FileManagerTabsState) -> Unit = {},
    onMarkEncryptionWarningSeen: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val match = state.exactMatch
    val report = state.deviceReport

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
            // Two-Feature Life Saver Menu Header / Switcher
            if (state.lifeSaverSection == LifeSaverSection.MENU) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Life Saver Menu",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Pick a finder or rescue tool matched to ${report?.manufacturer ?: "your"} ${report?.model ?: "device"} (${report?.deviceCode ?: "codename"})",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Feature 1: Exact LineageOS Finder (Web)
                item {
                    LifeSaverMenuCard(
                        badge = "FEATURE 1 • LINEAGEOS (WEB)",
                        title = "LineageOS Finder",
                        subtitle = "Queries the official LineageOS API for your codename (${report?.deviceCode ?: "device"}) & OS version to find the exact .zip build, matching boot/init_boot image, SHA-256, and install commands.",
                        pillText = "download.lineageos.org/devices/${report?.deviceCode?.lowercase() ?: "device"}",
                        icon = Icons.Filled.AutoFixHigh,
                        accent = MaterialTheme.colorScheme.primary,
                        onClick = { onSelectSection(LifeSaverSection.LINEAGE_FINDER) },
                        modifier = Modifier.testTag("lifesaver_card_lineage")
                    )
                }

                // Feature 2: TWRP Recovery Finder (Web)
                item {
                    LifeSaverMenuCard(
                        badge = "FEATURE 2 • TEAM WIN (WEB)",
                        title = "TWRP Recovery Finder",
                        subtitle = "Checks dl.twrp.me live for your device codename (${report?.deviceCode ?: "device"}), parses official .img/.zip builds, generates exact install commands & XDA Web search.",
                        pillText = "dl.twrp.me/${report?.deviceCode?.lowercase() ?: "device"}",
                        icon = Icons.Filled.BuildCircle,
                        accent = MaterialTheme.colorScheme.secondary,
                        onClick = { onSelectSection(LifeSaverSection.TWRP_FINDER) },
                        modifier = Modifier.testTag("lifesaver_card_twrp")
                    )
                }

                // Feature 3: Bootloop & Unbrick Rescue Kit (Live getprop + Fastboot Builder)
                item {
                    LifeSaverMenuCard(
                        badge = "FEATURE 3 • UNBRICK KIT (LOCAL)",
                        title = "Bootloop & Unbrick Rescue",
                        subtitle = "Reads live A/B slot, dynamic partition & AVB state via getprop, builds copyable Fastboot/ADB rescue commands, tracks a pre-flash safety checklist & links OEM stock firmware.",
                        pillText = "getprop • fastboot set_active • stock restore",
                        icon = Icons.Filled.HealthAndSafety,
                        accent = MaterialTheme.colorScheme.tertiary,
                        onClick = { onSelectSection(LifeSaverSection.RESCUE_KIT) },
                        modifier = Modifier.testTag("lifesaver_card_rescue")
                    )
                }

                // Feature 4: Stock Partition Dumper & Vault (Live Root Backup + SHA-256)
                item {
                    LifeSaverMenuCard(
                        badge = "FEATURE 4 • PARTITION VAULT (ROOT)",
                        title = "Stock Partition Dumper & Vault",
                        subtitle = "Dumps active boot/init_boot, recovery, vbmeta & dtbo from /dev/block/by-name/ to Android/media/com.aistudio.rootingmaestro.xkmvqp/backups/ with size & SHA-256 verification.",
                        pillText = "/dev/block/by-name → Android/media/com.aistudio.rootingmaestro.xkmvqp/backups",
                        icon = Icons.Filled.Save,
                        accent = Color(0xFF10B981),
                        onClick = { onSelectSection(LifeSaverSection.PARTITION_VAULT) },
                        modifier = Modifier.testTag("lifesaver_card_vault")
                    )
                }

                // Feature 5: Pre-Flash Boot & Partition Health Check (Read-Only)
                item {
                    LifeSaverMenuCard(
                        badge = "FEATURE 5 • SAFETY GATE (READ-ONLY)",
                        title = "Pre-Flash Health Check",
                        subtitle = "Audits active A/B slot, Virtual A/B, dynamic super, Verified Boot lock state, dm-verity, KMI, battery & free /data storage before you flash anything.",
                        pillText = "getprop • battery • StatFs • zero su",
                        icon = Icons.Filled.FactCheck,
                        accent = Color(0xFF38BDF8),
                        onClick = { onSelectSection(LifeSaverSection.PRE_FLASH_HEALTH) },
                        modifier = Modifier.testTag("lifesaver_card_health")
                    )
                }

                // Feature 6: Emergency Safe-Mode & Module Rescue Kit
                item {
                    LifeSaverMenuCard(
                        badge = "FEATURE 6 • EMERGENCY KIT (LOCAL)",
                        title = "Safe-Mode & Rescue Script Kit",
                        subtitle = "Generates tailored ADB/Fastboot recovery commands, a copyable emergency .sh module-disable script, and OEM-matched hardware key combos for your device.",
                        pillText = "magisk --remove-modules • OEM key combos",
                        icon = Icons.Filled.MedicalServices,
                        accent = Color(0xFFF97316),
                        onClick = { onSelectSection(LifeSaverSection.EMERGENCY_KIT) },
                        modifier = Modifier.testTag("lifesaver_card_safemode")
                    )
                }

                // Feature 7: 3-Stage Custom Bootloop Stopper (4 / 8 / 12 -> FASTBOOT)
                item {
                    LifeSaverMenuCard(
                        badge = "FEATURE 7 • BOOTLOOP STOPPER (4/8/12)",
                        title = "3-Stage Bootloop Stopper",
                        subtitle = "4 loops disable all modules, 4 more disable all modifications, and 4 more auto-reboot into FASTBOOT mode. Includes healthy-boot reset hook & simulation test.",
                        pillText = "post-fs-data.d • service.d • auto FASTBOOT",
                        icon = Icons.Filled.Security,
                        accent = Color(0xFFEF4444),
                        onClick = { onSelectSection(LifeSaverSection.BOOTLOOP_STOPPER) },
                        modifier = Modifier.testTag("lifesaver_card_stopper")
                    )
                }

                // Feature 8: Live Kernel & SELinux Inspector
                item {
                    LifeSaverMenuCard(
                        badge = "FEATURE 8 • KERNEL & SELINUX",
                        title = "Live Kernel & SELinux Inspector",
                        subtitle = "Shows live SELinux status, uname -a, AVB/dm-verity state, key ro.build props, and a root toggle for temporary setenforce 0 / 1.",
                        pillText = "getenforce • uname -a • setenforce 0/1",
                        icon = Icons.Filled.Memory,
                        accent = Color(0xFF14B8A6),
                        onClick = { onSelectSection(LifeSaverSection.KERNEL_INSPECTOR) },
                        modifier = Modifier.testTag("lifesaver_card_kernel")
                    )
                }

                // Feature 9: Rooted Debloater & Frozen App Manager
                item {
                    LifeSaverMenuCard(
                        badge = "FEATURE 9 • DEBLOATER (ROOT)",
                        title = "Rooted Debloater & Frozen Manager",
                        subtitle = "Browse system & OEM bloatware packages, freeze (pm disable-user) or uninstall for user 0, and restore anytime from the Frozen / Removed tab.",
                        pillText = "pm disable-user • uninstall • install-existing",
                        icon = Icons.Filled.BuildCircle,
                        accent = Color(0xFF8B5CF6),
                        onClick = { onSelectSection(LifeSaverSection.DEBLOATER) },
                        modifier = Modifier.testTag("lifesaver_card_debloater")
                    )
                }

                // Feature 10: System Prop & build.prop Tweaker
                item {
                    LifeSaverMenuCard(
                        badge = "FEATURE 10 • PROPS (AUTO-BACKUP)",
                        title = "System Prop & build.prop Tweaker",
                        subtitle = "Search live getprop entries and safely override props systemlessly via resetprop/service.d with automatic backup saved before every edit.",
                        pillText = "getprop • resetprop • auto-backup .bak",
                        icon = Icons.Filled.Tune,
                        accent = Color(0xFF06B6D4),
                        onClick = { onSelectSection(LifeSaverSection.PROP_TWEAKER) },
                        modifier = Modifier.testTag("lifesaver_card_props")
                    )
                }

                // Feature 11: Live logcat & dmesg Kernel Log Viewer
                item {
                    LifeSaverMenuCard(
                        badge = "FEATURE 11 • LOGS (LIVE)",
                        title = "Live logcat & dmesg Viewer",
                        subtitle = "Real-time terminal log viewer with All, Errors Only, and Maestro/Root filters, Pause/Resume, Clear, and .txt export.",
                        pillText = "logcat • dmesg → Android/media/com.aistudio.rootingmaestro.xkmvqp/logs",
                        icon = Icons.Filled.Terminal,
                        accent = Color(0xFF22C55E),
                        onClick = { onSelectSection(LifeSaverSection.LOG_VIEWER) },
                        modifier = Modifier.testTag("lifesaver_card_logs")
                    )
                }

                // Feature 12: Root & su Binary Conflict Doctor
                item {
                    LifeSaverMenuCard(
                        badge = "FEATURE 12 • SU DOCTOR",
                        title = "Root & su Binary Conflict Doctor",
                        subtitle = "Scans /system/bin, /system/xbin, /sbin, /su/bin, /data/adb/* for maestro-su, Magisk, KernelSU, and APatch binaries, \$PATH priority, and daemon health.",
                        pillText = "PATH priority • permissions • daemon check",
                        icon = Icons.Filled.VerifiedUser,
                        accent = Color(0xFFF59E0B),
                        onClick = { onSelectSection(LifeSaverSection.SU_CONFLICT_DOCTOR) },
                        modifier = Modifier.testTag("lifesaver_card_su_doctor")
                    )
                }

                // Feature 13: Android API Compatibility Engine
                item {
                    LifeSaverMenuCard(
                        badge = "FEATURE 13 • v1.3.9.2 API ENGINE",
                        title = "Android API Compatibility Engine",
                        subtitle = "Detects Android ${state.apiCompatProfile.deviceRelease} (SDK ${state.apiCompatProfile.deviceSdk}) and caps runtime API calls (currently ${state.apiCompatProfile.activeLabel}).",
                        pillText = "Notifications • Shell • Storage • PackageManager",
                        icon = Icons.Filled.Tune,
                        accent = Color(0xFF10B981),
                        onClick = { onSelectSection(LifeSaverSection.API_COMPAT) },
                        modifier = Modifier.testTag("lifesaver_card_api_compat")
                    )
                }

                // Feature 14: System Snapshot & Health Diff
                item {
                    LifeSaverMenuCard(
                        badge = "FEATURE 14 • v1.3.9.2 SNAPSHOT",
                        title = "System Snapshot & Health Diff",
                        subtitle = "Save JSON baselines of OS, API cap, SELinux, kernel, slot, modules & su binaries. Diff any saved snapshot against your live device.",
                        pillText = "Save baseline • Diff vs live • Export JSON",
                        icon = Icons.Filled.Save,
                        accent = MaterialTheme.colorScheme.primary,
                        onClick = { onSelectSection(LifeSaverSection.SYSTEM_SNAPSHOT) },
                        modifier = Modifier.testTag("lifesaver_card_snapshot")
                    )
                }

                // Feature 15: Root App & Permission Auditor
                item {
                    LifeSaverMenuCard(
                        badge = "FEATURE 15 • v1.3.9.2 AUDIT",
                        title = "Root App & Permission Auditor",
                        subtitle = "Scans user-installed apps using the active API cap for sensitive permissions, debuggable builds, sideloaded APKs & root grants.",
                        pillText = "Risk score • Filter • One-tap revoke SU",
                        icon = Icons.Filled.Security,
                        accent = Color(0xFFEF4444),
                        onClick = { onSelectSection(LifeSaverSection.APP_AUDITOR) },
                        modifier = Modifier.testTag("lifesaver_card_app_auditor")
                    )
                }

                // Feature 16: Built-in File Manager (Local / Shizuku / Root)
                item {
                    LifeSaverMenuCard(
                        badge = "FEATURE 16 • LOCAL / SHIZUKU / ROOT",
                        title = "Built-in File Manager",
                        subtitle = "Browse, search, view & edit text files, copy/move/rename/delete, chmod, and verify SHA-256 using Root, Shizuku (non-rooted ADB), or Local storage.",
                        pillText = "Auto • Local • Shizuku • Root • Text Editor",
                        icon = Icons.Filled.Folder,
                        accent = MaterialTheme.colorScheme.primary,
                        onClick = { onSelectSection(LifeSaverSection.FILE_MANAGER) },
                        modifier = Modifier.testTag("lifesaver_card_file_manager")
                    )
                }

                // Compact live device specs summary right beneath the 2-option menu
                if (report != null) {
                    item {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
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
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Filled.Memory,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "Active Device Profile",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    IconButton(
                                        onClick = onRefreshDevice,
                                        modifier = Modifier.testTag("finder_refresh_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Refresh,
                                            contentDescription = "Refresh device profile",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "${report.manufacturer} ${report.model}  •  ${report.deviceCode}\n" +
                                        "Android ${report.androidVersion} (API ${report.sdkInt})  •  Patch ${report.securityPatch}\n" +
                                        "Kernel: ${report.kernelVersion}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            } else {
                // Sub-view Navigation Bar (Scrollable Menu + 6 Life Saver tools)
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            onClick = { onSelectSection(LifeSaverSection.MENU) },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.testTag("lifesaver_back_to_menu")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back to Life Saver menu",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Menu",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        listOf(
                            LifeSaverSection.LINEAGE_FINDER,
                            LifeSaverSection.TWRP_FINDER,
                            LifeSaverSection.RESCUE_KIT,
                            LifeSaverSection.PARTITION_VAULT,
                            LifeSaverSection.PRE_FLASH_HEALTH,
                            LifeSaverSection.EMERGENCY_KIT,
                            LifeSaverSection.BOOTLOOP_STOPPER,
                            LifeSaverSection.KERNEL_INSPECTOR,
                            LifeSaverSection.DEBLOATER,
                            LifeSaverSection.PROP_TWEAKER,
                            LifeSaverSection.LOG_VIEWER,
                            LifeSaverSection.SU_CONFLICT_DOCTOR,
                            LifeSaverSection.API_COMPAT,
                            LifeSaverSection.SYSTEM_SNAPSHOT,
                            LifeSaverSection.APP_AUDITOR,
                            LifeSaverSection.FILE_MANAGER
                        ).forEach { sec ->
                            val selected = state.lifeSaverSection == sec
                            Surface(
                                onClick = { onSelectSection(sec) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier.testTag("lifesaver_switch_${sec.name.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 14.dp, horizontal = 12.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = sec.label,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                if (state.lifeSaverSection == LifeSaverSection.LINEAGE_FINDER) {
                    // Feature 1: Exact LineageOS Finder (Live Official API v2 + Brick-Guard)
                    item {
                        MaterialLineageFinderSection(
                            codename = report?.deviceCode ?: "unknown",
                            deviceName = "${report?.manufacturer ?: "Android"} ${report?.model ?: "Device"}",
                            androidVersion = report?.androidVersion ?: "?",
                            lineageState = state.lineageWebLookup,
                            onSearchLineage = onSearchLineageWeb,
                            onCopyCommand = onCopyCommand,
                            onOpenUrl = onOpenUrl
                        )
                    }

                    item {
                        ImageVerifierCard(
                            analysisState = state.imageAnalysisState,
                            expectedPartition = match?.exactTargetPartition ?: "init_boot",
                            onPickImage = onPickImageFile,
                            onClear = onClearInspection,
                            onCopyHash = { hash -> onCopyCommand(hash, "SHA-256") }
                        )
                    }

                    if (report != null) {
                        item {
                            Card(
                                shape = RoundedCornerShape(20.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "Detected Device Specs (Read-Only)",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    report.specs.forEachIndexed { idx, spec ->
                                        if (idx > 0) {
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = spec.label,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    text = spec.value,
                                                    style = MaterialTheme.typography.bodyMedium.copy(
                                                        fontFamily = JetBrainsMonoFontFamily,
                                                        fontWeight = FontWeight.SemiBold
                                                    ),
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                            StatusChip(status = spec.status)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    items(state.partitions, key = { it.name }) { part ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(
                                1.dp,
                                if (part.modifiedBySystemless) MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                                else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "/${part.name}",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = part.era,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (part.modifiedBySystemless) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = if (part.modifiedBySystemless) "TARGET" else "UNTOUCHED",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = if (part.modifiedBySystemless) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                } else if (state.lifeSaverSection == LifeSaverSection.TWRP_FINDER) {
                    // Feature 2: TWRP Recovery Finder (Live Web)
                    item {
                        MaterialTwrpFinderSection(
                            codename = report?.deviceCode ?: "unknown",
                            deviceName = "${report?.manufacturer ?: "Android"} ${report?.model ?: "Device"}",
                            androidVersion = report?.androidVersion ?: "?",
                            twrpState = state.twrpWebLookup,
                            onSearchTwrp = onSearchTwrpWeb,
                            onCopyCommand = onCopyCommand,
                            onOpenUrl = onOpenUrl
                        )
                    }
                } else if (state.lifeSaverSection == LifeSaverSection.RESCUE_KIT) {
                    // Feature 3: Bootloop & Unbrick Rescue Kit (Local getprop + Fastboot Builder)
                    item {
                        MaterialRescueKitSection(
                            report = report,
                            onCopyCommand = onCopyCommand,
                            onOpenUrl = onOpenUrl
                        )
                    }
                } else if (state.lifeSaverSection == LifeSaverSection.PARTITION_VAULT) {
                    // Feature 4: Stock Partition Dumper & Vault (Root Backup + SHA-256)
                    item {
                        MaterialPartitionVaultSection(
                            state = state,
                            onCheckRoot = onCheckRoot,
                            onScanVault = onScanVault,
                            onDumpPartition = onDumpPartition,
                            onDumpRecommended = onDumpRecommended,
                            onVerifyBackup = onVerifyBackup,
                            onDeleteBackup = onDeleteBackup,
                            onCopyCommand = onCopyCommand
                        )
                    }
                } else if (state.lifeSaverSection == LifeSaverSection.PRE_FLASH_HEALTH) {
                    // Feature 5: Pre-Flash Health Check (Read-Only)
                    item {
                        MaterialPreFlashHealthSection(
                            onCopyCommand = onCopyCommand
                        )
                    }
                } else if (state.lifeSaverSection == LifeSaverSection.EMERGENCY_KIT) {
                    // Feature 6: Emergency Safe-Mode & Rescue Script Kit
                    item {
                        MaterialEmergencyKitSection(
                            report = report,
                            activeSlotSuffix = state.partitionVaultState.activeSlot,
                            onCopyCommand = onCopyCommand
                        )
                    }
                } else if (state.lifeSaverSection == LifeSaverSection.BOOTLOOP_STOPPER) {
                    // Feature 7: 3-Stage Custom Bootloop Stopper
                    item {
                        MaterialBootloopStopperSection(
                            state = state,
                            onInstallHooks = onInstallBootloopStopper,
                            onInspectStatus = onInspectBootloopStopper,
                            onResetCounter = onResetBootloopStopper,
                            onUninstallHooks = onUninstallBootloopStopper,
                            onOpenFastbootGuide = onOpenFastbootGuide,
                            onCopyCommand = onCopyCommand
                        )
                    }
                } else if (state.lifeSaverSection == LifeSaverSection.KERNEL_INSPECTOR) {
                    item {
                        MaterialKernelInspectorSection(
                            state = state,
                            onCheckRoot = onCheckRoot,
                            onCopyText = onCopyCommand
                        )
                    }
                } else if (state.lifeSaverSection == LifeSaverSection.DEBLOATER) {
                    item {
                        MaterialDebloaterSection(
                            state = state,
                            onCheckRoot = onCheckRoot
                        )
                    }
                } else if (state.lifeSaverSection == LifeSaverSection.PROP_TWEAKER) {
                    item {
                        MaterialPropTweakerSection(
                            state = state,
                            onCheckRoot = onCheckRoot,
                            onCopyText = onCopyCommand
                        )
                    }
                } else if (state.lifeSaverSection == LifeSaverSection.LOG_VIEWER) {
                    item {
                        MaterialLogViewerSection(state = state)
                    }
                } else if (state.lifeSaverSection == LifeSaverSection.SU_CONFLICT_DOCTOR) {
                    item {
                        MaterialSuConflictDoctorSection(
                            state = state,
                            onCopyText = onCopyCommand
                        )
                    }
                } else if (state.lifeSaverSection == LifeSaverSection.API_COMPAT) {
                    item {
                        MaterialApiCompatSection(
                            state = state,
                            onSetApiCapOverride = onSetApiCapOverride
                        )
                    }
                } else if (state.lifeSaverSection == LifeSaverSection.SYSTEM_SNAPSHOT) {
                    item {
                        MaterialSystemSnapshotSection(
                            state = state,
                            onCopyText = onCopyCommand
                        )
                    }
                } else if (state.lifeSaverSection == LifeSaverSection.FILE_MANAGER) {
                    item {
                        MaterialFileManagerSection(
                            state = state,
                            onRefreshShizuku = onRefreshShizuku,
                            onRequestShizuku = onRequestShizuku,
                            onCopyText = onCopyCommand,
                            onUpdateTabs = onUpdateFileManagerTabs,
                            onMarkEncryptionWarningSeen = onMarkEncryptionWarningSeen
                        )
                    }
                } else {
                    item {
                        MaterialAppAuditorSection(
                            state = state,
                            onCopyText = onCopyCommand,
                            onRevokeSu = onRevokeSuPolicy
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(14.dp)) }
        }
    }
}

@Composable
private fun LifeSaverMenuCard(
    badge: String,
    title: String,
    subtitle: String,
    pillText: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.5.dp, accent.copy(alpha = 0.5f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = accent
                        )
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Open $title",
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFF0A0F14),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Language,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = pillText,
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = Color(0xFFE2E8F0),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun ExactMatchCard(
    match: ExactFlashMatch,
    onCopyCommand: (String, String) -> Unit,
    onOpenUrl: (String) -> Unit
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = match.confidenceLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = match.oemFamily,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF0A0F14),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "EXACT FILE NEEDED TO PATCH (${match.engine.displayName.uppercase()})",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF94A3B8)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = match.exactStockFileName,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = Color(0xFF6EE7B7),
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { onCopyCommand(match.exactStockFileName, "Stock filename") },
                            modifier = Modifier.testTag("copy_exact_filename")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentCopy,
                                contentDescription = "Copy exact filename",
                                tint = Color(0xFF6EE7B7),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Text(
                        text = "Partition: /${match.exactTargetPartition}  •  KMI: ${match.detectedKmi ?: "Verify via uname -r"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF67E8F9)
                    )
                    Text(
                        text = "Package: ${match.exactFirmwarePattern}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = Color(0xFFCBD5E1)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MatchMetaCell("CODENAME", match.codename, Modifier.weight(1f))
                MatchMetaCell("BUILD ID", match.exactBuildId, Modifier.weight(1.3f))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MatchMetaCell("METHOD", match.flashMethod, Modifier.weight(1f))
                MatchMetaCell("PATCH", match.securityPatch, Modifier.weight(1f))
            }

            Text(
                text = match.matchReason,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            TerminalCommandBox(
                command = match.flashCommand,
                label = "FLASH COMMAND (${match.engine.shortName.uppercase()})",
                onCopy = { onCopyCommand(match.flashCommand, "Flash command") }
            )
            TerminalCommandBox(
                command = match.rescueCommand,
                label = "LIFE SAVER RESCUE (BOOTLOOP RESTORE)",
                note = "Keep your unmodified ${match.exactStockFileName} safe on PC.",
                onCopy = { onCopyCommand(match.rescueCommand, "Rescue command") }
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                match.lifeSaverTips.forEachIndexed { idx, tip ->
                    Text(
                        text = "${idx + 1}. $tip",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text(
                text = "Verified Official Sources",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                match.officialLinks.forEach { link ->
                    Surface(
                        onClick = { onOpenUrl(link.url) },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("open_official_link")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = link.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = link.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = "Open ${link.title}",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ImageVerifierCard(
    analysisState: ImageAnalysisState,
    expectedPartition: String,
    onPickImage: () -> Unit,
    onClear: () -> Unit,
    onCopyHash: (String) -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Security,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Brick-Guard Image Verifier",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Inspect real ANDROID! boot header & SHA-256 before flashing",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            when (analysisState) {
                is ImageAnalysisState.Idle -> {
                    Button(
                        onClick = onPickImage,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pick_boot_image_button")
                    ) {
                        Icon(Icons.Filled.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Inspect $expectedPartition.img / Archive")
                    }
                }
                is ImageAnalysisState.Analyzing -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "Reading header & computing SHA-256...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                is ImageAnalysisState.Error -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Error, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.width(8.dp))
                            Text(analysisState.message, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    OutlinedButton(onClick = onPickImage, modifier = Modifier.fillMaxWidth()) {
                        Text("Try Another File")
                    }
                }
                is ImageAnalysisState.Success -> {
                    VerificationResultPanel(
                        result = analysisState.result,
                        onCopyHash = onCopyHash,
                        onPickAnother = onPickImage,
                        onClear = onClear
                    )
                }
            }
        }
    }
}

@Composable
private fun VerificationResultPanel(
    result: BootImageInspectionResult,
    onCopyHash: (String) -> Unit,
    onPickAnother: () -> Unit,
    onClear: () -> Unit
) {
    val accent = when (result.verdictLevel) {
        ReadinessStatus.OK -> RiskLowColor
        ReadinessStatus.INFO -> RiskModerateColor
        ReadinessStatus.WARN -> RiskHighColor
        ReadinessStatus.DETECTED -> RiskCriticalColor
    }
    val icon = when (result.verdictLevel) {
        ReadinessStatus.OK -> Icons.Filled.VerifiedUser
        ReadinessStatus.INFO -> Icons.Filled.CheckCircle
        ReadinessStatus.WARN -> Icons.Filled.Warning
        ReadinessStatus.DETECTED -> Icons.Filled.Error
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = accent.copy(alpha = 0.14f),
            border = BorderStroke(1.5.dp, accent.copy(alpha = 0.55f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(icon, contentDescription = result.verdictTitle, tint = accent, modifier = Modifier.size(22.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = result.verdictTitle,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = accent
                    )
                    Text(
                        text = result.verdictDetail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(onClick = onClear) {
                    Icon(Icons.Filled.Close, contentDescription = "Clear verification", modifier = Modifier.size(18.dp))
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFF0A0F14),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = "FILE: ${result.fileName}",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "TYPE: ${result.detectedType}  (${String.format(Locale.US, "%.2f MB", result.fileSizeBytes / (1024.0 * 1024.0))})",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = Color(0xFF67E8F9)
                )
                if (result.headerVersion != null) {
                    Text(
                        text = "HDR v${result.headerVersion}  •  OS: ${result.embeddedOsVersion ?: "n/a"}  •  PATCH: ${result.embeddedPatchLevel ?: "n/a"}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = Color(0xFFCBD5E1)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onCopyHash(result.sha256Hex) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "SHA-256: ${result.sha256Hex.take(18)}…${result.sha256Hex.takeLast(8)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = Color(0xFF6EE7B7),
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = "Copy SHA-256 hash",
                        tint = Color(0xFF6EE7B7),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        OutlinedButton(onClick = onPickAnother, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Inspect Another Image")
        }
    }
}

@Composable
private fun MatchMetaCell(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.SemiBold
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
