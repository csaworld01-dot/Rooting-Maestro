package com.example

import com.example.data.model.MaestroSuBundleInfo
import com.example.data.model.MaestroSuInstallHealth
import com.example.data.model.RootAccessState
import com.example.data.model.RootStatusLevel
import com.example.data.repository.MaestroSuAbiSelector
import com.example.data.repository.MaestroSuReleaseInstaller
import com.example.ui.screens.material.shouldShowMaestroReinstallButton
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MaestroSuReinstallTest {

    private fun sampleBundle(
        bootstrapped: Boolean = false,
        installed: Boolean = false
    ) = MaestroSuBundleInfo(
        version = "maestro-su 1.3.6-takeover",
        socketName = "maestro_su_daemon",
        homeDir = "/data/adb/maestro",
        sourceBytes = 1024L,
        sourceSha256 = "abc123",
        installScriptSha256 = "def456",
        environmentBootstrapped = bootstrapped,
        binaryInstalledOnDevice = installed
    )

    @Test
    fun evaluateHealth_detectsCompletePartialAndCompletelyMissing() {
        val completeAccess = RootAccessState(
            status = RootStatusLevel.GRANTED,
            isStandaloneMaestroSu = true,
            maestroDaemonOnline = true,
            sbinSuIsMaestro = true,
            bootTakeoverInstalled = true
        )
        val completeReport = MaestroSuReleaseInstaller.evaluateHealth(completeAccess, sampleBundle(bootstrapped = true, installed = true))
        assertEquals(MaestroSuInstallHealth.COMPLETE, completeReport.health)
        assertTrue(completeReport.missingComponents.isEmpty())

        // Binary only -> PARTIAL
        val binaryOnly = MaestroSuReleaseInstaller.evaluateHealth(
            RootAccessState(status = RootStatusLevel.GRANTED, isStandaloneMaestroSu = true),
            sampleBundle(installed = true)
        )
        assertEquals(MaestroSuInstallHealth.PARTIAL, binaryOnly.health)
        assertEquals(3, binaryOnly.missingComponents.size)

        // Daemon only -> PARTIAL
        val daemonOnly = MaestroSuReleaseInstaller.evaluateHealth(
            RootAccessState(status = RootStatusLevel.GRANTED, maestroDaemonOnline = true),
            sampleBundle()
        )
        assertEquals(MaestroSuInstallHealth.PARTIAL, daemonOnly.health)
        assertTrue(daemonOnly.missingComponents.contains("maestro-su binary"))

        // Boot hook only -> PARTIAL
        val hookOnly = MaestroSuReleaseInstaller.evaluateHealth(
            RootAccessState(status = RootStatusLevel.GRANTED, bootTakeoverInstalled = true),
            sampleBundle()
        )
        assertEquals(MaestroSuInstallHealth.PARTIAL, hookOnly.health)
        assertEquals(3, hookOnly.missingComponents.size)

        // Home dir bootstrapped only -> PARTIAL
        val homeOnly = MaestroSuReleaseInstaller.evaluateHealth(
            RootAccessState(status = RootStatusLevel.GRANTED),
            sampleBundle(bootstrapped = true)
        )
        assertEquals(MaestroSuInstallHealth.PARTIAL, homeOnly.health)
        assertEquals(4, homeOnly.missingComponents.size)

        // Nothing present -> COMPLETELY_MISSING
        val missing = MaestroSuReleaseInstaller.evaluateHealth(
            RootAccessState(status = RootStatusLevel.GRANTED),
            sampleBundle(bootstrapped = false, installed = false)
        )
        assertEquals(MaestroSuInstallHealth.COMPLETELY_MISSING, missing.health)
        assertEquals(4, missing.missingComponents.size)
    }

    @Test
    fun normalizeAndValidateRepoSlug_handlesUrlsAndInvalidInputs() {
        assertEquals("owner/RootingMaestro", MaestroSuReleaseInstaller.normalizeRepoSlug("owner/RootingMaestro"))
        assertEquals("owner/RootingMaestro", MaestroSuReleaseInstaller.normalizeRepoSlug("https://github.com/owner/RootingMaestro"))
        assertEquals("owner/RootingMaestro", MaestroSuReleaseInstaller.normalizeRepoSlug("https://github.com/owner/RootingMaestro.git"))
        assertEquals("owner/RootingMaestro", MaestroSuReleaseInstaller.normalizeRepoSlug("  http://github.com/owner/RootingMaestro/releases  "))

        assertTrue(MaestroSuReleaseInstaller.isValidRepoSlug("owner/RootingMaestro"))
        assertTrue(MaestroSuReleaseInstaller.isValidRepoSlug("my-org/maestro.android_app"))
        assertFalse(MaestroSuReleaseInstaller.isValidRepoSlug(""))
        assertFalse(MaestroSuReleaseInstaller.isValidRepoSlug("only-owner"))
        assertFalse(MaestroSuReleaseInstaller.isValidRepoSlug("owner/repo with spaces"))
        assertFalse(MaestroSuReleaseInstaller.isValidRepoSlug("owner/repo/extra"))
    }

    @Test
    fun findMatchingReleaseAsset_ignoresDraftsPrefersDirectAbiAndFallsBackToZip() {
        val json = """
            [
              {
                "tag_name": "v1.3.9-draft",
                "draft": true,
                "prerelease": true,
                "assets": [
                  {
                    "name": "maestro-su-arm64-v8a",
                    "browser_download_url": "https://example.com/draft-arm64"
                  }
                ]
              },
              {
                "tag_name": "v1.3.8b-pre",
                "draft": false,
                "prerelease": true,
                "assets": [
                  {
                    "name": "SHA256SUMS.txt",
                    "browser_download_url": "https://example.com/SHA256SUMS.txt"
                  },
                  {
                    "name": "maestro-su-arm64-v8a",
                    "browser_download_url": "https://example.com/maestro-su-arm64-v8a"
                  },
                  {
                    "name": "maestro-su-standalone-binaries.zip",
                    "browser_download_url": "https://example.com/maestro-su-standalone-binaries.zip"
                  }
                ]
              }
            ]
        """.trimIndent()

        val arm64Match = MaestroSuReleaseInstaller.findMatchingReleaseAsset(json, listOf("arm64-v8a", "armeabi-v7a"))
        assertNotNull(arm64Match)
        assertEquals("v1.3.8b-pre", arm64Match!!.releaseTag)
        assertTrue(arm64Match.isPrerelease)
        assertFalse(arm64Match.isZipArchive)
        assertEquals("maestro-su-arm64-v8a", arm64Match.assetName)
        assertEquals("https://example.com/SHA256SUMS.txt", arm64Match.sha256SumsUrl)

        val x86Fallback = MaestroSuReleaseInstaller.findMatchingReleaseAsset(json, listOf("x86_64"))
        assertNotNull(x86Fallback)
        assertTrue(x86Fallback!!.isZipArchive)
        assertEquals("maestro-su-standalone-binaries.zip", x86Fallback.assetName)
        assertEquals("https://example.com/SHA256SUMS.txt", x86Fallback.sha256SumsUrl)

        assertNull(MaestroSuReleaseInstaller.findMatchingReleaseAsset("not-json", listOf("arm64-v8a")))
    }

    @Test
    fun parseExpectedSha256_andVerifyElfMagic() {
        val hash = "a".repeat(64)
        val sums = """
            $hash  *./bin/maestro-su-arm64-v8a
            shortbadhash  maestro-su-armeabi-v7a
        """.trimIndent()
        assertEquals(hash, MaestroSuReleaseInstaller.parseExpectedSha256(sums, "maestro-su-arm64-v8a"))
        assertNull(MaestroSuReleaseInstaller.parseExpectedSha256(sums, "maestro-su-armeabi-v7a"))
        assertNull(MaestroSuReleaseInstaller.parseExpectedSha256(sums, "missing"))

        val elfBytes = byteArrayOf(0x7F, 'E'.code.toByte(), 'L'.code.toByte(), 'F'.code.toByte(), 2, 1, 1, 0)
        assertTrue(MaestroSuReleaseInstaller.verifyElfMagic(elfBytes))
        assertFalse(MaestroSuReleaseInstaller.verifyElfMagic(byteArrayOf(0x7F, 'E'.code.toByte(), 'L'.code.toByte())))
        assertFalse(MaestroSuReleaseInstaller.verifyElfMagic("#!/bin/sh".toByteArray()))

        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            MaestroSuReleaseInstaller.sha256Hex(ByteArray(0))
        )
    }

    @Test
    fun shouldShowMaestroReinstallButton_onlyWhenRootGrantedAndNotComplete() {
        assertFalse(shouldShowMaestroReinstallButton(RootStatusLevel.UNKNOWN, MaestroSuInstallHealth.COMPLETELY_MISSING))
        assertFalse(shouldShowMaestroReinstallButton(RootStatusLevel.CHECKING, MaestroSuInstallHealth.PARTIAL))
        assertFalse(shouldShowMaestroReinstallButton(RootStatusLevel.DENIED_OR_UNAVAILABLE, MaestroSuInstallHealth.COMPLETELY_MISSING))
        assertFalse(shouldShowMaestroReinstallButton(RootStatusLevel.DENIED_OR_UNAVAILABLE, MaestroSuInstallHealth.PARTIAL))
        assertFalse(shouldShowMaestroReinstallButton(RootStatusLevel.GRANTED, MaestroSuInstallHealth.COMPLETE))

        assertTrue(shouldShowMaestroReinstallButton(RootStatusLevel.GRANTED, MaestroSuInstallHealth.PARTIAL))
        assertTrue(shouldShowMaestroReinstallButton(RootStatusLevel.GRANTED, MaestroSuInstallHealth.COMPLETELY_MISSING))
    }

    @Test
    fun findMatchingReleaseAcrossPages_cyclesToEarlierReleaseAndPrerelease() {
        val page1 = """
            [
              { "tag_name": "v1.4.0", "draft": false, "prerelease": false, "assets": [] },
              { "tag_name": "v1.3.9-pre", "draft": false, "prerelease": true, "assets": [] }
            ]
        """.trimIndent()
        val page2 = """
            [
              { "tag_name": "v1.3.8b", "draft": false, "prerelease": false, "assets": [] },
              {
                "tag_name": "v1.3.7-pre",
                "draft": false,
                "prerelease": true,
                "assets": [
                  {
                    "name": "maestro-su-arm64-v8a",
                    "browser_download_url": "https://example.com/v1.3.7/maestro-su-arm64-v8a"
                  }
                ]
              }
            ]
        """.trimIndent()

        val pagesRequested = mutableListOf<Int>()
        val result = MaestroSuReleaseInstaller.findMatchingReleaseAcrossPages(
            preferredAbis = listOf("arm64-v8a"),
            pageSize = 2,
            maxPages = 5,
            fetchPage = { page ->
                pagesRequested.add(page)
                when (page) {
                    1 -> Result.success(page1)
                    2 -> Result.success(page2)
                    else -> Result.success("[]")
                }
            }
        )

        assertTrue(result.isSuccess)
        val search = result.getOrThrow()
        assertEquals(listOf(1, 2), pagesRequested)
        assertEquals(2, search.pagesChecked)
        assertEquals(4, search.releasesChecked)
        assertNotNull(search.match)
        assertEquals("v1.3.7-pre", search.match!!.releaseTag)
        assertTrue(search.match!!.isPrerelease)

        // When no release across all pages has binaries, stops cleanly when page < pageSize
        val emptyPages = MaestroSuReleaseInstaller.findMatchingReleaseAcrossPages(
            preferredAbis = listOf("arm64-v8a"),
            pageSize = 2,
            maxPages = 5,
            fetchPage = { page ->
                when (page) {
                    1 -> Result.success(page1)
                    else -> Result.success("""[{"tag_name":"v1.0.0","draft":false,"prerelease":false,"assets":[]}]""")
                }
            }
        ).getOrThrow()
        assertNull(emptyPages.match)
        assertEquals(3, emptyPages.releasesChecked)
        assertEquals(2, emptyPages.pagesChecked)
    }

    @Test
    fun abiSelector_supportsAllFourAbisAndPrefersX86OverArmTranslation() {
        assertEquals(
            listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86"),
            MaestroSuAbiSelector.SUPPORTED_ABIS
        )
        assertTrue(MaestroSuAbiSelector.isX86Abi("x86"))
        assertTrue(MaestroSuAbiSelector.isX86Abi("X86_64"))
        assertFalse(MaestroSuAbiSelector.isX86Abi("arm64-v8a"))
        assertFalse(MaestroSuAbiSelector.isX86Abi("armeabi-v7a"))

        val allFour = listOf(
            "maestro-su-arm64-v8a",
            "maestro-su-armeabi-v7a",
            "maestro-su-x86_64",
            "maestro-su-x86"
        )

        // Android-x86 / PrimeOS host with Houdini ARM translation lists x86_64/x86 before ARM
        val x86Host = listOf("x86_64", "x86", "arm64-v8a", "armeabi-v7a")
        assertEquals("x86_64" to "maestro-su-x86_64", MaestroSuAbiSelector.selectBinaryForAbis(allFour, x86Host))

        val x86OnlyHost = listOf("x86", "armeabi-v7a")
        assertEquals("x86" to "maestro-su-x86", MaestroSuAbiSelector.selectBinaryForAbis(allFour, x86OnlyHost))

        assertEquals("arm64-v8a" to "maestro-su-arm64-v8a", MaestroSuAbiSelector.selectBinaryForAbis(allFour, listOf("arm64-v8a", "armeabi-v7a")))
        assertEquals("armeabi-v7a" to "maestro-su-armeabi-v7a", MaestroSuAbiSelector.selectBinaryForAbis(allFour, listOf("armeabi-v7a")))

        // Matches maestrod-<abi> naming as well
        assertEquals(
            "x86" to "maestrod-x86",
            MaestroSuAbiSelector.selectBinaryForAbis(listOf("maestrod-x86", "maestrod-arm64-v8a"), x86OnlyHost)
        )

        // Returns null when no compatible ABI binary is present
        assertNull(MaestroSuAbiSelector.selectBinaryForAbis(listOf("maestro-su-arm64-v8a"), listOf("x86")))
        assertNull(MaestroSuAbiSelector.selectBinaryForAbis(emptyList(), listOf("x86_64")))

        // Normalization preserves host priority order and ignores unknown ABIs
        assertEquals(
            listOf("x86", "armeabi-v7a"),
            MaestroSuAbiSelector.normalizePreferredAbis(listOf("mips", "X86", "x86", "armeabi-v7a", "riscv64"))
        )
    }

    @Test
    fun findMatchingReleaseAsset_matchesDirectX86AndX8664Assets() {
        val json = """
            [
              {
                "tag_name": "v1.3.8",
                "draft": false,
                "prerelease": false,
                "assets": [
                  { "name": "maestro-su-arm64-v8a", "browser_download_url": "https://example.com/arm64" },
                  { "name": "maestro-su-x86", "browser_download_url": "https://example.com/x86" },
                  { "name": "maestrod-x86_64", "browser_download_url": "https://example.com/d-x86_64" }
                ]
              }
            ]
        """.trimIndent()

        val x86Match = MaestroSuReleaseInstaller.findMatchingReleaseAsset(json, listOf("x86", "armeabi-v7a", "arm64-v8a"))
        assertNotNull(x86Match)
        assertFalse(x86Match!!.isZipArchive)
        assertEquals("x86", x86Match.matchedAbi)
        assertEquals("maestro-su-x86", x86Match.assetName)

        val x8664Match = MaestroSuReleaseInstaller.findMatchingReleaseAsset(json, listOf("x86_64", "arm64-v8a"))
        assertNotNull(x8664Match)
        assertFalse(x8664Match!!.isZipArchive)
        assertEquals("x86_64", x8664Match.matchedAbi)
        assertEquals("maestrod-x86_64", x8664Match.assetName)
    }

    @Test
    fun extractAbiBinaryFromZip_selectsExactHostAbiAndReturnsNullOnMismatch() {
        val arm64Bytes = byteArrayOf(0x7F, 'E'.code.toByte(), 'L'.code.toByte(), 'F'.code.toByte(), 2, 64)
        val x86Bytes = byteArrayOf(0x7F, 'E'.code.toByte(), 'L'.code.toByte(), 'F'.code.toByte(), 1, 86)

        val zipOut = ByteArrayOutputStream()
        ZipOutputStream(zipOut).use { zos ->
            zos.putNextEntry(ZipEntry("bin/maestro-su-arm64-v8a"))
            zos.write(arm64Bytes)
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("bin/maestro-su-x86"))
            zos.write(x86Bytes)
            zos.closeEntry()
        }
        val zipBytes = zipOut.toByteArray()

        val selectedX86 = MaestroSuReleaseInstaller.extractAbiBinaryFromZip(zipBytes, listOf("x86", "arm64-v8a"))
        assertNotNull(selectedX86)
        assertEquals("maestro-su-x86", selectedX86!!.first)
        assertArrayEquals(x86Bytes, selectedX86.second)

        val selectedArm = MaestroSuReleaseInstaller.extractAbiBinaryFromZip(zipBytes, listOf("arm64-v8a"))
        assertNotNull(selectedArm)
        assertEquals("maestro-su-arm64-v8a", selectedArm!!.first)
        assertArrayEquals(arm64Bytes, selectedArm.second)

        assertNull(MaestroSuReleaseInstaller.extractAbiBinaryFromZip(zipBytes, listOf("x86_64")))
    }
}
