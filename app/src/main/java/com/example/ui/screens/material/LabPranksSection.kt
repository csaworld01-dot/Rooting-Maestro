package com.example.ui.screens.material

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Terminal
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.delay
import kotlin.random.Random

internal enum class PrankOverlayMode {
    NONE,
    KERNEL_PANIC,
    MATRIX_RAIN
}

@Composable
internal fun LabPranksSection(
    modifier: Modifier = Modifier
) {
    // Prank 1: Download More RAM
    var ramRunning by remember { mutableStateOf(false) }
    var ramProgress by remember { mutableFloatStateOf(0f) }
    var ramStatus by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(ramRunning) {
        if (ramRunning) {
            val stages = listOf(
                0.15f to "Contacting free-ram-satellites.local…",
                0.38f to "Compressing imaginary DDR6 modules…",
                0.62f to "Overclocking air molecules inside phone…",
                0.86f to "Soldering virtual pins via Bluetooth…",
                1.0f to "PRANKED! +128 GB downloaded. Actual RAM added: 0 MB."
            )
            for ((p, msg) in stages) {
                ramProgress = p
                ramStatus = msg
                delay(480L)
            }
            ramRunning = false
        }
    }

    // Prank 2: Fake 1-Click Root 9000%
    var rootPrankRunning by remember { mutableStateOf(false) }
    var rootPrankLines by remember { mutableStateOf<List<String>>(emptyList()) }

    LaunchedEffect(rootPrankRunning) {
        if (rootPrankRunning) {
            rootPrankLines = emptyList()
            val script = listOf(
                "$ turbo-root --mode=quantum --magic",
                "Bypassing imaginary firewall… OK",
                "Asking politely for uid=0… PLEASED",
                "Flashing invisible boot_quantum.img… 100%",
                "Downloading extra battery electrons… +42%",
                "────────────────────────────────",
                "GOTCHA! Total prank. Zero files touched."
            )
            for (line in script) {
                rootPrankLines = rootPrankLines + line
                delay(360L)
            }
            rootPrankRunning = false
        }
    }

    // Prank 3: Runaway "Relock Bootloader" Button
    var dodgeCount by remember { mutableIntStateOf(0) }
    var dodgeCaption by remember { mutableStateOf<String?>(null) }

    // Prank 4: Full-screen harmless overlay (Fake Kernel Panic / Matrix Rain)
    var overlayMode by remember { mutableStateOf(PrankOverlayMode.NONE) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Section Header
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("lab_pranks_header_card")
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Celebration,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Pranks & Silly Lab (Unlocked)",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "100% harmless jokes already unlocked from the start — nothing touches your phone.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color(0xFF10B981).copy(alpha = 0.18f)
                ) {
                    Text(
                        text = "FREE",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color(0xFF10B981),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }

        // Prank 1: Download More RAM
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
                        Icon(Icons.Filled.Memory, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Download More RAM", style = MaterialTheme.typography.titleMedium)
                    }
                    PrankBadge()
                }
                Text(
                    text = "Instantly download +128 GB of totally real virtual DDR6 RAM straight over Wi-Fi.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = {
                        if (!ramRunning) {
                            ramProgress = 0f
                            ramRunning = true
                        }
                    },
                    enabled = !ramRunning,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("prank_download_ram_button")
                ) {
                    Text(if (ramRunning) "Downloading RAM…" else "Download +128 GB RAM")
                }
                if (ramStatus != null) {
                    LinearProgressIndicator(
                        progress = { ramProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                    Text(
                        text = ramStatus.orEmpty(),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = if (ramProgress >= 1f) Color(0xFF10B981) else MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Prank 2: Fake 1-Click Root 9000%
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
                        Icon(Icons.Filled.Bolt, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("1-Click Root 9000%", style = MaterialTheme.typography.titleMedium)
                    }
                    PrankBadge()
                }
                Text(
                    text = "Classic fake terminal prank to confuse your friends who think rooting is one magic tap.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = { if (!rootPrankRunning) rootPrankRunning = true },
                    enabled = !rootPrankRunning,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("prank_one_click_root_button")
                ) {
                    Text(if (rootPrankRunning) "Pretending to Root…" else "Run Fake Magic Root")
                }
                if (rootPrankLines.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF0A0F14),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            rootPrankLines.forEach { line ->
                                Text(
                                    text = line,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = if (line.startsWith("GOTCHA")) Color(0xFFFBBF24) else Color(0xFF6EE7B7)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Prank 3: Runaway "Relock Bootloader" Button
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
                        Icon(Icons.Filled.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Do NOT Tap This Button", style = MaterialTheme.typography.titleMedium)
                    }
                    PrankBadge()
                }
                Text(
                    text = "A suspicious \"Relock Bootloader\" button that refuses to cooperate.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val align = when (dodgeCount % 3) {
                    0 -> Alignment.Start
                    1 -> Alignment.End
                    else -> Alignment.CenterHorizontally
                }
                Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = align) {
                    Button(
                        onClick = {
                            dodgeCount++
                            dodgeCaption = when (dodgeCount) {
                                1 -> "WHOA! Nope, button jumped away!"
                                2 -> "Too slow! Why are you trying to relock?!"
                                3 -> "Almost caught it… try once more!"
                                else -> {
                                    dodgeCount = 0
                                    "PRANKED! Nothing was relocked. Your phone is safe."
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("prank_runaway_button")
                    ) {
                        Text(if (dodgeCount == 0) "Relock Bootloader?" else "Catch Me ($dodgeCount/3)")
                    }
                }
                dodgeCaption?.let { cap ->
                    Text(
                        text = cap,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }
        }

        // Prank 4: Full-screen Fake Kernel Panic & Matrix Rain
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
                        Icon(Icons.Filled.Terminal, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Fake Crash & Hacker Overlays", style = MaterialTheme.typography.titleMedium)
                    }
                    PrankBadge()
                }
                Text(
                    text = "Harmless full-screen prank screens. Tap anywhere to dismiss instantly.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { overlayMode = PrankOverlayMode.KERNEL_PANIC },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("prank_kernel_panic_button")
                    ) {
                        Text("Fake Panic", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { overlayMode = PrankOverlayMode.MATRIX_RAIN },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("prank_matrix_rain_button")
                    ) {
                        Text("Matrix Mode", maxLines = 1)
                    }
                }
            }
        }
    }

    if (overlayMode != PrankOverlayMode.NONE) {
        PrankFullScreenOverlay(
            mode = overlayMode,
            onDismiss = { overlayMode = PrankOverlayMode.NONE }
        )
    }
}

@Composable
private fun PrankBadge() {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f)
    ) {
        Text(
            text = "PRANK",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.tertiary,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
internal fun PrankFullScreenOverlay(
    mode: PrankOverlayMode,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        if (mode == PrankOverlayMode.KERNEL_PANIC) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF0A0A0A))
                    .clickable(onClick = onDismiss)
                    .padding(20.dp)
                    .testTag("prank_overlay_dismiss")
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "[ 42.069 ] Kernel panic - NOT REALLY (PRANK!)",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = Color(0xFFFF5555)
                    )
                    Text(
                        text = "CPU: 0 PID: 1337 Comm: coffee_maker Tainted: J-O-K-E\n" +
                            "Call Trace:\n" +
                            " [<ffff0000>] forgot_to_charge_phone+0x42/0x99\n" +
                            " [<ffff0001>] downloaded_too_much_ram+0x128/0x256\n" +
                            " [<ffff0002>] spilled_virtual_thermal_paste+0x00/0x01\n" +
                            "end Kernel panic - relax, your phone is 100% fine.",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = Color(0xFFE5E7EB)
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = ">>> TAP ANYWHERE TO EXIT PRANK <<<",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = Color(0xFFFFFF55)
                    )
                }
            }
        } else {
            var tick by remember { mutableIntStateOf(0) }
            LaunchedEffect(Unit) {
                while (true) {
                    delay(140L)
                    tick++
                }
            }
            val lines = remember(tick) {
                val glyphs = "01#$%@&*ROOTMAESTRO"
                List(26) {
                    buildString {
                        repeat(34) {
                            append(glyphs[Random.nextInt(glyphs.length)])
                        }
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF000D04))
                    .clickable(onClick = onDismiss)
                    .padding(12.dp)
                    .testTag("prank_overlay_dismiss")
            ) {
                Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        lines.forEach { row ->
                            Text(
                                text = row,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = Color(0xFF22C55E).copy(alpha = 0.85f),
                                maxLines = 1
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF000000).copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, Color(0xFF22C55E)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "ENHANCE! ACCESSING MAINFRAME (PRANK) • TAP TO EXIT",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = Color(0xFF4ADE80),
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        }
    }
}
