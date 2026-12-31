package com.example.ui.screens.material

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.repository.MountEntryInfo
import com.example.data.repository.MountXRayFilter
import com.example.data.repository.MountXRayReport
import com.example.data.repository.MountXRayScanner
import com.example.data.repository.StealthSignalLevel
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Lab 8 (v1.3.8): Pure read-only Mount & Process Stealth X-Ray.
 * Inspects /proc/self/mounts, /proc/self/status, and /proc/filesystems
 * without invoking su or modifying anything on disk.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MountStealthXRayLabCard(
    onCopyText: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var report by remember { mutableStateOf<MountXRayReport?>(null) }
    var scanning by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf(MountXRayFilter.FLAGGED) }
    var showFsMatrix by remember { mutableStateOf(true) }

    fun runScan() {
        if (scanning) return
        scanning = true
        scope.launch {
            val fresh = withContext(Dispatchers.IO) { MountXRayScanner.scanLive() }
            report = fresh
            scanning = false
        }
    }

    LaunchedEffect(Unit) {
        if (report == null) runScan()
    }

    val signalAccent = when (report?.signalLevel) {
        StealthSignalLevel.CLEAN -> Color(0xFF10B981)
        StealthSignalLevel.NOTABLE -> Color(0xFFF59E0B)
        StealthSignalLevel.ELEVATED -> MaterialTheme.colorScheme.error
        null -> MaterialTheme.colorScheme.primary
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.2.dp, signalAccent.copy(alpha = 0.55f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("lab_mount_xray_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Title Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Radar,
                        contentDescription = null,
                        tint = signalAccent,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Mount & Stealth X-Ray",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "v1.3.9.1 • /proc mounts, caps & FS audit",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                ) {
                    Text(
                        text = "READ-ONLY",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Text(
                text = "Passively scans /proc/self/mounts, /proc/self/status, and /proc/filesystems without calling su or modifying your device.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            val current = report
            if (current == null || scanning) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(
                            text = "Scanning /proc mount table & process posture…",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                // Signal Summary Banner
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = signalAccent.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, signalAccent.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = when (current.signalLevel) {
                                        StealthSignalLevel.CLEAN -> Icons.Filled.CheckCircle
                                        StealthSignalLevel.NOTABLE -> Icons.Filled.Shield
                                        StealthSignalLevel.ELEVATED -> Icons.Filled.Warning
                                    },
                                    contentDescription = current.signalLevel.label,
                                    tint = signalAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = current.signalLevel.label.uppercase(),
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = signalAccent
                                )
                            }
                            Text(
                                text = "${current.flaggedMounts.size} flagged / ${current.totalMounts}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        current.summaryNotes.take(3).forEach { note ->
                            Text(
                                text = "• $note",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                // Mount Composition Stacked Bar
                if (current.totalMounts > 0 && current.composition.isNotEmpty()) {
                    MountCompositionBar(composition = current.composition, total = current.totalMounts)
                }

                // Process Security Posture Grid
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF0A0F14),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "PROCESS POSTURE (/proc/self/status)",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = Color(0xFF94A3B8)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            PostureMetric(
                                label = "TRACER PID",
                                value = if (current.posture.isTraced) "${current.posture.tracerPid} (ATTACHED)" else "0 (Clear)",
                                valueColor = if (current.posture.isTraced) Color(0xFFF87171) else Color(0xFF6EE7B7),
                                modifier = Modifier.weight(1f)
                            )
                            PostureMetric(
                                label = "SECCOMP",
                                value = current.posture.seccompLabel,
                                valueColor = if (current.posture.seccompMode == 2) Color(0xFF6EE7B7) else Color(0xFFFBBF24),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            PostureMetric(
                                label = "CAP EFF",
                                value = "0x${current.posture.capEffHex.takeLast(8)} (${current.posture.capEffBitCount}b)",
                                valueColor = if (current.posture.hasElevatedCaps) Color(0xFFF87171) else Color(0xFF67E8F9),
                                modifier = Modifier.weight(1f)
                            )
                            PostureMetric(
                                label = "NO_NEW_PRIVS",
                                value = "${current.posture.noNewPrivs} • UID ${current.posture.uid}",
                                valueColor = Color(0xFFE2E8F0),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Kernel Filesystem Matrix (collapsible)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { showFsMatrix = !showFsMatrix }
                        .padding(vertical = 4.dp)
                        .testTag("lab_mount_xray_fs_toggle"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Kernel Filesystems (${current.supportedFsCount} registered)",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Icon(
                        imageVector = if (showFsMatrix) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = if (showFsMatrix) "Hide filesystems" else "Show filesystems",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }

                AnimatedVisibility(visible = showFsMatrix) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        current.trackedFilesystems.forEach { fs ->
                            val chipColor = if (fs.supported) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurfaceVariant
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (fs.supported) chipColor.copy(alpha = 0.14f)
                                else MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, chipColor.copy(alpha = 0.4f))
                            ) {
                                Text(
                                    text = "${if (fs.supported) "✓" else "–"} ${fs.name}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = if (fs.supported) FontWeight.Bold else FontWeight.Normal
                                    ),
                                    color = chipColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Mount Table Filter Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MountXRayFilter.entries.forEach { opt ->
                        val count = current.filterMounts(opt).size
                        FilterChip(
                            selected = filter == opt,
                            onClick = { filter = opt },
                            label = {
                                Text(
                                    text = "${opt.label} ($count)",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily)
                                )
                            },
                            modifier = Modifier.testTag("lab_mount_xray_filter_${opt.name.lowercase()}")
                        )
                    }
                }

                val shown = current.filterMounts(filter).take(18)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF0A0F14),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (shown.isEmpty()) {
                            Text(
                                text = when (filter) {
                                    MountXRayFilter.FLAGGED -> "No flagged overlay, rw-system, or root mounts detected."
                                    else -> "No mounts matched this filter."
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = Color(0xFF94A3B8),
                                modifier = Modifier.padding(4.dp)
                            )
                        } else {
                            shown.forEach { entry ->
                                MountRowItem(entry = entry, onCopyText = onCopyText)
                            }
                            val remaining = current.filterMounts(filter).size - shown.size
                            if (remaining > 0) {
                                Text(
                                    text = "+ $remaining more entries (use Copy Report for full flagged dump)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF94A3B8)
                                )
                            }
                        }
                    }
                }

                // Action Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { runScan() },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("lab_mount_xray_rescan_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Rescan /proc", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { onCopyText(current.formatPlainReport(), "Mount X-Ray report") },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("lab_mount_xray_copy_button")
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copy Report", maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun PostureMetric(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFF94A3B8)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold
            ),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MountCompositionBar(
    composition: Map<String, Int>,
    total: Int
) {
    val palette = mapOf(
        "ext4" to Color(0xFF3B82F6),
        "erofs" to Color(0xFF8B5CF6),
        "f2fs" to Color(0xFF06B6D4),
        "tmpfs" to Color(0xFFF59E0B),
        "overlay" to Color(0xFFEF4444),
        "other" to Color(0xFF64748B)
    )
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(5.dp))
        ) {
            var x = 0f
            val denom = total.coerceAtLeast(1).toFloat()
            composition.forEach { (key, count) ->
                val segW = (count / denom) * size.width
                if (segW > 0f) {
                    drawRect(
                        color = palette[key] ?: Color(0xFF64748B),
                        topLeft = Offset(x, 0f),
                        size = Size(segW, size.height)
                    )
                    x += segW
                }
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            composition.forEach { (key, count) ->
                Text(
                    text = "● $key:$count",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = palette[key] ?: MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun MountRowItem(
    entry: MountEntryInfo,
    onCopyText: (String, String) -> Unit
) {
    val isFlagged = entry.flagReason != null
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable {
                onCopyText(
                    "${entry.source} -> ${entry.mountPoint} (${entry.fsType}, ${entry.options})",
                    entry.mountPoint
                )
            }
            .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = entry.mountPoint,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = if (isFlagged) Color(0xFFFBBF24) else Color(0xFF6EE7B7),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "${entry.fsType} • ${if (entry.isReadWrite) "RW" else "RO"}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = if (entry.isReadWrite && entry.isSystemPath) Color(0xFFF87171) else Color(0xFF94A3B8)
            )
        }
        Text(
            text = entry.flagReason?.let { "⚑ $it  •  src: ${entry.source}" } ?: "src: ${entry.source}",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
            color = if (isFlagged) Color(0xFFFDE68A) else Color(0xFFCBD5E1),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
