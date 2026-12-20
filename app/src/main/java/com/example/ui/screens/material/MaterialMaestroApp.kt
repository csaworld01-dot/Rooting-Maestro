package com.example.ui.screens.material

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.MaterialTab
import com.example.data.model.UiDesignMode
import com.example.ui.theme.AwardBiosColors
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.MaestroUiState
import com.example.ui.viewmodel.MaestroViewModel

private data class NavTabSpec(
    val tab: MaterialTab,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val materialTabs = listOf(
    NavTabSpec(MaterialTab.HOME, Icons.Filled.Home, Icons.Outlined.Home),
    NavTabSpec(MaterialTab.FINDER, Icons.Filled.AutoFixHigh, Icons.Outlined.AutoFixHigh),
    NavTabSpec(MaterialTab.GUIDE, Icons.AutoMirrored.Filled.MenuBook, Icons.AutoMirrored.Outlined.MenuBook),
    NavTabSpec(MaterialTab.COMMANDS, Icons.Filled.Terminal, Icons.Outlined.Terminal),
    NavTabSpec(MaterialTab.HELP, Icons.Filled.Shield, Icons.Outlined.Shield)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MaterialMaestroApp(
    state: MaestroUiState,
    viewModel: MaestroViewModel,
    snackbarHostState: SnackbarHostState,
    onPickImageFile: () -> Unit
) {
    // Allow hardware Back to return to Home tab from secondary tabs
    BackHandler(enabled = state.activeMaterialTab != MaterialTab.HOME) {
        viewModel.selectMaterialTab(MaterialTab.HOME)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground
                    ),
                    title = {
                        Text(
                            text = when (state.activeMaterialTab) {
                                MaterialTab.HOME -> "Rooting Maestro"
                                MaterialTab.FINDER -> "Life Saver Finder"
                                MaterialTab.GUIDE -> "Systemless Guide"
                                MaterialTab.COMMANDS -> "Command Ref"
                                MaterialTab.HELP -> "Safety & Settings"
                            },
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    },
                    actions = {
                        // Instant retro BIOS switcher pill in top bar
                        Surface(
                            onClick = { viewModel.setDesignMode(UiDesignMode.AWARD_BIOS) },
                            shape = RoundedCornerShape(10.dp),
                            color = AwardBiosColors.VgaBlue,
                            border = BorderStroke(1.dp, AwardBiosColors.VgaYellow.copy(alpha = 0.85f)),
                            modifier = Modifier
                                .padding(end = 12.dp)
                                .testTag("topbar_switch_to_bios")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Computer,
                                    contentDescription = "Switch to Award BIOS style",
                                    tint = AwardBiosColors.VgaYellow,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "BIOS",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = AwardBiosColors.VgaYellow
                                )
                            }
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                        materialTabs.forEach { spec ->
                            val selected = state.activeMaterialTab == spec.tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectMaterialTab(spec.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) spec.selectedIcon else spec.unselectedIcon,
                                        contentDescription = spec.tab.label
                                    )
                                },
                                label = { Text(spec.tab.label) },
                                modifier = Modifier.testTag("nav_tab_${spec.tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        materialTabs.forEach { spec ->
                            val selected = state.activeMaterialTab == spec.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectMaterialTab(spec.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) spec.selectedIcon else spec.unselectedIcon,
                                        contentDescription = spec.tab.label
                                    )
                                },
                                label = { Text(spec.tab.label) },
                                modifier = Modifier.testTag("rail_tab_${spec.tab.name.lowercase()}")
                            )
                        }
                    }
                }
                Box(modifier = Modifier.weight(1f)) {
                    Crossfade(
                        targetState = state.activeMaterialTab,
                        label = "material_tab_crossfade"
                    ) { tab ->
                        when (tab) {
                            MaterialTab.HOME -> MaterialDashboardScreen(
                                state = state,
                                onSelectDesignMode = viewModel::setDesignMode,
                                onNavigateTab = viewModel::selectMaterialTab,
                                onOpenStep = viewModel::openGuideStepInMaterial
                            )
                            MaterialTab.FINDER -> MaterialFinderScreen(
                                state = state,
                                onSelectEngine = viewModel::selectRootEngine,
                                onPickImageFile = onPickImageFile,
                                onClearInspection = viewModel::clearImageInspection,
                                onRefreshDevice = viewModel::refreshDeviceInfo,
                                onCopyCommand = viewModel::copyCommand,
                                onOpenUrl = viewModel::openExternalUrl
                            )
                            MaterialTab.GUIDE -> MaterialGuideScreen(
                                state = state,
                                onToggleExpand = viewModel::toggleExpandedStep,
                                onToggleComplete = viewModel::toggleStepCompleted,
                                onCopyCommand = viewModel::copyCommand,
                                onResetProgress = viewModel::resetProgress
                            )
                            MaterialTab.COMMANDS -> MaterialCommandsScreen(
                                state = state,
                                onSearchChange = viewModel::setCommandSearchQuery,
                                onCategoryChange = viewModel::setCommandCategory,
                                onToggleBookmarkedOnly = viewModel::toggleBookmarkedOnly,
                                onToggleBookmark = viewModel::toggleCommandBookmark,
                                onCopyCommand = viewModel::copyCommand
                            )
                            MaterialTab.HELP -> MaterialHelpScreen(
                                state = state,
                                onSelectDesignMode = viewModel::setDesignMode,
                                onSelectDarkPref = viewModel::setDarkPref,
                                onToggleBiosScanlines = viewModel::toggleBiosScanlines,
                                onResetProgress = viewModel::resetProgress
                            )
                        }
                    }
                }
            }
        }
    }
}
