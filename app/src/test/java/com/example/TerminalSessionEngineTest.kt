package com.example

import com.example.data.repository.EnvMutation
import com.example.data.repository.TerminalSessionEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TerminalSessionEngineTest {

    @Test
    fun shortDisplayPath_andPromptFormatting() {
        assertEquals("/sdcard", TerminalSessionEngine.shortDisplayPath("/storage/emulated/0"))
        assertEquals("/sdcard/Download", TerminalSessionEngine.shortDisplayPath("/storage/emulated/0/Download"))
        assertEquals("/data/adb", TerminalSessionEngine.shortDisplayPath("/data/adb"))

        assertEquals("root@maestro:/data/adb #", TerminalSessionEngine.formatPrompt("/data/adb", isRoot = true, isShizuku = false))
        assertEquals("shell@maestro:/sdcard $", TerminalSessionEngine.formatPrompt("/storage/emulated/0", isRoot = false, isShizuku = true))
        assertEquals("user@maestro:/sdcard/Download $", TerminalSessionEngine.formatPrompt("/storage/emulated/0/Download", isRoot = false, isShizuku = false))
    }

    @Test
    fun buildAndParseWrappedCommand_extractsRealCwdAndExitCode() {
        val token = "__M_TEST_42"
        val wrapped = TerminalSessionEngine.buildWrappedCommand(
            command = "ls -la",
            cwd = "/storage/emulated/0",
            previousCwd = "/data/local/tmp",
            envVars = mapOf("FOO" to "bar'baz"),
            markerToken = token
        )
        assertTrue(wrapped.contains("OLDPWD='/data/local/tmp'"))
        assertTrue(wrapped.contains("export FOO='bar'\\''baz'"))
        assertTrue(wrapped.contains("cd '/storage/emulated/0'"))
        assertTrue(wrapped.contains("ls -la"))

        val rawOut = "file1.txt\nfile2.txt\n\n${token}_PWD=/storage/emulated/0/Download\n${token}_RC=2\n"
        val parsed = TerminalSessionEngine.parseWrappedOutput(
            rawStdout = rawOut,
            rawStderr = "permission denied\n",
            rawExitCode = 0,
            fallbackCwd = "/storage/emulated/0",
            markerToken = token
        )
        assertEquals("file1.txt\nfile2.txt", parsed.stdout)
        assertEquals("permission denied", parsed.stderr)
        assertEquals("/storage/emulated/0/Download", parsed.newCwd)
        assertEquals(2, parsed.exitCode)
    }

    @Test
    fun parseExportOrUnset_validatesPosixIdentifiers() {
        val set = TerminalSessionEngine.parseExportOrUnset("export MY_VAR=\"hello world\"")
        assertNotNull(set)
        assertEquals(EnvMutation.SET, set?.type)
        assertEquals("MY_VAR", set?.key)
        assertEquals("hello world", set?.value)

        val unset = TerminalSessionEngine.parseExportOrUnset("unset MY_VAR")
        assertNotNull(unset)
        assertEquals(EnvMutation.UNSET, unset?.type)
        assertEquals("MY_VAR", unset?.key)

        assertNull(TerminalSessionEngine.parseExportOrUnset("export 123BAD=val"))
        assertNull(TerminalSessionEngine.parseExportOrUnset("export FOO"))
        assertNull(TerminalSessionEngine.parseExportOrUnset("unset bad-key"))
    }

    @Test
    fun parseAnsiSegments_parsesColorsBoldAndReset() {
        val segs = TerminalSessionEngine.parseAnsiSegments("\u001B[1;32mOK\u001B[0m plain \u001B[31mERR\u001B[0m")
        assertTrue(segs.any { it.text == "OK" && it.bold && it.color != null })
        assertTrue(segs.any { it.text == " plain " && !it.bold && it.color == null })
        assertTrue(segs.any { it.text == "ERR" && it.color != null })
    }

    @Test
    fun pushHistory_deduplicatesAdjacentAndCapsLength() {
        val h1 = TerminalSessionEngine.pushHistory(emptyList(), "id")
        val h2 = TerminalSessionEngine.pushHistory(h1, "id")
        assertEquals(listOf("id"), h2)

        val capped = (1..10).fold(emptyList<String>()) { acc, i ->
            TerminalSessionEngine.pushHistory(acc, "cmd$i", maxHistory = 3)
        }
        assertEquals(listOf("cmd8", "cmd9", "cmd10"), capped)
    }
}
