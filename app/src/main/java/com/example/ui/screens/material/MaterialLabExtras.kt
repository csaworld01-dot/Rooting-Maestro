package com.example.ui.screens.material

import androidx.compose.foundation.BorderStroke
import com.example.data.repository.destroyCompat
import com.example.data.repository.waitForCompat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.security.SecureRandom
import java.util.Locale
import kotlin.math.ln

private data class EntropySampleResult(
    val shannonBitsPerByte: Double,
    val buckets16: IntArray,
    val kernelEntropyAvail: String?,
    val nonceHex: String,
    val sampleBytes: Int
)

/**
 * Lab 6: Real CSPRNG & Shannon Entropy Radar with live 16-bin byte histogram
 * and 1-tap random 128-bit hex nonce generator.
 */
@Composable
internal fun EntropyRadarLabCard(
    onCopyText: (String, String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var sample by remember { mutableStateOf<EntropySampleResult?>(null) }

    fun resample() {
        scope.launch {
            val fresh = withContext(Dispatchers.Default) { measureCsprngEntropyInternal() }
            sample = fresh
        }
    }

    LaunchedEffect(Unit) {
        if (sample == null) resample()
    }

    val barColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("lab_entropy_card")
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
                    Icon(
                        imageVector = Icons.Filled.Casino,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("CSPRNG Entropy Radar", style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    text = sample?.let { String.format(Locale.US, "%.3f / 8 b/B", it.shannonBitsPerByte) } ?: "--",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = Color(0xFF10B981)
                )
            }

            Text(
                text = "Samples 4 KB from Android SecureRandom, calculates real Shannon entropy, and visualizes 16-bucket byte uniformity.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            sample?.let { s ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF0A0F14),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(72.dp)
                        ) {
                            val bins = s.buckets16
                            val maxVal = (bins.maxOrNull() ?: 1).coerceAtLeast(1).toFloat()
                            val count = bins.size
                            val gap = 4.dp.toPx()
                            val barW = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2f)
                            bins.forEachIndexed { idx, value ->
                                val frac = value.toFloat() / maxVal
                                val barH = (size.height * frac).coerceAtLeast(4f)
                                val x = idx * (barW + gap)
                                drawRoundRect(
                                    color = trackColor.copy(alpha = 0.16f),
                                    topLeft = Offset(x, 0f),
                                    size = Size(barW, size.height),
                                    cornerRadius = CornerRadius(4f, 4f)
                                )
                                drawRoundRect(
                                    color = if (frac >= 0.72f) Color(0xFF10B981) else barColor,
                                    topLeft = Offset(x, size.height - barH),
                                    size = Size(barW, barH),
                                    cornerRadius = CornerRadius(4f, 4f)
                                )
                            }
                        }
                        Text(
                            text = buildString {
                                append("Sample: ${s.sampleBytes} B")
                                s.kernelEntropyAvail?.let { append("  •  kernel entropy_avail: $it") }
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = Color(0xFF94A3B8)
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF0A0F14),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onCopyText(s.nonceHex, "Random 128-bit nonce") }
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "RANDOM 128-BIT NONCE",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF94A3B8)
                            )
                            Text(
                                text = s.nonceHex,
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = Color(0xFF67E8F9)
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = "Copy random nonce",
                            tint = Color(0xFF67E8F9),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Button(
                onClick = { resample() },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("lab_entropy_resample_button")
            ) {
                Text("Resample 4 KB & Roll New Nonce")
            }
        }
    }
}

/**
 * Lab 7: Live read-only `getprop` explorer for inspecting verified boot,
 * slot suffix, Treble, crypto, and ABI system properties directly on device.
 */
