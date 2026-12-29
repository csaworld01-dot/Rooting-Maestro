package com.example

import com.example.data.model.ShizukuAccessState
import com.example.data.repository.FileAccessBackend
import com.example.data.repository.FileManagerEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FileManagerAndShizukuTest {

    @Test
    fun normalizeParentAndJoinPaths_handleEdgeCases() {
        assertEquals("/", FileManagerEngine.normalizePath(""))
        assertEquals("/", FileManagerEngine.normalizePath("///"))
        assertEquals("/data/adb/maestro", FileManagerEngine.normalizePath("/data//adb/./foo/../maestro/"))
        assertEquals("/storage/emulated", FileManagerEngine.parentPath("/storage/emulated/0"))
        assertEquals("/", FileManagerEngine.parentPath("/system"))
        assertEquals("/", FileManagerEngine.parentPath("/"))
        assertEquals("/data/adb/modules", FileManagerEngine.joinPath("/data/adb/", "modules"))
        assertEquals("/system", FileManagerEngine.joinPath("/", "system"))
    }

    @Test
    fun parseLsOutput_handlesToyboxBsdSpacesAndSymlinks() {
        val raw = """
            total 16
            drwxr-xr-x 2 root root 4096 2026-12-28 14:32 .
            drwxr-xr-x 4 root root 4096 2026-12-28 14:30 ..
            drwxr-xr-x 2 root root 4096 2026-12-28 14:32 My Mods
            -rw-r--r-- 1 root root 1280 2026-12-28 14:33 module.prop
            -rw------- 1 root root 64 Dec 28 14:35 .hidden.conf
            lrwxrwxrwx 1 root root 19 Dec 28  2025 su -> /data/adb/maestro/bin/maestro-su
        """.trimIndent()

        val parsed = FileManagerEngine.parseLsOutput(raw, "/data/adb")
        assertEquals(4, parsed.size)
        // Directories sorted first
        assertEquals("My Mods", parsed[0].name)
        assertTrue(parsed[0].isDirectory)
        assertEquals("/data/adb/My Mods", parsed[0].fullPath)

        val hidden = parsed.first { it.name == ".hidden.conf" }
        assertTrue(hidden.isHidden)
        assertEquals(64L, hidden.sizeBytes)

        val prop = parsed.first { it.name == "module.prop" }
        assertFalse(prop.isDirectory)
        assertEquals(1280L, prop.sizeBytes)
        assertTrue(FileManagerEngine.isTextPreviewable(prop.name, prop.sizeBytes))

        val link = parsed.first { it.name == "su" }
        assertTrue(link.isSymlink)
        assertEquals("/data/adb/maestro/bin/maestro-su", link.symlinkTarget)
    }

    @Test
    fun resolveBackend_prioritizesRootThenShizukuThenLocal() {
        assertEquals(
            FileAccessBackend.ROOT,
            FileManagerEngine.resolveBackend(FileAccessBackend.AUTO, rootGranted = true, shizukuReady = true)
        )
        assertEquals(
            FileAccessBackend.SHIZUKU,
            FileManagerEngine.resolveBackend(FileAccessBackend.AUTO, rootGranted = false, shizukuReady = true)
        )
        assertEquals(
            FileAccessBackend.LOCAL,
            FileManagerEngine.resolveBackend(FileAccessBackend.AUTO, rootGranted = false, shizukuReady = false)
        )
        assertEquals(
            FileAccessBackend.LOCAL,
            FileManagerEngine.resolveBackend(FileAccessBackend.SHIZUKU, rootGranted = true, shizukuReady = false)
        )
    }

    @Test
    fun textPreviewAndFormatBytes_behaveCorrectly() {
        assertTrue(FileManagerEngine.isTextPreviewable("build.prop", 4096))
        assertTrue(FileManagerEngine.isTextPreviewable("install.sh", 1024))
        assertFalse(FileManagerEngine.isTextPreviewable("boot.img", 1024))
        assertFalse(FileManagerEngine.isTextPreviewable("huge.log", FileManagerEngine.MAX_TEXT_PREVIEW_BYTES + 1L))
        assertEquals("512 B", FileManagerEngine.formatBytes(512))
        assertEquals("1.0 KB", FileManagerEngine.formatBytes(1024))
        assertEquals("1.50 MB", FileManagerEngine.formatBytes((1.5 * 1024 * 1024).toLong()))
    }

    @Test
    fun shizukuAccessState_reportsAccurateBadges() {
        assertEquals("NOT INSTALLED", ShizukuAccessState().badgeLabel)
        assertEquals("STOPPED", ShizukuAccessState(installed = true).badgeLabel)
        assertEquals("NO PERM", ShizukuAccessState(installed = true, binderAlive = true).badgeLabel)
        assertEquals(
            "READY (ADB)",
            ShizukuAccessState(installed = true, binderAlive = true, permissionGranted = true, serverUid = 2000).badgeLabel
        )
        val rootShz = ShizukuAccessState(installed = true, binderAlive = true, permissionGranted = true, serverUid = 0)
        assertEquals("READY (ROOT)", rootShz.badgeLabel)
        assertTrue(rootShz.isRootBacked)
        assertTrue(rootShz.isReady)
    }

    @Test
    fun lsTargetArg_appendsTrailingSlashOnlyForNonRoot() {
        assertEquals("/", FileManagerEngine.lsTargetArg("/"))
        assertEquals("/", FileManagerEngine.lsTargetArg("///"))
        assertEquals("/sdcard/", FileManagerEngine.lsTargetArg("/sdcard"))
        assertEquals("/data/adb/maestro/", FileManagerEngine.lsTargetArg("/data/adb/maestro/"))
    }

    @Test
    fun buildWriteTextScript_handlesEmptyTrailingNewlineExactBytesAndSentinelCollision() {
        assertEquals(": > '/data/adb/test.conf'", FileManagerEngine.buildWriteTextScript("/data/adb/test.conf", ""))

        val withNewline = FileManagerEngine.buildWriteTextScript("/data/adb/test.conf", "hello\n")
        assertTrue(withNewline.startsWith("cat <<'MAESTRO_FILE_EOF' > '/data/adb/test.conf'\n"))
        assertTrue(withNewline.contains("hello\nMAESTRO_FILE_EOF\n"))
        assertFalse(withNewline.contains("head -c"))

        val noNewline = FileManagerEngine.buildWriteTextScript("/data/adb/test.conf", "café")
        val utf8Bytes = "café".toByteArray(Charsets.UTF_8).size
        assertTrue(noNewline.startsWith("cat <<'MAESTRO_FILE_EOF' | head -c $utf8Bytes > '/data/adb/test.conf'\n"))
        assertTrue(noNewline.contains("café\nMAESTRO_FILE_EOF\n"))

        val collision = FileManagerEngine.buildWriteTextScript("/data/adb/test.conf", "line\nMAESTRO_FILE_EOF\n")
        assertTrue(collision.startsWith("cat <<'MAESTRO_FILE_EOF_X' > '/data/adb/test.conf'\n"))
        assertTrue(collision.endsWith("MAESTRO_FILE_EOF_X\n"))
    }

    @Test
    fun criticalDeleteDirs_includesProtectedSystemAndStorageRoots() {
        assertTrue("/" in FileManagerEngine.CRITICAL_DELETE_DIRS)
        assertTrue("/system" in FileManagerEngine.CRITICAL_DELETE_DIRS)
        assertTrue("/vendor" in FileManagerEngine.CRITICAL_DELETE_DIRS)
        assertTrue("/data/adb" in FileManagerEngine.CRITICAL_DELETE_DIRS)
        assertTrue("/storage/emulated/0" in FileManagerEngine.CRITICAL_DELETE_DIRS)
    }
}
