package com.example

import com.example.data.repository.ModulePropLinter
import com.example.data.repository.PropLintLevel
import com.example.data.repository.SuCompatibilityMatrix
import com.example.data.repository.SuFitLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Lab10And11Test {

    @Test
    fun modulePropLinter_validSampleHasNoErrors() {
        val result = ModulePropLinter.lint(ModulePropLinter.sampleValid)
        assertTrue(result.valid)
        assertEquals(0, result.errorCount)
        assertEquals("maestro_sample_mod", result.parsedMap["id"])
        assertEquals("120", result.parsedMap["versionCode"])
    }

    @Test
    fun modulePropLinter_brokenSampleDetectsIssuesAndAutoFixesToValid() {
        val result = ModulePropLinter.lint(ModulePropLinter.sampleBroken)
        assertFalse(result.valid)
        assertTrue(result.issues.any { it.key == "id" && it.level == PropLintLevel.ERROR })
        assertTrue(result.issues.any { it.key == "versionCode" && it.level == PropLintLevel.ERROR })
        assertTrue(result.issues.any { it.key == "author" && it.level == PropLintLevel.ERROR })
        assertTrue(result.issues.any { it.key == "updateJson" && it.level == PropLintLevel.WARN })
        assertTrue(result.issues.any { it.lineNumber != null && it.level == PropLintLevel.ERROR })

        val reLint = ModulePropLinter.lint(result.autoFixedText)
        assertTrue(
            "Expected autoFixedText to pass lint cleanly, got: ${reLint.issues}",
            reLint.valid
        )
        assertEquals(0, reLint.errorCount)
        assertTrue(result.autoFixedText.contains("updateJson=https://example.com/update.json"))
    }

    @Test
    fun modulePropLinter_flagsDuplicateAndNonStandardKeysAndLongDesc() {
        val raw = buildString {
            appendLine("id=clean_id")
            appendLine("name=Demo")
            appendLine("name=Demo Override ")
            appendLine("version=v1.0")
            appendLine("versionCode=10")
            appendLine("author=Dev")
            appendLine("description=${"a".repeat(185)}")
            appendLine("customField=hello")
        }
        val result = ModulePropLinter.lint(raw)
        assertTrue(result.valid)
        assertTrue(result.issues.any { it.key == "name" && it.message.contains("Duplicate") })
        assertTrue(result.issues.any { it.key == "customField" && it.level == PropLintLevel.WARN })
        assertTrue(result.issues.any { it.message.contains("Trailing whitespace") })
        assertTrue(result.issues.any { it.key == "description" && it.level == PropLintLevel.WARN })
    }

    @Test
    fun suCompatMatrix_scoresModernGkiArm64AsAllFit() {
        val report = SuCompatibilityMatrix.evaluate(
            sdkInt = 34,
            androidRelease = "14",
            primaryAbi = "arm64-v8a",
            kernelRelease = "6.1.75-android14-11-g1234abcd",
            selinuxMode = "Enforcing",
            isAbDevice = true
        )
        assertTrue(report.isGkiKernel)
        assertNotNull(report.detectedKmi)
        assertEquals(4, report.entries.size)
        assertTrue(report.entries.all { it.fit == SuFitLevel.FIT })
        assertTrue(report.formatPlainReport().contains("BEST FIT"))
    }

    @Test
    fun suCompatMatrix_scoresLegacyArm32KernelCorrectly() {
        val report = SuCompatibilityMatrix.evaluate(
            sdkInt = 25,
            androidRelease = "7.1.2",
            primaryAbi = "armeabi-v7a",
            kernelRelease = "3.18.71-perf",
            selinuxMode = "Permissive",
            isAbDevice = false
        )
        assertFalse(report.isGkiKernel)
        val byName = report.entries.associateBy { it.engineName }
        assertEquals(SuFitLevel.FIT, byName["Magisk"]?.fit)
        assertEquals(SuFitLevel.UNSUPPORTED, byName["KernelSU (GKI)"]?.fit)
        assertEquals(SuFitLevel.UNSUPPORTED, byName["APatch"]?.fit)
        assertEquals(SuFitLevel.FIT, byName["maestro-su Takeover"]?.fit)
        assertEquals(3 to 18, SuCompatibilityMatrix.parseKernelMajorMinor("3.18.71-perf"))
    }
}
