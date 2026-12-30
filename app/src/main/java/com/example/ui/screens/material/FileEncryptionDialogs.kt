package com.example.ui.screens.material

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.repository.EncryptedFileHeader
import com.example.data.repository.EncryptionMethod
import com.example.data.repository.EncryptionSuccess
import com.example.data.repository.FileAccessBackend
import com.example.data.repository.FileEncryptionEngine
import com.example.data.repository.FileEntry
import com.example.data.repository.FileManagerEngine
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.launch

private enum class EncryptDialogStep {
    WARNING,
    CONFIGURE,
    RUNNING,
    DELETE_ORIGINAL_PROMPT
}

/**
 * Shared encryption dialog flow integrated into the EXISTING File Manager (Material & Award BIOS).
 * Steps: first-time warning -> method + password -> progress/ETA -> verify -> ask delete original.
 */
@Composable
fun FileEncryptDialog(
    targets: List<FileEntry>,
    activeBackend: FileAccessBackend,
    suPath: String?,
    encryptionWarningSeen: Boolean,
    onMarkWarningSeen: () -> Unit,
    onFinished: (message: String, shouldRefresh: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val blockedPath = remember(targets) {
        targets.firstOrNull { FileEncryptionEngine.isProtectedSystemPath(it.fullPath) }
    }

    var step by remember {
        mutableStateOf(
            if (encryptionWarningSeen) EncryptDialogStep.CONFIGURE else EncryptDialogStep.WARNING
        )
    }
    var method by remember { mutableStateOf(EncryptionMethod.AES_256_GCM) }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    var currentFileLabel by remember { mutableStateOf("") }
    var progressFraction by remember { mutableFloatStateOf(0f) }
    var etaLabel by remember { mutableStateOf<String?>(null) }
    var successes by remember { mutableStateOf<List<EncryptionSuccess>>(emptyList()) }
    var failures by remember { mutableStateOf<List<String>>(emptyList()) }

    if (blockedPath != null) {
        AlertDialog(
            onDismissRequest = onDismiss,
            icon = { Icon(Icons.Filled.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Protected System Path") },
            text = {
                Text("Refusing to encrypt ${blockedPath.fullPath}. System partitions (/system, /vendor, /boot, /data/adb, etc.) cannot be encrypted.")
            },
            confirmButton = {
                Button(onClick = onDismiss) { Text("OK") }
            }
        )
        return
    }

    when (step) {
        EncryptDialogStep.WARNING -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                icon = { Icon(Icons.Filled.Warning, contentDescription = null, tint = Color(0xFFF59E0B)) },
                title = { Text("Important Encryption Warning") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "If you forget password, file CANNOT be recovered.",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.error
                        )
                        Text(
                            text = "Rooting Maestro never stores your password, never logs it, and has no backdoor or recovery key. Encrypted files use PBKDF2-HMAC-SHA256 (120,000 iterations) with a random salt and IV per file.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            onMarkWarningSeen()
                            step = EncryptDialogStep.CONFIGURE
                        },
                        modifier = Modifier.testTag("enc_warning_continue")
                    ) { Text("I Understand") }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                }
            )
        }

        EncryptDialogStep.CONFIGURE -> {
            AlertDialog(
                onDismissRequest = {
                    password = ""
                    confirmPassword = ""
                    onDismiss()
                },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = if (targets.size == 1) "Encrypt File" else "Encrypt ${targets.size} Files",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                text = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (targets.size == 1) targets.first().name
                            else targets.joinToString(", ") { it.name },
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Encryption Method",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        EncryptionMethod.entries.forEach { option ->
                            val selected = method == option
                            Surface(
                                onClick = { method = option },
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                else MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("enc_method_${option.name.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(selected = selected, onClick = { method = option })
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (option.recommended) "${option.title} (Recommended)" else option.title,
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)
                                        )
                                        Text(
                                            text = option.subtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(2.dp))
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it; errorMsg = null },
                            label = { Text("Password") },
                            singleLine = true,
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(
                                        imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                        contentDescription = if (showPassword) "Hide password" else "Show password"
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("enc_password_input")
                        )
                        OutlinedTextField(
                            value = confirmPassword,
                            onValueChange = { confirmPassword = it; errorMsg = null },
                            label = { Text("Confirm Password") },
                            singleLine = true,
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("enc_confirm_password_input")
                        )
                        Text(
                            text = "Output: .maestro-enc • If you forget password, file CANNOT be recovered.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        errorMsg?.let { err ->
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val pwChars = password.toCharArray()
                            val cfChars = confirmPassword.toCharArray()
                            val validation = FileEncryptionEngine.validatePassword(pwChars, cfChars)
                            if (validation != null) {
                                pwChars.fill('\u0000')
                                cfChars.fill('\u0000')
                                errorMsg = validation
                                return@Button
                            }
                            cfChars.fill('\u0000')
                            password = ""
                            confirmPassword = ""
                            step = EncryptDialogStep.RUNNING

                            scope.launch {
                                val okList = mutableListOf<EncryptionSuccess>()
                                val failList = mutableListOf<String>()
                                try {
                                    targets.forEachIndexed { idx, entry ->
                                        currentFileLabel = "(${idx + 1}/${targets.size}) ${entry.name}"
                                        progressFraction = 0f
                                        etaLabel = null
                                        val res = FileEncryptionEngine.encryptWithBackend(
                                            context = context,
                                            sourcePath = entry.fullPath,
                                            password = pwChars,
                                            method = method,
                                            backend = activeBackend,
                                            suPath = suPath,
                                            onProgress = { prog ->
                                                val perFile = prog.fraction
                                                progressFraction = ((idx + perFile) / targets.size.coerceAtLeast(1)).coerceIn(0f, 1f)
                                                etaLabel = prog.etaSeconds?.let { if (it > 0) "ETA ${it}s" else "Verifying…" }
                                            }
                                        )
                                        res.fold(
                                            onSuccess = { okList += it },
                                            onFailure = { failList += "${entry.name}: ${it.message ?: "Encryption failed"}" }
                                        )
                                    }
                                } finally {
                                    pwChars.fill('\u0000')
                                }
                                successes = okList
                                failures = failList
                                if (okList.isNotEmpty()) {
                                    step = EncryptDialogStep.DELETE_ORIGINAL_PROMPT
                                } else {
                                    onFinished(
                                        failList.joinToString("\n").ifBlank { "Encryption failed. Originals untouched." },
                                        false
                                    )
                                }
                            }
                        },
                        modifier = Modifier.testTag("enc_start_button")
                    ) { Text("Encrypt") }
                },
                dismissButton = {
                    TextButton(onClick = {
                        password = ""
                        confirmPassword = ""
                        onDismiss()
                    }) { Text("Cancel") }
                }
            )
        }

        EncryptDialogStep.RUNNING -> {
            AlertDialog(
                onDismissRequest = {},
                title = { Text("Encrypting…") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(currentFileLabel, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        LinearProgressIndicator(
                            progress = { progressFraction },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${(progressFraction * 100).toInt()}%", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily))
                            Text(etaLabel ?: "Working…", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                },
                confirmButton = {}
            )
        }

        EncryptDialogStep.DELETE_ORIGINAL_PROMPT -> {
            AlertDialog(
                onDismissRequest = {
                    onFinished("Encrypted ${successes.size} file(s) to .maestro-enc. Originals kept.", true)
                },
                icon = { Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = Color(0xFF10B981)) },
                title = { Text("Header & Checksum Verified") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Encrypted & verified ${successes.size} file(s) using ${method.title}.",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                        if (failures.isNotEmpty()) {
                            Text(
                                text = "Failed (originals NOT deleted):\n${failures.joinToString("\n")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        Text(
                            text = "Delete original after encryption?",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "Only verified files will be removed if you tap YES.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            scope.launch {
                                var deletedCount = 0
                                successes.filter { it.headerVerified }.forEach { ok ->
                                    val r = FileManagerEngine.deleteItem(ok.sourcePath, isDirectory = false, backend = activeBackend, suPath = suPath)
                                    if (r.isSuccess) deletedCount++
                                }
                                onFinished("Encrypted ${successes.size} file(s). Deleted $deletedCount original(s).", true)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        modifier = Modifier.testTag("enc_delete_original_yes")
                    ) { Text("YES, Delete") }
                },
                dismissButton = {
                    OutlinedButton(
                        onClick = {
                            onFinished("Encrypted ${successes.size} file(s). Kept originals safe.", true)
                        },
                        modifier = Modifier.testTag("enc_delete_original_no")
                    ) { Text("NO, Keep") }
                }
            )
        }
    }
}

