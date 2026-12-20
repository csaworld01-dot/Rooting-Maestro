package com.example.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import com.example.data.model.MaterialDarkPref
import com.example.data.model.UiDesignMode
import com.example.ui.screens.bios.AwardBiosRootShell
import com.example.ui.screens.material.MaterialMaestroApp
import com.example.ui.theme.RootingMaestroTheme
import com.example.ui.viewmodel.MaestroUiEvent
import com.example.ui.viewmodel.MaestroViewModel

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

    val openImagePicker: () -> Unit = {
        imagePickerLauncher.launch(arrayOf("*/*"))
    }

    // Keep system status/nav bar icon luminance crisp for BOTH light M3, dark M3, and blue Award BIOS
    val isDarkSystemBars = when (state.designMode) {
        UiDesignMode.AWARD_BIOS -> true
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
                        message = "Copied: ${event.command}",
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
            }
        }
    }

    RootingMaestroTheme(darkPref = state.darkPref) {
        Crossfade(
            targetState = state.designMode,
            animationSpec = tween(durationMillis = 220),
            label = "design_mode_switch"
        ) { mode ->
            when (mode) {
                UiDesignMode.MATERIAL3 -> MaterialMaestroApp(
                    state = state,
                    viewModel = viewModel,
                    snackbarHostState = snackbarHostState,
                    onPickImageFile = openImagePicker
                )
                UiDesignMode.AWARD_BIOS -> AwardBiosRootShell(
                    state = state,
                    viewModel = viewModel,
                    snackbarHostState = snackbarHostState,
                    onPickImageFile = openImagePicker
                )
            }
        }
    }
}
