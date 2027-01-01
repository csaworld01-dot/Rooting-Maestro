package com.example.ui.screens.material

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Monitor
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.MaterialTab
import com.example.data.model.RootStatusLevel
import com.example.data.model.ShellExecutionBackend
import com.example.data.model.TechnicianSection
import com.example.data.model.UiDesignMode
import com.example.data.model.UserRole
import com.example.data.model.VerifiedPrivilegeLevel
import com.example.ui.components.DesignModeSelectorRow
import com.example.ui.components.RiskBadge
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.MaestroUiState

@Composable
fun MaterialDashboardScreen(
    state: MaestroUiState,
    onSelectDesignMode: (UiDesignMode) -> Unit,
    onNavigateTab: (MaterialTab) -> Unit,
    onOpenStep: (String) -> Unit,
    onCopyText: (String, String) -> Unit,
    onRunShellCommand: (String) -> Unit = {},
    onSelectShellBackend: (ShellExecutionBackend) -> Unit = {},
    onToggleShellAsRoot: (Boolean) -> Unit = {},
    onClearShellHistory: () -> Unit = {},
    onVerifyShellSession: () -> Unit = {},
    onRunTerminalCommand: (String) -> Unit = {},
    onStopTerminalCommand: () -> Unit = {},
    onClearTerminal: () -> Unit = {},
    onResetTerminal: () -> Unit = {},
    onOpenTechnicianSection: (TechnicianSection) -> Unit = {},
    onOpenGameBooster: () -> Unit = {},
    adbTerminalCallbacks: AdbTerminalCallbacks? = null,
    modifier: Modifier = Modifier
) {
    var shellInput by rememberSaveable { mutableStateOf("") }
    var homeConsoleTab by rememberSaveable { mutableIntStateOf(0) }
    var beginnerShowAdvanced by rememberSaveable { mutableStateOf(false) }
    val isRooted = state.rootAccess.status == RootStatusLevel.GRANTED
    val showAdvancedTools = state.userRole != UserRole.BEGINNER || beginnerShowAdvanced

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        val isWide = maxWidth >= 600.dp
        val isSideBySideConsole = maxWidth >= 840.dp
        val isShortLandscape = maxHeight < 520.dp
        val maxContentWidth = if (isWide) 980.dp else 760.dp
        val toolkitCols = if (isWide) 4 else 2

        val heroBannerItem: @Composable () -> Unit = {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0D1117)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (isShortLandscape) 168.dp else 216.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_hero_rooting_1797786942070),
                        contentDescription = stringResource(id = R.string.hero_image_desc),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0xFF0D1117).copy(alpha = 0.25f),
                                        Color(0xFF0D1117).copy(alpha = 0.72f),
                                        Color(0xFF0D1117).copy(alpha = 0.96f)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(if (isShortLandscape) 14.dp else 18.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color(0xFF10B981).copy(alpha = 0.2f),
                            border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = "SYSTEMLESS EDITION · v1.4b.1",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = Color(0xFF6EE7B7),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(if (isShortLandscape) 4.dp else 6.dp)) {
                            Text(
                                text = "Master Systemless Rooting",
                                style = if (isShortLandscape) MaterialTheme.typography.headlineSmall
                                else MaterialTheme.typography.headlineLarge,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Patch boot/init_boot cleanly without ever altering /system. Step-by-step walkthrough & live readiness check.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFFCBD5E1),
                                maxLines = if (isShortLandscape) 1 else 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Button(
                                onClick = {
                                    val target = state.nextIncompleteStep?.id ?: state.steps.first().id
                                    onOpenStep(target)
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("start_guide_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (state.completedCount == 0) "Start 8-Step Guide"
                                    else if (state.completedCount == state.totalStepsCount) "Review Guide"
                                    else "Resume Step ${(state.nextIncompleteStep?.stepNumber ?: 1)}"
                                )
                            }
                        }
                    }
                }
            }
        }

        val shellCardItem: @Composable () -> Unit = {
            val priv = state.verifiedShellSession
            val privColor = when (priv.level) {
                VerifiedPrivilegeLevel.ROOT -> Color(0xFF10B981)
                VerifiedPrivilegeLevel.SHIZUKU -> MaterialTheme.colorScheme.primary
                VerifiedPrivilegeLevel.NON_ROOT -> MaterialTheme.colorScheme.secondary
                VerifiedPrivilegeLevel.UNVERIFIED -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = privColor.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, privColor.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth().testTag("home_shell_privilege_strip")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Verified Session: ${priv.displayBadge}",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = privColor
                            )
                            Text(
                                text = priv.note,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        TextButton(
                            onClick = onVerifyShellSession,
                            modifier = Modifier.testTag("home_shell_verify_uid_btn")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Verify active session UID", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Verify")
                        }
                    }
                }
                if (isSideBySideConsole) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            ShellRunnerCard(
                                input = shellInput,
                                onInputChange = { shellInput = it },
                                isRooted = isRooted,
                                shizukuReady = state.shizukuState.isReady,
                                shizukuUid = state.shizukuState.serverUid,
                                shellBackend = state.shellBackend,
                                runAsRoot = state.shellRunAsRoot,
                                running = state.shellRunning,
                                onSelectBackend = onSelectShellBackend,
                                onToggleAsRoot = onToggleShellAsRoot,
                                onRun = { cmd ->
                                    onRunShellCommand(cmd)
                                    shellInput = cmd
                                },
                                onClearHistory = onClearShellHistory,
                                hasHistory = state.shellHistory.isNotEmpty(),
                                tagPrefix = "home_",
                                modifier = Modifier.weight(1f)
                            )
                            TerminalCard(
                                terminalState = state.terminalState,
                                isRooted = isRooted,
                                shizukuReady = state.shizukuState.isReady,
                                shellBackend = state.shellBackend,
                                onSelectBackend = onSelectShellBackend,
                                onRunCommand = onRunTerminalCommand,
                                onStopCommand = onStopTerminalCommand,
                                onClear = onClearTerminal,
                                onReset = onResetTerminal,
                                onCopyText = onCopyText,
                                outputHeight = if (isShortLandscape) 200.dp else 260.dp,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (adbTerminalCallbacks != null) {
                            MaterialAdbTerminalCard(
                                adbState = state.adbTerminal,
                                callbacks = adbTerminalCallbacks,
                                outputHeight = if (isShortLandscape) 180.dp else 220.dp,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                } else {
                    val tabCount = if (adbTerminalCallbacks != null) 3 else 2
                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_console_switcher")
                    ) {
                        SegmentedButton(
                            selected = homeConsoleTab == 0,
                            onClick = { homeConsoleTab = 0 },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = tabCount),
                            modifier = Modifier.testTag("home_console_tab_shell")
                        ) {
                            Text("Shell", maxLines = 1)
                        }
                        SegmentedButton(
                            selected = homeConsoleTab == 1,
                            onClick = { homeConsoleTab = 1 },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = tabCount),
                            modifier = Modifier.testTag("home_console_tab_terminal")
                        ) {
                            Text("Terminal", maxLines = 1)
                        }
                        if (adbTerminalCallbacks != null) {
                            SegmentedButton(
                                selected = homeConsoleTab == 2,
                                onClick = { homeConsoleTab = 2 },
                                shape = SegmentedButtonDefaults.itemShape(index = 2, count = tabCount),
                                modifier = Modifier.testTag("home_console_tab_adb")
                            ) {
                                Text("ADB", maxLines = 1)
                            }
                        }
                    }
                    when {
                        homeConsoleTab == 0 -> {
                            ShellRunnerCard(
                                input = shellInput,
                                onInputChange = { shellInput = it },
                                isRooted = isRooted,
                                shizukuReady = state.shizukuState.isReady,
                                shizukuUid = state.shizukuState.serverUid,
                                shellBackend = state.shellBackend,
                                runAsRoot = state.shellRunAsRoot,
                                running = state.shellRunning,
                                onSelectBackend = onSelectShellBackend,
                                onToggleAsRoot = onToggleShellAsRoot,
                                onRun = { cmd ->
                                    onRunShellCommand(cmd)
                                    shellInput = cmd
                                },
                                onClearHistory = onClearShellHistory,
                                hasHistory = state.shellHistory.isNotEmpty(),
                                tagPrefix = "home_"
                            )
                        }
                        homeConsoleTab == 2 && adbTerminalCallbacks != null -> {
                            MaterialAdbTerminalCard(
                                adbState = state.adbTerminal,
                                callbacks = adbTerminalCallbacks,
                                outputHeight = if (isShortLandscape) 190.dp else 240.dp,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        else -> {
                            TerminalCard(
                                terminalState = state.terminalState,
                                isRooted = isRooted,
                                shizukuReady = state.shizukuState.isReady,
                                shellBackend = state.shellBackend,
                                onSelectBackend = onSelectShellBackend,
                                onRunCommand = onRunTerminalCommand,
                                onStopCommand = onStopTerminalCommand,
                                onClear = onClearTerminal,
                                onReset = onResetTerminal,
                                onCopyText = onCopyText,
                                outputHeight = if (isShortLandscape) 200.dp else 260.dp,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        val toolkitCardItem: @Composable () -> Unit = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Technician Toolkit",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (state.userRole == UserRole.TECHNICIAN) "PINNED · 17 TOOLS" else "17 Tools · RO",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                // Featured Unified Device Health Report card
                val reportSection = TechnicianSection.TECHNICIAN_REPORT
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { onOpenTechnicianSection(reportSection) }
                        .testTag("tech_tile_${reportSection.name.lowercase()}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Description,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Unified Device Health Report",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${reportSection.subtitle} · ${reportSection.privilegeLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "Open Unified Device Health Report",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Text(
                    text = "Hardware & Diagnostics",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
                val hardwareTools = listOf(
                    TechnicianSection.BATTERY_DIAGNOSTICS to Icons.Filled.BatteryFull,
                    TechnicianSection.CPU_GPU_MONITOR to Icons.Filled.Memory,
                    TechnicianSection.DISPLAY_DIAGNOSTICS to Icons.Filled.Monitor,
                    TechnicianSection.THERMAL_DIAGNOSTICS to Icons.Filled.Thermostat,
                    TechnicianSection.USB_PERIPHERALS to Icons.Filled.Usb,
                    TechnicianSection.SENSOR_DIAGNOSTICS to Icons.Filled.Sensors,
                    TechnicianSection.WIFI_DIAGNOSTICS to Icons.Filled.Wifi,
                    TechnicianSection.NETWORK_DIAGNOSTICS to Icons.Filled.NetworkCheck
                )
                hardwareTools.chunked(toolkitCols).forEach { rowTools ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        rowTools.forEach { (section, icon) ->
                            QuickTile(
                                title = section.shortTitle,
                                subtitle = section.privilegeLabel,
                                icon = icon,
                                accent = MaterialTheme.colorScheme.primary,
                                onClick = { onOpenTechnicianSection(section) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("tech_tile_${section.name.lowercase()}")
                            )
                        }
                        repeat(toolkitCols - rowTools.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }

                Text(
                    text = "System & Analysis",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
                val systemTools = listOf(
                    TechnicianSection.DEVICE_HEALTH to Icons.Filled.MonitorHeart,
                    TechnicianSection.BENCHMARKS to Icons.Filled.Speed,
                    TechnicianSection.SYSTEM_PROPERTIES to Icons.Filled.Tune,
                    TechnicianSection.PERMISSION_AUDITOR to Icons.Filled.Lock,
                    TechnicianSection.LOG_ANALYZER to Icons.Filled.BugReport,
                    TechnicianSection.STORAGE_ANALYZER to Icons.Filled.Storage,
                    TechnicianSection.APP_INSPECTOR to Icons.Filled.Apps,
                    TechnicianSection.COMPATIBILITY_CHECKER to Icons.Filled.VerifiedUser
                )
                systemTools.chunked(toolkitCols).forEach { rowTools ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        rowTools.forEach { (section, icon) ->
                            QuickTile(
                                title = section.shortTitle,
                                subtitle = section.privilegeLabel,
                                icon = icon,
                                accent = MaterialTheme.colorScheme.primary,
                                onClick = { onOpenTechnicianSection(section) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("tech_tile_${section.name.lowercase()}")
                            )
                        }
                        repeat(toolkitCols - rowTools.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = maxContentWidth),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (state.userRole == UserRole.TECHNICIAN) {
                // Technician mode: Toolkit front and center
                item { toolkitCardItem() }
                item { heroBannerItem() }
                item { shellCardItem() }
                if ((isSideBySideConsole || homeConsoleTab == 0) && state.shellHistory.isNotEmpty()) {
                    val recent = state.shellHistory.take(3)
                    items(count = recent.size, key = { "home_shell_${recent[it].id}" }) { idx ->
                        ShellHistoryCard(entry = recent[idx], onCopy = onCopyText)
                    }
                }
            } else {
                // Experienced & Beginner mode: Hero Banner first
                item { heroBannerItem() }
                if (state.userRole == UserRole.BEGINNER) {
                    item {
                        OutlinedButton(
                            onClick = { beginnerShowAdvanced = !beginnerShowAdvanced },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("beginner_toggle_advanced_tools")
                        ) {
                            Text(
                                if (beginnerShowAdvanced) "Hide Advanced Tools (Shell, Terminal & Technician Toolkit)"
                                else "Show Advanced Tools (Shell, Terminal & 17 Diagnostics)"
                            )
                        }
                    }
                }
                if (showAdvancedTools) {
                    item { shellCardItem() }
                    if ((isSideBySideConsole || homeConsoleTab == 0) && state.shellHistory.isNotEmpty()) {
                        val recent = state.shellHistory.take(3)
                        items(count = recent.size, key = { "home_shell_${recent[it].id}" }) { idx ->
                            ShellHistoryCard(entry = recent[idx], onCopy = onCopyText)
                        }
                    }
                    item { toolkitCardItem() }
                }
            }

            // Built-in Game Booster Quick Entry (v1.3.9 Stable)
            item {
                val activeBoost = state.gameBooster.activeSnapshot
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (activeBoost != null) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        else MaterialTheme.colorScheme.surfaceContainer
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (activeBoost != null) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { onOpenGameBooster() }
                        .testTag("home_game_booster_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SportsEsports,
                                contentDescription = "Open Built-in Game Booster",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Built-in Game Booster",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (activeBoost != null) {
                                    "ACTIVE: ${activeBoost.appLabel} (${activeBoost.profile.title}) • Auto-restore armed"
                                } else {
                                    "Per-game profiles, Thermal Guard (>45°C / >48°C) & auto-restore"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Honest SU Takeover Status Card (NO fake success)
            if (state.rootAccess.takeoverActive || state.rootAccess.magiskStillHandlingPrompts) {
                item {
                    val isTakenOver = state.rootAccess.takeoverActive
                    val accent = if (isTakenOver) Color(0xFF10B981) else Color(0xFFF59E0B)
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = accent.copy(alpha = 0.12f)
                        ),
                        border = BorderStroke(1.5.dp, accent.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { onNavigateTab(MaterialTab.SUPERUSER) }
                            .testTag("home_su_takeover_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(accent.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isTakenOver) Icons.Filled.Security else Icons.Filled.Warning,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isTakenOver) "Running Maestro-su"
                                    else "WARNING: Still on Magisk's Superuser",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = accent
                                )
                                Text(
                                    text = if (isTakenOver) "maestrod online • /sbin/su -> maestro-su • Tap to manage apps"
                                    else "Magisk is still handling root prompts. Tap to open Superuser & take over.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = "Open Superuser tab",
                                tint = accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            // Dual UI Design Switcher
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Interface Design",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Switch anytime",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    DesignModeSelectorRow(
                        currentMode = state.designMode,
                        onSelectMode = onSelectDesignMode
                    )
                }
            }

            // Progress Tracker Card
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(66.dp)) {
                            CircularProgressIndicator(
                                progress = { 1f },
                                strokeWidth = 7.dp,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxSize()
                            )
                            CircularProgressIndicator(
                                progress = { state.progressFraction },
                                strokeWidth = 7.dp,
                                strokeCap = StrokeCap.Round,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.fillMaxSize()
                            )
                            Text(
                                text = "${state.progressPercent}%",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Guide Checklist Progress",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${state.completedCount} of ${state.totalStepsCount} steps completed",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(2.dp))
                            LinearProgressIndicator(
                                progress = { state.progressFraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                        }
                    }
                }
            }

            // Live Device Readiness & Exact File Match Snapshot
            state.deviceReport?.let { report ->
                item {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .clickable { onNavigateTab(MaterialTab.FINDER) }
                            .testTag("home_device_card")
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
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primaryContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Memory,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = "${report.manufacturer} ${report.model}",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Life Saver Match · Android ${report.androidVersion} · ${report.primaryAbi}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = "Open Life Saver exact file finder",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SnapshotPill(
                                    label = "EXACT FILE NEEDED",
                                    value = state.exactMatch?.exactStockFileName ?: report.likelyTargetPartition,
                                    modifier = Modifier.weight(1.3f)
                                )
                                SnapshotPill(
                                    label = "KMI / ENGINE",
                                    value = state.exactMatch?.detectedKmi ?: state.selectedEngine.shortName,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // Quick Actions Grid
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        QuickTile(
                            title = "Root Manager",
                            subtitle = when {
                                state.rootAccess.takeoverActive -> "Maestro-su"
                                state.rootAccess.magiskStillHandlingPrompts -> "Magisk active!"
                                state.rootAccess.status == com.example.data.model.RootStatusLevel.GRANTED -> "uid=0 ready"
                                state.rootAccess.status == com.example.data.model.RootStatusLevel.DENIED_OR_UNAVAILABLE -> "su denied"
                                state.rootAccess.status == com.example.data.model.RootStatusLevel.NOT_ROOTED -> "No su found"
                                else -> "su & modules"
                            },
                            icon = Icons.Filled.AdminPanelSettings,
                            accent = MaterialTheme.colorScheme.primary,
                            onClick = { onNavigateTab(MaterialTab.ROOT) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_root_manager_tile")
                        )
                        QuickTile(
                            title = "Module Store",
                            subtitle = "Direct .zip web",
                            icon = Icons.Filled.Store,
                            accent = Color(0xFF10B981),
                            onClick = { onNavigateTab(MaterialTab.MODULES) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_module_store_tile")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        QuickTile(
                            title = "Unnecessary Lab",
                            subtitle = "Test features",
                            icon = Icons.Filled.Terminal,
                            accent = MaterialTheme.colorScheme.secondary,
                            onClick = { onNavigateTab(MaterialTab.LAB) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_commands_tile")
                        )
                        QuickTile(
                            title = "Safety & Rescue",
                            subtitle = "Bootloop fixes",
                            icon = Icons.Filled.Shield,
                            accent = MaterialTheme.colorScheme.tertiary,
                            onClick = { onNavigateTab(MaterialTab.HELP) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_help_tile")
                        )
                    }
                }
            }

            // Next Steps Preview
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Systemless Roadmap",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    TextButton(onClick = { onNavigateTab(MaterialTab.GUIDE) }) {
                        Text("View All")
                    }
                }
            }

            items(count = 3) { index ->
                val step = state.steps[index]
                val done = step.id in state.completedStepIds
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onOpenStep(step.id) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (done) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceVariant
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (done) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = "Step completed",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            } else {
                                Text(
                                    text = "0${step.stepNumber}",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = step.shortTitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${step.phase.label} · ~${step.estimatedMinutes} min",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        RiskBadge(risk = step.risk)
                    }
                }
            }

            // Educational Disclaimer
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(id = R.string.disclaimer_banner),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            // CSPRNG Entropy Radar (graduated from Lab)
            item {
                EntropyRadarLabCard(onCopyText = onCopyText)
            }

            // v1.3.8a: Live SoC Clock & Thermal Pulse
            item {
                MaterialCpuThermalCard()
            }

            // About Rooting Maestro (Material 3 Home only)
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("about_rooting_maestro_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Shield,
                                    contentDescription = stringResource(id = R.string.about_rooting_maestro_title),
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(id = R.string.about_rooting_maestro_title),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(id = R.string.about_rooting_maestro_subtitle),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        Text(
                            text = stringResource(id = R.string.about_rooting_maestro_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AboutFeatureTag(
                                text = "8-Step Guide",
                                modifier = Modifier.weight(1f)
                            )
                            AboutFeatureTag(
                                text = "Life Saver",
                                modifier = Modifier.weight(1f)
                            )
                            AboutFeatureTag(
                                text = "Dual UI",
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(id = R.string.about_rooting_maestro_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun AboutFeatureTag(
    text: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Medium
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SnapshotPill(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun QuickTile(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
