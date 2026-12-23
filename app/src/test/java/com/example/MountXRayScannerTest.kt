package com.example

import com.example.data.repository.MountXRayFilter
import com.example.data.repository.MountXRayScanner
import com.example.data.repository.StealthSignalLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MountXRayScannerTest {

    @Test
    fun cleanSandbox_reportsCleanSignalAndZeroFlagged() {
        val mounts = """
            /dev/block/dm-0 / ext4 ro,seclabel,relatime 0 0
            /dev/block/dm-1 /system erofs ro,seclabel,relatime 0 0
            /dev/block/dm-2 /vendor ext4 ro,seclabel,relatime 0 0
            tmpfs /dev tmpfs rw,seclabel,nosuid,relatime,mode=755 0 0
            tmpfs /apex tmpfs rw,seclabel,nosuid,nodev,noexec,relatime 0 0
            /dev/block/sda19 /data f2fs rw,lazytime,nosuid,nodev 0 0
        """.trimIndent()

        val status = """
            Name:	com.aistudio.ro
            Uid:	10234	10234	10234	10234
            Gid:	10234	10234	10234	10234
            PPid:	812
            Threads:	18
            TracerPid:	0
            Seccomp:	2
            NoNewPrivs:	1
            CapEff:	0000000000000000
        """.trimIndent()

        val filesystems = """
            nodev	tmpfs
            nodev	overlay
            	ext4
            	erofs
            	f2fs
            nodev	binder
        """.trimIndent()

        val report = MountXRayScanner.analyzeSnapshot(
            mountsRaw = mounts,
            statusRaw = status,
            filesystemsRaw = filesystems,
            kernelRelease = "6.1.75-android14",
            timestampMs = 1_700_000_000_000L
        )

        assertEquals(StealthSignalLevel.CLEAN, report.signalLevel)
        assertEquals(6, report.totalMounts)
        assertEquals(0, report.flaggedMounts.size)
        assertEquals(0, report.posture.tracerPid)
        assertEquals(2, report.posture.seccompMode)
        assertEquals(0, report.posture.capEffBitCount)
        assertEquals(6, report.supportedFsCount)
        assertTrue(report.trackedFilesystems.first { it.name == "erofs" }.supported)
        assertFalse(report.trackedFilesystems.first { it.name == "squashfs" }.supported)
    }

    @Test
    fun magiskAndOverlayAndRwSystem_flagsAllAnomaliesAndFiltersProperly() {
        val mounts = """
            magisk /sbin tmpfs rw,seclabel,mode=755 0 0
            worker /data/adb/modules overlay ro,lowerdir=/a 0 0
            /dev/block/sda5 /system ext4 rw,relatime 0 0
            tmpfs /debug_ramdisk tmpfs rw,mode=755 0 0
            /dev/block/sda6 /data\040extra ext4 rw,nosuid 0 0
        """.trimIndent()

        val status = """
            Name:	maestro
            Uid:	10039	10039	10039	10039
            Gid:	10039	10039	10039	10039
            TracerPid:	4242
            Seccomp:	0
            NoNewPrivs:	0
            CapEff:	0000000000000003
        """.trimIndent()

        val report = MountXRayScanner.analyzeSnapshot(
            mountsRaw = mounts,
            statusRaw = status,
            filesystemsRaw = "nodev\toverlay\next4\n",
            kernelRelease = "3.18.140",
            timestampMs = 1_700_000_000_000L
        )

        assertEquals(StealthSignalLevel.ELEVATED, report.signalLevel)
        assertEquals(4, report.flaggedMounts.size)
        assertTrue(report.posture.isTraced)
        assertEquals(2, report.posture.capEffBitCount)
        assertEquals(4, report.filterMounts(MountXRayFilter.FLAGGED).size)
        assertEquals(3, report.filterMounts(MountXRayFilter.SYSTEM).size)
        assertEquals(3, report.filterMounts(MountXRayFilter.TEMP).size)
        assertTrue(report.allMounts.any { it.mountPoint == "/data extra" })

        val plain = report.formatPlainReport()
        assertTrue(plain.contains("MOUNT & STEALTH X-RAY (READ-ONLY)"))
        assertTrue(plain.contains("ELEVATED SIGNALS", ignoreCase = true))
        assertTrue(plain.contains("root token: magisk"))
        assertTrue(plain.contains("CAP_EFF=0x0000000000000003 (2 bits)"))
    }

    @Test
    fun singleWritableSystemMount_reportsNotableLevel() {
        val mounts = "/dev/block/dm-1 /vendor ext4 rw,seclabel,relatime 0 0\n"
        val status = "TracerPid:\t0\nSeccomp:\t2\nCapEff:\t0000000000000000\n"
        val report = MountXRayScanner.analyzeSnapshot(mounts, status, "ext4\n")

        assertEquals(StealthSignalLevel.NOTABLE, report.signalLevel)
        assertEquals(1, report.flaggedMounts.size)
        assertEquals("writable system mount", report.flaggedMounts.first().flagReason)
    }
}
