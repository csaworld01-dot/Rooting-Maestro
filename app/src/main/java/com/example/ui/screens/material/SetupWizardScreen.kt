package com.example.ui.screens.material

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ReadinessStatus
import com.example.data.model.UserRole
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.MaestroUiState
import kotlinx.coroutines.delay

/**
 * First-run Setup Wizard (v1.3.9c "The Welcome Update").
 * Step 0: Windows XP Welcome splash (auto-transitions to Material 3 wizard).
 * Steps 1..7: Modern Material 3 onboarding wizard.
 */
@Composable
fun SetupWizardScreen(
    state: MaestroUiState,
    onSelectUserRole: (UserRole) -> Unit,
    onRefreshDevice: () -> Unit,
    onFinishSetup: () -> Unit,
    modifier: Modifier = Modifier
) {
    var step by rememberSaveable { mutableIntStateOf(0) }

    BackHandler(enabled = step > 1) {
        step -= 1
    }

    Crossfade(
        targetState = step == 0,
        animationSpec = tween(durationMillis = 420),
        label = "xp_to_m3_welcome",
        modifier = modifier.fillMaxSize()
    ) { showXpSplash ->
        if (showXpSplash) {
            WindowsXpWelcomeSplash(
                onContinue = { if (step == 0) step = 1 }
            )
        } else {
            MaterialSetupWizardBody(
                state = state,
                step = step,
                onBack = { if (step > 1) step -= 1 },
                onNext = { if (step < 7) step += 1 },
                onSelectUserRole = onSelectUserRole,
                onRefreshDevice = onRefreshDevice,
                onFinishSetup = onFinishSetup
            )
        }
    }
}

@Composable
private fun WindowsXpWelcomeSplash(onContinue: () -> Unit) {
    LaunchedEffect(Unit) {
        delay(2000L)
        onContinue()
    }

    // Authentic Windows XP Logon / Welcome blue palette
    val xpNavyTop = Color(0xFF00309C)
    val xpBlueCenter = Color(0xFF5A8BE0)
    val xpBlueEdge = Color(0xFF245EDC)
    val xpOrangeAccent = Color(0xFFE68B2C)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(xpNavyTop)
            .clickable(onClick = onContinue)
            .testTag("xp_welcome_splash")
    ) {
        // Classic XP top bar with subtle highlight line
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.14f)
                .background(xpNavyTop)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color(0xFF3E6ED4),
                            Color(0xFFB5D2FF),
                            xpOrangeAccent.copy(alpha = 0.85f),
                            Color(0xFF3E6ED4)
                        )
                    )
                )
        )
        // Main radial XP blue canvas with big "Welcome"
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.72f)
                .background(
                    Brush.radialGradient(
                        colors = listOf(xpBlueCenter, xpBlueEdge, Color(0xFF1F4FC2)),
                        radius = 900f
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(horizontal = 24.dp)
            ) {
                Text(
                    text = "Welcome",
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontFamily = FontFamily.SansSerif,
                        fontStyle = FontStyle.Italic,
                        fontWeight = FontWeight.Bold,
                        fontSize = 58.sp,
                        letterSpacing = 1.sp,
                        shadow = Shadow(
                            color = Color(0x99001A5C),
                            offset = Offset(3f, 4f),
                            blurRadius = 6f
                        )
                    ),
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Rooting Maestro 1.3.9c",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = FontFamily.SansSerif,
                        letterSpacing = 0.8.sp
                    ),
                    color = Color.White.copy(alpha = 0.82f)
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color(0xFF2857BE),
                            Color(0xFF8AB5FF),
                            xpOrangeAccent.copy(alpha = 0.85f),
                            Color(0xFF2857BE)
                        )
                    )
                )
        )
        // Classic XP bottom bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.14f)
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF1241B5), xpNavyTop)
                    )
                )
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.CenterEnd
        ) {
            Text(
                text = "Tap to continue...",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.7f)
            )
        }
    }
}

