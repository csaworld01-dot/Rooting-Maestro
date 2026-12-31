package com.example.ui.screens.material

import android.os.Build
import android.os.Process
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.BiosPaletteMode
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.MaestroUiState
import kotlinx.coroutines.delay
import java.security.MessageDigest

@Composable
fun MaterialLabScreen(
    state: MaestroUiState,
    onSelectBiosPalette: (BiosPaletteMode) -> Unit,
    onToggleScanlines: () -> Unit,
    onRunCpuBench: () -> Unit,
    onUnlockDevFlag: () -> Unit,
    onLockDevFlag: () -> Unit,
    onCopyText: (String, String) -> Unit,
    labV14Callbacks: SecretLabV14Callbacks,
    modifier: Modifier = Modifier
) {
    var easterTaps by remember { mutableIntStateOf(0) }
    var hashInput by remember { mutableStateOf("rooting-maestro-test") }
    val hashOutput = remember(hashInput) {
        MessageDigest.getInstance("SHA-256")
            .digest(hashInput.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }

    // Dry-run POST simulator state (explicitly badged as SIMULATION)
    var postRunning by remember { mutableStateOf(false) }
    var postLines by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(postRunning) {
        if (postRunning) {
            postLines = emptyList()
            val script = listOf(
                "AWARD BIOS POST SIMULATOR v6.00 (DRY-RUN)",
                "Memory Test : ${state.deviceReport?.totalRamMb ?: 4096} MB OK",
                "Detecting ABI : ${Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"}",
                "Checking Partition Map : /init_boot, /boot, /system [RO]",
                "AVB / Sandbox Probe : UID=${Process.myUid()} (unprivileged)",
                "Kernel String : ${state.deviceReport?.kernelVersion ?: "unknown"}",
                "LineageOS Match : ${state.deviceReport?.deviceCode ?: "device"}",
                "RESULT : SIMULATION COMPLETE — NO CHANGES WRITTEN"
            )
            for (line in script) {
                postLines = postLines + line
                delay(240L)
            }
            postRunning = false
        }
    }

    val rawDump = remember(state.deviceReport, state.devFlagUnlocked) {
        val r = state.deviceReport
        buildString {
            appendLine("=== ROOTING MAESTRO LAB DUMP ===")
            appendLine("MANUFACTURER=${Build.MANUFACTURER}")
            appendLine("MODEL=${Build.MODEL}")
            appendLine("DEVICE=${Build.DEVICE}")
            appendLine("PRODUCT=${Build.PRODUCT}")
            appendLine("BOARD=${Build.BOARD}")
            appendLine("HARDWARE=${Build.HARDWARE}")
            appendLine("BOOTLOADER=${Build.BOOTLOADER}")
            appendLine("DISPLAY=${Build.DISPLAY}")
            appendLine("BUILD_ID=${Build.ID}")
            appendLine("SDK_INT=${Build.VERSION.SDK_INT}")
            appendLine("SECURITY_PATCH=${Build.VERSION.SECURITY_PATCH}")
            appendLine("TAGS=${Build.TAGS}")
            appendLine("TYPE=${Build.TYPE}")
            appendLine("ABIS=${Build.SUPPORTED_ABIS.joinToString(",")}")
            appendLine("APP_UID=${Process.myUid()}")
            appendLine("KERNEL=${r?.kernelVersion ?: "unknown"}")
            appendLine("SU_PRESENT=${r?.suBinaryDetected ?: false}")
            appendLine("MAESTRO_DEV=${if (state.devFlagUnlocked) "1" else "0"}")
        }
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
            // Lab Header + Secret 7-Tap Easter Egg
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(
                        1.5.dp,
                        if (state.devFlagUnlocked) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.Science,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "Unnecessary Features",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Secret Experimental Test Lab",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.tertiary
                                    )
                                }
                            }
                            Surface(
                                onClick = {
                                    if (!state.devFlagUnlocked) {
                                        easterTaps++
                                        if (easterTaps >= 7) {
                                            easterTaps = 0
                                            onUnlockDevFlag()
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(8.dp),
                                color = if (state.devFlagUnlocked) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f),
                                modifier = Modifier.testTag("lab_secret_badge")
                            ) {
                                Text(
                                    text = if (state.devFlagUnlocked) "DEV=1" else "v1.4a-LAB",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = if (state.devFlagUnlocked) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 14.dp)
                                )
                            }
                        }
                        Text(
                            text = when {
                                state.devFlagUnlocked -> "MAESTRO_DEV=1 active — all 11 experimental test features plus 10 v1.4a diagnostic tools are unlocked below."
                                easterTaps in 1..6 -> "MAESTRO_DEV=0 (LOCKED) — ${7 - easterTaps} more tap(s) on v1.4a-LAB to unlock the 11 experimental vault tools."
                                else -> "10 v1.4a diagnostic tools are active below. Legacy experimental vault stays locked behind MAESTRO_DEV (tap v1.4a-LAB 7 times)."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (state.devFlagUnlocked) {
                            OutlinedButton(
                                onClick = {
                                    easterTaps = 0
                                    onLockDevFlag()
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("lab_lock_button")
                            ) {
                                Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Re-lock Lab (Set MAESTRO_DEV=0)")
                            }
                        }
                    }
                }
            }

            // v1.4a: 10 real read-only diagnostic utilities (always accessible in Lab)
            item {
                MaterialSecretLabV14Section(
                    lab = state.secretLab,
                    callbacks = labV14Callbacks
                )
            }

            // Always-unlocked harmless pranks zone
            item {
                LabPranksSection()
            }

            if (!state.devFlagUnlocked) {
                item {
                    LockedLabVaultCard()
                }
            } else {
            // Lab 1: Award BIOS CRT Phosphor Palette Overdrive
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Tv, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("BIOS CRT Phosphor Mode", style = MaterialTheme.typography.titleMedium)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BiosPaletteMode.entries.forEach { mode ->
                                val selected = state.biosPaletteMode == mode
                                val swatchColor = when (mode) {
                                    BiosPaletteMode.CLASSIC_BLUE -> Color(0xFF0000AA)
                                    BiosPaletteMode.PHOSPHOR_GREEN -> Color(0xFF0A240E)
                                    BiosPaletteMode.AMBER_CRT -> Color(0xFF281800)
                                }
                                val labelColor = when (mode) {
                                    BiosPaletteMode.CLASSIC_BLUE -> Color(0xFFFFFF55)
                                    BiosPaletteMode.PHOSPHOR_GREEN -> Color(0xFF4ADE80)
                                    BiosPaletteMode.AMBER_CRT -> Color(0xFFFBBF24)
                                }
                                Surface(
                                    onClick = { onSelectBiosPalette(mode) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = swatchColor,
                                    border = BorderStroke(
                                        if (selected) 2.dp else 1.dp,
                                        if (selected) labelColor else Color.Gray.copy(alpha = 0.5f)
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("lab_palette_${mode.id}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = mode.label,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = labelColor,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("CRT Scanlines Overlay", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = state.biosScanlinesEnabled, onCheckedChange = { onToggleScanlines() })
                        }
                    }
                }
            }

            // Lab 2: BIOS POST Dry-Run Simulator (Explicitly marked simulation)
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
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
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Terminal, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("POST Boot Simulator", style = MaterialTheme.typography.titleMedium)
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f)
                            ) {
                                Text(
                                    text = "TEST SIM",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        Button(
                            onClick = { if (!postRunning) postRunning = true },
                            enabled = !postRunning,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("lab_run_post_sim")
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (postRunning) "Running POST Simulation..." else "Run Dry-Run POST Sequence")
                        }
                        if (postLines.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFF0A0F14),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    postLines.forEach { line ->
                                        Text(
                                            text = "> $line",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily
                                            ),
                                            color = Color(0xFF6EE7B7)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Lab 3: Real CPU SHA-256 Hash Benchmark
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("CPU SHA-256 Stress Pulse", style = MaterialTheme.typography.titleMedium)
                        }
                        OutlinedButton(
                            onClick = onRunCpuBench,
                            enabled = !state.benchRunning,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("lab_run_bench")
                        ) {
                            if (state.benchRunning) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text("Benchmarking...")
                            } else {
                                Text("Run 180ms Hash Benchmark")
                            }
                        }
                        state.benchResult?.let { bench ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFF0A0F14),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Cores: ${bench.availableCores}  •  Hashes: ${bench.hashesComputed}\n" +
                                        "Speed: ${bench.hashesPerSec} H/s  (${bench.durationMs} ms)",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = Color(0xFF67E8F9),
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Lab 4: Real-Time SHA-256 String Hasher
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Quick SHA-256 Hasher", style = MaterialTheme.typography.titleMedium)
                        }
                        OutlinedTextField(
                            value = hashInput,
                            onValueChange = { hashInput = it },
                            label = { Text("Input text") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFF0A0F14),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onCopyText(hashOutput, "SHA-256 hash") }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = hashOutput,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = Color(0xFF6EE7B7),
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(8.dp))
                                Icon(Icons.Filled.ContentCopy, contentDescription = "Copy digest", tint = Color(0xFF6EE7B7), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            // Lab 5: Real Sandbox & Build Diagnostic Dump
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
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
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.BugReport, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Sandbox & Build Dump", style = MaterialTheme.typography.titleMedium)
                            }
                            OutlinedButton(
                                onClick = { onCopyText(rawDump, "Diagnostic dump") },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Copy")
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF0A0F14),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = rawDump.trimEnd(),
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = Color(0xFFCBD5E1),
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }

            // Lab 6: Live read-only getprop Radar
            item {
                LiveGetPropExplorerCard(onCopyText = onCopyText)
            }

            // Lab 7: JVM Heap & GC Pulse
            item {
                HeapTelemetryLabCard()
            }

            // Lab 8 (v1.3.8): Read-only Mount & Process Stealth X-Ray
            item {
                MountStealthXRayLabCard(onCopyText = onCopyText)
            }

            // Lab 9 (v1.3.8a): Read-only System Toolchain, ABI & PATH Radar
            item {
                LabToolchainRadarCard(onCopyText = onCopyText)
            }

            // Lab 10 (v1.3.8a): Offline module.prop Manifest Linter & Auto-Fixer
            item {
                LabModulePropLinterCard(onCopyText = onCopyText)
            }

            // Lab 11 (v1.3.8a): Read-only SU Engine & Kernel Compatibility Matrix
            item {
                LabSuCompatMatrixCard(onCopyText = onCopyText)
            }
            }

            item { Spacer(Modifier.height(14.dp)) }
        }
    }
}

@Composable
private fun LockedLabVaultCard() {
    val lockedModules = listOf(
        "BIOS CRT Phosphor Mode & Scanlines",
        "POST Boot Dry-Run Simulator",
        "CPU SHA-256 Stress Pulse",
        "Quick SHA-256 String Hasher",
        "Sandbox & Build Diagnostic Dump",
        "Live Read-Only getprop Radar",
        "JVM Heap & GC Telemetry Pulse",
        "Mount & Process Stealth X-Ray (Read-Only)",
        "Toolchain, ABI & PATH Radar (Read-Only)",
        "module.prop Manifest Linter & Auto-Fixer",
        "SU Engine Compatibility Matrix (Read-Only)"
    )
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("lab_locked_vault_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = "Lab features locked",
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(22.dp)
                )
                Column {
                    Text(
                        text = "Experimental Vault Locked",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "MAESTRO_DEV=0  •  11 test features disabled",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
            }
            lockedModules.forEach { name ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = name,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