@Composable
internal fun LiveGetPropExplorerCard(
    onCopyText: (String, String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var filter by remember { mutableStateOf("vbmeta") }
    var allProps by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        allProps = withContext(Dispatchers.IO) { readSystemProperties() }
        loaded = true
    }

    val filtered = remember(allProps, filter) {
        val q = filter.trim().lowercase(Locale.US)
        if (q.isEmpty()) allProps.take(18)
        else allProps.filter { (k, v) ->
            k.lowercase(Locale.US).contains(q) || v.lowercase(Locale.US).contains(q)
        }.take(24)
    }

    val quickFilters = listOf("vbmeta", "slot", "verity", "crypto", "treble", "dynamic")

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("lab_getprop_card")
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
                    Icon(
                        imageVector = Icons.Filled.FilterList,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Live getprop Radar", style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    text = if (loaded) "${allProps.size} props" else "Loading...",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            OutlinedTextField(
                value = filter,
                onValueChange = { filter = it },
                singleLine = true,
                label = { Text("Filter key or value (e.g. vbmeta, slot)") },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("lab_getprop_filter_input")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                quickFilters.forEach { preset ->
                    FilterChip(
                        selected = filter.equals(preset, ignoreCase = true),
                        onClick = { filter = preset },
                        label = {
                            Text(
                                text = preset,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily)
                            )
                        }
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF0A0F14),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (!loaded) {
                        Text(
                            text = "Reading getprop...",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = Color(0xFF94A3B8)
                        )
                    } else if (filtered.isEmpty()) {
                        Text(
                            text = "No properties match \"$filter\".",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = Color(0xFF94A3B8)
                        )
                    } else {
                        filtered.forEach { (k, v) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onCopyText("$k=$v", k) }
                                    .padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Text(
                                    text = "$k = $v",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = Color(0xFF6EE7B7),
                                    modifier = Modifier.weight(1f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = {
                    scope.launch {
                        loaded = false
                        allProps = withContext(Dispatchers.IO) { readSystemProperties() }
                        loaded = true
                    }
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Refresh System Properties")
            }
        }
    }
}

/**
 * Lab 8: Real JVM Heap Telemetry & Manual GC Pressure Test.
 */
@Composable
internal fun HeapTelemetryLabCard() {
    var refreshTick by remember { mutableIntStateOf(0) }
    var lastReclaimedKb by remember { mutableLongStateOf(-1L) }

    val rt = remember { Runtime.getRuntime() }
    val (usedMb, maxMb, ratio) = remember(refreshTick) {
        val used = rt.totalMemory() - rt.freeMemory()
        val max = rt.maxMemory().coerceAtLeast(1L)
        Triple(used / (1024f * 1024f), max / (1024f * 1024f), (used.toFloat() / max.toFloat()).coerceIn(0f, 1f))
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("lab_heap_card")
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
                    Icon(
                        imageVector = Icons.Filled.Memory,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("JVM Heap & GC Pulse", style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    text = String.format(Locale.US, "%.1f / %.0f MB", usedMb, maxMb),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            LinearProgressIndicator(
                progress = { ratio },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
            )

            if (lastReclaimedKb >= 0L) {
                Text(
                    text = "Last GC reclaimed: $lastReclaimedKb KB",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = Color(0xFF10B981)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { refreshTick++ },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Sample Heap")
                }
                Button(
                    onClick = {
                        val before = rt.totalMemory() - rt.freeMemory()
                        System.gc()
                        val after = rt.totalMemory() - rt.freeMemory()
                        lastReclaimedKb = ((before - after).coerceAtLeast(0L)) / 1024L
                        refreshTick++
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("lab_run_gc_button")
                ) {
                    Icon(Icons.Filled.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Run GC")
                }
            }
        }
    }
}

internal fun measureCsprngEntropy(): Pair<Double, String> {
    val res = measureCsprngEntropyInternal()
    return res.shannonBitsPerByte to res.nonceHex
}

private fun measureCsprngEntropyInternal(): EntropySampleResult {
    val sampleSize = 4096
    val bytes = ByteArray(sampleSize)
    val rng = SecureRandom()
    rng.nextBytes(bytes)

    val freq = IntArray(256)
    val bins16 = IntArray(16)
    for (b in bytes) {
        val u = b.toInt() and 0xFF
        freq[u]++
        bins16[u ushr 4]++
    }
    var entropy = 0.0
    for (count in freq) {
        if (count > 0) {
            val p = count.toDouble() / sampleSize.toDouble()
            entropy -= p * (ln(p) / ln(2.0))
        }
    }
    val nonce = ByteArray(16).also { rng.nextBytes(it) }
    val nonceHex = nonce.joinToString("") { "%02x".format(it) }
    val kernelAvail = runCatching {
        File("/proc/sys/kernel/random/entropy_avail").takeIf { it.canRead() }?.readText()?.trim()
    }.getOrNull()

    return EntropySampleResult(
        shannonBitsPerByte = entropy,
        buckets16 = bins16,
        kernelEntropyAvail = kernelAvail,
        nonceHex = nonceHex,
        sampleBytes = sampleSize
    )
}

private fun readSystemProperties(): List<Pair<String, String>> {
    return runCatching {
        val proc = ProcessBuilder("getprop")
            .redirectErrorStream(true)
            .start()
        try {
            val lines = proc.inputStream.bufferedReader().useLines { seq ->
                seq.take(1500).toList()
            }
            if (!proc.waitForCompat(6L)) {
                proc.destroyCompat()
            }
            val regex = Regex("""^\[([^\]]+)\]:\s*\[(.*)]$""")
            lines.mapNotNull { line ->
                regex.matchEntire(line.trim())?.let { m ->
                    m.groupValues[1] to m.groupValues[2]
                }
            }.sortedBy { it.first }
        } finally {
            proc.destroyCompat()
        }
    }.getOrDefault(emptyList())
}