@Composable
private fun MaterialSetupWizardBody(
    state: MaestroUiState,
    step: Int,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onSelectUserRole: (UserRole) -> Unit,
    onRefreshDevice: () -> Unit,
    onFinishSetup: () -> Unit
) {
    val totalWizardSteps = 7
    val progress = step.toFloat() / totalWizardSteps.toFloat()

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Header & progress bar
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "ROOTING MAESTRO SETUP",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Step $step of $totalWizardSteps",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        strokeCap = StrokeCap.Round,
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                }

                // Scrollable step content (works comfortably in both portrait and landscape)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 18.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Crossfade(targetState = step, label = "setup_wizard_step") { currentStep ->
                        when (currentStep) {
                            1 -> WizardWelcomeStep()
                            2 -> WizardFunPartStep()
                            3 -> WizardSwitcherReassuranceStep()
                            4 -> WizardDeviceBootloaderStep(state = state, onRefreshDevice = onRefreshDevice)
                            5 -> WizardChooseRoleStep(
                                selectedRole = state.userRole,
                                onSelectRole = onSelectUserRole
                            )
                            6 -> WizardHonestyStep()
                            else -> WizardFinishStep()
                        }
                    }
                }

                // Bottom navigation bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (step > 1) {
                        OutlinedButton(
                            onClick = onBack,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("wizard_back_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Back")
                        }
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }

                    if (step < 7) {
                        Button(
                            onClick = onNext,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("wizard_next_button")
                        ) {
                            Text(if (step == 1) "Get Started" else "Next")
                            Spacer(Modifier.width(6.dp))
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    } else {
                        Button(
                            onClick = onFinishSetup,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier
                                .height(54.dp)
                                .widthIn(min = 160.dp)
                                .testTag("wizard_yes_finish_button")
                        ) {
                            Text(
                                text = "YES",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WizardWelcomeStep() {
    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.Start
    ) {
        WizardIconBadge(icon = Icons.Filled.Security)
        Text(
            text = "Welcome to Rooting Maestro, this is the setup wizard",
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.testTag("wizard_step_welcome_title")
        )
        Text(
            text = "Version 1.3.9c — The Welcome Update. This quick first-run setup only appears once and helps tune your workspace.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun WizardFunPartStep() {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        WizardIconBadge(icon = Icons.Filled.Speed)
        Text(
            text = "The Fun Part",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = "This is the fun part, it has technician toolkit, a built in module store and more",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.testTag("wizard_step_fun_text")
        )
        Spacer(Modifier.height(4.dp))
        WizardFeatureHighlight(Icons.Filled.Build, "Technician Toolkit", "17 read-only diagnostics, benchmarks & health report export")
        WizardFeatureHighlight(Icons.Filled.Store, "Built-in Module Store", "Browse and download modules directly into Android/media")
        WizardFeatureHighlight(Icons.AutoMirrored.Filled.MenuBook, "Guides, File Commander & Dual UI", "Modern Material 3 plus classic Award BIOS mode")
    }
}

@Composable
private fun WizardSwitcherReassuranceStep() {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        WizardIconBadge(icon = Icons.Filled.SwapHoriz)
        Text(
            text = "Switching from Another Root App?",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground
        )
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "If you are a user from another app: no need to worry about SU binaries, Rooting Maestro supports Magisk, KernelSU, APatch and of course Maestro-su which is Maestro's own. (Also Superuser by ClockworkMod for devices below Android 8)",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .padding(18.dp)
                    .testTag("wizard_step_switcher_text")
            )
        }
    }
}

@Composable
private fun WizardDeviceBootloaderStep(
    state: MaestroUiState,
    onRefreshDevice: () -> Unit
) {
    val report = state.deviceReport
    val match = state.exactMatch
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WizardIconBadge(icon = Icons.Filled.Memory)
                Spacer(Modifier.width(12.dp))
                Text(
                    text = "Device & Bootloader Check",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            OutlinedButton(
                onClick = onRefreshDevice,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.testTag("wizard_recheck_device_button")
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = "Re-check device", modifier = Modifier.size(16.dp))
            }
        }
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (report == null) {
                    Text("Inspecting device telemetry...", style = MaterialTheme.typography.bodyMedium)
                } else {
                    TechKvRow("Device", "${report.manufacturer} ${report.model} (${report.deviceCode})")
                    TechKvRow("Android / API", "Android ${report.androidVersion} (API ${report.sdkInt})")
                    TechKvRow("Primary ABI", report.primaryAbi)
                    TechKvRow("Target Partition", match?.exactStockFileName ?: report.likelyTargetPartition)
                    TechKvRow("KMI / Engine", match?.detectedKmi ?: state.selectedEngine.shortName)
                    val bootloaderSpecs = report.specs.filter {
                        it.label.contains("boot", ignoreCase = true) ||
                            it.label.contains("verif", ignoreCase = true) ||
                            it.label.contains("slot", ignoreCase = true) ||
                            it.label.contains("kernel", ignoreCase = true)
                    }.take(4)
                    bootloaderSpecs.forEach { spec ->
                        TechKvRow(
                            label = spec.label,
                            value = "${spec.value} [${spec.status.label}]"
                        )
                    }
                    if (bootloaderSpecs.isEmpty()) {
                        val readyCount = report.specs.count { it.status == ReadinessStatus.OK || it.status == ReadinessStatus.DETECTED }
                        TechKvRow("Checks Ready", "$readyCount / ${report.specs.size}")
                    }
                }
            }
        }
        Text(
            text = "All checks are read-only and never unlock or modify your bootloader.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun WizardChooseRoleStep(
    selectedRole: UserRole,
    onSelectRole: (UserRole) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "Choose who you are, you can always change that in settings.",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.testTag("wizard_choose_role_heading")
        )
        UserRole.entries.forEach { role ->
            val selected = role == selectedRole
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (selected) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    }
                ),
                border = BorderStroke(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onSelectRole(role) }
                    .testTag("wizard_role_${role.id}")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = role.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = role.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (selected) {
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = "Selected",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WizardHonestyStep() {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        WizardIconBadge(icon = Icons.Filled.Warning, tint = Color(0xFFF59E0B))
        Text(
            text = "A Quick Heads-Up",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground
        )
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Remember this is made with Gemini 4 Helium so don't expect everything to work",
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .padding(18.dp)
                    .testTag("wizard_honesty_text")
            )
        }
        Text(
            text = "Always back up your important data and stock boot/init_boot images before flashing anything.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun WizardFinishStep() {
    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth()
    ) {
        WizardIconBadge(icon = Icons.Filled.CheckCircle)
        Text(
            text = "All things done, click yes to finish setup wizard",
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag("wizard_finish_text")
        )
        Text(
            text = "You can switch between Material 3 and Award BIOS, or change your user profile anytime in Settings.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun WizardIconBadge(
    icon: ImageVector,
    tint: Color = MaterialTheme.colorScheme.primary
) {
    Box(
        modifier = Modifier
            .size(54.dp)
            .clip(CircleShape)
            .background(tint.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(28.dp)
        )
    }
}

@Composable
private fun WizardFeatureHighlight(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
