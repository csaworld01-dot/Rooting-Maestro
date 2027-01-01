package com.example

import com.example.data.model.AdbConnectStrategy
import com.example.data.model.GameBoosterTier
import com.example.data.repository.AdbCommandOutput
import com.example.data.repository.AdbEnvironmentPaths
import com.example.data.repository.AndroidApiCompatEngine
import com.example.data.repository.GameBoosterEngine
import com.example.data.repository.NormalizedAdbCommand
import com.example.data.repository.StandaloneAdbClientEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StandaloneAdbClientTest {

    @Test
    fun recommendedConnectStrategy_switchesAtApi30() {
        assertEquals(
            AdbConnectStrategy.LEGACY_TCPIP_CONNECT,
            StandaloneAdbClientEngine.recommendedConnectStrategy(25)
        )
        assertEquals(
            AdbConnectStrategy.LEGACY_TCPIP_CONNECT,
            StandaloneAdbClientEngine.recommendedConnectStrategy(29)
        )
        assertEquals(
            AdbConnectStrategy.WIRELESS_PAIR_AND_CONNECT,
            StandaloneAdbClientEngine.recommendedConnectStrategy(30)
        )
        assertEquals(
            AdbConnectStrategy.WIRELESS_PAIR_AND_CONNECT,
            StandaloneAdbClientEngine.recommendedConnectStrategy(35)
        )
        assertFalse(AndroidApiCompatEngine.useWirelessDebuggingPairApi30(29))
        assertTrue(AndroidApiCompatEngine.useWirelessDebuggingPairApi30(30))
    }

    @Test
    fun applyAdbEnv_isolatesHomeTmpVendorKeysAndLdLibraryPath() {
        val env = mutableMapOf("LD_LIBRARY_PATH" to "/system/lib64")
        val paths = AdbEnvironmentPaths(
            homeDir = File("/data/user/0/pkg/files/adb_home"),
            tmpDir = File("/data/user/0/pkg/cache/adb_tmp"),
            vendorKeysDir = File("/data/user/0/pkg/files/adb_home/.android"),
            nativeLibraryDir = "/data/app/pkg/lib/arm64"
        )
        StandaloneAdbClientEngine.applyAdbEnv(env, paths)

        assertEquals(paths.homeDir.absolutePath, env["HOME"])
        assertEquals(paths.tmpDir.absolutePath, env["TMPDIR"])
        assertEquals(paths.vendorKeysDir.absolutePath, env["ADB_VENDOR_KEYS"])
        assertEquals("/data/app/pkg/lib/arm64:/system/lib64", env["LD_LIBRARY_PATH"])
    }

    @Test
    fun normalizeAdbCommand_handlesPrefixBuiltinsPipesAndBlocksRootCommands() {
        // Built-ins
        val help = StandaloneAdbClientEngine.normalizeAdbCommand("help")
        assertTrue(help is NormalizedAdbCommand.BuiltIn && help.name == "help")

        val clear = StandaloneAdbClientEngine.normalizeAdbCommand("CLEAR")
        assertTrue(clear is NormalizedAdbCommand.BuiltIn && clear.name == "clear")

        // Blocked root commands
        listOf("su", "su -c id", "sudo ls", "magisk -v", "maestro-su", "adb su -c id").forEach { raw ->
            val res = StandaloneAdbClientEngine.normalizeAdbCommand(raw, "127.0.0.1:41234")
            assertTrue("Expected rejected for '$raw', got $res", res is NormalizedAdbCommand.Rejected)
        }

        // Optional leading adb prefix
        val dev1 = StandaloneAdbClientEngine.normalizeAdbCommand("devices -l")
        val dev2 = StandaloneAdbClientEngine.normalizeAdbCommand("adb devices -l")
        assertEquals(dev1, dev2)
        assertTrue(dev1 is NormalizedAdbCommand.AdbExec && dev1.args == listOf("devices", "-l"))

        // Bare adb shows version
        val bare = StandaloneAdbClientEngine.normalizeAdbCommand("adb")
        assertTrue(bare is NormalizedAdbCommand.AdbExec && bare.args == listOf("version"))

        // Piped shell preserved as single argument + active serial injected
        val piped = StandaloneAdbClientEngine.normalizeAdbCommand(
            "adb shell pm list packages | grep game",
            activeSerial = "127.0.0.1:41234"
        )
        assertTrue(piped is NormalizedAdbCommand.AdbExec)
        val pipedExec = piped as NormalizedAdbCommand.AdbExec
        assertEquals(listOf("-s", "127.0.0.1:41234", "shell", "pm list packages | grep game"), pipedExec.args)
        assertEquals("adb -s 127.0.0.1:41234 shell pm list packages | grep game", pipedExec.displayCommand)

        // Explicit -s overrides activeSerial
        val explicit = StandaloneAdbClientEngine.normalizeAdbCommand(
            "adb -s 192.168.1.9:5555 shell id",
            activeSerial = "127.0.0.1:41234"
        ) as NormalizedAdbCommand.AdbExec
        assertEquals(listOf("-s", "192.168.1.9:5555", "shell", "id"), explicit.args)

        // Interactive shell rejected with helpful guidance
        val interactive = StandaloneAdbClientEngine.normalizeAdbCommand("adb shell", "127.0.0.1:41234")
        assertTrue(interactive is NormalizedAdbCommand.Rejected)
    }

    @Test
    fun tokenizeQuoted_handlesSpacesQuotesAndEscapes() {
        val tokens = StandaloneAdbClientEngine.tokenizeQuoted("""connect "127.0.0.1:5555" 'arg with spaces' a\ b""")
        assertEquals(listOf("connect", "127.0.0.1:5555", "arg with spaces", "a b"), tokens)
    }

    @Test
    fun validators_acceptValidAndRejectUnsafeInputs() {
        assertEquals("127.0.0.1", StandaloneAdbClientEngine.validateHost(" 127.0.0.1 "))
        assertNull(StandaloneAdbClientEngine.validateHost("-flag"))
        assertNull(StandaloneAdbClientEngine.validateHost("127..0.1"))
        assertNull(StandaloneAdbClientEngine.validateHost("127.0.0.1;id"))

        assertEquals(5555, StandaloneAdbClientEngine.validatePort("5555"))
        assertEquals(41234, StandaloneAdbClientEngine.validatePort("41234"))
        assertNull(StandaloneAdbClientEngine.validatePort("0"))
        assertNull(StandaloneAdbClientEngine.validatePort("70000"))
        assertNull(StandaloneAdbClientEngine.validatePort("abc"))

        assertEquals("123456", StandaloneAdbClientEngine.validatePairingCode(" 123456 "))
        assertNull(StandaloneAdbClientEngine.validatePairingCode("12345"))
        assertNull(StandaloneAdbClientEngine.validatePairingCode("12a456"))

        assertNotNull(StandaloneAdbClientEngine.validateSerial("127.0.0.1:41234"))
        assertNull(StandaloneAdbClientEngine.validateSerial("-s"))
        assertNull(StandaloneAdbClientEngine.validateSerial("bad serial"))
    }

    @Test
    fun interpretAdbError_returnsActionableGuidance() {
        val refused = StandaloneAdbClientEngine.interpretAdbError(AdbCommandOutput(1, "", "Connection refused"))
        assertTrue(refused.contains("Wireless Debugging", ignoreCase = true))

        val unauth = StandaloneAdbClientEngine.interpretAdbError(AdbCommandOutput(1, "", "error: device unauthorized"))
        assertTrue(unauth.contains("re-pair", ignoreCase = true))

        val noDev = StandaloneAdbClientEngine.interpretAdbError(AdbCommandOutput(1, "", "error: no devices/emulators found"))
        assertTrue(noDev.contains("127.0.0.1", ignoreCase = true))

        val pairFail = StandaloneAdbClientEngine.interpretAdbError(AdbCommandOutput(1, "", "Failed to pair: wrong password"))
        assertTrue(pairFail.contains("6-digit", ignoreCase = true))

        val eacces = StandaloneAdbClientEngine.interpretAdbError(AdbCommandOutput(1, "", "Permission denied"))
        assertTrue(eacces.contains("libadb.so", ignoreCase = true))
    }

    @Test
    fun gameBoosterDetectTier_prioritizesRootThenShizukuThenAdbThenNoRoot() {
        assertEquals(GameBoosterTier.ROOT, GameBoosterEngine.detectTier(isRooted = true, shizukuReady = true, adbReady = true))
        assertEquals(GameBoosterTier.SHIZUKU, GameBoosterEngine.detectTier(isRooted = false, shizukuReady = true, adbReady = true))
        assertEquals(GameBoosterTier.ADB, GameBoosterEngine.detectTier(isRooted = false, shizukuReady = false, adbReady = true))
        assertEquals(GameBoosterTier.NO_ROOT, GameBoosterEngine.detectTier(isRooted = false, shizukuReady = false, adbReady = false))
    }
}
