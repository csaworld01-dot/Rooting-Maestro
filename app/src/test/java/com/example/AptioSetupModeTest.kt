package com.example

import com.example.data.model.RootEngine
import com.example.data.model.ShellExecutionBackend
import com.example.data.model.UiDesignMode
import com.example.data.model.UserRole
import com.example.ui.screens.aptio.AptioDialogType
import com.example.ui.screens.aptio.AptioMenuBuilder
import com.example.ui.screens.aptio.AptioTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AptioSetupModeTest {

    @Test
    fun uiDesignMode_includesAptioAndRoundTripsIds() {
        assertEquals(3, UiDesignMode.entries.size)
        UiDesignMode.entries.forEach { mode ->
            assertEquals(mode, UiDesignMode.fromId(mode.id))
        }
        assertEquals(UiDesignMode.APTIO_BIOS, UiDesignMode.fromId("aptio_bios"))
        assertEquals(UiDesignMode.MATERIAL3, UiDesignMode.fromId("nonexistent"))
    }

    @Test
    fun aptioTabs_matchExactFiveTopLevelTabs() {
        assertEquals(
            listOf("Main", "Advanced", "Boot", "Security", "Save & Exit"),
            AptioTab.entries.map { it.label }
        )
    }

    @Test
    fun aptioCycleHelpers_wrapAroundCleanly() {
        assertEquals(UserRole.TECHNICIAN, AptioMenuBuilder.nextRole(UserRole.EXPERIENCED))
        assertEquals(UserRole.BEGINNER, AptioMenuBuilder.nextRole(UserRole.TECHNICIAN))
        assertEquals(RootEngine.KERNELSU, AptioMenuBuilder.nextEngine(RootEngine.MAGISK))
        assertEquals(RootEngine.APATCH, AptioMenuBuilder.nextEngine(RootEngine.KERNELSU))
        assertEquals(RootEngine.MAGISK, AptioMenuBuilder.nextEngine(RootEngine.APATCH))
        assertEquals(UiDesignMode.AWARD_BIOS, AptioMenuBuilder.nextDesignMode(UiDesignMode.MATERIAL3))
        assertEquals(UiDesignMode.APTIO_BIOS, AptioMenuBuilder.nextDesignMode(UiDesignMode.AWARD_BIOS))
        assertEquals(UiDesignMode.MATERIAL3, AptioMenuBuilder.nextDesignMode(UiDesignMode.APTIO_BIOS))
        assertEquals(
            ShellExecutionBackend.ROOT,
            AptioMenuBuilder.nextShellBackend(ShellExecutionBackend.AUTO)
        )
    }

    @Test
    fun aptioDialogs_includeSaveAndExitPrompt() {
        assertTrue(AptioDialogType.SAVE_AND_EXIT.prompt.contains("Save configuration and exit?"))
    }
}
