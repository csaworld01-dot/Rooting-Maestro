package com.example

import com.example.data.model.InstalledModule
import com.example.data.model.ModuleFilterMode
import com.example.data.repository.MaestroSuEngine
import com.example.data.repository.RootShellManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Release138bModuleManagerTest {

    private val sampleModules = listOf(
        InstalledModule("play_integrity", "Play Integrity Fix", "v18", "18", "chiteroman", "Fixes verdict", isDisabled = false, isMarkedForRemoval = false, hasUpdate = false),
        InstalledModule("adaway_hosts", "Systemless Hosts", "v1.0", "1", "Maestro", "Adblock hosts", isDisabled = true, isMarkedForRemoval = false, hasUpdate = false),
        InstalledModule("bad_mod", "Broken Font Pack", "v2.0", "2", "Someone", "Causes bootloop", isDisabled = false, isMarkedForRemoval = true, hasUpdate = false)
    )

    @Test
    fun resolveSafeModuleRootDir_allowsOnlyKnownDirs() {
        assertEquals(
            RootShellManager.DEFAULT_MODULE_DIR,
            RootShellManager.resolveSafeModuleRootDir("/data/adb/modules")
        )
        assertEquals(
            RootShellManager.DEFAULT_MODULE_DIR,
            RootShellManager.resolveSafeModuleRootDir("/data/adb/modules/")
        )
        assertEquals(
            MaestroSuEngine.MAESTRO_MODULES_DIR,
            RootShellManager.resolveSafeModuleRootDir("/data/adb/maestro/modules")
        )
        // Unsafe or unknown paths always fall back to default allowlisted dir
        assertEquals(
            RootShellManager.DEFAULT_MODULE_DIR,
            RootShellManager.resolveSafeModuleRootDir("/system/bin; rm -rf /")
        )
        assertEquals(
            RootShellManager.DEFAULT_MODULE_DIR,
            RootShellManager.resolveSafeModuleRootDir(null)
        )
    }

    @Test
    fun filterModules_filtersByModeCorrectly() {
        assertEquals(3, RootShellManager.filterModules(sampleModules, "", ModuleFilterMode.ALL).size)
        assertEquals(listOf("play_integrity"), RootShellManager.filterModules(sampleModules, "", ModuleFilterMode.ACTIVE).map { it.id })
        assertEquals(listOf("adaway_hosts"), RootShellManager.filterModules(sampleModules, "", ModuleFilterMode.DISABLED).map { it.id })
        assertEquals(listOf("bad_mod"), RootShellManager.filterModules(sampleModules, "", ModuleFilterMode.QUEUED).map { it.id })
    }

    @Test
    fun filterModules_searchesNameIdAuthorAndDescriptionCaseInsensitive() {
        assertEquals(listOf("adaway_hosts"), RootShellManager.filterModules(sampleModules, "maestro", ModuleFilterMode.ALL).map { it.id })
        assertEquals(listOf("bad_mod"), RootShellManager.filterModules(sampleModules, "BOOTLOOP", ModuleFilterMode.ALL).map { it.id })
        assertTrue(RootShellManager.filterModules(sampleModules, "nonexistent", ModuleFilterMode.ALL).isEmpty())
    }
}
