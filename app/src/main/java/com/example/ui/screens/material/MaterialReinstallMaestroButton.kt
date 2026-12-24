package com.example.ui.screens.material

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.MaestroSuInstallHealth
import com.example.data.model.RootStatusLevel
import com.example.data.repository.MaestroSuReleaseInstaller
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.MaestroUiState

internal val MaestroPartialOrange = Color(0xFFF59E0B)
internal val MaestroMissingRed = Color(0xFFEF4444)

internal fun shouldShowMaestroReinstallButton(
    status: RootStatusLevel,
    health: MaestroSuInstallHealth
): Boolean = status == RootStatusLevel.GRANTED && health != MaestroSuInstallHealth.COMPLETE

@Composable
internal fun shouldShowMaestroReinstallButton(state: MaestroUiState): Boolean =
    shouldShowMaestroReinstallButton(state.rootAccess.status, state.maestroSuHealth.health)

@Composable
internal fun MaestroSuSmartReinstallButton(
    state: MaestroUiState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!shouldShowMaestroReinstallButton(state)) return

    val report = state.maestroSuHealth
    val isPartial = report.health == MaestroSuInstallHealth.PARTIAL
    val containerColor = if (isPartial) MaestroPartialOrange else MaestroMissingRed
    val contentColor = if (isPartial) Color(0xFF1F1300) else Color.White
    val icon = if (isPartial) Icons.Filled.Warning else Icons.Filled.Error
    val titleText = if (isPartial) {
        "Re-install maestro-su (Partial)"
    } else {
        "Re-install maestro-su (Missing)"
    }
    val detailText = if (isPartial) {
        "Missing: ${report.missingComponents.joinToString(", ")}"
    } else {
        "maestro-su was not found — fetch standalone binary from GitHub Releases"
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Button(
            onClick = onClick,
            enabled = !state.maestroReinstallRunning,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = containerColor,
                contentColor = contentColor,
                disabledContainerColor = containerColor.copy(alpha = 0.5f),
                disabledContentColor = contentColor.copy(alpha = 0.7f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("reinstall_maestro_su_button")
        ) {
            if (state.maestroReinstallRunning) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = contentColor
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Re-installing maestro-su…",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = if (isPartial) "maestro-su partially installed" else "maestro-su completely missing",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = titleText,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1
                )
            }
        }
        Text(
            text = detailText,
            style = MaterialTheme.typography.labelSmall,
            color = containerColor,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
    }
}

@Composable
internal fun ReinstallMaestroSuDialog(
    state: MaestroUiState,
    onDismiss: () -> Unit,
    onFetchAndInstall: (String) -> Unit,
    onInstallBundled: () -> Unit,
    onCheckRoot: () -> Unit
) {
    val report = state.maestroSuHealth
    val isPartial = report.health == MaestroSuInstallHealth.PARTIAL
    val accentColor = if (isPartial) MaestroPartialOrange else MaestroMissingRed
    val buttonContentColor = if (isPartial) Color(0xFF1F1300) else Color.White
    val isRooted = state.rootAccess.status == RootStatusLevel.GRANTED
    val bundleBundled = state.maestroBundleInfo?.binaryBundled == true

    var repoInput by rememberSaveable { mutableStateOf(state.maestroGithubRepo) }
    LaunchedEffect(state.maestroGithubRepo) {
        if (repoInput.isBlank() && state.maestroGithubRepo.isNotBlank()) {
            repoInput = state.maestroGithubRepo
        }
    }
    val normalizedSlug = MaestroSuReleaseInstaller.normalizeRepoSlug(repoInput)
    val slugValid = MaestroSuReleaseInstaller.isValidRepoSlug(normalizedSlug)

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.CloudDownload,
                contentDescription = null,
                tint = accentColor
            )
        },
        title = {
            Text(
                text = if (isPartial) "Re-install maestro-su (Partial)" else "Re-install maestro-su (Missing)",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Fetches the standalone maestro-su artifact (maestro-su-standalone-binaries or maestro-su-<abi>) from your GitHub Releases or Pre-releases, verifies ELF magic & SHA-256 if published, and re-installs it cleanly.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // 4-component health checklist
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        MaestroComponentRow("maestro-su binary", report.binaryPresent)
                        MaestroComponentRow("maestrod daemon", report.daemonOnline)
                        MaestroComponentRow("/sbin/su symlink", report.sbinSuIsMaestro)
                        MaestroComponentRow("boot takeover hook", report.bootHookInstalled)
                    }
                }

                OutlinedTextField(
                    value = repoInput,
                    onValueChange = { repoInput = it },
                    enabled = !state.maestroReinstallRunning,
                    singleLine = true,
                    label = { Text("GitHub Repo (owner/repo or URL)") },
                    placeholder = { Text("e.g. username/RootingMaestro") },
                    supportingText = {
                        Text(
                            if (repoInput.isBlank() || slugValid) {
                                "Saved locally. Checks both Releases and Pre-releases."
                            } else {
                                "Format: owner/repo or https://github.com/owner/repo"
                            }
                        )
                    },
                    isError = repoInput.isNotBlank() && !slugValid,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reinstall_maestro_repo_input")
                )

                if (state.maestroReinstallRunning) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text(
                            text = state.maestroReinstallProgress ?: "Downloading standalone binary…",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                state.maestroReinstallError?.let { err ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaestroMissingRed.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, MaestroMissingRed.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = err,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }

                state.maestroReinstallLog?.let { log ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFF0A0F14),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = log,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = Color(0xFF6EE7B7),
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }

                if (bundleBundled && isRooted) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onInstallBundled()
                        },
                        enabled = !state.maestroReinstallRunning && !state.maestroBootstrapRunning,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("reinstall_maestro_bundled_button")
                    ) {
                        Icon(Icons.Filled.Inventory2, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Use Bundled APK Binary", maxLines = 1)
                    }
                }

                if (!isRooted) {
                    OutlinedButton(
                        onClick = onCheckRoot,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("reinstall_maestro_check_root_button")
                    ) {
                        Text("Check Root Access First", maxLines = 1)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onFetchAndInstall(repoInput) },
                enabled = isRooted && slugValid && !state.maestroReinstallRunning,
                colors = ButtonDefaults.buttonColors(
                    containerColor = accentColor,
                    contentColor = buttonContentColor
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("reinstall_maestro_confirm_button")
            ) {
                Text(if (state.maestroReinstallRunning) "Working…" else "Fetch & Re-install")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !state.maestroReinstallRunning,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("reinstall_maestro_cancel_button")
            ) {
                Text("Close")
            }
        }
    )
}

@Composable
private fun MaestroComponentRow(label: String, present: Boolean) {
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
                imageVector = if (present) Icons.Filled.CheckCircle else Icons.Filled.Error,
                contentDescription = if (present) "$label installed" else "$label missing",
                tint = if (present) Color(0xFF10B981) else MaestroMissingRed,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Text(
            text = if (present) "OK" else "MISSING",
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold
            ),
            color = if (present) Color(0xFF10B981) else MaestroMissingRed
        )
    }
}
