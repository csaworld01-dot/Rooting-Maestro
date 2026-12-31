package com.example.ui

import android.Manifest
import android.app.Activity
import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.example.data.model.MaterialDarkPref
import com.example.data.model.UiDesignMode
import com.example.data.repository.MaestroStorage
import com.example.ui.screens.aptio.AptioSetupShell
import com.example.ui.screens.bios.AwardBiosRootShell
import com.example.ui.screens.material.MaterialMaestroApp
import com.example.ui.screens.material.SetupWizardScreen
import com.example.ui.theme.RootingMaestroTheme
import com.example.ui.viewmodel.MaestroUiEvent
import com.example.ui.viewmodel.MaestroViewModel
import java.io.File

@Composable
fun RootingMaestroApp(viewModel: MaestroViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val view = LocalView.current

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.inspectBootImage(uri)
        }
    }

    val moduleZipPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.inspectModuleZip(uri)
        }
    }

    val backupPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.importBackup(uri)
        }
    }

    val labBackupVerifyLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.verifyLabBackupArchive(uri, resolveUriDisplayName(context, uri, "backup.zip"))
        }
    }

    val labModuleInspectLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.inspectLabModulePackage(uri, resolveUriDisplayName(context, uri, "module.zip"))
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    LaunchedEffect(Unit) {
        SuperuserPromptNotifier.ensureChannel(context)
    }

    LaunchedEffect(state.settingsLoaded, state.setupDone) {
        if (state.settingsLoaded && state.setupDone && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val openImagePicker: () -> Unit = {
        imagePickerLauncher.launch(arrayOf("*/*"))
    }

    val openModuleZipPicker: () -> Unit = {
        moduleZipPickerLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*"))
    }

    val openBackupZipPicker: () -> Unit = {
        backupPickerLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*"))
    }

    val openLabBackupVerifyPicker: () -> Unit = {
        labBackupVerifyLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*"))
    }

    val openLabModuleInspectPicker: () -> Unit = {
        labModuleInspectLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*"))
    }

    // Keep system status/nav bar icon luminance crisp for BOTH light M3, dark M3, and blue Award BIOS
    val isDarkSystemBars = when (state.designMode) {
        UiDesignMode.AWARD_BIOS, UiDesignMode.APTIO_BIOS -> true
        UiDesignMode.MATERIAL3 -> when (state.darkPref) {
            MaterialDarkPref.DARK -> true
            MaterialDarkPref.LIGHT -> false
            MaterialDarkPref.SYSTEM -> isSystemInDarkTheme()
        }
    }
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !isDarkSystemBars
            insetsController.isAppearanceLightNavigationBars = !isDarkSystemBars
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is MaestroUiEvent.CopyCommand -> {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    clipboard?.setPrimaryClip(ClipData.newPlainText(event.label, event.command))
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(
                        message = "Copied: ${event.label}",
                        duration = SnackbarDuration.Short
                    )
                }
                is MaestroUiEvent.ShowMessage -> {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(
                        message = event.message,
                        duration = SnackbarDuration.Short
                    )
                }
                is MaestroUiEvent.ShowToast -> {
                    Toast.makeText(context, event.message, Toast.LENGTH_LONG).show()
                }
                is MaestroUiEvent.OpenUrl -> {
                    runCatching {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(event.url)).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(intent)
                    }.onFailure {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar(
                            message = "No browser app available to open link",
                            duration = SnackbarDuration.Short
                        )
                    }
                }
                is MaestroUiEvent.DownloadFile -> {
                    val primaryDownloadDir = File(MaestroStorage.DOWNLOADS_DIR)
                    val useMaestroMedia = MaestroStorage.probeWritable(primaryDownloadDir)
                    val safeName = event.fileName.replace(Regex("[/\\\\]"), "_").ifBlank { "download.bin" }
                    val destLabel = if (useMaestroMedia) {
                        "Android/media/com.aistudio.rootingmaestro.xkmvqp/downloads/$safeName"
                    } else {
                        "Downloads/$safeName (fallback: Android/media not writable)"
                    }
                    val queued = runCatching {
                        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
                            ?: error("DownloadManager unavailable")
                        val request = DownloadManager.Request(Uri.parse(event.url)).apply {
                            setTitle(event.title)
                            setDescription("Downloading $safeName")
                            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                            if (useMaestroMedia) {
                                setDestinationUri(Uri.fromFile(File(primaryDownloadDir, safeName)))
                            } else {
                                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, safeName)
                            }
                            setAllowedOverMetered(true)
                            setAllowedOverRoaming(true)
                        }
                        dm.enqueue(request)
                    }.isSuccess

                    snackbarHostState.currentSnackbarData?.dismiss()
                    if (queued) {
                        snackbarHostState.showSnackbar(
                            message = "Downloading to $destLabel",
                            duration = SnackbarDuration.Short
                        )
                    } else {
                        // Fallback cleanly to browser direct download link
                        runCatching {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(event.url)).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        }.onFailure {
                            snackbarHostState.showSnackbar(
                                message = "Unable to start download. Copy direct link instead.",
                                duration = SnackbarDuration.Short
                            )
                        }
                    }
                }
            }
        }
    }

    RootingMaestroTheme(darkPref = state.darkPref) {
        when {
            !state.settingsLoaded -> Surface(
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier.fillMaxSize()
            ) { Box(Modifier.fillMaxSize()) }
            !state.setupDone -> SetupWizardScreen(
                state = state,
                onSelectUserRole = viewModel::setUserRole,
                onRefreshDevice = viewModel::refreshDeviceInfo,
                onFinishSetup = viewModel::completeSetupWizard
            )
            state.designMode == UiDesignMode.APTIO_BIOS -> AptioSetupShell(
                state = state,
                viewModel = viewModel,
                onPickImageFile = openImagePicker,
                onPickModuleZip = openModuleZipPicker,
                onPickBackupZip = openBackupZipPicker,
                onPickBackupToVerify = openLabBackupVerifyPicker,
                onPickModuleToInspect = openLabModuleInspectPicker
            )
            else -> Crossfade(
                targetState = state.designMode,
                animationSpec = tween(durationMillis = 220),
                label = "design_mode_switch"
            ) { mode ->
                when (mode) {
                    UiDesignMode.MATERIAL3 -> MaterialMaestroApp(
                        state = state,
                        viewModel = viewModel,
                        snackbarHostState = snackbarHostState,
                        onPickImageFile = openImagePicker,
                        onPickModuleZip = openModuleZipPicker,
                        onPickBackupZip = openBackupZipPicker,
                        onPickBackupToVerify = openLabBackupVerifyPicker,
                        onPickModuleToInspect = openLabModuleInspectPicker
                    )
                    UiDesignMode.AWARD_BIOS -> AwardBiosRootShell(
                        state = state,
                        viewModel = viewModel,
                        snackbarHostState = snackbarHostState,
                        onPickImageFile = openImagePicker,
                        onPickModuleZip = openModuleZipPicker,
                        onPickBackupZip = openBackupZipPicker,
                        onPickBackupToVerify = openLabBackupVerifyPicker,
                        onPickModuleToInspect = openLabModuleInspectPicker
                    )
                    UiDesignMode.APTIO_BIOS -> Unit
                }
            }
        }
    }
}

private fun resolveUriDisplayName(context: Context, uri: Uri, fallback: String): String =
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0)?.takeIf { it.isNotBlank() } else null
        }
    }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: fallback
