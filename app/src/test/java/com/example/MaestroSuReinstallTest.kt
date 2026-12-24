package com.example

import com.example.data.model.MaestroSuBundleInfo
import com.example.data.model.MaestroSuInstallHealth
import com.example.data.model.RootAccessState
import com.example.data.model.RootStatusLevel
import com.example.data.repository.MaestroSuReleaseInstaller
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
}
