package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.example.data.model.DeviceReadinessReport
import com.example.ui.screens.aptio.AptioSetupShell
import com.example.ui.viewmodel.MaestroUiState
import com.example.ui.viewmodel.MaestroViewModel
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AptioOrientationLayoutTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleState(): MaestroUiState = MaestroUiState(
        deviceReport = DeviceReadinessReport(
            manufacturer = "TestOEM",
            model = "TestPhone",
            deviceCode = "testdev",
            androidVersion = "12",
            sdkInt = 31,
            securityPatch = "2024-01-05",
            primaryAbi = "arm64-v8a",
            supportedAbis = "arm64-v8a",
            bootloaderVersion = "BL-1234",
            kernelVersion = "5.15.74-android12",
            buildTags = "release-keys",
            buildType = "user",
            hardware = "Snapdragon 8 Gen 2",
            totalRamMb = 8192L,
            totalStorageGb = 128.0,
            freeStorageGb = 64.0,
            likelyTargetPartition = "init_boot",
            targetPartitionReason = "GKI 5.15",
            suBinaryDetected = false,
            testKeysBuild = false,
            specs = emptyList()
        )
    )

    @Test
    @Config(qualifiers = "w360dp-h800dp-xxhdpi")
    fun portraitLayout_rendersFullTextAndNoOverlap() {
        val vm = MaestroViewModel(RuntimeEnvironment.getApplication())
        composeRule.setContent {
            Box(modifier = Modifier.requiredSize(width = 360.dp, height = 800.dp)) {
                AptioSetupShell(
                    state = sampleState(),
                    viewModel = vm,
                    onPickImageFile = {},
                    onPickModuleZip = {}
                )
            }
        }
        composeRule.onNodeWithTag("aptio_portrait_layout").assertIsDisplayed()
        composeRule.onNodeWithText("Aptio Setup Utility - Copyright (C) 2012 American Megatrends, Inc.").assertIsDisplayed()
        composeRule.onNodeWithText("Change Option").assertIsDisplayed()
        composeRule.onNodeWithText("Optimized Defaults").assertIsDisplayed()
        composeRule.onNodeWithText("Change Opt.").assertDoesNotExist()
        composeRule.onNodeWithText("12 (API 31)").assertIsDisplayed()

        val bodyBounds = composeRule.onNodeWithTag("aptio_split_body").getUnclippedBoundsInRoot()
        val keyBarBounds = composeRule.onNodeWithTag("aptio_key_bar").getUnclippedBoundsInRoot()
        val footerBounds = composeRule.onNodeWithTag("aptio_footer_bar").getUnclippedBoundsInRoot()
        assertTrue(
            "Split body bottom (${bodyBounds.bottom}) must sit strictly above key bar top (${keyBarBounds.top}) in portrait",
            bodyBounds.bottom <= keyBarBounds.top + 1.dp
        )
        assertTrue(
            "Key bar bottom (${keyBarBounds.bottom}) must sit strictly above footer top (${footerBounds.top}) in portrait",
            keyBarBounds.bottom <= footerBounds.top + 1.dp
        )
    }

    @Test
    @Config(qualifiers = "w800dp-h360dp-land-xxhdpi")
    fun landscapeLayout_usesDedicatedLayoutWithNoOverlapOrClipping() {
        val vm = MaestroViewModel(RuntimeEnvironment.getApplication())
        composeRule.setContent {
            Box(modifier = Modifier.requiredSize(width = 800.dp, height = 360.dp)) {
                AptioSetupShell(
                    state = sampleState(),
                    viewModel = vm,
                    onPickImageFile = {},
                    onPickModuleZip = {}
                )
            }
        }
        composeRule.onNodeWithTag("aptio_landscape_layout").assertIsDisplayed()
        composeRule.onNodeWithTag("aptio_tab_main").assertIsDisplayed()
        composeRule.onNodeWithTag("aptio_tab_advanced").assertIsDisplayed()
        composeRule.onNodeWithTag("aptio_tab_boot").assertIsDisplayed()
        composeRule.onNodeWithTag("aptio_tab_security").assertIsDisplayed()
        composeRule.onNodeWithTag("aptio_tab_save_exit").assertIsDisplayed()

        composeRule.onNodeWithText("Aptio Setup Utility - Copyright (C) 2012 American Megatrends, Inc.").assertIsDisplayed()
        composeRule.onNodeWithText("Change Option").assertIsDisplayed()
        composeRule.onNodeWithText("Optimized Defaults").assertIsDisplayed()
        composeRule.onNodeWithText("Change Opt.").assertDoesNotExist()
        composeRule.onNodeWithText("12 (API 31)").assertIsDisplayed()

        composeRule.onNodeWithTag("aptio_key_f1").assertIsDisplayed()
        composeRule.onNodeWithTag("aptio_key_f9").assertIsDisplayed()
        composeRule.onNodeWithTag("aptio_key_enter").assertIsDisplayed()
        composeRule.onNodeWithTag("aptio_key_esc").assertIsDisplayed()
        composeRule.onNodeWithTag("aptio_key_f10").assertIsDisplayed()

        val bodyBounds = composeRule.onNodeWithTag("aptio_split_body").getUnclippedBoundsInRoot()
        val keyBarBounds = composeRule.onNodeWithTag("aptio_key_bar").getUnclippedBoundsInRoot()
        val footerBounds = composeRule.onNodeWithTag("aptio_footer_bar").getUnclippedBoundsInRoot()
        assertTrue(
            "Landscape split body bottom (${bodyBounds.bottom}) must not overlap key bar top (${keyBarBounds.top})",
            bodyBounds.bottom <= keyBarBounds.top + 1.dp
        )
        assertTrue(
            "Landscape key bar bottom (${keyBarBounds.bottom}) must not overlap footer top (${footerBounds.top})",
            keyBarBounds.bottom <= footerBounds.top + 1.dp
        )
    }

    @Test
    @Config(qualifiers = "w800dp-h800dp-xxhdpi")
    fun orientationSwitch_preservesActiveTabAndSelection() {
        val vm = MaestroViewModel(RuntimeEnvironment.getApplication())
        val landscape = mutableStateOf(false)
        composeRule.setContent {
            val w = if (landscape.value) 800.dp else 360.dp
            val h = if (landscape.value) 360.dp else 800.dp
            Box(modifier = Modifier.requiredSize(width = w, height = h)) {
                AptioSetupShell(
                    state = sampleState(),
                    viewModel = vm,
                    onPickImageFile = {},
                    onPickModuleZip = {}
                )
            }
        }
        composeRule.onNodeWithTag("aptio_portrait_layout").assertIsDisplayed()
        composeRule.onNodeWithTag("aptio_tab_advanced").performClick()
        composeRule.onNodeWithText("Root Status").assertIsDisplayed()

        composeRule.runOnIdle { landscape.value = true }
        composeRule.onNodeWithTag("aptio_landscape_layout").assertIsDisplayed()
        composeRule.onNodeWithText("Root Status").assertIsDisplayed()
        val tabBounds = composeRule.onNodeWithTag("aptio_tab_advanced").getUnclippedBoundsInRoot()
        assertTrue("Advanced tab should remain rendered with positive width", (tabBounds.right - tabBounds.left) > 0.dp)
    }
}
