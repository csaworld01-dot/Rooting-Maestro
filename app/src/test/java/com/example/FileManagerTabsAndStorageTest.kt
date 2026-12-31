package com.example

import com.example.data.repository.FileAccessBackend
import com.example.data.repository.FileManagerTabController
import com.example.data.repository.LiveLogViewerEngine
import com.example.data.repository.MaestroStorage
import com.example.data.repository.PartitionVaultManager
import com.example.data.repository.SystemPropTweaker
import com.example.data.repository.SystemSnapshotEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FileManagerTabsAndStorageTest {

    @Test
    fun folderDisplayName_formatsRootAndNestedPaths() {
        assertEquals("/", FileManagerTabController.folderDisplayName("/"))
        assertEquals("com.aistudio.rootingmaestro.xkmvqp", FileManagerTabController.folderDisplayName(MaestroStorage.BASE_DIR))
        assertEquals("Download", FileManagerTabController.folderDisplayName("/storage/emulated/0/Download/"))
    }

    @Test
    fun tabController_supportsIndependentStateHistoryScrollDuplicateAndReset() {
        val home = MaestroStorage.BASE_DIR
        var state = FileManagerTabController.initial(home)
        assertEquals(1, state.tabs.size)
        assertEquals(home, state.activeTab.path)

        // Navigate tab 1 and set its own mode & scroll offset
        state = FileManagerTabController.navigateTo(state, 1L, "/system")
        state = FileManagerTabController.navigateTo(state, 1L, "/system/bin")
        state = FileManagerTabController.setBackend(state, 1L, FileAccessBackend.SHIZUKU)
        state = FileManagerTabController.setScrollOffset(state, 1L, 420)
        assertTrue(state.activeTab.canGoBack)
        assertFalse(state.activeTab.canGoForward)

        // Open new tab: must start at SAME path & backend as current tab
        state = FileManagerTabController.openNewTab(state)
        assertEquals(2, state.tabs.size)
        assertEquals(2L, state.activeTabId)
        assertEquals("/system/bin", state.activeTab.path)
        assertEquals(FileAccessBackend.SHIZUKU, state.activeTab.preferredBackend)

        // Navigate tab 2 independently without affecting tab 1
        state = FileManagerTabController.navigateTo(state, 2L, "/data/adb")
        state = FileManagerTabController.setBackend(state, 2L, FileAccessBackend.ROOT)
        val tab1 = state.tabs.first { it.id == 1L }
        assertEquals("/system/bin", tab1.path)
        assertEquals(FileAccessBackend.SHIZUKU, tab1.preferredBackend)
        assertEquals(420, tab1.scrollOffsetPx)

        // Back / forward on tab 1
        state = FileManagerTabController.selectTab(state, 1L)
        state = FileManagerTabController.goBack(state, 1L)
        assertEquals("/system", state.activeTab.path)
        assertTrue(state.activeTab.canGoForward)
        state = FileManagerTabController.goForward(state, 1L)
        assertEquals("/system/bin", state.activeTab.path)

        // Navigate from back state truncates forward history
        state = FileManagerTabController.goBack(state, 1L)
        state = FileManagerTabController.navigateTo(state, 1L, "/vendor")
        assertFalse(state.activeTab.canGoForward)
        assertEquals(listOf(home, "/system", "/vendor"), state.activeTab.history)

        // Duplicate tab preserves full state & places copy adjacent
        state = FileManagerTabController.setScrollOffset(state, 1L, 180)
        state = FileManagerTabController.duplicateTab(state, 1L)
        assertEquals(3, state.tabs.size)
        assertEquals(3L, state.activeTabId)
        assertEquals("/vendor", state.activeTab.path)
        assertEquals(FileAccessBackend.SHIZUKU, state.activeTab.preferredBackend)
        assertEquals(180, state.activeTab.scrollOffsetPx)
        assertEquals(listOf(1L, 3L, 2L), state.tabs.map { it.id })

        // Closing tabs down to 1 resets the final tab to home instead of removing it
        state = FileManagerTabController.closeTab(state, 3L, home)
        assertEquals(2, state.tabs.size)
        state = FileManagerTabController.closeTab(state, 2L, home)
        assertEquals(1, state.tabs.size)
        state = FileManagerTabController.closeTab(state, 1L, home)
        assertEquals(1, state.tabs.size)
        assertEquals(home, state.activeTab.path)
        assertEquals(listOf(home), state.activeTab.history)
        assertEquals(0, state.activeTab.scrollOffsetPx)
    }

    @Test
    fun storagePaths_allPointToAndroidMediaComRootingMaestro() {
        val base = "/storage/emulated/0/Android/media/com.aistudio.rootingmaestro.xkmvqp"
        assertEquals(base, MaestroStorage.BASE_DIR)
        assertEquals(listOf("backups", "exports", "logs", "snapshots", "maestro-su", "downloads"), MaestroStorage.ALL_SUBDIRS)
        assertEquals("$base/backups", PartitionVaultManager.BACKUP_DIR)
        assertEquals("$base/backups", SystemPropTweaker.BACKUP_DIR)
        assertEquals("$base/snapshots", SystemSnapshotEngine.EXPORT_DIR)
        assertEquals("$base/logs", LiveLogViewerEngine.EXPORT_DIR)
        assertEquals("$base/maestro-su", MaestroStorage.MAESTRO_SU_DIR)
        assertEquals("$base/downloads", MaestroStorage.DOWNLOADS_DIR)
    }

    @Test
    fun resolveTargetSubdirForLegacyPath_routesSubfoldersAndLooseFiles() {
        assertEquals("backups", MaestroStorage.resolveTargetSubdirForLegacyPath("backups/boot.img"))
        assertEquals("logs", MaestroStorage.resolveTargetSubdirForLegacyPath("logs/logcat.txt"))
        assertEquals("snapshots", MaestroStorage.resolveTargetSubdirForLegacyPath("snapshots/s1.json"))
        assertEquals("maestro-su", MaestroStorage.resolveTargetSubdirForLegacyPath("maestro-su/maestro-su-arm64"))
        assertEquals("downloads", MaestroStorage.resolveTargetSubdirForLegacyPath("downloads/mod.zip"))
        assertEquals("exports", MaestroStorage.resolveTargetSubdirForLegacyPath("report.txt"))
        assertEquals("backups", MaestroStorage.resolveTargetSubdirForLegacyPath("boot.img", defaultSubdir = "backups"))
    }

    @Test
    fun moveFileSafely_movesFileWithoutLeavingSourceAndAvoidsCollisions() {
        val tempRoot = File(System.getProperty("java.io.tmpdir"), "maestro_storage_test_${System.nanoTime()}")
        try {
            val srcDir = File(tempRoot, "old").apply { mkdirs() }
            val dstDir = File(tempRoot, "new").apply { mkdirs() }

            val src1 = File(srcDir, "test.txt").apply { writeText("hello-maestro") }
            val dst1 = File(dstDir, "test.txt")
            assertTrue(MaestroStorage.moveFileSafely(src1, dst1))
            assertFalse(src1.exists())
            assertTrue(dst1.exists())
            assertEquals("hello-maestro", dst1.readText())

            // Collision with different content preserves both files
            val src2 = File(srcDir, "test.txt").apply { writeText("different-content-payload") }
            assertTrue(MaestroStorage.moveFileSafely(src2, dst1))
            assertFalse(src2.exists())
            assertEquals("hello-maestro", dst1.readText())
            val collided = File(dstDir, "test_1.txt")
            assertTrue(collided.exists())
            assertEquals("different-content-payload", collided.readText())
        } finally {
            tempRoot.deleteRecursively()
        }
    }
}
