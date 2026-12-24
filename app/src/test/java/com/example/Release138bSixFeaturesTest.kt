package com.example

import com.example.data.model.PartitionBackupEntry
import com.example.data.repository.KernelSelinuxInspector
import com.example.data.repository.LiveLogViewerEngine
import com.example.data.repository.LogFilter
import com.example.data.repository.PartitionVaultManager
import com.example.data.repository.RootDebloaterManager
import com.example.data.repository.SelinuxMode
import com.example.data.repository.SuBinaryDiagnostic
import com.example.data.repository.SuBinaryType
import com.example.data.repository.SuConflictDoctor
import com.example.data.repository.SystemPropTweaker
import com.example.data.repository.shellSingleQuote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Release138bSixFeaturesTest {

    @Test
    fun partitionVault_verifiesSizeAndResolvesLegacyOrNewPaths() {
        assertTrue(PartitionVaultManager.isSizeVerified(67108864L, 67108864L))
        assertFalse(PartitionVaultManager.isSizeVerified(67108864L, 1024L))
        assertFalse(PartitionVaultManager.isSizeVerified(67108864L, 0L))
        assertTrue(PartitionVaultManager.isSizeVerified(0L, 4096L))

        val newEntry = PartitionBackupEntry(
            fileName = "boot_a_stock_dev_20261223_120000.img",
            filePath = "${PartitionVaultManager.BACKUP_DIR}/boot_a_stock_dev_20261223_120000.img",
            partitionName = "boot_a",
            sizeBytes = 1024L,
            sha256 = "",
            modifiedEpochSec = 1L
        )
        assertEquals(newEntry.filePath, PartitionVaultManager.resolveSafeBackupPath(newEntry))

        val legacyEntry = newEntry.copy(
            filePath = "${PartitionVaultManager.LEGACY_BACKUP_DIR}/${newEntry.fileName}"
        )
        assertEquals(legacyEntry.filePath, PartitionVaultManager.resolveSafeBackupPath(legacyEntry))

        val badEntry = newEntry.copy(fileName = "../evil.img")
        assertNull(PartitionVaultManager.resolveSafeBackupPath(badEntry))
    }

    @Test
    fun kernelInspector_parsesSelinuxAndSnapshot() {
        assertEquals(SelinuxMode.ENFORCING, KernelSelinuxInspector.parseSelinuxMode("Enforcing"))
        assertEquals(SelinuxMode.ENFORCING, KernelSelinuxInspector.parseSelinuxMode("1"))
        assertEquals(SelinuxMode.PERMISSIVE, KernelSelinuxInspector.parseSelinuxMode("Permissive"))
        assertEquals(SelinuxMode.PERMISSIVE, KernelSelinuxInspector.parseSelinuxMode("0"))
        assertEquals(SelinuxMode.UNKNOWN, KernelSelinuxInspector.parseSelinuxMode(""))

        val raw = """
            SELINUX=Enforcing
            UNAME=Linux localhost 6.1.75-android14 #1 SMP PREEMPT
            AVB_DEV=unlocked
            VBOOT=orange
            VERITY=enforcing
            PROP|ro.build.display.id=UP1A.231005.007
            PROP|ro.product.device=lynx
        """.trimIndent()
        val snap = KernelSelinuxInspector.parseSnapshotOutput(raw, withRoot = true)
        assertEquals(SelinuxMode.ENFORCING, snap.selinuxMode)
        assertEquals("unlocked", snap.avbDeviceState)
        assertEquals("orange", snap.verifiedBootState)
        assertEquals("enforcing", snap.dmVerityMode)
        assertEquals(2, snap.buildProperties.size)
        assertTrue(snap.inspectedWithRoot)
    }

    @Test
    fun debloater_validatesPackagesTagsBloatAndParsesPmList() {
        assertTrue(RootDebloaterManager.isValidPackageName("com.facebook.katana"))
        assertFalse(RootDebloaterManager.isValidPackageName("com.bad;rm -rf /"))
        assertTrue(RootDebloaterManager.isLikelyBloatware("com.xiaomi.mipicks"))
        assertFalse(RootDebloaterManager.isLikelyBloatware("com.android.settings"))

        val pmOut = """
            package:com.android.settings
            package:com.facebook.services
            package:invalid;injection
        """.trimIndent()
        val parsed = RootDebloaterManager.parsePackageList(pmOut)
        assertEquals(setOf("com.android.settings", "com.facebook.services"), parsed)
    }

    @Test
    fun propTweaker_validatesKeysEscapesAndParsesGetprop() {
        assertTrue(SystemPropTweaker.isValidPropKey("persist.sys.timezone"))
        assertFalse(SystemPropTweaker.isValidPropKey("bad key;id"))
        assertEquals("'a'\\''b'", shellSingleQuote("a'b"))

        val raw = """
            [ro.product.model]: [Pixel 8]
            [persist.sys.locale]: [en-US]
            [empty.key]: []
        """.trimIndent()
        val props = SystemPropTweaker.parseGetpropOutput(raw)
        assertEquals(3, props.size)
        assertEquals("empty.key", props[0].key)
        assertEquals("", props[0].value)
        assertTrue(SystemPropTweaker.buildServiceHookScript().contains("resetprop"))
    }

    @Test
    fun logViewer_filtersAllErrorsAndMaestroRoot() {
        val lines = listOf(
            "12-23 20:00:01.000 I/ActivityManager: Start proc",
            "12-23 20:00:02.000 E/AndroidRuntime: Fatal exception",
            "12-23 20:00:03.000 I/maestrod: Granted uid 10200",
            "12-23 20:00:04.000 W/audit: avc: denied { read } for magiskd"
        )
        assertEquals(4, LiveLogViewerEngine.filterLines(lines, LogFilter.ALL).size)
        assertEquals(2, LiveLogViewerEngine.filterLines(lines, LogFilter.ERRORS).size)
        assertEquals(2, LiveLogViewerEngine.filterLines(lines, LogFilter.MAESTRO_ROOT).size)
    }

    @Test
    fun suConflictDoctor_classifiesProvidersAndFlagsConflicts() {
        assertEquals(
            SuBinaryType.MAESTRO_SU,
            SuConflictDoctor.classifyBinary("/data/adb/maestro/bin/maestro-su", "1.3.8b", null)
        )
        assertEquals(
            SuBinaryType.MAGISK,
            SuConflictDoctor.classifyBinary("/sbin/su", "27.0:MAGISKSU", "./magisk")
        )
        assertEquals(
            SuBinaryType.KERNEL_SU,
            SuConflictDoctor.classifyBinary("/data/adb/ksu/bin/su", "KernelSU v1.0", null)
        )
        assertEquals(
            SuBinaryType.APATCH,
            SuConflictDoctor.classifyBinary("/data/adb/ap/bin/su", "APatch 10900", null)
        )

        val bins = listOf(
            SuBinaryDiagnostic("/data/adb/maestro/bin/maestro-su", "-rwxr-xr-x", null, "1.3.8b", SuBinaryType.MAESTRO_SU, true, "maestrod: OFF"),
            SuBinaryDiagnostic("/system/xbin/su", "-rwsr-xr-x", null, "27.0:MAGISKSU", SuBinaryType.MAGISK, false, "magiskd: ON")
        )
        val warnings = SuConflictDoctor.evaluateConflicts(
            activeWinner = "/data/adb/maestro/bin/maestro-su",
            binaries = bins,
            daemonStates = mapOf("maestrod" to false, "magiskd" to true)
        )
        assertTrue(warnings.any { it.contains("Multiple root providers") })
        assertTrue(warnings.any { it.contains("System partition su") })
        assertTrue(warnings.any { it.contains("maestrod daemon appears offline") })
    }
}
