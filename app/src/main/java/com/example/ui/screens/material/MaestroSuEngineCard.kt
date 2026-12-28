package com.example.ui.screens.material

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.RootStatusLevel
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.MaestroUiState

@Composable
internal fun MaestroSuEngineCard(
    state: MaestroUiState,
    onBootstrap: () -> Unit,
    onCopyAsset: (String, String) -> Unit,
    onSetUidPolicy: (Int, Boolean) -> Unit,
    onOpenReinstallMaestro: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val bundle = state.maestroBundleInfo
    val isRooted = state.rootAccess.status == RootStatusLevel.GRANTED
    val isTakeoverActive = state.rootAccess.takeoverActive
    val isMagiskActive = state.rootAccess.magiskStillHandlingPrompts
    var uidInput by rememberSaveable { mutableStateOf("2000") }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(
            1.dp,
            when {
                isTakeoverActive -> Color(0xFF10B981).copy(alpha = 0.65f)
                isMagiskActive -> Color(0xFFF59E0B).copy(alpha = 0.65f)
                else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            }
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("maestro_su_engine_card")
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
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = Icons.Filled.Security,
                        contentDescription = null,
                        tint = when {
                            isTakeoverActive -> Color(0xFF10B981)
                            isMagiskActive -> Color(0xFFF59E0B)
                            else -> MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "maestro-su Takeover Engine",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = bundle?.version ?: "maestro-su 1.3.6-takeover",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = when {
                        isTakeoverActive -> Color(0xFF10B981).copy(alpha = 0.16f)
                        isMagiskActive -> Color(0xFFF59E0B).copy(alpha = 0.16f)
                        else -> MaterialTheme.colorScheme.secondaryContainer
                    }
                ) {
                    Text(
                        text = when {
                            isTakeoverActive -> "TAKEOVER ACTIVE"
                            isMagiskActive -> "MAGISK ACTIVE"
                            else -> "SEPARATED"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = when {
                            isTakeoverActive -> Color(0xFF10B981)
                            isMagiskActive -> Color(0xFFF59E0B)
                            else -> MaterialTheme.colorScheme.onSecondaryContainer
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Text(
                text = when {
                    isTakeoverActive -> "Running Maestro-su via abstract socket @${bundle?.socketName ?: "maestro_su_daemon"}. /sbin/su routes to maestro-su and prompts open in Maestro first."
                    isMagiskActive && isRooted -> "WARNING: Still on Magisk's Superuser. Run Bootstrap & Take Over SU below to start maestrod first, route /sbin/su to maestro-su, and mask Magisk's su handler."
                    isMagiskActive -> "WARNING: Still on Magisk's Superuser, and root access is currently denied. Open Magisk → Superuser to enable Rooting Maestro (if previously denied), then tap Check / Request Root Access above."
                    else -> "Rooting Maestro ships its own standalone C11 maestro-su client & maestrod socket daemon (using SO_PEERCRED & /data/adb/maestro/policies.conf). GitHub Actions compiles x86, x86_64, armeabi-v7a & arm64-v8a ELF binaries via NDK."
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (isMagiskActive) Color(0xFFF59E0B) else MaterialTheme.colorScheme.onSurfaceVariant
            )

            bundle?.let { b ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = "HOME   : ${b.homeDir}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "SOCKET : @${b.socketName}  (SO_PEERCRED)",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "C SRC  : maestro_su.c (${formatBytes(b.sourceBytes)})",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "SHA256 : ${b.sourceSha256.take(24)}…",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (b.binaryBundled) {
                                "BINARY : BUNDLED (${b.binaryAssetName})"
                            } else {
                                "BINARY : NOT IN APK (needs CI/NDK build for ${b.deviceAbi})"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (b.binaryBundled) Color(0xFF10B981) else Color(0xFFF59E0B)
                        )
                        if (!b.binaryBundled && !b.binaryInstalledOnDevice) {
                            Text(
                                text = "Preview builds without NDK only install the maestro-mod helper into /data/adb/maestro/bin. Build via GitHub Actions CI to embed the API 24+ maestro-su binary, which installs into /data/adb/maestro/bin/maestro-su, links /sbin/maestro-su (while /sbin tmpfs is writable), and launches maestrod.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFF59E0B)
                            )
                        }
                    }
                }
            }

            if (isRooted) {
                Button(
                    onClick = onBootstrap,
                    enabled = !state.maestroBootstrapRunning,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bootstrap_maestro_su_button")
                ) {
                    if (state.maestroBootstrapRunning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Bootstrapping /data/adb/maestro...")
                    } else {
                        Icon(Icons.Filled.Build, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Bootstrap & Take Over SU")
                    }
                }
            }

            MaestroSuSmartReinstallButton(
                state = state,
                onClick = onOpenReinstallMaestro
            )

            state.maestroBootstrapLog?.let { log ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF0A0F14),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = log,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = Color(0xFF6EE7B7),
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onCopyAsset("maestro_su/maestro_su.c", "maestro_su.c source") },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("copy_maestro_su_c_button")
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("maestro_su.c", maxLines = 1)
                }
                OutlinedButton(
                    onClick = { onCopyAsset("maestro_su/install_maestro_su.sh", "install_maestro_su.sh") },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("copy_maestro_install_sh_button")
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("install.sh", maxLines = 1)
                }
            }

            if (isRooted) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.VerifiedUser,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "maestro-su UID Policy (policies.conf)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = uidInput,
                        onValueChange = { uidInput = it.filter { ch -> ch.isDigit() } },
                        singleLine = true,
                        label = { Text("Linux UID (e.g. 2000)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            uidInput.toIntOrNull()?.let { onSetUidPolicy(it, true) }
                        },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Allow")
                    }
                }
                state.maestroPolicies.forEach { policy ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "UID ${policy.uid}",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily)
                        )
                        Switch(
                            checked = policy.allow,
                            onCheckedChange = { allow -> onSetUidPolicy(policy.uid, allow) }
                        )
                    }
                }
            }

            Text(
                text = "Note: An Android APK alone cannot self-escalate to uid=0 due to Linux nosuid & SELinux. Install the compiled maestro-su binary into boot/ramdisk (or bootstrap from an initial uid=0 shell) to run maestrod independently of Magisk.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
