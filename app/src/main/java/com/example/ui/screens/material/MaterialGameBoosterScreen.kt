package com.example.ui.screens.material

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BoostLogEntry
import com.example.data.model.GameBoostCategory
import com.example.data.model.GameBoostMethod
import com.example.data.model.GameBoostProfile
import com.example.data.model.GameProfileConfig
import com.example.data.model.InstalledBoostApp
import com.example.data.model.RootStatusLevel
import com.example.data.model.ThermalGuardDecision
import com.example.data.repository.GameBoosterEngine
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.MaestroUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MaterialGameBoosterScreen(
    state: MaestroUiState,
    onRefreshApps: () -> Unit,
    onRefreshTemp: () -> Unit,
    onSaveProfile: (GameProfileConfig) -> Unit,
    onBoostAndLaunch: (InstalledBoostApp) -> Unit,
    onLaunchOnly: (InstalledBoostApp) -> Unit = onBoostAndLaunch,
    onUndoAllBoosts: () -> Unit,
    onClearLogs: () -> Unit,
    onUpdateSettings: (com.example.data.model.GameBoosterSettings) -> Unit = {},
    onRequestPermission: (String) -> Unit = {},
    onInstallShizuku: () -> Unit = {},
    onClearCache: () -> Unit = {},
    onOpenAppInfo: (String) -> Unit = {},
    onStopHud: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val gb = state.gameBooster
    val isRooted = state.rootAccess.status == RootStatusLevel.GRANTED
    val shizukuReady = state.shizukuState.isReady
    val tier = GameBoosterEngine.detectTier(isRooted, shizukuReady)
    var selectedTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Games & Apps, 1 = Boost Log
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var gamesOnly by rememberSaveable { mutableStateOf(false) }
    var editingApp by remember { mutableStateOf<InstalledBoostApp?>(null) }

    val gamesCount = remember(gb.apps) { gb.apps.count { it.isGame } }
    val filteredApps = remember(gb.apps, searchQuery, gamesOnly) {
        val q = searchQuery.trim().lowercase(Locale.ROOT)
        gb.apps.filter { app ->
            (!gamesOnly || app.isGame) &&
                (q.isEmpty() || app.appLabel.lowercase(Locale.ROOT).contains(q) || app.packageName.lowercase(Locale.ROOT).contains(q))
        }
    }

    editingApp?.let { app ->
        val existing = gb.profiles[app.packageName] ?: GameProfileConfig(app.packageName, app.appLabel, GameBoostProfile.BALANCED)
        GameProfileEditorDialog(
            app = app,
            initialConfig = existing,
            isRooted = isRooted,
            onSave = { cfg ->
                onSaveProfile(cfg)
                editingApp = null
            },
            onDismiss = { editingApp = null }
        )
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("game_booster_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        val maxContentWidth = if (maxWidth >= 600.dp) 920.dp else 720.dp

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = maxContentWidth),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header & Privilege status
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(
                                    imageVector = Icons.Filled.SportsEsports,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(28.dp)
                                )
                                Column {
                                    Text(
                                        text = "Built-in Game Booster",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Text(
                                        text = when (tier) {
                                            com.example.data.model.GameBoosterTier.ROOT ->
                                                "ROOT MODE • ${state.rootAccess.providerName.ifBlank { "SU" }} (uid=0)"
                                            com.example.data.model.GameBoosterTier.SHIZUKU ->
                                                "SHIZUKU MODE • Shell (no root)"
                                            com.example.data.model.GameBoosterTier.ADB ->
                                                "ADB MODE • Local Wireless Debugging (uid=2000)"
                                            com.example.data.model.GameBoosterTier.NO_ROOT ->
                                                "NO-ROOT MODE • Public Android APIs"
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = when (tier) {
                                            com.example.data.model.GameBoosterTier.ROOT -> Color(0xFF10B981)
                                            com.example.data.model.GameBoosterTier.SHIZUKU -> Color(0xFF3B82F6)
                                            com.example.data.model.GameBoosterTier.ADB -> Color(0xFF06B6D4)
                                            com.example.data.model.GameBoosterTier.NO_ROOT -> Color(0xFFF59E0B)
                                        }
                                    )
                                }
                            }
                            Row {
                                IconButton(onClick = onRefreshTemp, modifier = Modifier.testTag("gb_refresh_temp")) {
                                    Icon(Icons.Filled.Thermostat, contentDescription = "Refresh device temperature")
                                }
                                IconButton(onClick = onRefreshApps, modifier = Modifier.testTag("gb_refresh_apps")) {
                                    Icon(Icons.Filled.Refresh, contentDescription = "Refresh installed apps")
                                }
                            }
                        }

                        // Auto-detected 3-Tier badge + capabilities + Install Shizuku
                        GameBoosterTierAndCapabilitiesCard(
                            tier = tier,
                            shizukuInstalled = gb.shizukuInstalled,
                            hudActive = gb.hudActive,
                            onInstallShizuku = onInstallShizuku,
                            onStopHud = onStopHud
                        )

                        if (tier == com.example.data.model.GameBoosterTier.ROOT) {
                            if (!gb.rootModeSafeguardEnabled) {
                                SafeguardDisabledWarningBanner(compact = true)
                            } else {
                                Text(
                                    text = "Root Mode Safeguard: ON (System, thermal & stock max caps enforced)",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = Color(0xFF10B981),
                                    modifier = Modifier.testTag("gb_safeguard_on_badge")
                                )
                            }
                        }

                        // Thermal Guard live readout + Panic Undo All Boosts button
                        val tempColor = when (gb.thermalDecision) {
                            ThermalGuardDecision.EMERGENCY_RESTORE -> MaterialTheme.colorScheme.error
                            ThermalGuardDecision.THROTTLE_TO_BALANCED -> Color(0xFFF59E0B)
                            ThermalGuardDecision.KEEP -> Color(0xFF10B981)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Thermal Guard: ${gb.currentTempC?.let { String.format(Locale.US, "%.1f °C", it) } ?: "N/A"}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, fontFamily = JetBrainsMonoFontFamily),
                                    color = tempColor
                                )
                                Text(
                                    text = ">45°C → Balanced • >48°C → Auto-restore",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (gb.activeSnapshot != null) {
                                Button(
                                    onClick = onUndoAllBoosts,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.error,
                                        contentColor = MaterialTheme.colorScheme.onError
                                    ),
                                    modifier = Modifier.testTag("gb_undo_all_button")
                                ) {
                                    Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Undo All Boosts")
                                }
                            }
                        }

                        gb.activeSnapshot?.let { snap ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "ACTIVE BOOST: ${snap.appLabel} (${snap.profile.title}) via ${snap.backendLabel} • ${snap.appliedMethods.size} method(s). Auto-restores on exit.",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        gb.statusBanner?.let { msg ->
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // Tab switcher: Games & Apps / Boost Log
            item {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        icon = {
                            Icon(
                                imageVector = Icons.Filled.SportsEsports,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        label = {
                            Text(
                                text = "Apps (${gb.apps.size})",
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier.testTag("gb_tab_apps")
                    )
                    SegmentedButton(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        icon = {
                            Icon(
                                imageVector = Icons.Filled.History,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        label = {
                            Text(
                                text = "Boost Log (${gb.logs.size})",
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier.testTag("gb_tab_logs")
                    )
                }
            }

            if (selectedTab == 0) {
                item {
                    GameBoosterSettingsCard(
                        tier = tier,
                        settings = gb.settings,
                        permissions = gb.permissions,
                        onUpdateSettings = onUpdateSettings,
                        onRequestPermission = onRequestPermission
                    )
                }
                item {
                    GameBoosterStorageAndBgCard(
                        quickStats = gb.quickStats,
                        backgroundApps = gb.backgroundApps,
                        usageAccessGranted = gb.permissions.usageAccessGranted,
                        onClearCache = onClearCache,
                        onOpenAppInfo = onOpenAppInfo
                    )
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            placeholder = { Text("Search installed games or apps...") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("gb_search_input")
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            FilterChip(
                                selected = gamesOnly,
                                onClick = { gamesOnly = !gamesOnly },
                                label = { Text("Games Only ($gamesCount)", maxLines = 1, softWrap = false) },
                                modifier = Modifier.testTag("gb_filter_games_only")
                            )
                            FilterChip(
                                selected = false,
                                onClick = onUndoAllBoosts,
                                enabled = gb.activeSnapshot != null,
                                label = { Text("Undo All Boosts", maxLines = 1, softWrap = false) }
                            )
                        }
                    }
                }

                if (gb.busy && !gb.appsLoaded) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(10.dp))
                            Text("Scanning installed apps…")
                        }
                    }
                } else if (filteredApps.isEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("gb_empty_state")
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = when {
                                        gamesOnly -> "No games detected by Android"
                                        searchQuery.isNotBlank() -> "No matching apps"
                                        else -> "No user-installed launchable apps found"
                                    },
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = when {
                                        gamesOnly -> "Android did not mark any installed app with CATEGORY_GAME or FLAG_IS_GAME. Turn off Games Only to browse all launchable user apps."
                                        searchQuery.isNotBlank() -> "Try clearing your search filter or refreshing the installed app list."
                                        else -> "Tap the refresh button above after installing an app or game."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(filteredApps, key = { it.packageName }) { app ->
                        val profileCfg = gb.profiles[app.packageName]
                        val profile = profileCfg?.profile ?: GameBoostProfile.BALANCED
                        val isActive = gb.activeSnapshot?.packageName == app.packageName
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isActive) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                else MaterialTheme.colorScheme.surfaceContainerLow
                            ),
                            border = BorderStroke(
                                1.dp,
                                if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("gb_app_card_${app.packageName}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = app.appLabel,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (app.isGame) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                            ) {
                                                Text(
                                                    text = "GAME",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = MaterialTheme.colorScheme.primary,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = app.packageName,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHighest
                                    ) {
                                        Text(
                                            text = profile.title,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    IconButton(
                                        onClick = { editingApp = app },
                                        modifier = Modifier.testTag("gb_config_${app.packageName}")
                                    ) {
                                        Icon(
                                            Icons.Filled.Tune,
                                            contentDescription = "Configure profile for ${app.appLabel}",
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { onLaunchOnly(app) },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                        modifier = Modifier.testTag("gb_launch_only_${app.packageName}")
                                    ) {
                                        Text("Launch", maxLines = 1, softWrap = false)
                                    }
                                    Button(
                                        onClick = { onBoostAndLaunch(app) },
                                        enabled = !gb.busy,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                        modifier = Modifier.testTag("gb_launch_${app.packageName}")
                                    ) {
                                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(2.dp))
                                        Text("Boost", maxLines = 1, softWrap = false)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Real-time Boost & Restore Audit Log",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                        if (gb.logs.isNotEmpty()) {
                            TextButton(onClick = onClearLogs) {
                                Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Clear")
                            }
                        }
                    }
                }
                if (gb.logs.isEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "No boost activity recorded yet. Launch a game with Boost to see exact old → new changes and automatic restore logs.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(gb.logs, key = { it.id }) { log ->
                        BoostLogCard(entry = log)
                    }
                }
            }
        }
    }
}

@Composable
private fun BoostLogCard(entry: BoostLogEntry) {
    val timeStr = remember(entry.timestampMs) {
        SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(entry.timestampMs))
    }
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = "[${entry.category}] ${entry.target}",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "$timeStr · ${entry.backendLabel}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "${entry.oldValue}  →  ${entry.newValue}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "${entry.action} • ${entry.packageName}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun GameProfileEditorDialog(
    app: InstalledBoostApp,
    initialConfig: GameProfileConfig,
    isRooted: Boolean,
    onSave: (GameProfileConfig) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedProfile by remember { mutableStateOf(initialConfig.profile) }
    var customSet by remember {
        mutableStateOf(
            if (initialConfig.customMethods.isNotEmpty()) initialConfig.customMethods
            else GameBoosterEngine.BALANCED_METHODS.map { it.id }.toSet()
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Profile: ${app.appLabel}", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GameBoostProfile.entries.forEach { profile ->
                    Surface(
                        onClick = { selectedProfile = profile },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selectedProfile == profile) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        else MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(
                            1.dp,
                            if (selectedProfile == profile) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = selectedProfile == profile, onClick = { selectedProfile = profile })
                            Column {
                                Text(profile.title, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold))
                                Text(profile.subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                if (selectedProfile == GameBoostProfile.CUSTOM) {
                    HorizontalDivider()
                    GameBoostCategory.entries.forEach { cat ->
                        val catMethods = GameBoostMethod.entries.filter { it.category == cat }
                        Text(
                            text = cat.label,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        catMethods.forEach { m ->
                            val locked = m.requiresRoot && !isRooted
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !locked) {
                                        customSet = if (m.id in customSet) customSet - m.id else customSet + m.id
                                    },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = m.id in customSet && !locked,
                                    enabled = !locked,
                                    onCheckedChange = { checked ->
                                        customSet = if (checked) customSet + m.id else customSet - m.id
                                    }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (locked) "${m.label} (Root required)" else m.label,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (locked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = m.description,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        GameProfileConfig(
                            packageName = app.packageName,
                            appLabel = app.appLabel,
                            profile = selectedProfile,
                            customMethods = customSet
                        )
                    )
                },
                modifier = Modifier.testTag("gb_profile_save")
            ) { Text("Save Profile") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