@Composable
fun FileDecryptDialog(
    entry: FileEntry,
    activeBackend: FileAccessBackend,
    suPath: String?,
    onFinished: (message: String, shouldRefresh: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var header by remember { mutableStateOf<EncryptedFileHeader?>(null) }
    var headerError by remember { mutableStateOf<String?>(null) }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var progressFraction by remember { mutableFloatStateOf(0f) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(entry.fullPath) {
        FileEncryptionEngine.readHeaderWithBackend(context, entry.fullPath, activeBackend, suPath).fold(
            onSuccess = { header = it },
            onFailure = { headerError = it.message ?: "Invalid encrypted file header." }
        )
    }

    AlertDialog(
        onDismissRequest = {
            if (!busy) {
                password = ""
                onDismiss()
            }
        },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.LockOpen, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Decrypt File", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = entry.name,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.SemiBold),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                header?.let { h ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Restores: ${h.originalFileName}", style = MaterialTheme.typography.labelSmall)
                            Text("Method: ${h.method.title} (${h.iterations} iter)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Original size: ${FileManagerEngine.formatBytes(h.originalSizeBytes)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                headerError?.let { err ->
                    Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                if (headerError == null) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it; errorMsg = null },
                        label = { Text("Password") },
                        singleLine = true,
                        enabled = !busy,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (showPassword) "Hide password" else "Show password"
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dec_password_input")
                    )
                }
                if (busy) {
                    LinearProgressIndicator(
                        progress = { progressFraction },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                errorMsg?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            if (headerError == null) {
                Button(
                    enabled = !busy && password.isNotEmpty(),
                    onClick = {
                        busy = true
                        errorMsg = null
                        val pwChars = password.toCharArray()
                        scope.launch {
                            try {
                                val res = FileEncryptionEngine.decryptWithBackend(
                                    context = context,
                                    encryptedPath = entry.fullPath,
                                    password = pwChars,
                                    backend = activeBackend,
                                    suPath = suPath,
                                    onProgress = { progressFraction = it.fraction }
                                )
                                res.fold(
                                    onSuccess = { ok ->
                                        password = ""
                                        onFinished("Decrypted ${ok.originalFileName} (checksum OK).", true)
                                    },
                                    onFailure = { err ->
                                        busy = false
                                        errorMsg = err.message ?: "Wrong password"
                                    }
                                )
                            } finally {
                                pwChars.fill('\u0000')
                            }
                        }
                    },
                    modifier = Modifier.testTag("dec_confirm_button")
                ) {
                    Icon(Icons.Filled.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (busy) "Decrypting…" else "Decrypt")
                }
            }
        },
        dismissButton = {
            TextButton(
                enabled = !busy,
                onClick = {
                    password = ""
                    onDismiss()
                }
            ) { Text("Cancel") }
        }
    )
}
